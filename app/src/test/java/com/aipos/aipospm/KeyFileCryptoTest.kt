package com.aipos.aipospm

import com.aipos.aipospm.security.KeyFileCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class KeyFileCryptoTest {

    @Test
    fun generateKeyFileBytes_produces64UniqueRandomBytes() {
        val k1 = KeyFileCrypto.generateKeyFileBytes()
        val k2 = KeyFileCrypto.generateKeyFileBytes()

        assertEquals(64, k1.size)
        assertEquals(64, k2.size)
        assertFalse(k1.contentEquals(k2))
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

