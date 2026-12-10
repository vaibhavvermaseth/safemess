"""Tests for password hashing, @handle normalization, sessions, lockouts, and deletion."""

import hashlib
import secrets
import time

from fastapi.testclient import TestClient

import main as app_main
from conftest import VALID_CT, VALID_IV, VALID_PK_2, register_user
from security import SESSION_TTL_SECONDS, hash_password, verify_password_and_needs_rehash


def test_argon2id_hashing_and_legacy_pbkdf2_rehash():
    digest = hash_password("MySecretPass99")
    assert digest.startswith("$argon2id$")
    ok, needs_rehash = verify_password_and_needs_rehash("MySecretPass99", digest)
    assert ok is True
    assert needs_rehash is False

    salt = secrets.token_hex(16)
    dk = hashlib.pbkdf2_hmac("sha256", b"LegacyPass1", salt.encode("utf-8"), 120_000).hex()
    legacy_hash = f"{salt}${dk}"
    ok_leg, rehash_leg = verify_password_and_needs_rehash("LegacyPass1", legacy_hash)
    assert ok_leg is True
    assert rehash_leg is True

    bad_ok, _ = verify_password_and_needs_rehash("WrongPass1", legacy_hash)
    assert bad_ok is False


def test_handle_validation_instagram_style(client: TestClient):
    for bad in ["ab", "bad..dots", ".leading", "trailing.", "admin", "bad$char", "user name"]:
        r = client.get("/api/users/check-username", params={"username": bad})
        assert r.status_code == 200
        assert r.json()["available"] is False, f"{bad} should be rejected"

        reg = register_user(client, bad)
        assert reg.status_code == 422, f"Register should reject {bad}"

    avail = client.get("/api/users/check-username", params={"username": "@Divyansh.Labs_1"})
    assert avail.status_code == 200
    assert avail.json()["valid"] is True
    assert avail.json()["available"] is True

    r = register_user(client, "@Divyansh.Labs_1")
    assert r.status_code == 200
    body = r.json()
    assert body["username"] == "divyansh.labs_1"
    assert body["handle"] == "divyansh.labs_1"

    chk = client.get("/api/users/check-username", params={"username": "@DIVYANSH.LABS_1"})
    assert chk.status_code == 200
    assert chk.json()["available"] is False


def test_password_strength_and_pbkdf2_upgrade_on_login(client: TestClient):
    weak = register_user(client, "alice.user", password="123")
    assert weak.status_code == 422

    res = register_user(client, "alice.user", password="AlicePassword1!")
    assert res.status_code == 200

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
    reg = register_user(client, "bob.user", password="BobPassword1!").json()
    tok1 = reg["token"]

    conn = app_main.get_db_connection()
    row = conn.execute("SELECT token, expires_at FROM sessions WHERE username = 'bob.user'").fetchone()
    assert row["token"].startswith("sha256:")
    assert row["token"] != tok1
    assert row["expires_at"] > int(time.time()) + SESSION_TTL_SECONDS - 60

    with conn:
        conn.execute("UPDATE sessions SET expires_at = ? WHERE username = 'bob.user'", (int(time.time()) - 10,))
    conn.close()

    me_exp = client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok1}"})
    assert me_exp.status_code == 401

    tok2 = client.post("/api/login", json={"username": "bob.user", "password": "BobPassword1!"}).json()["token"]
    tok3 = client.post("/api/login", json={"username": "bob.user", "password": "BobPassword1!"}).json()["token"]

    assert client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok2}"}).status_code == 200
    assert client.post("/api/auth/logout-all", headers={"Authorization": f"Bearer {tok2}"}).status_code == 200
    assert client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok2}"}).status_code == 401
    assert client.get("/api/auth/me", headers={"Authorization": f"Bearer {tok3}"}).status_code == 401


def test_brute_force_lockout_and_audit_log_recording(client: TestClient):
    register_user(client, "target.user", password="CorrectPassword1!")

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


def test_account_deletion_erases_all_user_data(client: TestClient):
    alice = register_user(client, "delete.alice", password="DeleteMe123!").json()
    register_user(client, "delete.bob", password="DeleteMe123!", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}

    assert client.post("/api/contacts/add", headers=h_alice, json={"username": "delete.bob"}).status_code == 200
    assert client.post(
        "/api/messages/send",
        headers=h_alice,
        json={"recipient": "delete.bob", "ciphertext": VALID_CT, "iv": VALID_IV, "is_media": False},
    ).status_code == 200

    bad_del = client.post("/api/profile/delete-account", headers=h_alice, json={"password": "WrongPassword9!"})
    assert bad_del.status_code == 401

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
