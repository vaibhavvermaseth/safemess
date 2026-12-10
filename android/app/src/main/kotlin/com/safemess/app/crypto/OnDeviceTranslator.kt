package com.safemess.app.crypto

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class TranslationLangOption(
    val code: String,
    val label: String
)

internal object OnDeviceTranslator {

    val SUPPORTED_LANGUAGES: List<TranslationLangOption> = listOf(
        TranslationLangOption("", "Off"),
        TranslationLangOption("en", "English"),
        TranslationLangOption("hi", "Hindi"),
        TranslationLangOption("es", "Spanish"),
        TranslationLangOption("fr", "French"),
        TranslationLangOption("de", "German"),
        TranslationLangOption("ar", "Arabic"),
        TranslationLangOption("ja", "Japanese"),
        TranslationLangOption("pt", "Portuguese"),
        TranslationLangOption("ru", "Russian"),
        TranslationLangOption("zh", "Chinese"),
        TranslationLangOption("ko", "Korean")
    )

    private val translators = ConcurrentHashMap<String, Translator>()

    private fun toMlKitLanguage(code: String): String? = when (code.lowercase()) {
        "en" -> TranslateLanguage.ENGLISH
        "hi" -> TranslateLanguage.HINDI
        "es" -> TranslateLanguage.SPANISH
        "fr" -> TranslateLanguage.FRENCH
        "de" -> TranslateLanguage.GERMAN
        "ar" -> TranslateLanguage.ARABIC
        "ja" -> TranslateLanguage.JAPANESE
        "pt" -> TranslateLanguage.PORTUGUESE
        "ru" -> TranslateLanguage.RUSSIAN
        "zh" -> TranslateLanguage.CHINESE
        "ko" -> TranslateLanguage.KOREAN
        else -> null
    }

    internal fun detectScriptLanguage(text: String, targetCode: String): String {
        for (ch in text) {
            when (ch.code) {
                in 0x0900..0x097F -> return "hi"
                in 0x0600..0x06FF -> return "ar"
                in 0x3040..0x30FF -> return "ja"
                in 0xAC00..0xD7AF -> return "ko"
                in 0x4E00..0x9FFF -> return "zh"
                in 0x0400..0x04FF -> return "ru"
            }
        }
        return if (targetCode.equals("en", ignoreCase = true)) "hi" else "en"
    }

    suspend fun translateOnDevice(text: String, targetCode: String): String = withContext(Dispatchers.Default) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return@withContext ""
        val targetMl = toMlKitLanguage(targetCode)
            ?: throw IllegalArgumentException("Unsupported target language: $targetCode")
        val sourceCode = detectScriptLanguage(cleaned, targetCode)
        if (sourceCode.equals(targetCode, ignoreCase = true)) return@withContext cleaned
        val sourceMl = toMlKitLanguage(sourceCode) ?: TranslateLanguage.ENGLISH

        val cacheKey = "$sourceMl->$targetMl"
        val client = translators.getOrPut(cacheKey) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceMl)
                .setTargetLanguage(targetMl)
                .build()
            Translation.getClient(options)
        }

        val conditions = DownloadConditions.Builder().build()
        awaitTask(client.downloadModelIfNeeded(conditions))
        awaitTask(client.translate(cleaned))
    }

    fun closeAll() {
        translators.values.forEach { runCatching { it.close() } }
        translators.clear()
    }

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { cont ->
            task
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resumeWithException(err)
                }
        }
}
