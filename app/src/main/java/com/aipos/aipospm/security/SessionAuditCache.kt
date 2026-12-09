package com.aipos.aipospm.security

import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Per-entry audit digest cached in volatile RAM during an unlocked session.
 * Stores ZERO plaintext passwords — only a per-session random-keyed HMAC-SHA256
 * digest (for duplicate/reuse detection) and the precomputed breach flag.
 */
data class EntryAuditDigest(
    val hmacHex: String,
    val isBreached: Boolean,
    val isAuditable: Boolean
)

/**
 * Zero-plaintext session audit cache replacing the old plaintext `decryptionCache`.
 *
 * - Decrypts each password into a wipeable `ByteArray`, evaluates breach status and computes
 *   an HMAC-SHA256 digest under a random 256-bit in-memory session key, then zeroes the
 *   plaintext `ByteArray` immediately in a `finally` block.
 * - Calling [clearAndRotateKey] (on backgrounding / vault lock / import) clears all cached
 *   digests, zeroes the previous HMAC key bytes in RAM, and rotates a fresh 256-bit key.
 */
class SessionAuditCache(
    private val secureRandom: SecureRandom = SecureRandom()
) {
    private val cache = ConcurrentHashMap<String, EntryAuditDigest>()
    private val keyLock = Any()
    private var sessionHmacKey: ByteArray = generateRandomKey()

    fun getOrCompute(
        cacheKey: String,
        decryptBytes: () -> ByteArray?,
        isBreachedBytes: (ByteArray) -> Boolean
    ): EntryAuditDigest {
        cache[cacheKey]?.let { return it }

        val plainBytes = try {
            decryptBytes()
        } catch (_: Exception) {
            null
        } ?: return EntryAuditDigest(hmacHex = "", isBreached = false, isAuditable = false)

        val computed = try {
            if (isAllWhitespaceUtf8(plainBytes)) {
                EntryAuditDigest(hmacHex = "", isBreached = false, isAuditable = false)
            } else {
                val breached = isBreachedBytes(plainBytes)
                val hmacHex = computeSessionHmacHex(plainBytes)
                EntryAuditDigest(
                    hmacHex = hmacHex,
                    isBreached = breached,
                    isAuditable = true
                )
            }
        } finally {
            plainBytes.fill(0)
        }

        cache[cacheKey] = computed
        return computed
    }

    fun invalidate(cacheKey: String) {
        cache.remove(cacheKey)
    }

    fun clearAndRotateKey() {
        cache.clear()
        synchronized(keyLock) {
            sessionHmacKey.fill(0)
            sessionHmacKey = generateRandomKey()
        }
    }

    internal fun cachedSize(): Int = cache.size

    private fun generateRandomKey(): ByteArray {
        return ByteArray(32).also { secureRandom.nextBytes(it) }
    }

    private fun computeSessionHmacHex(data: ByteArray): String {
        val keyCopy = synchronized(keyLock) { sessionHmacKey.copyOf() }
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(keyCopy, "HmacSHA256"))
            val digest = mac.doFinal(data)
            try {
                toLowerHex(digest)
            } finally {
                digest.fill(0)
            }
        } finally {
            keyCopy.fill(0)
        }
    }

    private fun isAllWhitespaceUtf8(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        for (b in bytes) {
            val u = b.toInt() and 0xFF
            if (u != 0x20 && u != 0x09 && u != 0x0A && u != 0x0D && u != 0x0B && u != 0x0C) {
                return false
            }
        }
        return true
    }

    private fun toLowerHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}

