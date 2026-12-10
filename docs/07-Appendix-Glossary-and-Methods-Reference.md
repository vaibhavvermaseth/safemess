# Appendix: Technology Stack, API & Methods Reference

## A.1 Complete Technology Stack

| Area | Technologies Used |
| :--- | :--- |
| **Backend Server** | Python 3.12/3.13, FastAPI (`GZipMiddleware`), Uvicorn (ASGI + WebSockets), Pydantic, SQLite 3 (WAL + covering indexes) |
| **Authentication & Security** | Argon2id (`time_cost=3`, `memory_cost=65536`, `parallelism=2`) + legacy PBKDF2 rehash, `100k` PBKDF2 client key wrap, sliding-window rate limits, progressive lockouts, `sha256:` hashed 14-day sessions, `token_version` revocation, ES256 fallback tokens, CSP/HSTS/CORS |
| **End-to-End Encryption** | ECDH (`P-256` / `secp256r1`, X.509 SPKI + PKCS#8), AES-256-GCM (12-byte random IV, 128-bit auth tag), SHA-256 fingerprints, session-cached ECDH keys (`sharedKeyCache` / `peerCryptoCache`), AndroidKeyStore `SecurePrefs` |
| **Web Client** | Vanilla HTML5, CSS3 (Unified Material You Sapphire `#0B57D0` & Obsidian Slate `#0E1621`), ES6+ ES Modules (`app.js`, `crypto.js`, `storage.js`, `utils.js`), Web Crypto API (`window.crypto.subtle`), IndexedDB v5 (`keypairs`, `media_cache`, `users_cache`, `hidden_messages`), HTML5 Canvas (compression + avatar crop/rotate/adjust editor), video/photo gallery viewer, self-service `/privacy` & `/delete-account` |
| **Android App** | Kotlin, Jetpack Compose (Material 3), AGP `9.0.1`, `compileSdk`/`targetSdk = 36`, `minSdk = 26`, R8 shrinking/obfuscation, `play`/`sideload` flavors, OkHttp (shared `ConnectionPool` for `healthClient`), Coroutines/StateFlow, `SecurePrefs`, `LocalCacheStore` (`chat_cache`, `media_cache`, `directory_cache`, `hidden_messages`), 12 MiB `ImageBitmapCache`, `MediaViewerDialog`, `AvatarEditorDialog`, Foreground Service, `FileProvider`, `MediaStore` |
| **Admin & Operations** | `dev-admin` (FastAPI on `127.0.0.1:8001`), Cloudflare Named Tunnel (`https://safemess.d1vy.in`), Cloudflare Worker (`safemess-privacy`), Supabase Edge Function `safemess-relay` v3 + Realtime fallback, `systemd` hardening, Bash launchers |

---

## A.2 Backend REST & WebSocket Reference ([backend/main.py](../backend/main.py))

| Endpoint | Auth | Purpose |
| :--- | :--- | :--- |
| `GET /api/health` | Public | Returns `{status: "ok", db_bytes}`. |
| `GET /api/users/check-username?username=` | Public | Checks Instagram-style `@username` syntax, reserved-word blocklist, and availability. |
| `POST /api/register` | Public | Registers `@username` handle, Argon2id password hash, SPKI public key, and optional encrypted backup; returns Bearer `token` + fallback config. |
| `POST /api/login` | Public | Enforces rate limits/lockouts, verifies password (auto-upgrading legacy PBKDF2 to Argon2id), returns `token`, `handle`, `display_name`, keys, and `fallback`. |
| `GET /api/auth/me` | Bearer | Validates session TTL & `token_version` on startup without re-typing password. |
| `POST /api/logout` | Bearer | Deletes current hashed token from `sessions`. |
| `POST /api/auth/logout-all` | Bearer | Increments `token_version` (invalidating primary + fallback sessions across all devices). |
| `POST /api/keys/backup` | Bearer | Uploads or updates PBKDF2+AES-GCM wrapped private key backup. |
| `PUT /api/profile/avatar` | Bearer | Updates verified JPEG/PNG/WebP Data URL (<= 200 KB). |
| `PUT /api/profile/handle` | Bearer | Updates user's `@username` handle and optional Display Name. |
| `GET/PUT /api/profile/privacy` | Bearer | Reads or updates `show_online_status` visibility preference. |
| `POST /api/profile/change-password` | Bearer | Verifies old password, updates Argon2id hash, rotates `token_version`, re-wraps backup, and returns fresh `token`. |
| `POST /api/profile/delete-account` | Bearer | Password-verified immediate permanent deletion of account, contacts, messages, sessions, Google link, and relay directory entry. |
| `POST /api/contacts/add` | Bearer | Adds mutual contact by `@username` handle (rejected `403` if blocked). |
| `GET /api/contacts/blocked` | Bearer | Lists `@username` accounts blocked by the current user. |
| `POST /api/contacts/block` | Bearer | Blocks a user, removing contact ties and blocking search/keys/messages/WS typing. |
| `DELETE /api/contacts/block/{username}` | Bearer | Unblocks a previously blocked user. |
| `POST /api/contacts/report` | Bearer | Submits an abuse/UGC report (`spam`, `harassment`, `impersonation`, `other`) with optional `also_block`. |
| `GET /api/users/search?q=` | Bearer | Searches contacts and users by `@username` / display name (`max 25`) + online flag. |
| `GET /api/users/{username}/public-key` | Bearer + Contact | Returns peer's SPKI `public_key`, `handle`, `display_name`, `avatar` (403 unless mutual contact or message participant). |
| `POST /api/messages/send` | Bearer + Contact | HTTP fallback message send endpoint mirroring WS validation & IDOR checks. |
| `POST /api/messages/schedule`, `GET /api/messages/scheduled`, `DELETE /api/messages/scheduled/{id}` | Bearer + Contact | Schedule an E2EE message for future UTC delivery, list pending scheduled messages, or cancel a pending item. |
| `GET /api/messages/{u1}/{u2}` | Bearer | Returns ordered encrypted history (`id`, `sender`, `recipient`, `ciphertext`, `iv`, `edited`, `is_media`, `delivered_at`, `seen_at`, `reactions`, `pinned`, `reply_to_id`, `timestamp`). |
| `POST /api/messages/{id}/ack-delivered` | Bearer | Deletes an `is_media = 1` row once downloaded by its `recipient` + vacuums free pages. |
| `PUT /api/messages/{id}` | Bearer | Edits own message ciphertext/IV (`edited = 1`) and pushes `message_edited` over WS. |
| `DELETE /api/messages/{id}` | Bearer | Deletes own message and pushes `message_deleted` over WS. |
| `GET/POST /api/groups`, `GET/PATCH/DELETE /api/groups/{id}` | Bearer + Member | Lists expandable nested tree groups (`parent_group_id`), creates groups/subgroups with wrapped AES-256-GCM keys, updates `1200×400` banners/`post_permission`/`slowmode_seconds`, or cascades deletion (`owner` only). |
| `POST /api/groups/{id}/members`, `PUT .../role`, `POST .../mute`, `DELETE .../members/{u}` | Bearer + Admin/Owner | Adds members with ECDH-wrapped group keys, promotes/demotes `admin`/`member`, applies mute timers, or kicks/leaves. |
| `GET/POST /api/groups/{id}/messages`, `PUT/DELETE .../messages/{msg_id}`, `.../pin`, `.../react`, `GET /api/groups/{id}/audit-logs` | Bearer + Member/Admin | Sends/reads/pins/reacts to encrypted group messages, allows moderator deletion of others' messages (`owner`/`admin`), and exposes monitoring audit logs (`who sent` / `who deleted`). |
| `GET /privacy` & `GET /delete-account` | Public | Serves Play Store Privacy Policy (`divyanshlabs.support@gmail.com`) and Account Deletion web portal. |
| `GET /api/app/version` | Public | Reads Android `version_code` & `version_name` for `sideload` OTA updates. |
| `GET /api/app/download` | Public | Streams signed `sideload` release APK (`safeMess-update.apk`). |
| `WS /ws/{username}?token=` | Query Token | Real-time bidirectional channel (`ping`/`pong`, `delivered_ack`, `seen_ack`, `typing`, outbound `message`, sender `ack`, `message_edited`, `message_deleted`). |

---

## A.3 Dev Admin Local APIs ([dev-admin/main.py](../dev-admin/main.py))

| Endpoint | Purpose |
| :--- | :--- |
| `GET /api/dev/overview` | DB size vs 5 GB/10 GB caps, laptop disk stats, text vs queued media bytes, reclaimable freelist pages, per-user storage/sessions/messages, Android build & runtime versions, log counts. |
| `GET /api/dev/logs?limit=&level=` | Filtered server-side `security_audit_logs` (`all`, `error`, `warn`, `info`). |
| `DELETE /api/dev/logs` | Clears `security_audit_logs`. |
| `DELETE /api/dev/users/{username}` | Deletes a user, their sessions, and optionally all their messages. |
| `POST /api/dev/vacuum` | Runs `VACUUM` on `chat.db` and reports reclaimed bytes. |
| `DELETE /api/dev/media-queue` | Purges all pending `is_media = 1` rows from `messages`. |

---

## A.4 Core Methods Cheat-Sheet

- **Backend ([backend/main.py](../backend/main.py), [db.py](../backend/db.py), [routers/](../backend/routers/), [security.py](../backend/security.py), [fallback_sync.py](../backend/fallback_sync.py))**:
  - `hash_password`, `verify_password_and_needs_rehash`, `validate_handle`, `rate_limiter.check`, `check_account_lockout`, `record_audit_event`, `create_session`, `require_auth_user`, `init_db`, `enforce_storage_limits`, `sync_directory_to_supabase_sync`, `ConnectionManager.connect` / `send_personal_json`
- **Web Client ([frontend/app.js](../frontend/app.js), [crypto.js](../frontend/crypto.js), [storage.js](../frontend/storage.js), [utils.js](../frontend/utils.js))**:
  - Crypto: `generateAndStoreKeyPair`, `deriveWrappingKey`, `wrapPrivateKey`, `unwrapKeyPairFromBackup`, `deriveSharedAesKey`, `getOrDerivePeerCrypto`, `encryptPlaintext`, `decryptCiphertext`, `computeFingerprint`
  - Storage & Safety: `openKeyDb`, `deleteStoredKeyPair`, `saveCachedMedia`, `loadCachedMediaForPair`, `saveUsersCache`, `loadUsersCache`, `ackMediaDelivered`, `handleAttachmentSelected`, `safeImageDataUrl`, `safeAttachmentDataUrl`, `safeDownloadName`
- **Android App**:
  - Crypto ([SecurePrefs.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/SecurePrefs.kt), [E2eeCryptoManager.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/E2eeCryptoManager.kt)): `ensureUserKeyPair`, `deleteUserKeyPair`, `computeFingerprint`, `deriveSharedAesKey`, `encrypt`, `decrypt`, `wrapPrivateKey`, `unwrapAndStoreIdentity`
  - Network ([SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt)): `authenticate`, `getPeerProfile`, `addContactByHandle`, `updateHandleProfile`, `deleteAccount`, `logoutAllSessions`, `getMessages`, `ackMediaDelivered`, `downloadApkToFile`, `connectWebSocket`
  - UI Logic & Caching ([SafeMessViewModel.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessViewModel.kt), [LocalCacheStore.kt](../android/app/src/main/kotlin/com/safemess/app/ui/LocalCacheStore.kt), [ImageBitmapCache.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/ImageBitmapCache.kt)): `authenticate`, `addContactByHandle`, `openConversation`, `derivePeerCryptoCached`, `sendMessage`, `sendAttachment`, `deleteAccount`, `logoutAllSessions`, `saveUsersAndPreviews`, `loadUsersAndPreviews`, `clearDirectoryCache`, `saveBubbleToMediaCache`, `mergeServerAndCachedMessages`, `ackMediaViaWsOrHttp`, `ImageBitmapCache.decodeAvatar` / `decodeMessageImage`, `checkForUpdates`, `downloadAndInstallUpdate`
  - Background Service ([SafeMessNotificationService.kt](../android/app/src/main/kotlin/com/safemess/app/service/SafeMessNotificationService.kt)): `onStartCommand`, `connectBackgroundWs`, `handleIncomingMessage`, `showMessageNotification`

---

## A.5 Major Real-World Engineering Problems Solved Along the Way

1. **Background Notification Kill (Android `v1.2.1`)**: Android stopped WebSockets when the UI was closed → solved by adding `SafeMessNotificationService` (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`, `START_STICKY`).
2. **Duplicate Keyboard & Bar Insets (Android `v1.2.2`–`v1.2.5`)**: Placing `android:windowSoftInputMode` on `<application>` was ignored (causing `adjustPan`), and edge-to-edge `Scaffold` needed `WindowInsets.systemBars.union(WindowInsets.ime)` → solved by putting `adjustResize` on `<activity>` and uniting `systemBars` with `ime`.
3. **SSD Exhaustion from Media (`v1.2.4`)**: Large photos/PDFs would fill `chat.db` → solved with `is_media = 1`, `delivered_ack` auto-deletion, client-side caches (`IndexedDB` + `filesDir/media_cache/`), 14-day expiry, and 5 GB / 10 GB caps (`enforce_storage_limits`).
4. **In-App OTA Appearing Stuck (`v1.2.8`)**: 30s timeout and missing `Install unknown apps` permission check on Android 16 stalled updates → solved with 180s download timeout, `%` progress display, and checking `canRequestPackageInstalls()`.
5. **Permanent Domain & Fallback Continuity (`v1.2.6`–`v2.3.3`)**: Replaced ephemeral `trycloudflare.com` and legacy Tailscale Funnel URLs with permanent Cloudflare Named Tunnel (`https://safemess.d1vy.in`), added 15s connection-banner debounce, fixed Google OAuth signup vs authenticated linking, fixed `StandaloneCoroutine` OAuth cancellation via `CompletableDeferred`, and added zero-knowledge Supabase Realtime fallback during `instabox.sh` idle suspension.
6. **Play Store Security Hardening, `@username` Handles & Compliance (`v2.4.0`)**: Upgraded password hashing to Argon2id, added brute-force lockouts & rate limiting, fixed `/public-key` IDOR, enabled 14-day expiring + `token_version`-revocable sessions, replaced `slug-4digits` UIDs with `@username` handles, added AndroidKeyStore `SecurePrefs`, R8 obfuscation (`play`/`sideload` flavors with a fresh 4096-bit Play upload keystore), self-service in-app/web Account Deletion (`/delete-account`), always-on Cloudflare Worker `/privacy`, Block & Report user controls, SQLite WAL + busy-timeout concurrency hardening, and Web/Android timer & Bitmap memory-leak fixes.
7. **Modularization, Daily Backups, Lint/CI & Multi-Layer Local Caching (`v2.4.1`)**: Split backend/frontend/Android monoliths into clean modules (`routers/`, ES modules, UI helper components), removed dead template code, resolved Android Lint deprecation/attribute warnings (`31 -> 16`), added `.github/workflows/ci.yml` + daily WAL-safe `.zip` PC backups, and eliminated cold-start/scroll/sync overhead via Android `ImageBitmapCache` (12 MiB LRU) + persistent `directory_cache`, Web IndexedDB v4 `users_cache`, session ECDH caching (`peerCryptoCache` / `sharedKeyCache`), shared `OkHttpClient` pool, FastAPI `GZipMiddleware`, SQLite covering indexes, and SHA-256 directory-sync digest skipping.
8. **Unified Web/Android Design Parity, Multi-Select UX, Media Viewer & Avatar Editor (`v2.4.1`)**: Restyled `frontend/` to match Android's Material You Sapphire/Obsidian Slate palette, circular avatars, grouped speech bubbles, and pill composer; added multi-select messages (1 item -> Info/Edit/Delete, 2+ -> Delete & Select All, with persistent local `hidden_messages` removal for received items) + selection/send animations; built in-app photo & video viewers (`MediaViewerDialog` + Web lightbox) with video attachment support; and wired clickable profile avatars on sign-up, header, drawer & settings to interactive crop, `-90°/+90°` rotate, and brightness/contrast/saturation editors (`AvatarEditorDialog` + HTML5 Canvas editor).
9. **Privacy Controls (`v2.6.0`)**: Added **App Lock + Biometric Auth** (`AppLockHelper` salted SHA-256 PIN + Android `BiometricPrompt` / WebAuthn platform passkeys, auto-locking on background/restore while suppressing false locks on pickers/OAuth), **Disappearing Messages** (`Off`/`1m`/`1h`/`24h`/`7d` per-thread timer with SQLite `expires_at` purge + 10s client expiry sweep), and **Online Status Privacy** (`show_online_status` enforced server-side across contact/search/profile endpoints).
10. **Schedule Messages, Local Timezone & Media Deletion Fix (`v2.7.0`–`v2.7.1`)**: Added E2EE **Schedule Messages** (`scheduled_messages` + 5s FastAPI dispatcher + local-time pickers), **UTC -> Local Timezone (IST)** conversion across message bubbles, date dividers, previews, and Message Info, and fixed `404` errors when deleting delivered images (`is_media = 1` rows already purged on server after `delivered_ack`); removed the error-prone ML Kit/Web translation feature (`v2.7.1`).
