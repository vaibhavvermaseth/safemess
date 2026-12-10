"""OWASP API Security, Auth, IDOR, Rate-Limit & Handle Validation Test Suite."""

import base64
import hashlib
import os
import secrets
import sys
import tempfile
import time
from pathlib import Path

# Configure isolated test DB before importing main
_TMP_DIR = tempfile.mkdtemp(prefix="safemess_sec_test_")
os.environ["SAFEMESS_DB_PATH"] = str(Path(_TMP_DIR) / "test_chat.db")
os.environ["SAFEMESS_DISABLE_DOCS"] = "1"
os.environ["SAFEMESS_ALLOWED_ORIGINS"] = "https://safemess.d1vy.in"

sys.path.insert(0, str(Path(__file__).resolve().parent))

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

import main as app_main  # noqa: E402
from security import (  # noqa: E402
    SESSION_TTL_SECONDS,
    hash_password,
    rate_limiter,
    verify_password_and_needs_rehash,
)

# Valid 91-byte SPKI P-256 public key mock base64 + wrapped key mock blobs
VALID_PK = base64.b64encode(b"\x30\x59" + b"\xab" * 89).decode()
VALID_PK_2 = base64.b64encode(b"\x30\x59" + b"\xcd" * 89).decode()
VALID_WRAPPED = base64.b64encode(b"\x11" * 64).decode()
VALID_SALT = base64.b64encode(b"\x22" * 16).decode()
VALID_IV = base64.b64encode(b"\x33" * 12).decode()
VALID_CT = base64.b64encode(b"\x44" * 32).decode()


@pytest.fixture(autouse=True)
def clean_env():
    rate_limiter.reset()
    db_file = Path(os.environ["SAFEMESS_DB_PATH"])
    for p in (db_file, Path(str(db_file) + "-wal"), Path(str(db_file) + "-shm")):
        if p.exists():
            p.unlink()
    app_main.init_db()
    yield
    rate_limiter.reset()


@pytest.fixture()
def client():
    with TestClient(app_main.app) as c:
        yield c


def _register(client: TestClient, username: str, password: str = "StrongPass#123", pk: str = VALID_PK):
    return client.post(
        "/api/register",
        json={
            "username": username,
            "password": password,
            "public_key": pk,
            "encrypted_private_key": VALID_WRAPPED,
            "key_salt": VALID_SALT,
            "key_iv": VALID_IV,
        },
    )


def test_argon2id_hashing_and_legacy_pbkdf2_rehash():
    digest = hash_password("MySecretPass99")
    assert digest.startswith("$argon2id$")
    ok, needs_rehash = verify_password_and_needs_rehash("MySecretPass99", digest)
    assert ok is True
    assert needs_rehash is False

    # Simulated legacy PBKDF2 hash
    salt = secrets.token_hex(16)
    dk = hashlib.pbkdf2_hmac("sha256", b"LegacyPass1", salt.encode("utf-8"), 120_000).hex()
    legacy_hash = f"{salt}${dk}"
    ok_leg, rehash_leg = verify_password_and_needs_rehash("LegacyPass1", legacy_hash)
    assert ok_leg is True
    assert rehash_leg is True

    bad_ok, _ = verify_password_and_needs_rehash("WrongPass1", legacy_hash)
    assert bad_ok is False


def test_handle_validation_instagram_style(client: TestClient):
    # Invalid formats rejected
    for bad in ["ab", "bad..dots", ".leading", "trailing.", "admin", "bad$char", "user name"]:
        r = client.get("/api/users/check-username", params={"username": bad})
        assert r.status_code == 200
        assert r.json()["available"] is False, f"{bad} should be rejected"

        reg = _register(client, bad)
        assert reg.status_code == 422, f"Register should reject {bad}"

    # Fresh handle reports available=True before registration
    avail = client.get("/api/users/check-username", params={"username": "@Divyansh.Labs_1"})
    assert avail.status_code == 200
    assert avail.json()["valid"] is True
    assert avail.json()["available"] is True

    # Leading @ and uppercase normalized cleanly
    r = _register(client, "@Divyansh.Labs_1")
    assert r.status_code == 200
    body = r.json()
    assert body["username"] == "divyansh.labs_1"
    assert body["handle"] == "divyansh.labs_1"

    # Check availability reports taken
    chk = client.get("/api/users/check-username", params={"username": "@DIVYANSH.LABS_1"})
    assert chk.status_code == 200
    assert chk.json()["available"] is False


def test_password_strength_and_pbkdf2_upgrade_on_login(client: TestClient):
    weak = _register(client, "alice.user", password="123")
    assert weak.status_code == 422

    res = _register(client, "alice.user", password="AlicePassword1!")
    assert res.status_code == 200

    # Replace stored hash with legacy PBKDF2 in DB and verify login upgrades to Argon2id
    salt = secrets.token_hex(16)
    legacy = f"{salt}${hashlib.pbkdf2_hmac('sha256', b'AlicePassword1!', salt.encode(), 120_000).hex()}"
    conn = app_main.get_db_connection()
    with conn:
        conn.execute("UPDATE users SET password_hash = ? WHERE username = 'alice.user'", (legacy,))
    conn.close()

    login_res = client.post("/api/login", json={"username": "alice.user", "password": "AlicePassword1!"})
    assert login_res.status_code == 200

    conn = app_main.get_db_connection()
    row = conn.execute("SELECT password_hash FROM users WHERE username = 'alice.user'").fetchone()
    conn.close()
    assert row["password_hash"].startswith("$argon2id$")


def test_session_expiration_and_token_version_revocation(client: TestClient):
    reg = _register(client, "bob.user", password="BobPassword1!").json()
    tok1 = reg["token"]

    # Token stored hashed in DB
    conn = app_main.get_db_connection()
    row = conn.execute("SELECT token, expires_at FROM sessions WHERE username = 'bob.user'").fetchone()
    assert row["token"].startswith("sha256:")
    assert row["token"] != tok1
    assert row["expires_at"] > int(time.time()) + SESSION_TTL_SECONDS - 60

    # Expire session manually -> rejected 401
    with conn:
        conn.execute("UPDATE sessions SET expires_at = ? WHERE username = 'bob.user'", (int(time.time()) - 10,))
    conn.close()

    me_exp = client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok1}"})
    assert me_exp.status_code == 401

    # Fresh login + logout-all revokes all active tokens
    tok2 = client.post("/api/login", json={"username": "bob.user", "password": "BobPassword1!"}).json()["token"]
    tok3 = client.post("/api/login", json={"username": "bob.user", "password": "BobPassword1!"}).json()["token"]

    assert client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok2}"}).status_code == 200
    assert client.post("/api/auth/logout-all", headers={"Authorization": f"Bearer {tok2}"}).status_code == 200
    assert client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok2}"}).status_code == 401
    assert client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok3}"}).status_code == 401


def test_idor_protection_across_public_keys_messages_and_actions(client: TestClient):
    alice = _register(client, "alice.idor", pk=VALID_PK).json()
    bob = _register(client, "bob.idor", pk=VALID_PK_2).json()
    eve = _register(client, "eve.idor", pk=VALID_PK).json()

    h_alice = {"Authorization": f"Bearer {alice['token']}"}
    h_bob = {"Authorization": f"Bearer {bob['token']}"}
    h_eve = {"Authorization": f"Bearer {eve['token']}"}

    # Unauthenticated cannot fetch anyone's public key or info
    assert client.get("/api/users/alice.idor/public-key").status_code == 401
    # Non-contact Eve cannot fetch Bob's public key
    assert client.get("/api/users/bob.idor/public-key", headers=h_eve).status_code == 403

    # Alice adds Bob via @handle
    add = client.post("/api/contacts/add", headers=h_alice, json={"username": "@bob.idor"})
    assert add.status_code == 200

    # Now Alice CAN fetch Bob's public key
    pk_ok = client.get("/api/users/bob.idor/public-key", headers=h_alice)
    assert pk_ok.status_code == 200
    assert pk_ok.json()["public_key"] == VALID_PK_2

    # Alice sends message to Bob via HTTP POST
    send_res = client.post(
        "/api/messages/send",
        headers=h_alice,
        json={"recipient": "bob.idor", "ciphertext": VALID_CT, "iv": VALID_IV, "is_media": False},
    )
    assert send_res.status_code == 200
    msg_id = send_res.json()["message"]["id"]

    # Eve cannot read Alice<->Bob history, inspect message info, react, pin, edit, delete, or ack
    assert client.get("/api/messages/alice.idor/bob.idor", headers=h_eve).status_code == 403
    assert client.get(f"/api/messages/{msg_id}/info", headers=h_eve).status_code == 404
    assert client.post(f"/api/messages/{msg_id}/react", headers=h_eve, json={"emoji": "👍"}).status_code == 404
    assert client.post(f"/api/messages/{msg_id}/pin", headers=h_eve).status_code == 404
    assert client.put(f"/api/messages/{msg_id}", headers=h_eve, json={"ciphertext": VALID_CT, "iv": VALID_IV}).status_code == 403
    assert client.delete(f"/api/messages/{msg_id}", headers=h_eve).status_code == 403

    # Bob cannot edit or delete Alice's message (sender-only)
    assert client.put(f"/api/messages/{msg_id}", headers=h_bob, json={"ciphertext": VALID_CT, "iv": VALID_IV}).status_code == 403
    assert client.delete(f"/api/messages/{msg_id}", headers=h_bob).status_code == 403

    # Alice cannot fetch messages impersonating Bob<->Eve
    assert client.get("/api/messages/bob.idor/eve.idor", headers=h_alice).status_code == 403


def test_brute_force_lockout_and_audit_log_recording(client: TestClient):
    _register(client, "target.user", password="CorrectPassword1!")

    # 4 wrong passwords return 401; 5th triggers immediate account lockout (429)
    for i in range(5):
        r = client.post("/api/login", json={"username": "target.user", "password": "WrongPassword9!"})
        if i < 4:
            assert r.status_code == 401
        else:
            assert r.status_code == 429
            assert "Retry-After" in r.headers

    locked = client.post("/api/login", json={"username": "target.user", "password": "CorrectPassword1!"})
    assert locked.status_code == 429
    assert "Retry-After" in locked.headers

    conn = app_main.get_db_connection()
    logs = conn.execute("SELECT event_type, outcome FROM security_audit_logs WHERE actor = 'target.user'").fetchall()
    conn.close()
    assert any(row["event_type"] == "account_lockout" for row in logs)


def test_security_headers_cors_and_removed_debug_endpoint(client: TestClient):
    res = client.get("/api/health")
    assert res.status_code == 200
    assert res.headers.get("x-content-type-options") == "nosniff"
    assert res.headers.get("x-frame-options") == "DENY"
    assert "default-src" in res.headers.get("content-security-policy", "")

    # /privacy accessible
    priv = client.get("/privacy")
    assert priv.status_code == 200
    assert "divyanshlabs.support@gmail.com" in priv.text

    # Removed /api/logs debug endpoint -> 404/405
    logs_res = client.post("/api/logs", json={"level": "info", "event": "x", "details": "y"})
    assert logs_res.status_code in (404, 405)

    # Disabled /docs in production mode
    docs_res = client.get("/docs")
    assert docs_res.status_code == 404

    # CORS denies arbitrary evil origin
    cors = client.options(
        "/api/health",
        headers={"Origin": "https://evil.example", "Access-Control-Request-Method": "GET"},
    )
    assert cors.headers.get("access-control-allow-origin") != "https://evil.example"

    # /delete-account portal + external script accessible cleanly
    del_page = client.get("/delete-account")
    assert del_page.status_code == 200
    assert "divyanshlabs.support@gmail.com" in del_page.text
    assert client.get("/delete-account.js").status_code == 200


def test_account_deletion_erases_all_user_data(client: TestClient):
    alice = _register(client, "delete.alice", password="DeleteMe123!").json()
    bob = _register(client, "delete.bob", password="DeleteMe123!", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}

    assert client.post("/api/contacts/add", headers=h_alice, json={"username": "delete.bob"}).status_code == 200
    assert client.post(
        "/api/messages/send",
        headers=h_alice,
        json={"recipient": "delete.bob", "ciphertext": VALID_CT, "iv": VALID_IV, "is_media": False},
    ).status_code == 200

    # Wrong password rejected 401
    bad_del = client.post("/api/profile/delete-account", headers=h_alice, json={"password": "WrongPassword9!"})
    assert bad_del.status_code == 401

    # Valid password deletes user, sessions, contacts, and messages
    ok_del = client.post("/api/profile/delete-account", headers=h_alice, json={"password": "DeleteMe123!"})
    assert ok_del.status_code == 200
    assert ok_del.json()["status"] == "deleted"

    assert client.get("/api/auth/me", headers=h_alice).status_code == 401
    assert client.post("/api/login", json={"username": "delete.alice", "password": "DeleteMe123!"}).status_code == 401
    assert client.get("/api/users/check-username", params={"username": "delete.alice"}).json()["available"] is True

    conn = app_main.get_db_connection()
    assert conn.execute("SELECT COUNT(*) FROM users WHERE username = 'delete.alice'").fetchone()[0] == 0
    assert conn.execute("SELECT COUNT(*) FROM messages WHERE sender = 'delete.alice' OR recipient = 'delete.alice'").fetchone()[0] == 0
    assert conn.execute("SELECT COUNT(*) FROM contacts WHERE owner = 'delete.alice' OR peer = 'delete.alice'").fetchone()[0] == 0
    conn.close()


def test_block_unblock_and_report_enforcement(client: TestClient):
    alice = _register(client, "block.alice").json()
    bob = _register(client, "block.bob", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}
    h_bob = {"Authorization": f"Bearer {bob['token']}"}

    # Initial add succeeds
    assert client.post("/api/contacts/add", headers=h_alice, json={"username": "block.bob"}).status_code == 200
    assert client.post("/api/contacts/add", headers=h_bob, json={"username": "block.alice"}).status_code == 200

    # Self-block rejected
    assert client.post("/api/contacts/block", headers=h_alice, json={"username": "block.alice"}).status_code == 400

    # Alice blocks Bob
    blk = client.post("/api/contacts/block", headers=h_alice, json={"username": "block.bob"})
    assert blk.status_code == 200
    assert blk.json()["status"] == "blocked"

    blocked_list = client.get("/api/contacts/blocked", headers=h_alice).json()["blocked"]
    assert [u["username"] for u in blocked_list] == ["block.bob"]

    # Blocked peer hidden from search and forbidden across keys/contacts/messages
    search_hits = client.get("/api/users/search", headers=h_alice, params={"q": "block.bob"}).json()["users"]
    assert search_hits == []
    assert client.get("/api/users/block.alice/public-key", headers=h_bob).status_code == 403
    assert client.post("/api/contacts/add", headers=h_bob, json={"username": "block.alice"}).status_code == 403
    assert client.post(
        "/api/messages/send",
        headers=h_bob,
        json={"recipient": "block.alice", "ciphertext": VALID_CT, "iv": VALID_IV, "is_media": False},
    ).status_code == 403
    assert client.post(
        "/api/messages/send",
        headers=h_alice,
        json={"recipient": "block.bob", "ciphertext": VALID_CT, "iv": VALID_IV, "is_media": False},
    ).status_code == 403
    assert client.get("/api/messages/block.alice/block.bob", headers=h_bob).status_code == 403

    # Bob unblocking Alice fails because Alice owns the block, Alice unblocking restores chat
    assert client.delete("/api/contacts/block/block.alice", headers=h_bob).status_code == 200
    assert client.get("/api/users/block.alice/public-key", headers=h_bob).status_code == 403
    assert client.delete("/api/contacts/block/block.bob", headers=h_alice).status_code == 200
    assert client.get("/api/contacts/blocked", headers=h_alice).json()["blocked"] == []
    assert client.get("/api/users/block.alice/public-key", headers=h_bob).status_code == 200

    # Report validation & also_block=True
    assert client.post(
        "/api/contacts/report",
        headers=h_alice,
        json={"username": "block.alice", "reason": "spam", "details": "self", "also_block": False},
    ).status_code == 400
    assert client.post(
        "/api/contacts/report",
        headers=h_alice,
        json={"username": "block.bob", "reason": "not_valid_reason", "details": "x", "also_block": False},
    ).status_code == 422

    rep = client.post(
        "/api/contacts/report",
        headers=h_alice,
        json={"username": "block.bob", "reason": "harassment", "details": "Abusive messages", "also_block": True},
    )
    assert rep.status_code == 200
    assert rep.json()["blocked"] is True
    assert client.get("/api/users/block.alice/public-key", headers=h_bob).status_code == 403


def test_ws_malformed_id_and_logout_all_disconnects_ws(client: TestClient):
    alice = _register(client, "ws.alice").json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}

    # Verify WAL journal mode is active
    conn = app_main.get_db_connection()
    mode = conn.execute("PRAGMA journal_mode").fetchone()[0]
    conn.close()
    assert str(mode).lower() == "wal"

    with client.websocket_connect(f"/ws/ws.alice?token={alice['token']}") as ws:
        # Malformed non-numeric id should NOT crash the WebSocket handler
        ws.send_json({"type": "delivered_ack", "id": "not-a-number"})
        ws.send_json({"type": "pin", "id": None})
        ws.send_json({"type": "ping"})
        pong = ws.receive_json()
        assert pong["type"] == "pong"

        # logout-all revokes token and actively kicks connected sockets
        res = client.post("/api/auth/logout-all", headers=h_alice)
        assert res.status_code == 200
        with pytest.raises(Exception):
            ws.receive_text()
