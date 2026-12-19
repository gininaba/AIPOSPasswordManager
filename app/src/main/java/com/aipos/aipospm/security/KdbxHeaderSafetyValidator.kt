package com.aipos.aipospm.security

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin upfront validator for KeePass KDBX 3.1 / 4.0 / 4.1 outer binary headers (#30).
 *
 * Parses only the unencrypted outer header TLV fields before invoking `kotpass` decryption so a
 * malformed or hostile `.kdbx` file cannot trigger an OutOfMemoryError or CPU freeze via extreme
 * Argon2 memory/iteration or AES-KDF round parameters.
 */
object KdbxHeaderSafetyValidator {

    const val MAX_KDBX_FILE_BYTES: Int = 64 * 1024 * 1024 // 64 MiB
    private const val MAX_KDF_DICT_BYTES: Int = 1024 * 1024 // 1 MiB cap for KDF VariantDictionary
    const val MAX_ARGON2_MEMORY_BYTES: Long = 256L * 1024 * 1024 // 256 MiB
    const val MAX_ARGON2_ITERATIONS: Long = 64L
    const val MAX_ARGON2_PARALLELISM: Long = 16L
    const val MAX_AES_KDF_ROUNDS: Long = 10_000_000L

    private const val KDBX_SIG_1: Int = 0x9AA2D903.toInt()
    private const val KDBX_SIG_2: Int = 0xB54BFB67.toInt()
    private const val KDBX_SIG_2_PRE_RELEASE: Int = 0xB54BFB66.toInt()

    private const val FIELD_END_OF_HEADER = 0
    private const val FIELD_TRANSFORM_ROUNDS_V3 = 6
    private const val FIELD_KDF_PARAMETERS_V4 = 11

    private const val VARIANT_END = 0x00
    private const val VARIANT_UINT32 = 0x04
    private const val VARIANT_UINT64 = 0x05
    private const val VARIANT_BOOL = 0x08
    private const val VARIANT_INT32 = 0x0C
    private const val VARIANT_INT64 = 0x0D
    private const val VARIANT_STRING = 0x18
    private const val VARIANT_BYTES = 0x42

    private val UUID_AES_KDF = byteArrayOf(
        0xC9.toByte(), 0xD9.toByte(), 0xF3.toByte(), 0x9A.toByte(),
        0x62.toByte(), 0x8A.toByte(), 0x44.toByte(), 0x60.toByte(),
        0xBF.toByte(), 0x74.toByte(), 0x0D.toByte(), 0x08.toByte(),
        0xC1.toByte(), 0x8A.toByte(), 0x4F.toByte(), 0xEA.toByte()
    )

    private val UUID_ARGON2D = byteArrayOf(
        0xEF.toByte(), 0x63.toByte(), 0x6D.toByte(), 0xDF.toByte(),
        0x8C.toByte(), 0x29.toByte(), 0x44.toByte(), 0x4B.toByte(),
        0x91.toByte(), 0xF7.toByte(), 0xA9.toByte(), 0xA4.toByte(),
        0x03.toByte(), 0xE3.toByte(), 0x0A.toByte(), 0x0C.toByte()
    )

    private val UUID_ARGON2ID = byteArrayOf(
        0x9E.toByte(), 0x29.toByte(), 0x8B.toByte(), 0x19.toByte(),
        0x56.toByte(), 0xDB.toByte(), 0x47.toByte(), 0x73.toByte(),
        0xB2.toByte(), 0x3D.toByte(), 0xFC.toByte(), 0x3E.toByte(),
        0xC6.toByte(), 0xF0.toByte(), 0xA1.toByte(), 0xE6.toByte()
    )

    data class KdbxHeaderSummary(
        val majorVersion: Int,
        val minorVersion: Int,
        val kdfName: String,
        val argon2MemoryBytes: Long? = null,
        val argon2Iterations: Long? = null,
        val argon2Parallelism: Long? = null,
        val aesRounds: Long? = null
    )

    /**
     * Returns true when [bytes] begin with the 8-byte KeePass 2.x KDBX magic signature.
     */
    fun isKdbxMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val bb = ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        val sig1 = bb.int
        val sig2 = bb.int
        return sig1 == KDBX_SIG_1 && (sig2 == KDBX_SIG_2 || sig2 == KDBX_SIG_2_PRE_RELEASE)
    }

    /**
     * Validates the outer KDBX header and KDF resource parameters before decryption.
     */
    fun validate(bytes: ByteArray): Result<KdbxHeaderSummary> {
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected KeePass file is empty."))
        }
        if (bytes.size > MAX_KDBX_FILE_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "KeePass database exceeds the maximum supported import size (${MAX_KDBX_FILE_BYTES / (1024 * 1024)} MB)."
                )
            )
        }
        if (bytes.size < 12 || !isKdbxMagic(bytes)) {
            return Result.failure(
                IllegalArgumentException("The selected file is not a valid KeePass (.kdbx) database.")
            )
        }

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(8)
        val minorVersion = bb.short.toInt() and 0xFFFF
        val majorVersion = bb.short.toInt() and 0xFFFF

        if (majorVersion !in 3..4) {
            return Result.failure(
                IllegalArgumentException(
                    "Unsupported KeePass database version ($majorVersion.$minorVersion). Supported formats are KDBX 3.1 and 4.x."
                )
            )
        }

        var v3TransformRounds: Long? = null
        var v4KdfBytes: ByteArray? = null
        var reachedEnd = false

        while (bb.remaining() >= 1) {
            val fieldId = bb.get().toInt() and 0xFF
            val fieldSize = if (majorVersion == 3) {
                if (bb.remaining() < 2) {
                    return Result.failure(IllegalArgumentException("Truncated KDBX 3.x header."))
                }
                bb.short.toInt() and 0xFFFF
            } else {
                if (bb.remaining() < 4) {
                    return Result.failure(IllegalArgumentException("Truncated KDBX 4.x header."))
                }
                bb.int
            }

            if (fieldSize < 0 || fieldSize > bb.remaining()) {
                return Result.failure(IllegalArgumentException("Corrupt KDBX header field length."))
            }

            if (fieldId == FIELD_END_OF_HEADER) {
                bb.position(bb.position() + fieldSize)
                reachedEnd = true
                break
            }

            if (majorVersion == 3 && fieldId == FIELD_TRANSFORM_ROUNDS_V3) {
                if (fieldSize != 8) {
                    return Result.failure(IllegalArgumentException("Invalid KDBX 3.x transform rounds field."))
                }
                v3TransformRounds = bb.long
            } else if (majorVersion == 4 && fieldId == FIELD_KDF_PARAMETERS_V4) {
                if (fieldSize > MAX_KDF_DICT_BYTES) {
                    return Result.failure(IllegalArgumentException("KDBX KDF parameters header exceeds safety limit."))
                }
                val kdfBuf = ByteArray(fieldSize)
                bb.get(kdfBuf)
                v4KdfBytes = kdfBuf
            } else {
                // Skip non-KDF header fields without allocating intermediate byte arrays
                bb.position(bb.position() + fieldSize)
            }
        }

        if (!reachedEnd) {
            return Result.failure(IllegalArgumentException("Incomplete KDBX header (missing end marker)."))
        }

        return if (majorVersion == 3) {
            val rounds = v3TransformRounds
                ?: return Result.failure(IllegalArgumentException("Missing AES-KDF rounds in KDBX 3.x header."))
            if (rounds <= 0L || rounds > MAX_AES_KDF_ROUNDS) {
                return Result.failure(
                    IllegalArgumentException(
                        "KeePass AES-KDF rounds ($rounds) exceed the safety limit ($MAX_AES_KDF_ROUNDS). " +
                            "Lower KDF rounds in KeePass or use a standard KDBX 4.x database."
                    )
                )
            }
            Result.success(
                KdbxHeaderSummary(
                    majorVersion = majorVersion,
                    minorVersion = minorVersion,
                    kdfName = "AES-KDF",
                    aesRounds = rounds
                )
            )
        } else {
            val kdfData = v4KdfBytes
                ?: return Result.failure(IllegalArgumentException("Missing KDF parameters in KDBX 4.x header."))
            validateV4KdfVariantDictionary(majorVersion, minorVersion, kdfData)
        }
    }

    private fun validateV4KdfVariantDictionary(
        majorVersion: Int,
        minorVersion: Int,
        data: ByteArray
    ): Result<KdbxHeaderSummary> {
        if (data.size < 3) {
            return Result.failure(IllegalArgumentException("Invalid KDBX 4.x KDF parameters."))
        }
        val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val version = bb.short.toInt() and 0xFFFF
        val dictMajor = (version ushr 8) and 0xFF
        if (dictMajor != 1) {
            return Result.failure(IllegalArgumentException("Unsupported KDBX VariantDictionary version ($dictMajor)."))
        }

        var uuidBytes: ByteArray? = null
        val numericParams = mutableMapOf<String, Long>()

        while (bb.remaining() >= 1) {
            val valueType = bb.get().toInt() and 0xFF
            if (valueType == VARIANT_END) break

            if (bb.remaining() < 4) {
                return Result.failure(IllegalArgumentException("Truncated KDF parameter key length."))
            }
            val keyLen = bb.int
            if (keyLen < 0 || keyLen > bb.remaining()) {
                return Result.failure(IllegalArgumentException("Corrupt KDF parameter key length."))
            }
            val keyBytes = ByteArray(keyLen)
            bb.get(keyBytes)
            val key = String(keyBytes, Charsets.UTF_8)

            if (bb.remaining() < 4) {
                return Result.failure(IllegalArgumentException("Truncated KDF parameter value length."))
            }
            val valLen = bb.int
            if (valLen < 0 || valLen > bb.remaining()) {
                return Result.failure(IllegalArgumentException("Corrupt KDF parameter value length."))
            }
            val valBytes = ByteArray(valLen)
            bb.get(valBytes)

            when (valueType) {
                VARIANT_BYTES -> if (key == "\$UUID") uuidBytes = valBytes
                VARIANT_UINT32 -> if (valBytes.size == 4) {
                    numericParams[key] = ByteBuffer.wrap(valBytes).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                }
                VARIANT_INT32 -> if (valBytes.size == 4) {
                    numericParams[key] = ByteBuffer.wrap(valBytes).order(ByteOrder.LITTLE_ENDIAN).int.toLong()
                }
                VARIANT_UINT64, VARIANT_INT64 -> if (valBytes.size == 8) {
                    numericParams[key] = ByteBuffer.wrap(valBytes).order(ByteOrder.LITTLE_ENDIAN).long
                }
                VARIANT_BOOL, VARIANT_STRING -> Unit
            }
        }

        val uuid = uuidBytes
            ?: return Result.failure(IllegalArgumentException("Missing KDF algorithm UUID in KDBX 4.x header."))

        return when {
            uuid.contentEquals(UUID_ARGON2D) || uuid.contentEquals(UUID_ARGON2ID) -> {
                val variantName = if (uuid.contentEquals(UUID_ARGON2ID)) "Argon2id" else "Argon2d"
                val memory = numericParams["M"] ?: -1L
                val iterations = numericParams["I"] ?: -1L
                val parallelism = numericParams["P"] ?: -1L

                if (memory <= 0L || memory > MAX_ARGON2_MEMORY_BYTES) {
                    val memDisplay = if (memory > 0L) "${memory / (1024L * 1024L)} MB" else "invalid (${memory.toULong()})"
                    return Result.failure(
                        IllegalArgumentException(
                            "$variantName memory requirement ($memDisplay) exceeds the device safety cap (${MAX_ARGON2_MEMORY_BYTES / (1024 * 1024)} MB). " +
                                "Reduce KDF memory in KeePass before importing on mobile."
                        )
                    )
                }
                if (iterations <= 0L || iterations > MAX_ARGON2_ITERATIONS) {
                    return Result.failure(
                        IllegalArgumentException(
                            "$variantName iteration count ($iterations) exceeds the safety limit ($MAX_ARGON2_ITERATIONS)."
                        )
                    )
                }
                if (parallelism <= 0L || parallelism > MAX_ARGON2_PARALLELISM) {
                    return Result.failure(
                        IllegalArgumentException(
                            "$variantName parallelism ($parallelism) exceeds the safety limit ($MAX_ARGON2_PARALLELISM)."
                        )
                    )
                }
                Result.success(
                    KdbxHeaderSummary(
                        majorVersion = majorVersion,
                        minorVersion = minorVersion,
                        kdfName = variantName,
                        argon2MemoryBytes = memory,
                        argon2Iterations = iterations,
                        argon2Parallelism = parallelism
                    )
                )
            }
            uuid.contentEquals(UUID_AES_KDF) -> {
                val rounds = numericParams["R"] ?: -1L
                if (rounds <= 0L || rounds > MAX_AES_KDF_ROUNDS) {
                    return Result.failure(
                        IllegalArgumentException(
                            "AES-KDF round count ($rounds) exceeds the safety limit ($MAX_AES_KDF_ROUNDS)."
                        )
                    )
                }
                Result.success(
                    KdbxHeaderSummary(
                        majorVersion = majorVersion,
                        minorVersion = minorVersion,
                        kdfName = "AES-KDF",
                        aesRounds = rounds
                    )
                )
            }
            else -> Result.failure(
                IllegalArgumentException("Unsupported KeePass KDF algorithm in this .kdbx file.")
            )
        }
    }
}

