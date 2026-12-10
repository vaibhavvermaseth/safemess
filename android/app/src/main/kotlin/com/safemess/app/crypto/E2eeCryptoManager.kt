package com.safemess.app.crypto

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertext: String,
    val iv: String
)

data class WrappedKeyBackup(
    val encryptedPrivateKey: String,
    val keySalt: String,
    val keyIv: String
)

data class StoredIdentity(
    val keyPair: KeyPair,
    val publicKeyBase64: String,
    val fingerprint: String,
    val fromCache: Boolean
)

/**
 * Zero-knowledge ECDH (P-256 / secp256r1) + AES-GCM (256-bit) crypto manager.
 * Fully compatible with Web Crypto API SPKI Base64 keys and 12-byte IV AES-GCM.
 */
class E2eeCryptoManager(context: Context) {

    private val prefs = SecurePrefs(context, "safemess_e2ee_keys")
    private val secureRandom = SecureRandom()

    fun ensureUserKeyPair(username: String): StoredIdentity {
        val privKeyB64 = prefs.getString("priv_$username", null)
        val pubKeyB64 = prefs.getString("pub_$username", null)

        if (!privKeyB64.isNullOrBlank() && !pubKeyB64.isNullOrBlank()) {
            val keyFactory = KeyFactory.getInstance("EC")
            val privBytes = Base64.decode(privKeyB64, Base64.NO_WRAP)
            val pubBytes = Base64.decode(pubKeyB64, Base64.NO_WRAP)
            val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privBytes))
            val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(pubBytes))
            return StoredIdentity(
                keyPair = KeyPair(publicKey, privateKey),
                publicKeyBase64 = pubKeyB64,
                fingerprint = computeFingerprint(pubBytes),
                fromCache = true
            )
        }

        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val keyPair = generator.generateKeyPair()

        val privEncoded = Base64.encodeToString(keyPair.private.encoded, Base64.NO_WRAP)
        val pubBytes = keyPair.public.encoded
        val pubEncoded = Base64.encodeToString(pubBytes, Base64.NO_WRAP)

        prefs.edit()
            .putString("priv_$username", privEncoded)
            .putString("pub_$username", pubEncoded)
            .apply()

        return StoredIdentity(
            keyPair = keyPair,
            publicKeyBase64 = pubEncoded,
            fingerprint = computeFingerprint(pubBytes),
            fromCache = false
        )
    }

    fun deleteUserKeyPair(username: String) {
        prefs.edit()
            .remove("priv_$username")
            .remove("pub_$username")
            .apply()
    }

    fun getStoredIdentityIfMatches(username: String, expectedPublicKeyB64: String): StoredIdentity? {
        val privKeyB64 = prefs.getString("priv_$username", null) ?: return null
        val pubKeyB64 = prefs.getString("pub_$username", null) ?: return null
        if (pubKeyB64 != expectedPublicKeyB64) return null
        return runCatching {
            val keyFactory = KeyFactory.getInstance("EC")
            val privBytes = Base64.decode(privKeyB64, Base64.NO_WRAP)
            val pubBytes = Base64.decode(pubKeyB64, Base64.NO_WRAP)
            val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privBytes))
            val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(pubBytes))
            StoredIdentity(
                keyPair = KeyPair(publicKey, privateKey),
                publicKeyBase64 = pubKeyB64,
                fingerprint = computeFingerprint(pubBytes),
                fromCache = true
            )
        }.getOrNull()
    }

    fun computeFingerprint(spkiBase64: String): String {
        val raw = Base64.decode(spkiBase64, Base64.NO_WRAP)
        return computeFingerprint(raw)
    }

    private fun computeFingerprint(spkiBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(spkiBytes)
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        return hex.chunked(4).joinToString(":")
    }

    fun deriveSharedAesKey(myPrivateKey: PrivateKey, peerSpkiBase64: String): SecretKeySpec {
        val peerBytes = Base64.decode(peerSpkiBase64, Base64.NO_WRAP)
        val peerPublicKey: PublicKey = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(peerBytes))

        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(myPrivateKey)
        agreement.doPhase(peerPublicKey, true)
        val sharedSecret = agreement.generateSecret()
        return SecretKeySpec(sharedSecret, "AES")
    }

    fun generateGroupKeyBytes(): ByteArray {
        val raw = ByteArray(32)
        secureRandom.nextBytes(raw)
        return raw
    }

    fun wrapGroupKeyForPeer(
        myPrivateKey: PrivateKey,
        peerSpkiBase64: String,
        rawGroupBytes: ByteArray
    ): EncryptedPayload {
        val pairKey = deriveSharedAesKey(myPrivateKey, peerSpkiBase64)
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, pairKey, GCMParameterSpec(128, iv))
        val wrapped = cipher.doFinal(rawGroupBytes)
        return EncryptedPayload(
            ciphertext = Base64.encodeToString(wrapped, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun unwrapGroupKeyFromPeer(
        myPrivateKey: PrivateKey,
        senderSpkiBase64: String,
        wrappedB64: String,
        wrapIvB64: String
    ): Pair<SecretKeySpec, ByteArray> {
        val pairKey = deriveSharedAesKey(myPrivateKey, senderSpkiBase64)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, pairKey, GCMParameterSpec(128, Base64.decode(wrapIvB64, Base64.NO_WRAP)))
        val raw = cipher.doFinal(Base64.decode(wrappedB64, Base64.NO_WRAP))
        return SecretKeySpec(raw, "AES") to raw
    }

    fun encrypt(sharedKey: SecretKeySpec, plaintext: String): EncryptedPayload {
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, sharedKey, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        return EncryptedPayload(
            ciphertext = Base64.encodeToString(cipherBytes, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun decrypt(sharedKey: SecretKeySpec, ciphertextBase64: String, ivBase64: String): String {
        val cipherBytes = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        val ivBytes = Base64.decode(ivBase64, Base64.NO_WRAP)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(128, ivBytes))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }

    private fun deriveWrappingKey(password: String, saltBytes: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), saltBytes, 100_000, 256)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun wrapPrivateKey(privateKey: PrivateKey, password: String): WrappedKeyBackup {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val wrappingKey = deriveWrappingKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey, GCMParameterSpec(128, iv))
        val encryptedBytes = cipher.doFinal(privateKey.encoded)

        return WrappedKeyBackup(
            encryptedPrivateKey = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP),
            keySalt = Base64.encodeToString(salt, Base64.NO_WRAP),
            keyIv = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun unwrapAndStoreIdentity(
        username: String,
        encryptedPrivateKeyB64: String,
        saltB64: String,
        ivB64: String,
        publicKeyB64: String,
        password: String
    ): StoredIdentity {
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val encryptedBytes = Base64.decode(encryptedPrivateKeyB64, Base64.NO_WRAP)
        val wrappingKey = deriveWrappingKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(128, iv))
        val pkcs8Bytes = cipher.doFinal(encryptedBytes)
        val pubBytes = Base64.decode(publicKeyB64, Base64.NO_WRAP)

        val keyFactory = KeyFactory.getInstance("EC")
        val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(pkcs8Bytes))
        val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(pubBytes))

        prefs.edit()
            .putString("priv_$username", Base64.encodeToString(pkcs8Bytes, Base64.NO_WRAP))
            .putString("pub_$username", publicKeyB64)
            .apply()

        return StoredIdentity(
            keyPair = KeyPair(publicKey, privateKey),
            publicKeyBase64 = publicKeyB64,
            fingerprint = computeFingerprint(pubBytes),
            fromCache = false
        )
    }
}
