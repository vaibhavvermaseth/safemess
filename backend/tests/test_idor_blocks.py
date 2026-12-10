"""Tests for IDOR protections, security headers, CORS, blocklists, and abuse reporting."""

from fastapi.testclient import TestClient

from conftest import VALID_CT, VALID_IV, VALID_PK, VALID_PK_2, register_user


def test_idor_protection_across_public_keys_messages_and_actions(client: TestClient):
    alice = register_user(client, "alice.idor", pk=VALID_PK).json()
    bob = register_user(client, "bob.idor", pk=VALID_PK_2).json()
    eve = register_user(client, "eve.idor", pk=VALID_PK).json()

    h_alice = {"Authorization": f"Bearer {alice['token']}"}
    h_bob = {"Authorization": f"Bearer {bob['token']}"}
    h_eve = {"Authorization": f"Bearer {eve['token']}"}

    assert client.get("/api/users/alice.idor/public-key").status_code == 401
    assert client.get("/api/users/bob.idor/public-key", headers=h_eve).status_code == 403

    add = client.post("/api/contacts/add", headers=h_alice, json={"username": "@bob.idor"})
    assert add.status_code == 200

    pk_ok = client.get("/api/users/bob.idor/public-key", headers=h_alice)
    assert pk_ok.status_code == 200
    assert pk_ok.json()["public_key"] == VALID_PK_2

    send_res = client.post(
        "/api/messages/send",
        headers=h_alice,
        json={"recipient": "bob.idor", "ciphertext": VALID_CT, "iv": VALID_IV, "is_media": False},
    )
    assert send_res.status_code == 200
    msg_id = send_res.json()["message"]["id"]

    assert client.get("/api/messages/alice.idor/bob.idor", headers=h_eve).status_code == 403
    assert client.get(f"/api/messages/{msg_id}/info", headers=h_eve).status_code == 404
    assert client.post(f"/api/messages/{msg_id}/react", headers=h_eve, json={"emoji": "👍"}).status_code == 404
    assert client.post(f"/api/messages/{msg_id}/pin", headers=h_eve).status_code == 404
    assert client.put(f"/api/messages/{msg_id}", headers=h_eve, json={"ciphertext": VALID_CT, "iv": VALID_IV}).status_code == 403
    assert client.delete(f"/api/messages/{msg_id}", headers=h_eve).status_code == 403

    assert client.put(f"/api/messages/{msg_id}", headers=h_bob, json={"ciphertext": VALID_CT, "iv": VALID_IV}).status_code == 403
    assert client.delete(f"/api/messages/{msg_id}", headers=h_bob).status_code == 403
    assert client.get("/api/messages/bob.idor/eve.idor", headers=h_alice).status_code == 403


def test_security_headers_cors_and_removed_debug_endpoint(client: TestClient):
    res = client.get("/api/health")
    assert res.status_code == 200
    assert res.headers.get("x-content-type-options") == "nosniff"
    assert res.headers.get("x-frame-options") == "DENY"
    assert "default-src" in res.headers.get("content-security-policy", "")

    priv = client.get("/privacy")
    assert priv.status_code == 200
    assert "vaibhavvermaseth@gmail.com" in priv.text

    logs_res = client.post("/api/logs", json={"level": "info", "event": "x", "details": "y"})
    assert logs_res.status_code in (404, 405)

    assert client.get("/docs").status_code == 404

    cors = client.options(
        "/api/health",
        headers={"Origin": "https://evil.example", "Access-Control-Request-Method": "GET"},
    )
    assert cors.headers.get("access-control-allow-origin") != "https://evil.example"

    del_page = client.get("/delete-account")
    assert del_page.status_code == 200
    assert "vaibhavvermaseth@gmail.com" in del_page.text
    assert client.get("/delete-account.js").status_code == 200


def test_block_unblock_and_report_enforcement(client: TestClient):
    alice = register_user(client, "block.alice").json()
    bob = register_user(client, "block.bob", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}
    h_bob = {"Authorization": f"Bearer {bob['token']}"}

    assert client.post("/api/contacts/add", headers=h_alice, json={"username": "block.bob"}).status_code == 200
    assert client.post("/api/contacts/add", headers=h_bob, json={"username": "block.alice"}).status_code == 200

    assert client.post("/api/contacts/block", headers=h_alice, json={"username": "block.alice"}).status_code == 400

    blk = client.post("/api/contacts/block", headers=h_alice, json={"username": "block.bob"})
    assert blk.status_code == 200
    assert blk.json()["status"] == "blocked"

    blocked_list = client.get("/api/contacts/blocked", headers=h_alice).json()["blocked"]
    assert [u["username"] for u in blocked_list] == ["block.bob"]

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

    assert client.delete("/api/contacts/block/block.alice", headers=h_bob).status_code == 200
    assert client.get("/api/users/block.alice/public-key", headers=h_bob).status_code == 403
    assert client.delete("/api/contacts/block/block.bob", headers=h_alice).status_code == 200
    assert client.get("/api/contacts/blocked", headers=h_alice).json()["blocked"] == []
    assert client.get("/api/users/block.alice/public-key", headers=h_bob).status_code == 200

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
