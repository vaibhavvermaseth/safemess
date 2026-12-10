# Chapter 3: The FastAPI & SQLite Backend

The production server lives inside modular FastAPI packages — [backend/main.py](../backend/main.py), [config.py](../backend/config.py), [db.py](../backend/db.py), [schemas.py](../backend/schemas.py), [ws_manager.py](../backend/ws_manager.py), [routers/](../backend/routers/), [security.py](../backend/security.py), [google_auth.py](../backend/google_auth.py), and [fallback_sync.py](../backend/fallback_sync.py) — powered by **FastAPI**, **Uvicorn** (ASGI server), **WebSockets**, **Argon2-CFFI**, and **SQLite**.

---

## 3.1 Why FastAPI + Uvicorn + SQLite?

| Technology | Role | Why Chosen for **safeMess** |
| :--- | :--- | :--- |
| **FastAPI** | HTTP & WebSocket routing + Pydantic validation | Clean async support, automatic JSON validation, single-file simplicity. |
| **Uvicorn** | ASGI web server (`--ws-max-size 16777216`) | Supports 16 MB WebSocket frames so encrypted images/documents pass cleanly without chunking complexity. |
| **SQLite (`chat.db`)** | Single-file relational database | Zero setup, zero background DB daemon RAM overhead, easy to inspect/backup/vacuum. |

---

## 3.2 Database Schema & Automatic Migrations (`init_db`)

When the FastAPI `lifespan` starts, `init_db()` ensures `backend/chat.db` exists, enables **SQLite WAL mode** (`PRAGMA journal_mode = WAL`) alongside `timeout=15.0` and `PRAGMA busy_timeout = 10000` for concurrent writes, creates tables, adds missing columns safely with `ALTER TABLE` if upgrading an older database, enables incremental vacuuming (`PRAGMA auto_vacuum = INCREMENTAL`), and creates indexes:

1. **`users`**:
   - `id`, `username` (canonical lowercase `@username` identity, 3–30 chars matching `[a-z0-9._]`, no `..`, reserved-word checked)
   - `handle` (UNIQUE case-insensitive `@username`), `display_name` (optional display name up to 40 chars)
   - `password_hash` (`$argon2id$...`, auto-upgrading legacy PBKDF2 hashes on login)
   - `public_key` (X.509 SPKI Base64 ECDH `P-256` key, bounded 64–256 decoded bytes)
   - `encrypted_private_key`, `key_salt`, `key_iv` (for zero-knowledge multi-device restore)
   - `avatar` (verified JPEG/PNG/WebP Base64 Data URL <= 200 KB), `inbox_key`, `token_version`, `show_online_status` (boolean online visibility flag)
2. **`contacts`**:
   - `(owner, peer)` mutual relationship pairs enabling IDOR-protected key exchange and chat access, indexed by `idx_contacts_peer`.
3. **`sessions`**:
   - `token` (`sha256:<hex>`), `username`, `expires_at` (14-day sliding TTL), `token_version`, `created_at` (indexed by `idx_sessions_username`).
4. **`messages`**:
   - `id`, `sender`, `recipient`, `ciphertext`, `iv`, `edited`, `is_media`, `delivered_at`, `seen_at`, `reactions_json`, `pinned`, `reply_to_id`, `client_msg_id`, `expires_at`, `timestamp`
   - Indexed by `idx_messages_pair_time`, `idx_messages_client_id`, `idx_messages_expires_at`, and covering `idx_messages_recipient_seen`; `purge_expired_messages(conn)` deletes expired disappearing messages before queries and inside `enforce_storage_limits`.
5. **`scheduled_messages`**:
   - `id`, `sender`, `recipient`, `ciphertext`, `iv`, `is_media`, `reply_to_id`, `expires_in_seconds`, `scheduled_for` (UTC), `status` (`'pending'`|`'sent'`|`'cancelled'`), `created_at` (indexed by `idx_scheduled_due`).
   - FastAPI's `lifespan` runs a 5-second `_scheduled_dispatch_loop()` calling `flush_due_scheduled_messages()`, promoting due encrypted messages into `messages` and fanning out WS `"message"` + `"scheduled_sent"` events.
6. **`groups`, `group_members`, `group_messages`, `group_audit_logs` (`v2.8.0` Nested Tree Groups)**:
   - `groups`: `id`, `name`, `description`, `parent_group_id` (recursive `ON DELETE CASCADE` tree), `banner_data` (`1200×400` validated Data URL), `post_permission` (`'everyone'`|`'admins_only'`), `slowmode_seconds`, `created_by`, `created_at`, `updated_at` (`idx_groups_parent`).
   - `group_members`: `(group_id, username)`, `role` (`'owner'`|`'admin'`|`'member'`), ECDH-wrapped `encrypted_group_key`, `key_wrap_iv`, `key_sender`, `muted_until`, `joined_at` (`idx_group_members_user`).
   - `group_messages` (`idx_group_msgs_group_time`) & `group_audit_logs` (`idx_group_audit_time`) track encrypted group traffic and owner/admin monitoring events (`message_sent`, `message_deleted_self`, `message_deleted_mod`, `member_added`, `role_changed`, `member_muted`, `group_updated`, etc.).
7. **`blocked_users` & `user_reports` (Play UGC Moderation)**:
   - `blocked_users` (`(blocker, blocked)` PRIMARY KEY, plus `idx_blocked_users_blocked`): managed via `GET /api/contacts/blocked`, `POST /api/contacts/block`, and `DELETE /api/contacts/block/{username}`; enforces mutual `_is_blocked` rejection (`403`) across contact adds, search, `/public-key`, history, sends, and WebSocket typing.
   - `user_reports` (`id`, `reporter`, `reported_user`, `reason`, `details`, `created_at`): accepts validated abuse reports (`spam`, `harassment`, `impersonation`, `other`) via `POST /api/contacts/report` with optional `also_block=true`.
8. **`auth_failures` & `security_audit_logs`**:
   - `auth_failures` tracks progressive login failure lockouts (`fail_count`, `locked_until`, `last_failed_at`).
   - `security_audit_logs` records server-side security audit events (retained 90 days) for local inspection in `dev safeMess`. The old `client_logs` / `POST /api/logs` debug surface was removed.

---

## 3.3 Authentication, Security Headers & IDOR Protection

1. **Registration (`POST /api/register`)**:
   - Validates Instagram/Telegram-style `@username` handles via `validate_handle()`, enforces 8–128 char passwords, validates SPKI `public_key` + wrapped backup Base64 blobs, hashes passwords with **Argon2id**, and returns a hashed expiring Bearer `token`.
2. **Login (`POST /api/login`)**:
   - Enforces per-IP rate limiting and progressive account lockouts (`check_account_lockout` / `record_failed_login`), verifies password in constant time (transparently re-hashing legacy PBKDF2 to Argon2id), and returns `{token, handle, display_name, public_key, encrypted_private_key, key_salt, key_iv, avatar, fallback}`.
3. **Every Protected Endpoint**:
   - Calls `require_auth_user(authorization)` to extract `Bearer <token>`, verify TTL + `token_version`, and refresh sliding expiry when `< 7` days remain.
   - `GET /api/users/{username}/public-key` requires authentication AND a mutual contact/message-pair relationship (`_is_pair_authorized`, returning `403` otherwise).
   - Conversation history (`GET /api/messages/{user1}/{user2}`) returns `403` unless `current_user in (u1, u2)` and `_is_pair_authorized` holds; editing and deleting enforce `row["sender"] == current_user`; `/info`, `/react`, and `/pin` return `404` for non-participants to prevent ID enumeration.
4. **Account Deletion & Global Logout**:
   - `POST /api/auth/logout-all`, password change, and `POST /api/profile/delete-account` bump `token_version`, clear primary/fallback sessions, and invoke `ConnectionManager.disconnect_all_for_user()` to close active WebSockets immediately (`4001`).
   - `POST /api/profile/delete-account` verifies the user's password, erases user rows, contacts, `blocked_users`, sessions, messages, failure counters, and Google links, then triggers Supabase directory sync.
5. **Security Middleware, Compression & Sync Efficiency**:
   - Attaches `Content-Security-Policy`, `Strict-Transport-Security`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, and `Permissions-Policy`, restricts CORS via `SAFEMESS_ALLOWED_ORIGINS`, enforces a `10 MB` HTTP body limit (`MAX_HTTP_BODY_BYTES`), enables `GZipMiddleware(minimum_size=512)` for smaller JSON/JS/CSS responses, and disables `/docs` & OpenAPI when `SAFEMESS_DISABLE_DOCS=1`.
   - `fallback_sync.py` tracks a deterministic SHA-256 digest (`_last_directory_digest`) across `(users, contacts)` snapshots so periodic background syncs skip redundant HTTPS uploads to Supabase when nothing changed (overridable via `force=True`).

---

## 3.4 Real-Time Messaging with `ConnectionManager`

HTTP polling is slow and wastes battery. Instead, clients connect to `/ws/{username}?token=...`:
1. On connect, `websocket_endpoint()` checks `get_username_for_token(token) == cleaned_user`; otherwise it closes with WebSocket code `1008` (Unauthorized).
2. `ConnectionManager.connect()` tracks active WebSockets per username (`active_connections: Dict[str, List[WebSocket]]`). When `logout-all`, password change, or account deletion occurs, `disconnect_all_for_user()` immediately closes all active sockets with WebSocket close code `4001`.
3. Incoming JSON frames validate frame IDs safely (`_safe_int`), enforce per-socket rate limits (`ws_send`, `ws_ack`, `ws_react`, `ws_pin`, `ws_typing`), verify mutual non-blocked contact relationships, and handle:
   - `"type": "ping"` → replies `{"type": "pong"}` (heartbeat).
   - `"type": "delivered_ack"` → deletes a temporary `is_media = 1` row from `chat.db` once downloaded by the recipient.
   - Chat message `{recipient, ciphertext, iv, is_media}`:
     - Checks `len(ciphertext) <= MAX_CIPHERTEXT_CHARS` (8 MB encrypted cap).
     - Enforces `_is_blocked` mutual block rules (`403`) and `enforce_storage_limits(conn)`.
     - Inserts into `messages`.
     - Sends `"type": "message"` to the recipient (if online) and `"type": "ack"` back to the sender with the real database `id`.

---

## 3.5 Keeping Your Laptop SSD Safe: Store-and-Forward & 5 GB / 10 GB Caps

Three layers work together so media cannot fill up your laptop:

1. **Immediate Media Deletion on Delivery**:
   - Attachments set `is_media = 1` (and the server also auto-flags any ciphertext > 8,192 chars as media).
   - Once the recipient downloads and caches the photo/document locally, their client sends `{"type": "delivered_ack", "id": msg_id}` over WebSocket (or `POST /api/messages/{msg_id}/ack-delivered` over HTTP).
   - The backend verifies `row["recipient"] == current_user and row["is_media"] == 1`, deletes that row from `messages`, and calls `PRAGMA incremental_vacuum(500)`.
2. **14-Day Expiry + 5 GB Soft Cap / 10 GB Hard Cap (`enforce_storage_limits`)**:
   - `SOFT_DB_CAP_BYTES = 5 * 1024**3` (5 GB)
   - `HARD_DB_CAP_BYTES = 10 * 1024**3` (10 GB)
   - On incoming messages, any undelivered media older than 14 days is expired (`timestamp < datetime('now', '-14 days')`).
   - If `chat.db` exceeds 5 GB, `enforce_storage_limits` prunes batches of 50 oldest `is_media = 1` rows (and oldest text rows only if needed) + `PRAGMA incremental_vacuum(2000)` until back under 5 GB.
   - Under sudden spikes above 5 GB, bursts are permitted up to 10 GB; if still ≥ 10 GB after pruning, new sends are rejected cleanly with `"Server storage limit (10 GB) reached"`.

---

## 3.6 Over-The-Air (OTA) Android Self-Update Endpoints

So you don't need Google Play Store or USB cables every time an Android update is built:
- `GET /api/app/version`: `_read_android_version()` reads `backend/updates/version.json` or falls back directly to parsing `versionCode` and `versionName` from `android/app/build.gradle.kts`, returning `{available, version_code, version_name, apk_url}`.
- `GET /api/app/download`: `_find_release_apk()` locates `backend/updates/app-release.apk` (the signed `sideload` flavor APK) or Gradle's `sideload`/`release` output and streams it with MIME type `application/vnd.android.package-archive`.
- Public compliance pages: FastAPI serves `/privacy` ([privacy.html](../frontend/privacy.html)), `/delete-account` ([delete-account.html](../frontend/delete-account.html) + [delete-account.js](../frontend/delete-account.js)), and mounts [frontend/](../frontend/) at `/` last.

Next up: **[Chapter 4: The Web App](./04-The-Web-App.md)**.
