import base64
import binascii
import hashlib
import hmac
import ipaddress
import re
import secrets
import sqlite3
import threading
import time
from collections import defaultdict, deque
from typing import Optional

from argon2 import PasswordHasher
from argon2.exceptions import InvalidHashError, VerificationError
from fastapi import HTTPException, Request

# Memory-hard Argon2id defaults (64 MiB RAM, 3 iterations, 2 lanes)
_ARGON2 = PasswordHasher(
    time_cost=3,
    memory_cost=65536,
    parallelism=2,
    hash_len=32,
    salt_len=16,
)
_LEGACY_PBKDF2_ITERATIONS = 120_000

MIN_PASSWORD_LENGTH = 8
MAX_PASSWORD_LENGTH = 128

HANDLE_RE = re.compile(r"^[a-z0-9][a-z0-9._]{1,28}[a-z0-9]$")
RESERVED_HANDLES = frozenset({
    "admin",
    "administrator",
    "root",
    "support",
    "safemess",
    "system",
    "api",
    "oauth",
    "privacy",
    "terms",
    "security",
    "help",
    "official",
    "mod",
    "moderator",
    "staff",
    "bot",
    "null",
    "undefined",
})

AVATAR_DATA_URL_RE = re.compile(r"^data:image/(jpeg|png|webp);base64,[A-Za-z0-9+/]+={0,2}$")

SESSION_TTL_SECONDS = 14 * 24 * 3600       # 14 days sliding/absolute bounded TTL
SESSION_REFRESH_THRESHOLD = 7 * 24 * 3600  # Refresh expiry when < 7 days remain


def hash_password(password: str) -> str:
    return _ARGON2.hash(password)


def verify_password_and_needs_rehash(password: str, stored_hash: str) -> tuple[bool, bool]:
    if not stored_hash:
        return False, False
    if stored_hash.startswith("$argon2"):
        try:
            ok = _ARGON2.verify(stored_hash, password)
            return ok, (_ARGON2.check_needs_rehash(stored_hash) if ok else False)
        except (VerificationError, InvalidHashError):
            return False, False
    # Legacy salt$hex PBKDF2-HMAC-SHA256 verification for transparent migration on login
    try:
        salt, expected_hex = stored_hash.split("$", 1)
    except ValueError:
        return False, False
    dk = hashlib.pbkdf2_hmac(
        "sha256",
        password.encode("utf-8"),
        salt.encode("utf-8"),
        _LEGACY_PBKDF2_ITERATIONS,
    )
    ok = hmac.compare_digest(dk.hex(), expected_hex)
    return ok, ok


def verify_password(password: str, stored_hash: str) -> bool:
    ok, _ = verify_password_and_needs_rehash(password, stored_hash)
    return ok


def session_token_hash(token: str) -> str:
    return "sha256:" + hashlib.sha256(token.encode("utf-8")).hexdigest()


def normalize_handle(raw: str) -> str:
    return raw.strip().lstrip("@").lower()


def validate_handle(raw: str) -> tuple[bool, str, Optional[str]]:
    norm = normalize_handle(raw)
    if len(norm) < 3 or len(norm) > 30:
        return False, norm, "Username must be 3–30 characters"
    if ".." in norm:
        return False, norm, "Username cannot contain consecutive periods (..)"
    if not HANDLE_RE.match(norm):
        return False, norm, "Use lowercase letters, numbers, '.' or '_' (start and end with a letter or digit)"
    if norm in RESERVED_HANDLES:
        return False, norm, "This username is reserved"
    return True, norm, None


def validate_display_name(raw: str) -> str:
    cleaned = "".join(ch for ch in (raw or "").strip() if ch.isprintable())
    return cleaned[:40]


def validate_base64_blob(
    b64: str,
    *,
    min_bytes: int,
    max_bytes: int,
    field_name: str,
) -> str:
    cleaned = b64.strip()
    if not cleaned:
        raise ValueError(f"{field_name} must not be empty")
    try:
        raw = base64.b64decode(cleaned, validate=True)
    except (binascii.Error, ValueError) as exc:
        raise ValueError(f"{field_name} must be valid Base64") from exc
    if len(raw) < min_bytes or len(raw) > max_bytes:
        raise ValueError(f"{field_name} size out of allowed bounds")
    return cleaned


def validate_spki_public_key(b64: str) -> str:
    # Standard X.509 SPKI P-256 public key is 91 bytes; allow small ASN.1 variance
    return validate_base64_blob(b64, min_bytes=64, max_bytes=256, field_name="public_key")


def validate_avatar_data_url(data_url: str) -> str:
    cleaned = data_url.strip()
    if not cleaned:
        return ""
    if len(cleaned) > 200_000:
        raise ValueError("Avatar image is too large (max ~150KB)")
    if not AVATAR_DATA_URL_RE.match(cleaned):
        raise ValueError("Avatar must be a base64 JPEG, PNG, or WebP data URL")
    return cleaned


def get_client_ip(request: Optional[Request]) -> str:
    if request is None:
        return "unknown"
    peer_host = request.client.host if request.client else ""
    if peer_host in {"127.0.0.1", "::1"}:
        cf_ip = (request.headers.get("cf-connecting-ip") or "").strip()
        if cf_ip:
            try:
                return str(ipaddress.ip_address(cf_ip))
            except ValueError:
                pass
    if peer_host:
        try:
            return str(ipaddress.ip_address(peer_host))
        except ValueError:
            return peer_host[:64]
    return "unknown"


class SlidingWindowRateLimiter:
    """Thread-safe bounded sliding-window rate limiter."""

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._events: dict[tuple[str, str], deque[float]] = defaultdict(deque)
        self._last_gc = time.monotonic()

    def check(self, bucket: str, key: str, limit: int, window_seconds: int) -> None:
        now = time.monotonic()
        cutoff = now - window_seconds
        composite = (bucket, key)
        with self._lock:
            if now - self._last_gc > 300:
                self._gc(now - 3600)
                self._last_gc = now
            q = self._events[composite]
            while q and q[0] <= cutoff:
                q.popleft()
            if len(q) >= limit:
                retry_after = max(1, int(q[0] + window_seconds - now) + 1)
                raise HTTPException(
                    status_code=429,
                    detail=f"Too many requests. Please try again in {retry_after}s.",
                    headers={"Retry-After": str(retry_after)},
                )
            q.append(now)

    def _gc(self, oldest_allowed: float) -> None:
        stale = [k for k, q in self._events.items() if not q or q[-1] < oldest_allowed]
        for k in stale:
            self._events.pop(k, None)

    def reset(self) -> None:
        with self._lock:
            self._events.clear()


rate_limiter = SlidingWindowRateLimiter()


def ensure_security_tables(conn: sqlite3.Connection) -> None:
    conn.execute(
        """
        CREATE TABLE IF NOT EXISTS auth_failures (
            username TEXT PRIMARY KEY,
            fail_count INTEGER NOT NULL DEFAULT 0,
            locked_until INTEGER NOT NULL DEFAULT 0,
            last_failed_at INTEGER NOT NULL DEFAULT 0
        )
        """
    )
    conn.execute(
        """
        CREATE TABLE IF NOT EXISTS security_audit_logs (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            event_type TEXT NOT NULL,
            actor TEXT NOT NULL DEFAULT '',
            ip_address TEXT NOT NULL DEFAULT '',
            outcome TEXT NOT NULL DEFAULT 'ok',
            details TEXT NOT NULL DEFAULT '',
            created_at DATETIME DEFAULT CURRENT_TIMESTAMP
        )
        """
    )


def check_account_lockout(conn: sqlite3.Connection, username: str) -> None:
    now = int(time.time())
    row = conn.execute(
        "SELECT fail_count, locked_until, last_failed_at FROM auth_failures WHERE LOWER(username) = LOWER(?)",
        (username,),
    ).fetchone()
    if row is None:
        return
    if row["locked_until"] > now:
        remaining = row["locked_until"] - now
        raise HTTPException(
            status_code=429,
            detail=f"Account temporarily locked due to failed attempts. Try again in {remaining}s.",
            headers={"Retry-After": str(remaining)},
        )


def record_failed_login(conn: sqlite3.Connection, username: str) -> tuple[int, int]:
    now = int(time.time())
    key = normalize_handle(username)
    row = conn.execute(
        "SELECT fail_count, last_failed_at FROM auth_failures WHERE username = ?",
        (key,),
    ).fetchone()
    if row is None or (now - row["last_failed_at"]) > 3600:
        fails = 1
    else:
        fails = int(row["fail_count"]) + 1

    lock_duration = 0
    if fails >= 12:
        lock_duration = 3600
    elif fails >= 8:
        lock_duration = 900
    elif fails >= 5:
        lock_duration = 300

    locked_until = now + lock_duration if lock_duration > 0 else 0
    with conn:
        conn.execute(
            """
            INSERT INTO auth_failures (username, fail_count, locked_until, last_failed_at)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(username) DO UPDATE SET
                fail_count = excluded.fail_count,
                locked_until = excluded.locked_until,
                last_failed_at = excluded.last_failed_at
            """,
            (key, fails, locked_until, now),
        )
    return fails, lock_duration


def clear_failed_logins(conn: sqlite3.Connection, username: str) -> None:
    key = normalize_handle(username)
    with conn:
        conn.execute("DELETE FROM auth_failures WHERE username = ?", (key,))


def record_audit_event(
    conn: sqlite3.Connection,
    event_type: str,
    actor: str = "",
    ip_address: str = "",
    outcome: str = "ok",
    details: str = "",
) -> None:
    try:
        ensure_security_tables(conn)
        with conn:
            conn.execute(
                """
                INSERT INTO security_audit_logs (event_type, actor, ip_address, outcome, details)
                VALUES (?, ?, ?, ?, ?)
                """,
                (
                    event_type[:64],
                    actor[:64],
                    ip_address[:64],
                    outcome[:32],
                    details[:500],
                ),
            )
            # Keep bounded retention
            conn.execute(
                "DELETE FROM security_audit_logs WHERE created_at < datetime('now', '-90 days')"
            )
    except Exception:
        pass
