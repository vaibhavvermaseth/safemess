import asyncio
import json
import os
import re
import secrets
import sqlite3
import time
from contextlib import asynccontextmanager, suppress
from pathlib import Path
from typing import Dict, Optional

from fastapi import BackgroundTasks, FastAPI, Header, HTTPException, Query, Request, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, JSONResponse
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
from security import (
    MAX_PASSWORD_LENGTH,
    MIN_PASSWORD_LENGTH,
    SESSION_REFRESH_THRESHOLD,
    SESSION_TTL_SECONDS,
    check_account_lockout,
    clear_failed_logins,
    ensure_security_tables,
    get_client_ip,
    hash_password,
    normalize_handle,
    rate_limiter,
    record_audit_event,
    record_failed_login,
    session_token_hash,
    validate_avatar_data_url,
    validate_base64_blob,
    validate_display_name,
    validate_handle,
    validate_spki_public_key,
    verify_password,
    verify_password_and_needs_rehash,
)

BASE_DIR = Path(__file__).resolve().parent
DB_PATH = Path(os.environ.get("SAFEMESS_DB_PATH", str(BASE_DIR / "chat.db")))
FRONTEND_DIR = BASE_DIR.parent / "frontend"
SOFT_DB_CAP_BYTES = 5 * 1024 * 1024 * 1024      # 5 GB normal cap
HARD_DB_CAP_BYTES = 10 * 1024 * 1024 * 1024     # 10 GB burst hard cap
MAX_CIPHERTEXT_CHARS = 8 * 1024 * 1024          # 8 MB max single encrypted payload
MAX_HTTP_BODY_BYTES = 10 * 1024 * 1024          # 10 MB max HTTP request body
DISABLE_DOCS = os.environ.get("SAFEMESS_DISABLE_DOCS", "0") == "1"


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
    row = conn.execute("SELECT token_version FROM users WHERE username = ?", (username,)).fetchone()
    token_ver = int(row["token_version"]) if row else 1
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
                CREATE TABLE IF NOT EXISTS blocked_users (
                    blocker TEXT NOT NULL,
                    blocked TEXT NOT NULL,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (blocker, blocked)
                )
                """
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
            ensure_security_tables(conn)
    finally:
        conn.close()


class RegisterRequest(BaseModel):
    username: str
    display_name: str = ""
    password: str
    public_key: str
    encrypted_private_key: str = ""
    key_salt: str = ""
    key_iv: str = ""

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        ok, norm, reason = validate_handle(value)
        if not ok:
            raise ValueError(reason or "Invalid username")
        return norm

    @field_validator("display_name")
    @classmethod
    def validate_disp(cls, value: str) -> str:
        return validate_display_name(value)

    @field_validator("password")
    @classmethod
    def validate_password(cls, value: str) -> str:
        if len(value) < MIN_PASSWORD_LENGTH or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError(f"Password must be {MIN_PASSWORD_LENGTH}–{MAX_PASSWORD_LENGTH} characters")
        return value

    @field_validator("public_key")
    @classmethod
    def validate_pk(cls, value: str) -> str:
        return validate_spki_public_key(value)

    @field_validator("encrypted_private_key")
    @classmethod
    def validate_enc_priv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=32, max_bytes=4096, field_name="encrypted_private_key")

    @field_validator("key_salt")
    @classmethod
    def validate_salt(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=8, max_bytes=64, field_name="key_salt")

    @field_validator("key_iv")
    @classmethod
    def validate_kiv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=12, max_bytes=16, field_name="key_iv")


class LoginRequest(BaseModel):
    username: str
    password: str
    public_key: Optional[str] = None

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Invalid username")
        return cleaned

    @field_validator("password")
    @classmethod
    def validate_pw(cls, value: str) -> str:
        if not value or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError("Invalid password")
        return value

    @field_validator("public_key")
    @classmethod
    def validate_opt_pk(cls, value: Optional[str]) -> Optional[str]:
        if value is None or not value.strip():
            return None
        return validate_spki_public_key(value)


class KeyBackupRequest(BaseModel):
    public_key: str
    encrypted_private_key: str
    key_salt: str
    key_iv: str

    @field_validator("public_key")
    @classmethod
    def validate_pk(cls, value: str) -> str:
        return validate_spki_public_key(value)

    @field_validator("encrypted_private_key")
    @classmethod
    def validate_enc(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=32, max_bytes=4096, field_name="encrypted_private_key")

    @field_validator("key_salt")
    @classmethod
    def validate_salt(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=8, max_bytes=64, field_name="key_salt")

    @field_validator("key_iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=16, field_name="key_iv")


class AvatarRequest(BaseModel):
    avatar: str

    @field_validator("avatar")
    @classmethod
    def validate_avatar(cls, value: str) -> str:
        return validate_avatar_data_url(value)


class UpdateHandleRequest(BaseModel):
    handle: Optional[str] = None
    display_name: Optional[str] = None

    @field_validator("handle")
    @classmethod
    def validate_h(cls, value: Optional[str]) -> Optional[str]:
        if value is None or not value.strip():
            return None
        ok, norm, reason = validate_handle(value)
        if not ok:
            raise ValueError(reason or "Invalid username")
        return norm

    @field_validator("display_name")
    @classmethod
    def validate_dn(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        return validate_display_name(value)


class ChangePasswordRequest(BaseModel):
    current_password: str
    new_password: str
    encrypted_private_key: str = ""
    key_salt: str = ""
    key_iv: str = ""

    @field_validator("current_password")
    @classmethod
    def validate_curr_pw(cls, value: str) -> str:
        if not value or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError("Invalid current password")
        return value

    @field_validator("new_password")
    @classmethod
    def validate_new_password(cls, value: str) -> str:
        if len(value) < MIN_PASSWORD_LENGTH or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError(f"New password must be {MIN_PASSWORD_LENGTH}–{MAX_PASSWORD_LENGTH} characters")
        return value

    @field_validator("encrypted_private_key")
    @classmethod
    def validate_enc(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=32, max_bytes=4096, field_name="encrypted_private_key")

    @field_validator("key_salt")
    @classmethod
    def validate_salt(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=8, max_bytes=64, field_name="key_salt")

    @field_validator("key_iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=12, max_bytes=16, field_name="key_iv")


class DeleteAccountRequest(BaseModel):
    password: str

    @field_validator("password")
    @classmethod
    def validate_del_pw(cls, value: str) -> str:
        if not value or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError("Invalid password")
        return value


class EditMessageRequest(BaseModel):
    ciphertext: str
    iv: str

    @field_validator("ciphertext")
    @classmethod
    def validate_cipher(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=16, max_bytes=6_291_456, field_name="ciphertext")

    @field_validator("iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=12, field_name="iv")


class SendMessageRequest(BaseModel):
    recipient: str
    ciphertext: str
    iv: str
    is_media: bool = False
    reply_to_id: Optional[int] = None
    client_msg_id: Optional[str] = None

    @field_validator("recipient")
    @classmethod
    def validate_rec(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Invalid recipient")
        return cleaned

    @field_validator("ciphertext")
    @classmethod
    def validate_cipher(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=16, max_bytes=6_291_456, field_name="ciphertext")

    @field_validator("iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=12, field_name="iv")

    @field_validator("client_msg_id")
    @classmethod
    def validate_cmi(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        cleaned = value.strip()
        if len(cleaned) > 128:
            raise ValueError("client_msg_id too long")
        return cleaned


class AddContactRequest(BaseModel):
    username: str = ""
    handle: str = ""
    uid: str = ""

    def resolve_handle(self) -> str:
        raw = self.username or self.handle or self.uid
        ok, norm, reason = validate_handle(raw)
        if not ok:
            raise HTTPException(status_code=400, detail=reason or "Invalid @username")
        return norm


class ReactRequest(BaseModel):
    emoji: str

    @field_validator("emoji")
    @classmethod
    def validate_emoji(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned or len(cleaned) > 16:
            raise ValueError("Invalid emoji")
        return cleaned


class BlockUserRequest(BaseModel):
    username: str

    @field_validator("username")
    @classmethod
    def validate_block_user(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Username must not be empty")
        return cleaned


ALLOWED_REPORT_REASONS = frozenset({"spam", "harassment", "impersonation", "other"})


class ReportUserRequest(BaseModel):
    username: str
    reason: str
    details: str = ""
    also_block: bool = False

    @field_validator("username")
    @classmethod
    def validate_report_user(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Username must not be empty")
        return cleaned

    @field_validator("reason")
    @classmethod
    def validate_reason(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if cleaned not in ALLOWED_REPORT_REASONS:
            raise ValueError("Reason must be one of: spam, harassment, impersonation, other")
        return cleaned

    @field_validator("details")
    @classmethod
    def validate_details(cls, value: str) -> str:
        cleaned = "".join(ch for ch in (value or "").strip() if ch.isprintable() or ch == "\n")
        return cleaned[:300]


class MarkSeenRequest(BaseModel):
    peer: str

    @field_validator("peer")
    @classmethod
    def validate_peer(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Peer username must not be empty")
        return cleaned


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

    async def disconnect_all_for_user(self, username: str, reason: str = "Session revoked") -> None:
        user_sockets = self.connections.pop(username, None)
        if not user_sockets:
            return
        for websocket in list(user_sockets.keys()):
            with suppress(Exception):
                await websocket.close(code=1008, reason=reason)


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
    version="2.4.0",
    lifespan=lifespan,
    docs_url=None if DISABLE_DOCS else "/docs",
    redoc_url=None if DISABLE_DOCS else "/redoc",
    openapi_url=None if DISABLE_DOCS else "/openapi.json",
)


@app.middleware("http")
async def security_headers_and_limits(request: Request, call_next):
    content_length = request.headers.get("content-length")
    if content_length:
        try:
            if int(content_length) > MAX_HTTP_BODY_BYTES:
                return JSONResponse({"detail": "Request payload too large"}, status_code=413)
        except ValueError:
            return JSONResponse({"detail": "Invalid Content-Length header"}, status_code=400)

    response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["Referrer-Policy"] = "no-referrer"
    response.headers["Permissions-Policy"] = "camera=(), microphone=(), geolocation=(), payment=()"
    response.headers["Content-Security-Policy"] = (
        "default-src 'self'; "
        "script-src 'self'; "
        "style-src 'self' 'unsafe-inline'; "
        "img-src 'self' data: blob:; "
        "connect-src 'self' wss://safemess.d1vy.in https://*.supabase.co wss://*.supabase.co; "
        "frame-ancestors 'none'; "
        "base-uri 'self'; "
        "form-action 'self' https://*.supabase.co"
    )
    if request.url.scheme == "https" or request.headers.get("x-forwarded-proto") == "https":
        response.headers["Strict-Transport-Security"] = "max-age=31536000; includeSubDomains"
    return response


allowed_origins = [
    o.strip()
    for o in os.environ.get(
        "SAFEMESS_ALLOWED_ORIGINS",
        "https://safemess.d1vy.in,http://localhost:8000,http://127.0.0.1:8000",
    ).split(",")
    if o.strip()
]
app.add_middleware(
    CORSMiddleware,
    allow_origins=allowed_origins,
    allow_credentials=False,
    allow_methods=["GET", "POST", "PUT", "DELETE", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type"],
)

app.include_router(
    google_auth_router(
        get_db_connection,
        hash_password,
        create_session,
        require_auth_user,
        build_client_fallback_config,
        lambda: sync_directory_to_supabase_sync(get_db_connection),
    )
)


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


def enforce_storage_limits(conn: sqlite3.Connection) -> bool:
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


@app.get("/api/health")
def health_check() -> dict:
    return {"status": "ok", "db_bytes": get_db_size_bytes()}


@app.get("/api/users/check-username")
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


@app.post("/api/register")
def register_user(request: Request, payload: RegisterRequest, background_tasks: BackgroundTasks) -> dict:
    ip = get_client_ip(request)
    rate_limiter.check("register", ip, limit=10, window_seconds=600)
    conn = get_db_connection()
    try:
        existing = conn.execute(
            "SELECT id FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
            (payload.username, payload.username),
        ).fetchone()
        if existing is not None:
            record_audit_event(conn, "register", payload.username, ip, "conflict")
            raise HTTPException(
                status_code=409,
                detail=f"@{payload.username} is already taken",
            )

        pw_hash = hash_password(payload.password)
        inbox_key = secrets.token_hex(16)
        with conn:
            conn.execute(
                """
                INSERT INTO users (
                    username, password_hash, public_key, encrypted_private_key,
                    key_salt, key_iv, uid, handle, display_name, inbox_key, token_version
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                """,
                (
                    payload.username,
                    pw_hash,
                    payload.public_key,
                    payload.encrypted_private_key,
                    payload.key_salt,
                    payload.key_iv,
                    payload.username,
                    payload.username,
                    payload.display_name,
                    inbox_key,
                ),
            )
        token = create_session(conn, payload.username)
        row = conn.execute(
            """
            SELECT id, username, handle, display_name, public_key, encrypted_private_key,
                   key_salt, key_iv, avatar, created_at
            FROM users WHERE username = ?
            """,
            (payload.username,),
        ).fetchone()
        fallback_cfg = build_client_fallback_config(conn, payload.username)
        record_audit_event(conn, "register", payload.username, ip, "ok")
    finally:
        conn.close()

    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {
        "status": "ok",
        "token": token,
        "id": row["id"],
        "username": row["username"],
        "handle": row["handle"] or row["username"],
        "display_name": row["display_name"] or "",
        "public_key": row["public_key"],
        "encrypted_private_key": row["encrypted_private_key"],
        "key_salt": row["key_salt"],
        "key_iv": row["key_iv"],
        "avatar": row["avatar"],
        "created_at": row["created_at"],
        "fallback": fallback_cfg,
    }


@app.post("/api/login")
def login_user(request: Request, payload: LoginRequest, background_tasks: BackgroundTasks) -> dict:
    ip = get_client_ip(request)
    rate_limiter.check("login_ip", ip, limit=25, window_seconds=60)

    conn = get_db_connection()
    key_updated = False
    try:
        check_account_lockout(conn, payload.username)
        row = conn.execute(
            """
            SELECT id, username, handle, password_hash, public_key, encrypted_private_key,
                   key_salt, key_iv, avatar, created_at
            FROM users
            WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)
            """,
            (payload.username, payload.username),
        ).fetchone()
        if row is None:
            record_failed_login(conn, payload.username)
            record_audit_event(conn, "login", payload.username, ip, "denied", "unknown_user")
            raise HTTPException(status_code=401, detail="Invalid username or password")

        ok, needs_rehash = verify_password_and_needs_rehash(payload.password, row["password_hash"])
        if not ok:
            fails, lock_sec = record_failed_login(conn, row["username"])
            record_audit_event(conn, "login", row["username"], ip, "denied", f"bad_password fails={fails}")
            if lock_sec > 0:
                record_audit_event(conn, "account_lockout", row["username"], ip, "locked", f"seconds={lock_sec}")
                raise HTTPException(
                    status_code=429,
                    detail=f"Too many failed attempts. Account locked for {lock_sec // 60} min.",
                    headers={"Retry-After": str(lock_sec)},
                )
            raise HTTPException(status_code=401, detail="Invalid username or password")

        actual_username = row["username"]
        clear_failed_logins(conn, actual_username)

        if needs_rehash:
            upgraded_hash = hash_password(payload.password)
            with conn:
                conn.execute(
                    "UPDATE users SET password_hash = ? WHERE username = ?",
                    (upgraded_hash, actual_username),
                )

        if not row["encrypted_private_key"] and payload.public_key:
            if payload.public_key != row["public_key"]:
                key_updated = True
                with conn:
                    conn.execute(
                        "UPDATE users SET public_key = ? WHERE username = ?",
                        (payload.public_key, actual_username),
                    )
        token = create_session(conn, actual_username)
        updated = conn.execute(
            """
            SELECT id, username, handle, display_name, public_key, encrypted_private_key,
                   key_salt, key_iv, avatar, created_at
            FROM users WHERE username = ?
            """,
            (actual_username,),
        ).fetchone()
        fallback_cfg = build_client_fallback_config(conn, actual_username)
        record_audit_event(conn, "login", actual_username, ip, "ok")
    finally:
        conn.close()

    if key_updated:
        background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {
        "status": "ok",
        "token": token,
        "id": updated["id"],
        "username": updated["username"],
        "handle": updated["handle"] or updated["username"],
        "display_name": updated["display_name"] or "",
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
            "SELECT id, username, handle, display_name, public_key, avatar, created_at FROM users WHERE username = ?",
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
        "handle": row["handle"] or row["username"],
        "display_name": row["display_name"] or "",
        "public_key": row["public_key"],
        "avatar": row["avatar"],
        "created_at": row["created_at"],
        "fallback": fallback_cfg,
    }


@app.get("/api/fallback/config")
def get_fallback_config(request: Request, authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("fallback_cfg", current_user, limit=30, window_seconds=60)
    conn = get_db_connection()
    try:
        return build_client_fallback_config(conn, current_user)
    finally:
        conn.close()


@app.post("/api/fallback/sync")
async def sync_fallback_now(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("fallback_sync", current_user, limit=20, window_seconds=60)
    imported = await drain_fallback_into_sqlite(get_db_connection, manager, _serialize_message)
    await sync_directory_async(get_db_connection)
    return {"status": "ok", "imported": imported}


@app.post("/api/logout")
def logout_user(request: Request, authorization: Optional[str] = Header(default=None)) -> dict:
    if authorization and authorization.startswith("Bearer "):
        token = authorization.removeprefix("Bearer ").strip()
        actor = get_username_for_token(token) or ""
        conn = get_db_connection()
        try:
            with conn:
                conn.execute("DELETE FROM sessions WHERE token = ?", (session_token_hash(token),))
            if actor:
                record_audit_event(conn, "logout", actor, get_client_ip(request), "ok")
        finally:
            conn.close()
    return {"status": "ok"}


@app.post("/api/auth/logout-all")
async def logout_all_sessions(
    request: Request,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        with conn:
            conn.execute(
                "UPDATE users SET token_version = COALESCE(token_version, 1) + 1 WHERE username = ?",
                (current_user,),
            )
            conn.execute("DELETE FROM sessions WHERE username = ?", (current_user,))
        record_audit_event(conn, "logout_all", current_user, get_client_ip(request), "ok")
    finally:
        conn.close()
    await manager.disconnect_all_for_user(current_user, "Signed out of all devices")
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "ok"}


@app.post("/api/keys/backup")
def save_key_backup(
    request: Request,
    payload: KeyBackupRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("key_backup", current_user, limit=15, window_seconds=300)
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
                    payload.public_key,
                    payload.encrypted_private_key,
                    payload.key_salt,
                    payload.key_iv,
                    current_user,
                ),
            )
        record_audit_event(conn, "key_backup_update", current_user, get_client_ip(request), "ok")
    finally:
        conn.close()
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "ok"}


@app.put("/api/profile/avatar")
def update_avatar(
    request: Request,
    payload: AvatarRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("avatar", current_user, limit=15, window_seconds=300)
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


@app.put("/api/profile/handle")
def update_handle_or_display_name(
    request: Request,
    payload: UpdateHandleRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    ip = get_client_ip(request)
    rate_limiter.check("profile_handle", current_user, limit=10, window_seconds=600)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT handle, display_name FROM users WHERE username = ?",
            (current_user,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=401, detail="User not found")
        new_handle = payload.handle if payload.handle is not None else (row["handle"] or current_user)
        new_display = payload.display_name if payload.display_name is not None else (row["display_name"] or "")
        if new_handle != (row["handle"] or current_user):
            clash = conn.execute(
                "SELECT 1 FROM users WHERE username != ? AND (LOWER(handle) = LOWER(?) OR LOWER(username) = LOWER(?))",
                (current_user, new_handle, new_handle),
            ).fetchone()
            if clash is not None:
                raise HTTPException(status_code=409, detail=f"@{new_handle} is already taken")
        with conn:
            conn.execute(
                "UPDATE users SET handle = ?, uid = ?, display_name = ? WHERE username = ?",
                (new_handle, new_handle, new_display, current_user),
            )
        record_audit_event(conn, "profile_update", current_user, ip, "ok", f"handle={new_handle}")
    finally:
        conn.close()
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "ok", "handle": new_handle, "display_name": new_display}


@app.post("/api/profile/change-password")
async def change_password(
    request: Request,
    payload: ChangePasswordRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    ip = get_client_ip(request)
    rate_limiter.check("change_pw", current_user, limit=8, window_seconds=600)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT password_hash FROM users WHERE username = ?",
            (current_user,),
        ).fetchone()
        if row is None or not verify_password(payload.current_password, row["password_hash"]):
            record_audit_event(conn, "change_password", current_user, ip, "denied", "wrong_current")
            raise HTTPException(status_code=401, detail="Current password is incorrect")

        new_hash = hash_password(payload.new_password)
        with conn:
            if payload.encrypted_private_key:
                conn.execute(
                    """
                    UPDATE users
                    SET password_hash = ?, encrypted_private_key = ?, key_salt = ?, key_iv = ?,
                        token_version = COALESCE(token_version, 1) + 1
                    WHERE username = ?
                    """,
                    (
                        new_hash,
                        payload.encrypted_private_key,
                        payload.key_salt,
                        payload.key_iv,
                        current_user,
                    ),
                )
            else:
                conn.execute(
                    """
                    UPDATE users
                    SET password_hash = ?, token_version = COALESCE(token_version, 1) + 1
                    WHERE username = ?
                    """,
                    (new_hash, current_user),
                )
            conn.execute("DELETE FROM sessions WHERE username = ?", (current_user,))
        new_token = create_session(conn, current_user)
        fallback_cfg = build_client_fallback_config(conn, current_user)
        record_audit_event(conn, "change_password", current_user, ip, "ok")
    finally:
        conn.close()
    await manager.disconnect_all_for_user(current_user, "Password changed")
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "ok", "token": new_token, "fallback": fallback_cfg}


@app.post("/api/profile/delete-account")
async def delete_own_account(
    request: Request,
    payload: DeleteAccountRequest,
    background_tasks: BackgroundTasks,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    ip = get_client_ip(request)
    rate_limiter.check("delete_account", current_user, limit=5, window_seconds=600)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, password_hash FROM users WHERE username = ?",
            (current_user,),
        ).fetchone()
        if row is None or not verify_password(payload.password, row["password_hash"]):
            record_audit_event(conn, "delete_account", current_user, ip, "denied", "wrong_password")
            raise HTTPException(status_code=401, detail="Password is incorrect")

        user_id = int(row["id"])
        existing_tables = {
            r["name"]
            for r in conn.execute("SELECT name FROM sqlite_master WHERE type = 'table'").fetchall()
        }
        with conn:
            if "google_accounts" in existing_tables:
                conn.execute("DELETE FROM google_accounts WHERE user_id = ?", (user_id,))
            if "google_sign_in" in existing_tables:
                conn.execute("DELETE FROM google_sign_in WHERE link_user_id = ?", (user_id,))
            conn.execute("DELETE FROM blocked_users WHERE blocker = ? OR blocked = ?", (current_user, current_user))
            conn.execute("DELETE FROM sessions WHERE username = ?", (current_user,))
            conn.execute("DELETE FROM contacts WHERE owner = ? OR peer = ?", (current_user, current_user))
            conn.execute("DELETE FROM messages WHERE sender = ? OR recipient = ?", (current_user, current_user))
            conn.execute("DELETE FROM auth_failures WHERE LOWER(username) = LOWER(?)", (current_user,))
            conn.execute("DELETE FROM users WHERE id = ?", (user_id,))
        record_audit_event(conn, "delete_account", current_user, ip, "ok")
    finally:
        conn.close()
    await manager.disconnect_all_for_user(current_user, "Account deleted")
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "deleted", "username": current_user}


@app.post("/api/contacts/add")
def add_contact_by_handle(
    request: Request,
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
            SELECT username, handle, display_name, public_key, avatar, created_at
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
            "online": manager.is_online(peer_name),
        },
    }


@app.get("/api/contacts/blocked")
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


@app.post("/api/contacts/block")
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


@app.delete("/api/contacts/block/{username}")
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


@app.post("/api/contacts/report")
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


@app.get("/api/users/search")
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
            SELECT DISTINCT u.username, u.handle, u.display_name, u.avatar, u.created_at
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
                "online": manager.is_online(row["username"]),
            }
            for row in rows
        ]
    }


@app.get("/api/users/{username}/public-key")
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
            SELECT username, handle, display_name, public_key, avatar, created_at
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
        "created_at": row["created_at"],
    }


@app.get("/api/messages/{message_id:int}/info")
def get_message_info(
    request: Request,
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_info", current_user, limit=60, window_seconds=60)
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
        "reactions": _parse_reactions(row["reactions_json"]),
    }


@app.get("/api/messages/{user1}/{user2}")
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
        with conn:
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (sender, target_username),
            )
            conn.execute(
                "INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)",
                (target_username, sender),
            )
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


@app.post("/api/messages/send")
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
    )
    return {"status": "ok", "message": outbound}


@app.post("/api/messages/{message_id:int}/ack-delivered")
async def ack_media_delivered(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("msg_ack", current_user, limit=180, window_seconds=60)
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


@app.post("/api/messages/{message_id:int}/react")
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


@app.post("/api/messages/{message_id:int}/pin")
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


@app.put("/api/messages/{message_id:int}")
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


@app.delete("/api/messages/{message_id:int}")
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


@app.websocket("/ws/{username}")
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

            if data.get("type") == "ping":
                await websocket.send_json({"type": "pong"})
                continue

            if data.get("type") == "delivered_ack":
                rate_limiter.check("ws_ack", cleaned_user, limit=240, window_seconds=60)
                msg_id = _safe_int(data.get("id"))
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
                continue

            if data.get("type") == "react":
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
                continue

            if data.get("type") == "pin":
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
                continue

            if data.get("type") == "typing":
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
                continue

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
                )
            except HTTPException as exc:
                await websocket.send_json({"type": "error", "detail": str(exc.detail)})
                continue
    except WebSocketDisconnect:
        pass
    except Exception:
        pass
    finally:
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
    @app.get("/privacy", include_in_schema=False)
    def serve_privacy():
        privacy_file = FRONTEND_DIR / "privacy.html"
        if not privacy_file.exists():
            raise HTTPException(status_code=404, detail="Privacy policy not found")
        return FileResponse(privacy_file)

    @app.get("/delete-account", include_in_schema=False)
    def serve_delete_account():
        delete_file = FRONTEND_DIR / "delete-account.html"
        if not delete_file.exists():
            raise HTTPException(status_code=404, detail="Account deletion page not found")
        return FileResponse(delete_file)

    @app.get("/", include_in_schema=False)
    def serve_index():
        return FileResponse(FRONTEND_DIR / "index.html")

    app.mount("/", StaticFiles(directory=str(FRONTEND_DIR)), name="frontend")
