"""SQLite persistence, schema migrations, session checks, and message/storage helpers."""

import json
import secrets
import sqlite3
import time
from typing import Optional

from fastapi import HTTPException

from config import DB_PATH, HARD_DB_CAP_BYTES, SOFT_DB_CAP_BYTES
from security import (
    SESSION_REFRESH_THRESHOLD,
    SESSION_TTL_SECONDS,
    ensure_security_tables,
    normalize_handle,
    session_token_hash,
)


def get_db_connection() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH, timeout=15.0, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA busy_timeout = 10000")
    return conn


def _safe_int(value: object, default: int = 0) -> int:
    try:
        return int(value) if value is not None else default
    except (TypeError, ValueError):
        return default


def create_session(conn: sqlite3.Connection, username: str) -> str:
    token = secrets.token_urlsafe(32)
    now = int(time.time())
    expires_at = now + SESSION_TTL_SECONDS
    user_row = conn.execute("SELECT token_version FROM users WHERE username = ?", (username,)).fetchone()
    token_ver = int(user_row["token_version"]) if user_row and user_row["token_version"] else 1
    with conn:
        conn.execute("DELETE FROM sessions WHERE expires_at > 0 AND expires_at <= ?", (now,))
        conn.execute(
            "INSERT INTO sessions (token, username, expires_at, token_version) VALUES (?, ?, ?, ?)",
            (session_token_hash(token), username, expires_at, token_ver),
        )
    return token


def get_username_for_token(token: Optional[str]) -> Optional[str]:
    if not token or len(token) > 256:
        return None
    now = int(time.time())
    tok_hash = session_token_hash(token)
    conn = get_db_connection()
    try:
        row = conn.execute(
            """
            SELECT s.username, s.expires_at, s.token_version AS sess_tv, u.token_version AS user_tv
            FROM sessions s
            JOIN users u ON u.username = s.username
            WHERE s.token = ?
            """,
            (tok_hash,),
        ).fetchone()
        if row is None:
            return None
        expires_at = int(row["expires_at"] or 0)
        if expires_at <= now:
            with conn:
                conn.execute("DELETE FROM sessions WHERE token = ?", (tok_hash,))
            return None
        if int(row["sess_tv"] or 1) != int(row["user_tv"] or 1):
            with conn:
                conn.execute("DELETE FROM sessions WHERE token = ?", (tok_hash,))
            return None
        if expires_at - now < SESSION_REFRESH_THRESHOLD:
            with conn:
                conn.execute(
                    "UPDATE sessions SET expires_at = ? WHERE token = ?",
                    (now + SESSION_TTL_SECONDS, tok_hash),
                )
        return row["username"]
    finally:
        conn.close()


def require_auth_user(authorization: Optional[str]) -> str:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing or invalid Authorization header")
    token = authorization.removeprefix("Bearer ").strip()
    username = get_username_for_token(token)
    if not username:
        raise HTTPException(status_code=401, detail="Invalid or expired session token")
    return username


def _is_pair_authorized(conn: sqlite3.Connection, u1: str, u2: str) -> bool:
    if u1 == u2:
        return True
    row = conn.execute(
        """
        SELECT 1 FROM contacts WHERE (owner = ? AND peer = ?) OR (owner = ? AND peer = ?)
        UNION
        SELECT 1 FROM messages WHERE (sender = ? AND recipient = ?) OR (sender = ? AND recipient = ?)
        LIMIT 1
        """,
        (u1, u2, u2, u1, u1, u2, u2, u1),
    ).fetchone()
    return row is not None


def _is_blocked(conn: sqlite3.Connection, u1: str, u2: str) -> bool:
    if u1 == u2:
        return False
    row = conn.execute(
        """
        SELECT 1 FROM blocked_users
        WHERE (blocker = ? AND blocked = ?) OR (blocker = ? AND blocked = ?)
        LIMIT 1
        """,
        (u1, u2, u2, u1),
    ).fetchone()
    return row is not None


def init_db() -> None:
    conn = get_db_connection()
    try:
        conn.execute("PRAGMA journal_mode = WAL")
        with conn:
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT UNIQUE NOT NULL,
                    password_hash TEXT NOT NULL,
                    public_key TEXT NOT NULL,
                    encrypted_private_key TEXT NOT NULL DEFAULT '',
                    key_salt TEXT NOT NULL DEFAULT '',
                    key_iv TEXT NOT NULL DEFAULT '',
                    avatar TEXT NOT NULL DEFAULT '',
                    uid TEXT NOT NULL DEFAULT '',
                    handle TEXT NOT NULL DEFAULT '',
                    display_name TEXT NOT NULL DEFAULT '',
                    inbox_key TEXT NOT NULL DEFAULT '',
                    token_version INTEGER NOT NULL DEFAULT 1,
                    show_online_status INTEGER NOT NULL DEFAULT 1,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            user_cols = {row["name"] for row in conn.execute("PRAGMA table_info(users)").fetchall()}
            if "password_hash" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN password_hash TEXT NOT NULL DEFAULT ''")
            if "encrypted_private_key" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN encrypted_private_key TEXT NOT NULL DEFAULT ''")
            if "key_salt" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN key_salt TEXT NOT NULL DEFAULT ''")
            if "key_iv" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN key_iv TEXT NOT NULL DEFAULT ''")
            if "avatar" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN avatar TEXT NOT NULL DEFAULT ''")
            if "uid" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
            if "handle" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN handle TEXT NOT NULL DEFAULT ''")
            if "display_name" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN display_name TEXT NOT NULL DEFAULT ''")
            if "inbox_key" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN inbox_key TEXT NOT NULL DEFAULT ''")
            if "token_version" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN token_version INTEGER NOT NULL DEFAULT 1")
            if "show_online_status" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN show_online_status INTEGER NOT NULL DEFAULT 1")

            conn.execute(
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_users_handle ON users (LOWER(handle)) WHERE handle != ''"
            )
            for missing_h in conn.execute("SELECT id, username FROM users WHERE handle = '' OR handle IS NULL").fetchall():
                cleaned = normalize_handle(missing_h["username"])
                conn.execute(
                    "UPDATE users SET handle = ?, uid = ? WHERE id = ?",
                    (cleaned, cleaned, missing_h["id"]),
                )
            for missing_inbox in conn.execute("SELECT id FROM users WHERE inbox_key = '' OR inbox_key IS NULL").fetchall():
                conn.execute("UPDATE users SET inbox_key = ? WHERE id = ?", (secrets.token_hex(16), missing_inbox["id"]))

            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS contacts (
                    owner TEXT NOT NULL,
                    peer TEXT NOT NULL,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (owner, peer)
                )
                """
            )

            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS sessions (
                    token TEXT PRIMARY KEY,
                    username TEXT NOT NULL,
                    expires_at INTEGER NOT NULL DEFAULT 0,
                    token_version INTEGER NOT NULL DEFAULT 1,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            sess_cols = {row["name"] for row in conn.execute("PRAGMA table_info(sessions)").fetchall()}
            if "expires_at" not in sess_cols:
                conn.execute("ALTER TABLE sessions ADD COLUMN expires_at INTEGER NOT NULL DEFAULT 0")
            if "token_version" not in sess_cols:
                conn.execute("ALTER TABLE sessions ADD COLUMN token_version INTEGER NOT NULL DEFAULT 1")
            default_exp = int(time.time()) + SESSION_TTL_SECONDS
            conn.execute("UPDATE sessions SET expires_at = ? WHERE expires_at = 0", (default_exp,))

            legacy_tokens = conn.execute(
                "SELECT token FROM sessions WHERE token NOT LIKE 'sha256:%'"
            ).fetchall()
            conn.executemany(
                "UPDATE sessions SET token = ? WHERE token = ?",
                [(session_token_hash(row["token"]), row["token"]) for row in legacy_tokens],
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS messages (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sender TEXT NOT NULL,
                    recipient TEXT NOT NULL,
                    ciphertext TEXT NOT NULL,
                    iv TEXT NOT NULL,
                    edited INTEGER NOT NULL DEFAULT 0,
                    is_media INTEGER NOT NULL DEFAULT 0,
                    delivered_at DATETIME DEFAULT NULL,
                    seen_at DATETIME DEFAULT NULL,
                    reactions_json TEXT NOT NULL DEFAULT '{}',
                    pinned INTEGER NOT NULL DEFAULT 0,
                    reply_to_id INTEGER DEFAULT NULL,
                    client_msg_id TEXT DEFAULT NULL,
                    expires_at DATETIME DEFAULT NULL,
                    timestamp DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            msg_cols = {row["name"] for row in conn.execute("PRAGMA table_info(messages)").fetchall()}
            if "edited" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN edited INTEGER NOT NULL DEFAULT 0")
            if "is_media" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN is_media INTEGER NOT NULL DEFAULT 0")
            if "delivered_at" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN delivered_at DATETIME DEFAULT NULL")
            if "seen_at" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN seen_at DATETIME DEFAULT NULL")
            if "reactions_json" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN reactions_json TEXT NOT NULL DEFAULT '{}'")
            if "pinned" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
            if "reply_to_id" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN reply_to_id INTEGER DEFAULT NULL")
            if "client_msg_id" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN client_msg_id TEXT DEFAULT NULL")
            if "expires_at" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN expires_at DATETIME DEFAULT NULL")

            conn.execute(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS idx_messages_client_msg_id
                ON messages (client_msg_id) WHERE client_msg_id IS NOT NULL
                """
            )
            conn.execute(
                """
                CREATE INDEX IF NOT EXISTS idx_messages_pair_time
                ON messages (sender, recipient, timestamp, id)
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_messages_recipient_seen ON messages (recipient, sender, seen_at)"
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_messages_expires_at ON messages (expires_at) WHERE expires_at IS NOT NULL"
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_sessions_username ON sessions (username)"
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_contacts_peer ON contacts (peer)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS blocked_users (
                    blocker TEXT NOT NULL,
                    blocked TEXT NOT NULL,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (blocker, blocked)
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_blocked_users_blocked ON blocked_users (blocked)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS scheduled_messages (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sender TEXT NOT NULL,
                    recipient TEXT NOT NULL,
                    ciphertext TEXT NOT NULL,
                    iv TEXT NOT NULL,
                    is_media INTEGER NOT NULL DEFAULT 0,
                    reply_to_id INTEGER DEFAULT NULL,
                    expires_in_seconds INTEGER DEFAULT NULL,
                    scheduled_for DATETIME NOT NULL,
                    status TEXT NOT NULL DEFAULT 'pending',
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_scheduled_due ON scheduled_messages (status, scheduled_for)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS groups (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    description TEXT NOT NULL DEFAULT '',
                    category TEXT NOT NULL DEFAULT 'general',
                    parent_group_id INTEGER DEFAULT NULL,
                    owner TEXT NOT NULL,
                    banner_data TEXT NOT NULL DEFAULT '',
                    avatar_data TEXT NOT NULL DEFAULT '',
                    post_permission TEXT NOT NULL DEFAULT 'everyone',
                    slowmode_seconds INTEGER NOT NULL DEFAULT 0,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_groups_parent ON groups (parent_group_id)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS group_members (
                    group_id INTEGER NOT NULL,
                    username TEXT NOT NULL,
                    role TEXT NOT NULL DEFAULT 'member',
                    status TEXT NOT NULL DEFAULT 'active',
                    wrapped_group_key TEXT NOT NULL,
                    wrap_iv TEXT NOT NULL,
                    wrapped_by TEXT NOT NULL,
                    muted_until DATETIME DEFAULT NULL,
                    joined_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (group_id, username)
                )
                """
            )
            gm_cols = {row["name"] for row in conn.execute("PRAGMA table_info(group_members)").fetchall()}
            if "status" not in gm_cols:
                conn.execute("ALTER TABLE group_members ADD COLUMN status TEXT NOT NULL DEFAULT 'active'")
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_group_members_user ON group_members (username)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS group_messages (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    group_id INTEGER NOT NULL,
                    sender TEXT NOT NULL,
                    ciphertext TEXT NOT NULL,
                    iv TEXT NOT NULL,
                    is_media INTEGER NOT NULL DEFAULT 0,
                    edited INTEGER NOT NULL DEFAULT 0,
                    pinned INTEGER NOT NULL DEFAULT 0,
                    reply_to_id INTEGER DEFAULT NULL,
                    reactions_json TEXT NOT NULL DEFAULT '{}',
                    deleted_by TEXT DEFAULT NULL,
                    deleted_at DATETIME DEFAULT NULL,
                    expires_at DATETIME DEFAULT NULL,
                    timestamp DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_group_msgs_group_time ON group_messages (group_id, timestamp, id)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS group_audit_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    group_id INTEGER NOT NULL,
                    action TEXT NOT NULL,
                    actor TEXT NOT NULL,
                    target_user TEXT DEFAULT NULL,
                    message_id INTEGER DEFAULT NULL,
                    details TEXT NOT NULL DEFAULT '',
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_group_audit_time ON group_audit_logs (group_id, id DESC)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS user_reports (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    reporter TEXT NOT NULL,
                    reported_user TEXT NOT NULL,
                    reason TEXT NOT NULL,
                    details TEXT NOT NULL DEFAULT '',
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS student_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    scope_type TEXT NOT NULL DEFAULT 'personal',
                    scope_id TEXT NOT NULL DEFAULT '',
                    item_type TEXT NOT NULL DEFAULT 'task',
                    title TEXT NOT NULL,
                    details TEXT NOT NULL DEFAULT '',
                    subject_tag TEXT NOT NULL DEFAULT '',
                    assigned_to TEXT DEFAULT NULL,
                    due_at TEXT DEFAULT NULL,
                    completed INTEGER NOT NULL DEFAULT 0,
                    created_by TEXT NOT NULL,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_student_items_scope ON student_items (scope_type, scope_id, id DESC)"
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS marketplace_listings (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    seller TEXT NOT NULL,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL DEFAULT '',
                    category TEXT NOT NULL DEFAULT 'instrument',
                    listing_type TEXT NOT NULL DEFAULT 'sell',
                    price_inr INTEGER NOT NULL DEFAULT 0,
                    rent_period TEXT NOT NULL DEFAULT '',
                    campus TEXT NOT NULL DEFAULT '',
                    image_data TEXT NOT NULL DEFAULT '',
                    status TEXT NOT NULL DEFAULT 'available',
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            conn.execute(
                "CREATE INDEX IF NOT EXISTS idx_marketplace_status_time ON marketplace_listings (status, id DESC)"
            )
            ensure_security_tables(conn)
    finally:
        conn.close()


def _parse_reactions(raw: Optional[str]) -> dict:
    if not raw:
        return {}
    try:
        parsed = json.loads(raw)
        return parsed if isinstance(parsed, dict) else {}
    except Exception:
        return {}


def _serialize_message(row: sqlite3.Row) -> dict:
    keys = row.keys()
    return {
        "id": row["id"],
        "sender": row["sender"],
        "recipient": row["recipient"],
        "ciphertext": row["ciphertext"],
        "iv": row["iv"],
        "edited": bool(row["edited"]),
        "is_media": bool(row["is_media"]),
        "delivered_at": row["delivered_at"],
        "seen_at": row["seen_at"],
        "reactions": _parse_reactions(row["reactions_json"]),
        "pinned": bool(row["pinned"]),
        "reply_to_id": row["reply_to_id"],
        "expires_at": row["expires_at"] if "expires_at" in keys else None,
        "timestamp": row["timestamp"],
    }


def purge_expired_messages(conn: sqlite3.Connection) -> int:
    with conn:
        cur = conn.execute(
            "DELETE FROM messages WHERE expires_at IS NOT NULL AND expires_at <= CURRENT_TIMESTAMP"
        )
        deleted = cur.rowcount or 0
    if deleted > 0:
        conn.execute("PRAGMA incremental_vacuum(500)")
    return deleted


def _toggle_reaction_in_db(conn: sqlite3.Connection, message_id: int, username: str, emoji: str) -> Optional[dict]:
    row = conn.execute(
        "SELECT id, sender, recipient, reactions_json FROM messages WHERE id = ?",
        (message_id,),
    ).fetchone()
    if row is None or username not in (row["sender"], row["recipient"]):
        return None
    reactions = _parse_reactions(row["reactions_json"])
    users = list(reactions.get(emoji, []))
    if username in users:
        users.remove(username)
    else:
        users.append(username)
    if users:
        reactions[emoji] = users
    else:
        reactions.pop(emoji, None)
    with conn:
        conn.execute(
            "UPDATE messages SET reactions_json = ? WHERE id = ?",
            (json.dumps(reactions), message_id),
        )
    return {
        "id": message_id,
        "sender": row["sender"],
        "recipient": row["recipient"],
        "reactions": reactions,
    }


def _toggle_pin_in_db(conn: sqlite3.Connection, message_id: int, username: str) -> Optional[dict]:
    row = conn.execute(
        "SELECT id, sender, recipient, pinned FROM messages WHERE id = ?",
        (message_id,),
    ).fetchone()
    if row is None or username not in (row["sender"], row["recipient"]):
        return None
    new_pinned = 0 if row["pinned"] else 1
    with conn:
        conn.execute("UPDATE messages SET pinned = ? WHERE id = ?", (new_pinned, message_id))
    return {
        "id": message_id,
        "sender": row["sender"],
        "recipient": row["recipient"],
        "pinned": bool(new_pinned),
    }


def _mark_seen_in_db(conn: sqlite3.Connection, viewer: str, peer: str) -> tuple[list[int], str]:
    rows = conn.execute(
        """
        SELECT id FROM messages
        WHERE sender = ? AND recipient = ? AND seen_at IS NULL
        """,
        (peer, viewer),
    ).fetchall()
    ids = [r["id"] for r in rows]
    now_str = conn.execute("SELECT CURRENT_TIMESTAMP AS ts").fetchone()["ts"]
    if ids:
        with conn:
            conn.execute(
                """
                UPDATE messages
                SET seen_at = ?,
                    delivered_at = COALESCE(delivered_at, ?)
                WHERE sender = ? AND recipient = ? AND seen_at IS NULL
                """,
                (now_str, now_str, peer, viewer),
            )
    return ids, now_str


def _ack_delivered_in_db(conn: sqlite3.Connection, message_id: int, recipient: str) -> tuple[Optional[str], Optional[str]]:
    """Marks a message delivered (or deletes delivered media rows + vacuums). Returns (sender, delivered_at)."""
    row = conn.execute(
        "SELECT id, sender, recipient, is_media FROM messages WHERE id = ?",
        (message_id,),
    ).fetchone()
    if row is None or row["recipient"] != recipient:
        return None, None
    now_str = conn.execute("SELECT CURRENT_TIMESTAMP AS ts").fetchone()["ts"]
    sender_name = row["sender"]
    if row["is_media"] == 1:
        with conn:
            conn.execute("DELETE FROM messages WHERE id = ?", (message_id,))
        conn.execute("PRAGMA incremental_vacuum(500)")
    else:
        with conn:
            conn.execute(
                "UPDATE messages SET delivered_at = COALESCE(delivered_at, ?) WHERE id = ?",
                (now_str, message_id),
            )
    return sender_name, now_str


def enforce_storage_limits(conn: sqlite3.Connection) -> bool:
    purge_expired_messages(conn)
    with conn:
        conn.execute(
            "DELETE FROM messages WHERE is_media = 1 AND timestamp < datetime('now', '-14 days')"
        )
    if not DB_PATH.exists():
        return True

    size = DB_PATH.stat().st_size
    if size <= SOFT_DB_CAP_BYTES:
        return True

    prune_queries = (
        "DELETE FROM messages WHERE id IN (SELECT id FROM messages WHERE is_media = 1 ORDER BY id ASC LIMIT 50)",
        "DELETE FROM messages WHERE id IN (SELECT id FROM messages ORDER BY id ASC LIMIT 50)",
    )
    for sql_stmt in prune_queries:
        while DB_PATH.stat().st_size > SOFT_DB_CAP_BYTES:
            with conn:
                cur = conn.execute(sql_stmt)
                if cur.rowcount == 0:
                    break
            conn.execute("PRAGMA incremental_vacuum(2000)")

    return DB_PATH.stat().st_size < HARD_DB_CAP_BYTES


def get_db_size_bytes() -> int:
    return DB_PATH.stat().st_size if DB_PATH.exists() else 0
