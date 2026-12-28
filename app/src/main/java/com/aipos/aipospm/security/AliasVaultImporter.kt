package com.aipos.aipospm.security

import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.passkey.CborEncoder
import com.aipos.aipospm.passkey.WebAuthnCrypto
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPrivateKeySpec
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * 100% offline AliasVault credential and WebAuthn/FIDO2 passkey importer (#34).
 *
 * Supports:
 * 1. `.avux` (AliasVault Unencrypted eXport ZIP containing `manifest.json` v1.0.0)
 *    - Maps folders (hierarchical paths), login credentials, alias emails, TOTP secrets,
 *      notes + custom/identity/card fields (preserved cleanly in Notes), and EC P-256 JWK passkeys.
 * 2. FIDO CXF (Credential Exchange Format) `.json` exports (`accounts[].items[].credentials[]`)
 *    - Maps `basic-auth`, `passkey` (Base64url PKCS#8 ES256), `totp`, `note`, `custom-fields`, and `collections`.
 * 3. Actionable rejection for encrypted `.avex` archives with clear guidance to export `.avux` or `.csv`.
 */
object AliasVaultImporter {

    private const val MAX_MANIFEST_BYTES = 32 * 1024 * 1024 // 32 MiB zip-bomb safety ceiling
    private const val MAX_ZIP_ENTRIES = 4096

    private val GUID_REGEX = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    )

    /**
     * Returns true when [bytes] start with a ZIP local-file-header signature (`PK\x03\x04`).
     */
    fun isZipMagic(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()
    }

    /**
     * Returns true when a parsed JSON root object looks like a FIDO Credential Exchange Format (CXF) export
     * (used by AliasVault and CXP-compatible password managers).
     */
    fun isCxfJson(root: JsonObject): Boolean {
        val hasAccounts = root.has("accounts") && root.get("accounts").isJsonArray
        val hasExporter = root.has("exporterRpId") || root.has("exporterDisplayName") || root.has("version")
        return hasAccounts && hasExporter
    }

    /**
     * Parses an AliasVault `.avux` ZIP archive (reading `manifest.json` with strict zip-bomb bounds).
     */
    fun parseAvux(zipBytes: ByteArray): Result<VaultImportBundle> {
        if (!isZipMagic(zipBytes)) {
            return Result.failure(
                IllegalArgumentException("The selected .avux file is not a valid ZIP archive.")
            )
        }

        val manifestJson = try {
            extractManifestJson(zipBytes)
        } catch (e: Exception) {
            return Result.failure(
                IllegalArgumentException(e.message ?: "Failed to read manifest.json from AliasVault .avux archive.", e)
            )
        } ?: return Result.failure(
            IllegalArgumentException("Invalid AliasVault .avux archive: manifest.json was not found.")
        )

        return parseAvuxManifestJson(manifestJson)
    }

    /**
     * Parses an extracted AliasVault `.avux` `manifest.json` string directly.
     */
    fun parseAvuxManifestJson(manifestJson: String): Result<VaultImportBundle> {
        val cleaned = manifestJson.stripBom().trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("AliasVault manifest.json is empty."))
        }

        val rootEl: JsonElement = try {
            JsonParser.parseString(cleaned)
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Invalid AliasVault manifest JSON: ${e.message}", e))
        }
        if (!rootEl.isJsonObject) {
            return Result.failure(IllegalArgumentException("Unrecognized AliasVault manifest structure."))
        }

        val root = rootEl.asJsonObject
        val itemsArr = root.get("items")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return Result.failure(
                IllegalArgumentException("Invalid AliasVault manifest: missing 'items' array.")
            )

        // Build hierarchical folder paths (folderId -> "Parent / Child")
        val rawFolders = mutableMapOf<String, Pair<String, String?>>() // id -> (name, parentId)
        root.get("folders")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val obj = el.asJsonObject
            val id = obj.getStringOrNull("id")?.trim()
            val name = obj.getStringOrNull("name")?.trim()
            val parentId = obj.getStringOrNull("parentFolderId")?.trim()?.ifBlank { null }
            if (!id.isNullOrEmpty() && !name.isNullOrEmpty()) {
                rawFolders[id] = name to parentId
            }
        }

        fun resolveFolderPath(folderId: String?): String? {
            if (folderId.isNullOrBlank()) return null
            val segments = mutableListOf<String>()
            val visited = mutableSetOf<String>()
            var current: String? = folderId
            while (current != null && visited.add(current)) {
                val pair = rawFolders[current] ?: break
                segments.add(0, pair.first)
                current = pair.second
            }
            return segments.joinToString(" / ").ifBlank { null }
        }

        // Custom field definitions (definitionId -> (label, CustomFieldType))
        data class AvuxFieldDef(val label: String, val type: CustomFieldType)
        val fieldDefinitions = mutableMapOf<String, AvuxFieldDef>()
        root.get("fieldDefinitions")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val obj = el.asJsonObject
            val id = obj.getStringOrNull("id")?.trim()
            val label = obj.getStringOrNull("label")?.trim()
            val isHidden = obj.get("isHidden")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            val rawFieldType = obj.getStringOrNull("fieldType")?.trim()?.lowercase(Locale.ROOT)
            val mappedType = when {
                isHidden -> CustomFieldType.HIDDEN
                rawFieldType == "date" -> CustomFieldType.DATE
                rawFieldType == "phone" || rawFieldType == "tel" -> CustomFieldType.PHONE
                else -> CustomFieldType.TEXT
            }
            if (!id.isNullOrEmpty() && !label.isNullOrEmpty()) {
                fieldDefinitions[id] = AvuxFieldDef(label, mappedType)
            }
        }

        val entries = mutableListOf<PlaintextImportEntry>()
        val passkeys = mutableListOf<PlaintextImportPasskey>()
        var skippedPasskeys = 0

        for (itemEl in itemsArr) {
            if (!itemEl.isJsonObject) continue
            val item = itemEl.asJsonObject

            val title = item.getStringOrNull("name")?.trim().orEmpty()
            val folderPath = resolveFolderPath(item.getStringOrNull("folderId")?.trim())
            val createdAt = BitwardenJsonMapper.parseIsoTimestampMillis(item.getStringOrNull("createdAt"))
                ?: System.currentTimeMillis()

            var username = ""
            var email = ""
            var password = ""
            val urls = mutableListOf<String>()
            var baseNotes = ""
            val customFields = mutableListOf<VaultCustomField>()

            item.get("fieldValues")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { fvEl ->
                if (!fvEl.isJsonObject) return@forEach
                val fv = fvEl.asJsonObject
                val fieldKey = fv.getStringOrNull("fieldKey")?.trim()
                val rawValue = fv.getStringOrNull("value") ?: return@forEach

                if (fieldKey.isNullOrEmpty()) {
                    val defId = fv.getStringOrNull("fieldDefinitionId")?.trim()
                    val def = defId?.let { fieldDefinitions[it] }
                    val label = def?.label ?: "Custom Field"
                    val type = def?.type ?: CustomFieldType.TEXT
                    if (rawValue.isNotBlank()) {
                        customFields.add(VaultCustomField(label = label, value = rawValue, type = type))
                    }
                    return@forEach
                }

                when (fieldKey) {
                    "login.username" -> if (username.isBlank()) username = rawValue.trim()
                    "login.email" -> if (email.isBlank()) email = rawValue.trim()
                    "login.password" -> if (password.isEmpty()) password = rawValue
                    "login.url" -> rawValue.trim().takeIf { it.isNotEmpty() }?.let { urls.add(it) }
                    "notes.content" -> if (rawValue.isNotBlank()) {
                        baseNotes = if (baseNotes.isBlank()) rawValue else "$baseNotes\n$rawValue"
                    }
                    else -> {
                        if (rawValue.isNotBlank() && rawValue != "0001-01-01" && !rawValue.startsWith("0001-01-01T00:00:00")) {
                            val niceLabel = fieldKey
                                .substringAfter('.')
                                .replace('_', ' ')
                                .replaceFirstChar { it.titlecase(Locale.ROOT) }
                            val inferredType = when {
                                fieldKey.contains("phone", ignoreCase = true) -> CustomFieldType.PHONE
                                fieldKey.contains("birth", ignoreCase = true) || fieldKey.contains("date", ignoreCase = true) -> CustomFieldType.DATE
                                fieldKey.contains("cvv", ignoreCase = true) || fieldKey.contains("pin", ignoreCase = true) -> CustomFieldType.HIDDEN
                                else -> CustomFieldType.TEXT
                            }
                            customFields.add(VaultCustomField(label = niceLabel, value = rawValue, type = inferredType))
                        }
                    }
                }
            }

            val resolvedUsername = when {
                username.isNotBlank() -> username
                email.isNotBlank() -> email
                else -> ""
            }
            val resolvedEmail = if (username.isNotBlank() && email.isNotBlank() && !username.equals(email, ignoreCase = true)) {
                email
            } else {
                ""
            }
            val primaryUrl = urls.firstOrNull().orEmpty()
            val additionalUrls = if (urls.size > 1) urls.drop(1) else emptyList()

            // First TOTP secret maps directly to AIPOS TOTP; any extras are preserved as Hidden custom fields
            var totpSecret: String? = null
            item.get("totpCodes")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { totpEl ->
                if (!totpEl.isJsonObject) return@forEach
                val totpObj = totpEl.asJsonObject
                val extracted = CsvImportMapper.extractTotpSecret(totpObj.getStringOrNull("secretKey"))
                if (!extracted.isNullOrBlank()) {
                    if (totpSecret == null) {
                        totpSecret = extracted
                    } else {
                        val label = totpObj.getStringOrNull("name")?.takeIf { it.isNotBlank() } ?: "Extra 2FA"
                        customFields.add(VaultCustomField(label = "$label Secret", value = extracted, type = CustomFieldType.HIDDEN))
                    }
                }
            }

            // Parse AliasVault passkeys (EC P-256 JWK -> PKCS#8 DER + COSE public key)
            var importedPasskeysForItem = 0
            item.get("passkeys")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { pkEl ->
                if (!pkEl.isJsonObject) return@forEach
                val parsed = parseAvuxPasskey(
                    pkObj = pkEl.asJsonObject,
                    fallbackTitle = title,
                    fallbackUsername = resolvedUsername,
                    fallbackUrl = primaryUrl,
                    fallbackCreatedAt = createdAt
                )
                if (parsed != null) {
                    passkeys.add(parsed)
                    importedPasskeysForItem++
                } else {
                    skippedPasskeys++
                }
            }

            val hasEntryPayload = resolvedUsername.isNotBlank() ||
                resolvedEmail.isNotBlank() ||
                password.isNotEmpty() ||
                !totpSecret.isNullOrBlank() ||
                baseNotes.isNotBlank() ||
                customFields.isNotEmpty()

            if (!hasEntryPayload && importedPasskeysForItem > 0) continue
            if (title.isBlank() && !hasEntryPayload) continue

            entries.add(
                PlaintextImportEntry(
                    title = title.ifBlank { "Untitled" },
                    username = resolvedUsername,
                    password = password,
                    url = primaryUrl,
                    notes = baseNotes,
                    categoryName = folderPath,
                    isFavorite = false,
                    totpSecret = totpSecret,
                    email = resolvedEmail,
                    additionalUrls = additionalUrls,
                    customFields = customFields
                )
            )
        }

        return Result.success(
            VaultImportBundle(
                entries = entries,
                passkeys = passkeys,
                skippedPasskeys = skippedPasskeys,
                isEncryptedSource = false
            )
        )
    }

    /**
     * Parses a FIDO Credential Exchange Format (CXF) JSON export (e.g., AliasVault CXF JSON).
     */
    fun parseCxfJson(jsonString: String): Result<VaultImportBundle> {
        val cleaned = jsonString.stripBom().trim()
        val rootEl = try {
            JsonParser.parseString(cleaned)
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Invalid CXF JSON file: ${e.message}", e))
        }
        if (!rootEl.isJsonObject) {
            return Result.failure(IllegalArgumentException("Unrecognized CXF JSON format."))
        }
        val root = rootEl.asJsonObject
        val accounts = root.get("accounts")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return Result.failure(IllegalArgumentException("Missing 'accounts' array in CXF export."))

        val entries = mutableListOf<PlaintextImportEntry>()
        val passkeys = mutableListOf<PlaintextImportPasskey>()
        var skippedPasskeys = 0

        for (accEl in accounts) {
            if (!accEl.isJsonObject) continue
            val acc = accEl.asJsonObject

            // Map itemId -> collection path
            val itemCollections = mutableMapOf<String, String>()
            fun walkCollections(arr: com.google.gson.JsonArray?, parentPath: String?) {
                if (arr == null) return
                for (colEl in arr) {
                    if (!colEl.isJsonObject) continue
                    val col = colEl.asJsonObject
                    val title = col.getStringOrNull("title")?.trim().orEmpty()
                    val path = when {
                        title.isBlank() -> parentPath
                        parentPath.isNullOrBlank() -> title
                        else -> "$parentPath / $title"
                    }
                    col.get("items")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { refEl ->
                        if (refEl.isJsonObject) {
                            val itemId = refEl.asJsonObject.getStringOrNull("item")?.trim()
                            if (!itemId.isNullOrEmpty() && !path.isNullOrBlank()) {
                                itemCollections[itemId] = path
                            }
                        }
                    }
                    walkCollections(col.get("subCollections")?.takeIf { it.isJsonArray }?.asJsonArray, path)
                }
            }
            walkCollections(acc.get("collections")?.takeIf { it.isJsonArray }?.asJsonArray, null)

            val itemsArr = acc.get("items")?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            for (itemEl in itemsArr) {
                if (!itemEl.isJsonObject) continue
                val item = itemEl.asJsonObject
                val itemId = item.getStringOrNull("id")?.trim()
                val title = item.getStringOrNull("title")?.trim().orEmpty()
                val categoryName = itemId?.let { itemCollections[it] }
                val creationAtSec = item.getLongOrNull("creationAt")
                val createdAtMs = if (creationAtSec != null && creationAtSec > 0L) {
                    if (creationAtSec < 10_000_000_000L) creationAtSec * 1000L else creationAtSec
                } else {
                    System.currentTimeMillis()
                }

                val urls = mutableListOf<String>()
                item.get("scope")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("urls")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.forEach { u ->
                        if (u.isJsonPrimitive) {
                            u.asString.trim().takeIf { it.isNotEmpty() }?.let { urls.add(it) }
                        }
                    }
                val primaryUrl = urls.firstOrNull().orEmpty()
                val additionalUrls = if (urls.size > 1) urls.drop(1) else emptyList()

                var username = ""
                var password = ""
                var totpSecret: String? = null
                var baseNotes = ""
                val customFields = mutableListOf<VaultCustomField>()
                var importedPasskeysForItem = 0

                item.get("credentials")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { credEl ->
                    if (!credEl.isJsonObject) return@forEach
                    val cred = credEl.asJsonObject
                    when (cred.getStringOrNull("type")?.trim()?.lowercase(Locale.ROOT)) {
                        "basic-auth" -> {
                            val u = cred.getNestedFieldValue("username")?.trim().orEmpty()
                            val p = cred.getNestedFieldValue("password").orEmpty()
                            if (username.isBlank() && u.isNotBlank()) username = u
                            if (password.isEmpty() && p.isNotEmpty()) password = p
                        }
                        "totp" -> {
                            val s = CsvImportMapper.extractTotpSecret(cred.getStringOrNull("secret"))
                            if (!s.isNullOrBlank() && totpSecret == null) totpSecret = s
                        }
                        "note" -> {
                            val content = cred.getNestedFieldValue("content").orEmpty()
                            if (content.isNotBlank()) {
                                baseNotes = if (baseNotes.isBlank()) content else "$baseNotes\n$content"
                            }
                        }
                        "custom-fields" -> {
                            cred.get("fields")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { fEl ->
                                if (!fEl.isJsonObject) return@forEach
                                val fObj = fEl.asJsonObject
                                val label = fObj.getStringOrNull("label")?.trim().orEmpty().ifBlank { "Field" }
                                val value = fObj.getStringOrNull("value").orEmpty()
                                val fieldTypeStr = fObj.getStringOrNull("fieldType")?.trim()?.lowercase(Locale.ROOT)
                                val mappedType = when (fieldTypeStr) {
                                    "concealed", "hidden", "password" -> CustomFieldType.HIDDEN
                                    "date" -> CustomFieldType.DATE
                                    "tel", "phone" -> CustomFieldType.PHONE
                                    else -> CustomFieldType.TEXT
                                }
                                if (value.isNotBlank()) {
                                    customFields.add(VaultCustomField(label = label, value = value, type = mappedType))
                                }
                            }
                        }
                        "passkey" -> {
                            val parsed = parseCxfPasskey(
                                cred = cred,
                                fallbackTitle = title,
                                fallbackUsername = username,
                                fallbackUrl = primaryUrl,
                                fallbackCreatedAt = createdAtMs
                            )
                            if (parsed != null) {
                                passkeys.add(parsed)
                                importedPasskeysForItem++
                            } else {
                                skippedPasskeys++
                            }
                        }
                        "credit-card" -> {
                            listOf(
                                Triple("fullName", "Cardholder", CustomFieldType.TEXT),
                                Triple("number", "Card Number", CustomFieldType.HIDDEN),
                                Triple("expiryDate", "Expiry", CustomFieldType.DATE),
                                Triple("verificationNumber", "CVV", CustomFieldType.HIDDEN)
                            ).forEach { (k, label, fType) ->
                                val v = cred.getNestedFieldValue(k)
                                if (!v.isNullOrBlank()) customFields.add(VaultCustomField(label = label, value = v, type = fType))
                            }
                        }
                        "person-name" -> {
                            val given = cred.getNestedFieldValue("given").orEmpty()
                            val surname = cred.getNestedFieldValue("surname").orEmpty()
                            val full = "$given $surname".trim()
                            if (full.isNotBlank()) customFields.add(VaultCustomField(label = "Name", value = full, type = CustomFieldType.TEXT))
                        }
                    }
                }

                val hasEntryPayload = username.isNotBlank() ||
                    password.isNotEmpty() ||
                    !totpSecret.isNullOrBlank() ||
                    baseNotes.isNotBlank() ||
                    customFields.isNotEmpty()

                if (!hasEntryPayload && importedPasskeysForItem > 0) continue
                if (title.isBlank() && !hasEntryPayload) continue

                entries.add(
                    PlaintextImportEntry(
                        title = title.ifBlank { "Untitled" },
                        username = username,
                        password = password,
                        url = primaryUrl,
                        notes = baseNotes,
                        categoryName = categoryName,
                        isFavorite = false,
                        totpSecret = totpSecret,
                        additionalUrls = additionalUrls,
                        customFields = customFields
                    )
                )
            }
        }

        return Result.success(
            VaultImportBundle(
                entries = entries,
                passkeys = passkeys,
                skippedPasskeys = skippedPasskeys,
                isEncryptedSource = false
            )
        )
    }

    /**
     * Converts an AliasVault EC P-256 JWK private key string (`{"kty":"EC","crv":"P-256","x":"...","y":"...","d":"..."}`)
     * into a canonical `(pkcs8Base64Url, publicKeyCoseBase64Url)` pair via pure JDK `KeyFactory`.
     * Builds the COSE EC2 P-256 public key from JWK `x`/`y` coordinates (falling back to [publicKeyJwkJson])
     * when the JDK-encoded PKCS#8 DER omits the optional embedded public key point.
     * Returns null for non-P-256 keys (e.g., RSA or Ed25519) or malformed JWKs.
     */
    internal fun convertEcP256JwkToPkcs8AndCose(
        jwkJson: String,
        publicKeyJwkJson: String? = null
    ): Pair<String, String>? {
        val trimmed = jwkJson.trim()
        if (!trimmed.startsWith("{")) {
            // Fallback: if a provider stored Base64url PKCS#8 directly
            return WebAuthnCrypto.normalizeImportedEcPrivateKey(trimmed)
        }
        val jwkObj = try {
            JsonParser.parseString(trimmed).takeIf { it.isJsonObject }?.asJsonObject
        } catch (_: Exception) {
            null
        } ?: return null

        val kty = jwkObj.getStringOrNull("kty")?.trim().orEmpty()
        if (kty.isNotEmpty() && !kty.equals("EC", ignoreCase = true)) {
            return null // RSA / OKP (Ed25519) unsupported by ES256-only authenticator
        }
        val crv = jwkObj.getStringOrNull("crv")?.trim().orEmpty()
        if (crv.isNotEmpty() &&
            !crv.equals("P-256", ignoreCase = true) &&
            !crv.equals("secp256r1", ignoreCase = true)
        ) {
            return null
        }

        val dB64 = jwkObj.getStringOrNull("d")?.trim() ?: return null
        val dBytes = WebAuthnCrypto.base64UrlDecode(dB64)
        if (dBytes.isEmpty() || dBytes.size > 33) return null

        return try {
            val params = AlgorithmParameters.getInstance("EC").apply {
                init(ECGenParameterSpec("secp256r1"))
            }
            val ecSpec = params.getParameterSpec(ECParameterSpec::class.java)
            val scalar = BigInteger(1, dBytes)
            if (scalar <= BigInteger.ZERO || scalar >= ecSpec.order) {
                return null
            }
            val privateKeySpec = ECPrivateKeySpec(scalar, ecSpec)
            val privateKey = KeyFactory.getInstance("EC").generatePrivate(privateKeySpec)
            val pkcs8Bytes = privateKey.encoded ?: return null
            val pkcs8B64 = WebAuthnCrypto.base64UrlEncode(pkcs8Bytes)
            pkcs8Bytes.fill(0)
            val (normalizedPkcs8, extractedCose) = WebAuthnCrypto.normalizeImportedEcPrivateKey(pkcs8B64)
                ?: return null
            val resolvedCose = extractedCose.ifBlank {
                extractCoseFromJwkObject(jwkObj) ?: publicKeyJwkJson?.let { pubStr ->
                    runCatching {
                        JsonParser.parseString(pubStr.trim()).takeIf { it.isJsonObject }?.asJsonObject
                    }.getOrNull()?.let { extractCoseFromJwkObject(it) }
                }.orEmpty()
            }
            normalizedPkcs8 to resolvedCose
        } catch (_: Exception) {
            null
        } finally {
            dBytes.fill(0)
        }
    }

    private fun extractCoseFromJwkObject(jwkObj: JsonObject): String? {
        val xB64 = jwkObj.getStringOrNull("x")?.trim() ?: return null
        val yB64 = jwkObj.getStringOrNull("y")?.trim() ?: return null
        val xRaw = WebAuthnCrypto.base64UrlDecode(xB64)
        val yRaw = WebAuthnCrypto.base64UrlDecode(yB64)
        if (xRaw.isEmpty() || yRaw.isEmpty() || xRaw.size > 33 || yRaw.size > 33) return null
        val x32 = toFixed32Unsigned(xRaw) ?: return null
        val y32 = toFixed32Unsigned(yRaw) ?: return null
        return WebAuthnCrypto.base64UrlEncode(CborEncoder.encodeCoseEc2PublicKey(x32, y32))
    }

    private fun toFixed32Unsigned(bytes: ByteArray): ByteArray? {
        val stripped = if (bytes.size == 33 && bytes[0] == 0.toByte()) {
            bytes.copyOfRange(1, 33)
        } else {
            bytes
        }
        if (stripped.size > 32) return null
        if (stripped.size == 32) return stripped
        val out = ByteArray(32)
        System.arraycopy(stripped, 0, out, 32 - stripped.size, stripped.size)
        return out
    }

    /**
     * Converts a standard 36-char GUID string into its 16 big-endian bytes, matching
     * AliasVault's `guidToBytes` utility (`core/client/src/utilities/Guid.ts`).
     */
    internal fun guidToBytes(guid: String?): ByteArray? {
        val trimmed = guid?.trim() ?: return null
        if (!GUID_REGEX.matches(trimmed)) return null
        val hex = trimmed.replace("-", "")
        return ByteArray(16) { idx ->
            hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }

    private fun parseAvuxPasskey(
        pkObj: JsonObject,
        fallbackTitle: String,
        fallbackUsername: String,
        fallbackUrl: String,
        fallbackCreatedAt: Long
    ): PlaintextImportPasskey? {
        val rawCredId = pkObj.getStringOrNull("credentialId")?.trim()
        val credBytes = if (!rawCredId.isNullOrEmpty()) {
            WebAuthnCrypto.base64UrlDecode(rawCredId)
        } else {
            guidToBytes(pkObj.getStringOrNull("id"))
        }
        if (credBytes == null || credBytes.isEmpty()) return null
        val canonicalCredId = WebAuthnCrypto.base64UrlEncode(credBytes)

        val privateKeyRaw = pkObj.getStringOrNull("privateKey")?.trim() ?: return null
        val publicKeyRaw = pkObj.getStringOrNull("publicKey")?.trim()
        val (pkcs8B64, cosePubKey) = convertEcP256JwkToPkcs8AndCose(privateKeyRaw, publicKeyRaw) ?: return null

        val rpId = pkObj.getStringOrNull("rpId")?.trim()?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?: AutofillMatcher.extractCleanDomain(fallbackUrl).takeIf { it.isNotEmpty() }
            ?: return null

        val rawUserHandle = pkObj.getStringOrNull("userHandle")?.trim().orEmpty()
        val userHandle = if (rawUserHandle.isNotEmpty()) {
            val decoded = WebAuthnCrypto.base64UrlDecode(rawUserHandle)
            if (decoded.isNotEmpty()) WebAuthnCrypto.base64UrlEncode(decoded) else ""
        } else {
            ""
        }

        val displayName = pkObj.getStringOrNull("displayName")?.trim().orEmpty()
        val userName = fallbackUsername.ifBlank { displayName }

        return PlaintextImportPasskey(
            credentialId = canonicalCredId,
            rpId = rpId,
            rpName = fallbackTitle.ifBlank { rpId },
            userHandle = userHandle,
            userName = userName,
            userDisplayName = displayName.ifBlank { userName },
            pkcs8PrivateKeyBase64Url = pkcs8B64,
            publicKeyCose = cosePubKey,
            signCount = 0L,
            createdAt = fallbackCreatedAt
        )
    }

    private fun parseCxfPasskey(
        cred: JsonObject,
        fallbackTitle: String,
        fallbackUsername: String,
        fallbackUrl: String,
        fallbackCreatedAt: Long
    ): PlaintextImportPasskey? {
        val rawCredId = cred.getStringOrNull("credentialId")?.trim() ?: return null
        val credBytes = WebAuthnCrypto.base64UrlDecode(rawCredId)
        if (credBytes.isEmpty()) return null
        val canonicalCredId = WebAuthnCrypto.base64UrlEncode(credBytes)

        val rawKey = cred.getStringOrNull("key")?.trim() ?: return null
        val (pkcs8B64, cosePubKey) = convertEcP256JwkToPkcs8AndCose(rawKey) ?: return null

        val rpId = cred.getStringOrNull("rpId")?.trim()?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?: AutofillMatcher.extractCleanDomain(fallbackUrl).takeIf { it.isNotEmpty() }
            ?: return null

        val rawUserHandle = cred.getStringOrNull("userHandle")?.trim().orEmpty()
        val userHandle = if (rawUserHandle.isNotEmpty()) {
            val decoded = WebAuthnCrypto.base64UrlDecode(rawUserHandle)
            if (decoded.isNotEmpty()) WebAuthnCrypto.base64UrlEncode(decoded) else ""
        } else {
            ""
        }

        val userDisplayName = cred.getStringOrNull("userDisplayName")?.trim().orEmpty()
        val userName = cred.getStringOrNull("username")?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackUsername.ifBlank { userDisplayName }

        return PlaintextImportPasskey(
            credentialId = canonicalCredId,
            rpId = rpId,
            rpName = fallbackTitle.ifBlank { rpId },
            userHandle = userHandle,
            userName = userName,
            userDisplayName = userDisplayName.ifBlank { userName },
            pkcs8PrivateKeyBase64Url = pkcs8B64,
            publicKeyCose = cosePubKey,
            signCount = 0L,
            createdAt = fallbackCreatedAt
        )
    }

    private fun extractManifestJson(zipBytes: ByteArray): String? {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entryCount = 0
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw IllegalArgumentException("AliasVault archive contains too many entries.")
                }
                val normalizedName = entry.name.trimStart('/').lowercase(Locale.ROOT)
                if (!entry.isDirectory && normalizedName == "manifest.json") {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_MANIFEST_BYTES) {
                            throw IllegalArgumentException("AliasVault manifest.json exceeds the 32 MB safety limit.")
                        }
                        out.write(buf, 0, read)
                    }
                    return out.toString(Charsets.UTF_8.name())
                }
                zis.closeEntry()
            }
        }
        return null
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

    private fun JsonObject.getLongOrNull(memberName: String): Long? {
        val el = get(memberName) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return try {
            el.asLong
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.getNestedFieldValue(memberName: String): String? {
        val el = get(memberName) ?: return null
        if (el.isJsonNull) return null
        if (el.isJsonPrimitive) return runCatching { el.asString }.getOrNull()
        if (el.isJsonObject) return el.asJsonObject.getStringOrNull("value")
        return null
    }
}

