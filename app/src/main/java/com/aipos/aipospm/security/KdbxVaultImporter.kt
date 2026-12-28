package com.aipos.aipospm.security

import app.keemobile.kotpass.constants.BasicField
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.decode
import app.keemobile.kotpass.errors.CryptoError
import app.keemobile.kotpass.errors.FormatError
import app.keemobile.kotpass.errors.KeyfileError
import app.keemobile.kotpass.models.EntryValue
import app.keemobile.kotpass.models.Group
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.passkey.WebAuthnCrypto
import java.io.ByteArrayInputStream
import java.nio.CharBuffer
import java.security.MessageDigest
import java.util.UUID

/**
 * Direct offline KeePass (.kdbx) importer supporting KDBX 3.1 / 4.0 / 4.1 via `kotpass` (#30).
 *
 * Security properties:
 * - Validates outer KDF header parameters via [KdbxHeaderSafetyValidator] before decrypting
 *   so hostile/malformed files cannot OOM or stall the device.
 * - Supports Password-only, Key-File-only, and Password + Key-File composite keys.
 * - Zeroes caller-provided password and key-file buffers in `finally`.
 * - Skips the Recycle Bin group and old Entry history snapshots.
 * - Marks resulting [VaultImportBundle.isEncryptedSource] = true so the app does not warn
 *   users to delete an already-encrypted `.kdbx` vault file.
 */
object KdbxVaultImporter {

    private val STANDARD_FIELD_KEYS = setOf(
        BasicField.Title(),
        BasicField.UserName(),
        BasicField.Password(),
        BasicField.Url(),
        BasicField.Notes()
    )

    private val TOTP_SECRET_KEYS = listOf(
        "otp",
        "TimeOtp-Secret-Base32",
        "TOTP Seed",
        "totp"
    )

    private val TOTP_METADATA_KEYS = setOf(
        "otp",
        "TimeOtp-Secret-Base32",
        "TimeOtp-Period",
        "TimeOtp-Length",
        "TimeOtp-Algorithm",
        "TOTP Seed",
        "TOTP Settings",
        "totp"
    )

    /**
     * Decrypts [kdbxBytes] using [passwordChars] and/or [keyFileBytes] and maps all active
     * entries into a [VaultImportBundle].
     *
     * Callers must run this off the main thread (`Dispatchers.Default`).
     * The passed [passwordChars] and [keyFileBytes] arrays are zeroed before returning.
     */
    fun import(
        kdbxBytes: ByteArray,
        passwordChars: CharArray? = null,
        keyFileBytes: ByteArray? = null
    ): Result<VaultImportBundle> {
        var encodedPasswordBytes: ByteArray? = null
        var resolvedKey32: ByteArray? = null
        try {
            val headerResult = KdbxHeaderSafetyValidator.validate(kdbxBytes)
            if (headerResult.isFailure) {
                return Result.failure(
                    headerResult.exceptionOrNull()
                        ?: IllegalArgumentException("Invalid KeePass (.kdbx) file.")
                )
            }

            val hasPassword = passwordChars != null && passwordChars.isNotEmpty()
            val hasKeyFile = keyFileBytes != null && keyFileBytes.isNotEmpty()
            if (!hasPassword && !hasKeyFile) {
                return Result.failure(
                    IllegalArgumentException("Enter the KeePass master password, select a key file, or both.")
                )
            }

            val credentials = try {
                if (hasKeyFile) {
                    resolvedKey32 = parseKeePassKeyFileTo32Bytes(keyFileBytes!!)
                }
                when {
                    hasPassword && resolvedKey32 != null -> {
                        encodedPasswordBytes = encodeCharsToUtf8(passwordChars!!)
                        Credentials.from(
                            passphrase = EncryptedValue.fromBinary(encodedPasswordBytes),
                            keyData = resolvedKey32.copyOf()
                        )
                    }
                    hasPassword -> {
                        encodedPasswordBytes = encodeCharsToUtf8(passwordChars!!)
                        Credentials.from(EncryptedValue.fromBinary(encodedPasswordBytes))
                    }
                    else -> {
                        Credentials.from(resolvedKey32!!.copyOf())
                    }
                }
            } catch (e: KeyfileError) {
                return Result.failure(
                    IllegalArgumentException(
                        "Invalid KeePass key file format. Supported formats are XML v1/v2 (.keyx/.key), 64-char hex, or 32-byte raw key files.",
                        e
                    )
                )
            } catch (e: IllegalArgumentException) {
                return Result.failure(e)
            }

            val database = try {
                ByteArrayInputStream(kdbxBytes).use { stream ->
                    KeePassDatabase.decode(stream, credentials)
                }
            } catch (e: CryptoError) {
                return Result.failure(
                    IllegalArgumentException(
                        "Could not decrypt KeePass database. Check your master password and key file and try again.",
                        e
                    )
                )
            } catch (e: FormatError) {
                return Result.failure(
                    IllegalArgumentException(
                        "Unsupported or corrupted KeePass (.kdbx) file: ${e.message ?: "format error"}",
                        e
                    )
                )
            } catch (e: OutOfMemoryError) {
                return Result.failure(
                    IllegalArgumentException(
                        "This KeePass database requires more memory than this device allows. Lower KDF memory in KeePass and try again.",
                        e
                    )
                )
            } catch (e: Exception) {
                return Result.failure(
                    IllegalArgumentException(
                        e.message ?: "Failed to open KeePass (.kdbx) database.",
                        e
                    )
                )
            }

            val recycleBinUuid = if (database.content.meta.recycleBinEnabled) {
                database.content.meta.recycleBinUuid
            } else {
                null
            }

            val entries = mutableListOf<PlaintextImportEntry>()
            collectGroupEntries(
                group = database.content.group,
                isRoot = true,
                parentPath = null,
                recycleBinUuid = recycleBinUuid,
                outEntries = entries
            )

            return Result.success(
                VaultImportBundle(
                    entries = entries,
                    passkeys = emptyList(),
                    skippedPasskeys = 0,
                    isEncryptedSource = true
                )
            )
        } finally {
            encodedPasswordBytes?.fill(0)
            resolvedKey32?.fill(0)
            passwordChars?.fill('\u0000')
            keyFileBytes?.fill(0)
        }
    }

    private val XML_VERSION_REGEX = Regex(
        """<Version\b[^>]*>\s*([^<\s]+)\s*</Version>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val XML_DATA_REGEX = Regex(
        """<Data\b([^>]*)>([\s\S]*?)</Data>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val XML_HASH_ATTR_REGEX = Regex(
        """\bHash\s*=\s*["']([0-9a-fA-F]{8})["']""",
        setOf(RegexOption.IGNORE_CASE)
    )

    /**
     * Pure-Kotlin, XXE-free KeePass key file parser returning the exact 32-byte key component
     * per the KeePass 2.x specification:
     * 1. 32-byte raw binary key file -> used verbatim
     * 2. 64-byte ASCII hex key file -> decoded to 32 bytes
     * 3. XML v2.0 (`.keyx`) -> hex-decoded `<Data>` with mandatory 4-byte SHA-256 `Hash` check
     * 4. XML v1.0 (`.key`) -> Base64-decoded `<Data>`
     * 5. Any other arbitrary binary/text file -> `SHA-256(keyData)`
     *
     * Passing the resulting 32-byte array to `kotpass` avoids Android DOM parser discrepancies
     * and eliminates `kotpass`'s unhardened `DocumentBuilderFactory` XXE surface.
     */
    internal fun parseKeePassKeyFileTo32Bytes(keyData: ByteArray): ByteArray {
        if (keyData.size == 32) {
            return keyData.copyOf()
        }
        if (keyData.size == 64) {
            val hexCandidate = String(keyData, Charsets.UTF_8)
            val decoded = decodeHexStrict(hexCandidate)
            if (decoded != null && decoded.size == 32) {
                return decoded
            }
        }

        val text = String(keyData, Charsets.UTF_8).stripBom().trim()
        if (text.startsWith("<") && text.contains("<KeyFile", ignoreCase = true)) {
            if (text.contains("<!DOCTYPE", ignoreCase = true) || text.contains("<!ENTITY", ignoreCase = true)) {
                throw IllegalArgumentException("KeePass XML key file contains disallowed DTD/ENTITY declarations.")
            }
            val versionStr = XML_VERSION_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
                ?: throw IllegalArgumentException("Invalid KeePass XML key file: missing <Version> tag.")
            val version = versionStr.toFloatOrNull()
                ?: throw IllegalArgumentException("Invalid KeePass XML key file version: $versionStr")
            val dataMatch = XML_DATA_REGEX.find(text)
                ?: throw IllegalArgumentException("Invalid KeePass XML key file: missing <Data> tag.")
            val dataAttrs = dataMatch.groupValues[1]
            val dataBody = dataMatch.groupValues[2].replace(Regex("\\s+"), "")

            return when {
                version >= 2.0f && version < 3.0f -> {
                    val decoded = decodeHexStrict(dataBody)
                        ?: throw IllegalArgumentException("Invalid KeePass v2.0 key file: <Data> is not valid hex.")
                    val hashHex = XML_HASH_ATTR_REGEX.find(dataAttrs)?.groupValues?.getOrNull(1)
                    if (hashHex != null) {
                        val expectedHash = decodeHexStrict(hashHex)
                            ?: throw IllegalArgumentException("Invalid KeePass v2.0 key file Hash attribute.")
                        val actualHash = sha256(decoded).copyOfRange(0, 4)
                        if (!actualHash.contentEquals(expectedHash)) {
                            throw IllegalArgumentException("KeePass v2.0 key file hash check failed (corrupted key file).")
                        }
                    }
                    if (decoded.size == 32) decoded else sha256(decoded)
                }
                version >= 1.0f && version < 2.0f -> {
                    if (dataBody.isEmpty() || !dataBody.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' }) {
                        throw IllegalArgumentException("Invalid KeePass v1.0 key file: <Data> is not valid Base64.")
                    }
                    val decoded = WebAuthnCrypto.base64UrlDecode(dataBody)
                    if (decoded.isEmpty()) {
                        throw IllegalArgumentException("Invalid KeePass v1.0 key file: <Data> is empty.")
                    }
                    if (decoded.size == 32) decoded else sha256(decoded)
                }
                else -> throw IllegalArgumentException("Unsupported KeePass XML key file version ($versionStr).")
            }
        }

        // Standard KeePass 2.x fallback for arbitrary binary/text key files
        return sha256(keyData)
    }

    private fun decodeHexStrict(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = hex[i * 2].digitToIntOrNull(16) ?: return null
            val lo = hex[i * 2 + 1].digitToIntOrNull(16) ?: return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun sha256(bytes: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(bytes)
    }

    private fun collectGroupEntries(
        group: Group,
        isRoot: Boolean,
        parentPath: String?,
        recycleBinUuid: UUID?,
        outEntries: MutableList<PlaintextImportEntry>
    ) {
        if (!isRoot && recycleBinUuid != null && group.uuid == recycleBinUuid) {
            return
        }

        val currentCategoryPath = when {
            isRoot -> null
            parentPath.isNullOrBlank() -> group.name.trim().ifBlank { null }
            group.name.isBlank() -> parentPath
            else -> "$parentPath / ${group.name.trim()}"
        }

        for (entry in group.entries) {
            val title = entry.fields.title?.content?.trim().orEmpty()
            val username = entry.fields.userName?.content?.trim().orEmpty()
            // Preserve password whitespace verbatim
            val password = entry.fields.password?.content.orEmpty()
            val url = entry.fields.url?.content?.trim().orEmpty()
            val baseNotes = entry.fields.notes?.content.orEmpty()

            val totpSecret = extractTotpFromFields(entry.fields)

            var email = ""
            val additionalUrls = mutableListOf<String>()
            val customFields = mutableListOf<VaultCustomField>()
            for ((key, fieldVal) in entry.fields) {
                if (key in STANDARD_FIELD_KEYS) continue
                if (key in TOTP_METADATA_KEYS) continue
                val value = fieldVal.content
                if (value.isBlank()) continue
                val cleanKey = key.trim()
                when {
                    (cleanKey.equals("Email", ignoreCase = true) || cleanKey.equals("E-Mail", ignoreCase = true)) &&
                        email.isBlank() && fieldVal !is EntryValue.Encrypted -> {
                        email = value.trim()
                    }
                    cleanKey.startsWith("KP2A_URL_", ignoreCase = true) ||
                        cleanKey.matches(Regex("^URL_\\d+$", RegexOption.IGNORE_CASE)) -> {
                        value.trim().takeIf { it.isNotEmpty() }?.let { additionalUrls.add(it) }
                    }
                    else -> {
                        val fieldType = if (fieldVal is EntryValue.Encrypted) {
                            CustomFieldType.HIDDEN
                        } else {
                            CustomFieldType.TEXT
                        }
                        customFields.add(
                            VaultCustomField(
                                label = cleanKey.ifBlank { "Custom Field" },
                                value = value,
                                type = fieldType
                            )
                        )
                    }
                }
            }

            if (title.isBlank() && username.isBlank() && email.isBlank() &&
                password.isBlank() && baseNotes.isBlank() && totpSecret == null && customFields.isEmpty()
            ) {
                continue
            }

            outEntries.add(
                PlaintextImportEntry(
                    title = title.ifBlank { "Untitled" },
                    username = username,
                    password = password,
                    url = url,
                    notes = baseNotes,
                    categoryName = currentCategoryPath,
                    isFavorite = false,
                    totpSecret = totpSecret,
                    email = email,
                    additionalUrls = additionalUrls,
                    customFields = customFields
                )
            )
        }

        for (childGroup in group.groups) {
            collectGroupEntries(
                group = childGroup,
                isRoot = false,
                parentPath = currentCategoryPath,
                recycleBinUuid = recycleBinUuid,
                outEntries = outEntries
            )
        }
    }

    private fun extractTotpFromFields(fields: Map<String, app.keemobile.kotpass.models.EntryValue>): String? {
        for (key in TOTP_SECRET_KEYS) {
            val raw = fields[key]?.content
            val secret = CsvImportMapper.extractTotpSecret(raw)
            if (!secret.isNullOrBlank()) {
                return secret
            }
        }
        return null
    }

    private fun encodeCharsToUtf8(chars: CharArray): ByteArray {
        val byteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val out = ByteArray(byteBuffer.remaining())
        byteBuffer.get(out)
        if (byteBuffer.hasArray()) {
            byteBuffer.array().fill(0)
        }
        return out
    }
}

