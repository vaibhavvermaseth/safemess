import hashlib
import hmac
import json
import re
import secrets
import sqlite3
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Dict, Optional

from fastapi import FastAPI, Header, HTTPException, Query, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, field_validator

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


def create_session(conn: sqlite3.Connection, username: str) -> str:
    token = secrets.token_urlsafe(32)
    with conn:
        conn.execute(
            "INSERT INTO sessions (token, username) VALUES (?, ?)",
            (token, username),
        )
    return token


def get_username_for_token(token: Optional[str]) -> Optional[str]:
    if not token:
        return None
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT username FROM sessions WHERE token = ?",
            (token,),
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

            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS sessions (
                    token TEXT PRIMARY KEY,
                    username TEXT NOT NULL,
                    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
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
                    timestamp DATETIME DEFAULT CURRENT_TIMESTAMP
                )
                """
            )
            msg_cols = {row["name"] for row in conn.execute("PRAGMA table_info(messages)").fetchall()}
            if "edited" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN edited INTEGER NOT NULL DEFAULT 0")
            if "is_media" not in msg_cols:
                conn.execute("ALTER TABLE messages ADD COLUMN is_media INTEGER NOT NULL DEFAULT 0")

            conn.execute("PRAGMA auto_vacuum = INCREMENTAL")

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


class ClientLogRequest(BaseModel):
    username: Optional[str] = None
    level: str = "info"
    event: str
    details: Optional[str] = None
    user_agent: Optional[str] = None


class ConnectionManager:
    def __init__(self) -> None:
        self.active_connections: Dict[str, WebSocket] = {}

    async def connect(self, username: str, websocket: WebSocket) -> None:
        await websocket.accept()
        previous = self.active_connections.get(username)
        if previous is not None and previous is not websocket:
            try:
                await previous.close(code=1000, reason="Replaced by new connection")
            except Exception:
                pass
        self.active_connections[username] = websocket

    def disconnect(self, username: str, websocket: WebSocket) -> None:
        current = self.active_connections.get(username)
        if current is websocket:
            del self.active_connections[username]

    async def send_personal_json(self, username: str, payload: dict) -> bool:
        websocket = self.active_connections.get(username)
        if websocket is None:
            return False
        try:
            await websocket.send_json(payload)
            return True
        except Exception:
            self.disconnect(username, websocket)
            return False


manager = ConnectionManager()


@asynccontextmanager
async def lifespan(_: FastAPI):
    init_db()
    yield


app = FastAPI(
    title="safeMess Zero-Knowledge E2EE Backend",
    version="1.4.0",
    lifespan=lifespan,
)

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
def register_user(payload: RegisterRequest) -> dict:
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
        with conn:
            conn.execute(
                """
                INSERT INTO users (username, password_hash, public_key, encrypted_private_key, key_salt, key_iv)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                (
                    payload.username,
                    pw_hash,
                    payload.public_key,
                    payload.encrypted_private_key.strip(),
                    payload.key_salt.strip(),
                    payload.key_iv.strip(),
                ),
            )
        token = create_session(conn, payload.username)
        row = conn.execute(
            """
            SELECT id, username, public_key, encrypted_private_key, key_salt, key_iv, avatar, created_at
            FROM users WHERE username = ?
            """,
            (payload.username,),
        ).fetchone()
    finally:
        conn.close()

    return {
        "status": "ok",
        "token": token,
        "id": row["id"],
        "username": row["username"],
        "public_key": row["public_key"],
        "encrypted_private_key": row["encrypted_private_key"],
        "key_salt": row["key_salt"],
        "key_iv": row["key_iv"],
        "avatar": row["avatar"],
        "created_at": row["created_at"],
    }


@app.post("/api/login")
def login_user(payload: LoginRequest) -> dict:
    conn = get_db_connection()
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
                with conn:
                    conn.execute(
                        "UPDATE users SET public_key = ? WHERE username = ?",
                        (new_pub, actual_username),
                    )
        token = create_session(conn, actual_username)
        updated = conn.execute(
            """
            SELECT id, username, public_key, encrypted_private_key, key_salt, key_iv, avatar, created_at
            FROM users WHERE username = ?
            """,
            (actual_username,),
        ).fetchone()
    finally:
        conn.close()

    return {
        "status": "ok",
        "token": token,
        "id": updated["id"],
        "username": updated["username"],
        "public_key": updated["public_key"],
        "encrypted_private_key": updated["encrypted_private_key"],
        "key_salt": updated["key_salt"],
        "key_iv": updated["key_iv"],
        "avatar": updated["avatar"],
        "created_at": updated["created_at"],
    }


@app.get("/api/auth/me")
def get_current_session(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, username, public_key, avatar, created_at FROM users WHERE username = ?",
            (current_user,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=401, detail="User no longer exists")
    finally:
        conn.close()
    return {
        "status": "ok",
        "id": row["id"],
        "username": row["username"],
        "public_key": row["public_key"],
        "avatar": row["avatar"],
        "created_at": row["created_at"],
    }


@app.post("/api/logout")
def logout_user(authorization: Optional[str] = Header(default=None)) -> dict:
    if authorization and authorization.startswith("Bearer "):
        token = authorization.removeprefix("Bearer ").strip()
        conn = get_db_connection()
        try:
            with conn:
                conn.execute("DELETE FROM sessions WHERE token = ?", (token,))
        finally:
            conn.close()
    return {"status": "ok"}


@app.post("/api/keys/backup")
def save_key_backup(
    payload: KeyBackupRequest,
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
    return {"status": "ok"}


@app.put("/api/profile/avatar")
def update_avatar(
    payload: AvatarRequest,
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


@app.get("/api/users/search")
def search_users(
    q: str = Query(default="", max_length=64),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    query = q.strip()

    conn = get_db_connection()
    try:
        if query:
            rows = conn.execute(
                """
                SELECT username, avatar, created_at
                FROM users
                WHERE username LIKE ? AND username != ?
                ORDER BY username ASC
                LIMIT 25
                """,
                (f"%{query}%", current_user),
            ).fetchall()
        else:
            rows = conn.execute(
                """
                SELECT username, avatar, created_at
                FROM users
                WHERE username != ?
                ORDER BY created_at DESC
                LIMIT 25
                """,
                (current_user,),
            ).fetchall()
    finally:
        conn.close()

    return {
        "users": [
            {
                "username": row["username"],
                "avatar": row["avatar"],
                "created_at": row["created_at"],
                "online": row["username"] in manager.active_connections,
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


@app.get("/api/messages/{user1}/{user2}")
def get_message_history(
    user1: str,
    user2: str,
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
            SELECT id, sender, recipient, ciphertext, iv, edited, is_media, timestamp
            FROM messages
            WHERE (sender = ? AND recipient = ?)
               OR (sender = ? AND recipient = ?)
            ORDER BY timestamp ASC, id ASC
            """,
            (u1, u2, u2, u1),
        ).fetchall()
    finally:
        conn.close()

    return {
        "messages": [
            {
                "id": row["id"],
                "sender": row["sender"],
                "recipient": row["recipient"],
                "ciphertext": row["ciphertext"],
                "iv": row["iv"],
                "edited": bool(row["edited"]),
                "is_media": bool(row["is_media"]),
                "timestamp": row["timestamp"],
            }
            for row in rows
        ]
    }


@app.post("/api/messages/{message_id}/ack-delivered")
def ack_media_delivered(
    message_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    """Deletes a temporary store-and-forward media message once recipient downloads it."""
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, recipient, is_media FROM messages WHERE id = ?",
            (message_id,),
        ).fetchone()
        if row is not None and row["recipient"] == current_user and row["is_media"] == 1:
            with conn:
                conn.execute("DELETE FROM messages WHERE id = ?", (message_id,))
            conn.execute("PRAGMA incremental_vacuum(500)")
    finally:
        conn.close()
    return {"status": "ok", "deleted_media_id": message_id}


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
def submit_client_log(payload: ClientLogRequest) -> dict:
    conn = get_db_connection()
    try:
        with conn:
            cursor = conn.execute(
                """
                INSERT INTO client_logs (username, level, event, details, user_agent)
                VALUES (?, ?, ?, ?, ?)
                """,
                (
                    (payload.username or "").strip() or None,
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


@app.get("/api/logs")
def get_client_logs(limit: int = Query(default=50, ge=1, le=200)) -> dict:
    conn = get_db_connection()
    try:
        rows = conn.execute(
            """
            SELECT id, username, level, event, details, user_agent, created_at
            FROM client_logs
            ORDER BY id DESC
            LIMIT ?
            """,
            (limit,),
        ).fetchall()
    finally:
        conn.close()

    return {
        "logs": [
            {
                "id": r["id"],
                "username": r["username"],
                "level": r["level"],
                "event": r["event"],
                "details": r["details"],
                "user_agent": r["user_agent"],
                "created_at": r["created_at"],
            }
            for r in rows
        ]
    }


@app.websocket("/ws/{username}")
async def websocket_endpoint(
    websocket: WebSocket,
    username: str,
    token: Optional[str] = Query(default=None),
) -> None:
    cleaned_user = username.strip()
    auth_user = get_username_for_token(token)
    if not cleaned_user or auth_user != cleaned_user:
        await websocket.close(code=1008, reason="Unauthorized WebSocket connection")
        return

    await manager.connect(cleaned_user, websocket)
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
                    conn = get_db_connection()
                    try:
                        row = conn.execute(
                            "SELECT id, recipient, is_media FROM messages WHERE id = ?",
                            (msg_id,),
                        ).fetchone()
                        if row is not None and row["recipient"] == cleaned_user and row["is_media"] == 1:
                            with conn:
                                conn.execute("DELETE FROM messages WHERE id = ?", (msg_id,))
                            conn.execute("PRAGMA incremental_vacuum(500)")
                    finally:
                        conn.close()
                continue

            recipient = str(data.get("recipient", "")).strip()
            ciphertext = str(data.get("ciphertext", "")).strip()
            iv = str(data.get("iv", "")).strip()
            is_media = bool(data.get("is_media", False)) or len(ciphertext) > 8192

            if not recipient or not ciphertext or not iv:
                await websocket.send_json(
                    {"type": "error", "detail": "Missing recipient, ciphertext, or iv"}
                )
                continue

            if len(ciphertext) > MAX_CIPHERTEXT_CHARS:
                await websocket.send_json(
                    {"type": "error", "detail": "Payload too large (max 8 MB encrypted)"}
                )
                continue

            conn = get_db_connection()
            try:
                if not enforce_storage_limits(conn):
                    await websocket.send_json(
                        {"type": "error", "detail": "Server storage limit (10 GB) reached"}
                    )
                    continue
                with conn:
                    cursor = conn.execute(
                        """
                        INSERT INTO messages (sender, recipient, ciphertext, iv, is_media)
                        VALUES (?, ?, ?, ?, ?)
                        """,
                        (cleaned_user, recipient, ciphertext, iv, 1 if is_media else 0),
                    )
                    msg_id = cursor.lastrowid
                row = conn.execute(
                    "SELECT id, sender, recipient, ciphertext, iv, edited, is_media, timestamp FROM messages WHERE id = ?",
                    (msg_id,),
                ).fetchone()
            finally:
                conn.close()

            outbound = {
                "type": "message",
                "id": row["id"],
                "sender": row["sender"],
                "recipient": row["recipient"],
                "ciphertext": row["ciphertext"],
                "iv": row["iv"],
                "edited": bool(row["edited"]),
                "is_media": bool(row["is_media"]),
                "timestamp": row["timestamp"],
            }

            if recipient != cleaned_user:
                await manager.send_personal_json(recipient, outbound)

            await manager.send_personal_json(
                cleaned_user,
                {
                    **outbound,
                    "type": "ack",
                },
            )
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
