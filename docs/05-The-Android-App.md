# Chapter 5: The Native Android App (Kotlin & Jetpack Compose)

The Android app lives under [android/](../android/) and targets **SDK 37** (`minSdk = 26`, Kotlin + Jetpack Compose Material 3, Android Gradle Plugin `9.0.1`).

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

- **[MainActivity.kt](../android/app/src/main/kotlin/com/safemess/app/MainActivity.kt)**: Calls `enableEdgeToEdge()`, installs an uncaught crash-log buffer (`pending_crash_log` uploaded on next launch), and attaches `SafeMessApp()`.
- **[SafeMessViewModel.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessViewModel.kt)**: Holds `authToken`, `identity`, `sharedSecret`, `webSocket`, reconnect timers, persisted `ThemeMode` (`SYSTEM`/`LIGHT`/`DARK`), local `chat_cache` + `media_cache`, `buildChatPreviews()` for instant list previews, and emits `SafeMessUiState` updates.
- **[SafeMessApp.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessApp.kt) & Modular UI (`ui/screens/`, `ui/components/`, `ui/theme/`)**:
  - `ui/theme/` ([Color.kt](../android/app/src/main/kotlin/com/safemess/app/ui/theme/Color.kt), [Type.kt](../android/app/src/main/kotlin/com/safemess/app/ui/theme/Type.kt), [Theme.kt](../android/app/src/main/kotlin/com/safemess/app/ui/theme/Theme.kt)): Material You (`dynamicLightColorScheme` / `dynamicDarkColorScheme` on Android 12+) with Sapphire/Obsidian-Slate fallback, `MessengerColors` semantic bubble/canvas/tick tokens, `SafeMessTypography` in `sp` with `tnum` timestamps, and `AvatarPalette`.
  - [AuthScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/AuthScreen.kt): Edge-to-edge Sign In / Create Account segmented flow, password visibility toggle, IME keyboard actions, and optional Server URL dialog.
  - [ChatsScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatsScreen.kt): Top Material You search pill bar, `PullToRefreshBox`, borderless `74dp+` Telegram-density rows with `80.dp` inset hairlines, `ExtendedFloatingActionButton`, and `AddByUidBottomSheet`.
  - [ChatScreen.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/ChatScreen.kt): `TopAppBar` with clickable peer security sheet, pinned message bar, date group pills, asymmetric grouped speech bubbles (`18.dp` outer / `5.dp` stacked / `4.dp` tail), corner-tucked timestamps & `DeliveryTickIcon`, spring reaction chips, multi-line pill composer, and `ModalBottomSheet` reaction/action menu.
  - [DrawerAndDialogs.kt](../android/app/src/main/kotlin/com/safemess/app/ui/screens/DrawerAndDialogs.kt) & [MessengerComponents.kt](../android/app/src/main/kotlin/com/safemess/app/ui/components/MessengerComponents.kt): `ModalNavigationDrawer` (`310.dp`), `AccountSecuritySheet`, `PeerSecuritySheet`, `MessageInfoBottomSheet`, `FullScreenImageDialog`, `ChangePasswordDialog`, and `UpdateAvailableDialog`.
  - Design system tokens and guidelines are documented in [DESIGN.md](../DESIGN.md) and [PRODUCT.md](../PRODUCT.md).

---

## 5.2 Networking & Real-Time WebSockets (`SafeMessApi.kt`)

[SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt) uses **OkHttp** on `Dispatchers.IO`:
- **Base Client**: `connectTimeout(15s)`, `readTimeout(30s)`, `pingInterval(20s)` (keeps WebSockets alive through NATs and Cloudflare proxies, while allowing a 15s grace window before switching to the "Connecting to server..." state or activating Supabase fallback).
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
3. `SafeMessNotificationService` stays alive (`START_STICKY`), opens its own background WebSocket, decrypts incoming `WsEvent.Message` frames using the peer's public key and `E2eeCryptoManager`, and posts high-priority notifications (`"Sent a photo"`, `"Sent a document: ..."`, or decrypted text preview).
4. Notice why we also filter expected WebSocket close reasons (`"Replaced by new connection"`, `"Reconnect"`, `"Logout"`, `"Cleared"`, `"Backgrounded"`) before calling `sendDiagnosticLog`: handoffs between the foreground `ViewModel` and background `Service` intentionally replace the single server WebSocket per username, so those handoffs aren't real errors!

---

## 5.5 Key Design & Bug Fixes Solved in Compose

1. **Full-Bleed Edge-to-Edge Chat, Cutouts & Predictive Back**:
   - `<activity android:name=".MainActivity" android:windowSoftInputMode="adjustResize">` and `android:enableOnBackInvokedCallback="true"` in [AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml).
   - Screens apply `statusBarsPadding()`, `navigationBarsPadding()`, `imePadding()`, and `displayCutout` horizontal insets so headers stay pinned, the composer rises cleanly above the keyboard, and landscape camera cutouts never clip content. `BackHandler` collapses active search bars before navigating back.
2. **Self-Updating OTA APK Installer (`v1.2.8`)**:
   - `checkForUpdates()` hits `GET /api/app/version` and compares `info.versionCode > BuildConfig.VERSION_CODE`.
   - `downloadAndInstallUpdate()` checks `canRequestPackageInstalls()` first (opening `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` on Android 8–16 if disabled), downloads `app-release.apk` with live `%` progress (`readTimeout = 180s`) into `cacheDir`, and launches `Intent.ACTION_VIEW` via `FileProvider` ([res/xml/file_paths.xml](../android/app/src/main/res/xml/file_paths.xml)).
3. **Permanent Default Server URL**:
   - Pre-configured with `DEFAULT_SERVER_URL = "https://safemess.d1vy.in"` and automatically migrates legacy `trycloudflare.com` or `ts.net` URLs without asking the user to paste links on login.
4. **Release Signing**:
   - Signed with `android/app/safemess-release.jks` so every OTA update upgrades in-place without uninstalling or losing local `SharedPreferences` keys and cached media.
   - Built via `./gradlew assembleRelease --max-workers=1 --console=plain` (`-Xmx3072m` configured in `gradle.properties` for smooth Fedora laptop builds).

Next up: **[Chapter 6: Tunneling, Dev Admin & Auto-Start](./06-Networking-DevAdmin-and-Deployment.md)**.
