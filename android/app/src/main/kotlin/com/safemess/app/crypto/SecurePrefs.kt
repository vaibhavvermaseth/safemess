package com.safemess.app.crypto

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * SharedPreferences wrapper that encrypts sensitive strings at rest using
 * an AES-256-GCM master key stored in AndroidKeyStore. Automatically migrates
 * legacy plaintext entries on first read so existing sessions continue smoothly.
 */
class SecurePrefs(context: Context, prefsName: String) {

    private val rawPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "safemess_ks_master_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ENC_PREFIX = "__enc_v1__:"
        private const val IV_LEN_BYTES = 12
        private const val TAG_LEN_BITS = 128

        @Volatile
        private var cachedKey: SecretKey? = null
    }

    private fun getOrCreateMasterKey(): SecretKey {
        cachedKey?.let { return it }
        synchronized(SecurePrefs::class.java) {
            cachedKey?.let { return it }
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                cachedKey = existing
                return existing
            }
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                KEYSTORE_PROVIDER
            )
            val spec = KeyGenParameterSpec.Builder(
                MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(spec)
            return keyGenerator.generateKey().also { cachedKey = it }
        }
    }

    private fun encryptValue(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(IV_LEN_BYTES + ct.size)
        System.arraycopy(iv, 0, combined, 0, IV_LEN_BYTES)
        System.arraycopy(ct, 0, combined, IV_LEN_BYTES, ct.size)
        return ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptValue(encoded: String): String? {
        val payload = encoded.removePrefix(ENC_PREFIX)
        val combined = runCatching { Base64.decode(payload, Base64.NO_WRAP) }.getOrNull() ?: return null
        if (combined.size <= IV_LEN_BYTES) return null
        val iv = combined.copyOfRange(0, IV_LEN_BYTES)
        val ct = combined.copyOfRange(IV_LEN_BYTES, combined.size)
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(TAG_LEN_BITS, iv))
            String(cipher.doFinal(ct), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    fun getString(key: String, defValue: String? = null): String? {
        val stored = rawPrefs.getString(key, null) ?: return defValue
        if (stored.startsWith(ENC_PREFIX)) {
            return decryptValue(stored) ?: defValue
        }
        // Migrate legacy plaintext value to Keystore-encrypted storage in place.
        runCatching {
            rawPrefs.edit().putString(key, encryptValue(stored)).apply()
        }
        return stored
    }

    fun putString(key: String, value: String?): SecurePrefs {
        if (value == null) {
            rawPrefs.edit().remove(key).apply()
        } else {
            val encoded = runCatching { encryptValue(value) }.getOrNull() ?: value
            rawPrefs.edit().putString(key, encoded).apply()
        }
        return this
    }

    fun getBoolean(key: String, defValue: Boolean): Boolean = rawPrefs.getBoolean(key, defValue)

    fun putBoolean(key: String, value: Boolean): SecurePrefs {
        rawPrefs.edit().putBoolean(key, value).apply()
        return this
    }

    fun getLong(key: String, defValue: Long): Long = rawPrefs.getLong(key, defValue)

    fun putLong(key: String, value: Long): SecurePrefs {
        rawPrefs.edit().putLong(key, value).apply()
        return this
    }

    fun remove(key: String): SecurePrefs {
        rawPrefs.edit().remove(key).apply()
        return this
    }

    fun edit(): Editor = Editor(rawPrefs.edit())

    fun edit(block: Editor.() -> Unit) {
        val editor = Editor(rawPrefs.edit())
        editor.block()
        editor.apply()
    }

    inner class Editor(private val delegate: SharedPreferences.Editor) {
        fun putString(key: String, value: String?): Editor {
            if (value == null) {
                delegate.remove(key)
            } else {
                val encoded = runCatching { encryptValue(value) }.getOrNull() ?: value
                delegate.putString(key, encoded)
            }
            return this
        }

        fun putBoolean(key: String, value: Boolean): Editor {
            delegate.putBoolean(key, value)
            return this
        }

        fun putLong(key: String, value: Long): Editor {
            delegate.putLong(key, value)
            return this
        }

        fun remove(key: String): Editor {
            delegate.remove(key)
            return this
        }

        fun apply() = delegate.apply()
    }
}
