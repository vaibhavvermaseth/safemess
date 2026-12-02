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

- **[MainActivity.kt](../android/app/src/main/kotlin/com/safemess/app/MainActivity.kt)**: Calls `enableEdgeToEdge()` so status and navigation bars blend cleanly into the app theme, and attaches `SafeMessApp()`.
- **[SafeMessViewModel.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessViewModel.kt)**: Holds `authToken`, `identity`, `sharedSecret`, `webSocket`, reconnect timers, local media caching (`filesDir/media_cache/`), and emits `SafeMessUiState` updates.
- **[SafeMessApp.kt](../android/app/src/main/kotlin/com/safemess/app/ui/SafeMessApp.kt)**: Pure declarative Compose UI (`AuthScreen`, `PeopleScreen`, `ChatScreen`, `ModalNavigationDrawer`, and `availableUpdate` dialog).

---

## 5.2 Networking & Real-Time WebSockets (`SafeMessApi.kt`)

[SafeMessApi.kt](../android/app/src/main/kotlin/com/safemess/app/network/SafeMessApi.kt) uses **OkHttp** on `Dispatchers.IO`:
- **Base Client**: `connectTimeout(15s)`, `readTimeout(30s)`, `pingInterval(25s)` (keeps WebSockets alive through NATs and Cloudflare/Tailscale proxies).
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

1. **Full-Bleed Edge-to-Edge Chat & Keyboard Resize**:
   - `<activity android:name=".MainActivity" android:windowSoftInputMode="adjustResize">` in [AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml#L18-L20) (moving it off `<application>`, where Android ignored it!).
   - `Scaffold` uses `contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.ime)` so the **Chat Top Bar (peer name & back arrow) stays pinned** under the status bar, the message `LazyColumn` shrinks smoothly, and only the bottom composer + attachment pin rises above the soft keyboard.
2. **Self-Updating OTA APK Installer (`v1.2.8`)**:
   - `checkForUpdates()` hits `GET /api/app/version` and compares `info.versionCode > BuildConfig.VERSION_CODE`.
   - `downloadAndInstallUpdate()` checks `canRequestPackageInstalls()` first (opening `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` on Android 8–16 if disabled), downloads `app-release.apk` with live `%` progress (`readTimeout = 180s`) into `cacheDir`, and launches `Intent.ACTION_VIEW` via `FileProvider` ([res/xml/file_paths.xml](../android/app/src/main/res/xml/file_paths.xml)).
3. **Permanent Default Server URL**:
   - Pre-configured with `DEFAULT_SERVER_URL = "https://fedora.tail6fe4b7.ts.net"` and automatically migrates any old saved `trycloudflare.com` URLs without asking the user to paste links on login.
4. **Release Signing**:
   - Signed with `android/app/safemess-release.jks` so every OTA update upgrades in-place without uninstalling or losing local `SharedPreferences` keys and cached media.
   - Built via `./gradlew assembleRelease --max-workers=1 --console=plain` (`-Xmx3072m` configured in `gradle.properties` for smooth Fedora laptop builds).

Next up: **[Chapter 6: Tunneling, Dev Admin & Auto-Start](./06-Networking-DevAdmin-and-Deployment.md)**.
