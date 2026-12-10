"""Tests for Discord-style nested tree groups, roles, banners, permissions & audit logs."""

import base64
from fastapi.testclient import TestClient

from tests.conftest import VALID_CT, VALID_IV, VALID_PK_2, register_user

VALID_WRAPPED_KEY = base64.b64encode(b"k" * 48).decode()
VALID_BANNER = "data:image/jpeg;base64," + base64.b64encode(b"\xff\xd8\xff\xe0" + b"a" * 32).decode()


def test_nested_tree_groups_roles_permissions_and_audit(client: TestClient):
    owner = register_user(client, "grp.owner").json()
    admin = register_user(client, "grp.admin", pk=VALID_PK_2).json()
    member = register_user(client, "grp.member", pk=VALID_PK_2).json()

    h_owner = {"Authorization": f"Bearer {owner['token']}"}
    h_admin = {"Authorization": f"Bearer {admin['token']}"}
    h_member = {"Authorization": f"Bearer {member['token']}"}

    # 1. Create root group "GL Bajaj" with banner
    root_res = client.post(
        "/api/groups",
        json={
            "name": "GL Bajaj",
            "description": "College workspace",
            "category": "college",
            "banner_data": VALID_BANNER,
            "wrapped_group_key": VALID_WRAPPED_KEY,
            "wrap_iv": VALID_IV,
        },
        headers=h_owner,
    )
    assert root_res.status_code == 200
    root_id = root_res.json()["group"]["id"]
    assert root_res.json()["group"]["my_role"] == "owner"

    # 2. Invite member and admin to root (status starts as pending until accepted)
    assert client.post(
        f"/api/groups/{root_id}/members",
        json={"username": "grp.member", "wrapped_group_key": VALID_WRAPPED_KEY, "wrap_iv": VALID_IV, "role": "member"},
        headers=h_owner,
    ).status_code == 200
    assert client.post(
        f"/api/groups/{root_id}/members",
        json={"username": "grp.admin", "wrapped_group_key": VALID_WRAPPED_KEY, "wrap_iv": VALID_IV, "role": "admin"},
        headers=h_owner,
    ).status_code == 200

    # Pending invitee sees invite in /api/groups -> invites and cannot send until accepted
    inv_res = client.get("/api/groups", headers=h_member)
    assert inv_res.status_code == 200
    assert len(inv_res.json()["invites"]) == 1
    assert inv_res.json()["invites"][0]["id"] == root_id
    assert client.post(
        f"/api/groups/{root_id}/messages",
        json={"ciphertext": VALID_CT, "iv": VALID_IV},
        headers=h_member,
    ).status_code == 403

    # Accept invites for member and admin
    assert client.post(f"/api/groups/{root_id}/invites/respond", json={"accept": True}, headers=h_member).status_code == 200
    assert client.post(f"/api/groups/{root_id}/invites/respond", json={"accept": True}, headers=h_admin).status_code == 200

    # Update group avatar_data (profile pic)
    assert client.put(
        f"/api/groups/{root_id}",
        json={"avatar_data": VALID_BANNER},
        headers=h_owner,
    ).status_code == 200

    # Regular member cannot create subgroup
    assert client.post(
        "/api/groups",
        json={
            "name": "Unauthorized Sub",
            "parent_group_id": root_id,
            "wrapped_group_key": VALID_WRAPPED_KEY,
            "wrap_iv": VALID_IV,
        },
        headers=h_member,
    ).status_code == 403

    # 3. Admin creates nested subgroup "Official Group" (admins_only) inside "GL Bajaj"
    sub_res = client.post(
        "/api/groups",
        json={
            "name": "Official Group",
            "parent_group_id": root_id,
            "category": "college",
            "post_permission": "admins_only",
            "wrapped_group_key": VALID_WRAPPED_KEY,
            "wrap_iv": VALID_IV,
        },
        headers=h_admin,
    )
    assert sub_res.status_code == 200
    sub_id = sub_res.json()["group"]["id"]
    assert sub_res.json()["group"]["parent_group_id"] == root_id

    # Invite member to subgroup, accept, and verify admins_only blocks member posting
    assert client.post(
        f"/api/groups/{sub_id}/members",
        json={"username": "grp.member", "wrapped_group_key": VALID_WRAPPED_KEY, "wrap_iv": VALID_IV, "role": "member"},
        headers=h_admin,
    ).status_code == 200
    assert client.post(f"/api/groups/{sub_id}/invites/respond", json={"accept": True}, headers=h_member).status_code == 200
    assert client.post(
        f"/api/groups/{sub_id}/messages",
        json={"ciphertext": VALID_CT, "iv": VALID_IV},
        headers=h_member,
    ).status_code == 403

    # 4. In root group, member sends message -> admin deletes member's message -> audit logs capture both
    m_send = client.post(
        f"/api/groups/{root_id}/messages",
        json={"ciphertext": VALID_CT, "iv": VALID_IV},
        headers=h_member,
    )
    assert m_send.status_code == 200
    assert m_send.json()["message"]["recipient"] == f"group:{root_id}"
    msg_id = m_send.json()["message"]["id"]

    o_send = client.post(
        f"/api/groups/{root_id}/messages",
        json={"ciphertext": VALID_CT, "iv": VALID_IV},
        headers=h_owner,
    )
    owner_msg_id = o_send.json()["message"]["id"]

    # Admin cannot delete Owner's message
    assert client.delete(f"/api/groups/{root_id}/messages/{owner_msg_id}", headers=h_admin).status_code == 403
    # Admin CAN delete Member's message
    assert client.delete(f"/api/groups/{root_id}/messages/{msg_id}", headers=h_admin).status_code == 200

    # Regular member cannot read audit logs; Owner/Admin can
    assert client.get(f"/api/groups/{root_id}/audit-logs", headers=h_member).status_code == 403
    logs_res = client.get(f"/api/groups/{root_id}/audit-logs", headers=h_owner)
    assert logs_res.status_code == 200
    logs = logs_res.json()["logs"]
    del_log = next(l for l in logs if l["action"] == "msg_deleted")
    assert del_log["actor"] == "grp.admin"
    assert del_log["target_user"] == "grp.member"
    assert del_log["message_id"] == msg_id

    # 5. Mute member & verify 403 on send
    assert client.post(
        f"/api/groups/{root_id}/members/grp.member/mute",
        json={"minutes": 10},
        headers=h_admin,
    ).status_code == 200
    assert client.post(
        f"/api/groups/{root_id}/messages",
        json={"ciphertext": VALID_CT, "iv": VALID_IV},
        headers=h_member,
    ).status_code == 403

    # 6. Deleting root cascades to subgroup
    del_grp = client.delete(f"/api/groups/{root_id}", headers=h_owner)
    assert del_grp.status_code == 200
    assert set(del_grp.json()["deleted_group_ids"]) == {root_id, sub_id}
