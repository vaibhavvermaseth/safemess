"""FastAPI entrypoint for the safeMess Zero-Knowledge E2EE backend."""

import asyncio
from contextlib import asynccontextmanager, suppress

from fastapi import FastAPI, HTTPException, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.middleware.gzip import GZipMiddleware
from fastapi.responses import FileResponse, JSONResponse
from fastapi.staticfiles import StaticFiles

from config import ALLOWED_ORIGINS, DISABLE_DOCS, FRONTEND_DIR, MAX_HTTP_BODY_BYTES
from db import _serialize_message, create_session, get_db_connection, init_db, require_auth_user
from fallback_sync import (
    build_client_fallback_config,
    drain_fallback_into_sqlite,
    sync_directory_async,
    sync_directory_to_supabase_sync,
)
from google_auth import google_auth_router
from routers import auth, contacts, groups, messages, public, workspace
from security import hash_password
from ws_manager import manager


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


async def _scheduled_dispatch_loop() -> None:
    while True:
        await asyncio.sleep(5)
        try:
            await messages.flush_due_scheduled_messages()
        except Exception:
            pass


@asynccontextmanager
async def lifespan(_: FastAPI):
    init_db()
    sync_task = asyncio.create_task(_fallback_sync_loop())
    sched_task = asyncio.create_task(_scheduled_dispatch_loop())
    try:
        yield
    finally:
        sync_task.cancel()
        sched_task.cancel()
        with suppress(asyncio.CancelledError):
            await sync_task
        with suppress(asyncio.CancelledError):
            await sched_task


app = FastAPI(
    title="safeMess Zero-Knowledge E2EE Backend",
    version="2.4.1",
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


app.add_middleware(GZipMiddleware, minimum_size=512)
app.add_middleware(
    CORSMiddleware,
    allow_origins=ALLOWED_ORIGINS,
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
app.include_router(public.router)
app.include_router(auth.router)
app.include_router(contacts.router)
app.include_router(messages.router)
app.include_router(groups.router)
app.include_router(workspace.router)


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
