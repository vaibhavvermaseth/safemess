# Chapter 3: The FastAPI & SQLite Backend

The entire production server lives inside one clean Python file: [backend/main.py](../backend/main.py), powered by **FastAPI**, **Uvicorn** (ASGI server), **WebSockets**, and **SQLite**.

---

## 3.1 Why FastAPI + Uvicorn + SQLite?

| Technology | Role | Why Chosen for **safeMess** |
| :--- | :--- | :--- |
| **FastAPI** | HTTP & WebSocket routing + Pydantic validation | Clean async support, automatic JSON validation, single-file simplicity. |
| **Uvicorn** | ASGI web server (`--ws-max-size 16777216`) | Supports 16 MB WebSocket frames so encrypted images/documents pass cleanly without chunking complexity. |
| **SQLite (`chat.db`)** | Single-file relational database | Zero setup, zero background DB daemon RAM overhead, easy to inspect/backup/vacuum. |

---

## 3.2 Database Schema & Automatic Migrations (`init_db`)

When the FastAPI `lifespan` starts, `init_db()` ensures `backend/chat.db` exists, creates tables, adds missing columns safely with `ALTER TABLE` if upgrading an older database, enables incremental vacuuming (`PRAGMA auto_vacuum = INCREMENTAL`), and creates indexes:

1. **`users`**:
   - `id`, `username` (case-insensitive uniqueness checked on `/api/register`)
   - `password_hash` (`"<16-byte-salt>$<pbkdf2-hex>"`)
   - `public_key` (X.509 SPKI Base64 ECDH `P-256` key)
   - `encrypted_private_key`, `key_salt`, `key_iv` (for zero-knowledge multi-device restore)
   - `avatar` (profile image Data URL)
2. **`sessions`**:
   - `token` (`secrets.token_urlsafe(32)`), `username`, `created_at`
3. **`messages`**:
   - `id`, `sender`, `recipient`, `ciphertext`, `iv`, `edited`, `is_media`, `timestamp`
   - Indexed by `idx_messages_pair_time` on `(sender, recipient, timestamp)` so opening any chat stays fast.
4. **`client_logs`**:
   - Remote diagnostic logs (`username`, `level`, `event`, `details`, `user_agent`, `created_at`) posted via `POST /api/logs` and inspected locally in `dev safeMess`.

---

## 3.3 Authentication & Authorization Flow

1. **Registration (`POST /api/register`)**:
   - Enforces case-insensitive unique usernames (`LOWER(username) = LOWER(?)`).
   - Hashes password via `hash_password()` (120,000 PBKDF2-HMAC-SHA256 iterations).
   - Stores public key + wrapped private key backup.
   - Creates and returns a Bearer session `token`.
2. **Login (`POST /api/login`)**:
   - Verifies password in constant time via `verify_password()` (`hmac.compare_digest`).
   - Returns `{token, public_key, encrypted_private_key, key_salt, key_iv, avatar}` so the client can unlock its own E2EE identity locally.
3. **Every Protected Endpoint**:
   - Calls `require_auth_user(authorization)` to extract `Bearer <token>` and resolve `current_user`.
   - Conversation history (`GET /api/messages/{user1}/{user2}`) returns `403` unless `current_user in (u1, u2)`.
   - Editing (`PUT /api/messages/{message_id}`) and deleting (`DELETE /api/messages/{message_id}`) return `403` unless `row["sender"] == current_user`.

---

## 3.4 Real-Time Messaging with `ConnectionManager`

HTTP polling is slow and wastes battery. Instead, clients connect to `/ws/{username}?token=...`:
1. On connect, `websocket_endpoint()` checks `get_username_for_token(token) == cleaned_user`; otherwise it closes with WebSocket code `1008` (Unauthorized).
2. `ConnectionManager.connect()` keeps one active WebSocket per username in memory (`active_connections: Dict[str, WebSocket]`). If the user connects from a newer socket (e.g., switching between Android foreground UI and background service), the old socket is cleanly closed with `"Replaced by new connection"`.
3. Incoming JSON frames handle:
   - `"type": "ping"` → replies `{"type": "pong"}` (heartbeat).
   - `"type": "delivered_ack"` → deletes a temporary `is_media = 1` row from `chat.db` once downloaded by the recipient.
   - Chat message `{recipient, ciphertext, iv, is_media}`:
     - Checks `len(ciphertext) <= MAX_CIPHERTEXT_CHARS` (8 MB encrypted cap).
     - Runs `enforce_storage_limits(conn)`.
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
- `GET /api/app/download`: `_find_release_apk()` locates `android/app/build/outputs/apk/release/app-release.apk` (or `backend/updates/app-release.apk`) and streams it with MIME type `application/vnd.android.package-archive`.
- Bonus: FastAPI mounts [frontend/](../frontend/) at `/` last so all `/api/*` and `/ws/*` routes match first while static web files load seamlessly from the exact same server.

Next up: **[Chapter 4: The Web App](./04-The-Web-App.md)**.
