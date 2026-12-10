"""Contacts, @username lookup, key exchange, block/unblock, and user reporting routes."""

from typing import Optional

from fastapi import APIRouter, BackgroundTasks, Header, HTTPException, Query, Request

from db import _is_blocked, _is_pair_authorized, get_db_connection, require_auth_user
from fallback_sync import sync_directory_to_supabase_sync
from schemas import AddContactRequest, BlockUserRequest, ReportUserRequest
from security import get_client_ip, normalize_handle, rate_limiter, record_audit_event, validate_handle
from ws_manager import manager

router = APIRouter()


@router.get("/api/users/check-username")
def check_username_availability(
    request: Request,
    username: str = Query(default="", max_length=40),
    u: str = Query(default="", max_length=40),
) -> dict:
    rate_limiter.check("check_username", get_client_ip(request), limit=60, window_seconds=60)
    ok, norm, reason = validate_handle(username or u)
    if not ok:
        return {"valid": False, "available": False, "handle": norm, "reason": reason}
    conn = get_db_connection()
    try:
        exists = conn.execute(
            "SELECT 1 FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (norm, norm),
        ).fetchone()
    finally:
        conn.close()
    return {
        "valid": True,
        "available": exists is None,
        "handle": norm,
        "reason": None if exists is None else f"@{norm} is already taken",
    }


@router.post("/api/contacts/add")
def add_contact_by_handle(
    payload: AddContactRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("add_contact", current_user, limit=30, window_seconds=60)
    target_handle = payload.resolve_handle()
    conn = get_db_connection()
    try:
        peer_row = conn.execute(
            """
            SELECT username, handle, display_name, public_key, avatar, show_online_status, created_at
            FROM users
            WHERE LOWER(handle) = LOWER(?) OR LOWER(username) = LOWER(?)
            """,
            (target_handle, target_handle),
        ).fetchone()
        if peer_row is None:
            raise HTTPException(status_code=404, detail=f"No user found with @{target_handle}")
        peer_name = peer_row["username"]
        if peer_name == current_user:
            raise HTTPException(status_code=400, detail="You cannot add yourself")
        if _is_blocked(conn, current_user, peer_name):
            raise HTTPException(status_code=403, detail="Unable to add this user")
        with conn:
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (current_user, peer_name),
            )
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (peer_name, current_user),
            )
    finally:
        conn.close()

    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {
        "status": "ok",
        "user": {
            "username": peer_name,
            "handle": peer_row["handle"] or peer_name,
            "display_name": peer_row["display_name"] or "",
            "public_key": peer_row["public_key"],
            "avatar": peer_row["avatar"],
            "created_at": peer_row["created_at"],
            "online": bool(peer_row["show_online_status"]) and manager.is_online(peer_name),
        },
    }


@router.get("/api/contacts/blocked")
def list_blocked_users(
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("blocked_list", current_user, limit=60, window_seconds=60)
    conn = get_db_connection()
    try:
        rows = conn.execute(
            """
            SELECT u.username, u.handle, u.display_name, u.avatar, b.created_at
            FROM blocked_users b
            JOIN users u ON u.username = b.blocked
            WHERE b.blocker = ?
            ORDER BY b.created_at DESC
            """,
            (current_user,),
        ).fetchall()
    finally:
        conn.close()
    return {
        "blocked": [
            {
                "username": r["username"],
                "handle": r["handle"] or r["username"],
                "display_name": r["display_name"] or "",
                "avatar": r["avatar"] or "",
                "created_at": r["created_at"],
            }
            for r in rows
        ]
    }


@router.post("/api/contacts/block")
def block_user(
    request: Request,
    payload: BlockUserRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    ip = get_client_ip(request)
    rate_limiter.check("block_user", current_user, limit=30, window_seconds=300)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT username, handle FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (payload.username, payload.username),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="User not found")
        target = row["username"]
        if target == current_user:
            raise HTTPException(status_code=400, detail="You cannot block yourself")
        with conn:
            conn.execute(
                "INSERT OR IGNORE INTO blocked_users (blocker, blocked) VALUES (?, ?)",
                (current_user, target),
            )
        record_audit_event(conn, "block_user", current_user, ip, "ok", f"target={target}")
    finally:
        conn.close()
    return {"status": "blocked", "username": target, "handle": row["handle"] or target}


@router.delete("/api/contacts/block/{username}")
def unblock_user(
    request: Request,
    username: str,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    ip = get_client_ip(request)
    rate_limiter.check("unblock_user", current_user, limit=30, window_seconds=300)
    cleaned = normalize_handle(username)
    if not cleaned:
        raise HTTPException(status_code=400, detail="Username required")
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT username FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (cleaned, cleaned),
        ).fetchone()
        target = row["username"] if row is not None else cleaned
        with conn:
            conn.execute(
                "DELETE FROM blocked_users WHERE blocker = ? AND blocked = ?",
                (current_user, target),
            )
        record_audit_event(conn, "unblock_user", current_user, ip, "ok", f"target={target}")
    finally:
        conn.close()
    return {"status": "unblocked", "username": target}


@router.post("/api/contacts/report")
def report_user(
    request: Request,
    payload: ReportUserRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    ip = get_client_ip(request)
    rate_limiter.check("report_user", current_user, limit=10, window_seconds=3600)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT username FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (payload.username, payload.username),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="User not found")
        target = row["username"]
        if target == current_user:
            raise HTTPException(status_code=400, detail="You cannot report yourself")
        with conn:
            conn.execute(
                "INSERT INTO user_reports (reporter, reported_user, reason, details) VALUES (?, ?, ?, ?)",
                (current_user, target, payload.reason, payload.details),
            )
            if payload.also_block:
                conn.execute(
                    "INSERT OR IGNORE INTO blocked_users (blocker, blocked) VALUES (?, ?)",
                    (current_user, target),
                )
        record_audit_event(conn, "report_user", current_user, ip, "ok", f"target={target} reason={payload.reason}")
    finally:
        conn.close()
    return {"status": "reported", "username": target, "blocked": bool(payload.also_block)}


@router.get("/api/users/search")
def search_users(
    q: str = Query(default="", max_length=64),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("search", current_user, limit=90, window_seconds=60)
    query = q.strip().lstrip("@").lower()

    conn = get_db_connection()
    try:
        base_sql = """
            SELECT DISTINCT u.username, u.handle, u.display_name, u.avatar, u.show_online_status, u.created_at
            FROM users u
            WHERE u.username != ?
              AND (
                u.username IN (SELECT peer FROM contacts WHERE owner = ?)
                OR u.username IN (SELECT recipient FROM messages WHERE sender = ?)
                OR u.username IN (SELECT sender FROM messages WHERE recipient = ?)
              )
              AND u.username NOT IN (
                SELECT blocked FROM blocked_users WHERE blocker = ?
                UNION
                SELECT blocker FROM blocked_users WHERE blocked = ?
              )
        """
        if query:
            rows = conn.execute(
                base_sql + " AND (LOWER(u.username) LIKE ? OR LOWER(u.handle) LIKE ? OR LOWER(u.display_name) LIKE ?) ORDER BY u.handle ASC LIMIT 50",
                (current_user, current_user, current_user, current_user, current_user, current_user, f"%{query}%", f"%{query}%", f"%{query}%"),
            ).fetchall()
        else:
            rows = conn.execute(
                base_sql + " ORDER BY u.created_at DESC LIMIT 50",
                (current_user, current_user, current_user, current_user, current_user, current_user),
            ).fetchall()
    finally:
        conn.close()

    return {
        "users": [
            {
                "username": row["username"],
                "handle": row["handle"] or row["username"],
                "display_name": row["display_name"] or "",
                "avatar": row["avatar"],
                "created_at": row["created_at"],
                "online": bool(row["show_online_status"]) and manager.is_online(row["username"]),
            }
            for row in rows
        ]
    }


@router.get("/api/users/{username}/public-key")
def get_public_key(
    request: Request,
    username: str,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("pub_key", current_user, limit=60, window_seconds=60)
    cleaned = normalize_handle(username)
    if not cleaned:
        raise HTTPException(status_code=400, detail="Username must not be empty")

    conn = get_db_connection()
    try:
        row = conn.execute(
            """
            SELECT username, handle, display_name, public_key, avatar, show_online_status, created_at
            FROM users
            WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)
            """,
            (cleaned, cleaned),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail=f"User '@{cleaned}' not found")
        target = row["username"]
        if _is_blocked(conn, current_user, target):
            raise HTTPException(status_code=403, detail="Conversation unavailable")
        if not _is_pair_authorized(conn, current_user, target):
            record_audit_event(
                conn,
                "idor_public_key",
                current_user,
                get_client_ip(request),
                "denied",
                f"target={target}",
            )
            raise HTTPException(status_code=403, detail="Add this user by @username before viewing their key")
    finally:
        conn.close()

    return {
        "username": row["username"],
        "handle": row["handle"] or row["username"],
        "display_name": row["display_name"] or "",
        "public_key": row["public_key"],
        "avatar": row["avatar"],
        "online": bool(row["show_online_status"]) and manager.is_online(row["username"]),
        "created_at": row["created_at"],
    }
