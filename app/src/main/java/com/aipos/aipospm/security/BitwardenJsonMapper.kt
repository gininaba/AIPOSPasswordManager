package com.aipos.aipospm.security

import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.passkey.WebAuthnCrypto
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Thrown when a user attempts to import an encrypted Bitwarden JSON export,
 * which requires Bitwarden's account key and cannot be parsed offline.
 */
class EncryptedVaultException(message: String) : Exception(message)

/**
 * Plaintext FIDO2/WebAuthn Passkey record parsed from a Bitwarden JSON export
 * (`items[].login.fido2Credentials[]`) ready to be encrypted into [com.aipos.aipospm.data.PasskeyEntry].
 */
data class PlaintextImportPasskey(
    val credentialId: String, // Canonical Base64Url-encoded raw WebAuthn credential ID bytes
    val rpId: String,
    val rpName: String,
    val userHandle: String,   // Canonical Base64Url-encoded WebAuthn user handle bytes
    val userName: String,
    val userDisplayName: String,
    val pkcs8PrivateKeyBase64Url: String,
    val publicKeyCose: String,
    val signCount: Long,
    val createdAt: Long
)

/**
 * Unified result bundle produced by [BitwardenJsonMapper], [AliasVaultImporter], [KdbxVaultImporter],
 * and [VaultImportParser] containing login/note entries and FIDO2 passkeys.
 */
data class VaultImportBundle(
    val entries: List<PlaintextImportEntry>,
    val passkeys: List<PlaintextImportPasskey> = emptyList(),
    val skippedPasskeys: Int = 0,
    val isEncryptedSource: Boolean = false
) {
    val isEmpty: Boolean
        get() = entries.isEmpty() && passkeys.isEmpty()
}

/**
 * Parses unencrypted Bitwarden JSON vault exports into [PlaintextImportEntry] and
 * [PlaintextImportPasskey] records (`login.fido2Credentials`).
 * Uses Gson rather than Android's org.json so parsing is 100% JVM unit-testable.
 */
object BitwardenJsonMapper {

    private const val BITWARDEN_TYPE_LOGIN = 1
    private const val BITWARDEN_TYPE_SECURE_NOTE = 2

    private val UUID_REGEX = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    )

    fun parse(jsonString: String): Result<List<PlaintextImportEntry>> {
        return parseBundle(jsonString).map { it.entries }
    }

    fun parseBundle(jsonString: String): Result<VaultImportBundle> {
        val cleaned = jsonString.stripBom().trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected JSON file is empty."))
        }

        val rootElement: JsonElement = try {
            JsonParser.parseString(cleaned)
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Invalid JSON file format: ${e.message}", e))
        }

        if (!rootElement.isJsonObject) {
            return Result.failure(IllegalArgumentException("Unrecognized JSON structure. Expected a Bitwarden JSON export."))
        }

        val root = rootElement.asJsonObject

        // Safety guard: reject encrypted Bitwarden exports with actionable guidance
        val isEncrypted = root.getBooleanOrNull("encrypted") == true
        if (isEncrypted) {
            return Result.failure(
                EncryptedVaultException(
                    "Encrypted Bitwarden JSON exports cannot be imported without your Bitwarden account key. " +
                        "Please export an unencrypted (.json) vault from Bitwarden and try again."
                )
            )
        }

        val hasItems = root.has("items") && root.get("items").isJsonArray
        val hasFolders = root.has("folders") && root.get("folders").isJsonArray
        if (!hasItems && !hasFolders) {
            return Result.failure(
                IllegalArgumentException(
                    "Unrecognized JSON format. Please select an unencrypted Bitwarden JSON export."
                )
            )
        }

        // Map Bitwarden folder UUIDs -> folder names
        val foldersMap = mutableMapOf<String, String>()
        if (hasFolders) {
            for (folderEl in root.getAsJsonArray("folders")) {
                if (!folderEl.isJsonObject) continue
                val folderObj = folderEl.asJsonObject
                val id = folderObj.getStringOrNull("id")?.trim()
                val name = folderObj.getStringOrNull("name")?.trim()
                if (!id.isNullOrEmpty() && !name.isNullOrEmpty()) {
                    foldersMap[id] = name
                }
            }
        }

        if (!hasItems) {
            return Result.success(VaultImportBundle(emptyList(), emptyList()))
        }

        val entries = mutableListOf<PlaintextImportEntry>()
        val passkeys = mutableListOf<PlaintextImportPasskey>()

        for (itemEl in root.getAsJsonArray("items")) {
            if (!itemEl.isJsonObject) continue
            val item = itemEl.asJsonObject

            val type = item.getIntOrNull("type") ?: BITWARDEN_TYPE_LOGIN
            if (type != BITWARDEN_TYPE_LOGIN && type != BITWARDEN_TYPE_SECURE_NOTE) {
                continue // Skip cards (3) and identities (4)
            }

            val rawTitle = item.getStringOrNull("name")?.trim() ?: ""
            val notes = item.getStringOrNull("notes") ?: ""
            val isFavorite = item.getBooleanOrNull("favorite") ?: false
            val folderId = item.getStringOrNull("folderId")?.trim()
            val categoryName = folderId?.let { foldersMap[it] }
            val customFields = parseBitwardenCustomFields(item)

            if (type == BITWARDEN_TYPE_SECURE_NOTE) {
                if (rawTitle.isBlank() && notes.isBlank() && customFields.isEmpty()) continue
                entries.add(
                    PlaintextImportEntry(
                        title = rawTitle.ifBlank { "Untitled Note" },
                        username = "",
                        password = "",
                        url = "",
                        notes = notes,
                        categoryName = categoryName,
                        isFavorite = isFavorite,
                        totpSecret = null,
                        customFields = customFields
                    )
                )
                continue
            }

            val login = item.get("login")?.takeIf { it.isJsonObject }?.asJsonObject
            val username = login?.getStringOrNull("username")?.trim() ?: ""
            // Preserve leading/trailing spaces in passwords verbatim
            val password = login?.getStringOrNull("password") ?: ""
            val totpSecret = CsvImportMapper.extractTotpSecret(login?.getStringOrNull("totp"))

            // Collect all distinct non-blank URIs from login.uris[] (#35)
            val allUris = mutableListOf<String>()
            val uris = login?.get("uris")?.takeIf { it.isJsonArray }?.asJsonArray
            if (uris != null) {
                for (uriEl in uris) {
                    if (!uriEl.isJsonObject) continue
                    val candidate = uriEl.asJsonObject.getStringOrNull("uri")?.trim()
                    if (!candidate.isNullOrEmpty() && allUris.none { it.equals(candidate, ignoreCase = true) }) {
                        allUris.add(candidate)
                    }
                }
            }
            val websiteUrl = allUris.firstOrNull().orEmpty()
            val additionalUrls = if (allUris.size > 1) allUris.drop(1) else emptyList()

            // Parse FIDO2 / WebAuthn passkeys from login.fido2Credentials[]
            val fido2Array = login?.get("fido2Credentials")?.takeIf { it.isJsonArray }?.asJsonArray
            var importedPasskeysForItem = 0
            if (fido2Array != null) {
                for (credEl in fido2Array) {
                    if (!credEl.isJsonObject) continue
                    val parsedPasskey = parseFido2Credential(
                        credObj = credEl.asJsonObject,
                        fallbackTitle = rawTitle,
                        fallbackUsername = username,
                        fallbackUrl = websiteUrl
                    )
                    if (parsedPasskey != null) {
                        passkeys.add(parsedPasskey)
                        importedPasskeysForItem++
                    }
                }
            }

            // Skip passwordless passkey-only items from cluttering the Passwords list
            // (unless they carry a username, password, TOTP secret, notes, or custom fields).
            val hasLoginPayload = username.isNotBlank() || password.isNotBlank() ||
                !totpSecret.isNullOrBlank() || notes.isNotBlank() || customFields.isNotEmpty()
            if (!hasLoginPayload && importedPasskeysForItem > 0) continue

            // Skip entirely blank entries
            if (rawTitle.isBlank() && !hasLoginPayload) continue

            entries.add(
                PlaintextImportEntry(
                    title = rawTitle.ifBlank { "Untitled" },
                    username = username,
                    password = password,
                    url = websiteUrl,
                    notes = notes,
                    categoryName = categoryName,
                    isFavorite = isFavorite,
                    totpSecret = totpSecret,
                    additionalUrls = additionalUrls,
                    customFields = customFields
                )
            )
        }

        return Result.success(VaultImportBundle(entries = entries, passkeys = passkeys))
    }

    private fun parseBitwardenCustomFields(item: JsonObject): List<VaultCustomField> {
        val fieldsArr = item.get("fields")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        val out = mutableListOf<VaultCustomField>()
        for (fieldEl in fieldsArr) {
            if (!fieldEl.isJsonObject) continue
            val obj = fieldEl.asJsonObject
            val name = obj.getStringOrNull("name")?.trim().orEmpty()
            val value = obj.getStringOrNull("value").orEmpty()
            if (name.isEmpty() && value.isBlank()) continue
            val bwType = obj.getIntOrNull("type") ?: 0
            val mappedType = if (bwType == 1) CustomFieldType.HIDDEN else CustomFieldType.TEXT
            out.add(
                VaultCustomField(
                    label = name.ifEmpty { "Custom Field" },
                    value = value,
                    type = mappedType
                )
            )
        }
        return out
    }

    /**
     * Converts a Bitwarden FIDO2 `credentialId` into canonical unpadded Base64Url raw bytes:
     * - `"b64.<encoded>"` -> strips prefix, decodes Base64/Base64Url bytes, re-encodes as Base64Url
     * - Standard UUID (`xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx`) -> converts 32 hex chars to 16 raw bytes (Bitwarden `guidToRawFormat`)
     * - Raw Base64/Base64Url -> decodes & re-encodes as canonical unpadded Base64Url
     */
    internal fun normalizeBitwardenCredentialId(raw: String?): String? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty()) return null

        val rawBytes: ByteArray = when {
            trimmed.startsWith("b64.", ignoreCase = false) -> {
                WebAuthnCrypto.base64UrlDecode(trimmed.removePrefix("b64."))
            }
            UUID_REGEX.matches(trimmed) -> {
                val hex = trimmed.replace("-", "")
                ByteArray(16) { idx ->
                    hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
                }
            }
            else -> {
                WebAuthnCrypto.base64UrlDecode(trimmed)
            }
        }

        if (rawBytes.isEmpty()) return null
        return WebAuthnCrypto.base64UrlEncode(rawBytes)
    }

    internal fun parseIsoTimestampMillis(raw: String?): Long? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty()) return null

        // Normalize fractional seconds to 3 digits and trailing Z so SimpleDateFormat works across API 24+ and JVM
        val normalized = trimmed
            .replace(Regex("""\.(\d{3})\d+"""), ".$1")
            .replace(Regex("""\.(\d{1,2})([Z+-])""")) { m ->
                "." + m.groupValues[1].padEnd(3, '0') + m.groupValues[2]
            }

        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.ROOT).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = sdf.parse(normalized)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next ISO-8601 variant
            }
        }
        return null
    }

    private fun parseFido2Credential(
        credObj: JsonObject,
        fallbackTitle: String,
        fallbackUsername: String,
        fallbackUrl: String
    ): PlaintextImportPasskey? {
        val rawCredentialId = credObj.getStringOrNull("credentialId")
        val credentialId = normalizeBitwardenCredentialId(rawCredentialId) ?: return null

        val rawKeyValue = credObj.getStringOrNull("keyValue")?.trim()
        if (rawKeyValue.isNullOrEmpty()) return null

        // Check curve/algorithm compatibility when explicitly specified (AIPOS supports ES256 / P-256)
        val keyCurve = credObj.getStringOrNull("keyCurve")?.trim()
        if (!keyCurve.isNullOrEmpty() &&
            !keyCurve.equals("P-256", ignoreCase = true) &&
            !keyCurve.equals("secp256r1", ignoreCase = true) &&
            !keyCurve.equals("prime256v1", ignoreCase = true)
        ) {
            return null
        }

        val (normalizedPkcs8, publicKeyCose) = WebAuthnCrypto.normalizeImportedEcPrivateKey(rawKeyValue)
            ?: return null

        val rpId = credObj.getStringOrNull("rpId")?.trim()?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?: AutofillMatcher.extractCleanDomain(fallbackUrl).takeIf { it.isNotEmpty() }
            ?: return null

        val rpName = credObj.getStringOrNull("rpName")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackTitle.ifBlank { rpId }

        val rawUserHandle = credObj.getStringOrNull("userHandle")?.trim().orEmpty()
        val userHandle = if (rawUserHandle.isNotEmpty()) {
            val decoded = WebAuthnCrypto.base64UrlDecode(rawUserHandle)
            if (decoded.isNotEmpty()) WebAuthnCrypto.base64UrlEncode(decoded) else ""
        } else {
            ""
        }

        val userDisplayName = credObj.getStringOrNull("userDisplayName")?.trim().orEmpty()
        val userName = credObj.getStringOrNull("userName")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: fallbackUsername.ifBlank { userDisplayName }

        val signCount = credObj.getLongOrNull("counter")?.coerceAtLeast(0L) ?: 0L
        val createdAt = parseIsoTimestampMillis(credObj.getStringOrNull("creationDate"))
            ?: System.currentTimeMillis()

        return PlaintextImportPasskey(
            credentialId = credentialId,
            rpId = rpId,
            rpName = rpName,
            userHandle = userHandle,
            userName = userName,
            userDisplayName = userDisplayName.ifBlank { userName },
            pkcs8PrivateKeyBase64Url = normalizedPkcs8,
            publicKeyCose = publicKeyCose,
            signCount = signCount,
            createdAt = createdAt
        )
    }

    private fun JsonObject.getStringOrNull(memberName: String): String? {
        val el = get(memberName) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return try {
            el.asString
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.getBooleanOrNull(memberName: String): Boolean? {
        val el = get(memberName) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return try {
            el.asBoolean
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.getIntOrNull(memberName: String): Int? {
        val el = get(memberName) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return try {
            el.asInt
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.getLongOrNull(memberName: String): Long? {
        val el = get(memberName) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return try {
            el.asString.trim().toLongOrNull() ?: el.asLong
        } catch (_: Exception) {
            null
        }
    }
}

