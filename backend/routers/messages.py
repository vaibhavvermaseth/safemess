"""Encrypted message REST endpoints and real-time WebSocket relay router."""

import json
from datetime import datetime, timedelta, timezone
from typing import Optional

from fastapi import APIRouter, Header, HTTPException, Query, Request, WebSocket, WebSocketDisconnect

from config import MAX_CIPHERTEXT_CHARS
from db import (
    _ack_delivered_in_db,
    _is_blocked,
    _is_pair_authorized,
    _mark_seen_in_db,
    _parse_reactions,
    _safe_int,
    _serialize_message,
    _toggle_pin_in_db,
    _toggle_reaction_in_db,
    enforce_storage_limits,
    get_db_connection,
    get_username_for_token,
    purge_expired_messages,
    require_auth_user,
)
from schemas import EditMessageRequest, MarkSeenRequest, ReactRequest, ScheduleMessageRequest, SendMessageRequest
from security import get_client_ip, normalize_handle, rate_limiter, record_audit_event, validate_base64_blob
from ws_manager import manager

router = APIRouter()


@router.get("/api/messages/{message_id:int}/info")
def get_message_info(
    request: Request,
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_info", current_user, limit=60, window_seconds=60)
    conn = get_db_connection()
    try:
        purge_expired_messages(conn)
        row = conn.execute(
            """
            SELECT id, sender, recipient, edited, is_media, delivered_at, seen_at,
                   reactions_json, pinned, reply_to_id, expires_at, timestamp
            FROM messages WHERE id = ?
            """,
            (message_id,),
        ).fetchone()
        if row is None or current_user not in (row["sender"], row["recipient"]):
            if row is not None:
                record_audit_event(conn, "idor_msg_info", current_user, get_client_ip(request), "denied", f"id={message_id}")
            raise HTTPException(status_code=404, detail="Message not found")
    finally:
        conn.close()
    return {
        "id": row["id"],
        "sender": row["sender"],
        "recipient": row["recipient"],
        "sent_at": row["timestamp"],
        "delivered_at": row["delivered_at"],
        "seen_at": row["seen_at"],
        "edited": bool(row["edited"]),
        "is_media": bool(row["is_media"]),
        "pinned": bool(row["pinned"]),
        "reply_to_id": row["reply_to_id"],
        "expires_at": row["expires_at"],
        "reactions": _parse_reactions(row["reactions_json"]),
    }


@router.get("/api/messages/{user1}/{user2}")
def get_message_history(
    request: Request,
    user1: str,
    user2: str,
    after_id: int = Query(default=0, ge=0),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_hist", current_user, limit=120, window_seconds=60)
    u1 = normalize_handle(user1)
    u2 = normalize_handle(user2)
    if not u1 or not u2:
        raise HTTPException(status_code=400, detail="Both usernames must be non-empty")
    if current_user not in (u1, u2):
        conn = get_db_connection()
        try:
            record_audit_event(conn, "idor_history", current_user, get_client_ip(request), "denied", f"{u1}:{u2}")
        finally:
            conn.close()
        raise HTTPException(status_code=403, detail="Not authorized to read this conversation")

    conn = get_db_connection()
    try:
        if _is_blocked(conn, u1, u2):
            raise HTTPException(status_code=403, detail="Conversation unavailable")
        purge_expired_messages(conn)
        rows = conn.execute(
            """
            SELECT id, sender, recipient, ciphertext, iv, edited, is_media,
                   delivered_at, seen_at, reactions_json, pinned, reply_to_id, expires_at, timestamp
            FROM messages
            WHERE ((sender = ? AND recipient = ?)
               OR (sender = ? AND recipient = ?))
              AND id > ?
              AND (expires_at IS NULL OR expires_at > CURRENT_TIMESTAMP)
            ORDER BY timestamp ASC, id ASC
            """,
            (u1, u2, u2, u1, after_id),
        ).fetchall()
        now_str = conn.execute("SELECT CURRENT_TIMESTAMP AS ts").fetchone()["ts"]
        with conn:
            conn.execute(
                """
                UPDATE messages
                SET delivered_at = COALESCE(delivered_at, ?)
                WHERE recipient = ? AND sender = ? AND delivered_at IS NULL
                """,
                (now_str, current_user, u2 if current_user == u1 else u1),
            )
    finally:
        conn.close()

    return {"messages": [_serialize_message(row) for row in rows]}


async def _store_and_dispatch_message(
    sender: str,
    recipient: str,
    ciphertext: str,
    iv: str,
    is_media: bool = False,
    reply_to_id: Optional[int] = None,
    client_msg_id: Optional[str] = None,
    expires_in_seconds: Optional[int] = None,
) -> dict:
    """Validates, stores (deduplicated by client_msg_id), and fans out a message over WebSockets."""
    cleaned_recipient = normalize_handle(recipient)
    try:
        cleaned_cipher = validate_base64_blob(ciphertext, min_bytes=16, max_bytes=6_291_456, field_name="ciphertext")
        cleaned_iv = validate_base64_blob(iv, min_bytes=12, max_bytes=12, field_name="iv")
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc

    is_media_flag = bool(is_media) or len(cleaned_cipher) > 8192

    if reply_to_id is not None:
        try:
            reply_to_id = int(reply_to_id)
        except Exception:
            reply_to_id = None

    if not cleaned_recipient:
        raise HTTPException(status_code=400, detail="Missing recipient")

    if len(cleaned_cipher) > MAX_CIPHERTEXT_CHARS:
        raise HTTPException(status_code=413, detail="Payload too large (max 8 MB encrypted)")

    conn = get_db_connection()
    try:
        rec_row = conn.execute(
            "SELECT username FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (cleaned_recipient, cleaned_recipient),
        ).fetchone()
        if rec_row is None:
            raise HTTPException(status_code=404, detail="Recipient not found")
        target_username = rec_row["username"]

        if _is_blocked(conn, sender, target_username):
            raise HTTPException(status_code=403, detail="Unable to deliver message — user blocked")
        if not _is_pair_authorized(conn, sender, target_username):
            raise HTTPException(status_code=403, detail="Add this user by @username before messaging")
        if not enforce_storage_limits(conn):
            raise HTTPException(status_code=507, detail="Server storage limit (10 GB) reached")

        resolved_client_msg_id = (client_msg_id or "").strip() or f"{sender}:{cleaned_iv}"
        exp_sec = _safe_int(expires_in_seconds) if expires_in_seconds is not None else 0
        if exp_sec < 0 or exp_sec > 2_592_000:
            raise HTTPException(status_code=400, detail="Invalid disappearing message timer")
        with conn:
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (sender, target_username),
            )
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (target_username, sender),
            )
            if exp_sec > 0:
                cursor = conn.execute(
                    """
                    INSERT OR IGNORE INTO messages (
                        sender, recipient, ciphertext, iv, is_media, reply_to_id, client_msg_id, expires_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, datetime('now', ?))
                    """,
                    (
                        sender,
                        target_username,
                        cleaned_cipher,
                        cleaned_iv,
                        1 if is_media_flag else 0,
                        reply_to_id,
                        resolved_client_msg_id,
                        f"+{exp_sec} seconds",
                    ),
                )
            else:
                cursor = conn.execute(
                    """
                    INSERT OR IGNORE INTO messages (sender, recipient, ciphertext, iv, is_media, reply_to_id, client_msg_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        sender,
                        target_username,
                        cleaned_cipher,
                        cleaned_iv,
                        1 if is_media_flag else 0,
                        reply_to_id,
                        resolved_client_msg_id,
                    ),
                )
            msg_id = cursor.lastrowid
            if not msg_id:
                existing_row = conn.execute(
                    "SELECT id FROM messages WHERE client_msg_id = ?",
                    (resolved_client_msg_id,),
                ).fetchone()
                msg_id = existing_row["id"] if existing_row else 0
        row = conn.execute(
            """
            SELECT id, sender, recipient, ciphertext, iv, edited, is_media,
                   delivered_at, seen_at, reactions_json, pinned, reply_to_id, expires_at, timestamp
            FROM messages WHERE id = ?
            """,
            (msg_id,),
        ).fetchone()
    finally:
        conn.close()

    outbound = {
        "type": "message",
        **_serialize_message(row),
    }

    if target_username != sender:
        await manager.send_personal_json(target_username, outbound)

    await manager.send_personal_json(
        sender,
        {
            **outbound,
            "type": "ack",
        },
    )
    return outbound


async def flush_due_scheduled_messages() -> int:
    """Delivers any due scheduled messages from SQLite and pushes WS events."""
    conn = get_db_connection()
    delivered: list[tuple[int, str, str, dict]] = []
    try:
        due_rows = conn.execute(
            """
            SELECT id, sender, recipient, ciphertext, iv, is_media, reply_to_id, expires_in_seconds
            FROM scheduled_messages
            WHERE status = 'pending' AND scheduled_for <= CURRENT_TIMESTAMP
            ORDER BY scheduled_for ASC, id ASC
            LIMIT 50
            """
        ).fetchall()
        if not due_rows:
            return 0
        with conn:
            for item in due_rows:
                sched_id = int(item["id"])
                sender = item["sender"]
                target_username = item["recipient"]
                if _is_blocked(conn, sender, target_username) or not _is_pair_authorized(conn, sender, target_username):
                    conn.execute("UPDATE scheduled_messages SET status = 'cancelled' WHERE id = ?", (sched_id,))
                    continue
                exp_sec = _safe_int(item["expires_in_seconds"]) if item["expires_in_seconds"] is not None else 0
                c_msg_id = f"sched:{sched_id}:{sender}"
                if exp_sec > 0:
                    cur = conn.execute(
                        """
                        INSERT OR IGNORE INTO messages (
                            sender, recipient, ciphertext, iv, is_media, reply_to_id, client_msg_id, expires_at
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?, datetime('now', ?))
                        """,
                        (
                            sender,
                            target_username,
                            item["ciphertext"],
                            item["iv"],
                            int(item["is_media"]),
                            item["reply_to_id"],
                            c_msg_id,
                            f"+{exp_sec} seconds",
                        ),
                    )
                else:
                    cur = conn.execute(
                        """
                        INSERT OR IGNORE INTO messages (
                            sender, recipient, ciphertext, iv, is_media, reply_to_id, client_msg_id
                        )
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                        (
                            sender,
                            target_username,
                            item["ciphertext"],
                            item["iv"],
                            int(item["is_media"]),
                            item["reply_to_id"],
                            c_msg_id,
                        ),
                    )
                msg_id = cur.lastrowid
                if not msg_id:
                    existing = conn.execute("SELECT id FROM messages WHERE client_msg_id = ?", (c_msg_id,)).fetchone()
                    msg_id = existing["id"] if existing else 0
                conn.execute("UPDATE scheduled_messages SET status = 'sent' WHERE id = ?", (sched_id,))
                if msg_id:
                    msg_row = conn.execute(
                        """
                        SELECT id, sender, recipient, ciphertext, iv, edited, is_media,
                               delivered_at, seen_at, reactions_json, pinned, reply_to_id, expires_at, timestamp
                        FROM messages WHERE id = ?
                        """,
                        (msg_id,),
                    ).fetchone()
                    if msg_row is not None:
                        delivered.append((sched_id, sender, target_username, _serialize_message(msg_row)))
    finally:
        conn.close()

    for sched_id, sender, target_username, msg_dict in delivered:
        outbound = {"type": "message", **msg_dict}
        if target_username != sender:
            await manager.send_personal_json(target_username, outbound)
        await manager.send_personal_json(
            sender,
            {"type": "scheduled_sent", "scheduled_id": sched_id, "message": msg_dict},
        )
    return len(delivered)


@router.post("/api/messages/send")
async def send_message_http(
    payload: SendMessageRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_send", current_user, limit=120, window_seconds=60)
    outbound = await _store_and_dispatch_message(
        sender=current_user,
        recipient=payload.recipient,
        ciphertext=payload.ciphertext,
        iv=payload.iv,
        is_media=payload.is_media,
        reply_to_id=payload.reply_to_id,
        client_msg_id=payload.client_msg_id,
        expires_in_seconds=payload.expires_in_seconds,
    )
    return {"status": "ok", "message": outbound}


@router.post("/api/messages/schedule")
async def schedule_message(
    payload: ScheduleMessageRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_schedule", current_user, limit=60, window_seconds=300)

    due_dt = datetime.strptime(payload.scheduled_for, "%Y-%m-%d %H:%M:%S").replace(tzinfo=timezone.utc)
    now_utc = datetime.now(timezone.utc)
    if due_dt < now_utc - timedelta(seconds=60):
        raise HTTPException(status_code=400, detail="Scheduled time must be in the future")
    if due_dt > now_utc + timedelta(days=365):
        raise HTTPException(status_code=400, detail="Scheduled time cannot exceed 365 days ahead")

    cleaned_recipient = normalize_handle(payload.recipient)
    is_media_flag = bool(payload.is_media) or len(payload.ciphertext) > 8192
    if len(payload.ciphertext) > MAX_CIPHERTEXT_CHARS:
        raise HTTPException(status_code=413, detail="Payload too large (max 8 MB encrypted)")

    conn = get_db_connection()
    try:
        rec_row = conn.execute(
            "SELECT username FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (cleaned_recipient, cleaned_recipient),
        ).fetchone()
        if rec_row is None:
            raise HTTPException(status_code=404, detail="Recipient not found")
        target_username = rec_row["username"]

        if _is_blocked(conn, current_user, target_username):
            raise HTTPException(status_code=403, detail="Unable to schedule message — user blocked")
        if not _is_pair_authorized(conn, current_user, target_username):
            raise HTTPException(status_code=403, detail="Add this user by @username before messaging")
        if not enforce_storage_limits(conn):
            raise HTTPException(status_code=507, detail="Server storage limit (10 GB) reached")

        with conn:
            cur = conn.execute(
                """
                INSERT INTO scheduled_messages (
                    sender, recipient, ciphertext, iv, is_media, reply_to_id, expires_in_seconds, scheduled_for
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    current_user,
                    target_username,
                    payload.ciphertext,
                    payload.iv,
                    1 if is_media_flag else 0,
                    payload.reply_to_id,
                    payload.expires_in_seconds,
                    payload.scheduled_for,
                ),
            )
            sched_id = cur.lastrowid
        row = conn.execute(
            """
            SELECT id, sender, recipient, ciphertext, iv, is_media, reply_to_id,
                   expires_in_seconds, scheduled_for, status, created_at
            FROM scheduled_messages WHERE id = ?
            """,
            (sched_id,),
        ).fetchone()
    finally:
        conn.close()

    return {"status": "ok", "scheduled": dict(row)}


@router.get("/api/messages/scheduled")
async def list_scheduled_messages(
    peer: Optional[str] = Query(default=None),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    await flush_due_scheduled_messages()
    cleaned_peer = normalize_handle(peer) if peer else None
    conn = get_db_connection()
    try:
        if cleaned_peer:
            rows = conn.execute(
                """
                SELECT id, sender, recipient, ciphertext, iv, is_media, reply_to_id,
                       expires_in_seconds, scheduled_for, status, created_at
                FROM scheduled_messages
                WHERE sender = ? AND LOWER(recipient) = LOWER(?) AND status = 'pending'
                ORDER BY scheduled_for ASC, id ASC
                """,
                (current_user, cleaned_peer),
            ).fetchall()
        else:
            rows = conn.execute(
                """
                SELECT id, sender, recipient, ciphertext, iv, is_media, reply_to_id,
                       expires_in_seconds, scheduled_for, status, created_at
                FROM scheduled_messages
                WHERE sender = ? AND status = 'pending'
                ORDER BY scheduled_for ASC, id ASC
                """,
                (current_user,),
            ).fetchall()
    finally:
        conn.close()
    return {"scheduled": [dict(r) for r in rows]}


@router.delete("/api/messages/scheduled/{scheduled_id:int}")
def cancel_scheduled_message(
    scheduled_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, sender, status FROM scheduled_messages WHERE id = ?",
            (scheduled_id,),
        ).fetchone()
        if row is None or row["sender"] != current_user:
            raise HTTPException(status_code=404, detail="Scheduled message not found")
        if row["status"] != "pending":
            raise HTTPException(status_code=400, detail="Scheduled message is already sent or cancelled")
        with conn:
            conn.execute("UPDATE scheduled_messages SET status = 'cancelled' WHERE id = ?", (scheduled_id,))
    finally:
        conn.close()
    return {"status": "cancelled", "id": scheduled_id}


@router.post("/api/messages/{message_id:int}/ack-delivered")
async def ack_media_delivered(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_ack", current_user, limit=180, window_seconds=60)
    conn = get_db_connection()
    try:
        sender_to_notify, now_str = _ack_delivered_in_db(conn, message_id, current_user)
    finally:
        conn.close()

    if sender_to_notify and sender_to_notify != current_user:
        await manager.send_personal_json(
            sender_to_notify,
            {"type": "message_status", "id": message_id, "delivered_at": now_str},
        )
    return {"status": "ok", "deleted_media_id": message_id}


@router.post("/api/messages/mark-seen")
async def mark_messages_seen(
    payload: MarkSeenRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_seen", current_user, limit=180, window_seconds=60)
    conn = get_db_connection()
    try:
        ids, now_str = _mark_seen_in_db(conn, current_user, payload.peer)
    finally:
        conn.close()
    if ids and payload.peer != current_user:
        await manager.send_personal_json(
            payload.peer,
            {"type": "messages_seen", "peer": current_user, "ids": ids, "seen_at": now_str},
        )
    return {"status": "ok", "ids": ids, "seen_at": now_str}


@router.post("/api/messages/{message_id:int}/react")
async def react_to_message(
    message_id: int,
    payload: ReactRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_react", current_user, limit=120, window_seconds=60)
    conn = get_db_connection()
    try:
        res = _toggle_reaction_in_db(conn, message_id, current_user, payload.emoji)
    finally:
        conn.close()
    if res is None:
        raise HTTPException(status_code=404, detail="Message not found or not authorized")
    event = {"type": "message_reaction", "id": message_id, "reactions": res["reactions"]}
    peer = res["recipient"] if res["sender"] == current_user else res["sender"]
    if peer != current_user:
        await manager.send_personal_json(peer, event)
    return {"status": "ok", **event}


@router.post("/api/messages/{message_id:int}/pin")
async def pin_message(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_pin", current_user, limit=60, window_seconds=60)
    conn = get_db_connection()
    try:
        res = _toggle_pin_in_db(conn, message_id, current_user)
    finally:
        conn.close()
    if res is None:
        raise HTTPException(status_code=404, detail="Message not found or not authorized")
    event = {"type": "message_pinned", "id": message_id, "pinned": res["pinned"]}
    peer = res["recipient"] if res["sender"] == current_user else res["sender"]
    if peer != current_user:
        await manager.send_personal_json(peer, event)
    return {"status": "ok", **event}


@router.put("/api/messages/{message_id:int}")
async def edit_message(
    request: Request,
    message_id: int,
    payload: EditMessageRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_edit", current_user, limit=60, window_seconds=60)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, sender, recipient FROM messages WHERE id = ?",
            (message_id,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Message not found")
        if row["sender"] != current_user:
            record_audit_event(conn, "idor_edit", current_user, get_client_ip(request), "denied", f"id={message_id}")
            raise HTTPException(status_code=403, detail="You can only edit your own messages")

        with conn:
            conn.execute(
                "UPDATE messages SET ciphertext = ?, iv = ?, edited = 1 WHERE id = ?",
                (payload.ciphertext, payload.iv, message_id),
            )
        recipient = row["recipient"]
    finally:
        conn.close()

    event = {
        "type": "message_edited",
        "id": message_id,
        "sender": current_user,
        "recipient": recipient,
        "ciphertext": payload.ciphertext,
        "iv": payload.iv,
        "edited": True,
    }
    if recipient != current_user:
        await manager.send_personal_json(recipient, event)

    return {"status": "ok", **event}


@router.delete("/api/messages/{message_id:int}")
async def delete_message(
    request: Request,
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_del", current_user, limit=60, window_seconds=60)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, sender, recipient FROM messages WHERE id = ?",
            (message_id,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Message not found")
        if row["sender"] != current_user:
            record_audit_event(conn, "idor_delete", current_user, get_client_ip(request), "denied", f"id={message_id}")
            raise HTTPException(status_code=403, detail="You can only delete your own messages")

        with conn:
            conn.execute("DELETE FROM messages WHERE id = ?", (message_id,))
        recipient = row["recipient"]
    finally:
        conn.close()

    event = {
        "type": "message_deleted",
        "id": message_id,
        "sender": current_user,
        "recipient": recipient,
    }
    if recipient != current_user:
        await manager.send_personal_json(recipient, event)

    return {"status": "ok", "id": message_id}


async def _handle_ws_frame(cleaned_user: str, websocket: WebSocket, data: dict) -> None:
    """Dispatches a single validated WebSocket JSON frame."""
    frame_type = data.get("type")
    if frame_type == "ping":
        await websocket.send_json({"type": "pong"})
        return

    if frame_type == "delivered_ack":
        rate_limiter.check("ws_ack", cleaned_user, limit=240, window_seconds=60)
        msg_id = _safe_int(data.get("id"))
        if msg_id > 0:
            conn = get_db_connection()
            try:
                sender_to_notify, now_str = _ack_delivered_in_db(conn, msg_id, cleaned_user)
            finally:
                conn.close()
            if sender_to_notify and sender_to_notify != cleaned_user:
                await manager.send_personal_json(
                    sender_to_notify,
                    {"type": "message_status", "id": msg_id, "delivered_at": now_str},
                )
        return

    if frame_type == "seen_ack":
        rate_limiter.check("ws_ack", cleaned_user, limit=240, window_seconds=60)
        peer = normalize_handle(str(data.get("peer", "")))
        if peer:
            conn = get_db_connection()
            try:
                ids, now_str = _mark_seen_in_db(conn, cleaned_user, peer)
            finally:
                conn.close()
            if ids and peer != cleaned_user:
                await manager.send_personal_json(
                    peer,
                    {"type": "messages_seen", "peer": cleaned_user, "ids": ids, "seen_at": now_str},
                )
        return

    if frame_type == "react":
        rate_limiter.check("ws_react", cleaned_user, limit=120, window_seconds=60)
        msg_id = _safe_int(data.get("id"))
        emoji = str(data.get("emoji", "")).strip()
        if msg_id > 0 and emoji and len(emoji) <= 16:
            conn = get_db_connection()
            try:
                res = _toggle_reaction_in_db(conn, msg_id, cleaned_user, emoji)
            finally:
                conn.close()
            if res is not None:
                ev = {"type": "message_reaction", "id": msg_id, "reactions": res["reactions"]}
                await manager.send_personal_json(res["sender"], ev)
                if res["recipient"] != res["sender"]:
                    await manager.send_personal_json(res["recipient"], ev)
        return

    if frame_type == "pin":
        rate_limiter.check("ws_pin", cleaned_user, limit=60, window_seconds=60)
        msg_id = _safe_int(data.get("id"))
        if msg_id > 0:
            conn = get_db_connection()
            try:
                res = _toggle_pin_in_db(conn, msg_id, cleaned_user)
            finally:
                conn.close()
            if res is not None:
                ev = {"type": "message_pinned", "id": msg_id, "pinned": res["pinned"]}
                await manager.send_personal_json(res["sender"], ev)
                if res["recipient"] != res["sender"]:
                    await manager.send_personal_json(res["recipient"], ev)
        return

    if frame_type == "typing":
        rate_limiter.check("ws_typing", cleaned_user, limit=180, window_seconds=60)
        peer = normalize_handle(str(data.get("recipient", "")))
        if peer and peer != cleaned_user:
            conn = get_db_connection()
            try:
                blocked = _is_blocked(conn, cleaned_user, peer)
            finally:
                conn.close()
            if not blocked:
                await manager.send_personal_json(
                    peer,
                    {
                        "type": "typing",
                        "sender": cleaned_user,
                        "is_typing": bool(data.get("is_typing", False)),
                    },
                )
        return

    try:
        rate_limiter.check("ws_send", cleaned_user, limit=120, window_seconds=60)
        await _store_and_dispatch_message(
            sender=cleaned_user,
            recipient=str(data.get("recipient", "")),
            ciphertext=str(data.get("ciphertext", "")),
            iv=str(data.get("iv", "")),
            is_media=bool(data.get("is_media", False)),
            reply_to_id=data.get("reply_to_id"),
            client_msg_id=data.get("client_msg_id"),
            expires_in_seconds=data.get("expires_in_seconds"),
        )
    except HTTPException as exc:
        await websocket.send_json({"type": "error", "detail": str(exc.detail)})


@router.websocket("/ws/{username}")
async def websocket_endpoint(
    websocket: WebSocket,
    username: str,
    token: Optional[str] = Query(default=None),
    mode: str = Query(default="foreground"),
) -> None:
    cleaned_user = normalize_handle(username)
    auth_user = get_username_for_token(token)
    if not cleaned_user or auth_user != cleaned_user:
        await websocket.close(code=1008, reason="Unauthorized WebSocket connection")
        return

    is_foreground = mode.strip().lower() != "background"
    await manager.connect(cleaned_user, websocket, foreground=is_foreground)
    try:
        while True:
            raw_text = await websocket.receive_text()
            try:
                data = json.loads(raw_text)
            except json.JSONDecodeError:
                await websocket.send_json({"type": "error", "detail": "Invalid JSON payload"})
                continue

            if not isinstance(data, dict):
                await websocket.send_json({"type": "error", "detail": "Invalid JSON frame"})
                continue

            await _handle_ws_frame(cleaned_user, websocket, data)
    except WebSocketDisconnect:
        pass
    except Exception:
        pass
    finally:
        manager.disconnect(cleaned_user, websocket)
