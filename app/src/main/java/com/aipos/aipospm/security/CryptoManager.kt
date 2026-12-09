package com.aipos.aipospm.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Handles AES-256-GCM encryption and decryption using Android Keystore.
 * The encryption key is hardware-backed on supported devices.
 */
class CryptoManager {

    companion object {
        private const val KEYSTORE_ALIAS = "aipos_master_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128

        val shared: CryptoManager by lazy { CryptoManager() }
    }

    @Volatile
    private var cachedSecretKey: SecretKey? = null

    private fun getOrCreateSecretKey(): SecretKey {
        cachedSecretKey?.let { return it }

        return synchronized(this) {
            cachedSecretKey?.let { return it }

            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

            val key = keyStore.getEntry(KEYSTORE_ALIAS, null)?.let { entry ->
                (entry as KeyStore.SecretKeyEntry).secretKey
            } ?: run {
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val keySpec = KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()

                keyGenerator.init(keySpec)
                keyGenerator.generateKey()
            }

            cachedSecretKey = key
            key
        }
    }

    /**
     * Encrypts the given plain text.
     * @return Pair of (encryptedBase64, ivBase64)
     */
    fun encrypt(plainText: String): Pair<String, String> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())

        val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv

        val encryptedBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
        val ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)

        return Pair(encryptedBase64, ivBase64)
    }

    /**
     * Decrypts the given encrypted payload into a mutable [ByteArray] so security-sensitive
     * callers (such as background vault audits) can wipe plaintext bytes immediately after use.
     */
    fun decryptToBytes(encryptedBase64: String, ivBase64: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)

        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)

        val encryptedBytes = Base64.decode(encryptedBase64, Base64.NO_WRAP)
        return cipher.doFinal(encryptedBytes)
    }

    /**
     * Decrypts the given encrypted text using the provided IV.
     * @return The original plain text
     */
    fun decrypt(encryptedBase64: String, ivBase64: String): String {
        val decryptedBytes = decryptToBytes(encryptedBase64, ivBase64)
        return try {
            String(decryptedBytes, Charsets.UTF_8)
        } finally {
            decryptedBytes.fill(0)
        }
    }

    /**
     * Encrypts an optional string field (such as notes), returning empty strings when empty
     * so empty fields incur zero Keystore overhead.
     */
    fun encryptOptional(plainText: String): Pair<String, String> {
        if (plainText.isEmpty()) return "" to ""
        return encrypt(plainText)
    }

    /**
     * Decrypts an optional encrypted field, falling back to [legacyPlaintext] only when
     * no encrypted payload is present (for backward compatibility).
     */
    fun decryptOptional(
        encryptedBase64: String,
        ivBase64: String,
        legacyPlaintext: String = ""
    ): String {
        if (encryptedBase64.isNotBlank() && ivBase64.isNotBlank()) {
            return decrypt(encryptedBase64, ivBase64)
        }
        return legacyPlaintext
    }
}
