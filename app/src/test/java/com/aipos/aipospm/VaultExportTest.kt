package com.aipos.aipospm

import app.keemobile.kotpass.constants.BasicField
import app.keemobile.kotpass.cryptography.EncryptedValue
import app.keemobile.kotpass.database.Credentials
import app.keemobile.kotpass.database.KeePassDatabase
import app.keemobile.kotpass.database.decode
import app.keemobile.kotpass.models.EntryValue
import com.aipos.aipospm.security.CsvImportMapper
import com.aipos.aipospm.security.CsvParser
import com.aipos.aipospm.security.CsvVaultExporter
import com.aipos.aipospm.security.KdbxHeaderSafetyValidator
import com.aipos.aipospm.security.KdbxVaultExporter
import com.aipos.aipospm.security.KdbxVaultImporter
import com.aipos.aipospm.security.PortableApiKeyRecord
import com.aipos.aipospm.security.PortablePasswordRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class VaultExportTest {

    @Test
    fun testCsvEscapeCell_rfc4180AndFormulaSafePasswordPreservation() {
        assertEquals("plain", CsvVaultExporter.escapeCsvCell("plain"))
        assertEquals("\"hello, world\"", CsvVaultExporter.escapeCsvCell("hello, world"))
        assertEquals("\"say \"\"hi\"\"\"", CsvVaultExporter.escapeCsvCell("say \"hi\""))
        assertEquals("\"line1\nline2\"", CsvVaultExporter.escapeCsvCell("line1\nline2"))
        // Leading/trailing spaces must be quoted so whitespace passwords survive import
        assertEquals("\" leadAndTrail \"", CsvVaultExporter.escapeCsvCell(" leadAndTrail "))
        // Leading =, +, -, @ MUST NEVER be modified or prefixed with a single quote
        assertEquals("=Pass+123-@", CsvVaultExporter.escapeCsvCell("=Pass+123-@"))
        assertEquals("+4912345", CsvVaultExporter.escapeCsvCell("+4912345"))
        assertEquals("-dashPass", CsvVaultExporter.escapeCsvCell("-dashPass"))
        assertEquals("@handlePass", CsvVaultExporter.escapeCsvCell("@handlePass"))
    }

    @Test
    fun testCsvExport_bitwardenSchemaAndLosslessRoundTrip() {
        val passwords = listOf(
            PortablePasswordRecord(
                title = "GitHub, Inc.",
                categoryName = "Work / Dev",
                username = "octocat@example.com",
                password = " =P@ss,\"word\" ",
                url = "https://github.com/login",
                notes = "Line 1: \"primary\"\nLine 2: recovery, backup",
                isFavorite = true,
                totpSecret = "JBSWY3DPEHPK3PXP"
            ),
            PortablePasswordRecord(
                title = "Simple Mail",
                categoryName = null,
                username = "user@mail.example",
                password = "+SimplePassword99",
                url = "https://mail.example",
                notes = "",
                isFavorite = false,
                totpSecret = null
            )
        )
        val apiKeys = listOf(
            PortableApiKeyRecord(
                title = "OpenAI Key",
                categoryName = "Cloud",
                apiKey = "sk-test-1234567890",
                notes = "Production key",
                isFavorite = true
            ),
            PortableApiKeyRecord(
                title = "Uncategorized Token",
                categoryName = null,
                apiKey = "tok_abcdef",
                notes = "",
                isFavorite = false
            )
        )

        val csvString = CsvVaultExporter.exportToString(passwords = passwords, apiKeys = apiKeys)
        assertTrue(csvString.startsWith("${CsvVaultExporter.HEADER_LINE}\r\n"))

        val parsedRows = CsvParser.parse(ByteArrayInputStream(csvString.toByteArray(Charsets.UTF_8)))
        val imported = CsvImportMapper.map(parsedRows)
        assertEquals(4, imported.size)

        val github = imported[0]
        assertEquals("GitHub, Inc.", github.title)
        assertEquals("Work / Dev", github.categoryName)
        assertEquals("octocat@example.com", github.username)
        assertEquals(" =P@ss,\"word\" ", github.password)
        assertEquals("https://github.com/login", github.url)
        assertEquals("Line 1: \"primary\"\nLine 2: recovery, backup", github.notes)
        assertTrue(github.isFavorite)
        assertEquals("JBSWY3DPEHPK3PXP", github.totpSecret)

        val mail = imported[1]
        assertEquals("Simple Mail", mail.title)
        assertNull(mail.categoryName)
        assertEquals("+SimplePassword99", mail.password)
        assertFalse(mail.isFavorite)
        assertNull(mail.totpSecret)

        val openai = imported[2]
        assertEquals("OpenAI Key", openai.title)
        assertEquals("Cloud", openai.categoryName)
        assertEquals("sk-test-1234567890", openai.password)
        assertEquals("Production key", openai.notes)
        assertTrue(openai.isFavorite)

        val uncategorized = imported[3]
        assertEquals("Uncategorized Token", uncategorized.title)
        assertEquals("API Keys", uncategorized.categoryName)
        assertEquals("tok_abcdef", uncategorized.password)

        // Excluding API keys should emit only password rows
        val passwordsOnlyCsv = CsvVaultExporter.exportToString(passwords = passwords, apiKeys = emptyList())
        val passwordsOnlyImported = CsvImportMapper.map(
            CsvParser.parse(ByteArrayInputStream(passwordsOnlyCsv.toByteArray(Charsets.UTF_8)))
        )
        assertEquals(2, passwordsOnlyImported.size)
    }

    @Test
    fun testKdbxExport_rejectsShortPasswordAndEmptyVaultAndZeroesBuffer() {
        val sample = listOf(
            PortablePasswordRecord(
                title = "Example",
                categoryName = null,
                username = "u",
                password = "p",
                url = "",
                notes = "",
                isFavorite = false,
                totpSecret = null
            )
        )

        val shortChars = "1234567".toCharArray()
        val shortResult = KdbxVaultExporter.export(
            passwords = sample,
            passwordChars = shortChars,
            outputStream = ByteArrayOutputStream(),
            argon2MemoryBytes = 64UL * 1024UL,
            argon2Iterations = 1UL,
            argon2Parallelism = 1U
        )
        assertTrue(shortResult.isFailure)
        assertTrue(shortChars.all { it == '\u0000' })

        val validChars = "StrongPass123!".toCharArray()
        val emptyResult = KdbxVaultExporter.export(
            passwords = emptyList(),
            apiKeys = emptyList(),
            passwordChars = validChars,
            outputStream = ByteArrayOutputStream(),
            argon2MemoryBytes = 64UL * 1024UL,
            argon2Iterations = 1UL,
            argon2Parallelism = 1U
        )
        assertTrue(emptyResult.isFailure)
        assertTrue(validChars.all { it == '\u0000' })
    }

    @Test
    fun testKdbxExport_defaultKdfParametersWithinValidatorSafetyLimits() {
        assertTrue(
            KdbxVaultExporter.DEFAULT_ARGON2_MEMORY_BYTES <= KdbxHeaderSafetyValidator.MAX_ARGON2_MEMORY_BYTES.toULong()
        )
        assertTrue(
            KdbxVaultExporter.DEFAULT_ARGON2_ITERATIONS <= KdbxHeaderSafetyValidator.MAX_ARGON2_ITERATIONS.toULong()
        )
        assertTrue(
            KdbxVaultExporter.DEFAULT_ARGON2_PARALLELISM <= KdbxHeaderSafetyValidator.MAX_ARGON2_PARALLELISM.toUInt()
        )
    }

    @Test
    fun testKdbxExport_nestedGroupsEncryptionAndLosslessRoundTrip() {
        val passwords = listOf(
            PortablePasswordRecord(
                title = "GitHub",
                categoryName = "Work / Dev",
                username = "octocat",
                password = " s3cret=Pass! ",
                url = "https://github.com",
                notes = "Primary account\nLine 2",
                isFavorite = true,
                totpSecret = "JBSWY3DPEHPK3PXP"
            ),
            PortablePasswordRecord(
                title = "Root Entry",
                categoryName = null,
                username = "rootuser",
                password = "RootPassword42",
                url = "https://example.org",
                notes = "",
                isFavorite = false,
                totpSecret = null
            )
        )
        val apiKeys = listOf(
            PortableApiKeyRecord(
                title = "Cloud Token",
                categoryName = "API Keys",
                apiKey = "tok_live_999",
                notes = "No double nesting",
                isFavorite = false
            ),
            PortableApiKeyRecord(
                title = "Stripe Key",
                categoryName = "Billing",
                apiKey = "sk_live_abc",
                notes = "Nested under API Keys",
                isFavorite = false
            ),
            PortableApiKeyRecord(
                title = "Re-Exported Key",
                categoryName = "API Keys / Production",
                apiKey = "sk_reexport_777",
                notes = "Must not double-nest under API Keys / API Keys",
                isFavorite = false
            )
        )

        val out = ByteArrayOutputStream()
        val exportChars = "MyKdbxSecret99!".toCharArray()
        val exportResult = KdbxVaultExporter.export(
            passwords = passwords,
            apiKeys = apiKeys,
            passwordChars = exportChars,
            outputStream = out,
            // Fast Argon2id params for JVM unit tests (production defaults tested separately above)
            argon2MemoryBytes = 64UL * 1024UL,
            argon2Iterations = 1UL,
            argon2Parallelism = 1U
        )
        assertTrue("Export failed: ${exportResult.exceptionOrNull()}", exportResult.isSuccess)
        assertEquals(5, exportResult.getOrNull())
        // Caller password buffer must be zeroed immediately
        assertTrue(exportChars.all { it == '\u0000' })

        val kdbxBytes = out.toByteArray()
        assertTrue(kdbxBytes.isNotEmpty())

        // Must pass our own KDBX header safety validator
        val safetyCheck = KdbxHeaderSafetyValidator.validate(kdbxBytes)
        assertTrue("Safety validator rejected exported KDBX: $safetyCheck", safetyCheck.isSuccess)

        // Inspect raw decoded KDBX structure to verify encrypted fields and group tree
        val decodedDb = KeePassDatabase.decode(
            ByteArrayInputStream(kdbxBytes),
            Credentials.from(EncryptedValue.fromString("MyKdbxSecret99!"))
        )
        val workGroup = decodedDb.content.group.groups.firstOrNull { it.name == "Work" }
        assertNotNull(workGroup)
        val devGroup = workGroup!!.groups.firstOrNull { it.name == "Dev" }
        assertNotNull(devGroup)
        val rawGithub = devGroup!!.entries.single()
        assertTrue(rawGithub.fields[BasicField.Password()] is EntryValue.Encrypted)
        assertTrue(rawGithub.fields["otp"] is EntryValue.Encrypted)

        // Wrong password must fail to unlock via KdbxVaultImporter
        val wrongResult = KdbxVaultImporter.import(
            kdbxBytes = kdbxBytes,
            passwordChars = "WrongPass99!".toCharArray()
        )
        assertTrue(wrongResult.isFailure)

        // Correct password must round-trip losslessly via KdbxVaultImporter
        val importedBundle = KdbxVaultImporter.import(
            kdbxBytes = kdbxBytes,
            passwordChars = "MyKdbxSecret99!".toCharArray()
        ).getOrThrow()

        assertTrue(importedBundle.isEncryptedSource)
        assertEquals(5, importedBundle.entries.size)

        val byTitle = importedBundle.entries.associateBy { it.title }
        val github = byTitle.getValue("GitHub")
        assertEquals("Work / Dev", github.categoryName)
        assertEquals("octocat", github.username)
        assertEquals(" s3cret=Pass! ", github.password)
        assertEquals("https://github.com", github.url)
        assertEquals("Primary account\nLine 2", github.notes)
        assertEquals("JBSWY3DPEHPK3PXP", github.totpSecret)

        val rootEntry = byTitle.getValue("Root Entry")
        assertNull(rootEntry.categoryName)
        assertEquals("rootuser", rootEntry.username)
        assertEquals("RootPassword42", rootEntry.password)

        val cloudToken = byTitle.getValue("Cloud Token")
        assertEquals("API Keys", cloudToken.categoryName)
        assertEquals("tok_live_999", cloudToken.password)

        val stripeKey = byTitle.getValue("Stripe Key")
        assertEquals("API Keys / Billing", stripeKey.categoryName)
        assertEquals("sk_live_abc", stripeKey.password)

        val reExportedKey = byTitle.getValue("Re-Exported Key")
        assertEquals("API Keys / Production", reExportedKey.categoryName)
        assertEquals("sk_reexport_777", reExportedKey.password)
    }
}

