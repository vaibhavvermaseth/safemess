package com.safemess.app.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream

internal object MediaAttachmentHelper {

    fun decodeSampledBitmap(rawBytes: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var inSampleSize = 1
        while (bounds.outHeight / (inSampleSize * 2) >= reqHeight && bounds.outWidth / (inSampleSize * 2) >= reqWidth) {
            inSampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        return BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
    }

    fun prepareAvatarDataUrl(resolver: ContentResolver, uri: Uri): String {
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot read selected image")
        if (rawBytes.size > 10 * 1024 * 1024) {
            throw IllegalStateException("Avatar image is too large (max 10 MB)")
        }
        val original = decodeSampledBitmap(rawBytes, 256, 256)
            ?: throw IllegalStateException("Invalid image file")
        var square: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            val size = minOf(original.width, original.height)
            val x = (original.width - size) / 2
            val y = (original.height - size) / 2
            square = Bitmap.createBitmap(original, x, y, size, size)
            scaled = square.scale(128, 128)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (scaled != null && scaled !== square && !scaled.isRecycled) scaled.recycle()
            if (square != null && square !== original && !square.isRecycled) square.recycle()
            if (!original.isRecycled) original.recycle()
        }
    }

    fun prepareOutgoingAttachment(resolver: ContentResolver, uri: Uri, mimeRaw: String, isImage: Boolean): Triple<String, Long, String> {
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot read selected file")
        if (rawBytes.size > 5 * 1024 * 1024) {
            throw IllegalStateException("File too large (max 5 MB)")
        }
        if (!isImage) {
            return Triple(mimeRaw, rawBytes.size.toLong(), Base64.encodeToString(rawBytes, Base64.NO_WRAP))
        }
        val maxDim = 1280
        val bmp = decodeSampledBitmap(rawBytes, maxDim, maxDim)
            ?: throw IllegalStateException("Invalid image")
        var scaled: Bitmap? = null
        try {
            scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
                bmp.scale(
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1)
                )
            } else {
                bmp
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            return Triple("image/jpeg", out.size().toLong(), Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
        } finally {
            if (scaled != null && scaled !== bmp && !scaled.isRecycled) scaled.recycle()
            if (!bmp.isRecycled) bmp.recycle()
        }
    }
}
