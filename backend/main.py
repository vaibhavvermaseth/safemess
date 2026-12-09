import asyncio
import hashlib
import hmac
import json
import re
import secrets
import sqlite3
from contextlib import asynccontextmanager, suppress
from pathlib import Path
from typing import Dict, Optional

from fastapi import BackgroundTasks, FastAPI, Header, HTTPException, Query, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, field_validator
from starlette.websockets import WebSocketState
from fallback_sync import (
    build_client_fallback_config,
    drain_fallback_into_sqlite,
    sync_directory_async,
    sync_directory_to_supabase_sync,
)
from google_auth import google_auth_router

BASE_DIR = Path(__file__).resolve().parent
DB_PATH = BASE_DIR / "chat.db"
FRONTEND_DIR = BASE_DIR.parent / "frontend"
PBKDF2_ITERATIONS = 120_000
SOFT_DB_CAP_BYTES = 5 * 1024 * 1024 * 1024      # 5 GB normal cap
HARD_DB_CAP_BYTES = 10 * 1024 * 1024 * 1024     # 10 GB burst hard cap
MAX_CIPHERTEXT_CHARS = 8 * 1024 * 1024          # 8 MB max single payload


def get_db_connection() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    return conn


def hash_password(password: str) -> str:
    salt = secrets.token_hex(16)
    dk = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt.encode("utf-8"), PBKDF2_ITERATIONS)
    return f"{salt}${dk.hex()}"


def verify_password(password: str, stored_hash: str) -> bool:
    try:
        salt, expected_hex = stored_hash.split("$", 1)
    except ValueError:
        return False
    dk = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt.encode("utf-8"), PBKDF2_ITERATIONS)
    return hmac.compare_digest(dk.hex(), expected_hex)


def session_token_hash(token: str) -> str:
    return "sha256:" + hashlib.sha256(token.encode()).hexdigest()


def create_session(conn: sqlite3.Connection, username: str) -> str:
    token = secrets.token_urlsafe(32)
    with conn:
        conn.execute(
            "INSERT INTO sessions (token, username) VALUES (?, ?)",
            (session_token_hash(token), username),
        )
    return token


def get_username_for_token(token: Optional[str]) -> Optional[str]:
    if not token:
        return None
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT username FROM sessions WHERE token = ?",
            (session_token_hash(token),),
        ).fetchone()
        return row["username"] if row else None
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


def _generate_unique_uid(conn: sqlite3.Connection, username: str = "") -> str:
    slug = re.sub(r"[^a-z0-9]", "", username.lower())[:12] or "user"
    for _ in range(30):
        digits = "".join(secrets.choice("0123456789") for _ in range(4))
        uid = f"{slug}-{digits}"
        exists = conn.execute("SELECT 1 FROM users WHERE LOWER(uid) = LOWER(?)", (uid,)).fetchone()
        if exists is None:
            return uid
    return f"{slug}-{secrets.token_hex(2)}"


def init_db() -> None:
    conn = get_db_connection()
    try:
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
            if "inbox_key" not in user_cols:
                conn.execute("ALTER TABLE users ADD COLUMN inbox_key TEXT NOT NULL DEFAULT ''")

            conn.execute(
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_users_uid ON users (uid) WHERE uid != ''"
            )
            for missing in conn.execute("SELECT id, username FROM users WHERE uid = '' OR uid IS NULL OR uid LIKE 'SM-%'").fetchall():
                conn.execute("UPDATE users SET uid = ? WHERE id = ?", (_generate_unique_uid(conn, missing["username"]), missing["id"]))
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
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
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

            conn.execute("PRAGMA auto_vacuum = INCREMENTAL")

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
                """
                CREATE TABLE IF NOT EXISTS client_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT,
                    level TEXT NOT NULL,
                    event TEXT NOT NULL,
                    details TEXT,
                    user_agent TEXT,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
    finally:
        conn.close()


class RegisterRequest(BaseModel):
    username: str
    password: str
    public_key: str
    encrypted_private_key: str = ""
    key_salt: str = ""
    key_iv: str = ""

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Username must not be empty")
        if len(cleaned) > 64:
            raise ValueError("Username must be 64 characters or fewer")
        return cleaned

    @field_validator("password")
    @classmethod
    def validate_password(cls, value: str) -> str:
        if len(value) < 4:
            raise ValueError("Password must be at least 4 characters")
        return value

    @field_validator("public_key")
    @classmethod
    def validate_public_key(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("public_key must not be empty")
        return cleaned


class LoginRequest(BaseModel):
    username: str
    password: str
    public_key: Optional[str] = None

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Username must not be empty")
        return cleaned


class KeyBackupRequest(BaseModel):
    public_key: str
    encrypted_private_key: str
    key_salt: str
    key_iv: str


class AvatarRequest(BaseModel):
    avatar: str

    @field_validator("avatar")
    @classmethod
    def validate_avatar(cls, value: str) -> str:
        if len(value) > 200_000:
            raise ValueError("Avatar image is too large (max ~150KB)")
        return value


class ChangePasswordRequest(BaseModel):
    current_password: str
    new_password: str
    encrypted_private_key: str = ""
    key_salt: str = ""
    key_iv: str = ""

    @field_validator("new_password")
    @classmethod
    def validate_new_password(cls, value: str) -> str:
        if len(value) < 4:
            raise ValueError("New password must be at least 4 characters")
        return value


class EditMessageRequest(BaseModel):
    ciphertext: str
    iv: str


class SendMessageRequest(BaseModel):
    recipient: str
    ciphertext: str
    iv: str
    is_media: bool = False
    reply_to_id: Optional[int] = None
    client_msg_id: Optional[str] = None


class ClientLogRequest(BaseModel):
    username: Optional[str] = None
    level: str = "info"
    event: str
    details: Optional[str] = None
    user_agent: Optional[str] = None


class ConnectionManager:
    """Manages active WebSockets per username, supporting multiple concurrent sessions."""

    def __init__(self) -> None:
        self.connections: Dict[str, Dict[WebSocket, bool]] = {}

    async def connect(self, username: str, websocket: WebSocket, foreground: bool = True) -> None:
        await websocket.accept()
        user_sockets = self.connections.setdefault(username, {})
        user_sockets[websocket] = foreground

    def disconnect(self, username: str, websocket: WebSocket) -> None:
        user_sockets = self.connections.get(username)
        if not user_sockets:
            return
        user_sockets.pop(websocket, None)
        if not user_sockets:
            self.connections.pop(username, None)

    def is_online(self, username: str) -> bool:
        user_sockets = self.connections.get(username)
        if not user_sockets:
            return False
        return any(
            fg
            and ws.client_state == WebSocketState.CONNECTED
            and ws.application_state == WebSocketState.CONNECTED
            for ws, fg in list(user_sockets.items())
        )

    async def send_personal_json(self, username: str, payload: dict) -> bool:
        user_sockets = self.connections.get(username)
        if not user_sockets:
            return False
        delivered = False
        for websocket in list(user_sockets.keys()):
            try:
                await websocket.send_json(payload)
                delivered = True
            except Exception:
                self.disconnect(username, websocket)
        return delivered


manager = ConnectionManager()


async def _fallback_sync_loop() -> None:
    await sync_directory_async(get_db_connection)
    await drain_fallback_into_sqlite(get_db_connection, manager, _serialize_message)
    while True:
        await asyncio.sleep(30)
        try:
            await drain_fallback_into_sqlite(get_db_connection, manager, _serialize_message)
            await sync_directory_async(get_db_connection)
        except Exception:
            pass


@asynccontextmanager
async def lifespan(_: FastAPI):
    init_db()
    sync_task = asyncio.create_task(_fallback_sync_loop())
    try:
        yield
    finally:
        sync_task.cancel()
        with suppress(asyncio.CancelledError):
            await sync_task


app = FastAPI(
    title="safeMess Zero-Knowledge E2EE Backend",
    version="2.3.0",
    lifespan=lifespan,
)
app.include_router(
    google_auth_router(
        get_db_connection,
        hash_password,
        create_session,
        _generate_unique_uid,
        require_auth_user,
        build_client_fallback_config,
        lambda: sync_directory_to_supabase_sync(get_db_connection),
    )
)


class ReactRequest(BaseModel):
    emoji: str

    @field_validator("emoji")
    @classmethod
    def validate_emoji(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned or len(cleaned) > 16:
            raise ValueError("Invalid emoji")
        return cleaned


class MarkSeenRequest(BaseModel):
    peer: str

    @field_validator("peer")
    @classmethod
    def validate_peer(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Peer username must not be empty")
        return cleaned


def _parse_reactions(raw: Optional[str]) -> dict:
    if not raw:
        return {}
    try:
        parsed = json.loads(raw)
        return parsed if isinstance(parsed, dict) else {}
    except Exception:
        return {}


def _serialize_message(row: sqlite3.Row) -> dict:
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
        "timestamp": row["timestamp"],
    }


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

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)


def enforce_storage_limits(conn: sqlite3.Connection) -> bool:
    """
    Keeps chat.db under SOFT_DB_CAP_BYTES (5 GB) under normal conditions,
    allowing bursts up to HARD_DB_CAP_BYTES (10 GB) under heavy load.
    Returns False only if DB is still >= HARD_DB_CAP_BYTES after pruning.
    """
    with conn:
        # Expire undelivered media older than 14 days
        conn.execute(
            "DELETE FROM messages WHERE is_media = 1 AND timestamp < datetime('now', '-14 days')"
        )
    if not DB_PATH.exists():
        return True

    size = DB_PATH.stat().st_size
    if size <= SOFT_DB_CAP_BYTES:
        return True

    # Prune oldest media first, then oldest messages until under 5 GB soft cap
    for target_filter in ("is_media = 1", "1 = 1"):
        while DB_PATH.stat().st_size > SOFT_DB_CAP_BYTES:
            with conn:
                cur = conn.execute(
                    f"""
                    DELETE FROM messages
                    WHERE id IN (
                        SELECT id FROM messages WHERE {target_filter}
                        ORDER BY id ASC LIMIT 50
                    )
                    """
                )
                if cur.rowcount == 0:
                    break
            conn.execute("PRAGMA incremental_vacuum(2000)")

    return DB_PATH.stat().st_size < HARD_DB_CAP_BYTES


def get_db_size_bytes() -> int:
    return DB_PATH.stat().st_size if DB_PATH.exists() else 0


@app.get("/api/health")
def health_check() -> dict:
    return {"status": "ok", "db_bytes": get_db_size_bytes()}


@app.post("/api/register")
def register_user(payload: RegisterRequest, background_tasks: BackgroundTasks) -> dict:
    conn = get_db_connection()
    try:
        # Enforce strict case-insensitive username uniqueness
        existing = conn.execute(
            "SELECT id FROM users WHERE LOWER(username) = LOWER(?)",
            (payload.username,),
        ).fetchone()
        if existing is not None:
            raise HTTPException(
                status_code=409,
                detail=f"Username '{payload.username}' is already taken",
            )

        pw_hash = hash_password(payload.password)
        user_uid = _generate_unique_uid(conn, payload.username)
        inbox_key = secrets.token_hex(16)
        with conn:
            conn.execute(
                """
                INSERT INTO users (username, password_hash, public_key, encrypted_private_key, key_salt, key_iv, uid, inbox_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    payload.username,
                    pw_hash,
                    payload.public_key,
                    payload.encrypted_private_key.strip(),
                    payload.key_salt.strip(),
                    payload.key_iv.strip(),
                    user_uid,
                    inbox_key,
                ),
            )
        token = create_session(conn, payload.username)
        row = conn.execute(
            """
            SELECT id, username, uid, public_key, encrypted_private_key, key_salt, key_iv, avatar, created_at
            FROM users WHERE username = ?
            """,
            (payload.username,),
        ).fetchone()
        fallback_cfg = build_client_fallback_config(conn, payload.username)
    finally:
        conn.close()

    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {
        "status": "ok",
        "token": token,
        "id": row["id"],
        "username": row["username"],
        "uid": row["uid"],
        "public_key": row["public_key"],
        "encrypted_private_key": row["encrypted_private_key"],
        "key_salt": row["key_salt"],
        "key_iv": row["key_iv"],
        "avatar": row["avatar"],
        "created_at": row["created_at"],
        "fallback": fallback_cfg,
    }


@app.post("/api/login")
def login_user(payload: LoginRequest, background_tasks: BackgroundTasks) -> dict:
    conn = get_db_connection()
    key_updated = False
    try:
        row = conn.execute(
            """
            SELECT id, username, password_hash, public_key, encrypted_private_key, key_salt, key_iv, avatar, created_at
            FROM users WHERE LOWER(username) = LOWER(?)
            """,
            (payload.username,),
        ).fetchone()
        if row is None or not verify_password(payload.password, row["password_hash"]):
            raise HTTPException(status_code=401, detail="Invalid username or password")

        actual_username = row["username"]
        if not row["encrypted_private_key"] and payload.public_key and payload.public_key.strip():
            new_pub = payload.public_key.strip()
            if new_pub != row["public_key"]:
                key_updated = True
                with conn:
                    conn.execute(
                        "UPDATE users SET public_key = ? WHERE username = ?",
                        (new_pub, actual_username),
                    )
        token = create_session(conn, actual_username)
        updated = conn.execute(
            """
            SELECT id, username, uid, public_key, encrypted_private_key, key_salt, key_iv, avatar, created_at
            FROM users WHERE username = ?
            """,
            (actual_username,),
        ).fetchone()
        fallback_cfg = build_client_fallback_config(conn, actual_username)
    finally:
        conn.close()

    if key_updated:
        background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {
        "status": "ok",
        "token": token,
        "id": updated["id"],
        "username": updated["username"],
        "uid": updated["uid"],
        "public_key": updated["public_key"],
        "encrypted_private_key": updated["encrypted_private_key"],
        "key_salt": updated["key_salt"],
        "key_iv": updated["key_iv"],
        "avatar": updated["avatar"],
        "created_at": updated["created_at"],
        "fallback": fallback_cfg,
    }


@app.get("/api/auth/me")
def get_current_session(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, username, uid, public_key, avatar, created_at FROM users WHERE username = ?",
            (current_user,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=401, detail="User no longer exists")
        fallback_cfg = build_client_fallback_config(conn, current_user)
    finally:
        conn.close()
    return {
        "status": "ok",
        "id": row["id"],
        "username": row["username"],
        "uid": row["uid"],
        "public_key": row["public_key"],
        "avatar": row["avatar"],
        "created_at": row["created_at"],
        "fallback": fallback_cfg,
    }


@app.get("/api/fallback/config")
def get_fallback_config(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        return build_client_fallback_config(conn, current_user)
    finally:
        conn.close()


@app.post("/api/fallback/sync")
async def sync_fallback_now(authorization: Optional[str] = Header(default=None)) -> dict:
    require_auth_user(authorization)
    imported = await drain_fallback_into_sqlite(get_db_connection, manager, _serialize_message)
    await sync_directory_async(get_db_connection)
    return {"status": "ok", "imported": imported}


@app.post("/api/logout")
def logout_user(authorization: Optional[str] = Header(default=None)) -> dict:
    if authorization and authorization.startswith("Bearer "):
        token = authorization.removeprefix("Bearer ").strip()
        conn = get_db_connection()
        try:
            with conn:
                conn.execute("DELETE FROM sessions WHERE token = ?", (session_token_hash(token),))
        finally:
            conn.close()
    return {"status": "ok"}


@app.post("/api/keys/backup")
def save_key_backup(
    payload: KeyBackupRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        with conn:
            conn.execute(
                """
                UPDATE users
                SET public_key = ?, encrypted_private_key = ?, key_salt = ?, key_iv = ?
                WHERE username = ?
                """,
                (
                    payload.public_key.strip(),
                    payload.encrypted_private_key.strip(),
                    payload.key_salt.strip(),
                    payload.key_iv.strip(),
                    current_user,
                ),
            )
    finally:
        conn.close()
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "ok"}


@app.put("/api/profile/avatar")
def update_avatar(
    payload: AvatarRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        with conn:
            conn.execute(
                "UPDATE users SET avatar = ? WHERE username = ?",
                (payload.avatar, current_user),
            )
    finally:
        conn.close()
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "ok", "avatar": payload.avatar}


@app.post("/api/profile/change-password")
def change_password(
    payload: ChangePasswordRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT password_hash FROM users WHERE username = ?",
            (current_user,),
        ).fetchone()
        if row is None or not verify_password(payload.current_password, row["password_hash"]):
            raise HTTPException(status_code=401, detail="Current password is incorrect")

        new_hash = hash_password(payload.new_password)
        with conn:
            if payload.encrypted_private_key.strip():
                conn.execute(
                    """
                    UPDATE users
                    SET password_hash = ?, encrypted_private_key = ?, key_salt = ?, key_iv = ?
                    WHERE username = ?
                    """,
                    (
                        new_hash,
                        payload.encrypted_private_key.strip(),
                        payload.key_salt.strip(),
                        payload.key_iv.strip(),
                        current_user,
                    ),
                )
            else:
                conn.execute(
                    "UPDATE users SET password_hash = ? WHERE username = ?",
                    (new_hash, current_user),
                )
    finally:
        conn.close()
    return {"status": "ok"}


class AddContactRequest(BaseModel):
    uid: str

    @field_validator("uid")
    @classmethod
    def validate_uid(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if not cleaned:
            raise ValueError("UID must not be empty")
        return cleaned


@app.post("/api/contacts/add")
def add_contact_by_uid(
    payload: AddContactRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        peer_row = conn.execute(
            "SELECT username, uid, public_key, avatar, created_at FROM users WHERE UPPER(uid) = UPPER(?)",
            (payload.uid,),
        ).fetchone()
        if peer_row is None:
            raise HTTPException(status_code=404, detail=f"No user found with UID '{payload.uid}'")
        peer_name = peer_row["username"]
        if peer_name == current_user:
            raise HTTPException(status_code=400, detail="You cannot add yourself")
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
            "uid": peer_row["uid"],
            "public_key": peer_row["public_key"],
            "avatar": peer_row["avatar"],
            "created_at": peer_row["created_at"],
            "online": manager.is_online(peer_name),
        },
    }


@app.get("/api/users/search")
def search_users(
    q: str = Query(default="", max_length=64),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    query = q.strip()

    conn = get_db_connection()
    try:
        base_sql = """
            SELECT DISTINCT u.username, u.avatar, u.created_at
            FROM users u
            WHERE u.username != ?
              AND (
                u.username IN (SELECT peer FROM contacts WHERE owner = ?)
                OR u.username IN (SELECT recipient FROM messages WHERE sender = ?)
                OR u.username IN (SELECT sender FROM messages WHERE recipient = ?)
              )
        """
        if query:
            rows = conn.execute(
                base_sql + " AND u.username LIKE ? ORDER BY u.username ASC LIMIT 50",
                (current_user, current_user, current_user, current_user, f"%{query}%"),
            ).fetchall()
        else:
            rows = conn.execute(
                base_sql + " ORDER BY u.created_at DESC LIMIT 50",
                (current_user, current_user, current_user, current_user),
            ).fetchall()
    finally:
        conn.close()

    return {
        "users": [
            {
                "username": row["username"],
                "avatar": row["avatar"],
                "created_at": row["created_at"],
                "online": manager.is_online(row["username"]),
            }
            for row in rows
        ]
    }


@app.get("/api/users/{username}/public-key")
def get_public_key(username: str) -> dict:
    cleaned = username.strip()
    if not cleaned:
        raise HTTPException(status_code=400, detail="Username must not be empty")

    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT username, public_key, avatar, created_at FROM users WHERE username = ?",
            (cleaned,),
        ).fetchone()
    finally:
        conn.close()

    if row is None:
        raise HTTPException(status_code=404, detail=f"User '{cleaned}' not found")

    return {
        "username": row["username"],
        "public_key": row["public_key"],
        "avatar": row["avatar"],
        "created_at": row["created_at"],
    }


@app.get("/api/messages/{message_id:int}/info")
def get_message_info(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            """
            SELECT id, sender, recipient, edited, is_media, delivered_at, seen_at,
                   reactions_json, pinned, reply_to_id, timestamp
            FROM messages WHERE id = ?
            """,
            (message_id,),
        ).fetchone()
    finally:
        conn.close()
    if row is None or current_user not in (row["sender"], row["recipient"]):
        raise HTTPException(status_code=404, detail="Message not found")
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
        "reactions": _parse_reactions(row["reactions_json"]),
    }


@app.get("/api/messages/{user1}/{user2}")
def get_message_history(
    user1: str,
    user2: str,
    after_id: int = Query(default=0, ge=0),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    u1 = user1.strip()
    u2 = user2.strip()
    if not u1 or not u2:
        raise HTTPException(status_code=400, detail="Both usernames must be non-empty")
    if current_user not in (u1, u2):
        raise HTTPException(status_code=403, detail="Not authorized to read this conversation")

    conn = get_db_connection()
    try:
        rows = conn.execute(
            """
            SELECT id, sender, recipient, ciphertext, iv, edited, is_media,
                   delivered_at, seen_at, reactions_json, pinned, reply_to_id, timestamp
            FROM messages
            WHERE ((sender = ? AND recipient = ?)
               OR (sender = ? AND recipient = ?))
              AND id > ?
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
) -> dict:
    """Validates, stores (deduplicated by client_msg_id), and fans out a message over WebSockets."""
    cleaned_recipient = recipient.strip()
    cleaned_cipher = ciphertext.strip()
    cleaned_iv = iv.strip()
    is_media_flag = bool(is_media) or len(cleaned_cipher) > 8192

    if reply_to_id is not None:
        try:
            reply_to_id = int(reply_to_id)
        except Exception:
            reply_to_id = None

    if not cleaned_recipient or not cleaned_cipher or not cleaned_iv:
        raise HTTPException(status_code=400, detail="Missing recipient, ciphertext, or iv")

    if len(cleaned_cipher) > MAX_CIPHERTEXT_CHARS:
        raise HTTPException(status_code=413, detail="Payload too large (max 8 MB encrypted)")

    conn = get_db_connection()
    try:
        allowed = conn.execute(
            """
            SELECT 1 FROM contacts WHERE (owner = ? AND peer = ?) OR (owner = ? AND peer = ?)
            UNION
            SELECT 1 FROM messages WHERE (sender = ? AND recipient = ?) OR (sender = ? AND recipient = ?)
            LIMIT 1
            """,
            (sender, cleaned_recipient, cleaned_recipient, sender, sender, cleaned_recipient, cleaned_recipient, sender),
        ).fetchone()
        if allowed is None and cleaned_recipient != sender:
            raise HTTPException(status_code=403, detail="Add this user by their UID before messaging")
        if not enforce_storage_limits(conn):
            raise HTTPException(status_code=507, detail="Server storage limit (10 GB) reached")

        resolved_client_msg_id = (client_msg_id or "").strip() or f"{sender}:{cleaned_iv}"
        with conn:
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (sender, cleaned_recipient),
            )
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (cleaned_recipient, sender),
            )
            cursor = conn.execute(
                """
                INSERT OR IGNORE INTO messages (sender, recipient, ciphertext, iv, is_media, reply_to_id, client_msg_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    sender,
                    cleaned_recipient,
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
                   delivered_at, seen_at, reactions_json, pinned, reply_to_id, timestamp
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

    if cleaned_recipient != sender:
        await manager.send_personal_json(cleaned_recipient, outbound)

    await manager.send_personal_json(
        sender,
        {
            **outbound,
            "type": "ack",
        },
    )
    return outbound


@app.post("/api/messages/send")
async def send_message_http(
    payload: SendMessageRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    """REST send endpoint so clients never drop messages while reconnecting a WebSocket."""
    current_user = require_auth_user(authorization)
    outbound = await _store_and_dispatch_message(
        sender=current_user,
        recipient=payload.recipient,
        ciphertext=payload.ciphertext,
        iv=payload.iv,
        is_media=payload.is_media,
        reply_to_id=payload.reply_to_id,
        client_msg_id=payload.client_msg_id,
    )
    return {"status": "ok", "message": outbound}


@app.post("/api/messages/{message_id}/ack-delivered")
async def ack_media_delivered(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    """Marks message delivered and deletes temporary store-and-forward media once recipient downloads it."""
    current_user = require_auth_user(authorization)
    sender_to_notify = None
    now_str = None
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, sender, recipient, is_media FROM messages WHERE id = ?",
            (message_id,),
        ).fetchone()
        if row is not None and row["recipient"] == current_user:
            now_str = conn.execute("SELECT CURRENT_TIMESTAMP AS ts").fetchone()["ts"]
            sender_to_notify = row["sender"]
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
    finally:
        conn.close()

    if sender_to_notify and sender_to_notify != current_user:
        await manager.send_personal_json(
            sender_to_notify,
            {"type": "message_status", "id": message_id, "delivered_at": now_str},
        )
    return {"status": "ok", "deleted_media_id": message_id}


@app.post("/api/messages/mark-seen")
async def mark_messages_seen(
    payload: MarkSeenRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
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


@app.post("/api/messages/{message_id}/react")
async def react_to_message(
    message_id: int,
    payload: ReactRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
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


@app.post("/api/messages/{message_id}/pin")
async def pin_message(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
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


@app.put("/api/messages/{message_id}")
async def edit_message(
    message_id: int,
    payload: EditMessageRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, sender, recipient FROM messages WHERE id = ?",
            (message_id,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Message not found")
        if row["sender"] != current_user:
            raise HTTPException(status_code=403, detail="You can only edit your own messages")

        with conn:
            conn.execute(
                "UPDATE messages SET ciphertext = ?, iv = ?, edited = 1 WHERE id = ?",
                (payload.ciphertext.strip(), payload.iv.strip(), message_id),
            )
        recipient = row["recipient"]
    finally:
        conn.close()

    event = {
        "type": "message_edited",
        "id": message_id,
        "sender": current_user,
        "recipient": recipient,
        "ciphertext": payload.ciphertext.strip(),
        "iv": payload.iv.strip(),
        "edited": True,
    }
    if recipient != current_user:
        await manager.send_personal_json(recipient, event)

    return {"status": "ok", **event}


@app.delete("/api/messages/{message_id}")
async def delete_message(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, sender, recipient FROM messages WHERE id = ?",
            (message_id,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Message not found")
        if row["sender"] != current_user:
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


@app.post("/api/logs")
def submit_client_log(
    payload: ClientLogRequest, authorization: Optional[str] = Header(default=None)
) -> dict:
    username = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        with conn:
            cursor = conn.execute(
                """
                INSERT INTO client_logs (username, level, event, details, user_agent)
                VALUES (?, ?, ?, ?, ?)
                """,
                (
                    username,
                    payload.level[:16],
                    payload.event[:128],
                    (payload.details or "")[:4000],
                    (payload.user_agent or "")[:256],
                ),
            )
            log_id = cursor.lastrowid
    finally:
        conn.close()
    return {"status": "ok", "id": log_id}


@app.websocket("/ws/{username}")
async def websocket_endpoint(
    websocket: WebSocket,
    username: str,
    token: Optional[str] = Query(default=None),
    mode: str = Query(default="foreground"),
) -> None:
    cleaned_user = username.strip()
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

            if data.get("type") == "ping":
                await websocket.send_json({"type": "pong"})
                continue

            if data.get("type") == "delivered_ack":
                msg_id = int(data.get("id", 0) or 0)
                if msg_id > 0:
                    sender_to_notify = None
                    now_str = None
                    conn = get_db_connection()
                    try:
                        row = conn.execute(
                            "SELECT id, sender, recipient, is_media FROM messages WHERE id = ?",
                            (msg_id,),
                        ).fetchone()
                        if row is not None and row["recipient"] == cleaned_user:
                            now_str = conn.execute("SELECT CURRENT_TIMESTAMP AS ts").fetchone()["ts"]
                            sender_to_notify = row["sender"]
                            if row["is_media"] == 1:
                                with conn:
                                    conn.execute("DELETE FROM messages WHERE id = ?", (msg_id,))
                                conn.execute("PRAGMA incremental_vacuum(500)")
                            else:
                                with conn:
                                    conn.execute(
                                        "UPDATE messages SET delivered_at = COALESCE(delivered_at, ?) WHERE id = ?",
                                        (now_str, msg_id),
                                    )
                    finally:
                        conn.close()
                    if sender_to_notify and sender_to_notify != cleaned_user:
                        await manager.send_personal_json(
                            sender_to_notify,
                            {"type": "message_status", "id": msg_id, "delivered_at": now_str},
                        )
                continue

            if data.get("type") == "seen_ack":
                peer = str(data.get("peer", "")).strip()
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
                continue

            if data.get("type") == "react":
                msg_id = int(data.get("id", 0) or 0)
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
                continue

            if data.get("type") == "pin":
                msg_id = int(data.get("id", 0) or 0)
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
                continue

            if data.get("type") == "typing":
                peer = str(data.get("recipient", "")).strip()
                if peer and peer != cleaned_user:
                    await manager.send_personal_json(
                        peer,
                        {
                            "type": "typing",
                            "sender": cleaned_user,
                            "is_typing": bool(data.get("is_typing", False)),
                        },
                    )
                continue

            try:
                await _store_and_dispatch_message(
                    sender=cleaned_user,
                    recipient=str(data.get("recipient", "")),
                    ciphertext=str(data.get("ciphertext", "")),
                    iv=str(data.get("iv", "")),
                    is_media=bool(data.get("is_media", False)),
                    reply_to_id=data.get("reply_to_id"),
                    client_msg_id=data.get("client_msg_id"),
                )
            except HTTPException as exc:
                await websocket.send_json({"type": "error", "detail": str(exc.detail)})
                continue
    except WebSocketDisconnect:
        manager.disconnect(cleaned_user, websocket)
    except Exception:
        manager.disconnect(cleaned_user, websocket)


def _find_release_apk() -> Optional[Path]:
    candidates = [
        BASE_DIR / "updates" / "app-release.apk",
        BASE_DIR.parent / "android" / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk",
    ]
    for path in candidates:
        if path.exists() and path.is_file():
            return path
    return None


def _read_android_version() -> tuple[int, str]:
    version_file = BASE_DIR / "updates" / "version.json"
    if version_file.exists():
        try:
            data = json.loads(version_file.read_text(encoding="utf-8"))
            return int(data.get("version_code", 1)), str(data.get("version_name", "1.0.0"))
        except Exception:
            pass

    gradle_file = BASE_DIR.parent / "android" / "app" / "build.gradle.kts"
    if gradle_file.exists():
        content = gradle_file.read_text(encoding="utf-8")
        code_m = re.search(r"versionCode\s*=\s*(\d+)", content)
        name_m = re.search(r'versionName\s*=\s*"([^"]+)"', content)
        if code_m and name_m:
            return int(code_m.group(1)), name_m.group(1)
    return 1, "1.0.0"


@app.get("/api/app/version")
def get_latest_app_version() -> dict:
    apk_path = _find_release_apk()
    version_code, version_name = _read_android_version()
    return {
        "available": apk_path is not None,
        "version_code": version_code,
        "version_name": version_name,
        "apk_url": "/api/app/download",
    }


@app.get("/api/app/download")
def download_latest_apk():
    apk_path = _find_release_apk()
    if apk_path is None:
        raise HTTPException(status_code=404, detail="Release APK not found on server")
    return FileResponse(
        path=apk_path,
        media_type="application/vnd.android.package-archive",
        filename="safeMess-update.apk",
    )


if FRONTEND_DIR.exists():
    @app.get("/", include_in_schema=False)
    def serve_index():
        return FileResponse(FRONTEND_DIR / "index.html")

    app.mount("/", StaticFiles(directory=str(FRONTEND_DIR)), name="frontend")
