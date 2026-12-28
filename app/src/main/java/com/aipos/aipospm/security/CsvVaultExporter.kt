package com.aipos.aipospm.security

import com.aipos.aipospm.data.VaultCustomField

/**
 * Decrypted password entry snapshot for portable exports (.csv and .kdbx).
 * Kept strictly in volatile RAM for the duration of a single export operation.
 */
data class PortablePasswordRecord(
    val title: String,
    val categoryName: String?,
    val username: String,
    val password: String,
    val url: String,
    val notes: String,
    val isFavorite: Boolean,
    val totpSecret: String?,
    val email: String = "",
    val additionalUrls: List<String> = emptyList(),
    val customFields: List<VaultCustomField> = emptyList()
)

/**
 * Decrypted API key snapshot for portable exports (.csv and .kdbx).
 */
data class PortableApiKeyRecord(
    val title: String,
    val categoryName: String?,
    val apiKey: String,
    val notes: String,
    val isFavorite: Boolean,
    val customFields: List<VaultCustomField> = emptyList()
)

/**
 * 100% offline, zero-dependency RFC 4180 CSV exporter using the universal Bitwarden CSV schema
 * (`folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp`),
 * directly importable into Bitwarden, KeePassXC, KeePassDX, Proton Pass, 1Password, browsers,
 * and AIPOS itself (#42).
 *
 * Security & fidelity notes:
 * - Never alters or prefixes passwords starting with `=`, `+`, `-`, or `@` so generated
 *   credentials migrate verbatim without corruption.
 * - Quotes cells containing leading/trailing whitespace so whitespace in passwords survives
 *   round-trip imports cleanly.
 */
object CsvVaultExporter {

    internal const val HEADER_LINE =
        "folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp"

    private const val CRLF = "\r\n"

    fun exportToString(
        passwords: List<PortablePasswordRecord>,
        apiKeys: List<PortableApiKeyRecord> = emptyList()
    ): String {
        val sb = StringBuilder(maxOf(256, (passwords.size + apiKeys.size) * 128))
        sb.append(HEADER_LINE).append(CRLF)

        for (entry in passwords) {
            val effectiveUsername = entry.username.ifBlank { entry.email }
            val totpUri = entry.totpSecret
                ?.takeIf { it.isNotBlank() }
                ?.let { EmergencyPdfPayloadBuilder.buildTotpUri(entry.title, effectiveUsername, it) }
                .orEmpty()
            val allUrls = buildList {
                if (entry.url.isNotBlank()) add(entry.url.trim())
                entry.additionalUrls.map { it.trim() }.filter { it.isNotEmpty() }.forEach { extra ->
                    if (none { it.equals(extra, ignoreCase = true) }) add(extra)
                }
            }
            val fieldLines = buildList {
                if (entry.username.isNotBlank() && entry.email.isNotBlank() &&
                    !entry.username.trim().equals(entry.email.trim(), ignoreCase = true)
                ) {
                    add("Email: ${entry.email.trim()}")
                }
                for (cf in entry.customFields) {
                    val label = cf.label.trim().ifEmpty { "Custom Field" }.replace('\n', ' ').replace('\r', ' ')
                    val value = cf.value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
                    add("$label: $value")
                }
            }
            appendRow(
                sb = sb,
                folder = entry.categoryName.orEmpty(),
                favorite = if (entry.isFavorite) "1" else "",
                type = "login",
                name = entry.title,
                notes = entry.notes,
                fields = fieldLines.joinToString("\n"),
                reprompt = "",
                loginUri = allUrls.joinToString(","),
                loginUsername = effectiveUsername,
                loginPassword = entry.password,
                loginTotp = totpUri
            )
        }

        for (key in apiKeys) {
            val folder = key.categoryName?.trim()?.takeIf { it.isNotEmpty() } ?: "API Keys"
            val fieldLines = key.customFields.map { cf ->
                val label = cf.label.trim().ifEmpty { "Custom Field" }.replace('\n', ' ').replace('\r', ' ')
                val value = cf.value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
                "$label: $value"
            }
            appendRow(
                sb = sb,
                folder = folder,
                favorite = if (key.isFavorite) "1" else "",
                type = "login",
                name = key.title,
                notes = key.notes,
                fields = fieldLines.joinToString("\n"),
                reprompt = "",
                loginUri = "",
                loginUsername = "",
                loginPassword = key.apiKey,
                loginTotp = ""
            )
        }

        return sb.toString()
    }

    private fun appendRow(
        sb: StringBuilder,
        folder: String,
        favorite: String,
        type: String,
        name: String,
        notes: String,
        fields: String,
        reprompt: String,
        loginUri: String,
        loginUsername: String,
        loginPassword: String,
        loginTotp: String
    ) {
        sb.append(escapeCsvCell(folder)).append(',')
        sb.append(escapeCsvCell(favorite)).append(',')
        sb.append(escapeCsvCell(type)).append(',')
        sb.append(escapeCsvCell(name)).append(',')
        sb.append(escapeCsvCell(notes)).append(',')
        sb.append(escapeCsvCell(fields)).append(',')
        sb.append(escapeCsvCell(reprompt)).append(',')
        sb.append(escapeCsvCell(loginUri)).append(',')
        sb.append(escapeCsvCell(loginUsername)).append(',')
        sb.append(escapeCsvCell(loginPassword)).append(',')
        sb.append(escapeCsvCell(loginTotp)).append(CRLF)
    }

    internal fun escapeCsvCell(value: String): String {
        if (value.isEmpty()) return ""
        val needsQuoting = value.first().isWhitespace() ||
            value.last().isWhitespace() ||
            value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }
        if (!needsQuoting) return value
        return buildString(value.length + 4) {
            append('"')
            for (ch in value) {
                if (ch == '"') append("\"\"") else append(ch)
            }
            append('"')
        }
    }
}

