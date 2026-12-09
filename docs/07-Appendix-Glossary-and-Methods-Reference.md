# Appendix: Technology Stack, API & Methods Reference

## A.1 Complete Technology Stack

| Area | Technologies Used |
| :--- | :--- |
| **Backend Server** | Python 3.14, FastAPI, Uvicorn (ASGI + WebSockets), Pydantic, SQLite 3 |
| **Authentication & Security** | PBKDF2-HMAC-SHA256 (120k iter server passwords, 100k iter client key wrap), `hmac.compare_digest`, `secrets.token_urlsafe(32)` |
| **End-to-End Encryption** | ECDH (`P-256` / `secp256r1`, X.509 SPKI + PKCS#8), AES-256-GCM (12-byte random IV, 128-bit auth tag), SHA-256 fingerprints |
| **Web Client** | Vanilla HTML5, CSS3 (Claymorphism + CSS variables), ES6+ JavaScript, Web Crypto API (`window.crypto.subtle`), IndexedDB v2, HTML5 Canvas |
| **Android App** | Kotlin, Jetpack Compose (Material 3), Android Gradle Plugin 9.0.1, compileSdk/targetSdk 36, minSdk 26, OkHttp, Coroutines/StateFlow, JCA (`KeyAgreement`, `Cipher`, `SecretKeyFactory`), Foreground Service, `FileProvider`, `MediaStore` |
| **Admin & Operations** | `dev-admin` (FastAPI on `127.0.0.1:8001`), Cloudflare Named Tunnel (`https://safemess.d1vy.in`), Supabase Edge Function `safemess-relay` + Realtime fallback, `systemd` services, Bash launchers |

---

## A.2 Backend REST & WebSocket Reference ([backend/main.py](../backend/main.py))

| Endpoint | Auth | Purpose |
| :--- | :--- | :--- |
| `GET /api/health` | Public | Returns `{status: "ok", db_bytes}`. |
| `POST /api/register` | Public | Registers unique username (case-insensitive), password hash, public key, and optional encrypted private-key backup; returns Bearer `token`. |
| `POST /api/login` | Public | Verifies password, returns `token`, `public_key`, encrypted backup fields, and `avatar`. |
| `GET /api/auth/me` | Bearer | Validates saved token on app startup without re-typing password. |
| `POST /api/logout` | Bearer | Deletes current token from `sessions`. |
| `POST /api/keys/backup` | Bearer | Uploads or updates PBKDF2+AES-GCM wrapped private key backup. |
| `PUT /api/profile/avatar` | Bearer | Updates profile picture Data URL. |
| `POST /api/profile/change-password` | Bearer | Verifies old password, updates password hash and re-wrapped private key. |
| `GET /api/users/search?q=` | Bearer | Searches other users (`max 25`) + real-time `online` presence flag. |
| `GET /api/users/{username}/public-key` | Public | Returns user's SPKI `public_key`, `avatar`, and creation timestamp. |
| `GET /api/messages/{u1}/{u2}` | Bearer | Returns ordered encrypted history (`id`, `sender`, `recipient`, `ciphertext`, `iv`, `edited`, `is_media`, `timestamp`). |
| `POST /api/messages/{id}/ack-delivered` | Bearer | Deletes an `is_media = 1` row once downloaded by its `recipient` + vacuums free pages. |
| `PUT /api/messages/{id}` | Bearer | Edits own message ciphertext/IV (`edited = 1`) and pushes `message_edited` over WS. |
| `DELETE /api/messages/{id}` | Bearer | Deletes own message and pushes `message_deleted` over WS. |
| `POST /api/logs` | Required | Stores client diagnostic logs for the authenticated user. Read logs from the local admin dashboard. |
| `GET /api/app/version` | Public | Reads Android `version_code` & `version_name` for OTA updates. |
| `GET /api/app/download` | Public | Streams signed release APK (`safeMess-update.apk`). |
| `WS /ws/{username}?token=` | Query Token | Real-time bidirectional channel (`ping`/`pong`, `delivered_ack`, outbound `message`, sender `ack`, `message_edited`, `message_deleted`). |

---

## A.3 Dev Admin Local APIs ([dev-admin/main.py](../dev-admin/main.py))

| Endpoint | Purpose |
| :--- | :--- |
| `GET /api/dev/overview` | DB size vs 5 GB/10 GB caps, laptop disk stats, text vs queued media bytes, reclaimable freelist pages, per-user storage/sessions/messages, Android build & runtime versions, log counts. |
| `GET /api/dev/logs?limit=&level=` | Filtered client logs (`all`, `error`, `warn`, `info`). |
| `DELETE /api/dev/logs` | Clears `client_logs`. |
| `DELETE /api/dev/users/{username}` | Deletes a user, their sessions, and optionally all their messages. |
| `POST /api/dev/vacuum` | Runs `VACUUM` on `chat.db` and reports reclaimed bytes. |
| `DELETE /api/dev/media-queue` | Purges all pending `is_media = 1` rows from `messages`. |

---

## A.4 Core Methods Cheat-Sheet

- **Backend ([backend/main.py](../backend/main.py))**:
  - `hash_password`, `verify_password`, `create_session`, `require_auth_user`
  - `init_db`, `enforce_storage_limits`, `ConnectionManager.connect` / `send_personal_json`
- **Web Client ([frontend/app.js](../frontend/app.js))**:
  - Crypto: `generateAndStoreKeyPair`, `deriveWrappingKey`, `wrapPrivateKey`, `unwrapKeyPairFromBackup`, `deriveSharedAesKey`, `encryptPlaintext`, `decryptCiphertext`, `computeFingerprint`
  - Storage & Sync: `openKeyDb`, `saveCachedMedia`, `loadCachedMediaForPair`, `ackMediaDelivered`, `handleAttachmentSelected`
- **Android App**:
  - Crypto ([E2eeCryptoManager.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/E2eeCryptoManager.kt)): `ensureUserKeyPair`, `computeFingerprint`, `deriveSharedAesKey`, `encrypt`, `decrypt`, `wrapPrivateKey`, `unwrapAndStoreIdentity`
  - Network ([SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt)): `authenticate`, `getMessages`, `ackMediaDelivered`, `downloadApkToFile`, `connectWebSocket`
  - UI Logic ([SafeMessViewModel.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessViewModel.kt)): `authenticate`, `openConversation`, `sendMessage`, `sendAttachment`, `saveBubbleToMediaCache`, `mergeServerAndCachedMessages`, `ackMediaViaWsOrHttp`, `checkForUpdates`, `downloadAndInstallUpdate`
  - Background Service ([SafeMessNotificationService.kt](../android/app/src/main/kotlin/com/safemess/app/service/SafeMessNotificationService.kt)): `onStartCommand`, `connectBackgroundWs`, `handleIncomingMessage`, `showMessageNotification`

---

## A.5 Major Real-World Engineering Problems Solved Along the Way

1. **Background Notification Kill (Android `v1.2.1`)**: Android stopped WebSockets when the UI was closed → solved by adding `SafeMessNotificationService` (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`, `START_STICKY`).
2. **Duplicate Keyboard & Bar Insets (Android `v1.2.2`–`v1.2.5`)**: Placing `android:windowSoftInputMode` on `<application>` was ignored (causing `adjustPan`), and edge-to-edge `Scaffold` needed `WindowInsets.systemBars.union(WindowInsets.ime)` → solved by putting `adjustResize` on `<activity>` and uniting `systemBars` with `ime`.
3. **SSD Exhaustion from Media (`v1.2.4`)**: Large photos/PDFs would fill `chat.db` → solved with `is_media = 1`, `delivered_ack` auto-deletion, client-side caches (`IndexedDB` + `filesDir/media_cache/`), 14-day expiry, and 5 GB / 10 GB caps (`enforce_storage_limits`).
4. **In-App OTA Appearing Stuck (`v1.2.8`)**: 30s timeout and missing `Install unknown apps` permission check on Android 16 stalled updates → solved with 180s download timeout, `%` progress display, and checking `canRequestPackageInstalls()`.
5. **Permanent Domain & Fallback Continuity (`v1.2.6`–`v2.3.0`)**: Replaced ephemeral `trycloudflare.com` and legacy Tailscale Funnel URLs with permanent Cloudflare Named Tunnel (`https://safemess.d1vy.in`), added 15s connection-banner debounce, fixed Google OAuth signup vs authenticated linking, and added zero-knowledge Supabase Realtime fallback during `instabox.sh` idle suspension.
