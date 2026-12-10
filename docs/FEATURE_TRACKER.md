# safeMess — Feature Roadmap & Progress Tracker

> **Motto:** *"Your Conversations belong to you."*
> **Current Live Release:** `v2.8.2` (`versionCode = 34`, branch `divyansh`)
> **Living Maintenance Rule:** Update this file—and regenerate the side-pane progress dashboard—whenever any feature is **Added**, **Fixed**, **Changed**, **Removed**, or queued in **To Add**.

---

## 1. To Add (Planned Product Roadmap)

### 1.1 Messaging & Intelligence
- [ ] **Real-time Language Translation** — Translate incoming/outgoing chat messages inline in real time using **zero-knowledge on-device/local models only** (zero plaintext leaves device; removed prior `v2.7.0` ML Kit/Web Translator implementation due to runtime errors and queued for clean re-architecture).

### 1.2 Student-Centric Suite
- [ ] **Assignment & Exam Reminders in Chat** — Create shared assignment deadlines and exam countdown reminders directly inside group/1-on-1 chats.
- [ ] **Assign Tasks to Group Members** — Delegate tasks to specific study-group members with completion tracking.
- [ ] **Organised Notes Sharing** — Subject/topic-tagged encrypted note library inside chats instead of buried media attachments.
- [ ] **Campus Marketplace** — Peer-to-peer board where students can **buy or rent instruments** and academic gear from fellow students.

### 1.3 Data Saver & Media Quality Mode
- [ ] **Low Data / High Data Media Toggle**:
  - **Low Data Mode (Default):** Reduce image/file quality before encryption & send to save bandwidth and storage.
  - **High Data Mode:** Retain original full quality for images and documents when selected.

### 1.4 Convert Any Message Into…
- [ ] **A Reminder** — Turn any message into a time-based alert/notification.
- [ ] **A Task** — Convert any message into an actionable to-do item.
- [ ] **A Calendar Event** — Export/create a calendar event directly from a message's date/text.
- [ ] **A Pinned Note** — Save any message into a structured **Pinned Notes** board (expanding beyond single-thread pin banners).

---

## 2. Added (Completed & Verified Capabilities)

| Version | Feature Added | Where |
| :--- | :--- | :--- |
| `v2.8.1` | **Group Invites (Accept/Decline), Editable Group Profile Pic, IG-Style Member Search, Dedicated Gear Settings Page & Selectable Chats (Pin / Add to Group / Secret-Code Hide / Delete):** Added pending `group_members.status` invite workflow (`POST /api/groups/{id}/invites/respond` + WS `group_invite` notifications), editable `avatar_data` group profile photo, recent-chat recommendations + live `@username` autocomplete, dedicated `SettingsScreen` opened from Gear `⚙`, and chat multi-select actions (Pin on top, Add to Group, Hide behind numeric search code, Delete) | [groups.py](../backend/routers/groups.py), [SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt), [SettingsScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/SettingsScreen.kt), [ChatsScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatsScreen.kt), [GroupDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/GroupDialogs.kt), [app.js](../frontend/app.js) |
| `v2.8.0` | **Nested Discord-Style Tree Groups, Group Banners (`1200×400`), Role Permissions & Moderator Audit Logs:** Added recursive `parent_group_id` tree groups (e.g., `Home > Relations / Cousins / Friends`, `Hostel > Roommates`, `GL Bajaj > Classmates / Official / DE Project / Hobby Projects`), `1200×400` group banner headers, `owner`/`admin`/`member` roles with ECDH-wrapped AES-256-GCM group keys, `post_permission` (`everyone` vs `admins_only`), `slowmode_seconds`, member mute/kick/promote/demote, moderator message deletion, and owner/admin `group_audit_logs` monitoring who sent/deleted messages | [db.py](../backend/db.py), [schemas.py](../backend/schemas.py), [groups.py](../backend/routers/groups.py), [crypto.js](../frontend/crypto.js), [app.js](../frontend/app.js), [E2eeCryptoManager.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/E2eeCryptoManager.kt), [GroupDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/GroupDialogs.kt), [ChatsScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatsScreen.kt), [ChatScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatScreen.kt) |
| `v2.7.1` | **Image Deletion Fix (`404` Media Purge):** Fixed `SafeMessApi.deleteMessage` & Web `deleteSelectedMessages` treating `404` on already-delivered/purged media rows (`is_media = 1`) cleanly as deleted, persisting `hidden_messages` + clearing `media_cache` | [SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt), [SafeMessViewModel.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessViewModel.kt), [app.js](../frontend/app.js) |
| `v2.7.0` | **Schedule Messages & Local Timezone Display (`UTC -> User Location / IST`):** Added `scheduled_messages` + 5s FastAPI dispatch loop + `POST/GET/DELETE /api/messages/schedule*` + local-time picker, and converted all message/date/info timestamps from UTC to device/browser local timezone (IST) | [db.py](../backend/db.py), [messages.py](../backend/routers/messages.py), [main.py](../backend/main.py), [utils.js](../frontend/utils.js), [app.js](../frontend/app.js), [MessengerComponents.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MessengerComponents.kt), [ChatScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatScreen.kt) |
| `v2.6.0` | **Privacy Controls:** **App Lock + Biometric Auth** (salted SHA-256 PIN + Android `BiometricPrompt` / WebAuthn platform passkey), **Disappearing Messages** (`Off`/`1m`/`1h`/`24h`/`7d` per-thread timer with server `expires_at` purge & 10s client expiry sweep), and **Online Status Privacy** (`GET/PUT /api/profile/privacy`, server-enforced `show_online_status`) | [db.py](../backend/db.py), [auth.py](../backend/routers/auth.py), [messages.py](../backend/routers/messages.py), [app.js](../frontend/app.js), [AppLockHelper.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/AppLockHelper.kt), [DrawerAndDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/DrawerAndDialogs.kt) |
| `v2.4.1` | **Unified Web & Android Theme Parity (Sapphire `#0B57D0` / Obsidian Slate `#0E1621`)** + **Multi-Select Messages (1 -> Edit/Info/Delete, 2+ -> Delete & Select All, removing received messages locally)**, **Smooth Selection & Send Animations**, **In-App Photo & Video Viewer**, and **Clickable Profile Picture Crop/Rotate/Adjust Editor** (auth signup + settings/drawer/chats) | [style.css](../frontend/style.css), [app.js](../frontend/app.js), [ChatScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatScreen.kt), [MediaViewerDialog.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MediaViewerDialog.kt), [AvatarEditorDialog.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/AvatarEditorDialog.kt) |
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
| `v2.8.2` | Hidden chats not showing on PIN search & unified single PIN | `updateSearchQuery` / `searchUsers` overwrote contacts with empty server search results when typing the secret PIN. Added `fullContactsCache` / `fullUsersSnapshot`, skipped server search on PIN match, unified into a single WhatsApp-style PIN for all hidden chats, and pinned `🔒 Hidden Chats` at the very top above Groups |
| `v2.8.1` | `"No value for recipient"` crash when opening/deleting groups | `SafeMessApi.parseWireMessage` required `"recipient"`, which `_serialize_group_message` omitted (`group_id` only). Updated `parseWireMessage` to `optString("recipient", "")`, added `"recipient": f"group:{group_id}"` on backend, and added direct group delete action in `ChatsScreen` |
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
