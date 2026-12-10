package com.safemess.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.safemess.app.MainActivity
import com.safemess.app.R
import com.safemess.app.crypto.E2eeCryptoManager
import com.safemess.app.crypto.SecurePrefs
import com.safemess.app.network.SafeMessApi
import com.safemess.app.network.WsEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.WebSocket
import org.json.JSONObject
import javax.crypto.spec.SecretKeySpec

class SafeMessNotificationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val api = SafeMessApi()
    private lateinit var crypto: E2eeCryptoManager
    private lateinit var prefs: SecurePrefs

    @Volatile
    private var webSocket: WebSocket? = null
    @Volatile
    private var activeConnectionKey: String? = null
    @Volatile
    private var activeSecretOwner: String? = null
    private var reconnectJob: Job? = null
    private var reconnectDelayMs = 3000L
    @Volatile
    private var isServiceDestroyed = false
    private val sharedSecrets = mutableMapOf<String, SecretKeySpec>()

    companion object {
        private const val FG_CHANNEL_ID = "safemess_background"
        private const val MSG_CHANNEL_ID = "safemess_messages"
        private const val FG_NOTIF_ID = 1001
    }

    override fun onCreate() {
        super.onCreate()
        crypto = E2eeCryptoManager(applicationContext)
        prefs = SecurePrefs(applicationContext, "safemess_prefs")
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val enabled = prefs.getBoolean("notifications_enabled", true)
        val token = prefs.getString("auth_token", null)
        val username = prefs.getString("auth_username", null)
        val rawUrl = prefs.getString("server_url", null)?.trim()
        val serverUrl = if (rawUrl.isNullOrBlank() ||
            !rawUrl.startsWith("https://") ||
            rawUrl.contains("fedora.tail6fe4b7.ts.net") ||
            rawUrl.contains("trycloudflare.com")
        ) {
            "https://safemess.d1vy.in"
        } else {
            rawUrl
        }

        if (!enabled || token.isNullOrBlank() || username.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val fgNotif = NotificationCompat.Builder(this, FG_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("safeMess")
            .setContentText("Listening for encrypted messages")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(FG_NOTIF_ID, fgNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(FG_NOTIF_ID, fgNotif)
        }

        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (activeSecretOwner != username) {
            sharedSecrets.clear()
            activeSecretOwner = username
        }
        val nextKey = "$cleanUrl|$username|$token"
        if (activeConnectionKey == nextKey && webSocket != null) {
            return START_STICKY
        }
        connectBackgroundWs(cleanUrl, username, token, nextKey)
        return START_STICKY
    }

    private fun connectBackgroundWs(
        serverUrl: String,
        username: String,
        token: String,
        connKey: String = "$serverUrl|$username|$token"
    ) {
        if (isServiceDestroyed) return
        reconnectJob?.cancel()
        val prev = webSocket
        webSocket = null
        activeConnectionKey = connKey
        prev?.close(1000, "Service reconnect")
        webSocket = api.connectWebSocket(
            baseUrl = serverUrl,
            username = username,
            token = token,
            mode = "background",
            onConnected = { ws ->
                if (ws !== webSocket) return@connectWebSocket
                reconnectDelayMs = 3000L
            },
            onEvent = { event ->
                if (event is WsEvent.Message) {
                    scope.launch {
                        handleIncomingMessage(serverUrl, token, username, event)
                    }
                }
            },
            onDisconnected = { ws, reason ->
                if (ws !== webSocket) return@connectWebSocket
                webSocket = null
                activeConnectionKey = null
                if (isServiceDestroyed || reason == "Replaced by new connection") return@connectWebSocket
                val wait = reconnectDelayMs
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(15_000L)
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    delay(wait)
                    if (!isServiceDestroyed) {
                        connectBackgroundWs(serverUrl, username, token, connKey)
                    }
                }
            }
        )
    }

    private suspend fun handleIncomingMessage(serverUrl: String, token: String, myUsername: String, event: WsEvent.Message) {
        val msg = event.msg
        val preview = runCatching {
            val secret = sharedSecrets[msg.sender] ?: run {
                val id = crypto.ensureUserKeyPair(myUsername)
                val peer = api.getPeerProfile(serverUrl, token, msg.sender)
                val derived = crypto.deriveSharedAesKey(id.keyPair.private, peer.publicKey)
                sharedSecrets[msg.sender] = derived
                derived
            }
            val plain = crypto.decrypt(secret, msg.ciphertext, msg.iv)
            if (plain.startsWith("{")) {
                val obj = runCatching { JSONObject(plain) }.getOrNull()
                if (obj != null && obj.optString("__safemess__") == "media") {
                    when (obj.optString("kind")) {
                        "image" -> "Sent a photo"
                        "file" -> "Sent a document: ${obj.optString("name", "file")}"
                        else -> "Sent an attachment"
                    }
                } else plain
            } else {
                plain
            }
        }.getOrDefault("Sent you an encrypted message")

        showMessageNotification(msg.sender, preview)
    }

    private fun showMessageNotification(sender: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            sender.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, MSG_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(sender)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(sender.hashCode(), notification)
    }

    private fun createChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val fgChannel = NotificationChannel(
            FG_CHANNEL_ID,
            "Background Connection",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps safeMess connected in the background for notifications"
            setShowBadge(false)
        }
        val msgChannel = NotificationChannel(
            MSG_CHANNEL_ID,
            "Encrypted Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming safeMess notifications"
            enableVibration(true)
        }
        nm.createNotificationChannel(fgChannel)
        nm.createNotificationChannel(msgChannel)
    }

    override fun onDestroy() {
        isServiceDestroyed = true
        reconnectJob?.cancel()
        activeConnectionKey = null
        sharedSecrets.clear()
        val ws = webSocket
        webSocket = null
        ws?.close(1000, "Service destroyed")
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
