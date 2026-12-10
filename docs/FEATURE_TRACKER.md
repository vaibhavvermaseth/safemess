# safeMess — Feature Roadmap & Progress Tracker

> **Motto:** *"Your Conversations belong to you."*
> **Current Live Release:** `v2.4.1` (`versionCode = 27`, branch `divyansh`)
> **Living Maintenance Rule:** Update this file—and regenerate the side-pane progress dashboard—whenever any feature is **Added**, **Fixed**, **Changed**, **Removed**, or queued in **To Add**.

---

## 1. To Add (Planned Product Roadmap)

### 1.1 Messaging & Intelligence
- [ ] **Real-time Language Translation** — Translate incoming/outgoing chat messages inline in real time while preserving E2EE decryption on device.
- [ ] **Schedule Messages** — Queue encrypted messages (`ciphertext` + `iv` + target timestamp) to be delivered automatically at a scheduled time.

### 1.2 Privacy Controls
- [ ] **App Lock + Biometric Auth** — Lock the Android/Web app behind fingerprint/face biometrics or device PIN before revealing chats.
- [ ] **Disappearing Messages** — Per-conversation ephemeral message timers (auto-delete both locally and on relay after expiry).
- [ ] **Online Status Privacy** — Toggle whether peers can see live online / last-seen presence (`online status`).

### 1.3 Student-Centric Suite
- [ ] **Study Groups** — Encrypted group chats organized by **subjects, branches, and colleges**.
- [ ] **Assignment & Exam Reminders in Chat** — Create shared assignment deadlines and exam countdown reminders directly inside group/1-on-1 chats.
- [ ] **Assign Tasks to Group Members** — Delegate tasks to specific study-group members with completion tracking.
- [ ] **Organised Notes Sharing** — Subject/topic-tagged encrypted note library inside chats instead of buried media attachments.
- [ ] **Campus Marketplace** — Peer-to-peer board where students can **buy or rent instruments** and academic gear from fellow students.

### 1.4 Data Saver & Media Quality Mode
- [ ] **Low Data / High Data Media Toggle**:
  - **Low Data Mode (Default):** Reduce image/file quality before encryption & send to save bandwidth and storage.
  - **High Data Mode:** Retain original full quality for images and documents when selected.

### 1.5 Convert Any Message Into…
- [ ] **A Reminder** — Turn any message into a time-based alert/notification.
- [ ] **A Task** — Convert any message into an actionable to-do item.
- [ ] **A Calendar Event** — Export/create a calendar event directly from a message's date/text.
- [ ] **A Pinned Note** — Save any message into a structured **Pinned Notes** board (expanding beyond single-thread pin banners).

### 1.6 Cross-Platform UI & Design Parity
- [ ] **Unified Android & Web UI Theme (WhatsApp Web-style Parity)** — Restyle the Web client (`frontend/`) to match the Android Material You / Sapphire (`#0B57D0`) & Obsidian Slate (`#0E1621`) theme, conversation layout, speech bubbles, delivery ticks, composer, and navigation sheets documented in [DESIGN.md](../DESIGN.md) for a seamless Android-to-Web experience.

### 1.7 Chat Selection, Media Viewer & Avatar Editor UX
- [ ] **Multi-Select Messages (1-Item Edit/Info -> 2+ Bulk Delete & Select All)** — Long-press/select multiple text messages and photos with **Select All**; when exactly **1** message is selected show **Edit** & **Info**, and as soon as **2+** are selected restrict actions to **Delete** (both deleting own sent messages and removing received messages locally) + **Select All**.
- [ ] **Smooth Selection & Send Animations** — Add fluid micro-animations when entering selection mode / toggling message selection and when sending new messages.
- [ ] **Built-In Photo & Video Viewer** — Full in-app media viewer for sent and received **photos and videos** (including video playback alongside zoomable image viewing).
- [ ] **Tap Avatar to Change + Crop, Rotate & Adjust Editor** — Tapping the profile picture lets users pick a new image and **crop, rotate, and adjust** it while initially setting or updating their avatar.

---

## 2. Added (Completed & Verified Capabilities)

| Version | Feature Added | Where |
| :--- | :--- | :--- |
| `v2.4.1` | Multi-layer **Local Caching & Efficiency Upgrades** (12 MiB LRU `ImageBitmapCache`, persistent Android `directory_cache`, IndexedDB v4 `users_cache`, cached ECDH peer crypto `peerCryptoCache`/`sharedKeyCache`, shared `OkHttpClient` pool, FastAPI `GZipMiddleware`, SQLite covering indexes & SHA-256 directory-sync digest skip) | [ImageBitmapCache.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/ImageBitmapCache.kt), [LocalCacheStore.kt](../android/app/src/main/kotlin/com/safemess/app/ui/LocalCacheStore.kt), [storage.js](../frontend/storage.js), [fallback_sync.py](../backend/fallback_sync.py), [db.py](../backend/db.py) |
| `v2.4.1` | Scheduled daily WAL-safe `chat.db` `.zip` backup (`SafeMess-Daily-DB-Backup`, logon + hourly check, 30-day retention, gitignored secret config) | [backup-instabox-db.ps1](../scripts/backup-instabox-db.ps1), [install-backup-task.ps1](../scripts/install-backup-task.ps1) |
| `v2.4.0`–`v2.4.1` | Play Store UGC **Block & Report User** controls (`blocked_users`, `user_reports`, mutual `_is_blocked` checks, Blocked users settings list) | [main.py](../backend/main.py), [MessengerComponents.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MessengerComponents.kt), [app.js](../frontend/app.js) |
| `v2.4.0`–`v2.4.1` | Live debounced `@username` availability checker across sign-up, Google registration, and profile handle edit | [AuthScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/AuthScreen.kt), [DrawerAndDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/DrawerAndDialogs.kt), [app.js](../frontend/app.js) |
| `v2.4.0` | **Argon2id** password hashing, sliding-window rate limits, progressive `auth_failures` lockouts, and `security_audit_logs` (90-day retention) | [security.py](../backend/security.py) |
| `v2.4.0` | Password change + backup key re-wrap, **Sign out of all devices** (`token_version`), and **In-App + Web Account Deletion** (`/delete-account`) | [main.py](../backend/main.py), [delete-account.html](../frontend/delete-account.html) |
| `v2.4.0` | Separate `play` (dedicated 4096-bit Play upload key, no `REQUEST_INSTALL_PACKAGES`) & `sideload` (OTA) R8-minified flavors | [build.gradle.kts](../android/app/build.gradle.kts) |
| `v2.4.0` | Always-on Cloudflare Worker `safemess-privacy` serving Privacy Policy (`/privacy`) & support contact (`divyanshlabs.support@gmail.com`) | [privacy.html](../frontend/privacy.html) |
| `v2.3.0`–`v2.3.2` | Google OAuth PKCE Sign-In/Sign-Up + auth-only Google link/unlink + `safemess://oauth/google` deep link via Custom Tab | [google_auth.py](../backend/google_auth.py), [SafeMessViewModel.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessViewModel.kt) |
| `v2.3.0` | Zero-knowledge **Supabase Realtime** fallback relay (`safemess-relay` v3 + ES256 `x-safemess-token`) & auto-drain recovery + 15s connection banner debounce | [fallback_sync.py](../backend/fallback_sync.py), [SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt) |

---

## 3. Fixed

| Version | Issue Fixed | Root Cause & Resolution |
| :--- | :--- | :--- |
| `v2.4.1` | Android Lint & compiler deprecation cleanup + CI automation | Fixed `ModifierParameter`, `ObsoleteSdkInt`, `UseKtx`, `UnusedAttribute` (Lint warnings `31 -> 16`), migrated `LocalClipboardManager` -> `LocalClipboard`, added `.github/workflows/ci.yml` |
| `v2.4.1` | OTA rollout not triggering on phones on `v2.4.0` (`26`) | Bumped `versionCode` to `27` (`v2.4.1`) in Gradle + uploaded fresh APK & `version.json` to `instabox.sh` |
| `v2.4.0`–`v2.4.1` | SQLite write contention / `database is locked` risk | Enabled `PRAGMA journal_mode = WAL` (before `init_db()` transactions), `timeout=15.0`, and `PRAGMA busy_timeout = 10000` |
| `v2.4.0`–`v2.4.1` | WebSocket malformed frame IDs, flooding, & dangling sockets after revoke | Added `_safe_int`, per-socket WS rate limiters, and `ConnectionManager.disconnect_all_for_user()` on `logout-all`/password change/deletion |
| `v2.4.0`–`v2.4.1` | Android Bitmap `OutOfMemoryError` & native heap leaks | Added `decodeSampledBitmap` (`inJustDecodeBounds` + power-of-2 `inSampleSize` + `.recycle()`), `RGB_565` bounded avatars, `googlePollJob` cleanup in `onCleared()` |
| `v2.4.0`–`v2.4.1` | Foreground notification service WS thrashing & Web timer leaks | Deduped `SafeMessNotificationService` reconnects via `activeConnectionKey`, reset `sharedSecrets` per user, cleared all Web timers in `logout()`/`stopSupabaseFallback()` |
| `v2.4.0` | `/api/users/{username}/public-key` IDOR & unescaped Web DOM templates | Enforced Bearer + mutual contact checks (`403`), replaced `.innerHTML` with safe DOM text nodes + attachment MIME allowlists |
| `v2.3.3` | `StandaloneCoroutine was cancelled` on Google OAuth redirect | Replaced job cancellation inside own coroutine with `CompletableDeferred` wakeup + non-self-cancelling poll cleanup |
| `v2.3.1` | Send stuck on "reconnecting" & blocking error banners | Added multi-socket WS tracking, `/api/messages/send` HTTP fallback, and swipe/`✕` dismissible Snackbars |

---

## 4. Changed

- **Hosting & Domain (`v2.3.0`):** Moved primary backend to `instabox.sh` behind Cloudflare Named Tunnel `https://safemess.d1vy.in` (replacing legacy Tailscale / quick tunnels).
- **User Identity Format (`v2.4.0`):** Replaced `slug-4digits` UIDs with normalized Instagram/Telegram/Discord-style `@username` handles (`3–30` chars, `[a-z0-9._]`).
- **On-Device & Build Security (`v2.4.0`):** Upgraded Android storage to `AndroidKeyStore` AES-256-GCM `SecurePrefs`, moved signing secrets out of Gradle to gitignored `keystore.properties`, and transparently rehashed legacy `PBKDF2` passwords to `Argon2id` on login.
- **Modular Code Architecture (`v2.4.1`):** Split `backend/main.py` into `config.py`, `db.py`, `schemas.py`, `ws_manager.py`, `routers/` (`auth`, `contacts`, `messages`, `public`), and `backend/tests/`; split `frontend/app.js` into ES modules (`utils.js`, `storage.js`, `crypto.js`, `app.js`); extracted `LocalCacheStore.kt`, `MediaAttachmentHelper.kt`, and `ChatBubbleComponents.kt` in Android; synced `PRODUCT.md` and `DESIGN.md` with `@username` handles, `SecurePrefs`, Block/Report, and *"Your Conversations belong to you."*.
- **Auth Screen Settings (`v2.4.0`–`v2.4.1`):** Collapsed self-hosted server URL configuration under an **Advanced** toggle on Android Auth screen.

---

## 5. Removed

- **Unused Android Template Files & Navigation3 Deps (`v2.4.1`):** Removed leftover scaffold files (`Navigation.kt`, `NavigationKeys.kt`, `DataRepository.kt`, `MainScreen.kt`, `MainScreenViewModel.kt`, and their template tests) plus unused `androidx.navigation3` dependencies.
- **Temporary Transport Telemetry (`v2.4.0`):** Removed `Instabox`/`Supabase` transport badges, diagnostics cards, and `TransportInfoBottomSheet`.
- **Client Debug Ingestion (`v2.4.0`):** Removed `POST /api/logs` endpoint and `client_logs` crash-trace uploader (kept loopback-only `security_audit_logs` in `dev-admin`).
- **Play-Restricted Permissions & Exposed Production Docs (`v2.4.0`):** Stripped `REQUEST_INSTALL_PACKAGES` from the `play` flavor and disabled Swagger `/docs` & OpenAPI (`SAFEMESS_DISABLE_DOCS=1`).
- **Hardcoded Keystore Credentials (`v2.4.0`):** Removed embedded keystore passwords from `build.gradle.kts`.
