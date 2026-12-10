"""Tests for WebSocket frame guards, SQLite WAL concurrency, and global disconnect."""

import pytest
from fastapi.testclient import TestClient

import main as app_main
from conftest import VALID_CT, VALID_IV, VALID_PK_2, register_user


def test_ws_malformed_id_and_logout_all_disconnects_ws(client: TestClient):
    alice = register_user(client, "ws.alice").json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}

    conn = app_main.get_db_connection()
    mode = conn.execute("PRAGMA journal_mode").fetchone()[0]
    conn.close()
    assert str(mode).lower() == "wal"

    with client.websocket_connect(f"/ws/ws.alice?token={alice['token']}") as ws:
        ws.send_json({"type": "delivered_ack", "id": "not-a-number"})
        ws.send_json({"type": "pin", "id": None})
        ws.send_json({"type": "ping"})
        assert ws.receive_json()["type"] == "pong"

        res = client.post("/api/auth/logout-all", headers=h_alice)
        assert res.status_code == 200
        with pytest.raises(Exception):
            ws.receive_text()


def test_ws_media_delivered_ack_deletes_media_row(client: TestClient):
    alice = register_user(client, "ws.media.a").json()
    bob = register_user(client, "ws.media.b", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}

    assert client.post("/api/contacts/add", headers=h_alice, json={"username": "ws.media.b"}).status_code == 200
    send = client.post(
        "/api/messages/send",
        headers=h_alice,
        json={"recipient": "ws.media.b", "ciphertext": VALID_CT, "iv": VALID_IV, "is_media": True},
    )
    assert send.status_code == 200
    msg_id = send.json()["message"]["id"]

    with client.websocket_connect(f"/ws/ws.media.b?token={bob['token']}") as ws:
        ws.send_json({"type": "delivered_ack", "id": msg_id})
        ws.send_json({"type": "ping"})
        assert ws.receive_json()["type"] == "pong"

    conn = app_main.get_db_connection()
    row = conn.execute("SELECT id FROM messages WHERE id = ?", (msg_id,)).fetchone()
    conn.close()
    assert row is None


def test_sqlite_indexes_and_directory_sync_digest_skip(client: TestClient, monkeypatch):
    register_user(client, "cache.alice")
    conn = app_main.get_db_connection()
    idx_names = {
        r["name"]
        for r in conn.execute("SELECT name FROM sqlite_master WHERE type = 'index'").fetchall()
    }
    conn.close()
    for expected in (
        "idx_sessions_username",
        "idx_contacts_peer",
        "idx_blocked_users_blocked",
        "idx_messages_recipient_seen",
    ):
        assert expected in idx_names

    import fallback_sync

    calls = []
    monkeypatch.setenv("SUPABASE_URL", "https://example.supabase.co")
    monkeypatch.setenv("SUPABASE_PUBLISHABLE_KEY", "pk_test")
    monkeypatch.setattr(fallback_sync, "_load_private_key", lambda: object())
    monkeypatch.setattr(fallback_sync, "_last_directory_digest", None)
    monkeypatch.setattr(
        fallback_sync,
        "_call_relay_as_server",
        lambda payload: calls.append(payload) or {"status": "ok"},
    )

    assert fallback_sync.sync_directory_to_supabase_sync(app_main.get_db_connection) is True
    assert len(calls) == 1
    # Identical state skips redundant Supabase HTTP POST
    assert fallback_sync.sync_directory_to_supabase_sync(app_main.get_db_connection) is True
    assert len(calls) == 1


def test_online_status_privacy_hides_presence(client: TestClient):
    alice = register_user(client, "priv.alice").json()
    bob = register_user(client, "priv.bob", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}
    h_bob = {"Authorization": f"Bearer {bob['token']}"}

    assert client.post("/api/contacts/add", json={"username": "priv.bob"}, headers=h_alice).status_code == 200

    with client.websocket_connect(f"/ws/priv.bob?token={bob['token']}"):
        # Visible by default
        search1 = client.get("/api/users/search?q=priv.bob", headers=h_alice)
        assert search1.status_code == 200
        assert search1.json()["users"][0]["online"] is True

        # Bob disables online status visibility
        priv_res = client.put("/api/profile/privacy", json={"show_online_status": False}, headers=h_bob)
        assert priv_res.status_code == 200
        assert priv_res.json()["show_online_status"] is False

        search2 = client.get("/api/users/search?q=priv.bob", headers=h_alice)
        assert search2.json()["users"][0]["online"] is False
        pk_res = client.get("/api/users/priv.bob/public-key", headers=h_alice)
        assert pk_res.status_code == 200
        assert pk_res.json()["online"] is False


def test_disappearing_messages_expiry_and_purge(client: TestClient):
    alice = register_user(client, "ephem.alice").json()
    bob = register_user(client, "ephem.bob", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}
    h_bob = {"Authorization": f"Bearer {bob['token']}"}

    assert client.post("/api/contacts/add", json={"username": "ephem.bob"}, headers=h_alice).status_code == 200
    send_res = client.post(
        "/api/messages/send",
        json={
            "recipient": "ephem.bob",
            "ciphertext": VALID_CT,
            "iv": VALID_IV,
            "expires_in_seconds": 60,
        },
        headers=h_alice,
    )
    assert send_res.status_code == 200
    msg = send_res.json()["message"]
    assert msg["expires_at"] is not None

    hist1 = client.get("/api/messages/ephem.alice/ephem.bob", headers=h_bob)
    assert hist1.status_code == 200
    assert len(hist1.json()["messages"]) == 1

    # Simulate expiry passing in SQLite and verify auto-purge on history & info lookup
    conn = app_main.get_db_connection()
    with conn:
        conn.execute("UPDATE messages SET expires_at = datetime('now', '-5 seconds') WHERE id = ?", (msg["id"],))
    conn.close()

    hist2 = client.get("/api/messages/ephem.alice/ephem.bob", headers=h_bob)
    assert hist2.status_code == 200
    assert hist2.json()["messages"] == []
    assert client.get(f"/api/messages/{msg['id']}/info", headers=h_bob).status_code == 404


def test_schedule_and_deliver_message(client: TestClient):
    from datetime import datetime, timedelta, timezone

    alice = register_user(client, "sched.alice").json()
    bob = register_user(client, "sched.bob", pk=VALID_PK_2).json()
    h_alice = {"Authorization": f"Bearer {alice['token']}"}
    h_bob = {"Authorization": f"Bearer {bob['token']}"}

    assert client.post("/api/contacts/add", json={"username": "sched.bob"}, headers=h_alice).status_code == 200

    future_iso = (datetime.now(timezone.utc) + timedelta(minutes=30)).isoformat()
    sched_res = client.post(
        "/api/messages/schedule",
        json={
            "recipient": "sched.bob",
            "ciphertext": VALID_CT,
            "iv": VALID_IV,
            "scheduled_for": future_iso,
        },
        headers=h_alice,
    )
    assert sched_res.status_code == 200
    sched = sched_res.json()["scheduled"]
    assert sched["status"] == "pending"

    listed = client.get("/api/messages/scheduled?peer=sched.bob", headers=h_alice)
    assert listed.status_code == 200
    assert len(listed.json()["scheduled"]) == 1

    # Bob cannot cancel Alice's scheduled message
    assert client.delete(f"/api/messages/scheduled/{sched['id']}", headers=h_bob).status_code == 404

    # Simulate due time reaching now and verify auto-delivery on scheduled flush
    conn = app_main.get_db_connection()
    with conn:
        conn.execute(
            "UPDATE scheduled_messages SET scheduled_for = datetime('now', '-2 seconds') WHERE id = ?",
            (sched["id"],),
        )
    conn.close()

    listed_after = client.get("/api/messages/scheduled?peer=sched.bob", headers=h_alice)
    assert listed_after.status_code == 200
    assert listed_after.json()["scheduled"] == []

    hist = client.get("/api/messages/sched.alice/sched.bob", headers=h_bob)
    assert hist.status_code == 200
    assert len(hist.json()["messages"]) == 1
