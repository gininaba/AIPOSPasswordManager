package com.aipos.aipospm

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aipos.aipospm.data.ApiKeyEntry
import com.aipos.aipospm.data.AppDatabase
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.security.PasswordBreachChecker
import com.aipos.aipospm.security.SessionAuditCache
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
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
        val genBefore = cache.currentGeneration()
        cache.clearAndRotateKey()
        assertEquals(genBefore + 1L, cache.currentGeneration())
        assertEquals(0, cache.cachedSize())
        val d1AfterRotate = audit("enc1:iv1", "S3cur3#UniquePass!")
        assertNotEquals(d1.hmacHex, d1AfterRotate.hmacHex)

        // If clearAndRotateKey() runs concurrently during getOrCompute, stale digest must NOT poison cache:
        // a second entry with the same password must produce an identical post-rotation HMAC.
        cache.clearAndRotateKey()
        val preRotateHmac = audit("pre:iv", "RacePass#99").hmacHex
        val racedDigest = cache.getOrCompute(
            cacheKey = "race:iv",
            decryptBytes = { "RacePass#99".toByteArray(Charsets.UTF_8) },
            isBreachedBytes = {
                cache.clearAndRotateKey()
                false
            }
        )
        val afterRace = audit("race:iv", "RacePass#99")
        val freshPeer = audit("race-peer:iv", "RacePass#99")
        assertTrue(afterRace.isAuditable)
        assertNotEquals(preRotateHmac, afterRace.hmacHex)
        assertEquals(racedDigest.hmacHex, afterRace.hmacHex)
        assertEquals(freshPeer.hmacHex, afterRace.hmacHex)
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

    // -------------------------------------------------------------------------
    // Batch B (#1): Encrypted Notes at Rest & Room v7 -> v8 Migration
    // -------------------------------------------------------------------------

    @Test
    fun entryHasNotes_supportsEncryptedNotesAndLegacyFallback() {
        val emptyPw = PasswordEntry(title = "A", username = "", encryptedPassword = "e", iv = "i")
        val encPw = emptyPw.copy(encryptedNotes = "cipherNotes", notesIv = "ivNotes", notes = "")
        val legacyPw = emptyPw.copy(notes = "legacy text")

        assertFalse(emptyPw.hasNotes)
        assertTrue(encPw.hasNotes)
        assertTrue(legacyPw.hasNotes)

        val emptyApi = ApiKeyEntry(serviceName = "OpenAI", encryptedApiKey = "e", iv = "i")
        val encApi = emptyApi.copy(encryptedNotes = "cipherApiNotes", notesIv = "ivApiNotes", notes = "")
        assertFalse(emptyApi.hasNotes)
        assertTrue(encApi.hasNotes)
    }

    @Test
    fun migration7To8_addsColumnsEncryptsLegacyNotesAndWipesPlaintext() {
        val executedSql = mutableListOf<String>()
        val updateCalls = mutableListOf<Pair<String, List<Any?>>>()

        val legacyPasswords = listOf(1 to "Recovery codes: 1111-2222", 3 to "Seed hint")
        val legacyApiKeys = listOf(7 to "Production webhook secret")

        fun fakeCursor(rows: List<Pair<Int, String>>): Cursor {
            var idx = -1
            return Proxy.newProxyInstance(
                Cursor::class.java.classLoader,
                arrayOf(Cursor::class.java)
            ) { _, method, args ->
                when (method.name) {
                    "moveToNext" -> {
                        idx++
                        idx < rows.size
                    }
                    "getInt" -> rows[idx].first
                    "getString" -> rows[idx].second
                    "close" -> Unit
                    else -> null
                }
            } as Cursor
        }

        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            when (method.name) {
                "execSQL" -> {
                    val sql = args[0] as String
                    if (args.size == 1) {
                        executedSql.add(sql)
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        val bindArgs = (args[1] as Array<Any?>).toList()
                        updateCalls.add(sql to bindArgs)
                    }
                    Unit
                }
                "query" -> {
                    val sql = args[0] as String
                    when {
                        sql.contains("FROM passwords") -> fakeCursor(legacyPasswords)
                        sql.contains("FROM api_keys") -> fakeCursor(legacyApiKeys)
                        else -> fakeCursor(emptyList())
                    }
                }
                else -> null
            }
        } as SupportSQLiteDatabase

        val migration = AppDatabase.createMigration7To8 { plain ->
            "ENC($plain)" to "IV(${plain.length})"
        }
        migration.migrate(fakeDb)

        // All 4 new columns added with NOT NULL DEFAULT ''
        assertEquals(4, executedSql.size)
        assertTrue(executedSql.any { it.contains("ALTER TABLE passwords ADD COLUMN encryptedNotes TEXT NOT NULL DEFAULT ''") })
        assertTrue(executedSql.any { it.contains("ALTER TABLE passwords ADD COLUMN notesIv TEXT NOT NULL DEFAULT ''") })
        assertTrue(executedSql.any { it.contains("ALTER TABLE api_keys ADD COLUMN encryptedNotes TEXT NOT NULL DEFAULT ''") })
        assertTrue(executedSql.any { it.contains("ALTER TABLE api_keys ADD COLUMN notesIv TEXT NOT NULL DEFAULT ''") })

        // All 3 legacy non-empty note rows encrypted and plaintext column wiped to ''
        assertEquals(3, updateCalls.size)
        assertEquals(
            "UPDATE passwords SET encryptedNotes = ?, notesIv = ?, notes = '' WHERE id = ?",
            updateCalls[0].first
        )
        assertEquals(listOf<Any?>("ENC(Recovery codes: 1111-2222)", "IV(25)", 1), updateCalls[0].second)
        assertEquals(listOf<Any?>("ENC(Seed hint)", "IV(9)", 3), updateCalls[1].second)
        assertEquals(
            "UPDATE api_keys SET encryptedNotes = ?, notesIv = ?, notes = '' WHERE id = ?",
            updateCalls[2].first
        )
        assertEquals(listOf<Any?>("ENC(Production webhook secret)", "IV(25)", 7), updateCalls[2].second)
    }
}

