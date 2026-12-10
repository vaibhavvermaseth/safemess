# Chapter 8: Privacy Controls, Scheduling & Nested Groups

Starting in `v2.5.0`–`v2.8.0`, **safeMess** expanded from core E2EE 1-on-1 chat into a full privacy-first messaging and community suite without ever breaking the **Zero-Knowledge** invariant: neither the `instabox.sh` backend, Cloudflare, nor Supabase ever sees plaintext messages, biometric data, or unencrypted schedules.

---

## 8.1 App Lock + Biometric Auth (`v2.6.0`)

| Layer | Implementation | Storage & Security Model |
| :--- | :--- | :--- |
| **Android** | [AppLockHelper.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/AppLockHelper.kt), [DrawerAndDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/DrawerAndDialogs.kt), [SafeMessApp.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessApp.kt) | 4–12 digit PIN hashed with a 16-byte random salt (`SHA-256`) and verified in constant time (`MessageDigest.isEqual`), stored inside AndroidKeyStore-encrypted `SecurePrefs`. Optional `android.hardware.biometrics.BiometricPrompt` (API 28+, `USE_BIOMETRIC`). |
| **Web** | [index.html](../frontend/index.html), [app.js](../frontend/app.js) | Per-user salted SHA-256 PIN (`safemess_applock::<user>`) + optional HTTPS **WebAuthn** platform passkey/biometric prompt (`navigator.credentials.create` / `.get`). |

### Background Locking Without False Triggers
- When `App Lock` is enabled, `SafeMessViewModel.setAppForeground(false)` (`ON_STOP`) immediately sets `isAppLocked = true` and `SafeMessApp` closes open drawers/bottom sheets so nothing leaks above `AppLockOverlay`.
- System pickers (profile avatar picker, document/media picker) and Chrome Custom Tab Google OAuth call `suppressNextAppLock()` right before launching so normal in-app pickers do not interrupt the user with a lock prompt.

---

## 8.2 Disappearing Messages (`v2.6.0`)

Users can set a per-conversation timer (**Off**, **1m**, **1h**, **24h**, **7d**) inside **Peer Info** (`PeerSecuritySheet` on Android, right details drawer `#disappearTimerSelect` on Web):
1. **Sender Side**: Both WebSocket outbound frames and `POST /api/messages/send` accept `expires_in_seconds` (`1..2,592,000`).
2. **Server Side (`backend/db.py`, `backend/routers/messages.py`)**:
   - `messages.expires_at` (`idx_messages_expires_at`) stores `datetime('now', '+N seconds')` in UTC.
   - `purge_expired_messages(conn)` deletes expired rows before history/info queries and during `enforce_storage_limits(conn)`.
3. **Client Side**: Both `LocalCacheStore` (Android) and `app.js` (Web) persist `expiresAt` in local caches and run a **10-second expiry sweep** so expired messages vanish automatically from active threads without waiting for a server reload.

---

## 8.3 Online Status Privacy (`v2.6.0`)

- `users.show_online_status` (`INTEGER NOT NULL DEFAULT 1`) is exposed via `GET /api/profile/privacy` and `PUT /api/profile/privacy` (`PrivacySettingsRequest` in [schemas.py](../backend/schemas.py), rate-limited and logged to `security_audit_logs`).
- When disabled, [contacts.py](../backend/routers/contacts.py) forces `"online": False` across `/api/contacts/add`, `/api/users/search`, and `/api/users/{username}/public-key` even if the user holds an active WebSocket connection.

---

## 8.4 E2EE Schedule Messages (`v2.7.0`)

How **safeMess** lets you schedule a message for the future while keeping it encrypted end-to-end:
1. **Encrypt at Compose Time**: When you tap the **Schedule** clock button (`🕒` / `SafeMessIcons.Schedule`), pick a preset (`+15m`, `+1h`, `+3h`, `Tomorrow 09:00`) or custom local time, your device encrypts the plaintext (`ciphertext` + `iv`) with the peer's ECDH key immediately and converts your local time (e.g., IST) to UTC ISO-8601.
2. **Queue (`scheduled_messages` in [db.py](../backend/db.py))**: `POST /api/messages/schedule` validates future timestamps (`-60s` to `+365 days`), block/contact rules, and storage caps, storing only the encrypted payload in `scheduled_messages` (`idx_scheduled_due`).
3. **5-Second Dispatcher ([main.py](../backend/main.py) & [messages.py](../backend/routers/messages.py))**: FastAPI's `lifespan` runs `_scheduled_dispatch_loop()` every 5 seconds, calling `flush_due_scheduled_messages()` to promote due rows into `messages` (honoring `expires_in_seconds` if disappearing messages is active) and push real-time WS `"message"` to the recipient and `"scheduled_sent"` to the sender.
4. **Manage Queue**: `GET /api/messages/scheduled?peer=...` and `DELETE /api/messages/scheduled/{id}` let the sender decrypt, inspect, and cancel pending scheduled messages in their local timezone.

---

## 8.5 Nested Discord-Style Tree Groups, Banners & Audit Logs (`v2.8.0`)

1. **Recursive `parent_group_id` Tree:** Any group can contain nested subgroups (`Home > Relations / Cousins / Friends`, `Hostel > Roommates`, `GL Bajaj > Classmates / Official / DE Project / Hobby Projects`), rendered as an expandable/collapsible tree on both Android (`flattenGroupTree`) and Web (`renderGroupTreeNodes`). Deleting a parent group cascades cleanly (`ON DELETE CASCADE`).
2. **Per-Group E2EE (`ECDH` + `AES-256-GCM`):** The creator generates a 256-bit AES-GCM group key (`generateGroupAesKey` / `generateGroupKeyBytes`) and wraps it individually for each member using their ECDH `P-256` public key (`wrapGroupKeyForPeer` / `unwrapGroupKeyFromPeer`).
3. **1200×400 Group Banners & Moderation:** Owners/admins can upload `1200×400` JPEG banners rendered behind the chat header, toggle `post_permission` (`everyone` vs `admins_only`), configure `slowmode_seconds`, promote/demote admins, mute/kick members, delete other members' messages, and inspect `GET /api/groups/{id}/audit-logs` to monitor who sent and deleted messages.

---

## 8.5 Local Timezone Conversion (`UTC -> User Location / IST`)

- SQLite `CURRENT_TIMESTAMP` stores all server timestamps in **UTC** (`YYYY-MM-DD HH:MM:SS` without a `Z` suffix).
- **Android (`parseUtcTimestampToDate` in [MessengerComponents.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MessengerComponents.kt))**: Parses server timestamps explicitly as `UTC` and formats them in `TimeZone.getDefault()` (`HH:mm` in bubbles/previews, `Today`/`Yesterday`/`yyyy-MM-dd` for date dividers, and `yyyy-MM-dd HH:mm:ss` in `MessageInfoBottomSheet` & scheduled lists).
- **Web (`parseUtcDate`, `formatLocalTime`, `formatLocalDateKey`, `formatLocalDateTime` in [utils.js](../frontend/utils.js))**: Appends `Z` when missing and formats all timestamps in the browser's local timezone (e.g., **IST `+05:30`** in India, or whichever timezone the user is traveling in).

---

## 8.6 Media Viewer, Avatar Editor, Deletion & Multi-Select UX (`v2.4.1`–`v2.7.1`)

- **Multi-Select, Local Hide & Delivered Media Deletion (`v2.7.1` Fix)**: Selecting 1 item exposes **Edit**, **Info**, and **Delete**; selecting 2+ items switches to **Delete** and **Select All**, removing received messages locally via `hidden_messages` (`IndexedDB` / `LocalCacheStore`) so refreshes never resurrect them. Because delivered media rows (`is_media = 1`) are immediately purged from SQLite upon `delivered_ack`, `SafeMessApi.deleteMessage` and Web `deleteSelectedMessages` treat HTTP `404` on `DELETE /api/messages/{id}` cleanly as already deleted on the server while clearing `media_cache` and persisting `hidden_messages`.
- **In-App Photo & Video Viewer**: [MediaViewerDialog.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MediaViewerDialog.kt) (`HorizontalPager` pinch-zoom photos + `VideoView` player) and `#mediaViewerBackdrop` on Web keep sent and received media inside the app.
- **Interactive Avatar Editor**: [AvatarEditorDialog.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/AvatarEditorDialog.kt) and Web HTML5 Canvas editor let users pan-crop, rotate (`-90°/+90°`), and adjust zoom, brightness, contrast, and saturation from Sign-up, Chats bar, Drawer, or Settings.
