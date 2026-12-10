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
