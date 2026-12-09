package com.aipos.aipospm.security

import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pure JVM/Android streaming cryptographic helper for Local Key File Unlock (#23).
 *
 * Allows unlocking the AIPOS vault with any local key file (a freshly generated 512-bit
 * printable UTF-8 extensionless `aipos` file, an existing KeePassDX `.keyx`/`.key` file,
 * or any user-selected local file) without typing on a keyboard (immune to software keyloggers).
 *
 * Only the salted PBKDF2-HMAC-SHA256 hash of the file's SHA-256 digest is stored in
 * EncryptedSharedPreferences — the file path and file bytes are never persisted.
 */
object KeyFileCrypto {

    const val DEFAULT_KEY_FILE_NAME = "aipos"
    const val CREATE_DOCUMENT_MIME_TYPE = "application/x-aipos"
    const val GENERATED_KEY_FILE_BYTES = 64 // 512 bits of CSPRNG entropy
    const val GENERATED_KEY_TEXT_LENGTH = 86 // Unpadded Base64url encoding of 64 bytes
    const val MAX_KEY_FILE_BYTES = 64L * 1024L * 1024L // 64 MB safety cap
    const val SMALL_TEXT_INSPECTION_CAP = 4096 // Max bytes inspected for BOM/newline/whitespace drift
    private const val BUFFER_SIZE = 8192

    private const val BASE64_URL_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private val SECURE_RANDOM = SecureRandom()

    /**
     * Diagnostic streaming result used by the authenticated Settings "Verify Key File" action.
     *
     * When [byteCount] <= [SMALL_TEXT_INSPECTION_CAP] and common text-editor formatting artifacts
     * (UTF-8 BOM, trailing newline, or leading/trailing whitespace) are detected, [strippedDigestHex]
     * holds the SHA-256 digest of the trimmed inner bytes so the UI can warn the user about
     * formatting drift without ever loosening strict byte-exact unlock verification.
     */
    data class StreamInspection(
        val exactDigestHex: String,
        val byteCount: Long,
        val hasUtf8Bom: Boolean,
        val hasTrailingNewline: Boolean,
        val hasEdgeWhitespace: Boolean,
        val strippedDigestHex: String?
    ) {
        val hasFormattingArtifacts: Boolean
            get() = hasUtf8Bom || hasTrailingNewline || hasEdgeWhitespace
    }

    /**
     * Generates 64 cryptographically random bytes (512 bits).
     */
    fun generateKeyFileBytes(): ByteArray {
        return ByteArray(GENERATED_KEY_FILE_BYTES).also { SECURE_RANDOM.nextBytes(it) }
    }

    /**
     * Generates a 512-bit cryptographically random printable UTF-8 key text (86 unpadded
     * RFC 4648 §5 Base64url characters in `[A-Za-z0-9_-]`) with no BOM, no trailing newline,
     * and no whitespace. Pure Kotlin for full `minSdk = 24` and JVM unit-test compatibility.
     */
    fun generatePrintableKeyText(): CharArray {
        val rawBytes = generateKeyFileBytes()
        return try {
            encodeBase64UrlNoPad(rawBytes)
        } finally {
            rawBytes.fill(0)
        }
    }

    /**
     * Encodes an ASCII/printable [CharArray] into raw UTF-8 bytes without allocating an
     * intermediate [String].
     */
    fun asciiCharsToUtf8Bytes(chars: CharArray): ByteArray {
        return ByteArray(chars.size) { idx -> chars[idx].code.toByte() }
    }

    /**
     * Computes the lowercase hex SHA-256 digest of [bytes], rejecting empty or oversized inputs.
     */
    fun hashBytesToHex(bytes: ByteArray): Result<String> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected key file is empty."))
        }
        if (bytes.size.toLong() > MAX_KEY_FILE_BYTES) {
            return Result.failure(IllegalArgumentException("The selected key file is too large (max 64 MB)."))
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return try {
            Result.success(toLowerHex(digest))
        } finally {
            digest.fill(0)
        }
    }

    /**
     * Streams [inputStream] in bounded chunks through SHA-256 without loading the entire file
     * into memory, wiping the read buffer before returning.
     */
    fun hashStreamToHex(
        inputStream: InputStream,
        maxBytes: Long = MAX_KEY_FILE_BYTES
    ): Result<String> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var totalRead = 0L
        return try {
            while (true) {
                val read = inputStream.read(buffer)
                if (read == -1) break
                if (read == 0) continue
                totalRead += read
                if (totalRead > maxBytes) {
                    return Result.failure(
                        IllegalArgumentException("The selected key file is too large (max ${maxBytes / (1024 * 1024)} MB).")
                    )
                }
                digest.update(buffer, 0, read)
            }
            if (totalRead == 0L) {
                return Result.failure(IllegalArgumentException("The selected key file is empty."))
            }
            val rawDigest = digest.digest()
            try {
                Result.success(toLowerHex(rawDigest))
            } finally {
                rawDigest.fill(0)
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Could not read key file: ${e.message}", e))
        } finally {
            buffer.fill(0)
        }
    }

    /**
     * Streams [inputStream] through SHA-256 while also inspecting small files (<= 4 KB)
     * for accidental UTF-8 BOM, trailing newline, or edge whitespace artifacts so the
     * Settings "Verify Key File" tool can distinguish formatting drift from wrong or damaged files.
     */
    fun inspectStream(
        inputStream: InputStream,
        maxBytes: Long = MAX_KEY_FILE_BYTES
    ): Result<StreamInspection> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        val smallCapture = ByteArray(SMALL_TEXT_INSPECTION_CAP)
        var capturedLen = 0
        var captureOverflowed = false
        var totalRead = 0L

        return try {
            while (true) {
                val read = inputStream.read(buffer)
                if (read == -1) break
                if (read == 0) continue
                totalRead += read
                if (totalRead > maxBytes) {
                    return Result.failure(
                        IllegalArgumentException("The selected key file is too large (max ${maxBytes / (1024 * 1024)} MB).")
                    )
                }
                digest.update(buffer, 0, read)

                if (!captureOverflowed) {
                    if (capturedLen + read <= SMALL_TEXT_INSPECTION_CAP) {
                        System.arraycopy(buffer, 0, smallCapture, capturedLen, read)
                        capturedLen += read
                    } else {
                        captureOverflowed = true
                        smallCapture.fill(0)
                    }
                }
            }
            if (totalRead == 0L) {
                return Result.failure(IllegalArgumentException("The selected key file is empty (0 bytes)."))
            }

            val rawDigest = digest.digest()
            val exactDigestHex = try {
                toLowerHex(rawDigest)
            } finally {
                rawDigest.fill(0)
            }

            var hasUtf8Bom = false
            var hasTrailingNewline = false
            var hasEdgeWhitespace = false
            var strippedDigestHex: String? = null

            if (!captureOverflowed && capturedLen > 0) {
                hasUtf8Bom = capturedLen >= 3 &&
                    smallCapture[0] == 0xEF.toByte() &&
                    smallCapture[1] == 0xBB.toByte() &&
                    smallCapture[2] == 0xBF.toByte()

                val startAfterBom = if (hasUtf8Bom) 3 else 0
                var endNoNl = capturedLen
                while (endNoNl > startAfterBom && isNewlineByte(smallCapture[endNoNl - 1])) {
                    endNoNl--
                }
                hasTrailingNewline = endNoNl < capturedLen

                var trimStart = startAfterBom
                while (trimStart < endNoNl && isAsciiWhitespaceByte(smallCapture[trimStart])) {
                    trimStart++
                }
                var trimEnd = endNoNl
                while (trimEnd > trimStart && isAsciiWhitespaceByte(smallCapture[trimEnd - 1])) {
                    trimEnd--
                }
                hasEdgeWhitespace = (trimStart > startAfterBom) || (trimEnd < endNoNl)

                if ((hasUtf8Bom || hasTrailingNewline || hasEdgeWhitespace) && trimEnd > trimStart) {
                    val trimmedDigest = MessageDigest.getInstance("SHA-256")
                    trimmedDigest.update(smallCapture, trimStart, trimEnd - trimStart)
                    val rawTrimmed = trimmedDigest.digest()
                    strippedDigestHex = try {
                        toLowerHex(rawTrimmed)
                    } finally {
                        rawTrimmed.fill(0)
                    }
                }
            }

            Result.success(
                StreamInspection(
                    exactDigestHex = exactDigestHex,
                    byteCount = totalRead,
                    hasUtf8Bom = hasUtf8Bom,
                    hasTrailingNewline = hasTrailingNewline,
                    hasEdgeWhitespace = hasEdgeWhitespace,
                    strippedDigestHex = strippedDigestHex
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Could not read key file: ${e.message}", e))
        } finally {
            buffer.fill(0)
            smallCapture.fill(0)
        }
    }

    private fun encodeBase64UrlNoPad(input: ByteArray): CharArray {
        val fullGroups = input.size / 3
        val rem = input.size % 3
        val outLen = fullGroups * 4 + when (rem) {
            1 -> 2
            2 -> 3
            else -> 0
        }
        val out = CharArray(outLen)
        var inIdx = 0
        var outIdx = 0
        repeat(fullGroups) {
            val b0 = input[inIdx++].toInt() and 0xFF
            val b1 = input[inIdx++].toInt() and 0xFF
            val b2 = input[inIdx++].toInt() and 0xFF
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out[outIdx++] = BASE64_URL_ALPHABET[(triple ushr 18) and 0x3F]
            out[outIdx++] = BASE64_URL_ALPHABET[(triple ushr 12) and 0x3F]
            out[outIdx++] = BASE64_URL_ALPHABET[(triple ushr 6) and 0x3F]
            out[outIdx++] = BASE64_URL_ALPHABET[triple and 0x3F]
        }
        if (rem == 1) {
            val b0 = input[inIdx].toInt() and 0xFF
            out[outIdx++] = BASE64_URL_ALPHABET[(b0 ushr 2) and 0x3F]
            out[outIdx] = BASE64_URL_ALPHABET[(b0 shl 4) and 0x3F]
        } else if (rem == 2) {
            val b0 = input[inIdx++].toInt() and 0xFF
            val b1 = input[inIdx].toInt() and 0xFF
            val pair = (b0 shl 8) or b1
            out[outIdx++] = BASE64_URL_ALPHABET[(pair ushr 10) and 0x3F]
            out[outIdx++] = BASE64_URL_ALPHABET[(pair ushr 4) and 0x3F]
            out[outIdx] = BASE64_URL_ALPHABET[(pair shl 2) and 0x3F]
        }
        return out
    }

    private fun isNewlineByte(b: Byte): Boolean =
        b == '\n'.code.toByte() || b == '\r'.code.toByte()

    private fun isAsciiWhitespaceByte(b: Byte): Boolean =
        b == ' '.code.toByte() ||
            b == '\t'.code.toByte() ||
            b == '\n'.code.toByte() ||
            b == '\r'.code.toByte()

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
