import base64
import hashlib
import json
import os
import re
import secrets
import sqlite3
import time
from contextlib import closing
import http.client
from typing import Callable, Optional
from urllib.parse import urlencode, urlsplit

from fastapi import APIRouter, BackgroundTasks, Cookie, Header, HTTPException, Request as FastAPIRequest
from fastapi.responses import HTMLResponse, JSONResponse, RedirectResponse
from pydantic import BaseModel, Field, field_validator

from security import (
    MAX_PASSWORD_LENGTH,
    MIN_PASSWORD_LENGTH,
    get_client_ip,
    rate_limiter,
    record_audit_event,
    validate_base64_blob,
    validate_display_name,
    validate_handle,
    validate_spki_public_key,
)


class FinishSignIn(BaseModel):
    ticket: str = Field(min_length=43, max_length=43)


class StartFlowRequest(BaseModel):
    client: str = "web"


class GoogleSignupRequest(BaseModel):
    ticket: str = Field(min_length=43, max_length=43)
    username: str
    display_name: str = ""
    password: str
    public_key: str
    encrypted_private_key: str = ""
    key_salt: str = ""
    key_iv: str = ""

    @field_validator("username")
    @classmethod
    def validate_username_field(cls, value: str) -> str:
        ok, norm, reason = validate_handle(value)
        if not ok:
            raise ValueError(reason or "Invalid username")
        return norm

    @field_validator("display_name")
    @classmethod
    def validate_display_name_field(cls, value: str) -> str:
        return validate_display_name(value)

    @field_validator("password")
    @classmethod
    def validate_password(cls, value: str) -> str:
        if len(value) < MIN_PASSWORD_LENGTH or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError(f"Password must be {MIN_PASSWORD_LENGTH}–{MAX_PASSWORD_LENGTH} characters")
        return value

    @field_validator("public_key")
    @classmethod
    def validate_public_key_field(cls, value: str) -> str:
        return validate_spki_public_key(value)

    @field_validator("encrypted_private_key")
    @classmethod
    def validate_enc_priv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=32, max_bytes=4096, field_name="encrypted_private_key")

    @field_validator("key_salt")
    @classmethod
    def validate_key_salt(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=8, max_bytes=64, field_name="key_salt")

    @field_validator("key_iv")
    @classmethod
    def validate_key_iv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=12, max_bytes=16, field_name="key_iv")


def _suggest_username(user_obj: dict) -> str:
    email = str(user_obj.get("email") or "").strip()
    meta = user_obj.get("user_metadata")
    full_name = ""
    if isinstance(meta, dict):
        full_name = str(meta.get("full_name") or meta.get("name") or "").strip()
    raw = email.split("@", 1)[0] if email else full_name
    cleaned = re.sub(r"[^a-z0-9._]", "", raw.lower())
    cleaned = re.sub(r"\.{2,}", ".", cleaned).strip(".")[:30]
    ok, norm, _ = validate_handle(cleaned)
    return norm if ok else ""


def google_auth_router(
    connect: Callable,
    hash_password: Callable,
    issue_session: Callable,
    require_auth_user: Callable,
    build_fallback_config: Callable,
    on_directory_changed: Optional[Callable] = None,
):
    router = APIRouter(prefix="/api/oauth/google")
    headers = {"Cache-Control": "no-store", "Referrer-Policy": "no-referrer"}
    cookie_name = "safemess_google_flow"
    callback_path = "/api/oauth/google/callback"

    def settings():
        supabase = os.environ.get("SUPABASE_URL", "").rstrip("/")
        project = urlsplit(supabase)
        key = os.environ.get("SUPABASE_PUBLISHABLE_KEY", "").strip()
        base_url = os.environ.get("SAFEMESS_OAUTH_BASE_URL", "").rstrip("/")
        base = urlsplit(base_url)
        secure = base.scheme == "https"
        loopback = base.scheme == "http" and base.hostname in {"localhost", "127.0.0.1", "::1"}
        if not (
            project.scheme == "https"
            and project.hostname
            and key
            and not (project.path or project.query or project.fragment or project.username)
            and (secure or loopback)
            and base.hostname
            and not (base.path or base.query or base.fragment or base.username)
        ):
            raise HTTPException(503, "Google sign-in is not configured on this server")
        return supabase, key, base_url, secure

    def digest(value: str) -> str:
        return hashlib.sha256(value.encode()).hexdigest()

    def ensure_tables(conn: sqlite3.Connection) -> None:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS google_sign_in (
                ticket_hash TEXT PRIMARY KEY,
                launch_hash TEXT UNIQUE NOT NULL,
                verifier TEXT NOT NULL,
                expires_at INTEGER NOT NULL,
                subject TEXT,
                error INTEGER NOT NULL DEFAULT 0,
                link_user_id INTEGER DEFAULT NULL,
                suggested_username TEXT NOT NULL DEFAULT '',
                client_type TEXT NOT NULL DEFAULT 'web'
            )
            """
        )
        cols = {row["name"] for row in conn.execute("PRAGMA table_info(google_sign_in)").fetchall()}
        if "link_user_id" not in cols:
            conn.execute("ALTER TABLE google_sign_in ADD COLUMN link_user_id INTEGER DEFAULT NULL")
        if "suggested_username" not in cols:
            conn.execute("ALTER TABLE google_sign_in ADD COLUMN suggested_username TEXT NOT NULL DEFAULT ''")
        if "client_type" not in cols:
            conn.execute("ALTER TABLE google_sign_in ADD COLUMN client_type TEXT NOT NULL DEFAULT 'web'")
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS google_accounts (
                subject TEXT PRIMARY KEY,
                user_id INTEGER UNIQUE NOT NULL
            )
            """
        )

    def _create_flow(conn: sqlite3.Connection, link_user_id: Optional[int], client_type: str = "web") -> tuple[str, str]:
        ticket = secrets.token_urlsafe(32)
        launch = secrets.token_urlsafe(32)
        now = int(time.time())
        normalized_client = "android" if str(client_type).strip().lower() == "android" else "web"
        ensure_tables(conn)
        conn.execute("DELETE FROM google_sign_in WHERE expires_at <= ?", (now,))
        conn.execute(
            """
            INSERT INTO google_sign_in
                (ticket_hash, launch_hash, verifier, expires_at, subject, error, link_user_id, suggested_username, client_type)
            VALUES (?, ?, ?, ?, NULL, 0, ?, '', ?)
            """,
            (digest(ticket), digest(launch), secrets.token_urlsafe(48), now + 300, link_user_id, normalized_client),
        )
        return ticket, launch

    def _auth_response_payload(conn: sqlite3.Connection, row: sqlite3.Row, token: str) -> dict:
        handle = (row["handle"] or row["username"]).lower()
        return {
            "status": "ok",
            "token": token,
            "id": row["id"],
            "username": row["username"],
            "handle": handle,
            "display_name": row["display_name"] or "",
            "public_key": row["public_key"],
            "encrypted_private_key": row["encrypted_private_key"],
            "key_salt": row["key_salt"],
            "key_iv": row["key_iv"],
            "avatar": row["avatar"],
            "created_at": row["created_at"],
            "fallback": build_fallback_config(conn, row["username"]),
        }

    @router.get("/config")
    def config():
        try:
            settings()
        except HTTPException:
            return {"enabled": False}
        return {"enabled": True}

    @router.get("/status")
    def link_status(authorization: Optional[str] = Header(default=None)):
        current_user = require_auth_user(authorization)
        enabled = True
        try:
            settings()
        except HTTPException:
            enabled = False
        with closing(connect()) as conn:
            ensure_tables(conn)
            row = conn.execute("SELECT id FROM users WHERE username = ?", (current_user,)).fetchone()
            if not row:
                raise HTTPException(401, "User not found")
            linked = conn.execute(
                "SELECT 1 FROM google_accounts WHERE user_id = ?",
                (row["id"],),
            ).fetchone()
        return {"enabled": enabled, "linked": linked is not None}

    @router.post("/start")
    def start(request: FastAPIRequest, payload: Optional[StartFlowRequest] = None):
        rate_limiter.check("oauth_start", get_client_ip(request), limit=25, window_seconds=60)
        _, _, base_url, _ = settings()
        client_type = payload.client if payload is not None else "web"
        with closing(connect()) as conn, conn:
            ticket, launch = _create_flow(conn, link_user_id=None, client_type=client_type)
        return JSONResponse(
            {"ticket": ticket, "url": f"{base_url}/api/oauth/google/launch/{launch}"},
            headers=headers,
        )

    @router.post("/link/start")
    def start_link(
        request: FastAPIRequest,
        payload: Optional[StartFlowRequest] = None,
        authorization: Optional[str] = Header(default=None),
    ):
        current_user = require_auth_user(authorization)
        rate_limiter.check("oauth_link", current_user, limit=10, window_seconds=300)
        _, _, base_url, _ = settings()
        client_type = payload.client if payload is not None else "web"
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            user_row = conn.execute("SELECT id FROM users WHERE username = ?", (current_user,)).fetchone()
            if not user_row:
                raise HTTPException(401, "User not found")
            existing = conn.execute(
                "SELECT 1 FROM google_accounts WHERE user_id = ?",
                (user_row["id"],),
            ).fetchone()
            if existing is not None:
                raise HTTPException(409, "A Google account is already linked to your profile")
            ticket, launch = _create_flow(conn, link_user_id=user_row["id"], client_type=client_type)
            record_audit_event(conn, "google_link_start", current_user, get_client_ip(request), "ok")
        return JSONResponse(
            {"ticket": ticket, "url": f"{base_url}/api/oauth/google/launch/{launch}"},
            headers=headers,
        )

    @router.get("/launch/{launch}")
    def launch_browser(request: FastAPIRequest, launch: str):
        rate_limiter.check("oauth_launch", get_client_ip(request), limit=30, window_seconds=60)
        supabase, _, base_url, secure = settings()
        with closing(connect()) as conn:
            ensure_tables(conn)
            row = conn.execute(
                """
                SELECT verifier FROM google_sign_in
                WHERE launch_hash = ? AND expires_at > ? AND verifier <> ''
                """,
                (digest(launch), int(time.time())),
            ).fetchone()
        if row is None:
            raise HTTPException(410, "Google sign-in has expired")
        challenge = (
            base64.urlsafe_b64encode(hashlib.sha256(row["verifier"].encode()).digest())
            .decode()
            .rstrip("=")
        )
        query = urlencode(
            {
                "provider": "google",
                "redirect_to": base_url + callback_path,
                "code_challenge": challenge,
                "code_challenge_method": "s256",
            }
        )
        response = RedirectResponse(f"{supabase}/auth/v1/authorize?{query}", headers=headers)
        response.set_cookie(
            cookie_name,
            launch,
            max_age=300,
            httponly=True,
            secure=secure,
            samesite="lax",
            path=callback_path,
        )
        return response

    @router.get("/callback")
    def callback(request: FastAPIRequest, code: str = "", flow: str = Cookie(default="", alias=cookie_name)):
        rate_limiter.check("oauth_callback", get_client_ip(request), limit=30, window_seconds=60)
        supabase, key, _, secure = settings()
        launch_hash = digest(flow)
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            conn.execute("BEGIN IMMEDIATE")
            row = conn.execute(
                """
                SELECT verifier, client_type FROM google_sign_in
                WHERE launch_hash = ? AND expires_at > ? AND verifier <> ''
                """,
                (launch_hash, int(time.time())),
            ).fetchone()
            if row:
                conn.execute("UPDATE google_sign_in SET verifier = '' WHERE launch_hash = ?", (launch_hash,))
        client_type = row["client_type"] if row else "web"
        subject = None
        suggested = ""
        if row and code:
            try:
                parsed = urlsplit(f"{supabase}/auth/v1/token?grant_type=pkce")
                if parsed.scheme != "https" or not parsed.hostname:
                    raise ValueError("Invalid Supabase URL scheme")
                path = f"{parsed.path}?{parsed.query}" if parsed.query else parsed.path
                hc = http.client.HTTPSConnection(parsed.hostname, parsed.port or 443, timeout=10)
                try:
                    hc.request(
                        "POST",
                        path,
                        body=json.dumps({"auth_code": code, "code_verifier": row["verifier"]}).encode(),
                        headers={"apikey": key, "Content-Type": "application/json"},
                    )
                    resp = hc.getresponse()
                    if resp.status >= 400:
                        raise ValueError(f"OAuth token exchange HTTP {resp.status}")
                    payload = json.loads(resp.read().decode("utf-8"))
                finally:
                    hc.close()
                user_obj = payload.get("user") or {}
                subject = user_obj.get("id")
                suggested = _suggest_username(user_obj)
                if not isinstance(subject, str) or not subject:
                    subject = None
            except (http.client.HTTPException, TimeoutError, ValueError, KeyError, TypeError, OSError):
                subject = None
        if row:
            with closing(connect()) as conn, conn:
                conn.execute(
                    """
                    UPDATE google_sign_in
                    SET subject = ?, error = ?, suggested_username = ?
                    WHERE launch_hash = ?
                    """,
                    (subject, int(not subject), suggested, launch_hash),
                )
        if client_type == "android":
            deep_link = f"safemess://oauth/google?status={'ok' if subject else 'error'}"
            response = RedirectResponse(deep_link, status_code=302, headers=headers)
        else:
            message = "Google sign-in confirmed." if subject else "Google sign-in could not be completed."
            response = HTMLResponse(
                f"<script>try{{window.close();}}catch(e){{}}</script><p>{message} You can close this tab and return to SafeMess.</p>",
                headers=headers,
            )
        response.delete_cookie(cookie_name, path=callback_path, secure=secure, httponly=True)
        return response

    @router.post("/finish")
    def finish(request: FastAPIRequest, payload: FinishSignIn):
        ip = get_client_ip(request)
        rate_limiter.check("oauth_finish", ip, limit=180, window_seconds=60)
        settings()
        ticket_hash = digest(payload.ticket)
        now = int(time.time())
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            conn.execute("BEGIN IMMEDIATE")
            flow = conn.execute(
                """
                SELECT subject, error, link_user_id, suggested_username
                FROM google_sign_in
                WHERE ticket_hash = ? AND expires_at > ?
                """,
                (ticket_hash, now),
            ).fetchone()
            if not flow:
                raise HTTPException(410, "Google sign-in has expired")
            if flow["link_user_id"] is not None:
                raise HTTPException(403, "Invalid sign-in flow")
            if flow["error"]:
                record_audit_event(conn, "google_login", "", ip, "denied", "declined_or_error")
                raise HTTPException(401, "Google sign-in was declined or could not be completed")
            if not flow["subject"]:
                return JSONResponse({"status": "pending"}, 202, headers=headers)

            linked = conn.execute(
                "SELECT user_id FROM google_accounts WHERE subject = ?",
                (flow["subject"],),
            ).fetchone()
            if not linked:
                conn.execute(
                    "UPDATE google_sign_in SET expires_at = ? WHERE ticket_hash = ?",
                    (now + 300, ticket_hash),
                )
                return JSONResponse(
                    {
                        "status": "signup_required",
                        "suggested_username": flow["suggested_username"] or "",
                    },
                    428,
                    headers=headers,
                )

            row = conn.execute("SELECT * FROM users WHERE id = ?", (linked["user_id"],)).fetchone()
            if not row:
                raise HTTPException(401, "The linked SafeMess account no longer exists")

            conn.execute("DELETE FROM google_sign_in WHERE ticket_hash = ?", (ticket_hash,))
            token = issue_session(conn, row["username"])
            record_audit_event(conn, "google_login", row["username"], ip, "ok")
            return JSONResponse(_auth_response_payload(conn, row, token), headers=headers)

    @router.post("/signup")
    def google_signup(request: FastAPIRequest, payload: GoogleSignupRequest, background_tasks: BackgroundTasks):
        ip = get_client_ip(request)
        rate_limiter.check("oauth_signup", ip, limit=10, window_seconds=600)
        settings()
        ticket_hash = digest(payload.ticket)
        now = int(time.time())
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            conn.execute("BEGIN IMMEDIATE")
            flow = conn.execute(
                """
                SELECT subject, error, link_user_id
                FROM google_sign_in
                WHERE ticket_hash = ? AND expires_at > ?
                """,
                (ticket_hash, now),
            ).fetchone()
            if not flow:
                raise HTTPException(410, "Google sign-in has expired")
            if flow["link_user_id"] is not None:
                raise HTTPException(403, "Invalid sign-up flow")
            if flow["error"] or not flow["subject"]:
                raise HTTPException(401, "Google verification is not complete")

            already = conn.execute(
                "SELECT user_id FROM google_accounts WHERE subject = ?",
                (flow["subject"],),
            ).fetchone()
            if already:
                raise HTTPException(409, "This Google account is already registered. Sign in with Google instead.")

            existing_user = conn.execute(
                "SELECT id FROM users WHERE LOWER(username) = LOWER(?) OR LOWER(handle) = LOWER(?)",
                (payload.username, payload.username),
            ).fetchone()
            if existing_user is not None:
                raise HTTPException(
                    409,
                    "Username is already taken. Choose a new @username, or log in with your password first to link Google in Settings.",
                )

            pw_hash = hash_password(payload.password)
            inbox_key = secrets.token_hex(16)
            cursor = conn.execute(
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
                    payload.encrypted_private_key.strip(),
                    payload.key_salt.strip(),
                    payload.key_iv.strip(),
                    payload.username,
                    payload.username,
                    payload.display_name,
                    inbox_key,
                ),
            )
            user_id = cursor.lastrowid
            conn.execute("INSERT INTO google_accounts VALUES (?, ?)", (flow["subject"], user_id))
            conn.execute("DELETE FROM google_sign_in WHERE ticket_hash = ?", (ticket_hash,))

            row = conn.execute("SELECT * FROM users WHERE id = ?", (user_id,)).fetchone()
            token = issue_session(conn, row["username"])
            record_audit_event(conn, "google_signup", row["username"], ip, "ok")
            resp = _auth_response_payload(conn, row, token)

        if on_directory_changed is not None:
            background_tasks.add_task(on_directory_changed)
        return JSONResponse(resp, headers=headers)

    @router.post("/link/finish")
    def finish_link(
        request: FastAPIRequest,
        payload: FinishSignIn,
        authorization: Optional[str] = Header(default=None),
    ):
        current_user = require_auth_user(authorization)
        ip = get_client_ip(request)
        rate_limiter.check("oauth_link_finish", current_user, limit=180, window_seconds=60)
        settings()
        ticket_hash = digest(payload.ticket)
        now = int(time.time())
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            conn.execute("BEGIN IMMEDIATE")
            user_row = conn.execute("SELECT id FROM users WHERE username = ?", (current_user,)).fetchone()
            if not user_row:
                raise HTTPException(401, "User not found")

            flow = conn.execute(
                """
                SELECT subject, error, link_user_id
                FROM google_sign_in
                WHERE ticket_hash = ? AND expires_at > ?
                """,
                (ticket_hash, now),
            ).fetchone()
            if not flow:
                raise HTTPException(410, "Google link session has expired")
            if flow["link_user_id"] != user_row["id"]:
                record_audit_event(conn, "google_link_idor", current_user, ip, "denied")
                raise HTTPException(403, "This Google link session belongs to another user")
            if flow["error"]:
                raise HTTPException(401, "Google sign-in was declined or could not be completed")
            if not flow["subject"]:
                return JSONResponse({"status": "pending"}, 202, headers=headers)

            existing_for_user = conn.execute(
                "SELECT 1 FROM google_accounts WHERE user_id = ?",
                (user_row["id"],),
            ).fetchone()
            if existing_for_user is not None:
                conn.execute("DELETE FROM google_sign_in WHERE ticket_hash = ?", (ticket_hash,))
                raise HTTPException(409, "Your account is already linked to a Google account")

            existing_for_subject = conn.execute(
                "SELECT user_id FROM google_accounts WHERE subject = ?",
                (flow["subject"],),
            ).fetchone()
            if existing_for_subject is not None:
                conn.execute("DELETE FROM google_sign_in WHERE ticket_hash = ?", (ticket_hash,))
                raise HTTPException(409, "This Google account is already linked to a different SafeMess account")

            conn.execute("INSERT INTO google_accounts VALUES (?, ?)", (flow["subject"], user_row["id"]))
            conn.execute("DELETE FROM google_sign_in WHERE ticket_hash = ?", (ticket_hash,))
            record_audit_event(conn, "google_link", current_user, ip, "ok")
        return JSONResponse({"status": "ok", "linked": True}, headers=headers)

    @router.delete("/link")
    def unlink_google(request: FastAPIRequest, authorization: Optional[str] = Header(default=None)):
        current_user = require_auth_user(authorization)
        ip = get_client_ip(request)
        rate_limiter.check("oauth_unlink", current_user, limit=10, window_seconds=300)
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            user_row = conn.execute("SELECT id FROM users WHERE username = ?", (current_user,)).fetchone()
            if not user_row:
                raise HTTPException(401, "User not found")
            conn.execute("DELETE FROM google_accounts WHERE user_id = ?", (user_row["id"],))
            record_audit_event(conn, "google_unlink", current_user, ip, "ok")
        return JSONResponse({"status": "ok", "linked": False}, headers=headers)

    return router
