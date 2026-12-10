import asyncio
import base64
import hashlib
import json
import os
import secrets
import time
from contextlib import closing
import http.client
from pathlib import Path
from typing import Any, Callable, Optional
from urllib.parse import urlsplit

try:
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import ec
    from cryptography.hazmat.primitives.asymmetric.utils import decode_dss_signature
except ImportError:  # pragma: no cover - optional in bare local dev
    hashes = None
    serialization = None
    ec = None
    decode_dss_signature = None

KEY_ID = "instabox-v1"
DEFAULT_KEY_PATH = "/etc/safemess-fallback.pem"
USER_TOKEN_TTL_SECONDS = 7 * 24 * 3600
SERVER_TOKEN_TTL_SECONDS = 300
_last_directory_digest: Optional[str] = None


def _b64u(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def _load_private_key():
    if serialization is None:
        return None
    pem_inline = os.environ.get("SAFEMESS_FALLBACK_PRIVATE_KEY_PEM", "").strip()
    if pem_inline:
        try:
            return serialization.load_pem_private_key(pem_inline.encode("utf-8"), password=None)
        except Exception:
            return None
    key_path = Path(os.environ.get("SAFEMESS_FALLBACK_PRIVATE_KEY_PATH", DEFAULT_KEY_PATH))
    if not key_path.is_file():
        return None
    try:
        return serialization.load_pem_private_key(key_path.read_bytes(), password=None)
    except Exception:
        return None


def _supabase_settings() -> tuple[str, str]:
    url = os.environ.get("SUPABASE_URL", "").strip().rstrip("/")
    key = os.environ.get("SUPABASE_PUBLISHABLE_KEY", "").strip()
    return url, key


def fallback_enabled() -> bool:
    url, key = _supabase_settings()
    return bool(url and key and _load_private_key() is not None)


def sign_es256_token(claims: dict[str, Any], ttl_seconds: int) -> Optional[str]:
    priv = _load_private_key()
    if priv is None or ec is None or hashes is None or decode_dss_signature is None:
        return None
    now = int(time.time())
    header = {"alg": "ES256", "typ": "JWT", "kid": KEY_ID}
    payload = {**claims, "iat": now, "exp": now + ttl_seconds}
    hdr_b64 = _b64u(json.dumps(header, separators=(",", ":")).encode("utf-8"))
    pay_b64 = _b64u(json.dumps(payload, separators=(",", ":")).encode("utf-8"))
    signing_input = f"{hdr_b64}.{pay_b64}".encode("ascii")
    der_sig = priv.sign(signing_input, ec.ECDSA(hashes.SHA256()))
    r, s = decode_dss_signature(der_sig)
    raw_sig = r.to_bytes(32, "big") + s.to_bytes(32, "big")
    return f"{hdr_b64}.{pay_b64}.{_b64u(raw_sig)}"


def ensure_inbox_key(conn, username: str) -> str:
    row = conn.execute("SELECT inbox_key FROM users WHERE username = ?", (username,)).fetchone()
    if row and row["inbox_key"]:
        return row["inbox_key"]
    inbox_key = secrets.token_hex(16)
    with conn:
        conn.execute("UPDATE users SET inbox_key = ? WHERE username = ?", (inbox_key, username))
    return inbox_key


def build_client_fallback_config(conn, username: str) -> dict[str, Any]:
    url, key = _supabase_settings()
    if not url or not key:
        return {"enabled": False}
    row = conn.execute(
        "SELECT handle, inbox_key, token_version FROM users WHERE username = ?",
        (username,),
    ).fetchone()
    if row is None:
        return {"enabled": False}
    inbox_key = row["inbox_key"] or ensure_inbox_key(conn, username)
    handle = (row["handle"] or username).lower()
    token_ver = int(row["token_version"] or 1)
    token = sign_es256_token(
        {"role": "user", "u": username, "h": handle, "tv": token_ver},
        USER_TOKEN_TTL_SECONDS,
    )
    if not token:
        return {"enabled": False}
    return {
        "enabled": True,
        "supabase_url": url,
        "supabase_key": key,
        "relay_url": f"{url}/functions/v1/safemess-relay",
        "fallback_token": token,
        "inbox_key": inbox_key,
    }


def _call_relay_as_server(payload: dict[str, Any], timeout: int = 12) -> Optional[dict[str, Any]]:
    url, key = _supabase_settings()
    if not url or not key:
        return None
    token = sign_es256_token({"role": "server"}, SERVER_TOKEN_TTL_SECONDS)
    if not token:
        return None
    parsed = urlsplit(f"{url}/functions/v1/safemess-relay")
    if parsed.scheme != "https" or not parsed.hostname:
        return None
    path = parsed.path or "/functions/v1/safemess-relay"
    if parsed.query:
        path = f"{path}?{parsed.query}"
    try:
        conn = http.client.HTTPSConnection(parsed.hostname, parsed.port or 443, timeout=timeout)
        try:
            conn.request(
                "POST",
                path,
                body=json.dumps(payload).encode("utf-8"),
                headers={
                    "Content-Type": "application/json",
                    "apikey": key,
                    "Authorization": f"Bearer {key}",
                    "x-safemess-token": token,
                },
            )
            resp = conn.getresponse()
            raw = resp.read().decode("utf-8")
            if resp.status >= 400:
                return None
            return json.loads(raw)
        finally:
            conn.close()
    except (http.client.HTTPException, TimeoutError, ValueError, OSError):
        return None


def sync_directory_to_supabase_sync(connect: Callable, force: bool = False) -> bool:
    global _last_directory_digest
    if not fallback_enabled():
        return False
    with closing(connect()) as conn:
        users = []
        for r in conn.execute(
            "SELECT username, handle, display_name, public_key, avatar, inbox_key, token_version FROM users ORDER BY username ASC"
        ).fetchall():
            inbox_key = r["inbox_key"] or ensure_inbox_key(conn, r["username"])
            handle = (r["handle"] or r["username"]).lower()
            users.append({
                "username": r["username"],
                "uid": handle,
                "handle": handle,
                "display_name": r["display_name"] or "",
                "public_key": r["public_key"],
                "avatar": r["avatar"] or "",
                "inbox_key": inbox_key,
                "token_version": int(r["token_version"] or 1),
            })
        contact_pairs: set[tuple[str, str]] = set()
        for r in conn.execute("SELECT owner, peer FROM contacts").fetchall():
            contact_pairs.add((r["owner"], r["peer"]))
            contact_pairs.add((r["peer"], r["owner"]))
        for r in conn.execute("SELECT DISTINCT sender, recipient FROM messages").fetchall():
            contact_pairs.add((r["sender"], r["recipient"]))
            contact_pairs.add((r["recipient"], r["sender"]))
        contacts = [
            {"owner": a, "peer": b}
            for (a, b) in sorted(contact_pairs)
            if a and b and a != b
        ]

    payload = {"action": "sync_directory", "users": users, "contacts": contacts}
    digest = hashlib.sha256(json.dumps(payload, sort_keys=True, separators=(",", ":")).encode("utf-8")).hexdigest()
    if not force and digest == _last_directory_digest:
        return True

    res = _call_relay_as_server(payload)
    if bool(res and res.get("status") == "ok"):
        _last_directory_digest = digest
        return True
    return False


async def sync_directory_async(connect: Callable) -> bool:
    return await asyncio.to_thread(sync_directory_to_supabase_sync, connect)


async def drain_fallback_into_sqlite(connect: Callable, ws_manager, serialize_row: Callable) -> int:
    if not fallback_enabled():
        return 0
    drained = await asyncio.to_thread(_call_relay_as_server, {"action": "drain"})
    if not drained:
        return 0

    fb_messages = drained.get("messages") or []
    fb_contacts = drained.get("contacts") or []
    if not fb_messages and not fb_contacts:
        return 0

    imported_events: list[tuple[str, str, dict[str, Any]]] = []
    ack_ids: list[int] = []

    def _apply_to_db():
        with closing(connect()) as conn, conn:
            for c in fb_contacts:
                owner = str(c.get("owner") or "").strip()
                peer = str(c.get("peer") or "").strip()
                if owner and peer and owner != peer:
                    conn.execute("INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)", (owner, peer))
                    conn.execute("INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)", (peer, owner))

            for m in fb_messages:
                fb_id = int(m.get("id") or 0)
                if fb_id <= 0:
                    continue
                ack_ids.append(fb_id)
                client_msg_id = str(m.get("client_msg_id") or f"{m.get('sender')}:{m.get('iv')}")
                sender = str(m.get("sender") or "").strip()
                recipient = str(m.get("recipient") or "").strip()
                ciphertext = str(m.get("ciphertext") or "").strip()
                iv = str(m.get("iv") or "").strip()
                if not (sender and recipient and ciphertext and iv):
                    continue
                existing = conn.execute(
                    "SELECT id FROM messages WHERE client_msg_id = ?",
                    (client_msg_id,),
                ).fetchone()
                if existing is not None:
                    continue
                conn.execute("INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)", (sender, recipient))
                conn.execute("INSERT OR IGNORE INTO contacts (owner, peer) VALUES (?, ?)", (recipient, sender))
                cur = conn.execute(
                    """
                    INSERT INTO messages (sender, recipient, ciphertext, iv, is_media, reply_to_id, client_msg_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        sender,
                        recipient,
                        ciphertext,
                        iv,
                        1 if m.get("is_media") else 0,
                        m.get("reply_to_id"),
                        client_msg_id,
                    ),
                )
                row = conn.execute(
                    """
                    SELECT id, sender, recipient, ciphertext, iv, edited, is_media,
                           delivered_at, seen_at, reactions_json, pinned, reply_to_id, timestamp
                    FROM messages WHERE id = ?
                    """,
                    (cur.lastrowid,),
                ).fetchone()
                if row is not None:
                    imported_events.append((sender, recipient, serialize_row(row)))

    await asyncio.to_thread(_apply_to_db)

    for sender, recipient, serialized in imported_events:
        if recipient != sender:
            await ws_manager.send_personal_json(recipient, {"type": "message", **serialized})
        await ws_manager.send_personal_json(sender, {"type": "ack", **serialized})

    if ack_ids:
        await asyncio.to_thread(_call_relay_as_server, {"action": "ack_drained", "ids": ack_ids})

    return len(imported_events)
