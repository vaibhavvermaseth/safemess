package com.safemess.app.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import com.safemess.app.BuildConfig
import com.safemess.app.MainActivity
import com.safemess.app.R
import androidx.lifecycle.viewModelScope
import com.safemess.app.crypto.AppLockHelper
import com.safemess.app.crypto.E2eeCryptoManager
import com.safemess.app.crypto.SecurePrefs
import com.safemess.app.crypto.StoredIdentity
import com.safemess.app.network.ApiHttpException
import com.safemess.app.network.AppVersionInfo
import com.safemess.app.network.AuthResult
import com.safemess.app.network.BlockedUser
import com.safemess.app.network.FallbackConfig
import com.safemess.app.network.GoogleAuthOutcome
import com.safemess.app.network.GooglePollStep
import com.safemess.app.network.GroupAuditLogItem
import com.safemess.app.network.GroupInviteItem
import com.safemess.app.network.GroupListResult
import com.safemess.app.network.GroupMemberItem
import com.safemess.app.network.GroupSummary
import com.safemess.app.network.MarketplaceListing
import com.safemess.app.network.MessageInfo
import com.safemess.app.network.SafeMessApi
import com.safemess.app.network.UserSummary
import com.safemess.app.network.WireMessage
import com.safemess.app.network.WorkspaceItem
import com.safemess.app.network.WsEvent
import com.safemess.app.service.SafeMessNotificationService
import com.safemess.app.ui.components.ImageBitmapCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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
    val replyToId: Long? = null,
    val expiresAt: String? = null
)

enum class AppScreen {
    AUTH,
    PEOPLE,
    CHAT,
    SETTINGS,
    HIDDEN_CHATS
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

data class ScheduledBubble(
    val id: Long,
    val preview: String,
    val scheduledFor: String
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
    val showConnectionBanner: Boolean = false,
    val isFallbackActive: Boolean = false,
    val googleEnabled: Boolean = false,
    val googleLinked: Boolean = false,
    val pendingGoogleSignup: GoogleAuthOutcome.SignupRequired? = null,
    val pendingGoogleKeyUnlock: AuthResult? = null,
    val pendingOAuthBrowserUrl: String? = null,
    val notificationsEnabled: Boolean = true,
    val dataSaverEnabled: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val disappearTimerSecs: Int = 0,
    val scheduledMessages: List<ScheduledBubble> = emptyList(),
    val appLockEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val canUseBiometrics: Boolean = false,
    val isAppLocked: Boolean = false,
    val appLockError: String? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val myHandle: String = "",
    val displayName: String = "",
    val myFingerprint: String = "",
    val peerUsername: String = "",
    val peerAvatar: String = "",
    val peerFingerprint: String = "",
    val hasSharedSecret: Boolean = false,
    val searchQuery: String = "",
    val users: List<UserSummary> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val groupInvites: List<GroupInviteItem> = emptyList(),
    val groupCandidateResults: List<UserSummary> = emptyList(),
    val expandedGroupIds: Set<Long> = emptySet(),
    val activeGroup: GroupSummary? = null,
    val activeGroupMembers: List<GroupMemberItem> = emptyList(),
    val groupAuditLogs: List<GroupAuditLogItem> = emptyList(),
    val pinnedChats: Set<String> = emptySet(),
    val hiddenChats: Set<String> = emptySet(),
    val hiddenChatPin: String = "",
    val workspaceItems: List<WorkspaceItem> = emptyList(),
    val marketplaceListings: List<MarketplaceListing> = emptyList(),
    val blockedUsers: List<BlockedUser> = emptyList(),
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

    private val prefs = SecurePrefs(application, "safemess_prefs")
    private val crypto = E2eeCryptoManager(application)
    private val api = SafeMessApi()
    private val cacheStore = LocalCacheStore(application)

    private val _uiState = MutableStateFlow(
        SafeMessUiState(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            serverUrl = run {
                val saved = prefs.getString("server_url", null)?.trim()
                val cleartextDisallowed = !BuildConfig.DEBUG && saved?.startsWith("http://") == true
                if (saved.isNullOrBlank() ||
                    cleartextDisallowed ||
                    saved.trimEnd('/') == LEGACY_SERVER_URL ||
                    saved.contains("trycloudflare.com")
                ) {
                    prefs.edit().putString("server_url", DEFAULT_SERVER_URL).apply()
                    DEFAULT_SERVER_URL
                } else {
                    saved
                }
            },
            notificationsEnabled = prefs.getBoolean("notifications_enabled", true),
            dataSaverEnabled = prefs.getBoolean("data_saver_enabled", true),
            showOnlineStatus = prefs.getBoolean("show_online_status", true),
            appLockEnabled = !prefs.getString("app_lock_pin_hash", null).isNullOrBlank(),
            biometricLockEnabled = prefs.getBoolean("app_lock_bio", false),
            canUseBiometrics = AppLockHelper.canUseBiometrics(application)
        )
    )
    val uiState: StateFlow<SafeMessUiState> = _uiState.asStateFlow()

    private var authToken: String = ""
    private var identity: StoredIdentity? = null
    private var sharedSecret: SecretKeySpec? = null
    private val peerCryptoCache = mutableMapOf<String, Pair<SecretKeySpec, String>>()
    private var activeGroupRawKey: ByteArray? = null
    private var fallbackConfig: FallbackConfig? = null
    private var webSocket: WebSocket? = null
    private var isWsConnecting: Boolean = false
    private var activeWsParams: Triple<String, String, String>? = null
    private var supabaseWs: WebSocket? = null
    private var supabaseHeartbeatJob: Job? = null
    private var instaboxProbeJob: Job? = null
    private var isAppForeground: Boolean = true
    private var reconnectJob: Job? = null
    private var reconnectDelayMs: Long = 1500L
    private var unreachableBannerJob: Job? = null
    private var googlePollJob: Job? = null
    private var googlePollWakeup: CompletableDeferred<Unit>? = null
    private var pendingGoogleTicket: String? = null
    private var pendingGoogleIsLink: Boolean = false
    private var pendingGoogleServerUrl: String? = null
    private var pendingGoogleExpiresAtWallMs: Long = 0L
    private var lastUsersRefreshAtMs: Long = 0L
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var ignoreNextBackgroundLock: Boolean = false
    private var expirySweepJob: Job? = null

    companion object {
        private const val NOTIF_CHANNEL_ID = "safemess_messages"
        private const val CONNECTION_BANNER_DELAY_MS = 15_000L
        private val HANDLE_REGEX = Regex("^[a-z0-9][a-z0-9._]{1,28}[a-z0-9]$")

        fun normalizeHandle(raw: String): String =
            raw.trim().trimStart('@').lowercase()

        fun isValidHandle(handle: String): Boolean =
            HANDLE_REGEX.matches(handle) && !handle.contains("..")
    }

    init {
        createNotificationChannel()
        registerNetworkCallback()
        restoreSavedSession()
        restorePendingGoogleOAuth()
        startExpirySweep()
        if (BuildConfig.ENABLE_IN_APP_OTA) {
            checkForUpdates(manual = false)
        }
    }

    private fun startExpirySweep() {
        expirySweepJob?.cancel()
        expirySweepJob = viewModelScope.launch {
            while (true) {
                delay(10_000L)
                purgeExpiredLocalMessages()
            }
        }
    }

    private fun purgeExpiredLocalMessages() {
        val current = _uiState.value
        if (current.messages.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val hasExpired = current.messages.any { cacheStore.isBubbleExpired(it, nowMs) }
        if (hasExpired) {
            val filtered = current.messages.filterNot { cacheStore.isBubbleExpired(it, nowMs) }
            _uiState.update { state ->
                if (state.messages.size == current.messages.size) state.copy(messages = filtered) else state
            }
        }
    }

    private fun computeExpiresAtUtc(seconds: Int): String? {
        if (seconds <= 0) return null
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        return fmt.format(java.util.Date(System.currentTimeMillis() + seconds * 1000L))
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    viewModelScope.launch {
                        if (isAppForeground && authToken.isNotBlank()) {
                            if (_uiState.value.isFallbackActive) {
                                if (api.isServerHealthy(_uiState.value.serverUrl)) {
                                    recoverToPrimaryInstabox()
                                }
                            } else if (!_uiState.value.wsConnected) {
                                reconnectDelayMs = 1500L
                                connectWs(_uiState.value.serverUrl, _uiState.value.username, authToken)
                                refreshUsers(silent = true)
                            }
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun scheduleUnreachableBannerIfNeeded() {
        if (_uiState.value.wsConnected || _uiState.value.isFallbackActive || _uiState.value.showConnectionBanner) return
        if (unreachableBannerJob?.isActive == true) return
        unreachableBannerJob = viewModelScope.launch {
            delay(CONNECTION_BANNER_DELAY_MS)
            if (isAppForeground && authToken.isNotBlank() && !_uiState.value.wsConnected && !_uiState.value.isFallbackActive) {
                _uiState.update { it.copy(showConnectionBanner = true) }
            }
        }
    }

    private fun markServerContacted() {
        unreachableBannerJob?.cancel()
        unreachableBannerJob = null
        _uiState.update { it.copy(showConnectionBanner = false) }
    }

    fun retryConnection() {
        val state = _uiState.value
        if (authToken.isBlank() || state.username.isBlank()) return
        reconnectDelayMs = 1500L
        if (state.isFallbackActive) {
            viewModelScope.launch {
                if (api.isServerHealthy(state.serverUrl)) {
                    recoverToPrimaryInstabox()
                } else {
                    refreshUsers(silent = false)
                }
            }
            return
        }
        connectWs(state.serverUrl, state.username, authToken, force = true)
        refreshUsers(silent = true)
    }

    private fun persistFallbackConfig(cfg: FallbackConfig?) {
        if (cfg != null && cfg.enabled) {
            fallbackConfig = cfg
            prefs.edit().putString("fallback_config", cfg.toJsonString()).apply()
        }
    }

    private fun loadStoredFallbackConfig(): FallbackConfig? {
        return fallbackConfig ?: FallbackConfig.fromJsonString(prefs.getString("fallback_config", null))?.also {
            fallbackConfig = it
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (!BuildConfig.ENABLE_IN_APP_OTA) return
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
        if (!BuildConfig.ENABLE_IN_APP_OTA) return
        val update = _uiState.value.availableUpdate ?: return
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        val app = getApplication<Application>()

        if (!app.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${app.packageName}".toUri()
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
            if (pendingGoogleTicket != null) {
                startOrResumeGooglePolling(immediate = true)
            }
            if (authToken.isNotBlank()) {
                val st = _uiState.value
                if (st.isFallbackActive) {
                    viewModelScope.launch {
                        if (api.isServerHealthy(st.serverUrl)) {
                            recoverToPrimaryInstabox()
                        } else {
                            startSupabaseFallback()
                        }
                    }
                } else {
                    connectWs(st.serverUrl, st.username, authToken)
                    refreshUsers(silent = true)
                    syncActiveConversationQuietly()
                }
            }
        } else {
            if (ignoreNextBackgroundLock) {
                ignoreNextBackgroundLock = false
            } else if (authToken.isNotBlank() && _uiState.value.appLockEnabled) {
                _uiState.update { it.copy(isAppLocked = true, appLockError = null) }
            }
            if (authToken.isNotBlank() && _uiState.value.notificationsEnabled) {
                reconnectJob?.cancel()
                unreachableBannerJob?.cancel()
                unreachableBannerJob = null
                stopSupabaseFallback(clearState = false)
                val prev = webSocket
                webSocket = null
                activeWsParams = null
                isWsConnecting = false
                prev?.close(1000, "Moved to background")
                _uiState.update { it.copy(wsConnected = false, showConnectionBanner = false) }
                runCatching {
                    ContextCompat.startForegroundService(
                        app,
                        Intent(app, SafeMessNotificationService::class.java)
                    )
                }
            }
        }
    }

    private fun createNotificationChannel() {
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

        val savedHandle = prefs.getString("auth_handle", savedUser) ?: savedUser
        val savedDisplayName = prefs.getString("auth_display_name", "") ?: ""
        loadStoredFallbackConfig()
        val localId = runCatching { crypto.ensureUserKeyPair(savedUser) }.getOrNull()
        if (localId != null) {
            identity = localId
            authToken = savedToken
            sharedSecret = null
            val lockOnRestore = !prefs.getString("app_lock_pin_hash", null).isNullOrBlank()
            val (loadedHidden, loadedPin) = loadHiddenChatsAndPin(savedUser)
            _uiState.update {
                it.copy(
                    screen = AppScreen.PEOPLE,
                    username = savedUser,
                    myHandle = savedHandle,
                    displayName = savedDisplayName,
                    myFingerprint = localId.fingerprint,
                    isAppLocked = lockOnRestore,
                    pinnedChats = loadPinnedChats(savedUser),
                    hiddenChats = loadedHidden,
                    hiddenChatPin = loadedPin
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                val cachedDir = cacheStore.loadUsersAndPreviews(savedUser)
                if (cachedDir != null && _uiState.value.users.isEmpty()) {
                    _uiState.update { cur ->
                        if (cur.users.isEmpty()) cur.copy(users = cachedDir.first, chatPreviews = cachedDir.second) else cur
                    }
                }
            }
            connectWs(serverUrl, savedUser, savedToken)
            refreshUsers(silent = true)
        }

        viewModelScope.launch {
            try {
                val me = api.getSessionMe(serverUrl, savedToken)
                if (me == null) {
                    prefs.edit()
            .remove("auth_token")
            .remove("auth_username")
            .remove("auth_handle")
            .remove("auth_display_name")
            .remove("auth_uid")
            .remove("fallback_config")
            .remove("show_online_status")
            .remove("app_lock_pin_salt")
            .remove("app_lock_pin_hash")
            .remove("app_lock_bio")
            .apply()
                    fallbackConfig = null
                    stopSupabaseFallback(clearState = true)
                    val prev = webSocket
                    webSocket = null
                    activeWsParams = null
                    isWsConnecting = false
                    prev?.close(1000, "Session expired")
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
                persistFallbackConfig(me.fallback)
                val resolvedHandle = me.handle.ifBlank { me.username }
                prefs.edit()
                    .putString("auth_handle", resolvedHandle)
                    .putString("auth_display_name", me.displayName)
                    .putBoolean("show_online_status", me.showOnlineStatus)
                    .apply()

                _uiState.update {
                    it.copy(
                        screen = AppScreen.PEOPLE,
                        username = me.username,
                        myHandle = resolvedHandle,
                        displayName = me.displayName,
                        avatar = me.avatar,
                        myFingerprint = id.fingerprint,
                        showOnlineStatus = me.showOnlineStatus
                    )
                }
                refreshGoogleLinkStatus()
                if (localId == null) {
                    connectWs(serverUrl, me.username, savedToken)
                    refreshUsers(silent = true)
                }
                refreshGroups()
            } catch (_: Exception) {
                if (loadStoredFallbackConfig() != null && !api.isServerHealthy(serverUrl)) {
                    startSupabaseFallback()
                    refreshUsers(silent = true)
                }
            }
        }
    }

    fun updateServerUrl(url: String) {
        val raw = url.trim().trimEnd('/')
        val resolved = when {
            raw.isBlank() -> DEFAULT_SERVER_URL
            raw.startsWith("https://") -> raw
            BuildConfig.DEBUG && raw.startsWith("http://") -> raw
            !raw.contains("://") -> "https://$raw"
            else -> {
                setError("Release builds require an https:// server URL.")
                return
            }
        }
        prefs.edit().putString("server_url", resolved).apply()
        _uiState.update { it.copy(serverUrl = resolved) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    private var fullContactsCache: List<UserSummary> = emptyList()

    fun updateSearchQuery(query: String) {
        val state = _uiState.value
        val trimmed = query.trim()
        val isPinMatch = state.hiddenChatPin.isNotBlank() && trimmed == state.hiddenChatPin
        if (isPinMatch) {
            _uiState.update { cur ->
                val mergedUsers = if (fullContactsCache.isNotEmpty()) {
                    (cur.users + fullContactsCache).distinctBy { it.username }
                } else {
                    cur.users
                }
                cur.copy(
                    screen = AppScreen.HIDDEN_CHATS,
                    searchQuery = "",
                    users = mergedUsers
                )
            }
            return
        }
        _uiState.update { it.copy(searchQuery = query) }
        refreshUsers()
    }

    fun closeHiddenChatsVault() {
        _uiState.update { it.copy(screen = AppScreen.PEOPLE, searchQuery = "") }
    }

    fun getHiddenUserList(): List<UserSummary> {
        val state = _uiState.value
        val pool = (state.users + fullContactsCache).distinctBy { it.username }
        return pool.filter { it.username in state.hiddenChats }
    }

    fun changeHiddenChatsPin(newPin: String) {
        val state = _uiState.value
        val cleaned = newPin.filter { it.isDigit() }
        if (state.username.isBlank() || cleaned.length < 2) {
            setError("PIN must be at least 2 digits")
            return
        }
        saveHiddenChatsAndPin(state.username, state.hiddenChats, cleaned)
        _uiState.update { it.copy(hiddenChatPin = cleaned, statusMessage = "Hidden chats PIN updated.", isError = false) }
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("data_saver_enabled", enabled).apply()
        _uiState.update { it.copy(dataSaverEnabled = enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("notifications_enabled", enabled).apply()
        _uiState.update { it.copy(notificationsEnabled = enabled) }
    }

    fun suppressNextAppLock() {
        ignoreNextBackgroundLock = true
    }

    fun lockAppNow() {
        if (_uiState.value.appLockEnabled) {
            _uiState.update { it.copy(isAppLocked = true, appLockError = null) }
        }
    }

    fun enableAppLock(pin: String, enableBiometrics: Boolean): Boolean {
        val cleaned = pin.trim()
        if (cleaned.length !in 4..12 || !cleaned.all { it.isDigit() }) {
            setError("PIN must be 4 to 12 digits.")
            return false
        }
        val salt = AppLockHelper.generateSalt()
        val hash = AppLockHelper.hashPin(cleaned, salt)
        val canBio = AppLockHelper.canUseBiometrics(getApplication())
        val bio = enableBiometrics && canBio
        prefs.edit()
            .putString("app_lock_pin_salt", salt)
            .putString("app_lock_pin_hash", hash)
            .putBoolean("app_lock_bio", bio)
            .apply()
        _uiState.update {
            it.copy(
                appLockEnabled = true,
                biometricLockEnabled = bio,
                canUseBiometrics = canBio,
                isAppLocked = false,
                appLockError = null,
                statusMessage = "App Lock enabled.",
                isError = false
            )
        }
        return true
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        val canBio = AppLockHelper.canUseBiometrics(getApplication())
        if (enabled && !canBio) {
            setError("Biometric authentication is not enrolled on this device.")
            return
        }
        prefs.edit().putBoolean("app_lock_bio", enabled).apply()
        _uiState.update {
            it.copy(
                biometricLockEnabled = enabled,
                canUseBiometrics = canBio,
                statusMessage = if (enabled) "Biometric unlock enabled." else "Biometric unlock disabled.",
                isError = false
            )
        }
    }

    fun disableAppLock() {
        prefs.edit()
            .remove("app_lock_pin_salt")
            .remove("app_lock_pin_hash")
            .remove("app_lock_bio")
            .apply()
        _uiState.update {
            it.copy(
                appLockEnabled = false,
                biometricLockEnabled = false,
                isAppLocked = false,
                appLockError = null,
                statusMessage = "App Lock disabled.",
                isError = false
            )
        }
    }

    fun verifyPinAndUnlock(pin: String) {
        val salt = prefs.getString("app_lock_pin_salt", null).orEmpty()
        val hash = prefs.getString("app_lock_pin_hash", null).orEmpty()
        if (salt.isBlank() || hash.isBlank()) {
            _uiState.update { it.copy(isAppLocked = false, appLockError = null) }
            return
        }
        if (AppLockHelper.verifyPin(pin.trim(), salt, hash)) {
            _uiState.update { it.copy(isAppLocked = false, appLockError = null) }
        } else {
            _uiState.update { it.copy(appLockError = "Incorrect PIN. Please try again.") }
        }
    }

    fun promptBiometricUnlock(activity: Activity): CancellationSignal? {
        return AppLockHelper.promptBiometricUnlock(
            activity = activity,
            title = "Unlock safeMess",
            subtitle = "Confirm your biometric identity to access encrypted chats",
            onSuccess = {
                _uiState.update { it.copy(isAppLocked = false, appLockError = null) }
            },
            onError = { msg ->
                _uiState.update { it.copy(appLockError = msg) }
            }
        )
    }

    fun setShowOnlineStatus(enabled: Boolean) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        val prev = state.showOnlineStatus
        prefs.edit().putBoolean("show_online_status", enabled).apply()
        _uiState.update { it.copy(showOnlineStatus = enabled) }
        viewModelScope.launch {
            try {
                val saved = api.updateOnlinePrivacy(state.serverUrl, authToken, enabled)
                prefs.edit().putBoolean("show_online_status", saved).apply()
                _uiState.update {
                    it.copy(
                        showOnlineStatus = saved,
                        statusMessage = if (saved) "Online status is visible." else "Online status hidden.",
                        isError = false
                    )
                }
            } catch (e: Exception) {
                prefs.edit().putBoolean("show_online_status", prev).apply()
                _uiState.update { it.copy(showOnlineStatus = prev) }
                setError(e.message ?: "Could not update online privacy")
            }
        }
    }

    fun setDisappearTimer(seconds: Int) {
        val state = _uiState.value
        if (state.username.isBlank() || state.peerUsername.isBlank()) return
        val normalized = if (seconds > 0) seconds else 0
        cacheStore.saveDisappearTimer(state.username, state.peerUsername, normalized)
        _uiState.update { it.copy(disappearTimerSecs = normalized) }
    }

    fun loadScheduledMessages(peer: String) {
        val state = _uiState.value
        if (authToken.isBlank() || peer.isBlank() || state.isFallbackActive) return
        viewModelScope.launch {
            val rawList = runCatching { api.listScheduledMessages(state.serverUrl, authToken, peer) }.getOrDefault(emptyList())
            val secret = sharedSecret
            val items = rawList.map { item ->
                val preview = if (secret != null) {
                    runCatching {
                        val plain = crypto.decrypt(secret, item.ciphertext, item.iv)
                        val b = buildBubbleFromPlaintext(0L, "sched_${item.id}", item.sender, plain, item.scheduledFor, false, item.iv)
                        b.text.ifBlank { b.fileName ?: "Attachment" }
                    }.getOrDefault("[Encrypted]")
                } else "[Encrypted]"
                ScheduledBubble(id = item.id, preview = preview, scheduledFor = item.scheduledFor)
            }
            _uiState.update { cur ->
                if (cur.peerUsername == peer) cur.copy(scheduledMessages = items) else cur
            }
        }
    }

    fun scheduleMessage(plaintext: String, scheduledForMillis: Long) {
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        val secret = sharedSecret ?: return setError("Shared secret not derived.")
        if (state.isFallbackActive) {
            setError("Scheduling requires primary server connection.")
            return
        }
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val scheduledIso = fmt.format(java.util.Date(scheduledForMillis))
        val activeGrp = state.activeGroup
        if (activeGrp != null) {
            viewModelScope.launch {
                try {
                    val encrypted = crypto.encrypt(secret, trimmed)
                    val replyId = state.replyingToBubble?.id?.takeIf { it > 0L }
                    val sentMsg = api.sendGroupMessage(
                        baseUrl = state.serverUrl,
                        token = authToken,
                        groupId = activeGrp.id,
                        ciphertext = encrypted.ciphertext,
                        iv = encrypted.iv,
                        isMedia = false,
                        replyToId = replyId,
                        expiresInSeconds = state.disappearTimerSecs.takeIf { it > 0 }
                    )
                    val localBubble = ChatBubble(
                        id = sentMsg.id,
                        localKey = "grp_${sentMsg.id}",
                        sender = state.username,
                        text = trimmed,
                        timestamp = sentMsg.timestamp.ifBlank { "Just now" },
                        iv = encrypted.iv,
                        replyToId = replyId,
                        expiresAt = sentMsg.expiresAt
                    )
                    _uiState.update { cur ->
                        val dup = cur.messages.any { it.id == sentMsg.id || it.iv == encrypted.iv }
                        cur.copy(replyingToBubble = null, messages = if (dup) cur.messages else cur.messages + localBubble)
                    }
                } catch (e: Exception) {
                    setError(e.message ?: "Group send failed")
                }
            }
            return
        }

        val disappearSecs = state.disappearTimerSecs.takeIf { it > 0 }
        val replyId = state.replyingToBubble?.id?.takeIf { it > 0L }

        viewModelScope.launch {
            try {
                val encrypted = crypto.encrypt(secret, trimmed)
                api.scheduleMessage(
                    baseUrl = state.serverUrl,
                    token = authToken,
                    recipient = state.peerUsername,
                    ciphertext = encrypted.ciphertext,
                    iv = encrypted.iv,
                    isMedia = false,
                    replyToId = replyId,
                    expiresInSeconds = disappearSecs,
                    scheduledForUtcIso = scheduledIso
                )
                _uiState.update {
                    it.copy(
                        replyingToBubble = null,
                        statusMessage = "Message scheduled!",
                        isError = false
                    )
                }
                loadScheduledMessages(state.peerUsername)
            } catch (e: Exception) {
                setError(e.message ?: "Failed to schedule message")
            }
        }
    }

    fun cancelScheduledMessage(scheduledId: Long) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            val ok = runCatching { api.cancelScheduledMessage(state.serverUrl, authToken, scheduledId) }.getOrDefault(false)
            if (ok) {
                _uiState.update { cur ->
                    cur.copy(
                        scheduledMessages = cur.scheduledMessages.filterNot { it.id == scheduledId },
                        statusMessage = "Scheduled message cancelled.",
                        isError = false
                    )
                }
            } else {
                setError("Could not cancel scheduled message")
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null, isError = false) }
    }

    suspend fun googleSignInEnabled(serverUrl: String): Boolean =
        runCatching { api.googleSignInEnabled(serverUrl) }.getOrDefault(false)

    private suspend fun finishAuthenticatedSession(
        serverUrl: String,
        result: AuthResult,
        resolvedIdentity: StoredIdentity,
        statusLabel: String
    ) {
        identity = resolvedIdentity
        authToken = result.token
        sharedSecret = null
        persistFallbackConfig(result.fallback)

        val resolvedHandle = result.handle.ifBlank { result.username }
        prefs.edit()
            .putString("auth_token", result.token)
            .putString("auth_username", result.username)
            .putString("auth_handle", resolvedHandle)
            .putString("auth_display_name", result.displayName)
            .putBoolean("show_online_status", result.showOnlineStatus)
            .remove("auth_uid")
            .apply()

                val (loadedHidden, loadedPin) = loadHiddenChatsAndPin(result.username)
                _uiState.update {
            it.copy(
                screen = AppScreen.PEOPLE,
                serverUrl = serverUrl,
                username = result.username,
                myHandle = resolvedHandle,
                displayName = result.displayName,
                avatar = result.avatar,
                myFingerprint = resolvedIdentity.fingerprint,
                showOnlineStatus = result.showOnlineStatus,
                isAppLocked = false,
                appLockError = null,
                pendingGoogleSignup = null,
                pendingGoogleKeyUnlock = null,
                pinnedChats = loadPinnedChats(result.username),
                hiddenChats = loadedHidden,
                hiddenChatPin = loadedPin,
                isBusy = false,
                statusMessage = statusLabel
            )
        }

        refreshGoogleLinkStatus()
        connectWs(serverUrl, result.username, result.token)
        refreshUsers(silent = true)
        refreshGroups()
        refreshBlockedUsers(silent = true)
    }

    fun consumePendingOAuthBrowserUrl() {
        _uiState.update { it.copy(pendingOAuthBrowserUrl = null) }
    }

    private fun savePendingGoogleOAuth(ticket: String?, isLink: Boolean, serverUrl: String, expiresAtWallMs: Long) {
        pendingGoogleTicket = ticket
        pendingGoogleIsLink = isLink
        pendingGoogleServerUrl = serverUrl
        pendingGoogleExpiresAtWallMs = expiresAtWallMs
        prefs.edit().apply {
            if (ticket.isNullOrBlank()) {
                remove("pending_google_ticket")
                remove("pending_google_is_link")
                remove("pending_google_server_url")
                remove("pending_google_expires_wall_ms")
            } else {
                putString("pending_google_ticket", ticket)
                putBoolean("pending_google_is_link", isLink)
                putString("pending_google_server_url", serverUrl)
                putLong("pending_google_expires_wall_ms", expiresAtWallMs)
            }
        }.apply()
    }

    private fun clearPendingGoogleOAuth(cancelJob: Boolean = true) {
        if (cancelJob) {
            googlePollJob?.cancel()
            googlePollJob = null
        }
        googlePollWakeup?.complete(Unit)
        googlePollWakeup = null
        savePendingGoogleOAuth(null, false, "", 0L)
    }

    private fun restorePendingGoogleOAuth() {
        val ticket = prefs.getString("pending_google_ticket", null)?.takeIf { it.isNotBlank() } ?: return
        val expires = prefs.getLong("pending_google_expires_wall_ms", 0L)
        if (System.currentTimeMillis() >= expires) {
            clearPendingGoogleOAuth()
            return
        }
        pendingGoogleTicket = ticket
        pendingGoogleIsLink = prefs.getBoolean("pending_google_is_link", false)
        pendingGoogleServerUrl = prefs.getString("pending_google_server_url", null) ?: _uiState.value.serverUrl
        pendingGoogleExpiresAtWallMs = expires
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        startOrResumeGooglePolling(immediate = true)
    }

    fun onGoogleOAuthDeepLink(uri: Uri) {
        if (pendingGoogleTicket == null) {
            restorePendingGoogleOAuth()
        }
        if (pendingGoogleTicket != null) {
            startOrResumeGooglePolling(immediate = true)
        } else if (uri.getQueryParameter("status") == "error") {
            setError("Google sign-in could not be completed.")
        }
    }

    private fun startOrResumeGooglePolling(immediate: Boolean = false) {
        val ticket = pendingGoogleTicket ?: return
        val serverUrl = (pendingGoogleServerUrl ?: _uiState.value.serverUrl).trim().trimEnd('/')
        val isLink = pendingGoogleIsLink
        val expiresWall = pendingGoogleExpiresAtWallMs
        if (googlePollJob?.isActive == true) {
            if (immediate) {
                googlePollWakeup?.complete(Unit)
            }
            return
        }
        googlePollJob = viewModelScope.launch {
            while (pendingGoogleTicket == ticket && System.currentTimeMillis() < expiresWall) {
                try {
                    if (isLink) {
                        if (authToken.isBlank()) {
                            clearPendingGoogleOAuth(cancelJob = false)
                            _uiState.update { it.copy(isBusy = false) }
                            return@launch
                        }
                        val done = api.pollGoogleLinkOnce(serverUrl, authToken, ticket)
                        if (done) {
                            clearPendingGoogleOAuth(cancelJob = false)
                            _uiState.update {
                                it.copy(
                                    isBusy = false,
                                    googleLinked = true,
                                    statusMessage = "Google account linked.",
                                    isError = false
                                )
                            }
                            return@launch
                        }
                    } else {
                        when (val step = api.pollGoogleSignInOnce(serverUrl, ticket)) {
                            GooglePollStep.Pending -> Unit
                            is GooglePollStep.Outcome -> {
                                clearPendingGoogleOAuth(cancelJob = false)
                                when (val outcome = step.value) {
                                    is GoogleAuthOutcome.SignupRequired -> {
                                        _uiState.update {
                                            it.copy(isBusy = false, pendingGoogleSignup = outcome)
                                        }
                                    }
                                    is GoogleAuthOutcome.Success -> {
                                        val result = outcome.auth
                                        val existing = crypto.getStoredIdentityIfMatches(result.username, result.publicKey)
                                        if (existing != null) {
                                            finishAuthenticatedSession(serverUrl, result, existing, "Signed in with Google.")
                                        } else if (result.encryptedPrivateKey.isNotEmpty() && result.keySalt.isNotEmpty() && result.keyIv.isNotEmpty()) {
                                            _uiState.update {
                                                it.copy(isBusy = false, pendingGoogleKeyUnlock = result)
                                            }
                                        } else {
                                            throw IllegalStateException("Sign in with your SafeMess password once to set up your key backup.")
                                        }
                                    }
                                }
                                return@launch
                            }
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (httpErr: ApiHttpException) {
                    if (httpErr.statusCode in 400..499) {
                        clearPendingGoogleOAuth(cancelJob = false)
                        setError(httpErr.message ?: "Google verification failed")
                        return@launch
                    }
                } catch (e: Exception) {
                    // Android 15/16 restricts background sockets while browser is active; keep waiting for foreground resume.
                    if (e !is java.io.IOException && isAppForeground) {
                        clearPendingGoogleOAuth(cancelJob = false)
                        setError(e.message ?: "Google verification failed")
                        return@launch
                    }
                }
                val wakeup = CompletableDeferred<Unit>()
                googlePollWakeup = wakeup
                kotlinx.coroutines.withTimeoutOrNull(1500) { wakeup.await() }
            }
            if (pendingGoogleTicket == ticket) {
                clearPendingGoogleOAuth(cancelJob = false)
                setError("Google verification expired.")
            }
        }
    }

    fun startGoogleAuth() {
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (!serverUrl.startsWith("http://") && !serverUrl.startsWith("https://")) {
            setError("Server URL must start with https:// or http://")
            return
        }
        clearPendingGoogleOAuth()
        prefs.edit().putString("server_url", serverUrl).apply()
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }

        viewModelScope.launch {
            try {
                val (ticket, url) = api.startGoogleSignIn(serverUrl)
                savePendingGoogleOAuth(ticket, false, serverUrl, System.currentTimeMillis() + 300_000L)
                _uiState.update { it.copy(pendingOAuthBrowserUrl = url) }
                startOrResumeGooglePolling(immediate = true)
            } catch (e: Exception) {
                clearPendingGoogleOAuth()
                setError(e.message ?: "Google sign-in failed")
            }
        }
    }

    fun completeGoogleSignup(usernameInput: String, password: String) {
        val pending = _uiState.value.pendingGoogleSignup ?: return
        val username = normalizeHandle(usernameInput)
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (!isValidHandle(username)) {
            setError("Username must be 3-30 chars (lowercase letters, numbers, . or _).")
            return
        }
        if (password.length < 8) {
            setError("Password must be at least 8 characters.")
            return
        }
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                val created = crypto.ensureUserKeyPair(username)
                val wrapped = crypto.wrapPrivateKey(created.keyPair.private, password)
                val result = api.completeGoogleSignup(
                    baseUrl = serverUrl,
                    ticket = pending.ticket,
                    username = username,
                    password = password,
                    publicKey = created.publicKeyBase64,
                    encryptedPrivateKey = wrapped.encryptedPrivateKey,
                    keySalt = wrapped.keySalt,
                    keyIv = wrapped.keyIv
                )
                finishAuthenticatedSession(serverUrl, result, created, "Google account created.")
            } catch (e: Exception) {
                setError(e.message ?: "Could not complete Google sign-up")
            }
        }
    }

    fun unlockGoogleKeys(password: String) {
        val pending = _uiState.value.pendingGoogleKeyUnlock ?: return
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (password.length < 8) {
            setError("Password must be at least 8 characters.")
            return
        }
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                val unwrapped = crypto.unwrapAndStoreIdentity(
                    pending.username,
                    pending.encryptedPrivateKey,
                    pending.keySalt,
                    pending.keyIv,
                    pending.publicKey,
                    password
                )
                finishAuthenticatedSession(serverUrl, pending, unwrapped, "Signed in with Google.")
            } catch (e: Exception) {
                setError(e.message ?: "Incorrect backup password")
            }
        }
    }

    fun dismissPendingGoogleFlow() {
        clearPendingGoogleOAuth()
        _uiState.update { it.copy(pendingGoogleSignup = null, pendingGoogleKeyUnlock = null, pendingOAuthBrowserUrl = null, isBusy = false) }
    }

    fun refreshGoogleLinkStatus() {
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (authToken.isBlank()) return
        viewModelScope.launch {
            val (enabled, linked) = runCatching { api.getGoogleLinkStatus(serverUrl, authToken) }.getOrDefault(false to false)
            _uiState.update { it.copy(googleEnabled = enabled, googleLinked = linked) }
        }
    }

    fun linkGoogleAccount() {
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (authToken.isBlank()) return
        clearPendingGoogleOAuth()
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                val (ticket, url) = api.startGoogleLink(serverUrl, authToken)
                savePendingGoogleOAuth(ticket, true, serverUrl, System.currentTimeMillis() + 300_000L)
                _uiState.update { it.copy(pendingOAuthBrowserUrl = url) }
                startOrResumeGooglePolling(immediate = true)
            } catch (e: Exception) {
                clearPendingGoogleOAuth()
                setError(e.message ?: "Failed to link Google account")
            }
        }
    }

    fun unlinkGoogleAccount() {
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        if (authToken.isBlank()) return
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                api.unlinkGoogle(serverUrl, authToken)
                _uiState.update {
                    it.copy(isBusy = false, googleLinked = false, statusMessage = "Google account unlinked.", isError = false)
                }
            } catch (e: Exception) {
                setError(e.message ?: "Failed to unlink Google account")
            }
        }
    }

    fun authenticate(
        usernameInput: String,
        password: String,
        isRegister: Boolean,
        pendingAvatarDataUrl: String? = null
    ) {
        val username = normalizeHandle(usernameInput)
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')

        if (!isValidHandle(username)) {
            setError("Username must be 3-30 chars (lowercase letters, numbers, . or _).")
            return
        }
        if (password.length < 8) {
            setError("Password must be at least 8 characters.")
            return
        }
        if (if (BuildConfig.DEBUG) (!serverUrl.startsWith("https://") && !serverUrl.startsWith("http://")) else !serverUrl.startsWith("https://")) {
            setError("Server URL must start with https://")
            return
        }

        prefs.edit().putString("server_url", serverUrl).apply()
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }

        viewModelScope.launch {
            try {
                val result: AuthResult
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
                    result = api.login(serverUrl, username, password)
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

                val effectiveResult = if (isRegister && !pendingAvatarDataUrl.isNullOrBlank()) {
                    runCatching {
                        api.updateAvatar(serverUrl, result.token, pendingAvatarDataUrl)
                        result.copy(avatar = pendingAvatarDataUrl)
                    }.getOrDefault(result)
                } else {
                    result
                }

                finishAuthenticatedSession(
                    serverUrl,
                    effectiveResult,
                    resolvedIdentity,
                    if (isRegister) "Account created." else "Signed in."
                )
            } catch (e: Exception) {
                setError(e.message ?: "Authentication failed")
            }
        }
    }

    fun updateProfilePicture(uri: Uri) {
        val state = _uiState.value
        if (authToken.isBlank()) return

        viewModelScope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) {
                    MediaAttachmentHelper.loadEditableAvatarBitmap(getApplication<Application>().contentResolver, uri)
                } ?: throw IllegalStateException("Invalid image file")
                val dataUrl = try {
                    withContext(Dispatchers.Default) {
                        MediaAttachmentHelper.renderEditedAvatarDataUrl(
                            source = bmp,
                            zoom = 1f,
                            offsetXRatio = 0f,
                            offsetYRatio = 0f,
                            rotationDeg = 0,
                            brightness = 0f,
                            contrast = 1f,
                            saturation = 1f
                        )
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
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

    fun updateProfilePictureDataUrl(dataUrl: String) {
        val state = _uiState.value
        if (authToken.isBlank() || dataUrl.isBlank()) return
        viewModelScope.launch {
            try {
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
        if (currentPassword.isEmpty() || newPassword.length < 8) {
            setError("New password must be at least 8 characters.")
            return
        }

        viewModelScope.launch {
            try {
                val wrapped = crypto.wrapPrivateKey(id.keyPair.private, newPassword)
                val (newTok, newFb) = api.changePassword(
                    state.serverUrl,
                    authToken,
                    currentPassword,
                    newPassword,
                    wrapped.encryptedPrivateKey,
                    wrapped.keySalt,
                    wrapped.keyIv
                )
                if (!newTok.isNullOrBlank()) {
                    authToken = newTok
                    prefs.edit().putString("auth_token", newTok).apply()
                }
                if (newFb != null) persistFallbackConfig(newFb)
                _uiState.update {
                    it.copy(statusMessage = "Password updated & key backup re-wrapped!", isError = false)
                }
            } catch (e: Exception) {
                setError(e.message ?: "Password change failed")
            }
        }
    }

    fun updateHandleProfile(handleInput: String, displayNameInput: String) {
        if (authToken.isBlank()) return
        val state = _uiState.value
        val cleanedHandle = normalizeHandle(handleInput)
        if (cleanedHandle.isNotBlank() && !isValidHandle(cleanedHandle)) {
            setError("Handle must be 3-30 chars (lowercase letters, numbers, . or _).")
            return
        }
        val cleanedDisplay = displayNameInput.trim()
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                val (savedHandle, savedDisplay) = api.updateHandleProfile(
                    state.serverUrl,
                    authToken,
                    cleanedHandle.ifBlank { null },
                    cleanedDisplay
                )
                val finalHandle = savedHandle.ifBlank { state.myHandle }
                prefs.edit()
                    .putString("auth_handle", finalHandle)
                    .putString("auth_display_name", savedDisplay)
                    .apply()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        myHandle = finalHandle,
                        displayName = savedDisplay,
                        statusMessage = "Profile updated (@$finalHandle)",
                        isError = false
                    )
                }
            } catch (e: Exception) {
                setError(e.message ?: "Could not update profile")
            }
        }
    }

    suspend fun checkUsernameAvailability(username: String): Pair<Boolean, String?> {
        val cleaned = normalizeHandle(username)
        if (!isValidHandle(cleaned)) {
            return false to "3-30 chars: a-z, 0-9, . or _; cannot start/end with . or have .."
        }
        return runCatching {
            api.checkUsernameAvailability(_uiState.value.serverUrl, cleaned)
        }.getOrElse { false to "Check unavailable offline" }
    }

    fun refreshBlockedUsers(silent: Boolean = false) {
        if (authToken.isBlank()) return
        val state = _uiState.value
        viewModelScope.launch {
            runCatching {
                api.getBlockedUsers(state.serverUrl, authToken)
            }.onSuccess { list ->
                _uiState.update { it.copy(blockedUsers = list) }
            }.onFailure { err ->
                if (!silent) setError(err.message ?: "Could not load blocked users")
            }
        }
    }

    fun blockPeer(peerUsername: String) {
        val cleaned = peerUsername.trim().lowercase()
        if (authToken.isBlank() || cleaned.isBlank()) return
        val state = _uiState.value
        viewModelScope.launch {
            try {
                api.blockUser(state.serverUrl, authToken, cleaned)
                if (_uiState.value.screen == AppScreen.CHAT && _uiState.value.peerUsername.equals(cleaned, ignoreCase = true)) {
                    backToPeople()
                }
                _uiState.update { cur ->
                    cur.copy(
                        users = cur.users.filterNot { it.username.equals(cleaned, ignoreCase = true) },
                        chatPreviews = cur.chatPreviews.filterKeys { !it.equals(cleaned, ignoreCase = true) },
                        statusMessage = "Blocked @$cleaned",
                        isError = false
                    )
                }
                refreshBlockedUsers(silent = true)
            } catch (e: Exception) {
                setError(e.message ?: "Failed to block @$cleaned")
            }
        }
    }

    fun unblockPeer(peerUsername: String) {
        val cleaned = peerUsername.trim().lowercase()
        if (authToken.isBlank() || cleaned.isBlank()) return
        val state = _uiState.value
        viewModelScope.launch {
            try {
                api.unblockUser(state.serverUrl, authToken, cleaned)
                _uiState.update { cur ->
                    cur.copy(
                        blockedUsers = cur.blockedUsers.filterNot { it.username.equals(cleaned, ignoreCase = true) },
                        statusMessage = "Unblocked @$cleaned",
                        isError = false
                    )
                }
                refreshUsers(silent = true)
            } catch (e: Exception) {
                setError(e.message ?: "Failed to unblock @$cleaned")
            }
        }
    }

    fun reportPeer(peerUsername: String, reason: String, details: String, alsoBlock: Boolean) {
        val cleaned = peerUsername.trim().lowercase()
        if (authToken.isBlank() || cleaned.isBlank()) return
        val state = _uiState.value
        viewModelScope.launch {
            try {
                val wasBlocked = api.reportUser(state.serverUrl, authToken, cleaned, reason, details, alsoBlock)
                if (wasBlocked && _uiState.value.screen == AppScreen.CHAT && _uiState.value.peerUsername.equals(cleaned, ignoreCase = true)) {
                    backToPeople()
                }
                _uiState.update { cur ->
                    cur.copy(
                        users = if (wasBlocked) cur.users.filterNot { it.username.equals(cleaned, ignoreCase = true) } else cur.users,
                        chatPreviews = if (wasBlocked) cur.chatPreviews.filterKeys { !it.equals(cleaned, ignoreCase = true) } else cur.chatPreviews,
                        statusMessage = if (wasBlocked) "Report submitted & @$cleaned blocked." else "Report submitted. Thank you for helping keep safeMess safe.",
                        isError = false
                    )
                }
                if (wasBlocked) refreshBlockedUsers(silent = true)
            } catch (e: Exception) {
                setError(e.message ?: "Failed to submit report")
            }
        }
    }

    fun logoutAllSessions() {
        val state = _uiState.value
        val oldToken = authToken
        viewModelScope.launch {
            if (oldToken.isNotBlank()) {
                runCatching { api.logoutAllSessions(state.serverUrl, oldToken) }
            }
            logout()
            _uiState.update {
                it.copy(statusMessage = "Signed out of all devices.", isError = false)
            }
        }
    }

    fun deleteAccount(password: String) {
        val state = _uiState.value
        val currentToken = authToken
        val currentUser = state.username
        if (currentToken.isBlank() || currentUser.isBlank()) return
        if (password.isBlank()) {
            setError("Enter your password to delete your account.")
            return
        }
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                api.deleteAccount(state.serverUrl, currentToken, password)
                crypto.deleteUserKeyPair(currentUser)
                logout()
                _uiState.update {
                    it.copy(statusMessage = "Account permanently deleted.", isError = false)
                }
            } catch (e: Exception) {
                setError(e.message ?: "Account deletion failed")
            }
        }
    }

    private fun stopSupabaseFallback(clearState: Boolean = true) {
        supabaseHeartbeatJob?.cancel()
        supabaseHeartbeatJob = null
        instaboxProbeJob?.cancel()
        instaboxProbeJob = null
        val prev = supabaseWs
        supabaseWs = null
        prev?.close(1000, "Returned to primary")
        if (clearState) {
            _uiState.update { it.copy(isFallbackActive = false) }
        }
    }

    private fun startSupabaseFallback(): Boolean {
        val cfg = loadStoredFallbackConfig() ?: return false
        if (authToken.isBlank() || !isAppForeground) return false
        if (supabaseWs != null && _uiState.value.isFallbackActive) return true

        unreachableBannerJob?.cancel()
        unreachableBannerJob = null
        _uiState.update {
            it.copy(
                isFallbackActive = true,
                showConnectionBanner = false
            )
        }

        val prev = supabaseWs
        supabaseWs = null
        prev?.close(1000, "Relay reconnect")
        supabaseWs = api.connectSupabaseRealtime(
            cfg = cfg,
            onConnected = { rws ->
                viewModelScope.launch {
                    if (rws !== supabaseWs) return@launch
                    supabaseHeartbeatJob?.cancel()
                    supabaseHeartbeatJob = viewModelScope.launch {
                        var ref = 2
                        while (rws === supabaseWs && _uiState.value.isFallbackActive) {
                            delay(25_000L)
                            if (rws !== supabaseWs) break
                            rws.send(JSONObject().apply {
                                put("topic", "phoenix")
                                put("event", "heartbeat")
                                put("payload", JSONObject())
                                put("ref", (ref++).toString())
                            }.toString())
                        }
                    }
                }
            },
            onMessage = { wireMsg ->
                viewModelScope.launch { handleWsEvent(WsEvent.Message(wireMsg)) }
            },
            onTyping = { sender, typing ->
                viewModelScope.launch { handleWsEvent(WsEvent.Typing(sender, typing)) }
            },
            onDisconnected = { rws, _ ->
                viewModelScope.launch {
                    if (rws !== supabaseWs) return@launch
                    supabaseWs = null
                    supabaseHeartbeatJob?.cancel()
                    if (isAppForeground && authToken.isNotBlank() && _uiState.value.isFallbackActive) {
                        delay(3000L)
                        if (isAppForeground && authToken.isNotBlank() && _uiState.value.isFallbackActive && supabaseWs == null) {
                            startSupabaseFallback()
                        }
                    }
                }
            }
        )

        if (instaboxProbeJob?.isActive != true) {
            instaboxProbeJob = viewModelScope.launch {
                while (isAppForeground && authToken.isNotBlank() && _uiState.value.isFallbackActive) {
                    delay(15_000L)
                    if (!isAppForeground || authToken.isBlank() || !_uiState.value.isFallbackActive) break
                    if (api.isServerHealthy(_uiState.value.serverUrl)) {
                        recoverToPrimaryInstabox()
                        break
                    }
                }
            }
        }
        return true
    }

    private suspend fun recoverToPrimaryInstabox() {
        val state = _uiState.value
        if (authToken.isBlank() || state.username.isBlank()) return
        api.syncFallbackNow(state.serverUrl, authToken)
        stopSupabaseFallback(clearState = true)
        reconnectDelayMs = 1500L
        connectWs(state.serverUrl, state.username, authToken, force = true)
        refreshUsers(silent = true)
        if (state.screen == AppScreen.CHAT && state.peerUsername.isNotBlank()) {
            syncActiveConversationQuietly()
        }
    }

    private fun connectWs(serverUrl: String, username: String, token: String, force: Boolean = false) {
        if (!isAppForeground || authToken.isBlank()) return
        if (_uiState.value.isFallbackActive && !force) return
        val params = Triple(serverUrl, username, token)
        if (!force && activeWsParams == params && (webSocket != null && (_uiState.value.wsConnected || isWsConnecting))) {
            return
        }

        reconnectJob?.cancel()
        val prev = webSocket
        webSocket = null
        activeWsParams = params
        isWsConnecting = true
        prev?.close(1000, "Reconnect")
        scheduleUnreachableBannerIfNeeded()

        webSocket = api.connectWebSocket(
            baseUrl = serverUrl,
            username = username,
            token = token,
            onConnected = { ws ->
                viewModelScope.launch {
                    if (ws !== webSocket) return@launch
                    isWsConnecting = false
                    reconnectDelayMs = 1500L
                    markServerContacted()
                    if (_uiState.value.isFallbackActive) {
                        recoverToPrimaryInstabox()
                        return@launch
                    }
                    _uiState.update {
                        it.copy(
                            wsConnected = true,
                            showConnectionBanner = false
                        )
                    }
                    syncActiveConversationQuietly()
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastUsersRefreshAtMs > 10_000L) {
                        lastUsersRefreshAtMs = now
                        refreshUsers(silent = true)
                    }
                }
            },
            onEvent = { event -> handleWsEvent(event) },
            onDisconnected = { ws, reason ->
                viewModelScope.launch {
                    if (ws !== webSocket) return@launch
                    webSocket = null
                    isWsConnecting = false
                    activeWsParams = null
                    _uiState.update {
                        it.copy(wsConnected = false)
                    }

                    val expectedReasons = setOf(
                        "Replaced by new connection",
                        "Reconnect",
                        "Logout",
                        "Cleared",
                        "Backgrounded",
                        "Moved to background"
                    )
                    if (isAppForeground && authToken.isNotBlank() && reason !in (expectedReasons - "Replaced by new connection")) {
                        if (!api.isServerHealthy(serverUrl) && startSupabaseFallback()) {
                            return@launch
                        }
                        scheduleUnreachableBannerIfNeeded()
                        val waitMs = reconnectDelayMs
                        reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(10_000L)
                        reconnectJob?.cancel()
                        reconnectJob = viewModelScope.launch {
                            delay(waitMs)
                            if (isAppForeground && authToken.isNotBlank() && !_uiState.value.wsConnected && !_uiState.value.isFallbackActive) {
                                connectWs(serverUrl, username, authToken)
                            }
                        }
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
                if (state.isFallbackActive) {
                    val cfg = loadStoredFallbackConfig() ?: return@launch
                    val history = api.relayGetMessages(cfg, state.peerUsername, afterId = 0L)
                    val existing = _uiState.value.messages
                    val seenIvs = existing.mapNotNull { it.iv.takeIf(String::isNotBlank)?.let { iv -> "${it.sender}:$iv" } }.toSet()
                    val fresh = history.filter { "${it.sender}:${it.iv}" !in seenIvs }.map { item ->
                        runCatching {
                            val plain = crypto.decrypt(secret, item.ciphertext, item.iv)
                            buildBubbleFromPlaintext(
                                id = item.id,
                                localKey = "fb_${item.id}_${item.iv}",
                                sender = item.sender,
                                plaintext = plain,
                                timestamp = item.timestamp,
                                edited = item.edited,
                                iv = item.iv,
                                replyToId = item.replyToId
                            ).also { b ->
                                if (b.mediaKind != null) cacheStore.saveBubbleToMediaCache(state.username, state.peerUsername, b)
                            }
                        }.getOrElse {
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
                    if (fresh.isNotEmpty()) {
                        val hidden = cacheStore.loadHiddenMessageKeys(state.username, state.peerUsername)
                        val merged = cacheStore.mergeServerAndCachedMessages(
                            existing + fresh,
                            cacheStore.loadCachedMediaForPair(state.username, state.peerUsername)
                        ).filterNot { cacheStore.isBubbleHidden(it, hidden) }
                        _uiState.update { current ->
                            if (current.screen == AppScreen.CHAT && current.peerUsername == state.peerUsername) {
                                current.copy(messages = merged)
                            } else current
                        }
                    }
                    return@launch
                }
                val history = api.getMessages(state.serverUrl, authToken, state.username, state.peerUsername)
                markServerContacted()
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
                            replyToId = item.replyToId,
                            expiresAt = item.expiresAt
                        )
                        if (bubble.mediaKind != null) {
                            cacheStore.saveBubbleToMediaCache(state.username, state.peerUsername, bubble)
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
                val hidden = cacheStore.loadHiddenMessageKeys(state.username, state.peerUsername)
                val merged = cacheStore.mergeServerAndCachedMessages(
                    bubbles,
                    cacheStore.loadCachedMediaForPair(state.username, state.peerUsername)
                ).filterNot { cacheStore.isBubbleHidden(it, hidden) }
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
                                val updated = b.copy(
                                    id = event.id,
                                    expiresAt = event.expiresAt ?: b.expiresAt
                                )
                                if (updated.mediaKind != null && st.peerUsername.isNotBlank()) {
                                    cacheStore.saveBubbleToMediaCache(st.username, st.peerUsername, updated)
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
            is WsEvent.ScheduledSent -> {
                _uiState.update { cur ->
                    cur.copy(scheduledMessages = cur.scheduledMessages.filterNot { it.id == event.scheduledId })
                }
                val wireMsg = event.msg
                val st = _uiState.value
                if (wireMsg.recipient == st.peerUsername) {
                    val secret = sharedSecret
                    if (secret != null) {
                        val bubble = runCatching {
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
                                replyToId = wireMsg.replyToId,
                                expiresAt = wireMsg.expiresAt
                            )
                        }.getOrNull()
                        if (bubble != null) {
                            _uiState.update { cur ->
                                val dup = cur.messages.any { it.id == wireMsg.id || (wireMsg.iv.isNotBlank() && it.iv == wireMsg.iv) }
                                if (dup) cur else cur.copy(messages = cur.messages + bubble)
                            }
                        }
                    }
                }
            }
            is WsEvent.Message -> {
                val wireMsg = event.msg
                val myUsername = _uiState.value.username
                val currentPeer = _uiState.value.peerUsername
                if (wireMsg.sender == myUsername) {
                    if (wireMsg.recipient != currentPeer) return
                } else if (wireMsg.sender != currentPeer) {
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
                        replyToId = wireMsg.replyToId,
                        expiresAt = wireMsg.expiresAt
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
                val isDuplicate = st.messages.any {
                    (wireMsg.id > 0L && it.id == wireMsg.id && !st.isFallbackActive) ||
                        (wireMsg.iv.isNotBlank() && it.iv == wireMsg.iv && it.sender == wireMsg.sender)
                }
                if (isDuplicate) return
                if (bubble.mediaKind != null) {
                    cacheStore.saveBubbleToMediaCache(st.username, currentPeer, bubble)
                }
                if (!st.isFallbackActive) {
                    ackMediaViaWsOrHttp(st.serverUrl, wireMsg.id)
                    if (isAppForeground) {
                        sendSeenAck(st.serverUrl, currentPeer)
                    }
                }
                _uiState.update { state -> state.copy(peerTyping = false, messages = state.messages + bubble) }
            }
            is WsEvent.GroupUpdated -> {
                refreshGroups()
                val curGroup = _uiState.value.activeGroup
                if (curGroup != null && curGroup.id == event.groupId) {
                    openGroupConversation(event.groupId)
                }
            }
            is WsEvent.GroupInvite -> {
                refreshGroups()
                _uiState.update {
                    it.copy(
                        statusMessage = "Group invite from @${event.invitedBy}: ${event.groupName}",
                        isError = false
                    )
                }
                if (!isAppForeground) {
                    showMessageNotification(event.invitedBy, "Invited you to ${event.groupName}")
                }
            }
            is WsEvent.GroupMessage -> {
                val curGroup = _uiState.value.activeGroup
                val wireMsg = event.msg
                if (curGroup != null && curGroup.id == event.groupId) {
                    val secret = sharedSecret ?: return
                    val isDup = _uiState.value.messages.any {
                        (wireMsg.id > 0L && it.id == wireMsg.id) || (wireMsg.iv.isNotBlank() && it.iv == wireMsg.iv)
                    }
                    if (isDup) return
                    val bubble = runCatching {
                        val plain = crypto.decrypt(secret, wireMsg.ciphertext, wireMsg.iv)
                        buildBubbleFromPlaintext(
                            id = wireMsg.id,
                            localKey = "grp_${wireMsg.id}",
                            sender = wireMsg.sender,
                            plaintext = plain,
                            timestamp = wireMsg.timestamp,
                            edited = wireMsg.edited,
                            iv = wireMsg.iv,
                            reactions = wireMsg.reactions,
                            pinned = wireMsg.pinned,
                            replyToId = wireMsg.replyToId,
                            expiresAt = wireMsg.expiresAt
                        )
                    }.getOrNull() ?: return
                    _uiState.update { it.copy(messages = it.messages + bubble) }
                } else if (wireMsg.sender != _uiState.value.username && _uiState.value.notificationsEnabled) {
                    showMessageNotification("@${wireMsg.sender}", "New group message")
                }
            }
            is WsEvent.GroupMessageDeleted -> {
                val curGroup = _uiState.value.activeGroup
                if (curGroup != null && curGroup.id == event.groupId) {
                    _uiState.update { s -> s.copy(messages = s.messages.filterNot { it.id == event.id }) }
                }
            }
            is WsEvent.GroupMessagePinned -> {
                val curGroup = _uiState.value.activeGroup
                if (curGroup != null && curGroup.id == event.groupId) {
                    _uiState.update { s ->
                        s.copy(messages = s.messages.map { b -> if (b.id == event.id) b.copy(pinned = event.pinned) else b })
                    }
                }
            }
            is WsEvent.GroupMessageReaction -> {
                val curGroup = _uiState.value.activeGroup
                if (curGroup != null && curGroup.id == event.groupId) {
                    _uiState.update { s ->
                        s.copy(messages = s.messages.map { b -> if (b.id == event.id) b.copy(reactions = event.reactions) else b })
                    }
                }
            }
        }
    }

    fun refreshUsers(silent: Boolean = false) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        if (state.hiddenChatPin.isNotBlank() && state.searchQuery.trim() == state.hiddenChatPin) {
            if (fullContactsCache.isNotEmpty()) {
                _uiState.update { cur ->
                    cur.copy(users = (cur.users + fullContactsCache).distinctBy { it.username })
                }
            }
            return
        }
        viewModelScope.launch {
            try {
                val list = if (state.isFallbackActive) {
                    val cfg = loadStoredFallbackConfig() ?: throw IllegalStateException("Backup relay unavailable")
                    api.relaySearchUsers(cfg, state.searchQuery)
                } else {
                    try {
                        api.searchUsers(state.serverUrl, authToken, state.searchQuery).also {
                            markServerContacted()
                        }
                    } catch (e: Exception) {
                        if (!api.isServerHealthy(state.serverUrl) && startSupabaseFallback()) {
                            val cfg = loadStoredFallbackConfig()!!
                            api.relaySearchUsers(cfg, state.searchQuery)
                        } else {
                            throw e
                        }
                    }
                }
                val previews = if (state.searchQuery.isNotBlank() && _uiState.value.chatPreviews.isNotEmpty()) {
                    _uiState.value.chatPreviews
                } else {
                    withContext(Dispatchers.Default) {
                        buildChatPreviews(state.username, list).also { built ->
                            cacheStore.saveUsersAndPreviews(state.username, list, built)
                        }
                    }
                }
                if (state.searchQuery.isBlank()) {
                    fullContactsCache = list
                }
                _uiState.update { it.copy(users = list, chatPreviews = previews) }
            } catch (e: Exception) {
                if (!silent) {
                    setError(e.message ?: "Failed to load users")
                }
            }
        }
    }

    private fun buildChatPreviews(currentUser: String, peers: List<UserSummary>): Map<String, ChatPreview> {
        if (currentUser.isBlank()) return emptyMap()
        return peers.mapNotNull { peer ->
            val cached = cacheStore.loadChatCache(currentUser, peer.username)
            val media = cacheStore.loadCachedMediaForPair(currentUser, peer.username)
            val hidden = cacheStore.loadHiddenMessageKeys(currentUser, peer.username)
            val combined = cacheStore.mergeServerAndCachedMessages(cached?.messages.orEmpty(), media)
                .filterNot { cacheStore.isBubbleHidden(it, hidden) }
            val last = combined.lastOrNull() ?: return@mapNotNull null
            val previewText = when (last.mediaKind) {
                "image" -> "Photo"
                "video" -> "Video"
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

    fun addContactByHandle(handleInput: String) {
        val cleaned = normalizeHandle(handleInput)
        if (cleaned.isBlank() || authToken.isBlank()) return
        if (!isValidHandle(cleaned)) {
            setError("Enter a valid @username (3-30 chars, a-z, 0-9, ., _).")
            return
        }
        val state = _uiState.value
        _uiState.update { it.copy(isBusy = true, statusMessage = null, isError = false) }
        viewModelScope.launch {
            try {
                val added = if (state.isFallbackActive) {
                    val cfg = loadStoredFallbackConfig() ?: throw IllegalStateException("Backup relay unavailable")
                    api.relayAddContactByHandle(cfg, cleaned)
                } else {
                    try {
                        api.addContactByHandle(state.serverUrl, authToken, cleaned)
                    } catch (e: Exception) {
                        if (!api.isServerHealthy(state.serverUrl) && startSupabaseFallback()) {
                            val cfg = loadStoredFallbackConfig()!!
                            api.relayAddContactByHandle(cfg, cleaned)
                        } else {
                            throw e
                        }
                    }
                }
                refreshUsers(silent = true)
                openConversation(added.username)
            } catch (e: Exception) {
                setError(e.message ?: "Could not add @username")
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
                    cacheStore.loadChatCache(state.username, peerUsername)
                }
                if (cached != null && cached.peerPublicKey.isNotBlank()) {
                    val (cachedSecret, cachedFp) = withContext(Dispatchers.Default) {
                        derivePeerCryptoCached(id.keyPair.private, cached.peerPublicKey)
                    }
                    sharedSecret = cachedSecret
                    val hidden = cacheStore.loadHiddenMessageKeys(state.username, peerUsername)
                    val cachedMerged = withContext(Dispatchers.Default) {
                        cacheStore.mergeServerAndCachedMessages(
                            cached.messages,
                            cacheStore.loadCachedMediaForPair(state.username, peerUsername)
                        ).filterNot { cacheStore.isBubbleHidden(it, hidden) }
                    }
                    val savedTimerSecs = cacheStore.loadDisappearTimer(state.username, peerUsername)
                    _uiState.update {
                        it.copy(
                            screen = AppScreen.CHAT,
                            peerUsername = peerUsername,
                            peerAvatar = cached.peerAvatar,
                            peerFingerprint = cachedFp,
                            hasSharedSecret = true,
                            disappearTimerSecs = savedTimerSecs,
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

                // 2. Background incremental sync (after_id = maxCachedId, or Supabase fallback)
                val useFallbackNow = _uiState.value.isFallbackActive ||
                    (!api.isServerHealthy(state.serverUrl) && startSupabaseFallback())
                val peer = if (useFallbackNow) {
                    val cfg = loadStoredFallbackConfig() ?: throw IllegalStateException("Backup relay unavailable")
                    api.relayPeerProfile(cfg, peerUsername)
                } else {
                    api.getPeerProfile(state.serverUrl, authToken, peerUsername)
                }
                val (derived, peerFp) = withContext(Dispatchers.Default) {
                    derivePeerCryptoCached(id.keyPair.private, peer.publicKey)
                }
                sharedSecret = derived

                val maxCachedId = cached?.messages?.maxOfOrNull { it.id } ?: 0L
                val history = if (useFallbackNow) {
                    val cfg = loadStoredFallbackConfig()!!
                    api.relayGetMessages(cfg, peerUsername, afterId = 0L)
                } else {
                    api.getMessages(state.serverUrl, authToken, state.username, peerUsername, afterId = maxCachedId).also {
                        markServerContacted()
                    }
                }

                val merged = withContext(Dispatchers.Default) {
                    val cachedIvKeys = cached?.messages
                        ?.mapNotNull { m -> m.iv.takeIf(String::isNotBlank)?.let { "${m.sender}:$it" } }
                        ?.toSet()
                        .orEmpty()
                    val filteredHistory = if (useFallbackNow) {
                        history.filter { "${it.sender}:${it.iv}" !in cachedIvKeys }
                    } else {
                        history
                    }
                    val newBubbles = filteredHistory.map { item ->
                        try {
                            val plain = crypto.decrypt(derived, item.ciphertext, item.iv)
                            val bubble = buildBubbleFromPlaintext(
                                id = item.id,
                                localKey = "${if (useFallbackNow) "fb" else "srv"}_${item.id}_${item.iv}",
                                sender = item.sender,
                                plaintext = plain,
                                timestamp = item.timestamp,
                                edited = item.edited,
                                iv = item.iv,
                                deliveredAt = item.deliveredAt,
                                seenAt = item.seenAt,
                                reactions = item.reactions,
                                pinned = item.pinned,
                                replyToId = item.replyToId,
                                expiresAt = item.expiresAt
                            )
                            if (bubble.mediaKind != null) {
                                cacheStore.saveBubbleToMediaCache(state.username, peerUsername, bubble)
                                if (!useFallbackNow && item.sender != state.username) {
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
                    val fallbackExtras = mutableListOf<ChatBubble>()
                    newBubbles.forEach { b ->
                        if (useFallbackNow) {
                            fallbackExtras.add(b)
                        } else if (b.id > 0L) {
                            byId[b.id] = b
                        }
                    }
                    val combined = byId.values.toList() + fallbackExtras + newBubbles.filter { it.id <= 0L }

                    cacheStore.saveChatCache(state.username, peerUsername, peer.publicKey, peer.avatar, combined)

                    val hidden = cacheStore.loadHiddenMessageKeys(state.username, peerUsername)
                    cacheStore.mergeServerAndCachedMessages(
                        combined,
                        cacheStore.loadCachedMediaForPair(state.username, peerUsername)
                    ).filterNot { cacheStore.isBubbleHidden(it, hidden) }
                }

                val loadedTimerSecs = cacheStore.loadDisappearTimer(state.username, peerUsername)
                _uiState.update {
                    it.copy(
                        screen = AppScreen.CHAT,
                        peerUsername = peerUsername,
                        peerAvatar = peer.avatar,
                        peerFingerprint = peerFp,
                        hasSharedSecret = true,
                        disappearTimerSecs = loadedTimerSecs,
                        messages = merged,
                        editingMessageId = null,
                        replyingToBubble = null,
                        peerTyping = false,
                        threadSearchQuery = "",
                        isBusy = false
                    )
                }
                if (!useFallbackNow) {
                    sendSeenAck(state.serverUrl, peerUsername)
                    loadScheduledMessages(peerUsername)
                }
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
        val state = _uiState.value
        val peer = state.peerUsername
        if (peer.isBlank()) return
        if (state.isFallbackActive) {
            val cfg = loadStoredFallbackConfig() ?: return
            viewModelScope.launch { api.relaySendTyping(cfg, peer, isTyping) }
            return
        }
        webSocket?.send(JSONObject().apply {
            put("type", "typing")
            put("recipient", peer)
            put("is_typing", isTyping)
        }.toString())
    }

    fun toggleReaction(messageId: Long, emoji: String) {
        if (messageId <= 0L) return
        val activeGrp = _uiState.value.activeGroup
        if (activeGrp != null) {
            val state = _uiState.value
            viewModelScope.launch {
                runCatching {
                    val updated = api.reactGroupMessage(state.serverUrl, authToken, activeGrp.id, messageId, emoji)
                    _uiState.update { s ->
                        s.copy(messages = s.messages.map { b -> if (b.id == messageId) b.copy(reactions = updated) else b })
                    }
                }
            }
            return
        }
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
        val activeGrp = _uiState.value.activeGroup
        if (activeGrp != null) {
            val state = _uiState.value
            viewModelScope.launch {
                runCatching {
                    val pinned = api.pinGroupMessage(state.serverUrl, authToken, activeGrp.id, messageId)
                    _uiState.update { s ->
                        s.copy(messages = s.messages.map { b -> if (b.id == messageId) b.copy(pinned = pinned) else b })
                    }
                }.onFailure { setError(it.message ?: "Pin failed") }
            }
            return
        }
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
                        reactions = bubble.reactions,
                        expiresAt = bubble.expiresAt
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
                    reactions = bubble.reactions,
                    expiresAt = bubble.expiresAt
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
        val target = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        deleteMessages(listOf(target))
    }

    fun deleteMessages(targets: List<ChatBubble>) {
        if (targets.isEmpty()) return
        val state = _uiState.value
        val targetKeys = targets.map { it.localKey }.toSet()
        val peer = state.peerUsername
        val me = state.username

        _uiState.update { s ->
            s.copy(messages = s.messages.filterNot { it.localKey in targetKeys })
        }

        viewModelScope.launch {
            val failedOwn = mutableListOf<ChatBubble>()
            val hiddenToPersist = mutableListOf<String>()
            val mediaIds = mutableSetOf<Long>()
            val mediaIvs = mutableSetOf<String>()

            for (msg in targets) {
                val isOwnSent = msg.sender == me && msg.id > 0L
                val activeGrp = state.activeGroup
                val canModDelete = activeGrp != null && msg.id > 0L && (
                    activeGrp.myRole == "owner" || (activeGrp.myRole == "admin" && msg.sender != activeGrp.owner)
                )
                if (activeGrp != null && msg.id > 0L && (isOwnSent || canModDelete)) {
                    val deletedRemotely = runCatching {
                        api.deleteGroupMessage(state.serverUrl, authToken, activeGrp.id, msg.id)
                    }.isSuccess
                    if (!deletedRemotely) {
                        failedOwn.add(msg)
                        continue
                    }
                } else if (isOwnSent) {
                    val deletedRemotely = runCatching {
                        api.deleteMessage(state.serverUrl, authToken, msg.id)
                    }.isSuccess
                    if (!deletedRemotely) {
                        failedOwn.add(msg)
                        continue
                    }
                }
                if (msg.id > 0L) {
                    hiddenToPersist.add("id:${msg.id}")
                    mediaIds.add(msg.id)
                }
                if (msg.iv.isNotBlank()) {
                    hiddenToPersist.add("iv:${msg.iv}")
                    mediaIvs.add(msg.iv)
                }
            }

            if (peer.isNotBlank() && hiddenToPersist.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    cacheStore.addHiddenMessageKeys(me, peer, hiddenToPersist)
                }
            }
            if (peer.isNotBlank() && (mediaIds.isNotEmpty() || mediaIvs.isNotEmpty())) {
                withContext(Dispatchers.IO) {
                    cacheStore.removeCachedMediaForPair(me, peer, mediaIds, mediaIvs)
                }
            }

            if (failedOwn.isNotEmpty()) {
                _uiState.update { s ->
                    val existing = s.messages.map { it.localKey }.toSet()
                    val restored = failedOwn.filter { it.localKey !in existing }
                    s.copy(
                        messages = (s.messages + restored).sortedWith(compareBy<ChatBubble> { it.timestamp }.thenBy { it.id }),
                        statusMessage = "Failed to delete ${failedOwn.size} sent message(s)",
                        isError = true
                    )
                }
            } else {
                val removedCount = targets.size
                _uiState.update {
                    it.copy(
                        statusMessage = if (removedCount == 1) "Message removed" else "$removedCount messages removed",
                        isError = false
                    )
                }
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

        val activeGrp = state.activeGroup
        if (activeGrp != null) {
            viewModelScope.launch {
                try {
                    val encrypted = crypto.encrypt(secret, trimmed)
                    val replyId = state.replyingToBubble?.id?.takeIf { it > 0L }
                    val sentMsg = api.sendGroupMessage(
                        baseUrl = state.serverUrl,
                        token = authToken,
                        groupId = activeGrp.id,
                        ciphertext = encrypted.ciphertext,
                        iv = encrypted.iv,
                        isMedia = false,
                        replyToId = replyId,
                        expiresInSeconds = state.disappearTimerSecs.takeIf { it > 0 }
                    )
                    val localBubble = ChatBubble(
                        id = sentMsg.id,
                        localKey = "grp_${sentMsg.id}",
                        sender = state.username,
                        text = trimmed,
                        timestamp = sentMsg.timestamp.ifBlank { "Just now" },
                        iv = encrypted.iv,
                        replyToId = replyId,
                        expiresAt = sentMsg.expiresAt
                    )
                    _uiState.update { cur ->
                        val dup = cur.messages.any { it.id == sentMsg.id || it.iv == encrypted.iv }
                        cur.copy(replyingToBubble = null, messages = if (dup) cur.messages else cur.messages + localBubble)
                    }
                } catch (e: Exception) {
                    setError(e.message ?: "Group send failed")
                }
            }
            return
        }

        val disappearSecs = state.disappearTimerSecs.takeIf { it > 0 }
        val optimisticExpiresAt = disappearSecs?.let { computeExpiresAtUtc(it) }
        val ws = webSocket
        if (!state.isFallbackActive && ws != null) {
            try {
                val encrypted = crypto.encrypt(secret, trimmed)
                val replyId = state.replyingToBubble?.id?.takeIf { it > 0L }
                val clientMsgId = "${state.username}:${encrypted.iv}"
                val payload = JSONObject().apply {
                    put("sender", state.username)
                    put("recipient", state.peerUsername)
                    put("ciphertext", encrypted.ciphertext)
                    put("iv", encrypted.iv)
                    put("client_msg_id", clientMsgId)
                    if (replyId != null) put("reply_to_id", replyId)
                    if (disappearSecs != null) put("expires_in_seconds", disappearSecs)
                }
                val sent = ws.send(payload.toString())
                if (sent) {
                    val localBubble = ChatBubble(
                        id = 0L,
                        localKey = "local_${System.nanoTime()}",
                        sender = state.username,
                        text = trimmed,
                        timestamp = "Just now",
                        iv = encrypted.iv,
                        replyToId = replyId,
                        expiresAt = optimisticExpiresAt
                    )
                    _uiState.update { it.copy(replyingToBubble = null, messages = it.messages + localBubble) }
                    return
                }
            } catch (e: Exception) {
                setError("Encryption failed: ${e.message}")
                return
            }
        }

        viewModelScope.launch {
            val replyId = state.replyingToBubble?.id?.takeIf { it > 0L }
            val encrypted = try {
                crypto.encrypt(secret, trimmed)
            } catch (e: Exception) {
                setError("Encryption failed: ${e.message}")
                return@launch
            }
            val clientMsgId = "${state.username}:${encrypted.iv}"

            if (!state.isFallbackActive) {
                connectWs(state.serverUrl, state.username, authToken)
                try {
                    val sentMsg = api.sendMessageHttp(
                        baseUrl = state.serverUrl,
                        token = authToken,
                        recipient = state.peerUsername,
                        ciphertext = encrypted.ciphertext,
                        iv = encrypted.iv,
                        isMedia = false,
                        replyToId = replyId,
                        clientMsgId = clientMsgId,
                        expiresInSeconds = disappearSecs
                    )
                    markServerContacted()
                    val localBubble = ChatBubble(
                        id = sentMsg.id,
                        localKey = "srv_${sentMsg.id}_${encrypted.iv}",
                        sender = state.username,
                        text = trimmed,
                        timestamp = sentMsg.timestamp.ifBlank { "Just now" },
                        iv = encrypted.iv,
                        replyToId = replyId,
                        expiresAt = sentMsg.expiresAt ?: optimisticExpiresAt
                    )
                    _uiState.update { cur ->
                        val dup = cur.messages.any {
                            (sentMsg.id > 0L && it.id == sentMsg.id) || (it.iv == encrypted.iv && it.sender == state.username)
                        }
                        cur.copy(
                            replyingToBubble = null,
                            messages = if (dup) cur.messages else cur.messages + localBubble
                        )
                    }
                    return@launch
                } catch (httpErr: ApiHttpException) {
                    if (httpErr.statusCode in 400..499) {
                        setError(httpErr.message ?: "Failed to send message")
                        return@launch
                    }
                } catch (_: Exception) {
                    // Fall through to Supabase backup relay if primary instabox is unreachable
                }
            }

            if (!state.isFallbackActive && !startSupabaseFallback()) {
                setError("Server unreachable — reconnecting.")
                return@launch
            }
            val cfg = loadStoredFallbackConfig() ?: return@launch setError("Backup relay unavailable.")
            try {
                val sentMsg = api.relaySendMessage(
                    cfg = cfg,
                    recipient = state.peerUsername,
                    ciphertext = encrypted.ciphertext,
                    iv = encrypted.iv,
                    isMedia = false,
                    replyToId = replyId,
                    clientMsgId = clientMsgId
                )
                val localBubble = ChatBubble(
                    id = sentMsg.id,
                    localKey = "fb_${sentMsg.id}_${encrypted.iv}",
                    sender = state.username,
                    text = trimmed,
                    timestamp = sentMsg.timestamp.ifBlank { "Just now" },
                    iv = encrypted.iv,
                    replyToId = replyId,
                    expiresAt = optimisticExpiresAt
                )
                _uiState.update { cur ->
                    val dup = cur.messages.any { it.iv == encrypted.iv && it.sender == state.username }
                    cur.copy(
                        replyingToBubble = null,
                        messages = if (dup) cur.messages else cur.messages + localBubble
                    )
                }
            } catch (e: Exception) {
                setError("Send failed: ${e.message}")
            }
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
        replyToId: Long? = null,
        expiresAt: String? = null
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
                    replyToId = replyToId,
                    expiresAt = expiresAt
                )
            }
            if (obj != null && obj.has("__safemess__") && obj.optString("__safemess__") != "media") {
                val fallback = obj.optString("fallback_text", "")
                    .ifBlank { "This message uses a newer safeMess feature. Update the app to check it out." }
                return ChatBubble(
                    id = id,
                    localKey = localKey,
                    sender = sender,
                    text = fallback,
                    timestamp = timestamp,
                    edited = edited,
                    iv = iv,
                    deliveredAt = deliveredAt,
                    seenAt = seenAt,
                    reactions = reactions,
                    pinned = pinned,
                    replyToId = replyToId,
                    expiresAt = expiresAt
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
            replyToId = replyToId,
            expiresAt = expiresAt
        )
    }

    fun sendAttachment(uri: Uri) {
        val state = _uiState.value
        val secret = sharedSecret ?: return setError("Shared secret not derived.")
        val ws = webSocket
        if (!state.isFallbackActive && ws == null && loadStoredFallbackConfig() == null) {
            return setError("WebSocket not connected.")
        }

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

                val isImage = mimeRaw.startsWith("image/")
                val isVideo = mimeRaw.startsWith("video/")
                val maxAllowed = if (isImage) 10 * 1024 * 1024 else 4_718_592
                if (fileSize > maxAllowed) {
                    setError(if (isImage) "Image too large (max 10 MB)." else "File or video too large (max 4.5 MB encrypted limit).")
                    return@launch
                }

                val prepared = withContext(Dispatchers.IO) {
                    MediaAttachmentHelper.prepareOutgoingAttachment(resolver, uri, mimeRaw, isImage, state.dataSaverEnabled)
                }

                val envelope = JSONObject().apply {
                    put("__safemess__", "media")
                    put("kind", when {
                        isImage -> "image"
                        isVideo -> "video"
                        else -> "file"
                    })
                    put("name", fileName)
                    put("mime", prepared.first)
                    put("size", prepared.second)
                    put("data", prepared.third)
                }.toString()

                val activeGrp = state.activeGroup
                if (activeGrp != null) {
                    val encrypted = crypto.encrypt(secret, envelope)
                    val sentMsg = api.sendGroupMessage(
                        baseUrl = state.serverUrl,
                        token = authToken,
                        groupId = activeGrp.id,
                        ciphertext = encrypted.ciphertext,
                        iv = encrypted.iv,
                        isMedia = true,
                        replyToId = null,
                        expiresInSeconds = state.disappearTimerSecs.takeIf { it > 0 }
                    )
                    val localBubble = buildBubbleFromPlaintext(
                        id = sentMsg.id,
                        localKey = "grp_${sentMsg.id}",
                        sender = state.username,
                        plaintext = envelope,
                        timestamp = sentMsg.timestamp.ifBlank { "Just now" },
                        edited = false,
                        iv = encrypted.iv,
                        expiresAt = sentMsg.expiresAt
                    )
                    _uiState.update { cur ->
                        val dup = cur.messages.any { it.id == sentMsg.id || it.iv == encrypted.iv }
                        cur.copy(messages = if (dup) cur.messages else cur.messages + localBubble)
                    }
                    return@launch
                }

                val disappearSecs = state.disappearTimerSecs.takeIf { it > 0 }
                var resolvedExpiresAt = disappearSecs?.let { computeExpiresAtUtc(it) }
                val encrypted = crypto.encrypt(secret, envelope)
                val clientMsgId = "${state.username}:${encrypted.iv}"
                var msgId = 0L
                val nowUtc = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.format(java.util.Date())
                var timestampStr = nowUtc

                val sentOverPrimary = !state.isFallbackActive && ws?.send(
                    JSONObject().apply {
                        put("sender", state.username)
                        put("recipient", state.peerUsername)
                        put("ciphertext", encrypted.ciphertext)
                        put("iv", encrypted.iv)
                        put("is_media", true)
                        put("client_msg_id", clientMsgId)
                        if (disappearSecs != null) put("expires_in_seconds", disappearSecs)
                    }.toString()
                ) == true

                if (!sentOverPrimary) {
                    if (!state.isFallbackActive) {
                        connectWs(state.serverUrl, state.username, authToken)
                        var httpSent: WireMessage? = null
                        try {
                            httpSent = api.sendMessageHttp(
                                baseUrl = state.serverUrl,
                                token = authToken,
                                recipient = state.peerUsername,
                                ciphertext = encrypted.ciphertext,
                                iv = encrypted.iv,
                                isMedia = true,
                                replyToId = null,
                                clientMsgId = clientMsgId,
                                expiresInSeconds = disappearSecs
                            )
                        } catch (httpErr: ApiHttpException) {
                            if (httpErr.statusCode in 400..499) throw httpErr
                        } catch (_: Exception) {
                            // Fall through to Supabase backup relay if unreachable
                        }
                        if (httpSent != null) {
                            markServerContacted()
                            msgId = httpSent.id
                            if (httpSent.timestamp.isNotBlank()) timestampStr = httpSent.timestamp
                            if (!httpSent.expiresAt.isNullOrBlank()) resolvedExpiresAt = httpSent.expiresAt
                        }
                    }
                    if (msgId == 0L) {
                        if (!state.isFallbackActive && !startSupabaseFallback()) {
                            throw IllegalStateException("Server unreachable — reconnecting.")
                        }
                        val cfg = loadStoredFallbackConfig() ?: throw IllegalStateException("Backup relay unavailable.")
                        val sentMsg = api.relaySendMessage(
                            cfg = cfg,
                            recipient = state.peerUsername,
                            ciphertext = encrypted.ciphertext,
                            iv = encrypted.iv,
                            isMedia = true,
                            replyToId = null,
                            clientMsgId = clientMsgId
                        )
                        msgId = sentMsg.id
                        if (sentMsg.timestamp.isNotBlank()) timestampStr = sentMsg.timestamp
                    }
                }

                val localBubble = buildBubbleFromPlaintext(
                    id = msgId,
                    localKey = if (msgId > 0L) "fb_${msgId}_${encrypted.iv}" else "local_${System.nanoTime()}",
                    sender = state.username,
                    plaintext = envelope,
                    timestamp = timestampStr,
                    edited = false,
                    iv = encrypted.iv,
                    expiresAt = resolvedExpiresAt
                )
                cacheStore.saveBubbleToMediaCache(state.username, state.peerUsername, localBubble)
                _uiState.update { it.copy(messages = it.messages + localBubble) }
            } catch (e: Exception) {
                setError(e.message ?: "Failed to send attachment")
            }
        }
    }

    fun saveAttachmentToDownloads(bubble: ChatBubble) {
        val b64 = bubble.mediaBase64 ?: return
        val rawName = bubble.fileName ?: "safemess-file"
        val name = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trimStart('.')
            .ifBlank { "safemess-file" }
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
        activeGroupRawKey = null
        _uiState.update { state ->
            val updatedPreviews = if (state.activeGroup == null && state.peerUsername.isNotBlank() && state.messages.isNotEmpty()) {
                val last = state.messages.last()
                val text = when (last.mediaKind) {
                    "image" -> "Photo"
                    "video" -> "Video"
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
                scheduledMessages = emptyList(),
                activeGroup = null,
                activeGroupMembers = emptyList(),
                groupAuditLogs = emptyList(),
                messages = emptyList(),
                chatPreviews = updatedPreviews
            )
        }
        refreshUsers()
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

    private fun derivePeerCryptoCached(
        myPrivateKey: java.security.PrivateKey,
        peerPublicKeyB64: String
    ): Pair<SecretKeySpec, String> {
        synchronized(peerCryptoCache) {
            peerCryptoCache[peerPublicKeyB64]?.let { return it }
        }
        val secret = crypto.deriveSharedAesKey(myPrivateKey, peerPublicKeyB64)
        val fp = crypto.computeFingerprint(peerPublicKeyB64)
        val entry = secret to fp
        synchronized(peerCryptoCache) {
            peerCryptoCache[peerPublicKeyB64] = entry
        }
        return entry
    }

    fun openSettings() {
        _uiState.update { it.copy(screen = AppScreen.SETTINGS) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(screen = AppScreen.PEOPLE) }
    }

    private fun loadPinnedChats(user: String): Set<String> {
        val raw = prefs.getString("pinned_chats_$user", null).orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    private fun savePinnedChats(user: String, pinned: Set<String>) {
        prefs.edit().putString("pinned_chats_$user", pinned.joinToString(",")).apply()
    }

    private fun loadHiddenChatsAndPin(user: String): Pair<Set<String>, String> {
        val singlePin = prefs.getString("hidden_chats_pin_$user", null).orEmpty()
        val setRaw = prefs.getString("hidden_chats_set_$user", null).orEmpty()
        if (setRaw.isNotBlank() || singlePin.isNotBlank()) {
            val hiddenSet = setRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
            return hiddenSet to singlePin
        }
        // Migrate legacy per-chat map if present
        val legacyRaw = prefs.getString("hidden_chats_$user", null).orEmpty()
        if (legacyRaw.isBlank()) return emptySet<String>() to ""
        return runCatching {
            val obj = JSONObject(legacyRaw)
            val peers = mutableSetOf<String>()
            var migratedPin = ""
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (k.isNotBlank() && v.isNotBlank()) {
                    peers.add(k)
                    if (migratedPin.isBlank()) migratedPin = v
                }
            }
            if (peers.isNotEmpty() && migratedPin.isNotBlank()) {
                saveHiddenChatsAndPin(user, peers, migratedPin)
            }
            peers.toSet() to migratedPin
        }.getOrDefault(emptySet<String>() to "")
    }

    private fun saveHiddenChatsAndPin(user: String, hidden: Set<String>, pin: String) {
        prefs.edit()
            .putString("hidden_chats_set_$user", hidden.joinToString(","))
            .putString("hidden_chats_pin_$user", pin)
            .apply()
    }

    fun togglePinChats(peers: Set<String>) {
        val user = _uiState.value.username
        if (user.isBlank() || peers.isEmpty()) return
        val current = _uiState.value.pinnedChats.toMutableSet()
        val allPinned = peers.all { it in current }
        if (allPinned) current.removeAll(peers) else current.addAll(peers)
        savePinnedChats(user, current)
        _uiState.update { it.copy(pinnedChats = current) }
    }

    fun hideChatsWithCode(peers: Set<String>, code: String) {
        val state = _uiState.value
        val user = state.username
        val cleaned = code.filter { it.isDigit() }.ifBlank { state.hiddenChatPin }
        if (user.isBlank() || peers.isEmpty() || cleaned.length < 2) {
            setError("Enter a numeric PIN (at least 2 digits)")
            return
        }
        val next = state.hiddenChats + peers
        saveHiddenChatsAndPin(user, next, cleaned)
        _uiState.update {
            it.copy(
                hiddenChats = next,
                hiddenChatPin = cleaned,
                statusMessage = "Chat(s) hidden. Search $cleaned in Search chats to reveal.",
                isError = false
            )
        }
    }

    fun unhideChats(peers: Set<String>) {
        val state = _uiState.value
        val user = state.username
        if (user.isBlank() || peers.isEmpty()) return
        val next = state.hiddenChats - peers
        saveHiddenChatsAndPin(user, next, state.hiddenChatPin)
        _uiState.update { it.copy(hiddenChats = next, statusMessage = "Chat(s) unhidden.", isError = false) }
    }

    fun deleteSelectedChats(peers: Set<String>) {
        val state = _uiState.value
        val user = state.username
        if (user.isBlank() || peers.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                peers.forEach { peer ->
                    cacheStore.clearChatCache(user, peer)
                }
            }
            val nextPinned = state.pinnedChats - peers
            val nextHidden = state.hiddenChats - peers
            savePinnedChats(user, nextPinned)
            saveHiddenChatsAndPin(user, nextHidden, state.hiddenChatPin)
            fullContactsCache = fullContactsCache.filterNot { it.username in peers }
            _uiState.update { cur ->
                cur.copy(
                    pinnedChats = nextPinned,
                    hiddenChats = nextHidden,
                    chatPreviews = cur.chatPreviews - peers,
                    users = cur.users.filterNot { it.username in peers },
                    statusMessage = "Deleted ${peers.size} chat(s).",
                    isError = false
                )
            }
        }
    }

    fun inviteUsersToGroup(groupId: Long, usernames: Set<String>) {
        val state = _uiState.value
        val id = identity ?: return
        if (usernames.isEmpty()) return
        viewModelScope.launch {
            try {
                val detail = api.getGroupDetail(state.serverUrl, authToken, groupId)
                val grp = detail.group
                val (_, rawKey) = crypto.unwrapGroupKeyFromPeer(
                    id.keyPair.private,
                    grp.wrappedByPublicKey,
                    grp.wrappedGroupKey,
                    grp.wrapIv
                )
                var invitedCount = 0
                for (u in usernames) {
                    val peer = runCatching { api.getPeerProfile(state.serverUrl, authToken, u) }.getOrNull() ?: continue
                    val wrapped = crypto.wrapGroupKeyForPeer(id.keyPair.private, peer.publicKey, rawKey)
                    runCatching {
                        api.addGroupMember(state.serverUrl, authToken, groupId, peer.username, wrapped.ciphertext, wrapped.iv, "member")
                        invitedCount++
                    }
                }
                _uiState.update {
                    it.copy(
                        statusMessage = if (invitedCount > 0) "Sent $invitedCount group invite(s) to ${grp.name}" else "No new invites sent",
                        isError = false
                    )
                }
            } catch (e: Exception) {
                setError(e.message ?: "Could not invite to group")
            }
        }
    }

    fun refreshGroups() {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            val res = runCatching { api.listGroupsWithInvites(state.serverUrl, authToken) }
                .getOrDefault(GroupListResult(emptyList(), emptyList()))
            _uiState.update { cur ->
                val defaultExpanded = cur.expandedGroupIds + res.groups.filter { it.parentGroupId == null }.map { it.id }
                cur.copy(groups = res.groups, groupInvites = res.invites, expandedGroupIds = defaultExpanded)
            }
        }
    }

    fun respondToGroupInvite(groupId: Long, accept: Boolean) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            runCatching { api.respondGroupInvite(state.serverUrl, authToken, groupId, accept) }
                .onSuccess {
                    refreshGroups()
                    _uiState.update {
                        it.copy(
                            statusMessage = if (accept) "Joined group!" else "Group invite declined.",
                            isError = false
                        )
                    }
                }
                .onFailure { setError(it.message ?: "Invite response failed") }
        }
    }

    fun searchGroupCandidates(query: String) {
        val state = _uiState.value
        val cleaned = query.trim().removePrefix("@").lowercase()
        val existing = state.activeGroupMembers.map { it.username }.toSet()
        val localMatches = state.users
            .filter { it.username !in existing && it.username != state.username }
            .filter {
                cleaned.isBlank() ||
                    it.username.contains(cleaned, ignoreCase = true) ||
                    it.handle.contains(cleaned, ignoreCase = true) ||
                    it.displayName.contains(cleaned, ignoreCase = true)
            }
            .sortedByDescending { it.username in state.chatPreviews }
        _uiState.update { it.copy(groupCandidateResults = localMatches.take(15)) }
        if (cleaned.isNotBlank() && authToken.isNotBlank()) {
            viewModelScope.launch {
                val remote = runCatching { api.searchUsers(state.serverUrl, authToken, cleaned) }.getOrDefault(emptyList())
                val merged = (localMatches + remote)
                    .distinctBy { it.username }
                    .filter { it.username !in existing && it.username != state.username }
                    .take(15)
                _uiState.update { it.copy(groupCandidateResults = merged) }
            }
        }
    }

    fun toggleGroupExpanded(groupId: Long) {
        _uiState.update { cur ->
            val next = if (groupId in cur.expandedGroupIds) cur.expandedGroupIds - groupId else cur.expandedGroupIds + groupId
            cur.copy(expandedGroupIds = next)
        }
    }

    fun createGroup(
        name: String,
        description: String,
        category: String,
        parentGroupId: Long?,
        postPermission: String,
        slowmodeSeconds: Int,
        bannerUri: Uri?,
        avatarData: String = ""
    ) {
        val state = _uiState.value
        val id = identity ?: return
        viewModelScope.launch {
            try {
                val rawKey = crypto.generateGroupKeyBytes()
                val wrapped = crypto.wrapGroupKeyForPeer(id.keyPair.private, id.publicKeyBase64, rawKey)
                val bannerData = if (bannerUri != null) {
                    withContext(Dispatchers.IO) {
                        MediaAttachmentHelper.renderGroupBannerDataUrl(getApplication<Application>().contentResolver, bannerUri)
                    }
                } else ""
                val created = api.createGroup(
                    baseUrl = state.serverUrl,
                    token = authToken,
                    name = name,
                    description = description,
                    category = category,
                    parentGroupId = parentGroupId,
                    postPermission = postPermission,
                    slowmodeSeconds = slowmodeSeconds,
                    bannerData = bannerData,
                    avatarData = avatarData,
                    wrappedGroupKey = wrapped.ciphertext,
                    wrapIv = wrapped.iv
                )
                if (parentGroupId != null) {
                    _uiState.update { it.copy(expandedGroupIds = it.expandedGroupIds + parentGroupId) }
                }
                refreshGroups()
                openGroupConversation(created.id)
            } catch (e: Exception) {
                setError(e.message ?: "Failed to create group")
            }
        }
    }

    fun openGroupConversation(groupId: Long) {
        val state = _uiState.value
        val id = identity ?: return
        viewModelScope.launch {
            try {
                val detail = api.getGroupDetail(state.serverUrl, authToken, groupId)
                val grp = detail.group
                val (aesKey, rawBytes) = crypto.unwrapGroupKeyFromPeer(
                    id.keyPair.private,
                    grp.wrappedByPublicKey,
                    grp.wrappedGroupKey,
                    grp.wrapIv
                )
                sharedSecret = aesKey
                activeGroupRawKey = rawBytes
                val rawMsgs = api.getGroupMessages(state.serverUrl, authToken, groupId)
                val bubbles = rawMsgs.map { item ->
                    runCatching {
                        val plain = crypto.decrypt(aesKey, item.ciphertext, item.iv)
                        buildBubbleFromPlaintext(
                            id = item.id,
                            localKey = "grp_${item.id}",
                            sender = item.sender,
                            plaintext = plain,
                            timestamp = item.timestamp,
                            edited = item.edited,
                            iv = item.iv,
                            reactions = item.reactions,
                            pinned = item.pinned,
                            replyToId = item.replyToId,
                            expiresAt = item.expiresAt
                        )
                    }.getOrElse {
                        ChatBubble(
                            id = item.id,
                            localKey = "err_${item.id}_${item.iv}",
                            sender = item.sender,
                            text = "[Unable to decrypt]",
                            timestamp = item.timestamp,
                            isDecryptionError = true
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        screen = AppScreen.CHAT,
                        peerUsername = grp.name,
                        peerAvatar = grp.avatarData,
                        peerFingerprint = "",
                        hasSharedSecret = true,
                        activeGroup = grp,
                        activeGroupMembers = detail.members,
                        messages = bubbles,
                        editingMessageId = null,
                        replyingToBubble = null,
                        threadSearchQuery = "",
                        scheduledMessages = emptyList(),
                        isBusy = false
                    )
                }
                if (grp.myRole in listOf("owner", "admin")) {
                    loadGroupAuditLogs(groupId)
                }
            } catch (e: Exception) {
                setError(e.message ?: "Could not open group")
            }
        }
    }

    fun loadGroupAuditLogs(groupId: Long) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            val logs = runCatching { api.getGroupAuditLogs(state.serverUrl, authToken, groupId) }.getOrDefault(emptyList())
            _uiState.update { cur ->
                if (cur.activeGroup?.id == groupId) cur.copy(groupAuditLogs = logs) else cur
            }
        }
    }

    fun updateActiveGroupSettings(
        name: String,
        description: String,
        postPermission: String?,
        slowmodeSeconds: Int,
        bannerUri: Uri?,
        avatarData: String? = null
    ) {
        val state = _uiState.value
        val grp = state.activeGroup ?: return
        viewModelScope.launch {
            try {
                val bannerData = if (bannerUri != null) {
                    withContext(Dispatchers.IO) {
                        MediaAttachmentHelper.renderGroupBannerDataUrl(getApplication<Application>().contentResolver, bannerUri)
                    }
                } else null
                api.updateGroupSettings(
                    baseUrl = state.serverUrl,
                    token = authToken,
                    groupId = grp.id,
                    name = name.trim(),
                    description = description.trim(),
                    postPermission = if (grp.myRole == "owner") postPermission else null,
                    slowmodeSeconds = slowmodeSeconds,
                    bannerData = bannerData,
                    avatarData = avatarData
                )
                refreshGroups()
                openGroupConversation(grp.id)
                _uiState.update { it.copy(statusMessage = "Group updated!", isError = false) }
            } catch (e: Exception) {
                setError(e.message ?: "Could not update group")
            }
        }
    }

    fun updateGroupAvatarData(groupId: Long, avatarData: String) {
        val state = _uiState.value
        viewModelScope.launch {
            runCatching {
                api.updateGroupSettings(
                    baseUrl = state.serverUrl,
                    token = authToken,
                    groupId = groupId,
                    name = null,
                    description = null,
                    postPermission = null,
                    slowmodeSeconds = null,
                    bannerData = null,
                    avatarData = avatarData
                )
            }.onSuccess {
                refreshGroups()
                if (_uiState.value.activeGroup?.id == groupId) {
                    openGroupConversation(groupId)
                }
                _uiState.update { it.copy(statusMessage = "Group profile photo updated!", isError = false) }
            }.onFailure { setError(it.message ?: "Could not update group photo") }
        }
    }

    fun addMemberToActiveGroup(usernameInput: String, role: String) {
        val state = _uiState.value
        val grp = state.activeGroup ?: return
        val id = identity ?: return
        val rawKey = activeGroupRawKey ?: return
        val cleaned = normalizeHandle(usernameInput)
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            try {
                val peer = api.getPeerProfile(state.serverUrl, authToken, cleaned)
                val wrapped = crypto.wrapGroupKeyForPeer(id.keyPair.private, peer.publicKey, rawKey)
                api.addGroupMember(state.serverUrl, authToken, grp.id, peer.username, wrapped.ciphertext, wrapped.iv, role)
                openGroupConversation(grp.id)
                _uiState.update { it.copy(statusMessage = "Invited @${peer.username} to group", isError = false) }
            } catch (e: Exception) {
                setError(e.message ?: "Could not invite user")
            }
        }
    }

    fun setGroupMemberRole(username: String, role: String) {
        val grp = _uiState.value.activeGroup ?: return
        viewModelScope.launch {
            runCatching { api.updateGroupMemberRole(_uiState.value.serverUrl, authToken, grp.id, username, role) }
                .onSuccess { openGroupConversation(grp.id) }
                .onFailure { setError(it.message ?: "Role update failed") }
        }
    }

    fun muteGroupMember(username: String, minutes: Int) {
        val grp = _uiState.value.activeGroup ?: return
        viewModelScope.launch {
            runCatching { api.muteGroupMember(_uiState.value.serverUrl, authToken, grp.id, username, minutes) }
                .onSuccess { openGroupConversation(grp.id) }
                .onFailure { setError(it.message ?: "Mute failed") }
        }
    }

    fun removeGroupMember(username: String) {
        val grp = _uiState.value.activeGroup ?: return
        viewModelScope.launch {
            runCatching { api.removeGroupMember(_uiState.value.serverUrl, authToken, grp.id, username) }
                .onSuccess {
                    if (username == _uiState.value.username) {
                        backToPeople()
                        refreshGroups()
                    } else {
                        openGroupConversation(grp.id)
                    }
                }
                .onFailure { setError(it.message ?: "Remove failed") }
        }
    }

    fun deleteActiveGroup() {
        val grp = _uiState.value.activeGroup ?: return
        deleteGroupById(grp.id)
    }

    fun deleteGroupById(groupId: Long) {
        viewModelScope.launch {
            runCatching { api.deleteGroup(_uiState.value.serverUrl, authToken, groupId) }
                .onSuccess {
                    if (_uiState.value.activeGroup?.id == groupId) {
                        backToPeople()
                    }
                    refreshGroups()
                    _uiState.update { it.copy(statusMessage = "Group deleted.", isError = false) }
                }
                .onFailure { setError(it.message ?: "Delete group failed") }
        }
    }

    fun refreshWorkspaceItems() {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            val items = runCatching { api.listWorkspaceItems(state.serverUrl, authToken, "all", "") }.getOrDefault(emptyList())
            _uiState.update { it.copy(workspaceItems = items) }
        }
    }

    fun createWorkspaceItem(
        scopeType: String,
        scopeId: String,
        itemType: String,
        title: String,
        details: String = "",
        subjectTag: String = "",
        assignedTo: String? = null,
        dueAt: String? = null
    ) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            runCatching {
                api.createWorkspaceItem(
                    state.serverUrl, authToken, scopeType, scopeId, itemType,
                    title, details, subjectTag, assignedTo, dueAt
                )
            }.onSuccess {
                refreshWorkspaceItems()
                _uiState.update { it.copy(statusMessage = "Saved!", isError = false) }
            }.onFailure { setError(it.message ?: "Failed to save item") }
        }
    }

    fun convertBubbleTo(bubble: ChatBubble, itemType: String) {
        val state = _uiState.value
        val scopeType = when {
            state.activeGroup != null -> "group"
            state.peerUsername.isNotBlank() -> "chat"
            else -> "personal"
        }
        val scopeId = when {
            state.activeGroup != null -> state.activeGroup.id.toString()
            state.peerUsername.isNotBlank() -> state.peerUsername
            else -> state.username
        }
        val title = bubble.text.ifBlank { bubble.fileName ?: "Encrypted message" }.take(140)
        createWorkspaceItem(
            scopeType = scopeType,
            scopeId = scopeId,
            itemType = itemType,
            title = title,
            details = "From @${bubble.sender}"
        )
    }

    fun toggleWorkspaceItem(itemId: Long) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            runCatching { api.toggleWorkspaceItem(state.serverUrl, authToken, itemId) }
                .onSuccess { refreshWorkspaceItems() }
                .onFailure { setError(it.message ?: "Update failed") }
        }
    }

    fun deleteWorkspaceItem(itemId: Long) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            runCatching { api.deleteWorkspaceItem(state.serverUrl, authToken, itemId) }
                .onSuccess { refreshWorkspaceItems() }
                .onFailure { setError(it.message ?: "Delete failed") }
        }
    }

    fun refreshMarketplace() {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            val list = runCatching { api.listMarketplace(state.serverUrl, authToken) }.getOrDefault(emptyList())
            _uiState.update { it.copy(marketplaceListings = list) }
        }
    }

    fun createMarketplaceListing(
        title: String,
        description: String,
        category: String,
        listingType: String,
        priceInr: Int,
        rentPeriod: String,
        campus: String
    ) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            runCatching {
                api.createMarketplaceListing(
                    state.serverUrl, authToken, title, description, category,
                    listingType, priceInr, rentPeriod, campus
                )
            }.onSuccess {
                refreshMarketplace()
                _uiState.update { it.copy(statusMessage = "Listing posted!", isError = false) }
            }.onFailure { setError(it.message ?: "Listing failed") }
        }
    }

    fun deleteMarketplaceListing(listingId: Long) {
        val state = _uiState.value
        if (authToken.isBlank()) return
        viewModelScope.launch {
            runCatching { api.deleteMarketplaceListing(state.serverUrl, authToken, listingId) }
                .onSuccess { refreshMarketplace() }
                .onFailure { setError(it.message ?: "Remove failed") }
        }
    }

    fun logout() {
        val app = getApplication<Application>()
        app.stopService(Intent(app, SafeMessNotificationService::class.java))
        val oldUser = _uiState.value.username
        val oldToken = authToken
        val serverUrl = _uiState.value.serverUrl.trim().trimEnd('/')
        prefs.edit()
            .remove("auth_token")
            .remove("auth_username")
            .remove("auth_handle")
            .remove("auth_display_name")
            .remove("auth_uid")
            .remove("fallback_config")
            .remove("show_online_status")
            .remove("app_lock_pin_salt")
            .remove("app_lock_pin_hash")
            .remove("app_lock_bio")
            .apply()
        cacheStore.clearDirectoryCache(oldUser)
        ImageBitmapCache.clear()
        synchronized(peerCryptoCache) { peerCryptoCache.clear() }
        fallbackConfig = null
        if (oldToken.isNotBlank()) {
            viewModelScope.launch { api.logoutSession(serverUrl, oldToken) }
        }
        reconnectJob?.cancel()
        unreachableBannerJob?.cancel()
        expirySweepJob?.cancel()
        unreachableBannerJob = null
        stopSupabaseFallback(clearState = true)
        val prev = webSocket
        webSocket = null
        activeWsParams = null
        isWsConnecting = false
        prev?.close(1000, "Logout")
        authToken = ""
        identity = null
        sharedSecret = null
        _uiState.update {
            SafeMessUiState(
                serverUrl = it.serverUrl,
                notificationsEnabled = it.notificationsEnabled,
                canUseBiometrics = it.canUseBiometrics
            )
        }
    }

    private fun setError(message: String) {
        _uiState.update { it.copy(isBusy = false, statusMessage = message, isError = true) }
    }

    override fun onCleared() {
        googlePollJob?.cancel()
        googlePollJob = null
        googlePollWakeup?.complete(Unit)
        googlePollWakeup = null
        networkCallback?.let { cb ->
            runCatching {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        reconnectJob?.cancel()
        unreachableBannerJob?.cancel()
        expirySweepJob?.cancel()
        stopSupabaseFallback(clearState = false)
        val prev = webSocket
        webSocket = null
        prev?.close(1000, "Cleared")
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
