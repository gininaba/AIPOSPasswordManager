package com.aipos.aipospm

import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.security.PasswordBreachChecker
import com.aipos.aipospm.security.SessionAuditCache
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class StableSecurityHardeningTest {

    // -------------------------------------------------------------------------
    // Batch A (#4): Zero-Plaintext Session Audit Cache & Byte-Level Breach Check
    // -------------------------------------------------------------------------

    @Test
    fun sessionAuditCache_wipesPlaintextBytesDetectsReuseAndRotatesKeyOnClear() {
        val cache = SessionAuditCache()
        val digests = PasswordBreachChecker.digestSetFromWords(listOf("password123", "1234", "0000"))

        val decryptedBuffers = mutableListOf<ByteArray>()
        val decryptCalls = AtomicInteger(0)

        fun audit(cacheKey: String, secret: String) = cache.getOrCompute(
            cacheKey = cacheKey,
            decryptBytes = {
                decryptCalls.incrementAndGet()
                secret.toByteArray(Charsets.UTF_8).also { decryptedBuffers.add(it) }
            },
            isBreachedBytes = { bytes ->
                PasswordBreachChecker.isPasswordBytesBreachedWithDigests(bytes, digests)
            }
        )

        val d1 = audit("enc1:iv1", "S3cur3#UniquePass!")
        val d2 = audit("enc2:iv2", "S3cur3#UniquePass!")
        val d3 = audit("enc3:iv3", "Password123")
        val blank = audit("enc4:iv4", "   \t\n ")

        // Every decrypted plaintext byte buffer must be zeroed immediately
        assertEquals(4, decryptedBuffers.size)
        for (buf in decryptedBuffers) {
            assertTrue("Expected plaintext ByteArray to be wiped to zeros", buf.all { it == 0.toByte() })
        }

        // Reuse detection via session HMAC digest
        assertTrue(d1.isAuditable)
        assertFalse(d1.isBreached)
        assertEquals(d1.hmacHex, d2.hmacHex)
        assertEquals(64, d1.hmacHex.length)

        // Breached entry flagged with distinct HMAC
        assertTrue(d3.isAuditable)
        assertTrue(d3.isBreached)
        assertNotEquals(d1.hmacHex, d3.hmacHex)

        // Blank/Secure-Note password ignored
        assertFalse(blank.isAuditable)
        assertFalse(blank.isBreached)
        assertEquals("", blank.hmacHex)

        // Cache hit avoids re-decryption
        val d1Cached = audit("enc1:iv1", "S3cur3#UniquePass!")
        assertEquals(d1, d1Cached)
        assertEquals(4, decryptCalls.get())

        // Clearing rotates the 256-bit HMAC key so prior digests are no longer comparable
        cache.clearAndRotateKey()
        assertEquals(0, cache.cachedSize())
        val d1AfterRotate = audit("enc1:iv1", "S3cur3#UniquePass!")
        assertNotEquals(d1.hmacHex, d1AfterRotate.hmacHex)
    }

    @Test
    fun byteLevelBreachChecker_matchesPinAndShortPasswordRules() {
        val digests = PasswordBreachChecker.digestSetFromWords(listOf("password", "1234", "0000", "qwerty"))

        // Blank / whitespace never flagged
        assertFalse(PasswordBreachChecker.isPasswordBytesBreachedWithDigests(ByteArray(0), digests))
        assertFalse(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("   ".toByteArray(), digests))

        // Non-breached 4-5 digit PINs allowed
        assertFalse(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("7392".toByteArray(), digests))
        assertFalse(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("48291".toByteArray(), digests))

        // Breached PINs and common words (case-insensitive / trimmed) flagged
        assertTrue(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("1234".toByteArray(), digests))
        assertTrue(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("0000".toByteArray(), digests))
        assertTrue(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("  QWERTY  ".toByteArray(), digests))

        // Short non-PINs flagged; strong passwords pass
        assertTrue(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("abc".toByteArray(), digests))
        assertFalse(PasswordBreachChecker.isPasswordBytesBreachedWithDigests("Tr0ub4dor&3!".toByteArray(), digests))
    }

    // -------------------------------------------------------------------------
    // Batch A (#5): Master Password / Key File 120k -> 210k PBKDF2 Upgrade
    // -------------------------------------------------------------------------

    @Test
    fun masterPasswordKdf_upgradesLegacy120kTo210kIterations() {
        assertEquals(120_000, MasterPasswordManager.resolveEffectiveIterations(0))
        assertEquals(120_000, MasterPasswordManager.resolveEffectiveIterations(120_000))
        assertEquals(210_000, MasterPasswordManager.resolveEffectiveIterations(210_000))

        assertTrue(MasterPasswordManager.needsIterationUpgrade(0))
        assertTrue(MasterPasswordManager.needsIterationUpgrade(120_000))
        assertFalse(MasterPasswordManager.needsIterationUpgrade(210_000))

        val salt = ByteArray(32) { it.toByte() }
        val legacyHash = MasterPasswordManager.derivePbkdf2HashBytes("MasterPass#2026", salt, 120_000)
        val legacyHashRepeat = MasterPasswordManager.derivePbkdf2HashBytes("MasterPass#2026", salt, 120_000)
        val upgradedHash = MasterPasswordManager.derivePbkdf2HashBytes("MasterPass#2026", salt, 210_000)

        assertEquals(32, legacyHash.size)
        assertEquals(32, upgradedHash.size)
        assertArrayEquals(legacyHash, legacyHashRepeat)
        assertFalse(legacyHash.contentEquals(upgradedHash))
    }
}

