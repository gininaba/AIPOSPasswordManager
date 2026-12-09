package com.aipos.aipospm

import com.aipos.aipospm.passkey.WebAuthnCrypto
import com.aipos.aipospm.security.BitwardenJsonMapper
import com.aipos.aipospm.security.CsvImportMapper
import com.aipos.aipospm.security.CsvParser
import com.aipos.aipospm.security.EncryptedVaultException
import com.aipos.aipospm.security.VaultImportFormat
import com.aipos.aipospm.security.VaultImportParser
import com.aipos.aipospm.security.stripBom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/**
 * Verification tests covering all milestones in nextplan.md:
 * - Bitwarden unencrypted JSON import (folders, logins, URIs, TOTP, multi-line notes, favorites)
 * - Encrypted Bitwarden JSON rejection
 * - UTF-8 BOM stripping utility (short streams, CSV, JSON)
 * - Resilient & localized CSV header normalization
 * - Explicit empty / corrupt file feedback
 */
class VaultImportTest {

    // ── 1. Bitwarden Unencrypted JSON Import ─────────────────────────

    @Test
    fun testBitwardenUnencryptedJsonImport() {
        val json = """
            {
              "encrypted": false,
              "folders": [
                { "id": "folder-1", "name": "Developer" },
                { "id": "folder-2", "name": "Banking" }
              ],
              "items": [
                {
                  "id": "item-1",
                  "folderId": "folder-1",
                  "type": 1,
                  "name": "GitHub",
                  "notes": "Line 1\nLine 2 with recovery hint",
                  "favorite": true,
                  "login": {
                    "uris": [
                      { "uri": "https://github.com/login" },
                      { "uri": "https://api.github.com" }
                    ],
                    "username": "octocat",
                    "password": "  P@ss\"word,123  ",
                    "totp": "otpauth://totp/GitHub:octocat?secret=JBSW43DPEHPK3PXP&issuer=GitHub"
                  }
                },
                {
                  "id": "item-2",
                  "folderId": null,
                  "type": 1,
                  "name": "Simple Account",
                  "notes": null,
                  "favorite": false,
                  "login": {
                    "uris": [],
                    "username": "alice@example.com",
                    "password": "my-password",
                    "totp": "GEZD GN BV"
                  }
                },
                {
                  "id": "item-3",
                  "folderId": "folder-2",
                  "type": 2,
                  "name": "Recovery Backup Codes",
                  "notes": "CODE-1111\nCODE-2222",
                  "favorite": false
                },
                {
                  "id": "item-4",
                  "type": 3,
                  "name": "Credit Card Should Be Skipped"
                }
              ]
            }
        """.trimIndent()

        val result = BitwardenJsonMapper.parse(json)
        assertTrue(result.isSuccess)
        val entries = result.getOrThrow()
        assertEquals(3, entries.size)

        val github = entries[0]
        assertEquals("GitHub", github.title)
        assertEquals("octocat", github.username)
        assertEquals("  P@ss\"word,123  ", github.password)
        assertEquals("https://github.com/login", github.url)
        assertEquals("Line 1\nLine 2 with recovery hint", github.notes)
        assertEquals("Developer", github.categoryName)
        assertTrue(github.isFavorite)
        assertEquals("JBSW43DPEHPK3PXP", github.totpSecret)

        val simple = entries[1]
        assertEquals("Simple Account", simple.title)
        assertEquals("alice@example.com", simple.username)
        assertEquals("my-password", simple.password)
        assertEquals("", simple.url)
        assertEquals("", simple.notes)
        assertNull(simple.categoryName)
        assertFalse(simple.isFavorite)
        assertEquals("GEZDGNBV", simple.totpSecret)

        val secureNote = entries[2]
        assertEquals("Recovery Backup Codes", secureNote.title)
        assertEquals("", secureNote.username)
        assertEquals("", secureNote.password)
        assertEquals("CODE-1111\nCODE-2222", secureNote.notes)
        assertEquals("Banking", secureNote.categoryName)
        assertFalse(secureNote.isFavorite)
        assertNull(secureNote.totpSecret)
    }

    // ── 2. Encrypted Bitwarden JSON Rejection ────────────────────────

    @Test
    fun testBitwardenEncryptedJsonRejectedGracefully() {
        val encryptedJson = """
            {
              "encrypted": true,
              "encKeyValidation_DO_NOT_EDIT": "2.abc|def",
              "folders": [],
              "items": []
            }
        """.trimIndent()

        val result = BitwardenJsonMapper.parse(encryptedJson)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(
            "Expected EncryptedVaultException but got $error",
            error is EncryptedVaultException
        )
        assertTrue(error!!.message!!.contains("unencrypted", ignoreCase = true))

        // Also verify through unified VaultImportParser
        val stream = ByteArrayInputStream(encryptedJson.toByteArray(Charsets.UTF_8))
        val parserResult = VaultImportParser.parse(stream, "bitwarden_export.json")
        assertTrue(parserResult.isFailure)
        assertTrue(parserResult.exceptionOrNull() is EncryptedVaultException)
    }

    // ── 3. UTF-8 BOM Stripping Utility ───────────────────────────────

    @Test
    fun testStripBomStreamUtility() {
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val csvBody = "folder,name,login_username,login_password\nWork,Jira,dev,secret123".toByteArray(Charsets.UTF_8)

        // Stream WITH UTF-8 BOM
        val withBom = ByteArrayInputStream(bomBytes + csvBody)
        val parsedFromBom = VaultImportParser.parse(withBom, "bitwarden_export.csv")
        assertTrue(parsedFromBom.isSuccess)
        val entries = parsedFromBom.getOrThrow()
        assertEquals(1, entries.size)
        assertEquals("Jira", entries[0].title)
        assertEquals("Work", entries[0].categoryName)

        // Stream WITHOUT BOM and shorter than 3 bytes
        val shortStream = ByteArrayInputStream("hi".toByteArray(Charsets.UTF_8))
        assertEquals("hi", shortStream.stripBom().readText())

        // Empty stream
        val emptyStream = ByteArrayInputStream(ByteArray(0))
        assertEquals("", emptyStream.stripBom().readText())

        // Bitwarden JSON prefixed with UTF-8 BOM
        val jsonBody = """{"encrypted":false,"items":[{"type":1,"name":"BOM Site","login":{"username":"u","password":"p"}}]}"""
            .toByteArray(Charsets.UTF_8)
        val jsonWithBom = ByteArrayInputStream(bomBytes + jsonBody)
        val jsonResult = VaultImportParser.parse(jsonWithBom)
        assertTrue(jsonResult.isSuccess)
        assertEquals(1, jsonResult.getOrThrow().size)
        assertEquals("BOM Site", jsonResult.getOrThrow()[0].title)
    }

    // ── 4. Localized & Aliased CSV Headers ───────────────────────────

    @Test
    fun testAliasedAndLocalizedCsvHeaders() {
        // Alternate English aliases from nextplan.md
        val aliasedCsv = "Service,User,Pass,Link,2FA,Comment,Category\n" +
            "Linear,dev@team.io,pw123,https://linear.app,JBSW43DPEHPK3PXP,Sprint tracker,Work"
        val aliasedRows = CsvParser.parse(ByteArrayInputStream(aliasedCsv.toByteArray(Charsets.UTF_8)))
        val aliasedEntries = CsvImportMapper.map(aliasedRows)
        assertEquals(1, aliasedEntries.size)
        assertEquals("Linear", aliasedEntries[0].title)
        assertEquals("dev@team.io", aliasedEntries[0].username)
        assertEquals("pw123", aliasedEntries[0].password)
        assertEquals("https://linear.app", aliasedEntries[0].url)
        assertEquals("JBSW43DPEHPK3PXP", aliasedEntries[0].totpSecret)
        assertEquals("Sprint tracker", aliasedEntries[0].notes)
        assertEquals("Work", aliasedEntries[0].categoryName)

        // Russian localized headers (e.g. localized Bitwarden / KeePass CSV)
        val russianCsv = "Папка,Название,Логин,Пароль,Сайт,Заметки\n" +
            "Почта,Яндекс,ivan@yandex.ru,parol123,https://mail.yandex.ru,Основной ящик"
        val ruRows = CsvParser.parse(ByteArrayInputStream(russianCsv.toByteArray(Charsets.UTF_8)))
        val ruEntries = CsvImportMapper.map(ruRows)
        assertEquals(1, ruEntries.size)
        assertEquals("Яндекс", ruEntries[0].title)
        assertEquals("ivan@yandex.ru", ruEntries[0].username)
        assertEquals("parol123", ruEntries[0].password)
        assertEquals("Почта", ruEntries[0].categoryName)

        // German localized headers
        val germanCsv = "Ordner,Titel,Benutzername,Passwort,Webseite,Notizen\n" +
            "Arbeit,GitLab,hans,geheim,https://gitlab.com,Team"
        val deRows = CsvParser.parse(ByteArrayInputStream(germanCsv.toByteArray(Charsets.UTF_8)))
        val deEntries = CsvImportMapper.map(deRows)
        assertEquals(1, deEntries.size)
        assertEquals("GitLab", deEntries[0].title)
        assertEquals("hans", deEntries[0].username)
        assertEquals("geheim", deEntries[0].password)
        assertEquals("Arbeit", deEntries[0].categoryName)
    }

    // ── 5. Empty / Corrupt File Feedback & Format Detection ──────────

    @Test
    fun testEmptyAndCorruptFilesReturnExplicitFeedback() {
        // Empty file
        val emptyResult = VaultImportParser.parse(ByteArrayInputStream(ByteArray(0)))
        assertTrue(emptyResult.isFailure)

        // Whitespace-only file
        val blankResult = VaultImportParser.parse(ByteArrayInputStream("   \n\t  ".toByteArray()))
        assertTrue(blankResult.isFailure)

        // Malformed JSON
        val badJson = VaultImportParser.parse(ByteArrayInputStream("{ not valid json".toByteArray()))
        assertTrue(badJson.isFailure)

        // Unrelated JSON object (not a Bitwarden vault)
        val unrelatedJson = VaultImportParser.parse(ByteArrayInputStream("""{"hello":"world"}""".toByteArray()))
        assertTrue(unrelatedJson.isFailure)

        // CSV with unrecognized headers returns empty list (triggers Empty feedback dialog in ViewModel)
        val unknownCsv = VaultImportParser.parse(ByteArrayInputStream("foo,bar\n1,2".toByteArray()))
        assertTrue(unknownCsv.isSuccess)
        assertTrue(unknownCsv.getOrThrow().isEmpty())

        // Format detection works even with no file extension (SAF opaque URI)
        assertEquals(VaultImportFormat.BITWARDEN_JSON, VaultImportParser.detectFormat("  \n {\"items\":[]}", null))
        assertEquals(VaultImportFormat.CSV, VaultImportParser.detectFormat("name,password\na,b", null))
        assertEquals(VaultImportFormat.BITWARDEN_JSON, VaultImportParser.detectFormat("invalid", "export.json"))
    }

    // ── 6. Bitwarden JSON fido2Credentials Passkey Import (#22) ──────

    @Test
    fun testBitwardenJsonImportsFido2PasskeysAndSignsAssertions() {
        val kp1 = WebAuthnCrypto.generatePasskeyKeyPair()
        val kp2 = WebAuthnCrypto.generatePasskeyKeyPair()

        // Test UUID credentialId -> 16 raw bytes -> Base64Url (Bitwarden guidToRawFormat)
        val uuidCredId = "a2e10494-af23-400c-8146-23234e1830ed"
        val expectedUuidBytes = byteArrayOf(
            0xa2.toByte(), 0xe1.toByte(), 0x04, 0x94.toByte(),
            0xaf.toByte(), 0x23, 0x40, 0x0c,
            0x81.toByte(), 0x46, 0x23, 0x23,
            0x4e, 0x18, 0x30, 0xed.toByte()
        )
        val expectedUuidB64Url = WebAuthnCrypto.base64UrlEncode(expectedUuidBytes)

        // Test "b64." prefixed credentialId (standard Base64 with padding)
        val b64PrefixedCredId = "b64.AQIDBAUGBwg="
        val expectedB64CredId = WebAuthnCrypto.base64UrlEncode(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))

        // Standard Base64 userHandle with + and / and padding
        val rawUserHandleBytes = byteArrayOf(0xFB.toByte(), 0xFF.toByte(), 0x3E, 0x10)
        val expectedUserHandleB64Url = WebAuthnCrypto.base64UrlEncode(rawUserHandleBytes)

        val json = """
            {
              "encrypted": false,
              "folders": [],
              "items": [
                {
                  "id": "item-github",
                  "type": 1,
                  "name": "GitHub",
                  "login": {
                    "uris": [{ "uri": "https://github.com/login" }],
                    "username": "noah",
                    "password": "github-password-123",
                    "fido2Credentials": [
                      {
                        "credentialId": "$uuidCredId",
                        "keyType": "public-key",
                        "keyAlgorithm": "ECDSA",
                        "keyCurve": "P-256",
                        "keyValue": "${kp1.pkcs8PrivateKeyBase64}",
                        "rpId": "github.com",
                        "userHandle": "+/8+EA==",
                        "userName": "noah@example.com",
                        "counter": "7",
                        "rpName": "GitHub",
                        "userDisplayName": "Noah Friedman",
                        "discoverable": "true",
                        "creationDate": "2025-08-04T03:04:34.418Z"
                      }
                    ]
                  }
                },
                {
                  "id": "item-passkey-only",
                  "type": 1,
                  "name": "Passkeys.io",
                  "login": {
                    "uris": [{ "uri": "https://passkeys.io" }],
                    "username": null,
                    "password": null,
                    "fido2Credentials": [
                      {
                        "credentialId": "$b64PrefixedCredId",
                        "keyType": "public-key",
                        "keyAlgorithm": "ECDSA",
                        "keyCurve": "P-256",
                        "keyValue": "${kp2.pkcs8PrivateKeyBase64}",
                        "rpId": "passkeys.io",
                        "userHandle": "$expectedUserHandleB64Url",
                        "userName": "passkey-user",
                        "counter": 0,
                        "rpName": "Passkeys Demo",
                        "userDisplayName": "Demo User",
                        "discoverable": "true",
                        "creationDate": "2025-09-01T12:00:00Z"
                      },
                      {
                        "credentialId": "bad-rsa-cred",
                        "keyType": "public-key",
                        "keyAlgorithm": "RSASSA-PKCS1-v1_5",
                        "keyCurve": "P-384",
                        "keyValue": "not-a-valid-key",
                        "rpId": "skip.example.com"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = VaultImportParser.parseBundle(
            ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)),
            "bitwarden_export.json"
        )
        assertTrue(result.isSuccess)
        val bundle = result.getOrThrow()

        // GitHub has both password + passkey; Passkeys.io is passkey-only so it shouldn't clutter Passwords list
        assertEquals(1, bundle.entries.size)
        assertEquals("GitHub", bundle.entries[0].title)

        // Both valid P-256 passkeys imported; invalid P-384/corrupt record skipped cleanly
        assertEquals(2, bundle.passkeys.size)

        val pk1 = bundle.passkeys[0]
        assertEquals(expectedUuidB64Url, pk1.credentialId)
        assertEquals("github.com", pk1.rpId)
        assertEquals("GitHub", pk1.rpName)
        assertEquals(expectedUserHandleB64Url, pk1.userHandle)
        assertEquals("noah@example.com", pk1.userName)
        assertEquals("Noah Friedman", pk1.userDisplayName)
        assertEquals(7L, pk1.signCount)
        assertTrue(pk1.createdAt > 1_700_000_000_000L)

        val pk2 = bundle.passkeys[1]
        assertEquals(expectedB64CredId, pk2.credentialId)
        assertEquals("passkeys.io", pk2.rpId)
        assertEquals("Passkeys Demo", pk2.rpName)
        assertEquals("passkey-user", pk2.userName)
        assertEquals(0L, pk2.signCount)

        // Verify the imported private key can actually sign a valid WebAuthn assertion
        val assertionJson = WebAuthnCrypto.createAssertionResponseJson(
            credentialIdBase64Url = pk1.credentialId,
            userHandleBase64Url = pk1.userHandle,
            pkcs8PrivateKeyBase64 = pk1.pkcs8PrivateKeyBase64Url,
            rpId = pk1.rpId,
            signCount = pk1.signCount + 1,
            challengeBase64Url = "Y2hhbGxlbmdl",
            origin = "https://github.com"
        )
        assertTrue(assertionJson.contains("\"id\":\"$expectedUuidB64Url\""))
        assertTrue(assertionJson.contains("\"signature\":"))

        // P-384 EC key must be rejected even if keyCurve metadata is omitted in JSON
        val p384Gen = java.security.KeyPairGenerator.getInstance("EC").apply {
            initialize(java.security.spec.ECGenParameterSpec("secp384r1"))
        }
        val p384Pkcs8 = WebAuthnCrypto.base64UrlEncode(p384Gen.generateKeyPair().private.encoded)
        assertNull(WebAuthnCrypto.normalizeImportedEcPrivateKey(p384Pkcs8))
    }
}

