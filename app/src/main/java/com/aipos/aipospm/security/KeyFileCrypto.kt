package com.aipos.aipospm.security

import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pure JVM/Android streaming cryptographic helper for Local Key File Unlock (#23).
 *
 * Allows unlocking the AIPOS vault with any local key file (a freshly generated 512-bit
 * `.key` file, an existing KeePassDX `.keyx`/`.key` file, or any user-selected local file)
 * without typing on a keyboard (immune to software keyloggers).
 *
 * Only the salted PBKDF2-HMAC-SHA256 hash of the file's SHA-256 digest is stored in
 * EncryptedSharedPreferences — the file path and file bytes are never persisted.
 */
object KeyFileCrypto {

    const val GENERATED_KEY_FILE_BYTES = 64 // 512 bits of CSPRNG entropy
    const val MAX_KEY_FILE_BYTES = 64L * 1024L * 1024L // 64 MB safety cap
    private const val BUFFER_SIZE = 8192

    private val SECURE_RANDOM = SecureRandom()

    /**
     * Generates 64 cryptographically random bytes (512 bits) suitable for saving as
     * a local `.key` file (e.g. `aipos-vault.key`).
     */
    fun generateKeyFileBytes(): ByteArray {
        return ByteArray(GENERATED_KEY_FILE_BYTES).also { SECURE_RANDOM.nextBytes(it) }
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
        return Result.success(toLowerHex(digest)).also { digest.fill(0) }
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

