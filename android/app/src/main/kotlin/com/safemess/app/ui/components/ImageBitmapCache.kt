package com.safemess.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.security.MessageDigest

internal object ImageBitmapCache {
    private const val MAX_CACHE_BYTES = 12 * 1024 * 1024 // 12 MiB

    private data class CachedImage(
        val bitmap: ImageBitmap,
        val byteCount: Int
    )

    private val cache = object : LruCache<String, CachedImage>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: CachedImage): Int = value.byteCount.coerceAtLeast(1)
    }

    private fun hashKey(prefix: String, payload: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return "$prefix:$hex:${payload.length}"
    }

    fun decodeAvatar(avatarDataUrl: String): ImageBitmap? {
        if (!avatarDataUrl.startsWith("data:image")) return null
        val key = hashKey("av", avatarDataUrl)
        cache.get(key)?.let { return it.bitmap }

        return runCatching {
            val b64 = avatarDataUrl.substringAfter("base64,")
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            if (bytes.size > 1_500_000) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
            val imageBitmap = bmp.asImageBitmap()
            cache.put(key, CachedImage(imageBitmap, bmp.allocationByteCount))
            imageBitmap
        }.getOrNull()
    }

    fun decodeMessageImage(mediaBase64: String): ImageBitmap? {
        if (mediaBase64.isBlank()) return null
        val key = hashKey("msg", mediaBase64)
        cache.get(key)?.let { return it.bitmap }

        return runCatching {
            val cleanB64 = if (mediaBase64.startsWith("data:image")) {
                mediaBase64.substringAfter("base64,")
            } else {
                mediaBase64
            }
            val bytes = Base64.decode(cleanB64, Base64.DEFAULT)
            val opts = BitmapFactory.Options().apply {
                if (bytes.size > 1_500_000) inSampleSize = 2
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
            val imageBitmap = bmp.asImageBitmap()
            cache.put(key, CachedImage(imageBitmap, bmp.allocationByteCount))
            imageBitmap
        }.getOrNull()
    }

    fun clear() {
        cache.evictAll()
    }
}
