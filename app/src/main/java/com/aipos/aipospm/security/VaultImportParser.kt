package com.aipos.aipospm.security

import com.google.gson.JsonParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

enum class VaultImportFormat {
    BITWARDEN_JSON,
    ALIASVAULT_CXF_JSON,
    ALIASVAULT_AVUX,
    ALIASVAULT_AVEX,
    KEEPASS_KDBX,
    CSV
}

/**
 * Thrown when the user selects an encrypted KeePass `.kdbx` database file so the UI can
 * prompt for the KeePass master password and/or optional key file (#30).
 */
class KdbxCredentialsRequiredException(
    message: String = "This KeePass (.kdbx) file is encrypted and requires a password and/or key file."
) : Exception(message)

/**
 * Unified vault file parser supporting:
 * - Direct encrypted KeePass `.kdbx` detection (routed to [KdbxVaultImporter])
 * - AliasVault `.avux` unencrypted archive (credentials + EC P-256 passkeys), FIDO CXF `.json`,
 *   AliasVault `.csv`, and friendly `.avex` rejection (#34)
 * - Bitwarden unencrypted `.json` (credentials + passkeys)
 * - Bitwarden, KeePass, 1Password, and localized `.csv` exports
 */
object VaultImportParser {

    private const val MAX_IMPORT_BYTES = 64 * 1024 * 1024 // 64 MiB safety ceiling

    fun detectFormat(content: String, fileName: String? = null): VaultImportFormat {
        if (fileName != null) {
            when {
                fileName.endsWith(".kdbx", ignoreCase = true) -> return VaultImportFormat.KEEPASS_KDBX
                fileName.endsWith(".avex", ignoreCase = true) -> return VaultImportFormat.ALIASVAULT_AVEX
                fileName.endsWith(".avux", ignoreCase = true) -> return VaultImportFormat.ALIASVAULT_AVUX
            }
        }
        val trimmed = content.stripBom().trimStart()
        if (trimmed.startsWith("{")) {
            val isCxf = looksLikeCxfJson(trimmed)
            return if (isCxf) VaultImportFormat.ALIASVAULT_CXF_JSON else VaultImportFormat.BITWARDEN_JSON
        }
        if (fileName != null && fileName.endsWith(".json", ignoreCase = true)) {
            return VaultImportFormat.BITWARDEN_JSON
        }
        return VaultImportFormat.CSV
    }

    /**
     * Fast structural sniff avoiding a full double-parse of multi-megabyte JSON vaults.
     */
    private fun looksLikeCxfJson(trimmedJson: String): Boolean {
        val hasAccountsKey = trimmedJson.contains("\"accounts\"")
        val hasCxfMarker = trimmedJson.contains("\"exporterRpId\"") ||
            trimmedJson.contains("\"exporterDisplayName\"") ||
            trimmedJson.contains("\"version\"")
        if (!hasAccountsKey || !hasCxfMarker) return false
        return runCatching {
            val el = JsonParser.parseString(trimmedJson)
            el.isJsonObject && AliasVaultImporter.isCxfJson(el.asJsonObject)
        }.getOrDefault(false)
    }

    fun parse(inputStream: InputStream, fileName: String? = null): Result<List<PlaintextImportEntry>> {
        return parseBundle(inputStream, fileName).map { it.entries }
    }

    fun parseBundle(inputStream: InputStream, fileName: String? = null): Result<VaultImportBundle> {
        val rawBytes = try {
            readBoundedBytes(inputStream, MAX_IMPORT_BYTES)
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException(e.message ?: "Could not read the selected file.", e))
        }

        if (rawBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected file is empty."))
        }

        // Binary magic checks first so renamed files are still detected accurately
        if (KdbxHeaderSafetyValidator.isKdbxMagic(rawBytes) ||
            (fileName != null && fileName.endsWith(".kdbx", ignoreCase = true))
        ) {
            return Result.failure(KdbxCredentialsRequiredException())
        }

        if (fileName != null && fileName.endsWith(".avex", ignoreCase = true)) {
            return Result.failure(
                EncryptedVaultException(
                    "Encrypted AliasVault (.avex) exports cannot be decrypted directly yet. " +
                        "Please export an unencrypted AliasVault (.avux) archive (for credentials and passkeys) " +
                        "or CSV from AliasVault Settings → Import / Export, then delete the unencrypted file when prompted."
                )
            )
        }

        if (AliasVaultImporter.isZipMagic(rawBytes) ||
            (fileName != null && fileName.endsWith(".avux", ignoreCase = true))
        ) {
            return AliasVaultImporter.parseAvux(rawBytes)
        }

        val content = try {
            ByteArrayInputStream(rawBytes).stripBom().use { it.readText() }
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Could not decode the selected file as UTF-8 text: ${e.message}", e))
        }

        if (content.isBlank()) {
            return Result.failure(IllegalArgumentException("The selected file is empty."))
        }

        return when (detectFormat(content, fileName)) {
            VaultImportFormat.KEEPASS_KDBX -> Result.failure(KdbxCredentialsRequiredException())
            VaultImportFormat.ALIASVAULT_AVEX -> Result.failure(
                EncryptedVaultException(
                    "Encrypted AliasVault (.avex) exports cannot be decrypted directly yet. " +
                        "Please export an unencrypted AliasVault (.avux) archive or CSV instead."
                )
            )
            VaultImportFormat.ALIASVAULT_AVUX -> AliasVaultImporter.parseAvux(rawBytes)
            VaultImportFormat.ALIASVAULT_CXF_JSON -> AliasVaultImporter.parseCxfJson(content)
            VaultImportFormat.BITWARDEN_JSON -> BitwardenJsonMapper.parseBundle(content)
            VaultImportFormat.CSV -> {
                try {
                    val rows = CsvParser.parse(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)))
                    Result.success(VaultImportBundle(entries = CsvImportMapper.map(rows)))
                } catch (e: Exception) {
                    Result.failure(IllegalArgumentException("Failed to parse CSV file: ${e.message}", e))
                }
            }
        }
    }

    internal fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = inputStream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("The selected file exceeds the ${maxBytes / (1024 * 1024)} MB safety limit.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }
}
