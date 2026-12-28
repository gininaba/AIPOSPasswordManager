package com.aipos.aipospm.security

import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.VaultCustomField

data class PlaintextImportEntry(
    val title: String,
    val username: String,
    val password: String,
    val url: String = "",
    val notes: String = "",
    val categoryName: String? = null,
    val isFavorite: Boolean = false,
    val totpSecret: String? = null,
    val email: String = "",
    val additionalUrls: List<String> = emptyList(),
    val customFields: List<VaultCustomField> = emptyList()
)

object CsvImportMapper {
    /**
     * Extracts a clean Base32 TOTP secret from either a raw secret string or an `otpauth://` URI.
     */
    internal fun extractTotpSecret(raw: String?): String? {
        var totpSecret = raw?.trim()?.ifBlank { null } ?: return null
        if (totpSecret.startsWith("otpauth://", ignoreCase = true)) {
            val secretParam = "secret="
            val idx = totpSecret.indexOf(secretParam, ignoreCase = true)
            if (idx != -1) {
                val start = idx + secretParam.length
                val end = totpSecret.indexOf('&', start)
                totpSecret = if (end != -1) {
                    totpSecret.substring(start, end)
                } else {
                    totpSecret.substring(start)
                }
            }
        }
        return totpSecret.replace(" ", "").trim().ifBlank { null }
    }

    /**
     * Maps parsed CSV rows (where the first row is headers) into a list of [PlaintextImportEntry] objects.
     * Uses resilient header normalization (BOM-stripped, trimmed, lowercase) and aliases to support
     * Bitwarden, KeePass, 1Password, and localized CSV exports.
     */
    fun map(rows: List<List<String>>): List<PlaintextImportEntry> {
        if (rows.isEmpty()) return emptyList()

        val headers = rows[0].map { it.replace("\uFEFF", "").trim().lowercase() }
        val entries = mutableListOf<PlaintextImportEntry>()

        // Header mapping aliases (English + AliasVault + common localized exports: RU, DE, FR, ES)
        val titleIdxs = listOf(
            "title", "name", "servicename", "item title", "service", "account",
            "название", "имя", "titel", "nom", "título", "nombre"
        )
        val usernameIdxs = listOf(
            "username", "login_username", "user name", "user", "login",
            "логин", "имя пользователя", "benutzername", "nom d'utilisateur", "usuario"
        )
        val emailOnlyIdxs = listOf(
            "email", "e-mail", "emailaddress", "email_address"
        )
        val aliasEmailIdxs = listOf(
            "aliasemail", "alias_email"
        )
        val fieldsIdxs = listOf(
            "fields", "custom_fields", "customfields"
        )
        val passwordIdxs = listOf(
            "password", "currentpassword", "login_password", "pass", "code",
            "пароль", "passwort", "mot de passe", "contraseña"
        )
        val urlIdxs = listOf(
            "url", "serviceurl", "login_uri", "website", "link", "uri",
            "сайт", "адрес", "webseite", "site web", "sitio web"
        )
        val notesIdxs = listOf(
            "notes", "note", "comment", "comments",
            "заметки", "примечания", "notizen", "remarques", "notas"
        )
        val categoryIdxs = listOf(
            "group", "folder", "folderpath", "category",
            "папка", "группа", "категория", "ordner", "kategorie", "dossier", "catégorie", "carpeta", "categoría"
        )
        val favoriteIdxs = listOf(
            "favorite", "is_favorite", "fav",
            "избранное", "favorit", "favori", "favorito"
        )
        val totpIdxs = listOf(
            "totp", "twofactorsecret", "login_totp", "one-time password", "totp_secret", "otpauth", "2fa", "otp"
        )

        fun findIndex(names: List<String>): Int {
            for (name in names) {
                val idx = headers.indexOf(name)
                if (idx != -1) return idx
            }
            return -1
        }

        val titleCol = findIndex(titleIdxs)
        val rawUsernameCol = findIndex(usernameIdxs)
        val emailOnlyCol = findIndex(emailOnlyIdxs)
        val usernameCol = if (rawUsernameCol != -1) rawUsernameCol else emailOnlyCol
        val distinctEmailCol = if (rawUsernameCol != -1) emailOnlyCol else -1
        val aliasEmailCol = findIndex(aliasEmailIdxs)
        val fieldsCol = findIndex(fieldsIdxs)
        val passwordCol = findIndex(passwordIdxs)
        val urlCol = findIndex(urlIdxs)
        val notesCol = findIndex(notesIdxs)
        val categoryCol = findIndex(categoryIdxs)
        val favoriteCol = findIndex(favoriteIdxs)
        val totpCol = findIndex(totpIdxs)

        // If we can't find title and password fields, it's not a recognizable password CSV format.
        if (titleCol == -1 && passwordCol == -1) {
            return emptyList()
        }

        for (i in 1 until rows.size) {
            val row = rows[i]
            if (row.isEmpty()) continue

            fun getVal(col: Int, trim: Boolean = true): String {
                if (col >= 0 && col < row.size) {
                    return if (trim) row[col].trim() else row[col]
                }
                return ""
            }

            val title = getVal(titleCol)
            val rawUsername = getVal(usernameCol)
            val distinctEmail = getVal(distinctEmailCol)
            val aliasEmail = getVal(aliasEmailCol)
            val candidateEmail = distinctEmail.ifBlank { aliasEmail }
            val username = rawUsername.ifBlank { candidateEmail }
            var email = if (rawUsername.isNotBlank() && candidateEmail.isNotBlank() && !rawUsername.equals(candidateEmail, ignoreCase = true)) {
                candidateEmail
            } else {
                ""
            }
            // Preserve leading/trailing spaces in passwords verbatim
            val password = getVal(passwordCol, trim = false)
            val rawUrl = getVal(urlCol)
            val urlList = rawUrl.split(',', '\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            val url = urlList.firstOrNull().orEmpty()
            val additionalUrls = if (urlList.size > 1) urlList.drop(1) else emptyList()
            val notes = getVal(notesCol)
            val parsedCustomFields = mutableListOf<VaultCustomField>()
            val rawFieldsCell = getVal(fieldsCol, trim = false)
            if (rawFieldsCell.isNotBlank()) {
                for (line in rawFieldsCell.replace("\r\n", "\n").split('\n')) {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx <= 0) continue
                    val label = line.substring(0, colonIdx).trim()
                    val value = line.substring(colonIdx + 1).let {
                        if (it.startsWith(" ")) it.substring(1) else it
                    }
                    if (label.isEmpty() && value.isBlank()) continue
                    if (label.equals("Email", ignoreCase = true) && email.isBlank() &&
                        value.isNotBlank() && !value.trim().equals(username, ignoreCase = true)
                    ) {
                        email = value.trim()
                    } else {
                        parsedCustomFields.add(
                            VaultCustomField(
                                label = label,
                                value = value,
                                type = CustomFieldType.TEXT
                            )
                        )
                    }
                }
            }
            val category = getVal(categoryCol).ifBlank { null }
            val favoriteStr = getVal(favoriteCol).lowercase()
            val isFavorite = favoriteStr == "1" || favoriteStr == "true" || favoriteStr == "yes"

            val totpSecret = extractTotpSecret(getVal(totpCol))

            // Skip entirely blank rows
            if (title.isBlank() && password.isBlank() && username.isBlank() && email.isBlank()) continue

            entries.add(
                PlaintextImportEntry(
                    title = title.ifBlank { "Untitled" },
                    username = username,
                    password = password,
                    url = url,
                    notes = notes,
                    categoryName = category,
                    isFavorite = isFavorite,
                    totpSecret = totpSecret,
                    email = email,
                    additionalUrls = additionalUrls,
                    customFields = parsedCustomFields
                )
            )
        }

        return entries
    }
}
