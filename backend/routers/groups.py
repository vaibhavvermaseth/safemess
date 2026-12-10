"""Nested Discord-style tree groups, roles, banners, E2EE key wrapping, and monitoring logs."""

import json
from datetime import datetime, timedelta, timezone
from typing import Optional

from fastapi import APIRouter, Header, HTTPException, Query

from config import MAX_CIPHERTEXT_CHARS
from db import (
    _parse_reactions,
    _safe_int,
    enforce_storage_limits,
    get_db_connection,
    require_auth_user,
)
from schemas import (
    AddGroupMemberRequest,
    CreateGroupRequest,
    MuteGroupMemberRequest,
    ReactRequest,
    RespondGroupInviteRequest,
    SendGroupMessageRequest,
    UpdateGroupRequest,
    UpdateGroupRoleRequest,
)
from security import normalize_handle, rate_limiter
from ws_manager import manager

router = APIRouter()


def _log_group_audit(
    conn,
    group_id: int,
    action: str,
    actor: str,
    target_user: Optional[str] = None,
    message_id: Optional[int] = None,
    details: str = "",
) -> None:
    conn.execute(
        """
        INSERT INTO group_audit_logs (group_id, action, actor, target_user, message_id, details)
        VALUES (?, ?, ?, ?, ?, ?)
        """,
        (group_id, action, actor, target_user, message_id, details[:240]),
    )


def _require_group_member(conn, group_id: int, username: str) -> dict:
    row = conn.execute(
        """
        SELECT gm.group_id, gm.username, gm.role, gm.status, gm.wrapped_group_key, gm.wrap_iv,
               gm.wrapped_by, gm.muted_until, g.owner, g.name, g.post_permission,
               g.slowmode_seconds, g.parent_group_id
        FROM group_members gm
        JOIN groups g ON g.id = gm.group_id
        WHERE gm.group_id = ? AND gm.username = ? AND gm.status = 'active'
        """,
        (group_id, username),
    ).fetchone()
    if row is None:
        raise HTTPException(status_code=403, detail="Not a member of this group")
    return dict(row)


def _serialize_group_message(row) -> dict:
    return {
        "id": row["id"],
        "group_id": row["group_id"],
        "recipient": f"group:{row['group_id']}",
        "sender": row["sender"],
        "ciphertext": row["ciphertext"],
        "iv": row["iv"],
        "is_media": bool(row["is_media"]),
        "edited": bool(row["edited"]),
        "pinned": bool(row["pinned"]),
        "reply_to_id": row["reply_to_id"],
        "reactions": _parse_reactions(row["reactions_json"]),
        "expires_at": row["expires_at"],
        "timestamp": row["timestamp"],
    }


def _group_member_usernames(conn, group_id: int) -> list[str]:
    return [
        r["username"]
        for r in conn.execute(
            "SELECT username FROM group_members WHERE group_id = ? AND status = 'active'",
            (group_id,),
        ).fetchall()
    ]


@router.get("/api/groups")
def list_my_groups(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        rows = conn.execute(
            """
            SELECT g.id, g.name, g.description, g.category, g.parent_group_id, g.owner,
                   g.banner_data, g.avatar_data, g.post_permission, g.slowmode_seconds, g.created_at,
                   gm.role AS my_role, gm.wrapped_group_key, gm.wrap_iv, gm.wrapped_by,
                   u.public_key AS wrapped_by_public_key,
                   (SELECT COUNT(*) FROM group_members gm2 WHERE gm2.group_id = g.id AND gm2.status = 'active') AS member_count
            FROM groups g
            JOIN group_members gm ON gm.group_id = g.id
            LEFT JOIN users u ON u.username = gm.wrapped_by
            WHERE gm.username = ? AND gm.status = 'active'
            ORDER BY COALESCE(g.parent_group_id, 0) ASC, LOWER(g.name) ASC, g.id ASC
            """,
            (current_user,),
        ).fetchall()
        invite_rows = conn.execute(
            """
            SELECT g.id, g.name, g.description, g.category, g.parent_group_id, g.owner,
                   g.banner_data, g.avatar_data, g.post_permission, g.slowmode_seconds, g.created_at,
                   gm.role AS my_role, gm.wrapped_by AS invited_by,
                   u.display_name AS inviter_display_name, u.avatar AS inviter_avatar
            FROM groups g
            JOIN group_members gm ON gm.group_id = g.id
            LEFT JOIN users u ON u.username = gm.wrapped_by
            WHERE gm.username = ? AND gm.status = 'pending'
            ORDER BY gm.joined_at DESC, g.id DESC
            """,
            (current_user,),
        ).fetchall()
    finally:
        conn.close()
    return {"groups": [dict(r) for r in rows], "invites": [dict(r) for r in invite_rows]}


@router.post("/api/groups")
def create_group(
    payload: CreateGroupRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("group_create", current_user, limit=20, window_seconds=300)
    conn = get_db_connection()
    try:
        if payload.parent_group_id is not None:
            parent_member = _require_group_member(conn, payload.parent_group_id, current_user)
            if parent_member["role"] not in ("owner", "admin"):
                raise HTTPException(status_code=403, detail="Only parent group Owner or Admin can create subgroups")

        with conn:
            cur = conn.execute(
                """
                INSERT INTO groups (
                    name, description, category, parent_group_id, owner,
                    banner_data, avatar_data, post_permission, slowmode_seconds
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    payload.name,
                    payload.description,
                    payload.category,
                    payload.parent_group_id,
                    current_user,
                    payload.banner_data,
                    payload.avatar_data,
                    payload.post_permission,
                    payload.slowmode_seconds,
                ),
            )
            group_id = cur.lastrowid
            conn.execute(
                """
                INSERT INTO group_members (group_id, username, role, wrapped_group_key, wrap_iv, wrapped_by)
                VALUES (?, ?, 'owner', ?, ?, ?)
                """,
                (group_id, current_user, payload.wrapped_group_key, payload.wrap_iv, current_user),
            )
            _log_group_audit(
                conn,
                group_id,
                "subgroup_created" if payload.parent_group_id is not None else "group_created",
                current_user,
                details=f"name={payload.name}",
            )
        row = conn.execute(
            """
            SELECT g.id, g.name, g.description, g.category, g.parent_group_id, g.owner,
                   g.banner_data, g.avatar_data, g.post_permission, g.slowmode_seconds, g.created_at,
                   gm.role AS my_role, gm.wrapped_group_key, gm.wrap_iv, gm.wrapped_by,
                   u.public_key AS wrapped_by_public_key,
                   1 AS member_count
            FROM groups g
            JOIN group_members gm ON gm.group_id = g.id AND gm.username = ?
            LEFT JOIN users u ON u.username = gm.wrapped_by
            WHERE g.id = ?
            """,
            (current_user, group_id),
        ).fetchone()
    finally:
        conn.close()
    return {"status": "ok", "group": dict(row)}


@router.get("/api/groups/{group_id:int}")
def get_group_detail(
    group_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        group_row = conn.execute(
            """
            SELECT g.id, g.name, g.description, g.category, g.parent_group_id, g.owner,
                   g.banner_data, g.avatar_data, g.post_permission, g.slowmode_seconds, g.created_at,
                   u.public_key AS wrapped_by_public_key
            FROM groups g
            LEFT JOIN users u ON u.username = ?
            WHERE g.id = ?
            """,
            (membership["wrapped_by"], group_id),
        ).fetchone()
        members = conn.execute(
            """
            SELECT gm.username, gm.role, gm.status, gm.muted_until, gm.joined_at,
                   u.handle, u.display_name, u.avatar, u.public_key
            FROM group_members gm
            JOIN users u ON u.username = gm.username
            WHERE gm.group_id = ?
            ORDER BY CASE gm.status WHEN 'active' THEN 0 ELSE 1 END,
                     CASE gm.role WHEN 'owner' THEN 0 WHEN 'admin' THEN 1 ELSE 2 END,
                     LOWER(gm.username) ASC
            """,
            (group_id,),
        ).fetchall()
        subgroups = conn.execute(
            """
            SELECT g.id, g.name, g.category, g.post_permission
            FROM groups g
            JOIN group_members gm ON gm.group_id = g.id
            WHERE g.parent_group_id = ? AND gm.username = ? AND gm.status = 'active'
            ORDER BY LOWER(g.name) ASC
            """,
            (group_id, current_user),
        ).fetchall()
    finally:
        conn.close()
    return {
        "group": {
            **dict(group_row),
            "my_role": membership["role"],
            "wrapped_group_key": membership["wrapped_group_key"],
            "wrap_iv": membership["wrap_iv"],
            "wrapped_by": membership["wrapped_by"],
        },
        "members": [dict(m) for m in members],
        "subgroups": [dict(s) for s in subgroups],
    }


@router.put("/api/groups/{group_id:int}")
def update_group_settings(
    group_id: int,
    payload: UpdateGroupRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["role"] not in ("owner", "admin"):
            raise HTTPException(status_code=403, detail="Only Owner or Admin can edit group settings")
        if payload.post_permission is not None and membership["role"] != "owner":
            raise HTTPException(status_code=403, detail="Only the group Owner can change who can message")

        updates: list[str] = []
        params: list = []
        changed_fields: list[str] = []
        if payload.name is not None:
            updates.append("name = ?")
            params.append(payload.name)
            changed_fields.append("name")
        if payload.description is not None:
            updates.append("description = ?")
            params.append(payload.description)
            changed_fields.append("description")
        if payload.category is not None:
            updates.append("category = ?")
            params.append(payload.category)
            changed_fields.append("category")
        if payload.post_permission is not None:
            updates.append("post_permission = ?")
            params.append(payload.post_permission)
            changed_fields.append(f"post_permission={payload.post_permission}")
        if payload.slowmode_seconds is not None:
            updates.append("slowmode_seconds = ?")
            params.append(payload.slowmode_seconds)
            changed_fields.append(f"slowmode={payload.slowmode_seconds}s")
        if payload.banner_data is not None:
            updates.append("banner_data = ?")
            params.append(payload.banner_data)
            changed_fields.append("banner")
        if payload.avatar_data is not None:
            updates.append("avatar_data = ?")
            params.append(payload.avatar_data)
            changed_fields.append("avatar")

        if updates:
            params.append(group_id)
            with conn:
                conn.execute(f"UPDATE groups SET {', '.join(updates)} WHERE id = ?", params)  # nosec B608 - static column names
                _log_group_audit(
                    conn,
                    group_id,
                    "banner_updated" if changed_fields == ["banner"] else "settings_updated",
                    current_user,
                    details=", ".join(changed_fields),
                )
    finally:
        conn.close()
    return {"status": "ok", "updated": changed_fields}


@router.post("/api/groups/{group_id:int}/members")
async def add_group_member(
    group_id: int,
    payload: AddGroupMemberRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["role"] not in ("owner", "admin"):
            raise HTTPException(status_code=403, detail="Only Owner or Admin can add members")
        if payload.role == "admin" and membership["role"] != "owner":
            raise HTTPException(status_code=403, detail="Only the group Owner can assign Admin role")

        target_row = conn.execute(
            "SELECT username FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (payload.username, payload.username),
        ).fetchone()
        if target_row is None:
            raise HTTPException(status_code=404, detail="User not found")
        target_username = target_row["username"]

        existing = conn.execute(
            "SELECT status FROM group_members WHERE group_id = ? AND username = ?",
            (group_id, target_username),
        ).fetchone()
        if existing is not None and existing["status"] == "active":
            raise HTTPException(status_code=409, detail="User is already a member of this group")

        with conn:
            conn.execute(
                """
                INSERT OR REPLACE INTO group_members (
                    group_id, username, role, status, wrapped_group_key, wrap_iv, wrapped_by
                )
                VALUES (?, ?, ?, 'pending', ?, ?, ?)
                """,
                (group_id, target_username, payload.role, payload.wrapped_group_key, payload.wrap_iv, current_user),
            )
            _log_group_audit(conn, group_id, "member_invited", current_user, target_user=target_username, details=f"role={payload.role}")
    finally:
        conn.close()
    await manager.send_personal_json(
        target_username,
        {
            "type": "group_invite",
            "group_id": group_id,
            "group_name": membership["name"],
            "invited_by": current_user,
            "role": payload.role,
        },
    )
    return {"status": "ok", "username": target_username, "role": payload.role, "invite_status": "pending"}


@router.post("/api/groups/{group_id:int}/invites/respond")
async def respond_to_group_invite(
    group_id: int,
    payload: RespondGroupInviteRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        invite = conn.execute(
            """
            SELECT gm.role, g.name
            FROM group_members gm
            JOIN groups g ON g.id = gm.group_id
            WHERE gm.group_id = ? AND gm.username = ? AND gm.status = 'pending'
            """,
            (group_id, current_user),
        ).fetchone()
        if invite is None:
            raise HTTPException(status_code=404, detail="Pending group invite not found")
        with conn:
            if payload.accept:
                conn.execute(
                    """
                    UPDATE group_members
                    SET status = 'active', joined_at = CURRENT_TIMESTAMP
                    WHERE group_id = ? AND username = ?
                    """,
                    (group_id, current_user),
                )
                _log_group_audit(conn, group_id, "invite_accepted", current_user)
            else:
                conn.execute(
                    "DELETE FROM group_members WHERE group_id = ? AND username = ? AND status = 'pending'",
                    (group_id, current_user),
                )
                _log_group_audit(conn, group_id, "invite_rejected", current_user)
        members = _group_member_usernames(conn, group_id)
    finally:
        conn.close()
    for member_user in members:
        await manager.send_personal_json(member_user, {"type": "group_updated", "group_id": group_id})
    return {"status": "ok", "accepted": payload.accept, "group_id": group_id}


@router.put("/api/groups/{group_id:int}/members/{username}/role")
def update_member_role(
    group_id: int,
    username: str,
    payload: UpdateGroupRoleRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    target = normalize_handle(username)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["role"] != "owner":
            raise HTTPException(status_code=403, detail="Only the group Owner can change roles")
        if target == membership["owner"]:
            raise HTTPException(status_code=400, detail="Cannot change Owner role")
        with conn:
            cur = conn.execute(
                "UPDATE group_members SET role = ? WHERE group_id = ? AND username = ?",
                (payload.role, group_id, target),
            )
            if cur.rowcount == 0:
                raise HTTPException(status_code=404, detail="Member not found")
            _log_group_audit(conn, group_id, "role_changed", current_user, target_user=target, details=f"role={payload.role}")
    finally:
        conn.close()
    return {"status": "ok", "username": target, "role": payload.role}


@router.post("/api/groups/{group_id:int}/members/{username}/mute")
def mute_group_member(
    group_id: int,
    username: str,
    payload: MuteGroupMemberRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    target = normalize_handle(username)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["role"] not in ("owner", "admin"):
            raise HTTPException(status_code=403, detail="Only Owner or Admin can mute members")
        if target == membership["owner"]:
            raise HTTPException(status_code=403, detail="Cannot mute the group Owner")
        muted_until = (
            (datetime.now(timezone.utc) + timedelta(minutes=payload.minutes)).strftime("%Y-%m-%d %H:%M:%S")
            if payload.minutes > 0
            else None
        )
        with conn:
            cur = conn.execute(
                "UPDATE group_members SET muted_until = ? WHERE group_id = ? AND username = ?",
                (muted_until, group_id, target),
            )
            if cur.rowcount == 0:
                raise HTTPException(status_code=404, detail="Member not found")
            _log_group_audit(
                conn,
                group_id,
                "member_muted",
                current_user,
                target_user=target,
                details=f"minutes={payload.minutes}",
            )
    finally:
        conn.close()
    return {"status": "ok", "username": target, "muted_until": muted_until}


@router.delete("/api/groups/{group_id:int}/members/{username}")
def remove_group_member(
    group_id: int,
    username: str,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    target = normalize_handle(username)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if target != current_user and membership["role"] not in ("owner", "admin"):
            raise HTTPException(status_code=403, detail="Only Owner or Admin can remove members")
        if target == membership["owner"]:
            raise HTTPException(status_code=400, detail="Owner cannot leave without deleting the group")
        with conn:
            cur = conn.execute(
                "DELETE FROM group_members WHERE group_id = ? AND username = ?",
                (group_id, target),
            )
            if cur.rowcount == 0:
                raise HTTPException(status_code=404, detail="Member not found")
            _log_group_audit(conn, group_id, "member_removed", current_user, target_user=target)
    finally:
        conn.close()
    return {"status": "ok", "removed": target}


@router.delete("/api/groups/{group_id:int}")
def delete_group(
    group_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["role"] != "owner":
            raise HTTPException(status_code=403, detail="Only the group Owner can delete the group")
        # Collect entire subtree of subgroups recursively
        to_delete = [group_id]
        queue = [group_id]
        while queue:
            gid = queue.pop(0)
            children = [
                r["id"]
                for r in conn.execute("SELECT id FROM groups WHERE parent_group_id = ?", (gid,)).fetchall()
            ]
            for cid in children:
                to_delete.append(cid)
                queue.append(cid)
        with conn:
            for gid in to_delete:
                conn.execute("DELETE FROM group_audit_logs WHERE group_id = ?", (gid,))
                conn.execute("DELETE FROM group_messages WHERE group_id = ?", (gid,))
                conn.execute("DELETE FROM group_members WHERE group_id = ?", (gid,))
                conn.execute("DELETE FROM groups WHERE id = ?", (gid,))
    finally:
        conn.close()
    return {"status": "deleted", "deleted_group_ids": to_delete}


@router.get("/api/groups/{group_id:int}/messages")
def get_group_messages(
    group_id: int,
    after_id: int = Query(default=0, ge=0),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        _require_group_member(conn, group_id, current_user)
        with conn:
            conn.execute(
                "DELETE FROM group_messages WHERE group_id = ? AND expires_at IS NOT NULL AND expires_at <= CURRENT_TIMESTAMP",
                (group_id,),
            )
        rows = conn.execute(
            """
            SELECT id, group_id, sender, ciphertext, iv, is_media, edited, pinned,
                   reply_to_id, reactions_json, expires_at, timestamp
            FROM group_messages
            WHERE group_id = ? AND id > ? AND deleted_at IS NULL
              AND (expires_at IS NULL OR expires_at > CURRENT_TIMESTAMP)
            ORDER BY id ASC
            LIMIT 400
            """,
            (group_id, after_id),
        ).fetchall()
    finally:
        conn.close()
    return {"messages": [_serialize_group_message(r) for r in rows]}


@router.post("/api/groups/{group_id:int}/messages")
async def send_group_message(
    group_id: int,
    payload: SendGroupMessageRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("group_msg_send", current_user, limit=120, window_seconds=60)
    is_media_flag = bool(payload.is_media) or len(payload.ciphertext) > 8192
    if len(payload.ciphertext) > MAX_CIPHERTEXT_CHARS:
        raise HTTPException(status_code=413, detail="Payload too large")

    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["muted_until"]:
            muted_dt = datetime.strptime(membership["muted_until"], "%Y-%m-%d %H:%M:%S").replace(tzinfo=timezone.utc)
            if muted_dt > datetime.now(timezone.utc):
                raise HTTPException(status_code=403, detail=f"You are muted until {membership['muted_until']} UTC")

        if membership["post_permission"] == "admins_only" and membership["role"] not in ("owner", "admin"):
            raise HTTPException(status_code=403, detail="Only group Owners and Admins can send messages here")

        slow = int(membership["slowmode_seconds"] or 0)
        if slow > 0 and membership["role"] == "member":
            last_row = conn.execute(
                "SELECT timestamp FROM group_messages WHERE group_id = ? AND sender = ? ORDER BY id DESC LIMIT 1",
                (group_id, current_user),
            ).fetchone()
            if last_row and last_row["timestamp"]:
                last_dt = datetime.strptime(last_row["timestamp"], "%Y-%m-%d %H:%M:%S").replace(tzinfo=timezone.utc)
                diff = (datetime.now(timezone.utc) - last_dt).total_seconds()
                if diff < slow:
                    raise HTTPException(status_code=429, detail=f"Slowmode active: wait {int(slow - diff) + 1}s")

        if not enforce_storage_limits(conn):
            raise HTTPException(status_code=507, detail="Server storage limit reached")

        exp_sec = _safe_int(payload.expires_in_seconds) if payload.expires_in_seconds else 0
        with conn:
            if exp_sec > 0:
                cur = conn.execute(
                    """
                    INSERT INTO group_messages (group_id, sender, ciphertext, iv, is_media, reply_to_id, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?, datetime('now', ?))
                    """,
                    (group_id, current_user, payload.ciphertext, payload.iv, 1 if is_media_flag else 0, payload.reply_to_id, f"+{exp_sec} seconds"),
                )
            else:
                cur = conn.execute(
                    """
                    INSERT INTO group_messages (group_id, sender, ciphertext, iv, is_media, reply_to_id)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    (group_id, current_user, payload.ciphertext, payload.iv, 1 if is_media_flag else 0, payload.reply_to_id),
                )
            msg_id = cur.lastrowid
            _log_group_audit(conn, group_id, "msg_sent", current_user, message_id=msg_id)
        row = conn.execute(
            """
            SELECT id, group_id, sender, ciphertext, iv, is_media, edited, pinned,
                   reply_to_id, reactions_json, expires_at, timestamp
            FROM group_messages WHERE id = ?
            """,
            (msg_id,),
        ).fetchone()
        members = _group_member_usernames(conn, group_id)
    finally:
        conn.close()

    msg_dict = _serialize_group_message(row)
    outbound = {"type": "group_message", "message": msg_dict}
    for member in members:
        await manager.send_personal_json(member, outbound)
    return {"status": "ok", "message": msg_dict}


@router.delete("/api/groups/{group_id:int}/messages/{message_id:int}")
async def delete_group_message(
    group_id: int,
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        row = conn.execute(
            "SELECT id, sender, deleted_at FROM group_messages WHERE id = ? AND group_id = ?",
            (message_id, group_id),
        ).fetchone()
        if row is None or row["deleted_at"] is not None:
            return {"status": "ok", "id": message_id}

        orig_sender = row["sender"]
        is_owner = membership["role"] == "owner"
        is_admin = membership["role"] == "admin"
        if orig_sender != current_user:
            if not (is_owner or (is_admin and orig_sender != membership["owner"])):
                raise HTTPException(status_code=403, detail="Insufficient permissions to delete this message")

        with conn:
            conn.execute(
                """
                UPDATE group_messages
                SET ciphertext = '', deleted_by = ?, deleted_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """,
                (current_user, message_id),
            )
            _log_group_audit(
                conn,
                group_id,
                "msg_deleted",
                current_user,
                target_user=orig_sender,
                message_id=message_id,
                details="moderator_delete" if orig_sender != current_user else "self_delete",
            )
        members = _group_member_usernames(conn, group_id)
    finally:
        conn.close()

    event = {"type": "group_message_deleted", "group_id": group_id, "id": message_id, "deleted_by": current_user}
    for member in members:
        await manager.send_personal_json(member, event)
    return {"status": "ok", "id": message_id}


@router.post("/api/groups/{group_id:int}/messages/{message_id:int}/pin")
async def pin_group_message(
    group_id: int,
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["role"] not in ("owner", "admin"):
            raise HTTPException(status_code=403, detail="Only Owner or Admin can pin group messages")
        row = conn.execute(
            "SELECT id, pinned FROM group_messages WHERE id = ? AND group_id = ? AND deleted_at IS NULL",
            (message_id, group_id),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Message not found")
        new_pin = 0 if row["pinned"] else 1
        with conn:
            conn.execute("UPDATE group_messages SET pinned = ? WHERE id = ?", (new_pin, message_id))
            _log_group_audit(conn, group_id, "msg_pinned", current_user, message_id=message_id, details=f"pinned={bool(new_pin)}")
        members = _group_member_usernames(conn, group_id)
    finally:
        conn.close()

    event = {"type": "group_message_pinned", "group_id": group_id, "id": message_id, "pinned": bool(new_pin)}
    for member in members:
        await manager.send_personal_json(member, event)
    return {"status": "ok", "pinned": bool(new_pin)}


@router.post("/api/groups/{group_id:int}/messages/{message_id:int}/react")
async def react_group_message(
    group_id: int,
    message_id: int,
    payload: ReactRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        _require_group_member(conn, group_id, current_user)
        row = conn.execute(
            "SELECT id, reactions_json FROM group_messages WHERE id = ? AND group_id = ? AND deleted_at IS NULL",
            (message_id, group_id),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Message not found")
        reactions = _parse_reactions(row["reactions_json"])
        users = reactions.get(payload.emoji, [])
        if current_user in users:
            users = [u for u in users if u != current_user]
        else:
            users.append(current_user)
        if users:
            reactions[payload.emoji] = users
        else:
            reactions.pop(payload.emoji, None)
        with conn:
            conn.execute("UPDATE group_messages SET reactions_json = ? WHERE id = ?", (json.dumps(reactions), message_id))
        members = _group_member_usernames(conn, group_id)
    finally:
        conn.close()

    event = {"type": "group_message_reaction", "group_id": group_id, "id": message_id, "reactions": reactions}
    for member in members:
        await manager.send_personal_json(member, event)
    return {"status": "ok", "reactions": reactions}


@router.get("/api/groups/{group_id:int}/audit-logs")
def get_group_audit_logs(
    group_id: int,
    limit: int = Query(default=100, ge=1, le=300),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        membership = _require_group_member(conn, group_id, current_user)
        if membership["role"] not in ("owner", "admin"):
            raise HTTPException(status_code=403, detail="Only group Owner or Admin can view monitoring logs")
        rows = conn.execute(
            """
            SELECT id, group_id, action, actor, target_user, message_id, details, created_at
            FROM group_audit_logs
            WHERE group_id = ?
            ORDER BY id DESC
            LIMIT ?
            """,
            (group_id, limit),
        ).fetchall()
    finally:
        conn.close()
    return {"logs": [dict(r) for r in rows]}
