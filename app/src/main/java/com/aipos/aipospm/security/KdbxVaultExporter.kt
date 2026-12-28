package com.aipos.aipospm.security

import app.keemobile.kotpass.constants.BasicField
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.encode
import app.keemobile.kotpass.database.header.KdfParameters
import app.keemobile.kotpass.models.DatabaseContent
import app.keemobile.kotpass.models.Entry
import app.keemobile.kotpass.models.EntryFields
import app.keemobile.kotpass.models.EntryValue
import app.keemobile.kotpass.models.Group
import app.keemobile.kotpass.models.Meta
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.VaultCustomField
import java.io.OutputStream
import java.nio.CharBuffer
import java.util.UUID

/**
 * 100% offline encrypted KeePass 4.0 (`.kdbx`, Argon2id) vault exporter powered by pure-Kotlin
 * `app.keemobile:kotpass` (#42).
 *
 * Security & compatibility properties:
 * - Zero intermediate plaintext files written to flash storage.
 * - Uses Argon2id (`16 MiB` memory, `4` iterations, `2` parallelism) — strong on mobile devices
 *   without risking OOM, compatible with KeePassDX, KeePassXC, Bitwarden, Proton Pass, Strongbox,
 *   and AIPOS's own [KdbxVaultImporter].
 * - Reconstructs nested KeePass [Group] hierarchies from `" / "`-delimited folder paths.
 * - Encrypts passwords and `otp` (`otpauth://totp/...`) fields inside the inner KDBX cipher stream.
 * - Zeroes caller [passwordChars] and intermediate UTF-8 password bytes in `finally`.
 */
object KdbxVaultExporter {

    const val MIN_PASSWORD_LENGTH = 8
    internal const val DEFAULT_ARGON2_MEMORY_BYTES: ULong = 16_777_216UL // 16 MiB
    internal const val DEFAULT_ARGON2_ITERATIONS: ULong = 4UL
    internal const val DEFAULT_ARGON2_PARALLELISM: UInt = 2U

    private class MutableGroupNode(val name: String) {
        val entries = mutableListOf<Entry>()
        val children = LinkedHashMap<String, MutableGroupNode>()

        fun getOrCreateChild(childName: String): MutableGroupNode {
            val key = childName.lowercase()
            return children.getOrPut(key) { MutableGroupNode(childName) }
        }

        fun toImmutableGroup(): Group {
            return Group(
                uuid = UUID.randomUUID(),
                name = name,
                entries = entries.toList(),
                groups = children.values.map { it.toImmutableGroup() }
            )
        }
    }

    /**
     * Encrypts [passwords] and optional [apiKeys] into a KDBX 4.0 database and writes it to
     * [outputStream]. Caller MUST run off the main thread (`Dispatchers.Default`).
     * [passwordChars] is always zeroed before returning.
     */
    fun export(
        passwords: List<PortablePasswordRecord>,
        apiKeys: List<PortableApiKeyRecord> = emptyList(),
        passwordChars: CharArray,
        outputStream: OutputStream,
        argon2MemoryBytes: ULong = DEFAULT_ARGON2_MEMORY_BYTES,
        argon2Iterations: ULong = DEFAULT_ARGON2_ITERATIONS,
        argon2Parallelism: UInt = DEFAULT_ARGON2_PARALLELISM
    ): Result<Int> {
        var encodedPasswordBytes: ByteArray? = null
        try {
            if (passwordChars.size < MIN_PASSWORD_LENGTH) {
                return Result.failure(
                    IllegalArgumentException("KeePass export password must be at least $MIN_PASSWORD_LENGTH characters.")
                )
            }
            val totalCount = passwords.size + apiKeys.size
            if (totalCount == 0) {
                return Result.failure(IllegalArgumentException("Your vault has no entries to export."))
            }

            encodedPasswordBytes = encodeCharsToUtf8(passwordChars)
            val credentials = Credentials.from(EncryptedValue.fromBinary(encodedPasswordBytes))

            val rootNode = MutableGroupNode("AIPOS Vault")

            for (record in passwords) {
                val targetGroup = resolveGroupForPath(rootNode, record.categoryName)
                targetGroup.entries.add(buildPasswordEntry(record))
            }

            if (apiKeys.isNotEmpty()) {
                val apiKeysRoot = rootNode.getOrCreateChild("API Keys")
                for (key in apiKeys) {
                    val segments = key.categoryName
                        ?.split('/')
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    val subSegments = if (segments.firstOrNull()?.equals("API Keys", ignoreCase = true) == true) {
                        segments.drop(1)
                    } else {
                        segments
                    }
                    var targetGroup = apiKeysRoot
                    for (segment in subSegments) {
                        targetGroup = targetGroup.getOrCreateChild(segment)
                    }
                    targetGroup.entries.add(buildApiKeyEntry(key))
                }
            }

            val meta = Meta(
                generator = "AIPOS Password Manager",
                name = "AIPOS Vault",
                description = "Exported offline from AIPOS Password Manager",
                recycleBinEnabled = false
            )
            val rootGroup = rootNode.toImmutableGroup()
            val baseDb = KeePassDatabase.Ver4x.create(rootGroup.name, meta, credentials)
            val baseKdf = baseDb.header.kdfParameters as KdfParameters.Argon2
            val tunedKdf = baseKdf.copy(
                variant = KdfParameters.Argon2.Variant.Argon2id,
                parallelism = argon2Parallelism,
                memory = argon2MemoryBytes,
                iterations = argon2Iterations
            )
            val finalDb = baseDb.copy(
                header = baseDb.header.copy(kdfParameters = tunedKdf),
                content = DatabaseContent(
                    meta = meta,
                    group = rootGroup,
                    deletedObjects = emptyList()
                )
            )

            finalDb.encode(outputStream)
            outputStream.flush()
            return Result.success(totalCount)
        } catch (e: OutOfMemoryError) {
            return Result.failure(
                IllegalStateException("Not enough free memory to encrypt the KeePass database.", e)
            )
        } catch (e: Exception) {
            return Result.failure(
                IllegalStateException(e.message ?: "Failed to export KeePass (.kdbx) database.", e)
            )
        } finally {
            encodedPasswordBytes?.fill(0)
            passwordChars.fill('\u0000')
        }
    }

    private fun resolveGroupForPath(root: MutableGroupNode, categoryPath: String?): MutableGroupNode {
        val raw = categoryPath?.trim().orEmpty()
        if (raw.isEmpty()) return root
        val segments = raw.split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (segments.isEmpty()) return root
        var current = root
        for (segment in segments) {
            current = current.getOrCreateChild(segment)
        }
        return current
    }

    private fun buildPasswordEntry(record: PortablePasswordRecord): Entry {
        val fields = linkedMapOf<String, EntryValue>()
        fields[BasicField.Title()] = EntryValue.Plain(record.title)
        if (record.username.isNotEmpty()) {
            fields[BasicField.UserName()] = EntryValue.Plain(record.username)
        }
        if (record.email.isNotBlank() && !record.email.trim().equals(record.username.trim(), ignoreCase = true)) {
            fields["Email"] = EntryValue.Plain(record.email.trim())
        }
        if (record.password.isNotEmpty()) {
            fields[BasicField.Password()] = EntryValue.Encrypted(EncryptedValue.fromString(record.password))
        }
        if (record.url.isNotEmpty()) {
            fields[BasicField.Url()] = EntryValue.Plain(record.url)
        }
        record.additionalUrls.forEachIndexed { idx, extraUrl ->
            val trimmed = extraUrl.trim()
            if (trimmed.isNotEmpty()) {
                fields["KP2A_URL_${idx + 1}"] = EntryValue.Plain(trimmed)
            }
        }
        if (record.notes.isNotEmpty()) {
            fields[BasicField.Notes()] = EntryValue.Plain(record.notes)
        }
        val totpAccount = record.username.ifBlank { record.email }
        val totpUri = record.totpSecret
            ?.takeIf { it.isNotBlank() }
            ?.let { EmergencyPdfPayloadBuilder.buildTotpUri(record.title, totpAccount, it) }
        if (!totpUri.isNullOrBlank()) {
            fields["otp"] = EntryValue.Encrypted(EncryptedValue.fromString(totpUri))
        }
        appendCustomFieldsToKdbx(fields, record.customFields)
        return Entry(
            uuid = UUID.randomUUID(),
            fields = EntryFields(fields)
        )
    }

    private fun buildApiKeyEntry(record: PortableApiKeyRecord): Entry {
        val fields = linkedMapOf<String, EntryValue>()
        fields[BasicField.Title()] = EntryValue.Plain(record.title)
        if (record.apiKey.isNotEmpty()) {
            fields[BasicField.Password()] = EntryValue.Encrypted(EncryptedValue.fromString(record.apiKey))
        }
        if (record.notes.isNotEmpty()) {
            fields[BasicField.Notes()] = EntryValue.Plain(record.notes)
        }
        appendCustomFieldsToKdbx(fields, record.customFields)
        return Entry(
            uuid = UUID.randomUUID(),
            fields = EntryFields(fields)
        )
    }

    private val RESERVED_KDBX_FIELD_KEYS = setOf(
        "title", "username", "password", "url", "notes", "email", "otp"
    )

    private fun appendCustomFieldsToKdbx(
        fields: LinkedHashMap<String, EntryValue>,
        customFields: List<VaultCustomField>
    ) {
        for (customField in customFields) {
            val baseKey = customField.label.trim().ifEmpty { "Custom Field" }
            var candidateKey = baseKey
            var suffix = 2
            while (candidateKey.lowercase() in RESERVED_KDBX_FIELD_KEYS ||
                fields.keys.any { it.equals(candidateKey, ignoreCase = true) }
            ) {
                candidateKey = "$baseKey ($suffix)"
                suffix++
            }
            fields[candidateKey] = if (customField.type == CustomFieldType.HIDDEN) {
                EntryValue.Encrypted(EncryptedValue.fromString(customField.value))
            } else {
                EntryValue.Plain(customField.value)
            }
        }
    }

    private fun encodeCharsToUtf8(chars: CharArray): ByteArray {
        val byteBuf = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val out = ByteArray(byteBuf.remaining())
        byteBuf.get(out)
        if (byteBuf.hasArray()) {
            byteBuf.array().fill(0)
        }
        return out
    }
}

