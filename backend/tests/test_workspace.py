"""Tests for student workspace items, message conversions, and campus marketplace."""

from fastapi.testclient import TestClient

from tests.conftest import VALID_PK_2, register_user


def test_workspace_items_and_campus_marketplace(client: TestClient):
    u1 = register_user(client, "stud.one").json()
    u2 = register_user(client, "stud.two", pk=VALID_PK_2).json()
    h1 = {"Authorization": f"Bearer {u1['token']}"}
    h2 = {"Authorization": f"Bearer {u2['token']}"}

    # 1. Create personal reminder / pinned note / assignment
    r1 = client.post(
        "/api/workspace/items",
        json={
            "scope_type": "personal",
            "item_type": "assignment",
            "title": "DBMS Lab File",
            "subject_tag": "DBMS",
            "due_at": "2026-12-15 10:00",
        },
        headers=h1,
    )
    assert r1.status_code == 200
    item_id = r1.json()["item"]["id"]

    # IDOR: user 2 cannot toggle or delete user 1's personal item
    assert client.post(f"/api/workspace/items/{item_id}/toggle", headers=h2).status_code == 403
    assert client.delete(f"/api/workspace/items/{item_id}", headers=h2).status_code == 403

    # User 1 can toggle and list
    assert client.post(f"/api/workspace/items/{item_id}/toggle", headers=h1).json()["completed"] is True
    listed = client.get("/api/workspace/items?scope_type=all", headers=h1).json()["items"]
    assert any(i["id"] == item_id for i in listed)

    # 2. Campus Marketplace: user 1 lists a scientific calculator for rent
    m1 = client.post(
        "/api/marketplace",
        json={
            "title": "Casio fx-991EX Calculator",
            "description": "Clean condition for end-sem exams",
            "category": "instrument",
            "listing_type": "rent",
            "price_inr": 50,
            "rent_period": "per week",
            "campus": "GL Bajaj",
        },
        headers=h1,
    )
    assert m1.status_code == 200
    listing_id = m1.json()["listing"]["id"]

    market = client.get("/api/marketplace?listing_type=rent", headers=h2).json()["listings"]
    assert any(x["id"] == listing_id and x["seller"] == "stud.one" for x in market)

    # User 2 cannot delete User 1's listing
    assert client.delete(f"/api/marketplace/{listing_id}", headers=h2).status_code == 403
    assert client.delete(f"/api/marketplace/{listing_id}", headers=h1).status_code == 200
