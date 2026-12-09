import base64
import hashlib
import json
import os
import secrets
import sqlite3
import time
from contextlib import closing
from urllib.error import URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen

from fastapi import APIRouter, Cookie, HTTPException
from fastapi.responses import HTMLResponse, JSONResponse, RedirectResponse
from pydantic import BaseModel, Field


class FinishSignIn(BaseModel):
    ticket: str = Field(min_length=43, max_length=43)
    username: str = Field(default="", max_length=100)
    password: str = Field(default="", max_length=1024)


def google_auth_router(connect, verify_password, issue_session):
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
        if not (project.scheme == "https" and project.hostname and key
                and not (project.path or project.query or project.fragment or project.username)
                and (secure or loopback) and base.hostname
                and not (base.path or base.query or base.fragment or base.username)):
            raise HTTPException(503, "Google sign-in is not configured on this server")
        return supabase, key, base_url, secure

    def digest(value):
        return hashlib.sha256(value.encode()).hexdigest()

    def ensure_tables(conn):
        conn.execute("""
            CREATE TABLE IF NOT EXISTS google_sign_in (
                ticket_hash TEXT PRIMARY KEY,
                launch_hash TEXT UNIQUE NOT NULL,
                verifier TEXT NOT NULL,
                expires_at INTEGER NOT NULL,
                subject TEXT,
                error INTEGER NOT NULL DEFAULT 0
            )
        """)
        conn.execute("""
            CREATE TABLE IF NOT EXISTS google_accounts (
                subject TEXT PRIMARY KEY,
                user_id INTEGER UNIQUE NOT NULL
            )
        """)

    @router.get("/config")
    def config():
        try:
            settings()
        except HTTPException:
            return {"enabled": False}
        return {"enabled": True}

    @router.post("/start")
    def start():
        _, _, base_url, _ = settings()
        ticket = secrets.token_urlsafe(32)
        launch = secrets.token_urlsafe(32)
        now = int(time.time())
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            conn.execute("DELETE FROM google_sign_in WHERE expires_at <= ?", (now,))
            conn.execute(
                "INSERT INTO google_sign_in VALUES (?, ?, ?, ?, NULL, 0)",
                (digest(ticket), digest(launch), secrets.token_urlsafe(48), now + 300),
            )
        return JSONResponse({
            "ticket": ticket, "url": f"{base_url}/api/oauth/google/launch/{launch}",
        }, headers=headers)

    @router.get("/launch/{launch}")
    def launch_browser(launch: str):
        supabase, _, base_url, secure = settings()
        with closing(connect()) as conn:
            ensure_tables(conn)
            row = conn.execute("""
                SELECT verifier FROM google_sign_in
                WHERE launch_hash = ? AND expires_at > ? AND verifier <> ''
            """, (digest(launch), int(time.time()))).fetchone()
        if row is None:
            raise HTTPException(410, "Google sign-in has expired")
        challenge = base64.urlsafe_b64encode(
            hashlib.sha256(row["verifier"].encode()).digest()
        ).decode().rstrip("=")
        query = urlencode({
            "provider": "google", "redirect_to": base_url + callback_path,
            "code_challenge": challenge, "code_challenge_method": "s256",
        })
        response = RedirectResponse(f"{supabase}/auth/v1/authorize?{query}", headers=headers)
        response.set_cookie(cookie_name, launch, max_age=300, httponly=True, secure=secure,
                            samesite="lax", path=callback_path)
        return response

    @router.get("/callback")
    def callback(code: str = "", flow: str = Cookie(default="", alias=cookie_name)):
        supabase, key, _, secure = settings()
        launch_hash = digest(flow)
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            conn.execute("BEGIN IMMEDIATE")
            row = conn.execute("""
                SELECT verifier FROM google_sign_in
                WHERE launch_hash = ? AND expires_at > ? AND verifier <> ''
            """, (launch_hash, int(time.time()))).fetchone()
            if row:
                conn.execute("UPDATE google_sign_in SET verifier = '' WHERE launch_hash = ?", (launch_hash,))
        subject = None
        if row and code:
            try:
                token_request = Request(
                    f"{supabase}/auth/v1/token?grant_type=pkce",
                    json.dumps({"auth_code": code, "code_verifier": row["verifier"]}).encode(),
                    {"apikey": key, "Content-Type": "application/json"},
                )
                with urlopen(token_request, timeout=10) as result:
                    subject = json.load(result)["user"]["id"]
                if not isinstance(subject, str) or not subject:
                    subject = None
            except (URLError, TimeoutError, ValueError, KeyError, TypeError):
                subject = None
        if row:
            with closing(connect()) as conn, conn:
                conn.execute("UPDATE google_sign_in SET subject = ?, error = ? WHERE launch_hash = ?",
                             (subject, int(not subject), launch_hash))
        message = "Google sign-in confirmed." if subject else "Google sign-in could not be completed."
        response = HTMLResponse(f"<p>{message} You can close this tab and return to SafeMess.</p>", headers=headers)
        response.delete_cookie(cookie_name, path=callback_path, secure=secure, httponly=True)
        return response

    @router.post("/finish")
    def finish(payload: FinishSignIn):
        settings()
        ticket_hash = digest(payload.ticket)
        with closing(connect()) as conn, conn:
            ensure_tables(conn)
            conn.execute("BEGIN IMMEDIATE")
            flow = conn.execute(
                "SELECT subject, error FROM google_sign_in WHERE ticket_hash = ? AND expires_at > ?",
                (ticket_hash, int(time.time())),
            ).fetchone()
            if not flow:
                raise HTTPException(410, "Google sign-in has expired")
            if flow["error"]:
                raise HTTPException(401, "Google sign-in was declined or could not be completed")
            if not flow["subject"]:
                return JSONResponse({"status": "pending"}, 202, headers=headers)

            linked = conn.execute(
                "SELECT user_id FROM google_accounts WHERE subject = ?", (flow["subject"],),
            ).fetchone()
            if linked:
                row = conn.execute("SELECT * FROM users WHERE id = ?", (linked["user_id"],)).fetchone()
                if not row:
                    raise HTTPException(401, "The linked SafeMess account no longer exists")
            else:
                if not payload.username or not payload.password:
                    return JSONResponse({"status": "link_required"}, 428, headers=headers)
                row = conn.execute("SELECT * FROM users WHERE LOWER(username) = LOWER(?)",
                                   (payload.username,)).fetchone()
                if not row or not verify_password(payload.password, row["password_hash"]):
                    conn.execute("DELETE FROM google_sign_in WHERE ticket_hash = ?", (ticket_hash,))
                    return JSONResponse(
                        {"detail": "Enter your existing SafeMess username and password to link Google"},
                        status_code=401, headers=headers,
                    )
                if not all(row[field] for field in ("encrypted_private_key", "key_salt", "key_iv")):
                    raise HTTPException(409, "Sign in with your SafeMess password once to set up key recovery")
                try:
                    conn.execute("INSERT INTO google_accounts VALUES (?, ?)", (flow["subject"], row["id"]))
                except sqlite3.IntegrityError:
                    raise HTTPException(409, "This SafeMess account is already linked to a Google account") from None
            conn.execute("DELETE FROM google_sign_in WHERE ticket_hash = ?", (ticket_hash,))
            token = issue_session(conn, row["username"])
            fields = ("id", "username", "uid", "public_key", "encrypted_private_key", "key_salt",
                      "key_iv", "avatar", "created_at")
            return JSONResponse({"status": "ok", "token": token, **{key: row[key] for key in fields}},
                                headers=headers)

    return router
