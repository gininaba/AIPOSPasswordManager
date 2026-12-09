package com.aipos.aipospm

import com.aipos.aipospm.security.KeyFileCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class KeyFileCryptoTest {

    @Test
    fun defaultFilename_hasNoKnownExtension() {
        assertEquals("aipos", KeyFileCrypto.DEFAULT_KEY_FILE_NAME)
        assertFalse(KeyFileCrypto.DEFAULT_KEY_FILE_NAME.contains("."))
        assertEquals("application/x-aipos", KeyFileCrypto.CREATE_DOCUMENT_MIME_TYPE)
    }

    @Test
    fun generateKeyFileBytes_produces64UniqueRandomBytes() {
        val k1 = KeyFileCrypto.generateKeyFileBytes()
        val k2 = KeyFileCrypto.generateKeyFileBytes()

        assertEquals(64, k1.size)
        assertEquals(64, k2.size)
        assertFalse(k1.contentEquals(k2))
    }

    @Test
    fun generatePrintableKeyText_produces86Base64UrlAsciiCharsWithoutBomOrNewline() {
        val c1 = KeyFileCrypto.generatePrintableKeyText()
        val c2 = KeyFileCrypto.generatePrintableKeyText()
        val s1 = String(c1)
        val s2 = String(c2)

        assertEquals(KeyFileCrypto.GENERATED_KEY_TEXT_LENGTH, c1.size)
        assertEquals(86, s1.length)
        assertNotEquals(s1, s2)
        assertTrue(s1.matches(Regex("^[A-Za-z0-9_-]{86}$")))
        assertTrue(s2.matches(Regex("^[A-Za-z0-9_-]{86}$")))

        // Pure UTF-8 bytes without BOM, trailing newline, or extra spaces
        val utf8Bytes = KeyFileCrypto.asciiCharsToUtf8Bytes(c1)
        assertEquals(86, utf8Bytes.size)
        assertTrue(utf8Bytes.contentEquals(s1.toByteArray(Charsets.UTF_8)))

        // Regenerating a file from the copied UTF-8 string produces the exact same SHA-256 digest
        val originalDigest = KeyFileCrypto.hashBytesToHex(utf8Bytes).getOrThrow()
        val regeneratedDigest = KeyFileCrypto.hashStreamToHex(
            ByteArrayInputStream(s1.toByteArray(Charsets.UTF_8))
        ).getOrThrow()
        assertEquals(originalDigest, regeneratedDigest)
    }

    @Test
    fun hashStreamToHex_matchesKnownSha256AndMultiChunkStream() {
        // Known SHA-256("abc") = ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad
        val abcHash = KeyFileCrypto.hashStreamToHex(ByteArrayInputStream("abc".toByteArray())).getOrThrow()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", abcHash)

        // Multi-chunk stream (> 8192-byte internal buffer) matches hashBytesToHex identically
        val largeBytes = ByteArray(25_000) { idx -> (idx * 31 and 0xFF).toByte() }
        val streamDigest = KeyFileCrypto.hashStreamToHex(ByteArrayInputStream(largeBytes)).getOrThrow()
        val bytesDigest = KeyFileCrypto.hashBytesToHex(largeBytes).getOrThrow()
        assertEquals(bytesDigest, streamDigest)
        assertEquals(64, streamDigest.length)

        // Flipping a single bit changes the digest completely
        val mutated = largeBytes.copyOf()
        mutated[12_345] = (mutated[12_345].toInt() xor 0x01).toByte()
        val mutatedDigest = KeyFileCrypto.hashStreamToHex(ByteArrayInputStream(mutated)).getOrThrow()
        assertNotEquals(streamDigest, mutatedDigest)
    }

    @Test
    fun inspectStream_distinguishesCleanMatchFormattingDriftWrongAndDamagedFiles() {
        val secretChars = KeyFileCrypto.generatePrintableKeyText()
        val secret = String(secretChars)
        val cleanBytes = secret.toByteArray(Charsets.UTF_8)
        val cleanDigest = KeyFileCrypto.hashBytesToHex(cleanBytes).getOrThrow()

        // 1. Exact clean file -> valid, zero artifacts, no stripped fallback needed
        val cleanInspection = KeyFileCrypto.inspectStream(ByteArrayInputStream(cleanBytes)).getOrThrow()
        assertEquals(cleanDigest, cleanInspection.exactDigestHex)
        assertEquals(86L, cleanInspection.byteCount)
        assertFalse(cleanInspection.hasUtf8Bom)
        assertFalse(cleanInspection.hasTrailingNewline)
        assertFalse(cleanInspection.hasEdgeWhitespace)
        assertFalse(cleanInspection.hasFormattingArtifacts)
        assertNull(cleanInspection.strippedDigestHex)

        // 2. Regenerated file with trailing LF / CRLF -> exact digest differs, stripped digest matches
        val withLf = KeyFileCrypto.inspectStream(ByteArrayInputStream("$secret\n".toByteArray(Charsets.UTF_8))).getOrThrow()
        assertNotEquals(cleanDigest, withLf.exactDigestHex)
        assertTrue(withLf.hasTrailingNewline)
        assertFalse(withLf.hasUtf8Bom)
        assertFalse(withLf.hasEdgeWhitespace)
        assertEquals(cleanDigest, withLf.strippedDigestHex)

        val withCrLf = KeyFileCrypto.inspectStream(ByteArrayInputStream("$secret\r\n".toByteArray(Charsets.UTF_8))).getOrThrow()
        assertNotEquals(cleanDigest, withCrLf.exactDigestHex)
        assertTrue(withCrLf.hasTrailingNewline)
        assertEquals(cleanDigest, withCrLf.strippedDigestHex)

        // 3. Regenerated file with UTF-8 BOM + edge spaces + CRLF -> all 3 flagged, stripped digest matches
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val noisyBytes = bomBytes + "  $secret \r\n".toByteArray(Charsets.UTF_8)
        val noisy = KeyFileCrypto.inspectStream(ByteArrayInputStream(noisyBytes)).getOrThrow()
        assertNotEquals(cleanDigest, noisy.exactDigestHex)
        assertTrue(noisy.hasUtf8Bom)
        assertTrue(noisy.hasTrailingNewline)
        assertTrue(noisy.hasEdgeWhitespace)
        assertEquals(cleanDigest, noisy.strippedDigestHex)

        // 4. Completely wrong readable file -> neither exact nor stripped digest matches
        val wrong = KeyFileCrypto.inspectStream(ByteArrayInputStream("some-other-file\n".toByteArray(Charsets.UTF_8))).getOrThrow()
        assertNotEquals(cleanDigest, wrong.exactDigestHex)
        assertNotEquals(cleanDigest, wrong.strippedDigestHex)
        assertTrue(wrong.hasTrailingNewline)

        // 5. Large binary file (> 4 KB inspection cap) -> hashes accurately without retaining small buffer
        val largeBinary = ByteArray(10_000) { idx -> (idx * 17 and 0xFF).toByte() }
        val expectedLarge = KeyFileCrypto.hashBytesToHex(largeBinary).getOrThrow()
        val largeInspection = KeyFileCrypto.inspectStream(ByteArrayInputStream(largeBinary)).getOrThrow()
        assertEquals(expectedLarge, largeInspection.exactDigestHex)
        assertEquals(10_000L, largeInspection.byteCount)
        assertNull(largeInspection.strippedDigestHex)
        assertFalse(largeInspection.hasFormattingArtifacts)

        // 6. Legacy 64-byte raw binary key file still hashes identically
        val legacyBinary = KeyFileCrypto.generateKeyFileBytes()
        val legacyExpected = KeyFileCrypto.hashBytesToHex(legacyBinary).getOrThrow()
        val legacyInspection = KeyFileCrypto.inspectStream(ByteArrayInputStream(legacyBinary)).getOrThrow()
        assertEquals(legacyExpected, legacyInspection.exactDigestHex)
        assertEquals(64L, legacyInspection.byteCount)

        // 7. Empty / whitespace-only edge cases
        val emptyRes = KeyFileCrypto.inspectStream(ByteArrayInputStream(ByteArray(0)))
        assertTrue(emptyRes.isFailure)
        assertTrue(emptyRes.exceptionOrNull()!!.message!!.contains("empty", ignoreCase = true))

        val onlySpaces = KeyFileCrypto.inspectStream(ByteArrayInputStream("   \n".toByteArray(Charsets.UTF_8))).getOrThrow()
        assertTrue(onlySpaces.hasTrailingNewline)
        assertTrue(onlySpaces.hasEdgeWhitespace)
        assertNull(onlySpaces.strippedDigestHex)
    }

    @Test
    fun hashStreamToHex_rejectsEmptyAndOversizedFiles() {
        val emptyRes = KeyFileCrypto.hashStreamToHex(ByteArrayInputStream(ByteArray(0)))
        assertTrue(emptyRes.isFailure)
        assertTrue(emptyRes.exceptionOrNull()!!.message!!.contains("empty", ignoreCase = true))

        val emptyBytesRes = KeyFileCrypto.hashBytesToHex(ByteArray(0))
        assertTrue(emptyBytesRes.isFailure)

        // Oversized stream rejected against custom cap
        val oversized = ByteArray(2048) { 0x42 }
        val overRes = KeyFileCrypto.hashStreamToHex(ByteArrayInputStream(oversized), maxBytes = 1024L)
        assertTrue(overRes.isFailure)
        assertTrue(overRes.exceptionOrNull()!!.message!!.contains("too large", ignoreCase = true))
    }
}
