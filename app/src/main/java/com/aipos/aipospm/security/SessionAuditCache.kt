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
    private var keyGeneration: Long = 0L
    private var sessionHmacKey: ByteArray = generateRandomKey()

    fun currentGeneration(): Long = synchronized(keyLock) { keyGeneration }

    fun getOrCompute(
        cacheKey: String,
        decryptBytes: () -> ByteArray?,
        isBreachedBytes: (ByteArray) -> Boolean
    ): EntryAuditDigest {
        val startGen = synchronized(keyLock) { keyGeneration }
        cache[cacheKey]?.let { cached ->
            if (synchronized(keyLock) { keyGeneration == startGen }) {
                return cached
            }
        }

        val plainBytes = try {
            decryptBytes()
        } catch (_: Exception) {
            null
        } ?: return EntryAuditDigest(hmacHex = "", isBreached = false, isAuditable = false)

        val (computed, computedGen) = try {
            if (isAllWhitespaceUtf8(plainBytes)) {
                EntryAuditDigest(hmacHex = "", isBreached = false, isAuditable = false) to startGen
            } else {
                val breached = isBreachedBytes(plainBytes)
                val (hmacHex, gen) = computeSessionHmacHexWithGeneration(plainBytes)
                EntryAuditDigest(
                    hmacHex = hmacHex,
                    isBreached = breached,
                    isAuditable = true
                ) to gen
            }
        } finally {
            plainBytes.fill(0)
        }

        // Only populate cache if the session key was not rotated mid-computation
        synchronized(keyLock) {
            if (keyGeneration == computedGen) {
                cache[cacheKey] = computed
            }
        }
        return computed
    }

    fun invalidate(cacheKey: String) {
        cache.remove(cacheKey)
    }

    fun clearAndRotateKey() {
        synchronized(keyLock) {
            keyGeneration++
            cache.clear()
            sessionHmacKey.fill(0)
            sessionHmacKey = generateRandomKey()
        }
    }

    internal fun cachedSize(): Int = cache.size

    private fun generateRandomKey(): ByteArray {
        return ByteArray(32).also { secureRandom.nextBytes(it) }
    }

    private fun computeSessionHmacHexWithGeneration(data: ByteArray): Pair<String, Long> {
        val (keyCopy, gen) = synchronized(keyLock) { sessionHmacKey.copyOf() to keyGeneration }
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(keyCopy, "HmacSHA256"))
            val digest = mac.doFinal(data)
            try {
                toLowerHex(digest) to gen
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

