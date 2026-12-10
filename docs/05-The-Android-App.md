# Chapter 5: The Native Android App (Kotlin & Jetpack Compose)

The Android app lives under [android/](../android/) and targets **compileSdk / targetSdk 36** (`minSdk = 26`, Kotlin + Jetpack Compose Material 3, Android Gradle Plugin `9.0.1`), with **R8 shrinking & obfuscation** enabled and two distribution flavors (`play` and `sideload`).

---

## 5.1 Architecture: MVVM + Unidirectional Data Flow

Instead of legacy XML layouts and scattered `Activity` callbacks, the UI follows a reactive **ViewModel → StateFlow → Composable** loop:

```mermaid
flowchart TD
    UI["SafeMessApp.kt<br/>(Jetpack Compose Screens)"] -->|"User Actions (Send, Login, Attach)"| VM["SafeMessViewModel.kt<br/>(MutableStateFlow<SafeMessUiState>)"]
    VM -->|"Crypto Calls"| CR["E2eeCryptoManager.kt<br/>(ECDH P-256 + AES-GCM)"]
    VM -->|"HTTP / WebSocket"| API["SafeMessApi.kt<br/>(OkHttpClient)"]
    VM -->|"State Updates"| UI
    BG["SafeMessNotificationService.kt<br/>(Foreground Sticky Service)"] -->|"Background WS + Notifications"| API
```

- **[MainActivity.kt](../android/app/src/main/kotlin/com/safemess/app/MainActivity.kt)**: Calls `enableEdgeToEdge()`, routes `safemess://oauth/google` OAuth deep links via `onCreate` / `onNewIntent`, and attaches `SafeMessApp()`.
- **[SecurePrefs.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/SecurePrefs.kt), [AppLockHelper.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/AppLockHelper.kt) & [E2eeCryptoManager.kt](../android/app/src/main/kotlin/com/safemess/app/crypto/E2eeCryptoManager.kt)**: Encrypt ECDH private keys, session tokens, App Lock PIN salt/hash, and fallback config at rest using **AndroidKeyStore** (`AES/GCM/NoPadding`, 256-bit key) with transparent migration of legacy plaintext entries, `BiometricPrompt` (API 28+) + PIN unlock (`AppLockOverlay`), and clean keypair deletion (`deleteUserKeyPair`).
- **[SafeMessViewModel.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessViewModel.kt)**: Holds `authToken`, `identity`, cached session peer crypto (`peerCryptoCache` via `derivePeerCryptoCached`), `webSocket`, reconnect timers, `15s` unreachable grace debounce, persisted `ThemeMode` (`SYSTEM`/`LIGHT`/`DARK`), `@username` handle normalization/updates, and `deleteAccount()`. On startup, `restoreSavedSession()` immediately hydrates cached contacts & previews via [LocalCacheStore.kt](../android/app/src/main/kotlin/com/safemess/app/ui/LocalCacheStore.kt) (`directory_cache` + `chat_cache` + `media_cache`) before network calls return, and clears `directory_cache`, `ImageBitmapCache`, and `peerCryptoCache` cleanly on `logout()`.
- **[SafeMessApp.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessApp.kt) & Modular UI (`ui/`, `ui/screens/`, `ui/components/`, `ui/theme/`)**:
  - `ui/` helpers: [LocalCacheStore.kt](../android/app/src/main/kotlin/com/safemess/app/ui/LocalCacheStore.kt) (thread history, decrypted media, `directory_cache`, & `hidden_messages` persistence, skipping preview scans when `searchQuery.isNotBlank()`), [MediaAttachmentHelper.kt](../android/app/src/main/kotlin/com/safemess/app/ui/MediaAttachmentHelper.kt) (EXIF-aware avatar loading, crop/rotate/adjust bitmap rendering, image compression, & temp viewer video caching), [ImageBitmapCache.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/ImageBitmapCache.kt) (bounded `12 MiB` `android.util.LruCache`), [MediaViewerDialog.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MediaViewerDialog.kt) (`HorizontalPager` pinch-zoom photo gallery + embedded `VideoView` player), and [AvatarEditorDialog.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/AvatarEditorDialog.kt) (interactive crop, `-90°/+90°` rotate, zoom/brightness/contrast/saturation editor).
  - `ui/theme/` ([Color.kt](../android/app/src/main/kotlin/com/safemess/app/ui/theme/Color.kt), [Type.kt](../android/app/src/main/kotlin/com/safemess/app/ui/theme/Type.kt), [Theme.kt](../android/app/src/main/kotlin/com/safemess/app/ui/theme/Theme.kt)): Material You (`dynamicLightColorScheme` / `dynamicDarkColorScheme` on Android 12+) with Sapphire/Obsidian-Slate fallback, `MessengerColors` semantic bubble/canvas/tick tokens, `SafeMessTypography` in `sp` with `tnum` timestamps, and `AvatarPalette`.
  - [AuthScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/AuthScreen.kt): Edge-to-edge Sign In / Create Account segmented flow (live 350ms debounced `@username` availability feedback + 8+ char password), Google Sign-In/Sign-Up via Custom Tab, IME keyboard actions, and self-hosted HTTPS server settings collapsed under an **Advanced** toggle.
  - [ChatsScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatsScreen.kt): Top Material You search pill bar, `Chats` / `Groups` tabs, expandable recursive `flattenGroupTree` nested tree list (`▸`/`▾` + `+ Sub`), `PullToRefreshBox`, borderless `74dp+` Telegram-density rows with `80.dp` inset hairlines, `ExtendedFloatingActionButton`, `AddByHandleBottomSheet`, and [GroupDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/GroupDialogs.kt) (`CreateGroupDialog` + `GroupManageSheet` with `1200×400` banner picker, permissions, slowmode, member roles/mute/kick & Owner/Admin Audit Logs).
  - [ChatScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatScreen.kt) & [ChatBubbleComponents.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/ChatBubbleComponents.kt): `TopAppBar` with clickable peer/group security sheet, `92.dp` Group Banner Header, `@sender` labels on incoming group messages, `admins_only` composer lock, pinned message bar, date group pills, asymmetric grouped speech bubbles (`18.dp` outer / `5.dp` stacked / `4.dp` tail), corner-tucked timestamps & `DeliveryTickIcon`, cached `ImageBitmapCache` attachments, spring reaction chips, multi-line pill composer, and `ModalBottomSheet` reaction/action menu (including moderator Delete for group owners/admins).
  - [DrawerAndDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/DrawerAndDialogs.kt) & [MessengerComponents.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MessengerComponents.kt): `ModalNavigationDrawer` (`310.dp`, including quick **Lock app now** when enabled), `AccountSecuritySheet` (handle/display name editor with live `@username` availability check, **Online status privacy** switch, **App Lock PIN & Biometrics** setup, Blocked users list with Unblock, Google link/unlink, Privacy Policy, Account Deletion Portal, Sign out all devices, Delete account forever), `PeerSecuritySheet` (key fingerprint verification, **Disappearing messages** timer chips `Off`/`1m`/`1h`/`24h`/`7d`, **Block user** confirmation, and **Report user** dialog), `AppLockOverlay`, `MessageInfoBottomSheet` (with `Disappears` timestamp), `ChangePasswordDialog`, and OTA `UpdateAvailableDialog` (`sideload` flavor only).
  - Design system tokens and security posture are documented in [DESIGN.md](../DESIGN.md), [PRODUCT.md](../PRODUCT.md), and [SECURITY_AUDIT.md](../SECURITY_AUDIT.md).

---

## 5.2 Networking & Real-Time WebSockets (`SafeMessApi.kt`)

[SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt) uses **OkHttp** on `Dispatchers.IO`:
- **Base Client & Shared Pool**: `connectTimeout(15s)`, `readTimeout(30s)`, `pingInterval(20s)` (keeps WebSockets alive through NATs and Cloudflare proxies, while allowing a 15s grace window before switching to the "Connecting to server..." state or activating Supabase fallback). `healthClient` is derived via `client.newBuilder()` so `/api/health` checks share `client`'s `ConnectionPool` and TLS sessions rather than allocating a separate pool.
- **WebSocket Event Parsing (`WsEvent`)**: Converts incoming JSON frames into strongly typed Kotlin events:
  - `WsEvent.Message(WireMessage)` (includes `isMedia: Boolean`)
  - `WsEvent.Ack(id, iv)` (links optimistic local bubble to server DB `id`)
  - `WsEvent.Edited(id, sender, ciphertext, iv)`
  - `WsEvent.Deleted(id)`
- **Media Delivery Acks**: `ackMediaDelivered(baseUrl, token, messageId)` sends `POST /api/messages/{id}/ack-delivered` as fallback if the WebSocket isn't open when acknowledging media.

---

## 5.3 On-Device Media Caching (`filesDir/media_cache/`)

Because the backend deletes `is_media = 1` rows after delivery:
1. When sending an image/file (`sendAttachment`), Android scales photos down (`maxDim = 1280`, JPEG quality `82`), encrypts the `__safemess__` JSON envelope, sends `is_media: true`, and saves the bubble to `filesDir/media_cache/<pair>/<safe_iv>.json` (`saveBubbleToMediaCache`).
2. When receiving a media bubble (`WsEvent.Message`, `openConversation`, or `syncActiveConversationQuietly`), Android saves it locally and immediately sends `delivered_ack` (`ackMediaViaWsOrHttp`).
3. Loading chat history merges server messages + `loadCachedMediaForPair` via `mergeServerAndCachedMessages`, deduplicating by `id` and `iv`.
4. Tapping an attachment lets the user save photos directly to the Android Gallery (`MediaStore.Images.Media`) or documents to `Downloads/` (`MediaStore.Downloads` on API 29+).

---

## 5.4 Reliable Background Notifications (`SafeMessNotificationService.kt`)

Android aggressively kills background sockets whenever you swipe an app out of Recents. To deliver real-time encrypted notifications even when the app UI is closed:
1. [AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml) declares `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, and `FOREGROUND_SERVICE_DATA_SYNC`, registering `SafeMessNotificationService` with `android:foregroundServiceType="dataSync"`.
2. When the app moves to the background (`setAppForeground(false)` or `onCleared()`), `SafeMessViewModel` starts `SafeMessNotificationService` via `ContextCompat.startForegroundService`.
3. `SafeMessNotificationService` stays alive (`START_STICKY`), opens its own background WebSocket, decrypts incoming `WsEvent.Message` frames using `SecurePrefs` + `api.getPeerProfile(serverUrl, token, msg.sender)` + `E2eeCryptoManager`, and posts high-priority notifications (`"Sent a photo"`, `"Sent a document: ..."`, or decrypted text preview).
4. Notice two key reliability guards: expected WebSocket close reasons (`"Replaced by new connection"`, `"Reconnect"`, `"Logout"`, `"Cleared"`, `"Backgrounded"`) are ignored during reconnect scheduling when handing off between the foreground `ViewModel` and background `Service`, and `onStartCommand()` tracks `activeConnectionKey` + `activeSecretOwner` so identical restarts do not tear down an active WebSocket (while clearing cached `sharedSecrets` if the active user changes or the service is destroyed).

---

## 5.5 Key Design & Bug Fixes Solved in Compose

1. **Full-Bleed Edge-to-Edge Chat, Cutouts & Predictive Back**:
   - `<activity android:name=".MainActivity" android:windowSoftInputMode="adjustResize">` and `android:enableOnBackInvokedCallback="true"` in [AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml).
   - Screens apply `statusBarsPadding()`, `navigationBarsPadding()`, `imePadding()`, and `displayCutout` horizontal insets so headers stay pinned, the composer rises cleanly above the keyboard, and landscape camera cutouts never clip content. `BackHandler` collapses active search bars before navigating back.
2. **Play vs. Sideload Flavors & OTA Installer**:
   - `play` flavor sets `ENABLE_IN_APP_OTA = false` and omits `REQUEST_INSTALL_PACKAGES` cleanly for Google Play Console compliance.
   - `sideload` flavor (`src/sideload/AndroidManifest.xml`) includes `REQUEST_INSTALL_PACKAGES`, enabling `checkForUpdates()` (`GET /api/app/version`) and `downloadAndInstallUpdate()` with `%` progress (`readTimeout = 180s`) via `FileProvider` ([res/xml/file_paths.xml](../android/app/src/main/res/xml/file_paths.xml)).
3. **Network & Storage Hardening (MASVS)**:
   - `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` prevent OS/cloud backups of keys/tokens; `android:usesCleartextTraffic="false"` + `network_security_config.xml` block cleartext HTTP in release builds (debug loopback exception isolated to `src/debug/res/xml/`).
4. **Externalized Release Signing & R8 Obfuscation**:
   - Credentials load from gitignored `android/keystore.properties` (or `SAFEMESS_*` env vars): `play` builds sign with a dedicated 4096-bit RSA upload keystore (`play-upload-keystore.jks`), while `sideload` builds retain `safemess-release.jks` so OTA upgrades preserve existing installs.
   - Both release flavors run R8 shrinking & resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-rules.pro`), producing `~1.87 MB` APKs (`1,875,491` bytes `play`, `1,871,431` bytes `sideload` at `v2.7.1`), while `ImageBitmapCache` (12 MiB LRU), `RGB_565` avatar decoding, and subsampling (`inSampleSize = 2` > `1,500,000` bytes) prevent `OutOfMemoryError` crashes and repeated Compose decodes. Build via `./gradlew assemblePlayRelease assembleSideloadRelease`.

Next up: **[Chapter 6: Tunneling, Dev Admin & Auto-Start](./06-Networking-DevAdmin-and-Deployment.md)**.
