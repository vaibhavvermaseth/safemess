package com.safemess.app.ui

import android.content.Context
import android.util.Base64
import com.safemess.app.network.UserSummary
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class CachedChatData(
    val peerPublicKey: String,
    val peerAvatar: String,
    val messages: List<ChatBubble>
)

internal class LocalCacheStore(context: Context) {
    private val appContext = context.applicationContext

    private fun encodedPair(user1: String, user2: String): String {
        return listOf(user1, user2).sorted().joinToString("__") {
            Base64.encodeToString(it.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }
    }

    private fun mediaCacheDirFor(user1: String, user2: String): File {
        return File(appContext.filesDir, "media_cache/${encodedPair(user1, user2)}").apply { mkdirs() }
    }

    private fun chatCacheFileFor(user1: String, user2: String): File {
        val dir = File(appContext.filesDir, "chat_cache").apply { mkdirs() }
        return File(dir, "${encodedPair(user1, user2)}.json")
    }

    private fun directoryCacheFileFor(owner: String): File {
        val safeOwner = Base64.encodeToString(
            owner.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val dir = File(appContext.filesDir, "directory_cache").apply { mkdirs() }
        return File(dir, "$safeOwner.json")
    }

    private fun disappearTimerFileFor(user1: String, user2: String): File {
        val dir = File(appContext.filesDir, "disappear_timers").apply { mkdirs() }
        return File(dir, "${encodedPair(user1, user2)}.txt")
    }

    fun saveDisappearTimer(user1: String, user2: String, seconds: Int) {
        if (user1.isBlank() || user2.isBlank()) return
        runCatching {
            val file = disappearTimerFileFor(user1, user2)
            if (seconds > 0) file.writeText(seconds.toString())
            else file.delete()
        }
    }

    fun loadDisappearTimer(user1: String, user2: String): Int {
        if (user1.isBlank() || user2.isBlank()) return 0
        return runCatching {
            val f = disappearTimerFileFor(user1, user2)
            if (f.exists()) f.readText().trim().toIntOrNull()?.coerceAtLeast(0) ?: 0 else 0
        }.getOrDefault(0)
    }

    fun isBubbleExpired(b: ChatBubble, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val raw = b.expiresAt?.trim()?.takeIf { it.isNotBlank() } ?: return false
        val normalized = raw.replace("T", " ").substringBefore('.').removeSuffix("Z").take(19)
        val parsed = runCatching {
            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.parse(normalized)?.time
        }.getOrNull() ?: return false
        return parsed <= nowMillis
    }

    private fun hiddenMessagesFileFor(user1: String, user2: String): File {
        val dir = File(appContext.filesDir, "hidden_messages").apply { mkdirs() }
        return File(dir, "${encodedPair(user1, user2)}.json")
    }

    fun loadHiddenMessageKeys(user1: String, user2: String): Set<String> {
        if (user1.isBlank() || user2.isBlank()) return emptySet()
        val file = hiddenMessagesFileFor(user1, user2)
        if (!file.exists()) return emptySet()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun addHiddenMessageKeys(user1: String, user2: String, keys: Collection<String>) {
        if (user1.isBlank() || user2.isBlank() || keys.isEmpty()) return
        runCatching {
            val merged = loadHiddenMessageKeys(user1, user2).toMutableSet()
            keys.forEach { if (it.isNotBlank()) merged.add(it) }
            val arr = JSONArray()
            merged.forEach { arr.put(it) }
            hiddenMessagesFileFor(user1, user2).writeText(arr.toString())
        }
    }

    fun isBubbleHidden(b: ChatBubble, hiddenKeys: Set<String>): Boolean {
        if (hiddenKeys.isEmpty()) return false
        if (b.id > 0L && "id:${b.id}" in hiddenKeys) return true
        if (b.iv.isNotBlank() && "iv:${b.iv}" in hiddenKeys) return true
        return false
    }

    fun removeCachedMediaForPair(user1: String, user2: String, ids: Set<Long>, ivs: Set<String>) {
        if (ids.isEmpty() && ivs.isEmpty()) return
        val dir = mediaCacheDirFor(user1, user2)
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return
        files.forEach { file ->
            runCatching {
                val obj = JSONObject(file.readText())
                val id = obj.optLong("id", 0L)
                val iv = obj.optString("iv", "")
                if ((id > 0L && id in ids) || (iv.isNotBlank() && iv in ivs)) {
                    file.delete()
                }
            }
        }
    }

    fun saveUsersAndPreviews(
        owner: String,
        users: List<UserSummary>,
        previews: Map<String, ChatPreview>
    ) {
        if (owner.isBlank()) return
        runCatching {
            val usersArr = JSONArray()
            users.forEach { u ->
                usersArr.put(JSONObject().apply {
                    put("username", u.username)
                    put("handle", u.handle)
                    put("displayName", u.displayName)
                    put("avatar", u.avatar)
                    put("online", u.online)
                })
            }
            val prevObj = JSONObject()
            previews.forEach { (peer, p) ->
                prevObj.put(peer, JSONObject().apply {
                    put("lastText", p.lastText)
                    put("lastTime", p.lastTime)
                    put("lastSender", p.lastSender)
                    put("deliveredAt", p.deliveredAt ?: "")
                    put("seenAt", p.seenAt ?: "")
                })
            }
            val root = JSONObject().apply {
                put("users", usersArr)
                put("previews", prevObj)
            }
            directoryCacheFileFor(owner).writeText(root.toString())
        }
    }

    fun loadUsersAndPreviews(owner: String): Pair<List<UserSummary>, Map<String, ChatPreview>>? {
        if (owner.isBlank()) return null
        val file = directoryCacheFileFor(owner)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("users") ?: JSONArray()
            val users = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val uname = obj.optString("username", "")
                    if (uname.isNotBlank()) {
                        add(
                            UserSummary(
                                username = uname,
                                online = false, // Never show stale cached online indicators offline
                                avatar = obj.optString("avatar", ""),
                                handle = obj.optString("handle", uname),
                                displayName = obj.optString("displayName", "")
                            )
                        )
                    }
                }
            }
            val prevObj = root.optJSONObject("previews")
            val previews = linkedMapOf<String, ChatPreview>()
            if (prevObj != null) {
                val keys = prevObj.keys()
                while (keys.hasNext()) {
                    val peer = keys.next()
                    val item = prevObj.optJSONObject(peer) ?: continue
                    previews[peer] = ChatPreview(
                        lastText = item.optString("lastText", ""),
                        lastTime = item.optString("lastTime", ""),
                        lastSender = item.optString("lastSender", ""),
                        deliveredAt = item.optString("deliveredAt", "").ifBlank { null },
                        seenAt = item.optString("seenAt", "").ifBlank { null }
                    )
                }
            }
            users to previews
        }.getOrNull()
    }

    fun clearDirectoryCache(owner: String) {
        if (owner.isBlank()) return
        runCatching { directoryCacheFileFor(owner).delete() }
    }

    fun clearChatCache(user1: String, user2: String) {
        if (user1.isBlank() || user2.isBlank()) return
        runCatching { chatCacheFileFor(user1, user2).delete() }
        runCatching { mediaCacheDirFor(user1, user2).deleteRecursively() }
    }

    fun saveBubbleToMediaCache(user1: String, user2: String, bubble: ChatBubble) {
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
                if (!bubble.expiresAt.isNullOrBlank()) put("expiresAt", bubble.expiresAt)
            }
            file.writeText(json.toString())
        }
    }

    fun loadCachedMediaForPair(user1: String, user2: String): List<ChatBubble> {
        val dir = mediaCacheDirFor(user1, user2)
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val obj = JSONObject(file.readText())
                val iv = obj.optString("iv", "")
                val id = obj.optLong("id", 0L)
                ChatBubble(
                    id = id,
                    localKey = obj.optString("localKey", "cache_$iv"),
                    sender = obj.optString("sender", ""),
                    text = obj.optString("text", ""),
                    timestamp = obj.optString("timestamp", ""),
                    edited = obj.optBoolean("edited", false),
                    iv = iv,
                    mediaKind = obj.optString("mediaKind", "").ifBlank { null },
                    fileName = obj.optString("fileName", "").ifBlank { null },
                    mimeType = obj.optString("mimeType", "").ifBlank { null },
                    fileSize = obj.optLong("fileSize", 0L),
                    mediaBase64 = obj.optString("mediaBase64", "").ifBlank { null },
                    expiresAt = obj.optString("expiresAt", "").ifBlank { null }
                )
            }.getOrNull()
        }
    }

    fun mergeServerAndCachedMessages(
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
        return combined
            .filterNot { isBubbleExpired(it) }
            .sortedWith(compareBy<ChatBubble> { it.timestamp }.thenBy { it.id })
    }

    fun saveChatCache(
        user1: String,
        user2: String,
        peerPublicKey: String,
        peerAvatar: String,
        messages: List<ChatBubble>
    ) {
        runCatching {
            val arr = JSONArray()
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
                    if (!b.expiresAt.isNullOrBlank()) put("expiresAt", b.expiresAt)
                    val rObj = JSONObject()
                    b.reactions.forEach { (k, v) ->
                        val uArr = JSONArray()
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

    fun loadChatCache(user1: String, user2: String): CachedChatData? {
        val file = chatCacheFileFor(user1, user2)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("messages") ?: JSONArray()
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
                            replyToId = if (obj.isNull("replyToId")) null else obj.optLong("replyToId", 0L).takeIf { it > 0L },
                            expiresAt = obj.optString("expiresAt", "").ifBlank { null }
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
}
