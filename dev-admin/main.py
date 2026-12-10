import base64
import hashlib
import re
import shutil
import sqlite3
import sys
from datetime import datetime, timezone
from pathlib import Path

from fastapi import FastAPI, HTTPException, Query
from fastapi.responses import FileResponse

BASE_DIR = Path(__file__).resolve().parent
REPO_DIR = BASE_DIR.parent
DB_PATH = REPO_DIR / "backend" / "chat.db"

SOFT_DB_CAP_BYTES = 5 * 1024 * 1024 * 1024
HARD_DB_CAP_BYTES = 10 * 1024 * 1024 * 1024

app = FastAPI(title="dev safeMess — Local Admin", version="1.1.0")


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


def _db_total_bytes() -> int:
    total = 0
    for suffix in ("", "-wal", "-shm"):
        p = Path(f"{DB_PATH}{suffix}")
        if p.exists():
            total += p.stat().st_size
    return total


def _read_android_build_info() -> dict:
    gradle_file = REPO_DIR / "android" / "app" / "build.gradle.kts"
    apk_file = REPO_DIR / "android" / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk"
    info = {
        "version_code": None,
        "version_name": None,
        "apk_exists": apk_file.exists(),
        "apk_size_bytes": apk_file.stat().st_size if apk_file.exists() else 0,
        "apk_updated_at": (
            datetime.fromtimestamp(apk_file.stat().st_mtime, tz=timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
            if apk_file.exists()
            else None
        ),
    }
    if gradle_file.exists():
        text = gradle_file.read_text(encoding="utf-8", errors="ignore")
        m_code = re.search(r"versionCode\s*=\s*(\d+)", text)
        m_name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
        if m_code:
            info["version_code"] = int(m_code.group(1))
        if m_name:
            info["version_name"] = m_name.group(1)
    return info


@app.get("/", include_in_schema=False)
def serve_index():
    return FileResponse(BASE_DIR / "index.html", headers={"Cache-Control": "no-store"})


@app.get("/api/dev/overview")
def get_overview() -> dict:
    disk = shutil.disk_usage(DB_PATH.parent if DB_PATH.parent.exists() else REPO_DIR)
    android_info = _read_android_build_info()

    if not DB_PATH.exists():
        return {
            "db_exists": False,
            "users": [],
            "message_count": 0,
            "log_count": 0,
            "error_count": 0,
            "storage": {
                "db_size_bytes": 0,
                "soft_cap_bytes": SOFT_DB_CAP_BYTES,
                "hard_cap_bytes": HARD_DB_CAP_BYTES,
                "disk_total_bytes": disk.total,
                "disk_used_bytes": disk.used,
                "disk_free_bytes": disk.free,
            },
            "android": android_info,
            "runtime": {
                "python_version": sys.version.split()[0],
                "sqlite_version": sqlite3.sqlite_version,
            },
        }

    conn = get_db()
    try:
        user_cols = {row["name"] for row in conn.execute("PRAGMA table_info(users)").fetchall()}
        msg_cols = {row["name"] for row in conn.execute("PRAGMA table_info(messages)").fetchall()}
        has_backup_col = "encrypted_private_key" in user_cols
        has_avatar_col = "avatar" in user_cols
        has_is_media = "is_media" in msg_cols

        if has_backup_col and has_avatar_col:
            user_rows = conn.execute(
                "SELECT id, username, public_key, encrypted_private_key, avatar, created_at FROM users ORDER BY id DESC"
            ).fetchall()
        elif has_backup_col:
            user_rows = conn.execute(
                "SELECT id, username, public_key, encrypted_private_key, '' AS avatar, created_at FROM users ORDER BY id DESC"
            ).fetchall()
        elif has_avatar_col:
            user_rows = conn.execute(
                "SELECT id, username, public_key, '' AS encrypted_private_key, avatar, created_at FROM users ORDER BY id DESC"
            ).fetchall()
        else:
            user_rows = conn.execute(
                "SELECT id, username, public_key, '' AS encrypted_private_key, '' AS avatar, created_at FROM users ORDER BY id DESC"
            ).fetchall()

        msg_count = conn.execute("SELECT COUNT(*) AS c FROM messages").fetchone()["c"]
        if has_is_media:
            text_stats = conn.execute(
                "SELECT COUNT(*) AS c, COALESCE(SUM(LENGTH(ciphertext) + LENGTH(iv)), 0) AS b FROM messages WHERE is_media = 0"
            ).fetchone()
            media_stats = conn.execute(
                "SELECT COUNT(*) AS c, COALESCE(SUM(LENGTH(ciphertext) + LENGTH(iv)), 0) AS b FROM messages WHERE is_media = 1"
            ).fetchone()
        else:
            text_stats = conn.execute(
                "SELECT COUNT(*) AS c, COALESCE(SUM(LENGTH(ciphertext) + LENGTH(iv)), 0) AS b FROM messages"
            ).fetchone()
            media_stats = {"c": 0, "b": 0}

        has_sessions = conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='sessions'"
        ).fetchone()
        session_count = (
            conn.execute("SELECT COUNT(*) AS c FROM sessions").fetchone()["c"]
            if has_sessions
            else 0
        )

        has_sec_logs = conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='security_audit_logs'"
        ).fetchone()
        if has_sec_logs:
            log_count = conn.execute("SELECT COUNT(*) AS c FROM security_audit_logs").fetchone()["c"]
            error_count = conn.execute(
                "SELECT COUNT(*) AS c FROM security_audit_logs WHERE LOWER(outcome) IN ('denied', 'locked', 'error')"
            ).fetchone()["c"]
            warn_count = conn.execute(
                "SELECT COUNT(*) AS c FROM security_audit_logs WHERE LOWER(outcome) IN ('conflict', 'warn')"
            ).fetchone()["c"]
        else:
            log_count = 0
            error_count = 0
            warn_count = 0

        page_size = conn.execute("PRAGMA page_size").fetchone()[0]
        freelist_count = conn.execute("PRAGMA freelist_count").fetchone()[0]
        auto_vacuum = conn.execute("PRAGMA auto_vacuum").fetchone()[0]

        users = []
        for row in user_rows:
            uname = row["username"]
            sent_row = conn.execute(
                "SELECT COUNT(*) AS c, COALESCE(SUM(LENGTH(ciphertext) + LENGTH(iv)), 0) AS b FROM messages WHERE sender = ?",
                (uname,),
            ).fetchone()
            recv_row = conn.execute(
                "SELECT COUNT(*) AS c, COALESCE(SUM(LENGTH(ciphertext) + LENGTH(iv)), 0) AS b FROM messages WHERE recipient = ?",
                (uname,),
            ).fetchone()
            pending_media_row = (
                conn.execute(
                    "SELECT COUNT(*) AS c, COALESCE(SUM(LENGTH(ciphertext) + LENGTH(iv)), 0) AS b FROM messages WHERE (sender = ? OR recipient = ?) AND is_media = 1",
                    (uname, uname),
                ).fetchone()
                if has_is_media
                else {"c": 0, "b": 0}
            )
            user_sessions = (
                conn.execute(
                    "SELECT COUNT(*) AS c FROM sessions WHERE username = ?",
                    (uname,),
                ).fetchone()["c"]
                if has_sessions
                else 0
            )
            profile_bytes = (
                len(row["public_key"] or "")
                + len(row["encrypted_private_key"] or "")
                + len(row["avatar"] or "")
            )
            # Sent payload bytes + profile bytes represent storage attributed to this user
            total_user_bytes = sent_row["b"] + profile_bytes
            users.append(
                {
                    "id": row["id"],
                    "username": uname,
                    "fingerprint": spki_fingerprint(row["public_key"]),
                    "has_key_backup": bool(row["encrypted_private_key"]),
                    "has_avatar": bool(row["avatar"]),
                    "sent_count": sent_row["c"],
                    "received_count": recv_row["c"],
                    "message_count": sent_row["c"] + recv_row["c"],
                    "sent_bytes": sent_row["b"],
                    "profile_bytes": profile_bytes,
                    "storage_bytes": total_user_bytes,
                    "pending_media_count": pending_media_row["c"],
                    "pending_media_bytes": pending_media_row["b"],
                    "active_sessions": user_sessions,
                    "created_at": row["created_at"],
                }
            )
    finally:
        conn.close()

    db_size = _db_total_bytes()
    return {
        "db_exists": True,
        "users": users,
        "message_count": msg_count,
        "log_count": log_count,
        "error_count": error_count,
        "warn_count": warn_count,
        "session_count": session_count,
        "storage": {
            "db_path": str(DB_PATH),
            "db_size_bytes": db_size,
            "soft_cap_bytes": SOFT_DB_CAP_BYTES,
            "hard_cap_bytes": HARD_DB_CAP_BYTES,
            "soft_usage_pct": round((db_size / SOFT_DB_CAP_BYTES) * 100, 4),
            "hard_usage_pct": round((db_size / HARD_DB_CAP_BYTES) * 100, 4),
            "text_message_count": text_stats["c"],
            "text_payload_bytes": text_stats["b"],
            "pending_media_count": media_stats["c"],
            "pending_media_bytes": media_stats["b"],
            "reclaimable_bytes": page_size * freelist_count,
            "auto_vacuum_mode": auto_vacuum,
            "disk_total_bytes": disk.total,
            "disk_used_bytes": disk.used,
            "disk_free_bytes": disk.free,
        },
        "android": android_info,
        "runtime": {
            "python_version": sys.version.split()[0],
            "sqlite_version": sqlite3.sqlite_version,
        },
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


@app.post("/api/dev/vacuum")
def vacuum_database() -> dict:
    conn = get_db()
    before = _db_total_bytes()
    try:
        conn.execute("VACUUM")
    finally:
        conn.close()
    after = _db_total_bytes()
    return {
        "status": "ok",
        "before_bytes": before,
        "after_bytes": after,
        "reclaimed_bytes": max(0, before - after),
    }


@app.delete("/api/dev/media-queue")
def clear_pending_media() -> dict:
    conn = get_db()
    try:
        msg_cols = {row["name"] for row in conn.execute("PRAGMA table_info(messages)").fetchall()}
        if "is_media" not in msg_cols:
            return {"status": "ok", "deleted_count": 0}
        with conn:
            cur = conn.execute("DELETE FROM messages WHERE is_media = 1")
            deleted = cur.rowcount
        conn.execute("PRAGMA incremental_vacuum(500)")
    finally:
        conn.close()
    return {"status": "ok", "deleted_count": deleted}


@app.get("/api/dev/logs")
def get_logs(
    limit: int = Query(default=100, ge=1, le=500),
    level: str = Query(default="all"),
) -> dict:
    if not DB_PATH.exists():
        return {"logs": []}
    conn = get_db()
    try:
        has_sec = conn.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='security_audit_logs'"
        ).fetchone()
        if not has_sec:
            return {"logs": []}
        cleaned_level = level.strip().lower()
        if cleaned_level and cleaned_level != "all":
            rows = conn.execute(
                """
                SELECT id, actor AS username, outcome AS level, event_type AS event, details, ip_address AS user_agent, created_at
                FROM security_audit_logs
                WHERE LOWER(outcome) = ?
                ORDER BY id DESC
                LIMIT ?
                """,
                (cleaned_level, limit),
            ).fetchall()
        else:
            rows = conn.execute(
                """
                SELECT id, actor AS username, outcome AS level, event_type AS event, details, ip_address AS user_agent, created_at
                FROM security_audit_logs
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
            has_sec = conn.execute(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='security_audit_logs'"
            ).fetchone()
            if has_sec:
                conn.execute("DELETE FROM security_audit_logs")
    finally:
        conn.close()
    return {"status": "ok"}
