package com.safemess.app.network

import android.net.Uri
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AuthResult(
    val username: String,
    val token: String,
    val publicKey: String,
    val encryptedPrivateKey: String = "",
    val keySalt: String = "",
    val keyIv: String = "",
    val avatar: String = "",
    val uid: String = ""
)

data class UserSummary(
    val username: String,
    val online: Boolean,
    val avatar: String = ""
)

data class PeerProfile(
    val username: String,
    val publicKey: String,
    val avatar: String = ""
)

data class WireMessage(
    val id: Long,
    val sender: String,
    val recipient: String,
    val ciphertext: String,
    val iv: String,
    val edited: Boolean = false,
    val deliveredAt: String? = null,
    val seenAt: String? = null,
    val reactions: Map<String, List<String>> = emptyMap(),
    val pinned: Boolean = false,
    val replyToId: Long? = null,
    val timestamp: String
)

data class MessageInfo(
    val id: Long,
    val sender: String,
    val recipient: String,
    val sentAt: String,
    val deliveredAt: String?,
    val seenAt: String?,
    val edited: Boolean,
    val pinned: Boolean,
    val reactions: Map<String, List<String>>
)

data class AppVersionInfo(
    val available: Boolean,
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String
)

sealed class WsEvent {
    data class Message(val msg: WireMessage) : WsEvent()
    data class Ack(val id: Long, val iv: String) : WsEvent()
    data class Edited(val id: Long, val sender: String, val ciphertext: String, val iv: String) : WsEvent()
    data class Deleted(val id: Long) : WsEvent()
    data class Status(val id: Long, val deliveredAt: String?, val seenAt: String?) : WsEvent()
    data class Seen(val peer: String, val ids: List<Long>, val seenAt: String) : WsEvent()
    data class Reaction(val id: Long, val reactions: Map<String, List<String>>) : WsEvent()
    data class Pinned(val id: Long, val pinned: Boolean) : WsEvent()
    data class Typing(val sender: String, val isTyping: Boolean) : WsEvent()
}

class SafeMessApi {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .pingInterval(45, TimeUnit.SECONDS)
        .build()

    private fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    private fun encodePath(value: String): String = Uri.encode(value)

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")

    suspend fun register(
        baseUrl: String,
        username: String,
        password: String,
        publicKey: String,
        encryptedPrivateKey: String = "",
        keySalt: String = "",
        keyIv: String = ""
    ): AuthResult = authenticate(
        baseUrl, "/api/register", username, password, publicKey, encryptedPrivateKey, keySalt, keyIv
    )

    suspend fun login(
        baseUrl: String,
        username: String,
        password: String
    ): AuthResult = authenticate(baseUrl, "/api/login", username, password, null, "", "", "")

    suspend fun googleSignInEnabled(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/oauth/google/config")
            .build()
        client.newCall(request).execute().use {
            it.isSuccessful && JSONObject(it.body?.string().orEmpty()).optBoolean("enabled")
        }
    }

    suspend fun loginWithGoogle(
        baseUrl: String,
        username: String,
        password: String,
        openBrowser: (String) -> Unit
    ): AuthResult {
        val (startStatus, flow) = postAuth(baseUrl, "/api/oauth/google/start", JSONObject())
        requireAuthSuccess(startStatus, flow)
        val ticket = flow.getString("ticket")
        openBrowser(flow.getString("url"))
        val poll = JSONObject().put("ticket", ticket)
        val expires = SystemClock.elapsedRealtime() + 300_000
        while (SystemClock.elapsedRealtime() < expires) {
            val (status, result) = postAuth(baseUrl, "/api/oauth/google/finish", poll)
            when (status) {
                202 -> delay(1500)
                428 -> {
                    check(username.isNotBlank()) { "Enter your SafeMess username to link Google." }
                    val (linkStatus, linked) = postAuth(
                        baseUrl, "/api/oauth/google/finish",
                        JSONObject().put("ticket", ticket).put("username", username).put("password", password)
                    )
                    requireAuthSuccess(linkStatus, linked)
                    return parseAuth(linked)
                }
                else -> {
                    requireAuthSuccess(status, result)
                    return parseAuth(result)
                }
            }
        }
        error("Google sign-in expired.")
    }

    private suspend fun authenticate(
        baseUrl: String,
        path: String,
        username: String,
        password: String,
        publicKey: String?,
        encryptedPrivateKey: String,
        keySalt: String,
        keyIv: String
    ): AuthResult {
        val bodyJson = JSONObject().apply {
            put("username", username)
            put("password", password)
            if (publicKey != null) put("public_key", publicKey)
            if (encryptedPrivateKey.isNotEmpty()) put("encrypted_private_key", encryptedPrivateKey)
            if (keySalt.isNotEmpty()) put("key_salt", keySalt)
            if (keyIv.isNotEmpty()) put("key_iv", keyIv)
        }
        val (status, result) = postAuth(baseUrl, path, bodyJson)
        requireAuthSuccess(status, result)
        return parseAuth(result)
    }

    private suspend fun postAuth(baseUrl: String, path: String, body: JSONObject): Pair<Int, JSONObject> =
        withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}$path")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val fallback = if (response.isSuccessful) "Empty response from server" else "Request failed (${response.code})"
            val json = runCatching { JSONObject(text) }.getOrElse {
                throw IllegalStateException(fallback, it)
            }
            response.code to json
        }
    }

    private fun requireAuthSuccess(status: Int, result: JSONObject) {
        if (status !in 200..299) {
            throw IllegalStateException(result.optString("detail").ifBlank { "Request failed ($status)" })
        }
    }

    private fun parseAuth(parsed: JSONObject): AuthResult = AuthResult(
                username = parsed.getString("username"),
                token = parsed.getString("token"),
                publicKey = parsed.getString("public_key"),
                encryptedPrivateKey = parsed.optString("encrypted_private_key", ""),
                keySalt = parsed.optString("key_salt", ""),
                keyIv = parsed.optString("key_iv", ""),
                avatar = parsed.optString("avatar", ""),
                uid = parsed.optString("uid", "")
    )

    suspend fun uploadKeyBackup(
        baseUrl: String,
        token: String,
        publicKey: String,
        encryptedPrivateKey: String,
        keySalt: String,
        keyIv: String
    ) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("public_key", publicKey)
            put("encrypted_private_key", encryptedPrivateKey)
            put("key_salt", keySalt)
            put("key_iv", keyIv)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/keys/backup")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().close()
    }

    suspend fun searchUsers(
        baseUrl: String,
        token: String,
        query: String
    ): List<UserSummary> = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/users/search?q=${encodeQuery(query)}"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Search failed (${response.code})")
            }
            val arr = JSONObject(text).optJSONArray("users") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        UserSummary(
                            username = obj.getString("username"),
                            online = obj.optBoolean("online", false),
                            avatar = obj.optString("avatar", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun getPeerProfile(baseUrl: String, username: String): PeerProfile = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/users/${encodePath(username)}/public-key"
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Could not fetch public key (${response.code})")
            }
            val obj = JSONObject(text)
            PeerProfile(
                username = obj.getString("username"),
                publicKey = obj.getString("public_key"),
                avatar = obj.optString("avatar", "")
            )
        }
    }

    suspend fun getLatestVersion(baseUrl: String): AppVersionInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/app/version")
                .get()
                .build()
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val obj = JSONObject(res.body?.string().orEmpty())
                AppVersionInfo(
                    available = obj.optBoolean("available", false),
                    versionCode = obj.optInt("version_code", 1),
                    versionName = obj.optString("version_name", "1.0.0"),
                    apkUrl = obj.optString("apk_url", "/api/app/download")
                )
            }
        }.getOrNull()
    }

    suspend fun downloadApkToFile(
        baseUrl: String,
        apkPath: String,
        destFile: java.io.File,
        onProgress: (Float) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val fullUrl = if (apkPath.startsWith("http")) apkPath else "${normalizeBaseUrl(baseUrl)}$apkPath"
        val downloadClient = client.newBuilder()
            .readTimeout(180, TimeUnit.SECONDS)
            .callTimeout(300, TimeUnit.SECONDS)
            .build()

        if (destFile.exists()) destFile.delete()
        var downloaded = 0L
        var totalBytes = -1L
        var lastError: Exception? = null

        for (attempt in 1..4) {
            try {
                val reqBuilder = Request.Builder().url(fullUrl).get()
                if (downloaded > 0L) {
                    reqBuilder.header("Range", "bytes=$downloaded-")
                }
                downloadClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (!res.isSuccessful && res.code != 206) {
                        throw IllegalStateException("Download failed (${res.code})")
                    }
                    val body = res.body ?: throw IllegalStateException("Empty APK response")
                    val isPartial = res.code == 206
                    if (!isPartial && downloaded > 0L) {
                        downloaded = 0L
                        if (destFile.exists()) destFile.delete()
                    }
                    val len = body.contentLength()
                    if (totalBytes <= 0L && len > 0L) {
                        totalBytes = if (isPartial) downloaded + len else len
                    }

                    val buffer = ByteArray(16 * 1024)
                    body.byteStream().use { input ->
                        java.io.FileOutputStream(destFile, isPartial).use { out ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                out.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                if (totalBytes <= 0L || downloaded >= totalBytes) {
                    return@withContext
                }
            } catch (e: Exception) {
                lastError = e
                if (attempt == 4) throw e
            }
        }
        if (totalBytes > 0L && downloaded < totalBytes) {
            throw lastError ?: IllegalStateException("Incomplete APK download ($downloaded / $totalBytes bytes)")
        }
    }

    suspend fun getSessionMe(baseUrl: String, token: String): AuthResult? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/auth/me")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext null
            val obj = JSONObject(res.body?.string().orEmpty())
            AuthResult(
                username = obj.getString("username"),
                token = token,
                publicKey = obj.getString("public_key"),
                avatar = obj.optString("avatar", ""),
                uid = obj.optString("uid", "")
            )
        }
    }

    suspend fun logoutSession(baseUrl: String, token: String) = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/logout")
                .header("Authorization", "Bearer $token")
                .post("".toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().close()
        }
    }

    suspend fun updateAvatar(baseUrl: String, token: String, avatarDataUrl: String) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply { put("avatar", avatarDataUrl) }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/profile/avatar")
            .header("Authorization", "Bearer $token")
            .put(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Failed to update avatar (${res.code})")
        }
    }

    suspend fun changePassword(
        baseUrl: String,
        token: String,
        currentPassword: String,
        newPassword: String,
        encryptedPrivateKey: String,
        keySalt: String,
        keyIv: String
    ) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("current_password", currentPassword)
            put("new_password", newPassword)
            put("encrypted_private_key", encryptedPrivateKey)
            put("key_salt", keySalt)
            put("key_iv", keyIv)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/profile/change-password")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(res.body?.string().orEmpty()).optString("detail") }.getOrNull()
                throw IllegalStateException(detail?.takeIf { it.isNotBlank() } ?: "Password change failed")
            }
        }
    }

    suspend fun editMessage(
        baseUrl: String,
        token: String,
        messageId: Long,
        ciphertext: String,
        iv: String
    ) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("ciphertext", ciphertext)
            put("iv", iv)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/$messageId")
            .header("Authorization", "Bearer $token")
            .put(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Failed to edit message (${res.code})")
        }
    }

    suspend fun deleteMessage(baseUrl: String, token: String, messageId: Long) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/$messageId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Failed to delete message (${res.code})")
        }
    }

    private fun parseReactionsMap(obj: JSONObject?): Map<String, List<String>> {
        if (obj == null) return emptyMap()
        val result = linkedMapOf<String, List<String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val emoji = keys.next()
            val arr = obj.optJSONArray(emoji) ?: continue
            val users = buildList {
                for (i in 0 until arr.length()) {
                    val u = arr.optString(i, "")
                    if (u.isNotBlank()) add(u)
                }
            }
            if (users.isNotEmpty()) result[emoji] = users
        }
        return result
    }

    private fun parseWireMessage(obj: JSONObject): WireMessage = WireMessage(
        id = obj.optLong("id", 0L),
        sender = obj.getString("sender"),
        recipient = obj.getString("recipient"),
        ciphertext = obj.getString("ciphertext"),
        iv = obj.getString("iv"),
        edited = obj.optBoolean("edited", false),
        deliveredAt = obj.optString("delivered_at", "").ifBlank { null }.takeIf { it != "null" },
        seenAt = obj.optString("seen_at", "").ifBlank { null }.takeIf { it != "null" },
        reactions = parseReactionsMap(obj.optJSONObject("reactions")),
        pinned = obj.optBoolean("pinned", false),
        replyToId = if (obj.isNull("reply_to_id")) null else obj.optLong("reply_to_id", 0L).takeIf { it > 0L },
        timestamp = obj.optString("timestamp", "")
    )

    suspend fun reactToMessage(baseUrl: String, token: String, messageId: Long, emoji: String): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply { put("emoji", emoji) }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/$messageId/react")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Reaction failed (${res.code})")
            val obj = JSONObject(res.body?.string().orEmpty())
            parseReactionsMap(obj.optJSONObject("reactions"))
        }
    }

    suspend fun pinMessage(baseUrl: String, token: String, messageId: Long): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/$messageId/pin")
            .header("Authorization", "Bearer $token")
            .post("".toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Pin failed (${res.code})")
            JSONObject(res.body?.string().orEmpty()).optBoolean("pinned", false)
        }
    }

    suspend fun markMessagesSeen(baseUrl: String, token: String, peer: String) = withContext(Dispatchers.IO) {
        runCatching {
            val bodyJson = JSONObject().apply { put("peer", peer) }
            val request = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/messages/mark-seen")
                .header("Authorization", "Bearer $token")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().close()
        }
    }

    suspend fun getMessageInfo(baseUrl: String, token: String, messageId: Long): MessageInfo = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/$messageId/info")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Info unavailable (${res.code})")
            val obj = JSONObject(res.body?.string().orEmpty())
            MessageInfo(
                id = obj.optLong("id", messageId),
                sender = obj.optString("sender", ""),
                recipient = obj.optString("recipient", ""),
                sentAt = obj.optString("sent_at", ""),
                deliveredAt = obj.optString("delivered_at", "").ifBlank { null }.takeIf { it != "null" },
                seenAt = obj.optString("seen_at", "").ifBlank { null }.takeIf { it != "null" },
                edited = obj.optBoolean("edited", false),
                pinned = obj.optBoolean("pinned", false),
                reactions = parseReactionsMap(obj.optJSONObject("reactions"))
            )
        }
    }

    suspend fun addContactByUid(
        baseUrl: String,
        token: String,
        uid: String
    ): UserSummary = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply { put("uid", uid.trim().lowercase()) }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/contacts/add")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            val obj = runCatching { JSONObject(text) }.getOrNull()
            if (!res.isSuccessful) {
                val detail = obj?.optString("detail")?.takeIf { it.isNotBlank() } ?: "UID not found (${res.code})"
                throw IllegalStateException(detail)
            }
            val u = obj?.getJSONObject("user") ?: throw IllegalStateException("Invalid response")
            UserSummary(
                username = u.getString("username"),
                online = u.optBoolean("online", false),
                avatar = u.optString("avatar", "")
            )
        }
    }

    suspend fun ackMediaDelivered(baseUrl: String, token: String, messageId: Long) = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/messages/$messageId/ack-delivered")
                .header("Authorization", "Bearer $token")
                .post("".toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().close()
        }
    }

    suspend fun getMessages(
        baseUrl: String,
        token: String,
        user1: String,
        user2: String,
        afterId: Long = 0L
    ): List<WireMessage> = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/messages/${encodePath(user1)}/${encodePath(user2)}?after_id=$afterId"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Failed to load history (${response.code})")
            }
            val arr = JSONObject(text).optJSONArray("messages") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    add(parseWireMessage(arr.getJSONObject(i)))
                }
            }
        }
    }

    suspend fun sendDiagnosticLog(
        baseUrl: String,
        token: String,
        level: String,
        event: String,
        details: String
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val json = JSONObject().apply {
                put("level", level)
                put("event", event)
                put("details", details)
                put("user_agent", "safeMess-Android/${Build.VERSION.RELEASE}")
            }
            val request = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/logs")
                .header("Authorization", "Bearer $token")
                .post(json.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().close()
        }
    }

    fun connectWebSocket(
        baseUrl: String,
        username: String,
        token: String,
        mode: String = "foreground",
        onConnected: () -> Unit,
        onEvent: (WsEvent) -> Unit,
        onDisconnected: (String) -> Unit
    ): WebSocket {
        val clean = normalizeBaseUrl(baseUrl)
        val wsBase = when {
            clean.startsWith("https://") -> "wss://" + clean.removePrefix("https://")
            clean.startsWith("http://") -> "ws://" + clean.removePrefix("http://")
            else -> "wss://$clean"
        }
        val wsUrl = "$wsBase/ws/${encodePath(username)}?token=${encodeQuery(token)}&mode=${encodeQuery(mode)}"
        val request = Request.Builder().url(wsUrl).build()

        return client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    onConnected()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val obj = runCatching { JSONObject(text) }.getOrNull() ?: return
                    when (obj.optString("type")) {
                        "message" -> onEvent(
                            WsEvent.Message(parseWireMessage(obj))
                        )
                        "ack" -> onEvent(
                            WsEvent.Ack(
                                id = obj.optLong("id", 0L),
                                iv = obj.optString("iv", "")
                            )
                        )
                        "message_edited" -> onEvent(
                            WsEvent.Edited(
                                id = obj.optLong("id", 0L),
                                sender = obj.getString("sender"),
                                ciphertext = obj.getString("ciphertext"),
                                iv = obj.getString("iv")
                            )
                        )
                        "message_deleted" -> onEvent(
                            WsEvent.Deleted(id = obj.optLong("id", 0L))
                        )
                        "message_status" -> onEvent(
                            WsEvent.Status(
                                id = obj.optLong("id", 0L),
                                deliveredAt = obj.optString("delivered_at", "").ifBlank { null }.takeIf { it != "null" },
                                seenAt = obj.optString("seen_at", "").ifBlank { null }.takeIf { it != "null" }
                            )
                        )
                        "messages_seen" -> {
                            val idsArr = obj.optJSONArray("ids")
                            val ids = buildList {
                                if (idsArr != null) {
                                    for (i in 0 until idsArr.length()) add(idsArr.optLong(i, 0L))
                                }
                            }
                            onEvent(
                                WsEvent.Seen(
                                    peer = obj.optString("peer", ""),
                                    ids = ids,
                                    seenAt = obj.optString("seen_at", "")
                                )
                            )
                        }
                        "message_reaction" -> onEvent(
                            WsEvent.Reaction(
                                id = obj.optLong("id", 0L),
                                reactions = parseReactionsMap(obj.optJSONObject("reactions"))
                            )
                        )
                        "message_pinned" -> onEvent(
                            WsEvent.Pinned(
                                id = obj.optLong("id", 0L),
                                pinned = obj.optBoolean("pinned", false)
                            )
                        )
                        "typing" -> onEvent(
                            WsEvent.Typing(
                                sender = obj.optString("sender", ""),
                                isTyping = obj.optBoolean("is_typing", false)
                            )
                        )
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    onDisconnected(reason.ifBlank { "Closed ($code)" })
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onDisconnected(t.message ?: "WebSocket connection failed")
                }
            }
        )
    }
}
