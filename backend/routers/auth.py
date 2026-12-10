"""Authentication, session revocation, fallback sync, and profile management routes."""

import secrets
from typing import Optional

from fastapi import APIRouter, BackgroundTasks, Header, HTTPException, Request

from db import (
    _serialize_message,
    create_session,
    get_db_connection,
    get_username_for_token,
    require_auth_user,
)
from fallback_sync import (
    build_client_fallback_config,
    drain_fallback_into_sqlite,
    sync_directory_async,
    sync_directory_to_supabase_sync,
)
from schemas import (
    AvatarRequest,
    ChangePasswordRequest,
    DeleteAccountRequest,
    KeyBackupRequest,
    LoginRequest,
    PrivacySettingsRequest,
    RegisterRequest,
    UpdateHandleRequest,
)
from security import (
    check_account_lockout,
    clear_failed_logins,
    get_client_ip,
    hash_password,
    rate_limiter,
    record_audit_event,
    record_failed_login,
    session_token_hash,
    verify_password,
    verify_password_and_needs_rehash,
)
from ws_manager import manager

router = APIRouter()


@router.post("/api/register")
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
                   key_salt, key_iv, avatar, show_online_status, created_at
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
        "show_online_status": bool(row["show_online_status"]),
        "created_at": row["created_at"],
        "fallback": fallback_cfg,
    }


@router.post("/api/login")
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
                   key_salt, key_iv, avatar, show_online_status, created_at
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
        "show_online_status": bool(updated["show_online_status"]),
        "created_at": updated["created_at"],
        "fallback": fallback_cfg,
    }


@router.get("/api/auth/me")
def get_current_session(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute(
            "SELECT id, username, handle, display_name, public_key, avatar, show_online_status, created_at FROM users WHERE username = ?",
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
        "show_online_status": bool(row["show_online_status"]),
        "created_at": row["created_at"],
        "fallback": fallback_cfg,
    }


@router.get("/api/profile/privacy")
def get_privacy_settings(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute("SELECT show_online_status FROM users WHERE username = ?", (current_user,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="User not found")
        return {"status": "ok", "show_online_status": bool(row["show_online_status"])}
    finally:
        conn.close()


@router.put("/api/profile/privacy")
def update_privacy_settings(
    request: Request,
    payload: PrivacySettingsRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("privacy_update", current_user, limit=30, window_seconds=300)
    conn = get_db_connection()
    try:
        with conn:
            conn.execute(
                "UPDATE users SET show_online_status = ? WHERE username = ?",
                (1 if payload.show_online_status else 0, current_user),
            )
        record_audit_event(
            conn,
            "privacy_update",
            current_user,
            get_client_ip(request),
            "ok",
            f"show_online={payload.show_online_status}",
        )
    finally:
        conn.close()
    return {"status": "ok", "show_online_status": bool(payload.show_online_status)}


@router.get("/api/fallback/config")
def get_fallback_config(request: Request, authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("fallback_cfg", current_user, limit=30, window_seconds=60)
    conn = get_db_connection()
    try:
        return build_client_fallback_config(conn, current_user)
    finally:
        conn.close()


@router.post("/api/fallback/sync")
async def sync_fallback_now(authorization: Optional[str] = Header(default=None)) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("fallback_sync", current_user, limit=20, window_seconds=60)
    imported = await drain_fallback_into_sqlite(get_db_connection, manager, _serialize_message)
    await sync_directory_async(get_db_connection)
    return {"status": "ok", "imported": imported}


@router.post("/api/logout")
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


@router.post("/api/auth/logout-all")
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


@router.post("/api/keys/backup")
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


@router.put("/api/profile/avatar")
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


@router.put("/api/profile/handle")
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


@router.post("/api/profile/change-password")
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


@router.post("/api/profile/delete-account")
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
            conn.execute("DELETE FROM scheduled_messages WHERE sender = ? OR recipient = ?", (current_user, current_user))
            conn.execute("DELETE FROM group_members WHERE username = ?", (current_user,))
            conn.execute("DELETE FROM auth_failures WHERE LOWER(username) = LOWER(?)", (current_user,))
            conn.execute("DELETE FROM users WHERE id = ?", (user_id,))
        record_audit_event(conn, "delete_account", current_user, ip, "ok")
    finally:
        conn.close()
    await manager.disconnect_all_for_user(current_user, "Account deleted")
    background_tasks.add_task(sync_directory_to_supabase_sync, get_db_connection)
    return {"status": "deleted", "username": current_user}
