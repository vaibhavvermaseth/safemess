import hashlib
import base64
import sqlite3
from pathlib import Path

from fastapi import FastAPI, HTTPException, Query
from fastapi.responses import FileResponse

BASE_DIR = Path(__file__).resolve().parent
DB_PATH = BASE_DIR.parent / "backend" / "chat.db"

app = FastAPI(title="dev safeMess — Local Admin", version="1.0.0")


def get_db() -> sqlite3.Connection:
    if not DB_PATH.exists():
        raise HTTPException(status_code=404, detail=f"Database not found at {DB_PATH}")
    conn = sqlite3.connect(DB_PATH, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    return conn


def spki_fingerprint(pub_b64: str) -> str:
    try:
        raw = base64.b64decode(pub_b64)
        digest = hashlib.sha256(raw).hexdigest()[:32]
        return ":".join(digest[i : i + 4] for i in range(0, len(digest), 4))
    except Exception:
        return "invalid-key"


@app.get("/", include_in_schema=False)
def serve_index():
    return FileResponse(BASE_DIR / "index.html")


@app.get("/api/dev/overview")
def get_overview() -> dict:
    if not DB_PATH.exists():
        return {"db_exists": False, "users": [], "message_count": 0, "log_count": 0}

    conn = get_db()
    try:
        cols = {row["name"] for row in conn.execute("PRAGMA table_info(users)").fetchall()}
        has_backup_col = "encrypted_private_key" in cols

        select_cols = (
            "id, username, public_key, encrypted_private_key, created_at"
            if has_backup_col
            else "id, username, public_key, '' AS encrypted_private_key, created_at"
        )
        user_rows = conn.execute(
            f"SELECT {select_cols} FROM users ORDER BY id DESC"
        ).fetchall()

        msg_count = conn.execute("SELECT COUNT(*) AS c FROM messages").fetchone()["c"]
        has_logs = conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='client_logs'"
        ).fetchone()
        log_count = (
            conn.execute("SELECT COUNT(*) AS c FROM client_logs").fetchone()["c"]
            if has_logs
            else 0
        )

        users = []
        for row in user_rows:
            sent_count = conn.execute(
                "SELECT COUNT(*) AS c FROM messages WHERE sender = ? OR recipient = ?",
                (row["username"], row["username"]),
            ).fetchone()["c"]
            users.append(
                {
                    "id": row["id"],
                    "username": row["username"],
                    "fingerprint": spki_fingerprint(row["public_key"]),
                    "has_key_backup": bool(row["encrypted_private_key"]),
                    "message_count": sent_count,
                    "created_at": row["created_at"],
                }
            )
    finally:
        conn.close()

    return {
        "db_exists": True,
        "users": users,
        "message_count": msg_count,
        "log_count": log_count,
    }


@app.delete("/api/dev/users/{username}")
def delete_user(
    username: str,
    delete_messages: bool = Query(default=True),
) -> dict:
    conn = get_db()
    try:
        row = conn.execute(
            "SELECT id, username FROM users WHERE username = ?",
            (username,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail=f"User '{username}' not found")

        with conn:
            conn.execute("DELETE FROM users WHERE username = ?", (username,))
            has_sessions = conn.execute(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='sessions'"
            ).fetchone()
            if has_sessions:
                conn.execute("DELETE FROM sessions WHERE username = ?", (username,))
            if delete_messages:
                conn.execute(
                    "DELETE FROM messages WHERE sender = ? OR recipient = ?",
                    (username, username),
                )
    finally:
        conn.close()

    return {"status": "ok", "deleted": username, "deleted_messages": delete_messages}


@app.get("/api/dev/logs")
def get_logs(limit: int = Query(default=50, ge=1, le=200)) -> dict:
    if not DB_PATH.exists():
        return {"logs": []}
    conn = get_db()
    try:
        has_logs = conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='client_logs'"
        ).fetchone()
        if not has_logs:
            return {"logs": []}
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


@app.delete("/api/dev/logs")
def clear_logs() -> dict:
    if not DB_PATH.exists():
        return {"status": "ok"}
    conn = get_db()
    try:
        with conn:
            conn.execute("DELETE FROM client_logs")
    finally:
        conn.close()
    return {"status": "ok"}
