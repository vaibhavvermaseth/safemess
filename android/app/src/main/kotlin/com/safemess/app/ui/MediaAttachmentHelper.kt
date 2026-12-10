package com.safemess.app.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

internal object MediaAttachmentHelper {

    private const val MAX_RAW_ENCRYPTABLE_BYTES = 4_718_592 // 4.5 MB raw -> fits cleanly under 6 MB cipher cap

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

    fun loadEditableAvatarBitmap(resolver: ContentResolver, uri: Uri): Bitmap? {
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (rawBytes.size > 10 * 1024 * 1024) {
            throw IllegalStateException("Avatar image is too large (max 10 MB)")
        }
        val decoded = decodeSampledBitmap(rawBytes, 768, 768) ?: return null
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(rawBytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return decoded
        }
        val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (transformed !== decoded && !decoded.isRecycled) decoded.recycle()
        return transformed
    }

    fun buildColorMatrixArray(brightness: Float, contrast: Float, saturation: Float): FloatArray {
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        val translate = brightness * 255f + (1f - contrast) * 128f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(bcMatrix)
        return satMatrix.array
    }

    fun renderEditedAvatarDataUrl(
        source: Bitmap,
        zoom: Float,
        offsetXRatio: Float,
        offsetYRatio: Float,
        rotationDeg: Int,
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): String {
        val outSize = 192
        val outBitmap = createBitmap(outSize, outSize)
        val canvas = Canvas(outBitmap)
        val baseScale = maxOf(outSize.toFloat() / source.width, outSize.toFloat() / source.height)
        val scale = baseScale * zoom.coerceIn(1f, 4f)

        val drawMatrix = Matrix().apply {
            postTranslate(-source.width / 2f, -source.height / 2f)
            postRotate(rotationDeg.toFloat())
            postScale(scale, scale)
            postTranslate(
                outSize / 2f + offsetXRatio * outSize,
                outSize / 2f + offsetYRatio * outSize
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(buildColorMatrixArray(brightness, contrast, saturation))
            )
        }
        canvas.drawBitmap(source, drawMatrix, paint)
        val out = ByteArrayOutputStream()
        outBitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        outBitmap.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun prepareOutgoingAttachment(
        resolver: ContentResolver,
        uri: Uri,
        mimeRaw: String,
        isImage: Boolean,
        dataSaver: Boolean = true
    ): Triple<String, Long, String> {
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot read selected file")
        val maxSize = if (isImage) 10 * 1024 * 1024 else MAX_RAW_ENCRYPTABLE_BYTES
        if (rawBytes.size > maxSize) {
            throw IllegalStateException(
                if (isImage) "Image too large (max 10 MB)" else "File or video too large (max 4.5 MB encrypted limit)"
            )
        }
        if (!isImage) {
            return Triple(mimeRaw, rawBytes.size.toLong(), Base64.encodeToString(rawBytes, Base64.NO_WRAP))
        }
        val maxDim = if (dataSaver) 1024 else 2048
        val jpegQuality = if (dataSaver) 68 else 94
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
            scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
            return Triple("image/jpeg", out.size().toLong(), Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
        } finally {
            if (scaled != null && scaled !== bmp && !scaled.isRecycled) scaled.recycle()
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    fun writeVideoBytesToTempFile(cacheDir: File, fileName: String?, b64: String): File {
        val viewerDir = File(cacheDir, "media_viewer").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(b64.take(256).toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(16)
        val ext = (fileName ?: "").substringAfterLast('.', "mp4")
            .replace(Regex("[^A-Za-z0-9]"), "")
            .ifBlank { "mp4" }
        val file = File(viewerDir, "vid_$hash.$ext")
        if (!file.exists()) {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            file.writeBytes(bytes)
        }
        return file
    }

    fun renderGroupBannerDataUrl(resolver: ContentResolver, uri: Uri): String {
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read banner image")
        if (rawBytes.size > 10 * 1024 * 1024) {
            throw IllegalStateException("Banner image too large (max 10 MB)")
        }
        val bmp = decodeSampledBitmap(rawBytes, 1280, 640) ?: throw IllegalStateException("Invalid banner image")
        val targetW = 1200
        val targetH = 400
        val out = createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(out)
            val scale = maxOf(targetW.toFloat() / bmp.width, targetH.toFloat() / bmp.height)
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val dx = (targetW - drawW) / 2f
            val dy = (targetH - drawH) / 2f
            val matrix = Matrix().apply {
                postScale(scale, scale)
                postTranslate(dx, dy)
            }
            canvas.drawBitmap(bmp, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            val baos = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            return "data:image/jpeg;base64,${Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)}"
        } finally {
            if (!out.isRecycled) out.recycle()
            if (!bmp.isRecycled) bmp.recycle()
        }
    }
}
