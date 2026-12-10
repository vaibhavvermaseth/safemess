"""Student-centric workspace (reminders, tasks, assignments, notes, message conversions) & Campus Marketplace."""

from typing import Optional

from fastapi import APIRouter, Header, HTTPException, Query

from db import get_db_connection, require_auth_user
from schemas import CreateMarketplaceListingRequest, CreateWorkspaceItemRequest
from security import normalize_handle, rate_limiter

router = APIRouter()


def _normalize_scope(conn, current_user: str, scope_type: str, raw_scope_id: str) -> str:
    if scope_type == "personal":
        return current_user
    if scope_type == "chat":
        peer = normalize_handle(raw_scope_id)
        if not peer or "::" in raw_scope_id:
            parts = [normalize_handle(p) for p in raw_scope_id.split("::") if p.strip()]
            if len(parts) != 2 or current_user not in parts:
                raise HTTPException(status_code=403, detail="Unauthorized chat scope")
            return "::".join(sorted(parts))
        return "::".join(sorted([current_user, peer]))
    if scope_type == "group":
        try:
            gid = int(raw_scope_id)
        except ValueError as exc:
            raise HTTPException(status_code=400, detail="Invalid group scope_id") from exc
        row = conn.execute(
            "SELECT 1 FROM group_members WHERE group_id = ? AND username = ? AND status = 'active'",
            (gid, current_user),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=403, detail="Not an active member of this group")
        return str(gid)
    raise HTTPException(status_code=400, detail="Invalid scope_type")


@router.get("/api/workspace/items")
def list_workspace_items(
    scope_type: str = Query(default="personal"),
    scope_id: str = Query(default=""),
    item_type: str = Query(default=""),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        st = scope_type.strip().lower()
        if st == "all":
            group_ids = [
                str(r["group_id"])
                for r in conn.execute(
                    "SELECT group_id FROM group_members WHERE username = ? AND status = 'active'",
                    (current_user,),
                ).fetchall()
            ]
            rows = conn.execute(
                """
                SELECT * FROM student_items
                WHERE (scope_type = 'personal' AND scope_id = ?)
                   OR (scope_type = 'chat' AND (scope_id LIKE ? OR scope_id LIKE ?))
                   OR created_by = ?
                   OR assigned_to = ?
                ORDER BY completed ASC, id DESC
                LIMIT 200
                """,
                (current_user, f"{current_user}::%", f"%::{current_user}", current_user, current_user),
            ).fetchall()
            items = [dict(r) for r in rows]
            if group_ids:
                placeholders = ",".join("?" for _ in group_ids)
                g_rows = conn.execute(
                    f"SELECT * FROM student_items WHERE scope_type = 'group' AND scope_id IN ({placeholders}) ORDER BY completed ASC, id DESC LIMIT 200",  # nosec B608 - placeholders only
                    tuple(group_ids),
                ).fetchall()
                seen = {i["id"] for i in items}
                for gr in g_rows:
                    if gr["id"] not in seen:
                        items.append(dict(gr))
            if item_type:
                items = [i for i in items if i["item_type"] == item_type]
            return {"items": items}

        canonical_scope = _normalize_scope(conn, current_user, st, scope_id)
        if item_type:
            rows = conn.execute(
                "SELECT * FROM student_items WHERE scope_type = ? AND scope_id = ? AND item_type = ? ORDER BY completed ASC, id DESC LIMIT 200",
                (st, canonical_scope, item_type),
            ).fetchall()
        else:
            rows = conn.execute(
                "SELECT * FROM student_items WHERE scope_type = ? AND scope_id = ? ORDER BY completed ASC, id DESC LIMIT 200",
                (st, canonical_scope),
            ).fetchall()
        return {"items": [dict(r) for r in rows]}
    finally:
        conn.close()


@router.post("/api/workspace/items")
def create_workspace_item(
    payload: CreateWorkspaceItemRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("workspace_create", current_user, limit=60, window_seconds=60)
    conn = get_db_connection()
    try:
        canonical_scope = _normalize_scope(conn, current_user, payload.scope_type, payload.scope_id)
        with conn:
            cur = conn.execute(
                """
                INSERT INTO student_items (
                    scope_type, scope_id, item_type, title, details,
                    subject_tag, assigned_to, due_at, created_by
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    payload.scope_type,
                    canonical_scope,
                    payload.item_type,
                    payload.title,
                    payload.details,
                    payload.subject_tag,
                    payload.assigned_to,
                    payload.due_at,
                    current_user,
                ),
            )
            row = conn.execute("SELECT * FROM student_items WHERE id = ?", (cur.lastrowid,)).fetchone()
        return {"status": "ok", "item": dict(row)}
    finally:
        conn.close()


@router.post("/api/workspace/items/{item_id:int}/toggle")
def toggle_workspace_item(
    item_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute("SELECT * FROM student_items WHERE id = ?", (item_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Item not found")
        if row["scope_type"] == "personal" and row["scope_id"] != current_user:
            raise HTTPException(status_code=403, detail="Not authorized to access this personal item")
        _normalize_scope(conn, current_user, row["scope_type"], row["scope_id"])
        next_val = 0 if row["completed"] else 1
        with conn:
            conn.execute("UPDATE student_items SET completed = ? WHERE id = ?", (next_val, item_id))
        return {"status": "ok", "id": item_id, "completed": bool(next_val)}
    finally:
        conn.close()


@router.delete("/api/workspace/items/{item_id:int}")
def delete_workspace_item(
    item_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute("SELECT * FROM student_items WHERE id = ?", (item_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Item not found")
        if row["scope_type"] == "personal" and row["scope_id"] != current_user:
            raise HTTPException(status_code=403, detail="Not authorized to access this personal item")
        _normalize_scope(conn, current_user, row["scope_type"], row["scope_id"])
        if row["created_by"] != current_user:
            is_group_mod = False
            if row["scope_type"] == "group":
                gm = conn.execute(
                    "SELECT role FROM group_members WHERE group_id = ? AND username = ? AND status = 'active'",
                    (int(row["scope_id"]), current_user),
                ).fetchone()
                is_group_mod = gm is not None and gm["role"] in ("owner", "admin")
            if not is_group_mod:
                raise HTTPException(status_code=403, detail="Only the creator or group admin can delete this item")
        with conn:
            conn.execute("DELETE FROM student_items WHERE id = ?", (item_id,))
        return {"status": "ok", "id": item_id}
    finally:
        conn.close()


@router.get("/api/marketplace")
def list_marketplace(
    q: str = Query(default=""),
    listing_type: str = Query(default=""),
    category: str = Query(default=""),
    authorization: Optional[str] = Header(default=None),
) -> dict:
    require_auth_user(authorization)
    conn = get_db_connection()
    try:
        sql = """
            SELECT m.*, u.display_name AS seller_display_name, u.handle AS seller_handle
            FROM marketplace_listings m
            LEFT JOIN users u ON u.username = m.seller
            WHERE m.status != 'closed'
        """
        params: list = []
        if listing_type in ("sell", "rent"):
            sql += " AND m.listing_type = ?"
            params.append(listing_type)
        if category in ("instrument", "books", "electronics", "lab_gear", "other"):
            sql += " AND m.category = ?"
            params.append(category)
        if q.strip():
            like = f"%{q.strip()}%"
            sql += " AND (m.title LIKE ? OR m.description LIKE ? OR m.campus LIKE ?)"
            params.extend([like, like, like])
        sql += " ORDER BY m.id DESC LIMIT 100"
        rows = conn.execute(sql, tuple(params)).fetchall()
        return {"listings": [dict(r) for r in rows]}
    finally:
        conn.close()


@router.post("/api/marketplace")
def create_marketplace_listing(
    payload: CreateMarketplaceListingRequest,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    rate_limiter.check("marketplace_create", current_user, limit=20, window_seconds=300)
    conn = get_db_connection()
    try:
        with conn:
            cur = conn.execute(
                """
                INSERT INTO marketplace_listings (
                    seller, title, description, category, listing_type,
                    price_inr, rent_period, campus, image_data
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    current_user,
                    payload.title,
                    payload.description,
                    payload.category,
                    payload.listing_type,
                    payload.price_inr,
                    payload.rent_period.strip()[:40],
                    payload.campus.strip()[:60],
                    payload.image_data,
                ),
            )
            row = conn.execute("SELECT * FROM marketplace_listings WHERE id = ?", (cur.lastrowid,)).fetchone()
        return {"status": "ok", "listing": dict(row)}
    finally:
        conn.close()


@router.delete("/api/marketplace/{listing_id:int}")
def delete_marketplace_listing(
    listing_id: int,
    authorization: Optional[str] = Header(default=None),
) -> dict:
    current_user = require_auth_user(authorization)
    conn = get_db_connection()
    try:
        row = conn.execute("SELECT seller FROM marketplace_listings WHERE id = ?", (listing_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Listing not found")
        if row["seller"] != current_user:
            raise HTTPException(status_code=403, detail="Only the seller can delete this listing")
        with conn:
            conn.execute("DELETE FROM marketplace_listings WHERE id = ?", (listing_id,))
        return {"status": "ok", "id": listing_id}
    finally:
        conn.close()
