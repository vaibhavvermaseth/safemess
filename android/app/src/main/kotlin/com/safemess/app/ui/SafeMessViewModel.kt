package com.safemess.app.ui

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import com.safemess.app.BuildConfig
import com.safemess.app.MainActivity
import com.safemess.app.R
import androidx.lifecycle.viewModelScope
import com.safemess.app.crypto.E2eeCryptoManager
import com.safemess.app.crypto.StoredIdentity
import com.safemess.app.network.AppVersionInfo
import com.safemess.app.network.MessageInfo
import com.safemess.app.network.SafeMessApi
import com.safemess.app.network.UserSummary
import com.safemess.app.network.WireMessage
import com.safemess.app.network.WsEvent
import com.safemess.app.service.SafeMessNotificationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.WebSocket
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import javax.crypto.spec.SecretKeySpec

data class ChatBubble(
    val id: Long,
    val localKey: String,
    val sender: String,
    val text: String,
    val timestamp: String,
    val edited: Boolean = false,
    val iv: String = "",
    val isDecryptionError: Boolean = false,
    val mediaKind: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSize: Long = 0L,
    val mediaBase64: String? = null,
    val deliveredAt: String? = null,
    val seenAt: String? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val pinned: Boolean = false,
    val replyToId: Long? = null
)

enum class AppScreen {
    AUTH,
    PEOPLE,
    CHAT
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class ChatPreview(
    val lastText: String,
    val lastTime: String,
    val lastSender: String,
    val deliveredAt: String?,
    val seenAt: String?
)

private const val DEFAULT_SERVER_URL = "https://safemess.d1vy.in"
private const val LEGACY_SERVER_URL = "https://fedora.tail6fe4b7.ts.net"

data class SafeMessUiState(
    val screen: AppScreen = AppScreen.AUTH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val serverUrl: String = DEFAULT_SERVER_URL,
    val username: String = "",
    val avatar: String = "",
    val isBusy: Boolean = false,
    val wsConnected: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val myUid: String = "",
    val myFingerprint: String = "",
    val peerUsername: String = "",
    val peerAvatar: String = "",
    val peerFingerprint: String = "",
    val hasSharedSecret: Boolean = false,
    val searchQuery: String = "",
    val users: List<UserSummary> = emptyList(),
    val chatPreviews: Map<String, ChatPreview> = emptyMap(),
    val messages: List<ChatBubble> = emptyList(),
    val editingMessageId: Long? = null,
    val replyingToBubble: ChatBubble? = null,
    val peerTyping: Boolean = false,
    val threadSearchQuery: String = "",
    val inspectedMessageInfo: MessageInfo? = null,
    val availableUpdate: AppVersionInfo? = null,
    val isDownloadingUpdate: Boolean = false,
    val updateProgress: Float = 0f
)

class SafeMessViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("safemess_prefs", Context.MODE_PRIVATE)
    private val crypto = E2eeCryptoManager(application)
    private val api = SafeMessApi()

    private val _uiState = MutableStateFlow(
        SafeMessUiState(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            serverUrl = run {
                val saved = prefs.getString("server_url", null)?.trim()
                if (saved.isNullOrBlank() ||
                    saved.trimEnd('/') == LEGACY_SERVER_URL ||
                    saved.contains("trycloudflare.com") ||
                    saved == "http://10.0.2.2:8000"
                ) {
                    prefs.edit().putString("server_url", DEFAULT_SERVER_URL).apply()
                    DEFAULT_SERVER_URL
                } else {
                    saved
                }
            },
            notificationsEnabled = prefs.getBoolean("notifications_enabled", true)
        )
    )
    val uiState: StateFlow<SafeMessUiState> = _uiState.asStateFlow()

    private var authToken: String = ""
    private var identity: StoredIdentity? = null
    private var sharedSecret: SecretKeySpec? = null
    private var webSocket: WebSocket? = null
    private var isAppForeground: Boolean = true
    private var reconnectJob: Job? = null
    private var reconnectDelayMs: Long = 2000L

    companion object {
        private const val NOTIF_CHANNEL_ID = "safemess_messages"
    }

    init {
        createNotificationChannel()
        flushPendingCrashLog()
        restoreSavedSession()
        checkForUpdates(manual = false)
    }

    private fun flushPendingCrashLog() {
        val crash = prefs.getString("pending_crash_log", null) ?: return
        prefs.edit().remove("pending_crash_log").apply()
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        val token = prefs.getString("auth_token", null) ?: return
        viewModelScope.launch {
            api.sendDiagnosticLog(serverUrl, token, "error", "Android Uncaught Crash", crash)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (!serverUrl.startsWith("http")) return

        viewModelScope.launch {
            val info = api.getLatestVersion(serverUrl)
            if (info != null && info.available && info.versionCode > BuildConfig.VERSION_CODE) {
                _uiState.update { it.copy(availableUpdate = info) }
            } else if (manual) {
                _uiState.update {
                    it.copy(
                        statusMessage = "You're on the latest version (v${BuildConfig.VERSION_NAME}).",
                        isError = false
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(availableUpdate = null) }
    }

    fun downloadAndInstallUpdate() {
        val update = _uiState.value.availableUpdate ?: return
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        val app = getApplication<Application>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${app.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(permIntent)
            _uiState.update {
                it.copy(
                    statusMessage = "Allow 'Install unknown apps' for safeMess, then tap Update Now again.",
                    isError = false
                )
            }
            return
        }

        _uiState.update { it.copy(isDownloadingUpdate = true, updateProgress = 0f) }

        viewModelScope.launch {
            try {
                val apkFile = File(app.cacheDir, "safemess-update.apk")
                api.downloadApkToFile(serverUrl, update.apkUrl, apkFile) { progress ->
                    _uiState.update { it.copy(updateProgress = progress) }
                }

                val apkUri = FileProvider.getUriForFile(
                    app,
                    "${app.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                app.startActivity(installIntent)
                _uiState.update { it.copy(isDownloadingUpdate = false, updateProgress = 0f, availableUpdate = null) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateProgress = 0f,
                        statusMessage = "Update failed: ${e.message}",
                        isError = true
                    )
                }
            }
        }
    }

    fun setAppForeground(foreground: Boolean) {
        isAppForeground = foreground
        val app = getApplication<Application>()
        if (foreground) {
            app.stopService(Intent(app, SafeMessNotificationService::class.java))
            if (authToken.isNotBlank()) {
                connectWs(_uiState.value.serverUrl, _uiState.value.username, authToken)
                refreshUsers()
                syncActiveConversationQuietly()
            }
        } else if (authToken.isNotBlank() && _uiState.value.notificationsEnabled) {
            reconnectJob?.cancel()
            webSocket?.close(1000, "Moved to background")
            webSocket = null
            _uiState.update { it.copy(wsConnected = false) }
            runCatching {
                ContextCompat.startForegroundService(
                    app,
                    Intent(app, SafeMessNotificationService::class.java)
                )
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIF_CHANNEL_ID,
                "Encrypted Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming safeMess notifications"
                enableVibration(true)
            }
            val nm = getApplication<Application>().getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun showMessageNotification(sender: String, body: String) {
        if (!_uiState.value.notificationsEnabled) return
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(app, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            app,
            sender.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(app, NOTIF_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(sender)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(sender.hashCode(), notification)
    }

    private fun restoreSavedSession() {
        val savedToken = prefs.getString("auth_token", null) ?: return
        val savedUser = prefs.getString("auth_username", null) ?: return
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (savedToken.isBlank() || savedUser.isBlank()) return

        val savedUid = prefs.getString("auth_uid", "") ?: ""
        // Optimistically restore immediately from local identity so app restart has zero wait
        val localId = runCatching { crypto.ensureUserKeyPair(savedUser) }.getOrNull()
        if (localId != null) {
            identity = localId
            authToken = savedToken
            sharedSecret = null
            _uiState.update {
                it.copy(
                    screen = AppScreen.PEOPLE,
                    username = savedUser,
                    myUid = savedUid,
                    myFingerprint = localId.fingerprint
                )
            }
            connectWs(serverUrl, savedUser, savedToken)
            refreshUsers()
        }

        viewModelScope.launch {
            try {
                val me = api.getSessionMe(serverUrl, savedToken)
                if (me == null) {
                    prefs.edit().remove("auth_token").remove("auth_username").remove("auth_uid").apply()
                    webSocket?.close(1000, "Session expired")
                    webSocket = null
                    authToken = ""
                    identity = null
                    _uiState.update {
                        SafeMessUiState(
                            serverUrl = it.serverUrl,
                            notificationsEnabled = it.notificationsEnabled
                        )
                    }
                    return@launch
                }
                val id = crypto.ensureUserKeyPair(me.username)
                identity = id
                authToken = savedToken
                if (me.uid.isNotBlank()) prefs.edit().putString("auth_uid", me.uid).apply()

                _uiState.update {
                    it.copy(
                        screen = AppScreen.PEOPLE,
                        username = me.username,
                        myUid = me.uid.ifBlank { it.myUid },
                        avatar = me.avatar,
                        myFingerprint = id.fingerprint
                    )
                }
                if (localId == null) {
                    connectWs(serverUrl, me.username, savedToken)
                    refreshUsers()
                }
            } catch (_: Exception) {
                // Keep saved credentials if offline/tunnel temporarily unreachable
            }
        }
    }

    fun updateServerUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        prefs.edit().putString("server_url", cleaned.ifBlank { DEFAULT_SERVER_URL }).apply()
        _uiState.update { it.copy(serverUrl = cleaned.ifBlank { DEFAULT_SERVER_URL }) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        refreshUsers()
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("notifications_enabled", enabled).apply()
        _uiState.update { it.copy(notificationsEnabled = enabled) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null, isError = false) }
    }

    suspend fun googleSignInEnabled(serverUrl: String): Boolean =
        runCatching { api.googleSignInEnabled(serverUrl) }.getOrDefault(false)

    fun authenticate(usernameInput: String, password: String, isRegister: Boolean, useGoogle: Boolean = false) {
        val username = usernameInput.trim()
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')

        if (username.isEmpty() && !useGoogle) {
            setError("Please enter a username.")
            return
        }
        if (password.length < 4) {
            setError("Password must be at least 4 characters.")
            return
        }
        if (!serverUrl.startsWith("http://") && !serverUrl.startsWith("https://")) {
            setError("Server URL must start with https:// or http://")
            return
        }

        prefs.edit().putString("server_url", serverUrl).apply()
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }

        viewModelScope.launch {
            try {
                val result: com.safemess.app.network.AuthResult
                val resolvedIdentity: StoredIdentity

                if (isRegister) {
                    val created = crypto.ensureUserKeyPair(username)
                    val wrapped = crypto.wrapPrivateKey(created.keyPair.private, password)
                    result = api.register(
                        serverUrl,
                        username,
                        password,
                        created.publicKeyBase64,
                        wrapped.encryptedPrivateKey,
                        wrapped.keySalt,
                        wrapped.keyIv
                    )
                    resolvedIdentity = created
                } else {
                    result = if (useGoogle) {
                        api.loginWithGoogle(serverUrl, username, password) { url ->
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            getApplication<Application>().startActivity(intent)
                        }
                    } else {
                        api.login(serverUrl, username, password)
                    }
                    resolvedIdentity = if (
                        result.encryptedPrivateKey.isNotEmpty() &&
                        result.keySalt.isNotEmpty() &&
                        result.keyIv.isNotEmpty()
                    ) {
                        crypto.unwrapAndStoreIdentity(
                            result.username,
                            result.encryptedPrivateKey,
                            result.keySalt,
                            result.keyIv,
                            result.publicKey,
                            password
                        )
                    } else {
                        check(!useGoogle) { "Sign in with your SafeMess password to restore your key backup." }
                        val localId = crypto.ensureUserKeyPair(result.username)
                        val wrapped = crypto.wrapPrivateKey(localId.keyPair.private, password)
                        api.uploadKeyBackup(
                            serverUrl,
                            result.token,
                            localId.publicKeyBase64,
                            wrapped.encryptedPrivateKey,
                            wrapped.keySalt,
                            wrapped.keyIv
                        )
                        localId
                    }
                }

                identity = resolvedIdentity
                authToken = result.token
                sharedSecret = null

                prefs.edit()
                    .putString("auth_token", result.token)
                    .putString("auth_username", result.username)
                    .putString("auth_uid", result.uid)
                    .apply()

                _uiState.update {
                    it.copy(
                        screen = AppScreen.PEOPLE,
                        serverUrl = serverUrl,
                        username = result.username,
                        myUid = result.uid,
                        avatar = result.avatar,
                        myFingerprint = resolvedIdentity.fingerprint,
                        isBusy = false,
                        statusMessage = if (isRegister) "Account created." else "Signed in."
                    )
                }

                api.sendDiagnosticLog(
                    serverUrl,
                    result.token,
                    "info",
                    "Android Auth ${if (isRegister) "Register" else "Login"} OK",
                    "syncedKey=true"
                )

                connectWs(serverUrl, result.username, result.token)
                refreshUsers()
            } catch (e: Exception) {
                val msg = e.message ?: "Authentication failed"
                setError(msg)
            }
        }
    }

    fun updateProfilePicture(uri: Uri) {
        val state = _uiState.value
        if (authToken.isBlank()) return

        viewModelScope.launch {
            try {
                val dataUrl = withContext(Dispatchers.IO) {
                    val input = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot read selected image")
                    val original = input.use { BitmapFactory.decodeStream(it) }
                        ?: throw IllegalStateException("Invalid image file")
                    val size = minOf(original.width, original.height)
                    val x = (original.width - size) / 2
                    val y = (original.height - size) / 2
                    val square = Bitmap.createBitmap(original, x, y, size, size)
                    val scaled = Bitmap.createScaledBitmap(square, 128, 128, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
                api.updateAvatar(state.serverUrl, authToken, dataUrl)
                _uiState.update {
                    it.copy(avatar = dataUrl, statusMessage = "Profile picture updated!", isError = false)
                }
            } catch (e: Exception) {
                setError(e.message ?: "Failed to update profile picture")
            }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String) {
        val id = identity ?: return
        val state = _uiState.value
        if (currentPassword.isEmpty() || newPassword.length < 4) {
            setError("New password must be at least 4 characters.")
            return
        }

        viewModelScope.launch {
            try {
                val wrapped = crypto.wrapPrivateKey(id.keyPair.private, newPassword)
                api.changePassword(
                    state.serverUrl,
                    authToken,
                    currentPassword,
                    newPassword,
                    wrapped.encryptedPrivateKey,
                    wrapped.keySalt,
                    wrapped.keyIv
                )
                _uiState.update {
                    it.copy(statusMessage = "Password updated & key backup re-wrapped!", isError = false)
                }
            } catch (e: Exception) {
                setError(e.message ?: "Password change failed")
            }
        }
    }

    private fun connectWs(serverUrl: String, username: String, token: String) {
        reconnectJob?.cancel()
        webSocket?.close(1000, "Reconnect")
        webSocket = api.connectWebSocket(
            baseUrl = serverUrl,
            username = username,
            token = token,
            onConnected = {
                reconnectDelayMs = 2000L
                _uiState.update { it.copy(wsConnected = true) }
                syncActiveConversationQuietly()
            },
            onEvent = { event -> handleWsEvent(event) },
            onDisconnected = { reason ->
                _uiState.update { it.copy(wsConnected = false) }
                if (authToken.isNotBlank()) {
                    val waitMs = reconnectDelayMs
                    reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(10_000L)
                    reconnectJob?.cancel()
                    reconnectJob = viewModelScope.launch {
                        delay(waitMs)
                        if (authToken.isNotBlank() && !_uiState.value.wsConnected) {
                            connectWs(serverUrl, username, authToken)
                        }
                    }
                }
                val expectedReasons = setOf(
                    "Replaced by new connection",
                    "Reconnect",
                    "Logout",
                    "Cleared",
                    "Backgrounded",
                    "Moved to background"
                )
                if (reason !in expectedReasons) {
                    viewModelScope.launch {
                        api.sendDiagnosticLog(serverUrl, token, "warn", "Android WS Disconnected", reason)
                    }
                }
            }
        )
    }

    private fun syncActiveConversationQuietly() {
        val state = _uiState.value
        val secret = sharedSecret ?: return
        if (state.screen != AppScreen.CHAT || state.peerUsername.isBlank() || authToken.isBlank()) return

        viewModelScope.launch {
            runCatching {
                val history = api.getMessages(state.serverUrl, authToken, state.username, state.peerUsername)
                val bubbles = history.map { item ->
                    try {
                        val plain = crypto.decrypt(secret, item.ciphertext, item.iv)
                        val bubble = buildBubbleFromPlaintext(
                            id = item.id,
                            localKey = "srv_${item.id}",
                            sender = item.sender,
                            plaintext = plain,
                            timestamp = item.timestamp,
                            edited = item.edited,
                            iv = item.iv,
                            deliveredAt = item.deliveredAt,
                            seenAt = item.seenAt,
                            reactions = item.reactions,
                            pinned = item.pinned,
                            replyToId = item.replyToId
                        )
                        if (bubble.mediaKind != null) {
                            saveBubbleToMediaCache(state.username, state.peerUsername, bubble)
                            if (item.sender != state.username) {
                                ackMediaViaWsOrHttp(state.serverUrl, item.id)
                            }
                        } else if (item.sender != state.username && item.deliveredAt == null) {
                            ackMediaViaWsOrHttp(state.serverUrl, item.id)
                        }
                        bubble
                    } catch (_: Exception) {
                        ChatBubble(
                            id = item.id,
                            localKey = "err_${item.id}_${item.iv}",
                            sender = item.sender,
                            text = "[Unable to decrypt — key mismatch]",
                            timestamp = item.timestamp,
                            isDecryptionError = true
                        )
                    }
                }
                val merged = mergeServerAndCachedMessages(
                    bubbles,
                    loadCachedMediaForPair(state.username, state.peerUsername)
                )
                _uiState.update { current ->
                    if (current.screen == AppScreen.CHAT && current.peerUsername == state.peerUsername) {
                        current.copy(messages = merged)
                    } else current
                }
            }
        }
    }

    private fun handleWsEvent(event: WsEvent) {
        when (event) {
            is WsEvent.Ack -> {
                val st = _uiState.value
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { b ->
                            if (b.id == 0L && b.iv == event.iv) {
                                val updated = b.copy(id = event.id)
                                if (updated.mediaKind != null && st.peerUsername.isNotBlank()) {
                                    saveBubbleToMediaCache(st.username, st.peerUsername, updated)
                                }
                                updated
                            } else b
                        }
                    )
                }
            }
            is WsEvent.Deleted -> {
                _uiState.update { state ->
                    state.copy(messages = state.messages.filterNot { it.id == event.id })
                }
            }
            is WsEvent.Edited -> {
                val secret = sharedSecret ?: return
                if (event.sender != _uiState.value.peerUsername) return
                val newText = runCatching { crypto.decrypt(secret, event.ciphertext, event.iv) }.getOrNull() ?: return
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { b ->
                            if (b.id == event.id) b.copy(text = newText, edited = true) else b
                        }
                    )
                }
            }
            is WsEvent.Status -> {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { b ->
                            if (b.id == event.id) {
                                b.copy(
                                    deliveredAt = event.deliveredAt ?: b.deliveredAt,
                                    seenAt = event.seenAt ?: b.seenAt
                                )
                            } else b
                        }
                    )
                }
            }
            is WsEvent.Seen -> {
                if (event.peer != _uiState.value.peerUsername) return
                val idSet = event.ids.toSet()
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { b ->
                            if (b.id in idSet) {
                                b.copy(
                                    seenAt = event.seenAt,
                                    deliveredAt = b.deliveredAt ?: event.seenAt
                                )
                            } else b
                        }
                    )
                }
            }
            is WsEvent.Reaction -> {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { b ->
                            if (b.id == event.id) b.copy(reactions = event.reactions) else b
                        }
                    )
                }
            }
            is WsEvent.Pinned -> {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { b ->
                            if (b.id == event.id) b.copy(pinned = event.pinned) else b
                        }
                    )
                }
            }
            is WsEvent.Typing -> {
                if (event.sender == _uiState.value.peerUsername) {
                    _uiState.update { it.copy(peerTyping = event.isTyping) }
                }
            }
            is WsEvent.Message -> {
                val wireMsg = event.msg
                val currentPeer = _uiState.value.peerUsername
                if (wireMsg.sender != currentPeer) {
                    refreshUsers()
                    if (_uiState.value.notificationsEnabled) {
                        _uiState.update {
                            it.copy(statusMessage = "New message from ${wireMsg.sender}", isError = false)
                        }
                        showMessageNotification(wireMsg.sender, "Sent you an encrypted message")
                    }
                    return
                }
                val secret = sharedSecret ?: return
                val bubble = try {
                    val plain = crypto.decrypt(secret, wireMsg.ciphertext, wireMsg.iv)
                    buildBubbleFromPlaintext(
                        id = wireMsg.id,
                        localKey = "srv_${wireMsg.id}",
                        sender = wireMsg.sender,
                        plaintext = plain,
                        timestamp = wireMsg.timestamp,
                        edited = wireMsg.edited,
                        iv = wireMsg.iv,
                        deliveredAt = wireMsg.deliveredAt,
                        seenAt = wireMsg.seenAt,
                        reactions = wireMsg.reactions,
                        pinned = wireMsg.pinned,
                        replyToId = wireMsg.replyToId
                    )
                } catch (_: Exception) {
                    ChatBubble(
                        id = wireMsg.id,
                        localKey = "err_${wireMsg.id}_${wireMsg.iv}",
                        sender = wireMsg.sender,
                        text = "[Unable to decrypt — key mismatch]",
                        timestamp = wireMsg.timestamp,
                        isDecryptionError = true
                    )
                }
                if (!isAppForeground && !bubble.isDecryptionError) {
                    val preview = when (bubble.mediaKind) {
                        "image" -> "Sent a photo"
                        "file" -> "Sent a document: ${bubble.fileName ?: "file"}"
                        else -> bubble.text
                    }
                    showMessageNotification(wireMsg.sender, preview)
                }
                val st = _uiState.value
                if (bubble.mediaKind != null) {
                    saveBubbleToMediaCache(st.username, currentPeer, bubble)
                }
                ackMediaViaWsOrHttp(st.serverUrl, wireMsg.id)
                if (isAppForeground) {
                    sendSeenAck(st.serverUrl, currentPeer)
                }
                _uiState.update { state -> state.copy(peerTyping = false, messages = state.messages + bubble) }
            }
        }
    }

    fun refreshUsers() {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            try {
                val list = api.searchUsers(state.serverUrl, authToken, state.searchQuery)
                val previews = withContext(Dispatchers.Default) {
                    buildChatPreviews(state.username, list)
                }
                _uiState.update { it.copy(users = list, chatPreviews = previews) }
            } catch (e: Exception) {
                setError(e.message ?: "Failed to load users")
            }
        }
    }

    private fun buildChatPreviews(currentUser: String, peers: List<UserSummary>): Map<String, ChatPreview> {
        if (currentUser.isBlank()) return emptyMap()
        return peers.mapNotNull { peer ->
            val cached = loadChatCache(currentUser, peer.username)
            val media = loadCachedMediaForPair(currentUser, peer.username)
            val combined = mergeServerAndCachedMessages(cached?.messages.orEmpty(), media)
            val last = combined.lastOrNull() ?: return@mapNotNull null
            val previewText = when (last.mediaKind) {
                "image" -> "Photo"
                "file" -> last.fileName ?: "Document"
                else -> last.text
            }
            peer.username to ChatPreview(
                lastText = previewText,
                lastTime = last.timestamp,
                lastSender = last.sender,
                deliveredAt = last.deliveredAt,
                seenAt = last.seenAt
            )
        }.toMap()
    }

    fun addContactByUid(uidInput: String) {
        val cleaned = uidInput.trim().lowercase()
        if (cleaned.isBlank() || authToken.isBlank()) return
        val state = _uiState.value
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                val added = api.addContactByUid(state.serverUrl, authToken, cleaned)
                refreshUsers()
                openConversation(added.username)
            } catch (e: Exception) {
                setError(e.message ?: "Could not add UID")
            }
        }
    }

    fun openConversation(peerUsername: String) {
        val id = identity ?: return
        val state = _uiState.value
        _uiState.update { it.copy(statusMessage = null, isError = false) }

        viewModelScope.launch {
            try {
                // 1. Instant load from local chat_cache (< 10ms)
                val cached = withContext(Dispatchers.Default) {
                    loadChatCache(state.username, peerUsername)
                }
                if (cached != null && cached.peerPublicKey.isNotBlank()) {
                    val cachedSecret = withContext(Dispatchers.Default) {
                        crypto.deriveSharedAesKey(id.keyPair.private, cached.peerPublicKey)
                    }
                    val cachedFp = crypto.computeFingerprint(cached.peerPublicKey)
                    sharedSecret = cachedSecret
                    val cachedMerged = withContext(Dispatchers.Default) {
                        mergeServerAndCachedMessages(
                            cached.messages,
                            loadCachedMediaForPair(state.username, peerUsername)
                        )
                    }
                    _uiState.update {
                        it.copy(
                            screen = AppScreen.CHAT,
                            peerUsername = peerUsername,
                            peerAvatar = cached.peerAvatar,
                            peerFingerprint = cachedFp,
                            hasSharedSecret = true,
                            messages = cachedMerged,
                            editingMessageId = null,
                            replyingToBubble = null,
                            peerTyping = false,
                            threadSearchQuery = "",
                            isBusy = false
                        )
                    }
                } else {
                    _uiState.update { it.copy(isBusy = true) }
                }

                // 2. Background incremental sync (after_id = maxCachedId)
                val peer = api.getPeerProfile(state.serverUrl, peerUsername)
                val derived = crypto.deriveSharedAesKey(id.keyPair.private, peer.publicKey)
                val peerFp = crypto.computeFingerprint(peer.publicKey)
                sharedSecret = derived

                val maxCachedId = cached?.messages?.maxOfOrNull { it.id } ?: 0L
                val history = api.getMessages(state.serverUrl, authToken, state.username, peerUsername, afterId = maxCachedId)

                val merged = withContext(Dispatchers.Default) {
                    val newBubbles = history.map { item ->
                        try {
                            val plain = crypto.decrypt(derived, item.ciphertext, item.iv)
                            val bubble = buildBubbleFromPlaintext(
                                id = item.id,
                                localKey = "srv_${item.id}",
                                sender = item.sender,
                                plaintext = plain,
                                timestamp = item.timestamp,
                                edited = item.edited,
                                iv = item.iv,
                                deliveredAt = item.deliveredAt,
                                seenAt = item.seenAt,
                                reactions = item.reactions,
                                pinned = item.pinned,
                                replyToId = item.replyToId
                            )
                            if (bubble.mediaKind != null) {
                                saveBubbleToMediaCache(state.username, peerUsername, bubble)
                                if (item.sender != state.username) {
                                    ackMediaViaWsOrHttp(state.serverUrl, item.id)
                                }
                            }
                            bubble
                        } catch (_: Exception) {
                            ChatBubble(
                                id = item.id,
                                localKey = "err_${item.id}_${item.iv}",
                                sender = item.sender,
                                text = "[Unable to decrypt — key mismatch]",
                                timestamp = item.timestamp,
                                isDecryptionError = true
                            )
                        }
                    }

                    val byId = linkedMapOf<Long, ChatBubble>()
                    cached?.messages?.forEach { if (it.id > 0L) byId[it.id] = it }
                    newBubbles.forEach { if (it.id > 0L) byId[it.id] = it }
                    val combined = byId.values.toList() + newBubbles.filter { it.id <= 0L }

                    saveChatCache(state.username, peerUsername, peer.publicKey, peer.avatar, combined)

                    mergeServerAndCachedMessages(
                        combined,
                        loadCachedMediaForPair(state.username, peerUsername)
                    )
                }

                _uiState.update {
                    it.copy(
                        screen = AppScreen.CHAT,
                        peerUsername = peerUsername,
                        peerAvatar = peer.avatar,
                        peerFingerprint = peerFp,
                        hasSharedSecret = true,
                        messages = merged,
                        editingMessageId = null,
                        replyingToBubble = null,
                        peerTyping = false,
                        threadSearchQuery = "",
                        isBusy = false
                    )
                }
                sendSeenAck(state.serverUrl, peerUsername)
            } catch (e: Exception) {
                if (_uiState.value.screen != AppScreen.CHAT) {
                    setError(e.message ?: "Could not open chat")
                } else {
                    _uiState.update { it.copy(isBusy = false) }
                }
            }
        }
    }

    fun startReply(bubble: ChatBubble) {
        _uiState.update { it.copy(editingMessageId = null, replyingToBubble = bubble) }
    }

    fun cancelReply() {
        _uiState.update { it.copy(replyingToBubble = null) }
    }

    fun updateThreadSearch(query: String) {
        _uiState.update { it.copy(threadSearchQuery = query) }
    }

    fun notifyTyping(isTyping: Boolean) {
        val peer = _uiState.value.peerUsername
        if (peer.isBlank()) return
        webSocket?.send(JSONObject().apply {
            put("type", "typing")
            put("recipient", peer)
            put("is_typing", isTyping)
        }.toString())
    }

    fun toggleReaction(messageId: Long, emoji: String) {
        if (messageId <= 0L) return
        val ws = webSocket
        val sent = ws?.send(JSONObject().apply {
            put("type", "react")
            put("id", messageId)
            put("emoji", emoji)
        }.toString()) == true
        if (!sent) {
            val state = _uiState.value
            viewModelScope.launch {
                runCatching {
                    val updated = api.reactToMessage(state.serverUrl, authToken, messageId, emoji)
                    _uiState.update { s ->
                        s.copy(messages = s.messages.map { b -> if (b.id == messageId) b.copy(reactions = updated) else b })
                    }
                }
            }
        }
    }

    fun togglePin(messageId: Long) {
        if (messageId <= 0L) return
        val ws = webSocket
        val sent = ws?.send(JSONObject().apply {
            put("type", "pin")
            put("id", messageId)
        }.toString()) == true
        if (!sent) {
            val state = _uiState.value
            viewModelScope.launch {
                runCatching {
                    val pinned = api.pinMessage(state.serverUrl, authToken, messageId)
                    _uiState.update { s ->
                        s.copy(messages = s.messages.map { b -> if (b.id == messageId) b.copy(pinned = pinned) else b })
                    }
                }
            }
        }
    }

    fun inspectMessageInfo(bubble: ChatBubble) {
        val state = _uiState.value
        if (bubble.id <= 0L) {
            _uiState.update {
                it.copy(
                    inspectedMessageInfo = MessageInfo(
                        id = 0L,
                        sender = bubble.sender,
                        recipient = state.peerUsername,
                        sentAt = bubble.timestamp,
                        deliveredAt = bubble.deliveredAt,
                        seenAt = bubble.seenAt,
                        edited = bubble.edited,
                        pinned = bubble.pinned,
                        reactions = bubble.reactions
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            val info = runCatching { api.getMessageInfo(state.serverUrl, authToken, bubble.id) }.getOrElse {
                MessageInfo(
                    id = bubble.id,
                    sender = bubble.sender,
                    recipient = if (bubble.sender == state.username) state.peerUsername else state.username,
                    sentAt = bubble.timestamp,
                    deliveredAt = bubble.deliveredAt,
                    seenAt = bubble.seenAt,
                    edited = bubble.edited,
                    pinned = bubble.pinned,
                    reactions = bubble.reactions
                )
            }
            _uiState.update { it.copy(inspectedMessageInfo = info) }
        }
    }

    fun dismissMessageInfo() {
        _uiState.update { it.copy(inspectedMessageInfo = null) }
    }

    private fun sendSeenAck(serverUrl: String, peerUsername: String) {
        val ws = webSocket
        val sent = ws?.send(JSONObject().apply {
            put("type", "seen_ack")
            put("peer", peerUsername)
        }.toString()) == true
        if (!sent && authToken.isNotBlank()) {
            viewModelScope.launch { api.markMessagesSeen(serverUrl, authToken, peerUsername) }
        }
    }

    fun startEditing(messageId: Long) {
        _uiState.update { it.copy(editingMessageId = messageId, replyingToBubble = null) }
    }

    fun cancelEditing() {
        _uiState.update { it.copy(editingMessageId = null) }
    }

    fun deleteMessage(messageId: Long) {
        if (messageId <= 0L) return
        val state = _uiState.value
        val removed = state.messages.firstOrNull { it.id == messageId }
        _uiState.update { s ->
            s.copy(messages = s.messages.filterNot { it.id == messageId })
        }
        viewModelScope.launch {
            try {
                api.deleteMessage(state.serverUrl, authToken, messageId)
            } catch (e: Exception) {
                if (removed != null) {
                    _uiState.update { s ->
                        if (s.messages.any { it.id == messageId }) s
                        else s.copy(messages = (s.messages + removed).sortedBy { it.id })
                    }
                }
                setError(e.message ?: "Failed to delete message")
            }
        }
    }

    fun sendMessage(plaintext: String) {
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return

        val state = _uiState.value
        val secret = sharedSecret ?: return setError("Shared secret not derived.")

        val editId = state.editingMessageId
        if (editId != null && editId > 0L) {
            viewModelScope.launch {
                try {
                    val encrypted = crypto.encrypt(secret, trimmed)
                    api.editMessage(state.serverUrl, authToken, editId, encrypted.ciphertext, encrypted.iv)
                    _uiState.update { s ->
                        s.copy(
                            editingMessageId = null,
                            messages = s.messages.map { b ->
                                if (b.id == editId) b.copy(text = trimmed, edited = true) else b
                            }
                        )
                    }
                } catch (e: Exception) {
                    setError(e.message ?: "Failed to edit message")
                }
            }
            return
        }

        val ws = webSocket ?: return setError("WebSocket not connected.")
        try {
            val encrypted = crypto.encrypt(secret, trimmed)
            val replyId = state.replyingToBubble?.id?.takeIf { it > 0L }
            val payload = JSONObject().apply {
                put("sender", state.username)
                put("recipient", state.peerUsername)
                put("ciphertext", encrypted.ciphertext)
                put("iv", encrypted.iv)
                if (replyId != null) put("reply_to_id", replyId)
            }
            val sent = ws.send(payload.toString())
            if (!sent) {
                connectWs(state.serverUrl, state.username, authToken)
                setError("Connection lost — reconnecting. Please tap Send again.")
                return
            }

            val localBubble = ChatBubble(
                id = 0L,
                localKey = "local_${System.nanoTime()}",
                sender = state.username,
                text = trimmed,
                timestamp = "Just now",
                iv = encrypted.iv,
                replyToId = replyId
            )
            _uiState.update { it.copy(replyingToBubble = null, messages = it.messages + localBubble) }
        } catch (e: Exception) {
            setError("Encryption failed: ${e.message}")
        }
    }

    private fun buildBubbleFromPlaintext(
        id: Long,
        localKey: String,
        sender: String,
        plaintext: String,
        timestamp: String,
        edited: Boolean,
        iv: String,
        deliveredAt: String? = null,
        seenAt: String? = null,
        reactions: Map<String, List<String>> = emptyMap(),
        pinned: Boolean = false,
        replyToId: Long? = null
    ): ChatBubble {
        if (plaintext.startsWith("{")) {
            val obj = runCatching { JSONObject(plaintext) }.getOrNull()
            if (obj != null && obj.optString("__safemess__") == "media" && obj.has("data")) {
                return ChatBubble(
                    id = id,
                    localKey = localKey,
                    sender = sender,
                    text = "",
                    timestamp = timestamp,
                    edited = edited,
                    iv = iv,
                    mediaKind = obj.optString("kind", "file"),
                    fileName = obj.optString("name", "attachment"),
                    mimeType = obj.optString("mime", "application/octet-stream"),
                    fileSize = obj.optLong("size", 0L),
                    mediaBase64 = obj.getString("data"),
                    deliveredAt = deliveredAt,
                    seenAt = seenAt,
                    reactions = reactions,
                    pinned = pinned,
                    replyToId = replyToId
                )
            }
        }
        return ChatBubble(
            id = id,
            localKey = localKey,
            sender = sender,
            text = plaintext,
            timestamp = timestamp,
            edited = edited,
            iv = iv,
            deliveredAt = deliveredAt,
            seenAt = seenAt,
            reactions = reactions,
            pinned = pinned,
            replyToId = replyToId
        )
    }

    fun sendAttachment(uri: Uri) {
        val state = _uiState.value
        val secret = sharedSecret ?: return setError("Shared secret not derived.")
        val ws = webSocket ?: return setError("WebSocket not connected.")

        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                val mimeRaw = resolver.getType(uri) ?: "application/octet-stream"
                var fileName = "attachment"
                var fileSize = 0L

                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                        if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                    }
                }

                if (fileSize > 5 * 1024 * 1024) {
                    setError("File too large (max 5 MB).")
                    return@launch
                }

                val isImage = mimeRaw.startsWith("image/")
                val prepared = withContext(Dispatchers.IO) {
                    val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Cannot read selected file")
                    if (rawBytes.size > 5 * 1024 * 1024) {
                        throw IllegalStateException("File too large (max 5 MB)")
                    }
                    if (isImage) {
                        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                            ?: throw IllegalStateException("Invalid image")
                        val maxDim = 1280
                        val scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
                            val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
                            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
                        } else bmp
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        Triple("image/jpeg", out.size().toLong(), Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
                    } else {
                        Triple(mimeRaw, rawBytes.size.toLong(), Base64.encodeToString(rawBytes, Base64.NO_WRAP))
                    }
                }

                val envelope = JSONObject().apply {
                    put("__safemess__", "media")
                    put("kind", if (isImage) "image" else "file")
                    put("name", fileName)
                    put("mime", prepared.first)
                    put("size", prepared.second)
                    put("data", prepared.third)
                }.toString()

                val encrypted = crypto.encrypt(secret, envelope)
                val wirePayload = JSONObject().apply {
                    put("sender", state.username)
                    put("recipient", state.peerUsername)
                    put("ciphertext", encrypted.ciphertext)
                    put("iv", encrypted.iv)
                    put("is_media", true)
                }
                ws.send(wirePayload.toString())

                val nowUtc = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.format(java.util.Date())
                val localBubble = buildBubbleFromPlaintext(
                    id = 0L,
                    localKey = "local_${System.nanoTime()}",
                    sender = state.username,
                    plaintext = envelope,
                    timestamp = nowUtc,
                    edited = false,
                    iv = encrypted.iv
                )
                saveBubbleToMediaCache(state.username, state.peerUsername, localBubble)
                _uiState.update { it.copy(messages = it.messages + localBubble) }
            } catch (e: Exception) {
                setError(e.message ?: "Failed to send attachment")
            }
        }
    }

    fun saveAttachmentToDownloads(bubble: ChatBubble) {
        val b64 = bubble.mediaBase64 ?: return
        val name = bubble.fileName ?: "safemess-file"
        val mime = bubble.mimeType ?: "application/octet-stream"

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, name)
                            put(MediaStore.Downloads.MIME_TYPE, mime)
                            put(MediaStore.Downloads.IS_PENDING, 1)
                        }
                        val resolver = getApplication<Application>().contentResolver
                        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: throw IllegalStateException("Cannot create download file")
                        resolver.openOutputStream(uri)?.use { it.write(bytes) }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    } else {
                        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        dir.mkdirs()
                        File(dir, name).writeBytes(bytes)
                    }
                }
                _uiState.update {
                    it.copy(statusMessage = "Saved '$name' to Downloads!", isError = false)
                }
            } catch (e: Exception) {
                setError("Failed to save file: ${e.message}")
            }
        }
    }

    fun backToPeople() {
        sharedSecret = null
        _uiState.update { state ->
            val updatedPreviews = if (state.peerUsername.isNotBlank() && state.messages.isNotEmpty()) {
                val last = state.messages.last()
                val text = when (last.mediaKind) {
                    "image" -> "Photo"
                    "file" -> last.fileName ?: "Document"
                    else -> last.text
                }
                state.chatPreviews + (state.peerUsername to ChatPreview(
                    lastText = text,
                    lastTime = last.timestamp,
                    lastSender = last.sender,
                    deliveredAt = last.deliveredAt,
                    seenAt = last.seenAt
                ))
            } else {
                state.chatPreviews
            }
            state.copy(
                screen = AppScreen.PEOPLE,
                peerUsername = "",
                peerAvatar = "",
                peerFingerprint = "",
                hasSharedSecret = false,
                editingMessageId = null,
                replyingToBubble = null,
                threadSearchQuery = "",
                messages = emptyList(),
                chatPreviews = updatedPreviews
            )
        }
        refreshUsers()
    }

    private fun mediaCacheDirFor(user1: String, user2: String): File {
        val pair = listOf(user1, user2).sorted().joinToString("__") {
            Base64.encodeToString(it.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }
        return File(getApplication<Application>().filesDir, "media_cache/$pair").apply { mkdirs() }
    }

    private fun saveBubbleToMediaCache(user1: String, user2: String, bubble: ChatBubble) {
        if (bubble.mediaKind == null || bubble.mediaBase64.isNullOrBlank() || bubble.iv.isBlank()) return
        runCatching {
            val safeIv = Base64.encodeToString(
                bubble.iv.toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val file = File(mediaCacheDirFor(user1, user2), "$safeIv.json")
            val json = JSONObject().apply {
                put("id", bubble.id)
                put("localKey", bubble.localKey)
                put("sender", bubble.sender)
                put("text", bubble.text)
                put("timestamp", bubble.timestamp)
                put("edited", bubble.edited)
                put("iv", bubble.iv)
                put("mediaKind", bubble.mediaKind)
                put("fileName", bubble.fileName ?: "")
                put("mimeType", bubble.mimeType ?: "application/octet-stream")
                put("fileSize", bubble.fileSize)
                put("mediaBase64", bubble.mediaBase64)
            }
            file.writeText(json.toString())
        }
    }

    private fun loadCachedMediaForPair(user1: String, user2: String): List<ChatBubble> {
        val dir = mediaCacheDirFor(user1, user2)
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val obj = JSONObject(file.readText())
                val iv = obj.optString("iv", "")
                val id = obj.optLong("id", 0L)
                ChatBubble(
                    id = id,
                    localKey = obj.optString("localKey", "cache_${iv}"),
                    sender = obj.optString("sender", ""),
                    text = obj.optString("text", ""),
                    timestamp = obj.optString("timestamp", ""),
                    edited = obj.optBoolean("edited", false),
                    iv = iv,
                    mediaKind = obj.optString("mediaKind", "").ifBlank { null },
                    fileName = obj.optString("fileName", "").ifBlank { null },
                    mimeType = obj.optString("mimeType", "").ifBlank { null },
                    fileSize = obj.optLong("fileSize", 0L),
                    mediaBase64 = obj.optString("mediaBase64", "").ifBlank { null }
                )
            }.getOrNull()
        }
    }

    private fun mergeServerAndCachedMessages(
        serverBubbles: List<ChatBubble>,
        cachedMedia: List<ChatBubble>
    ): List<ChatBubble> {
        if (cachedMedia.isEmpty()) return serverBubbles
        val seenIds = serverBubbles.mapNotNull { if (it.id > 0L) it.id else null }.toMutableSet()
        val seenIvs = serverBubbles.mapNotNull { if (it.iv.isNotBlank()) it.iv else null }.toMutableSet()
        val combined = serverBubbles.toMutableList()
        for (cached in cachedMedia) {
            if ((cached.id > 0L && cached.id in seenIds) || (cached.iv.isNotBlank() && cached.iv in seenIvs)) {
                continue
            }
            if (cached.id > 0L) seenIds.add(cached.id)
            if (cached.iv.isNotBlank()) seenIvs.add(cached.iv)
            combined.add(cached)
        }
        return combined.sortedWith(compareBy<ChatBubble> { it.timestamp }.thenBy { it.id })
    }

    private data class CachedChatData(
        val peerPublicKey: String,
        val peerAvatar: String,
        val messages: List<ChatBubble>
    )

    private fun chatCacheFileFor(user1: String, user2: String): File {
        val pair = listOf(user1, user2).sorted().joinToString("__") {
            Base64.encodeToString(it.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }
        val dir = File(getApplication<Application>().filesDir, "chat_cache").apply { mkdirs() }
        return File(dir, "$pair.json")
    }

    private fun saveChatCache(
        user1: String,
        user2: String,
        peerPublicKey: String,
        peerAvatar: String,
        messages: List<ChatBubble>
    ) {
        runCatching {
            val arr = org.json.JSONArray()
            messages.filter { it.mediaKind == null && !it.isDecryptionError && it.id > 0L }.takeLast(300).forEach { b ->
                arr.put(JSONObject().apply {
                    put("id", b.id)
                    put("localKey", b.localKey)
                    put("sender", b.sender)
                    put("text", b.text)
                    put("timestamp", b.timestamp)
                    put("edited", b.edited)
                    put("iv", b.iv)
                    put("deliveredAt", b.deliveredAt ?: "")
                    put("seenAt", b.seenAt ?: "")
                    put("pinned", b.pinned)
                    if (b.replyToId != null) put("replyToId", b.replyToId)
                    val rObj = JSONObject()
                    b.reactions.forEach { (k, v) ->
                        val uArr = org.json.JSONArray()
                        v.forEach { uArr.put(it) }
                        rObj.put(k, uArr)
                    }
                    put("reactions", rObj)
                })
            }
            val root = JSONObject().apply {
                put("peerPublicKey", peerPublicKey)
                put("peerAvatar", peerAvatar)
                put("messages", arr)
            }
            chatCacheFileFor(user1, user2).writeText(root.toString())
        }
    }

    private fun loadChatCache(user1: String, user2: String): CachedChatData? {
        val file = chatCacheFileFor(user1, user2)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("messages") ?: org.json.JSONArray()
            val msgs = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val rObj = obj.optJSONObject("reactions")
                    val reactions = linkedMapOf<String, List<String>>()
                    if (rObj != null) {
                        val keys = rObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val uArr = rObj.optJSONArray(k) ?: continue
                            val users = buildList {
                                for (j in 0 until uArr.length()) {
                                    val u = uArr.optString(j, "")
                                    if (u.isNotBlank()) add(u)
                                }
                            }
                            if (users.isNotEmpty()) reactions[k] = users
                        }
                    }
                    add(
                        ChatBubble(
                            id = obj.optLong("id", 0L),
                            localKey = obj.optString("localKey", "srv_${obj.optLong("id", 0L)}"),
                            sender = obj.optString("sender", ""),
                            text = obj.optString("text", ""),
                            timestamp = obj.optString("timestamp", ""),
                            edited = obj.optBoolean("edited", false),
                            iv = obj.optString("iv", ""),
                            deliveredAt = obj.optString("deliveredAt", "").ifBlank { null },
                            seenAt = obj.optString("seenAt", "").ifBlank { null },
                            reactions = reactions,
                            pinned = obj.optBoolean("pinned", false),
                            replyToId = if (obj.isNull("replyToId")) null else obj.optLong("replyToId", 0L).takeIf { it > 0L }
                        )
                    )
                }
            }
            CachedChatData(
                peerPublicKey = root.optString("peerPublicKey", ""),
                peerAvatar = root.optString("peerAvatar", ""),
                messages = msgs
            )
        }.getOrNull()
    }

    private fun ackMediaViaWsOrHttp(serverUrl: String, messageId: Long) {
        if (messageId <= 0L) return
        val ws = webSocket
        val sent = ws?.send(JSONObject().apply {
            put("type", "delivered_ack")
            put("id", messageId)
        }.toString()) == true
        if (!sent && authToken.isNotBlank()) {
            viewModelScope.launch {
                runCatching { api.ackMediaDelivered(serverUrl, authToken, messageId) }
            }
        }
    }

    fun logout() {
        val app = getApplication<Application>()
        app.stopService(Intent(app, SafeMessNotificationService::class.java))
        val oldToken = authToken
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        prefs.edit().remove("auth_token").remove("auth_username").apply()
        if (oldToken.isNotBlank()) {
            viewModelScope.launch { api.logoutSession(serverUrl, oldToken) }
        }
        webSocket?.close(1000, "Logout")
        webSocket = null
        authToken = ""
        identity = null
        sharedSecret = null
        _uiState.update {
            SafeMessUiState(
                serverUrl = it.serverUrl,
                notificationsEnabled = it.notificationsEnabled
            )
        }
    }

    private fun setError(message: String) {
        _uiState.update { it.copy(isBusy = false, statusMessage = message, isError = true) }
    }

    override fun onCleared() {
        reconnectJob?.cancel()
        webSocket?.close(1000, "Cleared")
        if (authToken.isNotBlank() && _uiState.value.notificationsEnabled) {
            val app = getApplication<Application>()
            runCatching {
                ContextCompat.startForegroundService(
                    app,
                    Intent(app, SafeMessNotificationService::class.java)
                )
            }
        }
        super.onCleared()
    }
}
