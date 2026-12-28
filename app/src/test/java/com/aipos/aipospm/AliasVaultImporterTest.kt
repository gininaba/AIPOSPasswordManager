package com.aipos.aipospm

import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.passkey.WebAuthnCrypto
import com.aipos.aipospm.security.AliasVaultImporter
import com.aipos.aipospm.security.EncryptedVaultException
import com.aipos.aipospm.security.VaultImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AliasVaultImporterTest {

    private fun generateTestEcP256JwkAndPkcs8(): Pair<String, String> {
        val kpg = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }
        val kp = kpg.generateKeyPair()
        val priv = kp.private as ECPrivateKey
        val pub = kp.public as ECPublicKey

        fun toFixed32(bi: java.math.BigInteger): ByteArray {
            val raw = bi.toByteArray()
            return when {
                raw.size == 32 -> raw
                raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
                else -> ByteArray(32 - raw.size) + raw
            }
        }

        val d = WebAuthnCrypto.base64UrlEncode(toFixed32(priv.s))
        val x = WebAuthnCrypto.base64UrlEncode(toFixed32(pub.w.affineX))
        val y = WebAuthnCrypto.base64UrlEncode(toFixed32(pub.w.affineY))
        val jwk = """{"kty":"EC","crv":"P-256","x":"$x","y":"$y","d":"$d"}"""
        val pkcs8B64 = WebAuthnCrypto.base64UrlEncode(priv.encoded)
        return jwk to pkcs8B64
    }

    private fun buildZipWithManifest(manifestJson: String): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    @Test
    fun avuxZip_importsCredentialsTotpFoldersAndEcP256Passkeys() {
        val (jwk1, _) = generateTestEcP256JwkAndPkcs8()
        val (jwk2, _) = generateTestEcP256JwkAndPkcs8()
        val escapedJwk1 = jwk1.replace("\"", "\\\"")
        val escapedJwk2 = jwk2.replace("\"", "\\\"")
        val rsaJwk = """{"kty":"RSA","n":"abc","e":"AQAB","d":"xyz"}""".replace("\"", "\\\"")

        val manifest = """
            {
              "version": "1.0.0",
              "folders": [
                {"id": "f-root", "name": "Personal", "parentFolderId": null},
                {"id": "f-sub", "name": "Cloud", "parentFolderId": "f-root"}
              ],
              "fieldDefinitions": [
                {"id": "def-pin", "fieldType": "text", "label": "Support PIN", "isHidden": true}
              ],
              "items": [
                {
                  "id": "item-1",
                  "name": "Example Cloud",
                  "itemType": "login",
                  "createdAt": "2026-06-01T12:00:00Z",
                  "folderId": "f-sub",
                  "fieldValues": [
                    {"fieldKey": "login.username", "fieldDefinitionId": null, "value": "alice"},
                    {"fieldKey": "login.email", "fieldDefinitionId": null, "value": "alice@alias.example"},
                    {"fieldKey": "login.password", "fieldDefinitionId": null, "value": "Str0ngPass!"},
                    {"fieldKey": "login.url", "fieldDefinitionId": null, "value": "https://cloud.example.com"},
                    {"fieldKey": "notes.content", "fieldDefinitionId": null, "value": "Main cloud account"},
                    {"fieldKey": null, "fieldDefinitionId": "def-pin", "value": "4829"}
                  ],
                  "totpCodes": [
                    {"name": "Primary", "secretKey": "JBSWY3DPEHPK3PXP"}
                  ],
                  "passkeys": [
                    {
                      "id": "a11a5faa-9f32-4b8c-8c5d-2f7d13e8c942",
                      "credentialId": null,
                      "rpId": "example.com",
                      "userHandle": "AQID",
                      "publicKey": "{}",
                      "privateKey": "$escapedJwk1",
                      "displayName": "Alice"
                    },
                    {
                      "id": "item-pk-explicit",
                      "credentialId": "EjRWeBI0QSOBIxI0VniavA",
                      "rpId": "cloud.example.com",
                      "userHandle": "BAUG",
                      "publicKey": "{}",
                      "privateKey": "$escapedJwk2",
                      "displayName": "Alice Cloud"
                    },
                    {
                      "id": "item-pk-rsa",
                      "credentialId": "cnNhLWNyZWQ",
                      "rpId": "legacy.example.com",
                      "userHandle": null,
                      "publicKey": "{}",
                      "privateKey": "$rsaJwk",
                      "displayName": "Legacy RSA"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val avuxBytes = buildZipWithManifest(manifest)
        val result = VaultImportParser.parseBundle(ByteArrayInputStream(avuxBytes), "backup.avux")
        assertTrue("Expected success, got: ${result.exceptionOrNull()}", result.isSuccess)

        val bundle = result.getOrThrow()
        assertFalse(bundle.isEncryptedSource)
        assertEquals(1, bundle.entries.size)
        assertEquals(2, bundle.passkeys.size)
        assertEquals(1, bundle.skippedPasskeys) // RSA passkey skipped cleanly

        val entry = bundle.entries[0]
        assertEquals("Example Cloud", entry.title)
        assertEquals("alice", entry.username)
        assertEquals("alice@alias.example", entry.email)
        assertEquals("Str0ngPass!", entry.password)
        assertEquals("Personal / Cloud", entry.categoryName)
        assertEquals("JBSWY3DPEHPK3PXP", entry.totpSecret)
        assertEquals("Main cloud account", entry.notes)
        val supportPin = entry.customFields.firstOrNull { it.label == "Support PIN" }
        assertNotNull(supportPin)
        assertEquals("4829", supportPin?.value)
        assertEquals(CustomFieldType.HIDDEN, supportPin?.type)

        // Verify GUID-derived credentialId matches big-endian 16 bytes
        val expectedGuidBytes = AliasVaultImporter.guidToBytes("a11a5faa-9f32-4b8c-8c5d-2f7d13e8c942")
        assertNotNull(expectedGuidBytes)
        assertEquals(WebAuthnCrypto.base64UrlEncode(expectedGuidBytes!!), bundle.passkeys[0].credentialId)
        assertEquals("example.com", bundle.passkeys[0].rpId)
        assertTrue(bundle.passkeys[0].publicKeyCose.isNotBlank())
        assertTrue(bundle.passkeys[0].pkcs8PrivateKeyBase64Url.isNotBlank())
    }

    @Test
    fun cxfJson_importsBasicAuthTotpNotesCollectionsAndPkcs8Passkey() {
        val (_, pkcs8B64) = generateTestEcP256JwkAndPkcs8()
        val cxfJson = """
            {
              "exporterDisplayName": "AliasVault",
              "exporterRpId": "net.aliasvault.app",
              "version": {"major": 0, "minor": 1},
              "accounts": [
                {
                  "id": "acc1",
                  "collections": [
                    {
                      "id": "c1",
                      "title": "Work",
                      "items": [],
                      "subCollections": [
                        {
                          "id": "c2",
                          "title": "Dev",
                          "items": [{"item": "it1"}]
                        }
                      ]
                    }
                  ],
                  "items": [
                    {
                      "id": "it1",
                      "title": "GitLab",
                      "creationAt": 1767261600,
                      "scope": {"urls": ["https://gitlab.com/users/sign_in"]},
                      "credentials": [
                        {
                          "type": "basic-auth",
                          "username": {"fieldType": "string", "value": "dev@example.com"},
                          "password": {"fieldType": "concealed-string", "value": "GitPass42!"}
                        },
                        {
                          "type": "totp",
                          "secret": "JBSWY3DPEHPK3PXP"
                        },
                        {
                          "type": "passkey",
                          "credentialId": "EjRWeBI0QSOBIxI0VniavA",
                          "rpId": "gitlab.com",
                          "username": "dev@example.com",
                          "userDisplayName": "Dev User",
                          "userHandle": "AQI",
                          "key": "$pkcs8B64"
                        },
                        {
                          "type": "note",
                          "content": {"fieldType": "string", "value": "SSH backup note"}
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = VaultImportParser.parseBundle(
            ByteArrayInputStream(cxfJson.toByteArray(Charsets.UTF_8)),
            "aliasvault-export.json"
        )
        assertTrue("Expected success, got: ${result.exceptionOrNull()}", result.isSuccess)
        val bundle = result.getOrThrow()
        assertEquals(1, bundle.entries.size)
        assertEquals(1, bundle.passkeys.size)
        assertEquals("Work / Dev", bundle.entries[0].categoryName)
        assertEquals("GitLab", bundle.entries[0].title)
        assertEquals("dev@example.com", bundle.entries[0].username)
        assertEquals("GitPass42!", bundle.entries[0].password)
        assertEquals("JBSWY3DPEHPK3PXP", bundle.entries[0].totpSecret)
        assertEquals("gitlab.com", bundle.passkeys[0].rpId)
    }

    @Test
    fun aliasVaultCsv_mapsColumnsAndFallsBackToAliasEmail() {
        val csv = """
            ServiceName,FolderPath,ServiceUrl,Username,CurrentPassword,AliasEmail,TwoFactorSecret,Notes
            Shopping,Retail,https://shop.example.com,,ShopPass!9,shop123@alias.example,JBSWY3DPEHPK3PXP,Member ID 77
        """.trimIndent()

        val result = VaultImportParser.parseBundle(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            "aliasvault_export.csv"
        )
        assertTrue(result.isSuccess)
        val entry = result.getOrThrow().entries.single()
        assertEquals("Shopping", entry.title)
        assertEquals("Retail", entry.categoryName)
        assertEquals("https://shop.example.com", entry.url)
        assertEquals("shop123@alias.example", entry.username)
        assertEquals("ShopPass!9", entry.password)
        assertEquals("JBSWY3DPEHPK3PXP", entry.totpSecret)
        assertEquals("Member ID 77", entry.notes)
    }

    @Test
    fun avexEncryptedFile_returnsActionableEncryptedVaultException() {
        val dummyAvex = byteArrayOf(0x41, 0x56, 0x45, 0x58, 0x01, 0x02)
        val result = VaultImportParser.parseBundle(ByteArrayInputStream(dummyAvex), "vault.avex")
        assertTrue(result.isFailure)
        val err = result.exceptionOrNull()
        assertTrue(err is EncryptedVaultException)
        assertTrue(err?.message.orEmpty().contains(".avux", ignoreCase = true))
    }

    @Test
    fun jwkConversion_rejectsZeroAndOutOfRangeEcScalars() {
        val zeroD = WebAuthnCrypto.base64UrlEncode(ByteArray(32))
        val zeroJwk = """{"kty":"EC","crv":"P-256","d":"$zeroD"}"""
        assertEquals(null, AliasVaultImporter.convertEcP256JwkToPkcs8AndCose(zeroJwk))

        val hugeD = WebAuthnCrypto.base64UrlEncode(ByteArray(32) { 0xFF.toByte() })
        val hugeJwk = """{"kty":"EC","crv":"P-256","d":"$hugeD"}"""
        assertEquals(null, AliasVaultImporter.convertEcP256JwkToPkcs8AndCose(hugeJwk))
    }
}

