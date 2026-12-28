package com.aipos.aipospm

import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.decode
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.models.EntryValue
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.security.BitwardenJsonMapper
import com.aipos.aipospm.security.CsvImportMapper
import com.aipos.aipospm.security.CsvParser
import com.aipos.aipospm.security.CsvVaultExporter
import com.aipos.aipospm.security.EmergencyPdfPayloadBuilder
import com.aipos.aipospm.security.KdbxVaultExporter
import com.aipos.aipospm.security.KdbxVaultImporter
import com.aipos.aipospm.security.PdfApiKeyItem
import com.aipos.aipospm.security.PdfEmergencySheetData
import com.aipos.aipospm.security.PdfExportOptions
import com.aipos.aipospm.security.PdfPasswordItem
import com.aipos.aipospm.security.PortableApiKeyRecord
import com.aipos.aipospm.security.PortablePasswordRecord
import com.aipos.aipospm.ui.viewmodels.ApiKeyBackup
import com.aipos.aipospm.ui.viewmodels.BackupPayload
import com.aipos.aipospm.ui.viewmodels.CustomFieldBackup
import com.aipos.aipospm.ui.viewmodels.PasswordBackup
import com.google.gson.Gson
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end JVM round-trip tests verifying Email, Additional Websites, and Custom Fields (#35)
 * across KeePass (.kdbx), Bitwarden JSON, RFC 4180 CSV, Printable PDF filtering, and .bin BackupPayload.
 */
class PortableExportImportV19Test {

    @Test
    fun kdbxExportAndImport_roundTripsEmailExtraUrlsAndInnerEncryptedHiddenCustomFields() {
        val passwords = listOf(
            PortablePasswordRecord(
                title = "Cloud Console",
                categoryName = "Work / Cloud",
                username = "dev_admin",
                email = "dev@company.example",
                password = "Sup3r!Password",
                url = "https://console.company.example",
                additionalUrls = listOf(
                    "https://sso.company.example",
                    "androidapp://com.company.console"
                ),
                notes = "Production console access",
                isFavorite = true,
                totpSecret = "JBSWY3DPEHPK3PXP",
                customFields = listOf(
                    VaultCustomField("Account ID", "99482716", CustomFieldType.TEXT),
                    VaultCustomField("Support PIN", " 7731 ", CustomFieldType.HIDDEN),
                    VaultCustomField("Renewal Date", "2028-01-01", CustomFieldType.DATE)
                )
            )
        )
        val apiKeys = listOf(
            PortableApiKeyRecord(
                title = "Stripe Live",
                categoryName = "Billing",
                apiKey = "sk_live_abc123",
                notes = "Rotate quarterly",
                isFavorite = false,
                customFields = listOf(
                    VaultCustomField("Webhook Secret", "whsec_999", CustomFieldType.HIDDEN),
                    VaultCustomField("Environment", "production", CustomFieldType.TEXT)
                )
            )
        )

        val out = ByteArrayOutputStream()
        val exportResult = KdbxVaultExporter.export(
            passwords = passwords,
            apiKeys = apiKeys,
            passwordChars = "RoundTripPass!2026".toCharArray(),
            outputStream = out,
            argon2MemoryBytes = 1_048_576UL, // 1 MiB for fast JVM test execution
            argon2Iterations = 2UL,
            argon2Parallelism = 1U
        )
        assertTrue("Export failed: ${exportResult.exceptionOrNull()}", exportResult.isSuccess)
        val kdbxBytes = out.toByteArray()

        // Verify raw KDBX XML inner-stream protection: Hidden custom fields MUST be EntryValue.Encrypted
        val rawDb = KeePassDatabase.decode(
            ByteArrayInputStream(kdbxBytes),
            Credentials.from(EncryptedValue.fromString("RoundTripPass!2026"))
        )
        val cloudRawEntry = rawDb.content.group.groups
            .first { it.name == "Work" }.groups
            .first { it.name == "Cloud" }.entries.single()
        assertTrue(cloudRawEntry.fields["Support PIN"] is EntryValue.Encrypted)
        assertTrue(cloudRawEntry.fields["Account ID"] is EntryValue.Plain)
        assertEquals("dev@company.example", cloudRawEntry.fields["Email"]?.content)
        assertEquals("https://sso.company.example", cloudRawEntry.fields["KP2A_URL_1"]?.content)
        assertEquals("androidapp://com.company.console", cloudRawEntry.fields["KP2A_URL_2"]?.content)

        // Now import back through KdbxVaultImporter and verify lossless reconstruction
        val importResult = KdbxVaultImporter.import(
            kdbxBytes = kdbxBytes,
            passwordChars = "RoundTripPass!2026".toCharArray()
        )
        assertTrue("Import failed: ${importResult.exceptionOrNull()}", importResult.isSuccess)
        val imported = importResult.getOrThrow().entries
        assertEquals(2, imported.size)

        val importedCloud = imported.first { it.title == "Cloud Console" }
        assertEquals("dev_admin", importedCloud.username)
        assertEquals("dev@company.example", importedCloud.email)
        assertEquals("https://console.company.example", importedCloud.url)
        assertEquals(
            listOf("https://sso.company.example", "androidapp://com.company.console"),
            importedCloud.additionalUrls
        )
        assertEquals("Production console access", importedCloud.notes)
        val pinField = importedCloud.customFields.firstOrNull { it.label == "Support PIN" }
        assertNotNull(pinField)
        assertEquals(" 7731 ", pinField?.value)
        assertEquals(CustomFieldType.HIDDEN, pinField?.type)
        assertEquals(
            "99482716",
            importedCloud.customFields.firstOrNull { it.label == "Account ID" }?.value
        )

        val importedApi = imported.first { it.title == "Stripe Live" }
        val webhookField = importedApi.customFields.firstOrNull { it.label == "Webhook Secret" }
        assertNotNull(webhookField)
        assertEquals("whsec_999", webhookField?.value)
        assertEquals(CustomFieldType.HIDDEN, webhookField?.type)
    }

    @Test
    fun bitwardenJson_importsMultipleUrisAndHiddenAndTextCustomFields() {
        val json = """
            {
              "encrypted": false,
              "folders": [{"id": "f1", "name": "Finance"}],
              "items": [
                {
                  "type": 1,
                  "name": "Example Bank",
                  "folderId": "f1",
                  "notes": "Main checking",
                  "fields": [
                    {"name": "Branch Code", "value": "0042", "type": 0},
                    {"name": "Telephone PIN", "value": "8844", "type": 1}
                  ],
                  "login": {
                    "username": "member01",
                    "password": "BankPassword!9",
                    "uris": [
                      {"uri": "https://bank.example.com"},
                      {"uri": "https://mobile.bank.example.com"},
                      {"uri": "androidapp://com.example.bank"}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = BitwardenJsonMapper.parseBundle(json)
        assertTrue("Expected success, got ${result.exceptionOrNull()}", result.isSuccess)
        val entry = result.getOrThrow().entries.single()
        assertEquals("https://bank.example.com", entry.url)
        assertEquals(
            listOf("https://mobile.bank.example.com", "androidapp://com.example.bank"),
            entry.additionalUrls
        )
        assertEquals(2, entry.customFields.size)
        assertEquals(VaultCustomField("Branch Code", "0042", CustomFieldType.TEXT), entry.customFields[0])
        assertEquals(VaultCustomField("Telephone PIN", "8844", CustomFieldType.HIDDEN), entry.customFields[1])
    }

    @Test
    fun csvExportAndImport_roundTripsEmailAdditionalUrlsAndCustomFields() {
        val csv = CsvVaultExporter.exportToString(
            passwords = listOf(
                PortablePasswordRecord(
                    title = "Forum",
                    categoryName = "Community",
                    username = "coder99",
                    email = "coder99@example.net",
                    password = "=Pass,With\"Quote!",
                    url = "https://forum.example.net",
                    additionalUrls = listOf("https://auth.example.net"),
                    notes = "Keep safe",
                    isFavorite = true,
                    totpSecret = null,
                    customFields = listOf(
                        VaultCustomField("Member Since", "2024-05-01", CustomFieldType.DATE),
                        VaultCustomField("Recovery Code", "REC-991", CustomFieldType.HIDDEN)
                    )
                )
            )
        )

        val rows = CsvParser.parse(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        val imported = CsvImportMapper.map(rows)
        assertEquals(1, imported.size)
        val entry = imported.single()
        assertEquals("coder99", entry.username)
        assertEquals("coder99@example.net", entry.email)
        assertEquals("=Pass,With\"Quote!", entry.password)
        assertEquals("https://forum.example.net", entry.url)
        assertEquals(listOf("https://auth.example.net"), entry.additionalUrls)
        assertEquals(2, entry.customFields.size)
        assertEquals("Member Since", entry.customFields[0].label)
        assertEquals("2024-05-01", entry.customFields[0].value)
        assertEquals("Recovery Code", entry.customFields[1].label)
        assertEquals("REC-991", entry.customFields[1].value)
    }

    @Test
    fun emergencyPdfFilter_respectsIncludeCustomFieldsOption() {
        val sheet = PdfEmergencySheetData(
            generatedAtMillis = 1767261600000L,
            passwords = listOf(
                PdfPasswordItem(
                    title = "Bank",
                    categoryName = "Finance",
                    username = "user1",
                    email = "user1@example.com",
                    password = "pw",
                    url = "https://bank.example",
                    additionalUrls = listOf("https://m.bank.example"),
                    notes = "Note",
                    totpSecret = null,
                    customFields = listOf(VaultCustomField("PIN", "4321", CustomFieldType.HIDDEN))
                )
            ),
            apiKeys = listOf(
                PdfApiKeyItem(
                    title = "OpenAI",
                    service = "",
                    categoryName = "AI",
                    apiKey = "sk-123",
                    notes = "Note",
                    customFields = listOf(VaultCustomField("Org ID", "org-xyz", CustomFieldType.TEXT))
                )
            ),
            passkeys = emptyList()
        )

        val included = EmergencyPdfPayloadBuilder.filterForOptions(sheet, PdfExportOptions(includeCustomFields = true))
        assertEquals(1, included.passwords.single().customFields.size)
        assertEquals(1, included.apiKeys.single().customFields.size)

        val excluded = EmergencyPdfPayloadBuilder.filterForOptions(sheet, PdfExportOptions(includeCustomFields = false))
        assertTrue(excluded.passwords.single().customFields.isEmpty())
        assertTrue(excluded.apiKeys.single().customFields.isEmpty())
    }

    @Test
    fun backupPayloadV9_roundTripsAndStaysBackwardCompatibleWithLegacyBackups() {
        val gson = Gson()
        val payload = BackupPayload(
            version = 9,
            categories = emptyList(),
            passwords = listOf(
                PasswordBackup(
                    id = 1,
                    title = "GitHub",
                    username = "octocat",
                    plaintext = "pw",
                    url = "https://github.com",
                    notes = "n",
                    categoryId = null,
                    isFavorite = true,
                    createdAt = 1L,
                    updatedAt = 2L,
                    email = "octo@github.com",
                    additionalUrls = listOf("https://gist.github.com"),
                    customFields = listOf(CustomFieldBackup("PIN", "9911", "HIDDEN"))
                )
            ),
            apiKeys = listOf(
                ApiKeyBackup(
                    id = 2,
                    serviceName = "Stripe",
                    plaintext = "sk_test",
                    notes = "",
                    categoryId = null,
                    isFavorite = false,
                    createdAt = 1L,
                    updatedAt = 2L,
                    customFields = listOf(CustomFieldBackup("Env", "prod", "TEXT"))
                )
            )
        )

        val parsed = gson.fromJson(gson.toJson(payload), BackupPayload::class.java)
        assertEquals(9, parsed.version)
        assertEquals("octo@github.com", parsed.passwords?.first()?.email)
        assertEquals(listOf("https://gist.github.com"), parsed.passwords?.first()?.additionalUrls)
        assertEquals("HIDDEN", parsed.passwords?.first()?.customFields?.first()?.type)
        assertEquals("prod", parsed.apiKeys?.first()?.customFields?.first()?.value)

        // Legacy v8 JSON without email/additionalUrls/customFields parses cleanly with nulls
        val legacyJson = """
            {"version":8,"categories":[],"passwords":[{"id":1,"title":"Old","username":"u","plaintext":"p","url":"","notes":"","categoryId":null,"isFavorite":false,"createdAt":1,"updatedAt":2}],"apiKeys":[]}
        """.trimIndent()
        val legacyParsed = gson.fromJson(legacyJson, BackupPayload::class.java)
        assertEquals(8, legacyParsed.version)
        assertEquals("Old", legacyParsed.passwords?.first()?.title)
        assertTrue(legacyParsed.passwords?.first()?.customFields.isNullOrEmpty())
    }

    @Test
    fun kdbxExport_disambiguatesCustomFieldsNamedLikeEmptyStandardKeys() {
        val noteOnly = PortablePasswordRecord(
            title = "Router Info",
            categoryName = "Home",
            username = "",
            password = "",
            url = "",
            notes = "Living room router",
            isFavorite = false,
            totpSecret = null,
            customFields = listOf(
                VaultCustomField("Password", "guest-wifi-pass", CustomFieldType.HIDDEN),
                VaultCustomField("URL", "http://192.168.1.1", CustomFieldType.TEXT)
            )
        )
        val out = ByteArrayOutputStream()
        val res = KdbxVaultExporter.export(
            passwords = listOf(noteOnly),
            passwordChars = "ReserveTest!2026".toCharArray(),
            outputStream = out,
            argon2MemoryBytes = 1_048_576UL,
            argon2Iterations = 2UL,
            argon2Parallelism = 1U
        )
        assertTrue(res.isSuccess)
        val rawDb = KeePassDatabase.decode(
            ByteArrayInputStream(out.toByteArray()),
            Credentials.from(EncryptedValue.fromString("ReserveTest!2026"))
        )
        val rawEntry = rawDb.content.group.groups.single().entries.single()
        // Built-in Password and URL slots remain empty; custom fields are disambiguated
        assertEquals(null, rawEntry.fields["Password"])
        assertEquals(null, rawEntry.fields["URL"])
        assertTrue(rawEntry.fields["Password (2)"] is EntryValue.Encrypted)
        assertEquals("guest-wifi-pass", rawEntry.fields["Password (2)"]?.content)
        assertEquals("http://192.168.1.1", rawEntry.fields["URL (2)"]?.content)
    }
}

