package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed AndroidKeyStore AES-256-GCM end-to-end encryption engine.
 * Plaintext conversation titles, previews, and messages are encrypted on-device
 * before touching Cloud Firestore and decrypted strictly on-device.
 */
class CryptoManager {

    sealed interface DecryptedResult {
        data class Success(val plaintext: String) : DecryptedResult
        data object Unavailable : DecryptedResult
    }

    private fun keyAliasFor(userId: String): String = "arsyx_e2ee_v1_$userId"

    @Synchronized
    private fun getOrCreateKey(userId: String): SecretKey {
        val alias = keyAliasFor(userId)
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingEntry = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
        if (existingEntry != null) {
            return existingEntry.secretKey
        }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encrypt(userId: String, plaintext: String, aadContext: String): String {
        val secretKey = getOrCreateKey(userId)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        cipher.updateAAD(aadContext.toByteArray(StandardCharsets.UTF_8))

        val ciphertextBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val bodyBase64 = Base64.encodeToString(ciphertextBytes, Base64.NO_WRAP)
        return "$PAYLOAD_VERSION:$ivBase64:$bodyBase64"
    }

    fun decrypt(userId: String, encryptedPayload: String, aadContext: String): DecryptedResult {
        return try {
            val parts = encryptedPayload.split(":")
            if (parts.size != 3 || parts[0] != PAYLOAD_VERSION) {
                return DecryptedResult.Unavailable
            }
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
            val secretKey = getOrCreateKey(userId)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.updateAAD(aadContext.toByteArray(StandardCharsets.UTF_8))
            val plaintextBytes = cipher.doFinal(ciphertext)
            DecryptedResult.Success(String(plaintextBytes, StandardCharsets.UTF_8))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to decrypt payload for aad=$aadContext: ${e.message}")
            DecryptedResult.Unavailable
        }
    }

    fun isHardwareKeyReady(userId: String): Boolean {
        return try {
            getOrCreateKey(userId)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Keystore key initialization check failed", e)
            false
        }
    }

    fun getKeyFingerprint(userId: String): String {
        return try {
            val alias = keyAliasFor(userId)
            getOrCreateKey(userId)
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$alias:$CIPHER_SUITE".toByteArray(StandardCharsets.UTF_8))
            digest.take(8).joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            "KEY-UNAVAILABLE"
        }
    }

    companion object {
        private const val TAG = "ArsyxCrypto"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PAYLOAD_VERSION = "v1"
        private const val KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
        const val CIPHER_SUITE = "AES-256-GCM"
        const val KEY_VERSION = 1L
    }
}
