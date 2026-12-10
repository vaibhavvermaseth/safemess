package com.safemess.app.network

import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.net.toUri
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

class ApiHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

data class FallbackConfig(
    val enabled: Boolean,
    val supabaseUrl: String,
    val supabaseKey: String,
    val relayUrl: String,
    val fallbackToken: String,
    val inboxKey: String
) {
    fun toJsonString(): String = JSONObject().apply {
        put("enabled", enabled)
        put("supabase_url", supabaseUrl)
        put("supabase_key", supabaseKey)
        put("relay_url", relayUrl)
        put("fallback_token", fallbackToken)
        put("inbox_key", inboxKey)
    }.toString()

    companion object {
        fun fromJson(obj: JSONObject?): FallbackConfig? {
            if (obj == null || !obj.optBoolean("enabled", false)) return null
            val url = obj.optString("supabase_url", "")
            val key = obj.optString("supabase_key", "")
            val relay = obj.optString("relay_url", "")
            val token = obj.optString("fallback_token", "")
            val inbox = obj.optString("inbox_key", "")
            if (url.isBlank() || key.isBlank() || relay.isBlank() || token.isBlank() || inbox.isBlank()) return null
            return FallbackConfig(true, url, key, relay, token, inbox)
        }

        fun fromJsonString(raw: String?): FallbackConfig? {
            if (raw.isNullOrBlank()) return null
            return runCatching { fromJson(JSONObject(raw)) }.getOrNull()
        }
    }
}

data class AuthResult(
    val username: String,
    val token: String,
    val publicKey: String,
    val encryptedPrivateKey: String = "",
    val keySalt: String = "",
    val keyIv: String = "",
    val avatar: String = "",
    val handle: String = "",
    val displayName: String = "",
    val showOnlineStatus: Boolean = true,
    val fallback: FallbackConfig? = null
)

sealed class GoogleAuthOutcome {
    data class Success(val auth: AuthResult) : GoogleAuthOutcome()
    data class SignupRequired(val ticket: String, val suggestedUsername: String) : GoogleAuthOutcome()
}

sealed interface GooglePollStep {
    data object Pending : GooglePollStep
    data class Outcome(val value: GoogleAuthOutcome) : GooglePollStep
}

data class UserSummary(
    val username: String,
    val online: Boolean,
    val avatar: String = "",
    val handle: String = "",
    val displayName: String = ""
)

data class PeerProfile(
    val username: String,
    val publicKey: String,
    val avatar: String = "",
    val handle: String = "",
    val displayName: String = ""
)

data class BlockedUser(
    val username: String,
    val handle: String = "",
    val displayName: String = "",
    val avatar: String = "",
    val blockedAt: String = ""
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
    val expiresAt: String? = null,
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
    val expiresAt: String? = null,
    val reactions: Map<String, List<String>>
)

data class ScheduledMessageItem(
    val id: Long,
    val sender: String,
    val recipient: String,
    val ciphertext: String,
    val iv: String,
    val isMedia: Boolean,
    val replyToId: Long?,
    val expiresInSeconds: Int?,
    val scheduledFor: String,
    val status: String
)

data class GroupSummary(
    val id: Long,
    val name: String,
    val description: String = "",
    val category: String = "general",
    val parentGroupId: Long? = null,
    val owner: String = "",
    val bannerData: String = "",
    val avatarData: String = "",
    val postPermission: String = "everyone",
    val slowmodeSeconds: Int = 0,
    val myRole: String = "member",
    val wrappedGroupKey: String = "",
    val wrapIv: String = "",
    val wrappedBy: String = "",
    val wrappedByPublicKey: String = "",
    val memberCount: Int = 1,
    val createdAt: String = ""
)

data class GroupMemberItem(
    val username: String,
    val role: String,
    val status: String = "active",
    val mutedUntil: String? = null,
    val handle: String = "",
    val displayName: String = "",
    val avatar: String = "",
    val publicKey: String = ""
)

data class GroupInviteItem(
    val id: Long,
    val name: String,
    val description: String = "",
    val category: String = "general",
    val parentGroupId: Long? = null,
    val owner: String = "",
    val bannerData: String = "",
    val avatarData: String = "",
    val myRole: String = "member",
    val invitedBy: String = "",
    val inviterDisplayName: String = "",
    val inviterAvatar: String = ""
)

data class GroupListResult(
    val groups: List<GroupSummary>,
    val invites: List<GroupInviteItem>
)

data class GroupDetailResult(
    val group: GroupSummary,
    val members: List<GroupMemberItem>
)

data class GroupAuditLogItem(
    val id: Long,
    val action: String,
    val actor: String,
    val targetUser: String? = null,
    val messageId: Long? = null,
    val details: String = "",
    val createdAt: String = ""
)

data class WorkspaceItem(
    val id: Long,
    val scopeType: String,
    val scopeId: String,
    val itemType: String,
    val title: String,
    val details: String = "",
    val subjectTag: String = "",
    val assignedTo: String? = null,
    val dueAt: String? = null,
    val completed: Boolean = false,
    val createdBy: String = "",
    val createdAt: String = ""
)

data class MarketplaceListing(
    val id: Long,
    val seller: String,
    val sellerDisplayName: String = "",
    val sellerHandle: String = "",
    val title: String,
    val description: String = "",
    val category: String = "instrument",
    val listingType: String = "sell",
    val priceInr: Int = 0,
    val rentPeriod: String = "",
    val campus: String = "",
    val imageData: String = "",
    val status: String = "available",
    val createdAt: String = ""
)

data class AppVersionInfo(
    val available: Boolean,
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String
)

sealed class WsEvent {
    data class Message(val msg: WireMessage) : WsEvent()
    data class Ack(val id: Long, val iv: String, val expiresAt: String? = null) : WsEvent()
    data class Edited(val id: Long, val sender: String, val ciphertext: String, val iv: String) : WsEvent()
    data class Deleted(val id: Long) : WsEvent()
    data class Status(val id: Long, val deliveredAt: String?, val seenAt: String?) : WsEvent()
    data class Seen(val peer: String, val ids: List<Long>, val seenAt: String) : WsEvent()
    data class Reaction(val id: Long, val reactions: Map<String, List<String>>) : WsEvent()
    data class Pinned(val id: Long, val pinned: Boolean) : WsEvent()
    data class Typing(val sender: String, val isTyping: Boolean) : WsEvent()
    data class ScheduledSent(val scheduledId: Long, val msg: WireMessage) : WsEvent()
    data class GroupMessage(val groupId: Long, val msg: WireMessage) : WsEvent()
    data class GroupMessageDeleted(val groupId: Long, val id: Long) : WsEvent()
    data class GroupMessagePinned(val groupId: Long, val id: Long, val pinned: Boolean) : WsEvent()
    data class GroupMessageReaction(val groupId: Long, val id: Long, val reactions: Map<String, List<String>>) : WsEvent()
    data class GroupUpdated(val groupId: Long) : WsEvent()
    data class GroupInvite(val groupId: Long, val groupName: String, val invitedBy: String, val role: String) : WsEvent()
}

class SafeMessApi {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val healthClient = client.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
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

    suspend fun startGoogleSignIn(baseUrl: String): Pair<String, String> {
        val body = JSONObject().put("client", "android")
        val (startStatus, flow) = postAuth(baseUrl, "/api/oauth/google/start", body)
        requireAuthSuccess(startStatus, flow)
        return flow.getString("ticket") to flow.getString("url")
    }

    suspend fun pollGoogleSignInOnce(baseUrl: String, ticket: String): GooglePollStep {
        val poll = JSONObject().put("ticket", ticket)
        val (status, result) = postAuth(baseUrl, "/api/oauth/google/finish", poll)
        return when (status) {
            202 -> GooglePollStep.Pending
            428 -> GooglePollStep.Outcome(
                GoogleAuthOutcome.SignupRequired(
                    ticket = ticket,
                    suggestedUsername = result.optString("suggested_username", "")
                )
            )
            in 200..299 -> GooglePollStep.Outcome(GoogleAuthOutcome.Success(parseAuth(result)))
            else -> throw ApiHttpException(
                status,
                result.optString("detail").ifBlank { "Google sign-in failed ($status)" }
            )
        }
    }

    suspend fun startGoogleLink(baseUrl: String, token: String): Pair<String, String> {
        val body = JSONObject().put("client", "android")
        val (startStatus, flow) = postAuthWithToken(baseUrl, "/api/oauth/google/link/start", token, body)
        requireAuthSuccess(startStatus, flow)
        return flow.getString("ticket") to flow.getString("url")
    }

    suspend fun pollGoogleLinkOnce(baseUrl: String, token: String, ticket: String): Boolean {
        val poll = JSONObject().put("ticket", ticket)
        val (status, result) = postAuthWithToken(baseUrl, "/api/oauth/google/link/finish", token, poll)
        return when (status) {
            202 -> false
            in 200..299 -> true
            else -> throw ApiHttpException(
                status,
                result.optString("detail").ifBlank { "Google link failed ($status)" }
            )
        }
    }

    suspend fun completeGoogleSignup(
        baseUrl: String,
        ticket: String,
        username: String,
        password: String,
        publicKey: String,
        encryptedPrivateKey: String,
        keySalt: String,
        keyIv: String
    ): AuthResult {
        val bodyJson = JSONObject().apply {
            put("ticket", ticket)
            put("username", username)
            put("password", password)
            put("public_key", publicKey)
            put("encrypted_private_key", encryptedPrivateKey)
            put("key_salt", keySalt)
            put("key_iv", keyIv)
        }
        val (status, result) = postAuth(baseUrl, "/api/oauth/google/signup", bodyJson)
        requireAuthSuccess(status, result)
        return parseAuth(result)
    }

    suspend fun getGoogleLinkStatus(baseUrl: String, token: String): Pair<Boolean, Boolean> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/oauth/google/status")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext (false to false)
            val obj = JSONObject(res.body?.string().orEmpty())
            obj.optBoolean("enabled", false) to obj.optBoolean("linked", false)
        }
    }

    suspend fun unlinkGoogle(baseUrl: String, token: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/oauth/google/link")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Failed to unlink Google (${res.code})")
        }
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

    private suspend fun postAuthWithToken(
        baseUrl: String,
        path: String,
        token: String,
        body: JSONObject
    ): Pair<Int, JSONObject> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}$path")
            .header("Authorization", "Bearer $token")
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
                handle = parsed.optString("handle", parsed.getString("username")),
                displayName = parsed.optString("display_name", ""),
                showOnlineStatus = parsed.optBoolean("show_online_status", true),
                fallback = FallbackConfig.fromJson(parsed.optJSONObject("fallback"))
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
                            avatar = obj.optString("avatar", ""),
                            handle = obj.optString("handle", obj.getString("username")),
                            displayName = obj.optString("display_name", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun getPeerProfile(baseUrl: String, token: String, username: String): PeerProfile = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/users/${encodePath(username)}/public-key"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Could not fetch public key (${response.code})")
            }
            val obj = JSONObject(text)
            PeerProfile(
                username = obj.getString("username"),
                publicKey = obj.getString("public_key"),
                avatar = obj.optString("avatar", ""),
                handle = obj.optString("handle", obj.getString("username")),
                displayName = obj.optString("display_name", "")
            )
        }
    }

    suspend fun checkUsernameAvailability(baseUrl: String, username: String): Pair<Boolean, String?> =
        withContext(Dispatchers.IO) {
            val url = "${normalizeBaseUrl(baseUrl)}/api/users/check-username?username=${encodeQuery(username)}"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { res ->
                val obj = runCatching { JSONObject(res.body?.string().orEmpty()) }.getOrNull() ?: JSONObject()
                obj.optBoolean("available", false) to obj.optString("reason").takeIf { it.isNotBlank() }
            }
        }

    suspend fun updateHandleProfile(
        baseUrl: String,
        token: String,
        handle: String?,
        displayName: String?
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            if (!handle.isNullOrBlank()) put("handle", handle)
            if (displayName != null) put("display_name", displayName)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/profile/handle")
            .header("Authorization", "Bearer $token")
            .put(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
            if (!res.isSuccessful) {
                throw IllegalStateException(obj.optString("detail").ifBlank { "Profile update failed (${res.code})" })
            }
            obj.optString("handle", "") to obj.optString("display_name", "")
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
            if (res.code == 401 || res.code == 403) return@withContext null
            if (!res.isSuccessful) throw IllegalStateException("Server unavailable (${res.code})")
            val obj = JSONObject(res.body?.string().orEmpty())
            AuthResult(
                username = obj.getString("username"),
                token = token,
                publicKey = obj.getString("public_key"),
                avatar = obj.optString("avatar", ""),
                handle = obj.optString("handle", obj.getString("username")),
                displayName = obj.optString("display_name", ""),
                showOnlineStatus = obj.optBoolean("show_online_status", true),
                fallback = FallbackConfig.fromJson(obj.optJSONObject("fallback"))
            )
        }
    }

    suspend fun isServerHealthy(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/health")
                .get()
                .build()
            healthClient.newCall(request).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun syncFallbackNow(baseUrl: String, token: String) = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${normalizeBaseUrl(baseUrl)}/api/fallback/sync")
                .header("Authorization", "Bearer $token")
                .post("".toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().close()
        }
    }

    private suspend fun callRelay(
        cfg: FallbackConfig,
        action: String,
        params: JSONObject = JSONObject()
    ): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject(params.toString()).put("action", action)
        val request = Request.Builder()
            .url(cfg.relayUrl)
            .header("apikey", cfg.supabaseKey)
            .header("Authorization", "Bearer ${cfg.supabaseKey}")
            .header("x-safemess-token", cfg.fallbackToken)
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
            if (!res.isSuccessful) {
                throw IllegalStateException(obj.optString("detail").ifBlank { "Backup relay error (${res.code})" })
            }
            obj
        }
    }

    suspend fun relaySearchUsers(cfg: FallbackConfig, query: String): List<UserSummary> {
        val obj = callRelay(cfg, "search_users", JSONObject().put("query", query))
        val arr = obj.optJSONArray("users") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val u = arr.getJSONObject(i)
                add(
                    UserSummary(
                        username = u.getString("username"),
                        online = false,
                        avatar = u.optString("avatar", ""),
                        handle = u.optString("handle", u.getString("username")),
                        displayName = u.optString("display_name", "")
                    )
                )
            }
        }
    }

    suspend fun relayAddContactByHandle(cfg: FallbackConfig, handle: String): UserSummary {
        val cleaned = handle.trim().removePrefix("@").lowercase()
        val obj = callRelay(cfg, "add_contact_by_username", JSONObject().put("username", cleaned))
        val u = obj.getJSONObject("user")
        return UserSummary(
            username = u.getString("username"),
            online = false,
            avatar = u.optString("avatar", ""),
            handle = u.optString("handle", u.getString("username")),
            displayName = u.optString("display_name", "")
        )
    }

    suspend fun relayPeerProfile(cfg: FallbackConfig, username: String): PeerProfile {
        val obj = callRelay(cfg, "peer_profile", JSONObject().put("username", username))
        return PeerProfile(
            username = obj.getString("username"),
            publicKey = obj.getString("public_key"),
            avatar = obj.optString("avatar", ""),
            handle = obj.optString("handle", obj.getString("username")),
            displayName = obj.optString("display_name", "")
        )
    }

    suspend fun relayGetMessages(cfg: FallbackConfig, peer: String, afterId: Long = 0L): List<WireMessage> {
        val obj = callRelay(cfg, "history", JSONObject().put("peer", peer).put("after_id", afterId))
        val arr = obj.optJSONArray("messages") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) add(parseWireMessage(arr.getJSONObject(i)))
        }
    }

    suspend fun relaySendMessage(
        cfg: FallbackConfig,
        recipient: String,
        ciphertext: String,
        iv: String,
        isMedia: Boolean,
        replyToId: Long?,
        clientMsgId: String
    ): WireMessage {
        val params = JSONObject().apply {
            put("recipient", recipient)
            put("ciphertext", ciphertext)
            put("iv", iv)
            put("is_media", isMedia)
            put("client_msg_id", clientMsgId)
            if (replyToId != null && replyToId > 0L) put("reply_to_id", replyToId)
        }
        val obj = callRelay(cfg, "send", params)
        return parseWireMessage(obj.getJSONObject("message"))
    }

    suspend fun relaySendTyping(cfg: FallbackConfig, recipient: String, isTyping: Boolean) {
        runCatching {
            callRelay(cfg, "typing", JSONObject().put("recipient", recipient).put("is_typing", isTyping))
        }
    }

    fun connectSupabaseRealtime(
        cfg: FallbackConfig,
        onConnected: (WebSocket) -> Unit,
        onMessage: (WireMessage) -> Unit,
        onTyping: (String, Boolean) -> Unit,
        onDisconnected: (WebSocket, String) -> Unit
    ): WebSocket {
        val host = cfg.supabaseUrl.toUri().host ?: cfg.supabaseUrl.removePrefix("https://").trimEnd('/')
        val wsUrl = "wss://$host/realtime/v1/websocket?apikey=${encodeQuery(cfg.supabaseKey)}&vsn=1.0.0"
        val request = Request.Builder().url(wsUrl).build()
        return client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val join = JSONObject().apply {
                        put("topic", "realtime:inbox:${cfg.inboxKey}")
                        put("event", "phx_join")
                        put(
                            "payload",
                            JSONObject().put(
                                "config",
                                JSONObject()
                                    .put("broadcast", JSONObject().put("ack", false).put("self", false))
                                    .put("presence", JSONObject().put("enabled", false))
                                    .put("private", false)
                            )
                        )
                        put("ref", "1")
                        put("join_ref", "1")
                    }
                    webSocket.send(join.toString())
                    onConnected(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val frame = runCatching { JSONObject(text) }.getOrNull() ?: return
                    if (frame.optString("event") != "broadcast") return
                    val outer = frame.optJSONObject("payload") ?: return
                    val innerEvent = outer.optString("event")
                    val innerPayload = outer.optJSONObject("payload") ?: return
                    when (innerEvent) {
                        "message" -> runCatching { parseWireMessage(innerPayload) }.getOrNull()?.let(onMessage)
                        "typing" -> onTyping(
                            innerPayload.optString("sender", ""),
                            innerPayload.optBoolean("is_typing", false)
                        )
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    onDisconnected(webSocket, reason.ifBlank { "Closed ($code)" })
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onDisconnected(webSocket, t.message ?: "Realtime relay disconnected")
                }
            }
        )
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

    suspend fun logoutAllSessions(baseUrl: String, token: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/auth/logout-all")
            .header("Authorization", "Bearer $token")
            .post("".toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Logout all failed (${res.code})")
        }
    }

    suspend fun deleteAccount(baseUrl: String, token: String, password: String) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply { put("password", password) }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/profile/delete-account")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "Account deletion failed (${res.code})"
                throw IllegalStateException(detail)
            }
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

    suspend fun updateOnlinePrivacy(baseUrl: String, token: String, showOnlineStatus: Boolean): Boolean = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply { put("show_online_status", showOnlineStatus) }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/profile/privacy")
            .header("Authorization", "Bearer $token")
            .put(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val obj = runCatching { JSONObject(res.body?.string().orEmpty()) }.getOrNull()
            if (!res.isSuccessful) {
                throw IllegalStateException(obj?.optString("detail")?.takeIf { it.isNotBlank() } ?: "Privacy update failed (${res.code})")
            }
            obj?.optBoolean("show_online_status", showOnlineStatus) ?: showOnlineStatus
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
    ): Pair<String?, FallbackConfig?> = withContext(Dispatchers.IO) {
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
            val raw = res.body?.string().orEmpty()
            val obj = runCatching { JSONObject(raw) }.getOrNull()
            if (!res.isSuccessful) {
                val detail = obj?.optString("detail")
                throw IllegalStateException(detail?.takeIf { it.isNotBlank() } ?: "Password change failed")
            }
            val newTok = obj?.optString("token")?.takeIf { it.isNotBlank() }
            val newFb = FallbackConfig.fromJson(obj?.optJSONObject("fallback"))
            newTok to newFb
        }
    }

    suspend fun sendMessageHttp(
        baseUrl: String,
        token: String,
        recipient: String,
        ciphertext: String,
        iv: String,
        isMedia: Boolean = false,
        replyToId: Long? = null,
        clientMsgId: String,
        expiresInSeconds: Int? = null
    ): WireMessage = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("recipient", recipient)
            put("ciphertext", ciphertext)
            put("iv", iv)
            put("is_media", isMedia)
            put("client_msg_id", clientMsgId)
            if (replyToId != null && replyToId > 0L) put("reply_to_id", replyToId)
            if (expiresInSeconds != null && expiresInSeconds > 0) put("expires_in_seconds", expiresInSeconds)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/send")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "Failed to send message (${res.code})"
                throw ApiHttpException(res.code, detail)
            }
            val msgObj = JSONObject(raw).optJSONObject("message")
                ?: throw IllegalStateException("Malformed server send response")
            parseWireMessage(msgObj)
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
            if (!res.isSuccessful && res.code != 404) {
                throw ApiHttpException(res.code, "Failed to delete message (${res.code})")
            }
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
        sender = obj.optString("sender", ""),
        recipient = obj.optString("recipient", ""),
        ciphertext = obj.getString("ciphertext"),
        iv = obj.getString("iv"),
        edited = obj.optBoolean("edited", false),
        deliveredAt = obj.optString("delivered_at", "").ifBlank { null }.takeIf { it != "null" },
        seenAt = obj.optString("seen_at", "").ifBlank { null }.takeIf { it != "null" },
        reactions = parseReactionsMap(obj.optJSONObject("reactions")),
        pinned = obj.optBoolean("pinned", false),
        replyToId = if (obj.isNull("reply_to_id")) null else obj.optLong("reply_to_id", 0L).takeIf { it > 0L },
        expiresAt = obj.optString("expires_at", "").ifBlank { null }.takeIf { it != "null" },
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
                expiresAt = obj.optString("expires_at", "").ifBlank { null }.takeIf { it != "null" },
                reactions = parseReactionsMap(obj.optJSONObject("reactions"))
            )
        }
    }

    private fun parseScheduledItem(obj: JSONObject): ScheduledMessageItem = ScheduledMessageItem(
        id = obj.optLong("id", 0L),
        sender = obj.optString("sender", ""),
        recipient = obj.optString("recipient", ""),
        ciphertext = obj.optString("ciphertext", ""),
        iv = obj.optString("iv", ""),
        isMedia = obj.optBoolean("is_media", false),
        replyToId = if (obj.isNull("reply_to_id")) null else obj.optLong("reply_to_id", 0L).takeIf { it > 0L },
        expiresInSeconds = if (obj.isNull("expires_in_seconds")) null else obj.optInt("expires_in_seconds", 0).takeIf { it > 0 },
        scheduledFor = obj.optString("scheduled_for", ""),
        status = obj.optString("status", "pending")
    )

    suspend fun scheduleMessage(
        baseUrl: String,
        token: String,
        recipient: String,
        ciphertext: String,
        iv: String,
        isMedia: Boolean = false,
        replyToId: Long? = null,
        expiresInSeconds: Int? = null,
        scheduledForUtcIso: String
    ): ScheduledMessageItem = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("recipient", recipient)
            put("ciphertext", ciphertext)
            put("iv", iv)
            put("is_media", isMedia)
            if (replyToId != null && replyToId > 0L) put("reply_to_id", replyToId)
            if (expiresInSeconds != null && expiresInSeconds > 0) put("expires_in_seconds", expiresInSeconds)
            put("scheduled_for", scheduledForUtcIso)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/schedule")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Schedule failed (${res.code})")
            }
            parseScheduledItem(JSONObject(raw).getJSONObject("scheduled"))
        }
    }

    suspend fun listScheduledMessages(baseUrl: String, token: String, peer: String): List<ScheduledMessageItem> = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/messages/scheduled?peer=${java.net.URLEncoder.encode(peer, "UTF-8")}"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("scheduled") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    add(parseScheduledItem(arr.getJSONObject(i)))
                }
            }
        }
    }

    suspend fun cancelScheduledMessage(baseUrl: String, token: String, scheduledId: Long): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/messages/scheduled/$scheduledId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { it.isSuccessful }
    }

    private fun parseGroupSummary(obj: JSONObject): GroupSummary = GroupSummary(
        id = obj.optLong("id", 0L),
        name = obj.optString("name", ""),
        description = obj.optString("description", ""),
        category = obj.optString("category", "general"),
        parentGroupId = if (obj.isNull("parent_group_id")) null else obj.optLong("parent_group_id", 0L).takeIf { it > 0L },
        owner = obj.optString("owner", ""),
        bannerData = obj.optString("banner_data", ""),
        avatarData = obj.optString("avatar_data", ""),
        postPermission = obj.optString("post_permission", "everyone"),
        slowmodeSeconds = obj.optInt("slowmode_seconds", 0),
        myRole = obj.optString("my_role", "member"),
        wrappedGroupKey = obj.optString("wrapped_group_key", ""),
        wrapIv = obj.optString("wrap_iv", ""),
        wrappedBy = obj.optString("wrapped_by", ""),
        wrappedByPublicKey = obj.optString("wrapped_by_public_key", ""),
        memberCount = obj.optInt("member_count", 1),
        createdAt = obj.optString("created_at", "")
    )

    suspend fun listGroupsWithInvites(baseUrl: String, token: String): GroupListResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext GroupListResult(emptyList(), emptyList())
            val root = JSONObject(res.body?.string().orEmpty())
            val arr = root.optJSONArray("groups")
            val groups = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) add(parseGroupSummary(arr.getJSONObject(i)))
                }
            }
            val invArr = root.optJSONArray("invites")
            val invites = buildList {
                if (invArr != null) {
                    for (i in 0 until invArr.length()) {
                        val o = invArr.getJSONObject(i)
                        add(
                            GroupInviteItem(
                                id = o.optLong("id", 0L),
                                name = o.optString("name", ""),
                                description = o.optString("description", ""),
                                category = o.optString("category", "general"),
                                parentGroupId = if (o.isNull("parent_group_id")) null else o.optLong("parent_group_id", 0L).takeIf { it > 0L },
                                owner = o.optString("owner", ""),
                                bannerData = o.optString("banner_data", ""),
                                avatarData = o.optString("avatar_data", ""),
                                myRole = o.optString("my_role", "member"),
                                invitedBy = o.optString("invited_by", ""),
                                inviterDisplayName = o.optString("inviter_display_name", ""),
                                inviterAvatar = o.optString("inviter_avatar", "")
                            )
                        )
                    }
                }
            }
            GroupListResult(groups = groups, invites = invites)
        }
    }

    suspend fun respondGroupInvite(baseUrl: String, token: String, groupId: Long, accept: Boolean) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().put("accept", accept)
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/invites/respond")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(res.body?.string().orEmpty()).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Invite response failed (${res.code})")
            }
        }
    }

    suspend fun listGroups(baseUrl: String, token: String): List<GroupSummary> = listGroupsWithInvites(baseUrl, token).groups

    suspend fun createGroup(
        baseUrl: String,
        token: String,
        name: String,
        description: String,
        category: String,
        parentGroupId: Long?,
        postPermission: String,
        slowmodeSeconds: Int,
        bannerData: String,
        avatarData: String = "",
        wrappedGroupKey: String,
        wrapIv: String
    ): GroupSummary = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("name", name)
            put("description", description)
            put("category", category)
            if (parentGroupId != null && parentGroupId > 0L) put("parent_group_id", parentGroupId)
            put("post_permission", postPermission)
            put("slowmode_seconds", slowmodeSeconds)
            put("banner_data", bannerData)
            if (avatarData.isNotBlank()) put("avatar_data", avatarData)
            put("wrapped_group_key", wrappedGroupKey)
            put("wrap_iv", wrapIv)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Create group failed (${res.code})")
            }
            parseGroupSummary(JSONObject(raw).getJSONObject("group"))
        }
    }

    suspend fun getGroupDetail(baseUrl: String, token: String, groupId: Long): GroupDetailResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Could not load group (${res.code})")
            val obj = JSONObject(res.body?.string().orEmpty())
            val grp = parseGroupSummary(obj.getJSONObject("group"))
            val memArr = obj.optJSONArray("members")
            val members = buildList {
                if (memArr != null) {
                    for (i in 0 until memArr.length()) {
                        val m = memArr.getJSONObject(i)
                        add(
                            GroupMemberItem(
                                username = m.optString("username", ""),
                                role = m.optString("role", "member"),
                                status = m.optString("status", "active"),
                                mutedUntil = m.optString("muted_until", "").ifBlank { null }.takeIf { it != "null" },
                                handle = m.optString("handle", ""),
                                displayName = m.optString("display_name", ""),
                                avatar = m.optString("avatar", ""),
                                publicKey = m.optString("public_key", "")
                            )
                        )
                    }
                }
            }
            GroupDetailResult(group = grp.copy(memberCount = members.size), members = members)
        }
    }

    suspend fun updateGroupSettings(
        baseUrl: String,
        token: String,
        groupId: Long,
        name: String?,
        description: String?,
        postPermission: String?,
        slowmodeSeconds: Int?,
        bannerData: String?,
        avatarData: String? = null
    ) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            if (name != null) put("name", name)
            if (description != null) put("description", description)
            if (postPermission != null) put("post_permission", postPermission)
            if (slowmodeSeconds != null) put("slowmode_seconds", slowmodeSeconds)
            if (bannerData != null) put("banner_data", bannerData)
            if (avatarData != null) put("avatar_data", avatarData)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId")
            .header("Authorization", "Bearer $token")
            .put(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(res.body?.string().orEmpty()).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Update failed (${res.code})")
            }
        }
    }

    suspend fun addGroupMember(
        baseUrl: String,
        token: String,
        groupId: Long,
        username: String,
        wrappedGroupKey: String,
        wrapIv: String,
        role: String
    ) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("username", username)
            put("wrapped_group_key", wrappedGroupKey)
            put("wrap_iv", wrapIv)
            put("role", role)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/members")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(res.body?.string().orEmpty()).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Add member failed (${res.code})")
            }
        }
    }

    suspend fun updateGroupMemberRole(baseUrl: String, token: String, groupId: Long, username: String, role: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/members/${java.net.URLEncoder.encode(username, "UTF-8")}/role")
            .header("Authorization", "Bearer $token")
            .put(JSONObject().apply { put("role", role) }.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Role update failed (${res.code})")
        }
    }

    suspend fun muteGroupMember(baseUrl: String, token: String, groupId: Long, username: String, minutes: Int) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/members/${java.net.URLEncoder.encode(username, "UTF-8")}/mute")
            .header("Authorization", "Bearer $token")
            .post(JSONObject().apply { put("minutes", minutes) }.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Mute failed (${res.code})")
        }
    }

    suspend fun removeGroupMember(baseUrl: String, token: String, groupId: Long, username: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/members/${java.net.URLEncoder.encode(username, "UTF-8")}")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Remove failed (${res.code})")
        }
    }

    suspend fun deleteGroup(baseUrl: String, token: String, groupId: Long) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Delete group failed (${res.code})")
        }
    }

    suspend fun getGroupMessages(baseUrl: String, token: String, groupId: Long, afterId: Long = 0L): List<WireMessage> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/messages?after_id=$afterId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("messages") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) add(parseWireMessage(arr.getJSONObject(i)))
            }
        }
    }

    suspend fun sendGroupMessage(
        baseUrl: String,
        token: String,
        groupId: Long,
        ciphertext: String,
        iv: String,
        isMedia: Boolean = false,
        replyToId: Long? = null,
        expiresInSeconds: Int? = null
    ): WireMessage = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("ciphertext", ciphertext)
            put("iv", iv)
            put("is_media", isMedia)
            if (replyToId != null && replyToId > 0L) put("reply_to_id", replyToId)
            if (expiresInSeconds != null && expiresInSeconds > 0) put("expires_in_seconds", expiresInSeconds)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/messages")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Group send failed (${res.code})")
            }
            parseWireMessage(JSONObject(raw).getJSONObject("message"))
        }
    }

    suspend fun deleteGroupMessage(baseUrl: String, token: String, groupId: Long, messageId: Long) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/messages/$messageId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful && res.code != 404) {
                throw ApiHttpException(res.code, "Delete failed (${res.code})")
            }
        }
    }

    suspend fun pinGroupMessage(baseUrl: String, token: String, groupId: Long, messageId: Long): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/messages/$messageId/pin")
            .header("Authorization", "Bearer $token")
            .post("".toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Pin failed (${res.code})")
            JSONObject(res.body?.string().orEmpty()).optBoolean("pinned", false)
        }
    }

    suspend fun reactGroupMessage(baseUrl: String, token: String, groupId: Long, messageId: Long, emoji: String): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/messages/$messageId/react")
            .header("Authorization", "Bearer $token")
            .post(JSONObject().apply { put("emoji", emoji) }.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Reaction failed (${res.code})")
            parseReactionsMap(JSONObject(res.body?.string().orEmpty()).optJSONObject("reactions"))
        }
    }

    suspend fun getGroupAuditLogs(baseUrl: String, token: String, groupId: Long): List<GroupAuditLogItem> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/groups/$groupId/audit-logs")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("logs") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        GroupAuditLogItem(
                            id = o.optLong("id", 0L),
                            action = o.optString("action", ""),
                            actor = o.optString("actor", ""),
                            targetUser = o.optString("target_user", "").ifBlank { null }.takeIf { it != "null" },
                            messageId = if (o.isNull("message_id")) null else o.optLong("message_id", 0L).takeIf { it > 0L },
                            details = o.optString("details", ""),
                            createdAt = o.optString("created_at", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun listWorkspaceItems(
        baseUrl: String,
        token: String,
        scopeType: String = "all",
        scopeId: String = ""
    ): List<WorkspaceItem> = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/workspace/items?scope_type=${encodeQuery(scopeType)}&scope_id=${encodeQuery(scopeId)}"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("items") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        WorkspaceItem(
                            id = o.optLong("id", 0L),
                            scopeType = o.optString("scope_type", "personal"),
                            scopeId = o.optString("scope_id", ""),
                            itemType = o.optString("item_type", "task"),
                            title = o.optString("title", ""),
                            details = o.optString("details", ""),
                            subjectTag = o.optString("subject_tag", ""),
                            assignedTo = o.optString("assigned_to", "").ifBlank { null }.takeIf { it != "null" },
                            dueAt = o.optString("due_at", "").ifBlank { null }.takeIf { it != "null" },
                            completed = o.optInt("completed", 0) == 1 || o.optBoolean("completed", false),
                            createdBy = o.optString("created_by", ""),
                            createdAt = o.optString("created_at", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun createWorkspaceItem(
        baseUrl: String,
        token: String,
        scopeType: String,
        scopeId: String,
        itemType: String,
        title: String,
        details: String = "",
        subjectTag: String = "",
        assignedTo: String? = null,
        dueAt: String? = null
    ): WorkspaceItem = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("scope_type", scopeType)
            put("scope_id", scopeId)
            put("item_type", itemType)
            put("title", title)
            put("details", details)
            put("subject_tag", subjectTag)
            if (!assignedTo.isNullOrBlank()) put("assigned_to", assignedTo)
            if (!dueAt.isNullOrBlank()) put("due_at", dueAt)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/workspace/items")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(res.body?.string().orEmpty()).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Create item failed (${res.code})")
            }
            val o = JSONObject(res.body?.string().orEmpty()).getJSONObject("item")
            WorkspaceItem(
                id = o.optLong("id", 0L),
                scopeType = o.optString("scope_type", scopeType),
                scopeId = o.optString("scope_id", scopeId),
                itemType = o.optString("item_type", itemType),
                title = o.optString("title", title),
                details = o.optString("details", details),
                subjectTag = o.optString("subject_tag", subjectTag),
                assignedTo = o.optString("assigned_to", "").ifBlank { null }.takeIf { it != "null" },
                dueAt = o.optString("due_at", "").ifBlank { null }.takeIf { it != "null" },
                completed = o.optInt("completed", 0) == 1,
                createdBy = o.optString("created_by", ""),
                createdAt = o.optString("created_at", "")
            )
        }
    }

    suspend fun toggleWorkspaceItem(baseUrl: String, token: String, itemId: Long): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/workspace/items/$itemId/toggle")
            .header("Authorization", "Bearer $token")
            .post("".toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw ApiHttpException(res.code, "Toggle failed (${res.code})")
            JSONObject(res.body?.string().orEmpty()).optBoolean("completed", false)
        }
    }

    suspend fun deleteWorkspaceItem(baseUrl: String, token: String, itemId: Long) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/workspace/items/$itemId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful && res.code != 404) throw ApiHttpException(res.code, "Delete failed (${res.code})")
        }
    }

    suspend fun listMarketplace(
        baseUrl: String,
        token: String,
        query: String = "",
        listingType: String = "",
        category: String = ""
    ): List<MarketplaceListing> = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/marketplace?q=${encodeQuery(query)}&listing_type=${encodeQuery(listingType)}&category=${encodeQuery(category)}"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("listings") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        MarketplaceListing(
                            id = o.optLong("id", 0L),
                            seller = o.optString("seller", ""),
                            sellerDisplayName = o.optString("seller_display_name", ""),
                            sellerHandle = o.optString("seller_handle", ""),
                            title = o.optString("title", ""),
                            description = o.optString("description", ""),
                            category = o.optString("category", "instrument"),
                            listingType = o.optString("listing_type", "sell"),
                            priceInr = o.optInt("price_inr", 0),
                            rentPeriod = o.optString("rent_period", ""),
                            campus = o.optString("campus", ""),
                            imageData = o.optString("image_data", ""),
                            status = o.optString("status", "available"),
                            createdAt = o.optString("created_at", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun createMarketplaceListing(
        baseUrl: String,
        token: String,
        title: String,
        description: String,
        category: String,
        listingType: String,
        priceInr: Int,
        rentPeriod: String,
        campus: String
    ) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("title", title)
            put("description", description)
            put("category", category)
            put("listing_type", listingType)
            put("price_inr", priceInr)
            put("rent_period", rentPeriod)
            put("campus", campus)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/marketplace")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) {
                val detail = runCatching { JSONObject(res.body?.string().orEmpty()).optString("detail") }.getOrNull()
                throw ApiHttpException(res.code, detail?.takeIf { it.isNotBlank() } ?: "Listing failed (${res.code})")
            }
        }
    }

    suspend fun deleteMarketplaceListing(baseUrl: String, token: String, listingId: Long) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/marketplace/$listingId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful && res.code != 404) throw ApiHttpException(res.code, "Delete listing failed (${res.code})")
        }
    }

    suspend fun addContactByHandle(
        baseUrl: String,
        token: String,
        handle: String
    ): UserSummary = withContext(Dispatchers.IO) {
        val cleaned = handle.trim().removePrefix("@").lowercase()
        val bodyJson = JSONObject().apply { put("username", cleaned) }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/contacts/add")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            val obj = runCatching { JSONObject(text) }.getOrNull()
            if (!res.isSuccessful) {
                val detail = obj?.optString("detail")?.takeIf { it.isNotBlank() } ?: "Username not found (${res.code})"
                throw IllegalStateException(detail)
            }
            val u = obj?.getJSONObject("user") ?: throw IllegalStateException("Invalid response")
            UserSummary(
                username = u.getString("username"),
                online = u.optBoolean("online", false),
                avatar = u.optString("avatar", ""),
                handle = u.optString("handle", u.getString("username")),
                displayName = u.optString("display_name", "")
            )
        }
    }

    suspend fun getBlockedUsers(baseUrl: String, token: String): List<BlockedUser> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/contacts/blocked")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(request).execute().use { res ->
            val text = res.body?.string().orEmpty()
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
            if (!res.isSuccessful) {
                throw IllegalStateException(obj.optString("detail").ifBlank { "Failed to load blocked users (${res.code})" })
            }
            val arr = obj.optJSONArray("blocked") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val uname = item.optString("username", "")
                    if (uname.isNotBlank()) {
                        add(
                            BlockedUser(
                                username = uname,
                                handle = item.optString("handle", uname),
                                displayName = item.optString("display_name", ""),
                                avatar = item.optString("avatar", ""),
                                blockedAt = item.optString("blocked_at", "")
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun blockUser(baseUrl: String, token: String, username: String) = withContext(Dispatchers.IO) {
        val cleaned = username.trim().removePrefix("@").lowercase()
        val bodyJson = JSONObject().apply { put("username", cleaned) }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/contacts/block")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val obj = runCatching { JSONObject(res.body?.string().orEmpty()) }.getOrNull()
            if (!res.isSuccessful) {
                throw IllegalStateException(obj?.optString("detail")?.takeIf { it.isNotBlank() } ?: "Block failed (${res.code})")
            }
        }
    }

    suspend fun unblockUser(baseUrl: String, token: String, username: String) = withContext(Dispatchers.IO) {
        val cleaned = username.trim().removePrefix("@").lowercase()
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/contacts/block/${encodePath(cleaned)}")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        client.newCall(request).execute().use { res ->
            val obj = runCatching { JSONObject(res.body?.string().orEmpty()) }.getOrNull()
            if (!res.isSuccessful) {
                throw IllegalStateException(obj?.optString("detail")?.takeIf { it.isNotBlank() } ?: "Unblock failed (${res.code})")
            }
        }
    }

    suspend fun reportUser(
        baseUrl: String,
        token: String,
        username: String,
        reason: String,
        details: String,
        alsoBlock: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val cleaned = username.trim().removePrefix("@").lowercase()
        val bodyJson = JSONObject().apply {
            put("username", cleaned)
            put("reason", reason)
            put("details", details)
            put("also_block", alsoBlock)
        }
        val request = Request.Builder()
            .url("${normalizeBaseUrl(baseUrl)}/api/contacts/report")
            .header("Authorization", "Bearer $token")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(request).execute().use { res ->
            val obj = runCatching { JSONObject(res.body?.string().orEmpty()) }.getOrNull()
            if (!res.isSuccessful) {
                throw IllegalStateException(obj?.optString("detail")?.takeIf { it.isNotBlank() } ?: "Report failed (${res.code})")
            }
            obj?.optBoolean("blocked", alsoBlock) ?: alsoBlock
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

    fun connectWebSocket(
        baseUrl: String,
        username: String,
        token: String,
        mode: String = "foreground",
        onConnected: (WebSocket) -> Unit,
        onEvent: (WsEvent) -> Unit,
        onDisconnected: (WebSocket, String) -> Unit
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
                    onConnected(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val obj = runCatching { JSONObject(text) }.getOrNull() ?: return
                    when (obj.optString("type")) {
                        "message" -> onEvent(
                            WsEvent.Message(parseWireMessage(obj))
                        )
                        "group_message" -> {
                            val msgObj = obj.optJSONObject("message")
                            if (msgObj != null) {
                                val parsed = parseWireMessage(msgObj)
                                onEvent(WsEvent.GroupMessage(groupId = msgObj.optLong("group_id", 0L), msg = parsed))
                            }
                        }
                        "group_message_deleted" -> onEvent(
                            WsEvent.GroupMessageDeleted(
                                groupId = obj.optLong("group_id", 0L),
                                id = obj.optLong("id", 0L)
                            )
                        )
                        "group_message_pinned" -> onEvent(
                            WsEvent.GroupMessagePinned(
                                groupId = obj.optLong("group_id", 0L),
                                id = obj.optLong("id", 0L),
                                pinned = obj.optBoolean("pinned", false)
                            )
                        )
                        "group_message_reaction" -> onEvent(
                            WsEvent.GroupMessageReaction(
                                groupId = obj.optLong("group_id", 0L),
                                id = obj.optLong("id", 0L),
                                reactions = parseReactionsMap(obj.optJSONObject("reactions"))
                            )
                        )
                        "group_updated" -> onEvent(
                            WsEvent.GroupUpdated(groupId = obj.optLong("group_id", 0L))
                        )
                        "group_invite" -> onEvent(
                            WsEvent.GroupInvite(
                                groupId = obj.optLong("group_id", 0L),
                                groupName = obj.optString("group_name", "Group"),
                                invitedBy = obj.optString("invited_by", ""),
                                role = obj.optString("role", "member")
                            )
                        )
                        "scheduled_sent" -> {
                            val msgObj = obj.optJSONObject("message")
                            if (msgObj != null) {
                                onEvent(
                                    WsEvent.ScheduledSent(
                                        scheduledId = obj.optLong("scheduled_id", 0L),
                                        msg = parseWireMessage(msgObj)
                                    )
                                )
                            }
                        }
                        "ack" -> onEvent(
                            WsEvent.Ack(
                                id = obj.optLong("id", 0L),
                                iv = obj.optString("iv", ""),
                                expiresAt = obj.optString("expires_at", "").ifBlank { null }.takeIf { it != "null" }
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
                    onDisconnected(webSocket, reason.ifBlank { "Closed ($code)" })
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onDisconnected(webSocket, t.message ?: "WebSocket connection failed")
                }
            }
        )
    }
}
