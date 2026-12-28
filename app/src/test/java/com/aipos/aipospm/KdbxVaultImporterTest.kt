package com.aipos.aipospm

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
import com.aipos.aipospm.security.KdbxCredentialsRequiredException
import com.aipos.aipospm.security.KdbxHeaderSafetyValidator
import com.aipos.aipospm.security.KdbxVaultImporter
import com.aipos.aipospm.security.VaultImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.UUID

class KdbxVaultImporterTest {

    private fun buildTestKdbxBytes(
        credentials: Credentials,
        useV3: Boolean = false
    ): ByteArray {
        val recycleUuid = UUID.randomUUID()
        val meta = Meta(
            generator = "AIPOS-Test",
            name = "TestDB",
            recycleBinEnabled = true,
            recycleBinUuid = recycleUuid
        )

        val githubEntry = Entry(
            uuid = UUID.randomUUID(),
            fields = EntryFields(
                mapOf(
                    BasicField.Title() to EntryValue.Plain("GitHub"),
                    BasicField.UserName() to EntryValue.Plain("octocat"),
                    BasicField.Password() to EntryValue.Encrypted(EncryptedValue.fromString(" s3cret! ")),
                    BasicField.Url() to EntryValue.Plain("https://github.com"),
                    BasicField.Notes() to EntryValue.Plain("Primary account"),
                    "otp" to EntryValue.Plain("otpauth://totp/GitHub:octocat?secret=JBSWY3DPEHPK3PXP&issuer=GitHub"),
                    "Recovery Hint" to EntryValue.Plain("Blue notebook")
                )
            )
        )

        val bankEntry = Entry(
            uuid = UUID.randomUUID(),
            fields = EntryFields(
                mapOf(
                    BasicField.Title() to EntryValue.Plain("MyBank"),
                    BasicField.UserName() to EntryValue.Plain("alice"),
                    BasicField.Password() to EntryValue.Encrypted(EncryptedValue.fromString("BankPass99")),
                    BasicField.Url() to EntryValue.Plain("https://mybank.example"),
                    "TimeOtp-Secret-Base32" to EntryValue.Plain("MZXW6YTBOI")
                )
            )
        )

        val deletedEntry = Entry(
            uuid = UUID.randomUUID(),
            fields = EntryFields(
                mapOf(
                    BasicField.Title() to EntryValue.Plain("Deleted Old Entry"),
                    BasicField.Password() to EntryValue.Encrypted(EncryptedValue.fromString("oldpass"))
                )
            )
        )

        val subGroup = Group(
            uuid = UUID.randomUUID(),
            name = "Banking",
            entries = listOf(bankEntry)
        )

        val workGroup = Group(
            uuid = UUID.randomUUID(),
            name = "Work",
            entries = listOf(githubEntry),
            groups = listOf(subGroup)
        )

        val recycleGroup = Group(
            uuid = recycleUuid,
            name = "Recycle Bin",
            entries = listOf(deletedEntry)
        )

        val rootGroup = Group(
            uuid = UUID.randomUUID(),
            name = "Root",
            groups = listOf(workGroup, recycleGroup)
        )

        val db: KeePassDatabase = if (useV3) {
            val base = KeePassDatabase.Ver3x.create("Root", meta, credentials)
            base.copy(
                header = base.header.copy(transformRounds = 100UL),
                content = DatabaseContent(meta = meta, group = rootGroup, deletedObjects = emptyList())
            )
        } else {
            val base = KeePassDatabase.Ver4x.create("Root", meta, credentials)
            val defaultArgon2 = base.header.kdfParameters as KdfParameters.Argon2
            val fastKdf = defaultArgon2.copy(
                variant = KdfParameters.Argon2.Variant.Argon2id,
                parallelism = 1U,
                memory = 64UL * 1024UL, // 64 KiB fast unit-test KDF
                iterations = 1UL
            )
            base.copy(
                header = base.header.copy(kdfParameters = fastKdf),
                content = DatabaseContent(meta = meta, group = rootGroup, deletedObjects = emptyList())
            )
        }

        val out = ByteArrayOutputStream()
        db.encode(out)
        return out.toByteArray()
    }

    @Test
    fun kdbx4_passwordOnly_importsEntriesTotpFoldersAndSkipsRecycleBin() {
        val creds = Credentials.from(EncryptedValue.fromString("MasterKdbxPass123"))
        val kdbxBytes = buildTestKdbxBytes(creds, useV3 = false)

        assertTrue(KdbxHeaderSafetyValidator.isKdbxMagic(kdbxBytes))
        val headerValidation = KdbxHeaderSafetyValidator.validate(kdbxBytes)
        assertTrue(headerValidation.isSuccess)
        assertEquals("Argon2id", headerValidation.getOrThrow().kdfName)

        // VaultImportParser detects KDBX magic even without .kdbx filename
        val parserResult = VaultImportParser.parseBundle(ByteArrayInputStream(kdbxBytes), "renamed_vault.bin")
        assertTrue(parserResult.exceptionOrNull() is KdbxCredentialsRequiredException)

        val pwChars = "MasterKdbxPass123".toCharArray()
        val result = KdbxVaultImporter.import(kdbxBytes, passwordChars = pwChars)
        assertTrue("Expected success, got: ${result.exceptionOrNull()}", result.isSuccess)

        // Caller password buffer must be zeroed in finally
        assertTrue(pwChars.all { it == '\u0000' })

        val bundle = result.getOrThrow()
        assertTrue(bundle.isEncryptedSource)
        assertEquals(2, bundle.entries.size) // Recycle Bin entry excluded

        val github = bundle.entries.first { it.title == "GitHub" }
        assertEquals("octocat", github.username)
        assertEquals(" s3cret! ", github.password) // Preserves whitespace verbatim
        assertEquals("https://github.com", github.url)
        assertEquals("Work", github.categoryName)
        assertEquals("JBSWY3DPEHPK3PXP", github.totpSecret)
        assertEquals("Primary account", github.notes)
        assertEquals(1, github.customFields.size)
        assertEquals("Recovery Hint", github.customFields[0].label)
        assertEquals("Blue notebook", github.customFields[0].value)
        assertEquals(CustomFieldType.TEXT, github.customFields[0].type)

        val bank = bundle.entries.first { it.title == "MyBank" }
        assertEquals("Work / Banking", bank.categoryName)
        assertEquals("MZXW6YTBOI", bank.totpSecret)
    }

    @Test
    fun kdbx4_passwordAndKeyFile_decryptsAndZeroesKeyFileBuffer() {
        val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val creds = Credentials.from(EncryptedValue.fromString("ComboPass!"), rawKey.copyOf())
        val kdbxBytes = buildTestKdbxBytes(creds, useV3 = false)

        val pwChars = "ComboPass!".toCharArray()
        val keyCopy = rawKey.copyOf()
        val result = KdbxVaultImporter.import(kdbxBytes, passwordChars = pwChars, keyFileBytes = keyCopy)
        assertTrue("Expected success, got: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(2, result.getOrThrow().entries.size)
        assertTrue(pwChars.all { it == '\u0000' })
        assertTrue(keyCopy.all { it == 0.toByte() })
    }

    @Test
    fun kdbx4_passwordAndXmlV2KeyxFile_decryptsCleanly() {
        val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val keyxXmlBytes = Credentials.createKeyfile(rawKey).toByteArray(Charsets.UTF_8)
        val creds = Credentials.from(EncryptedValue.fromString("ComboPass123"), keyxXmlBytes.copyOf())
        val kdbxBytes = buildTestKdbxBytes(creds, useV3 = false)

        // Verify our XXE-free XML v2.0 parser extracts the exact 32-byte raw key
        val parsed32 = KdbxVaultImporter.parseKeePassKeyFileTo32Bytes(keyxXmlBytes)
        assertTrue(rawKey.contentEquals(parsed32))

        val result = KdbxVaultImporter.import(
            kdbxBytes = kdbxBytes,
            passwordChars = "ComboPass123".toCharArray(),
            keyFileBytes = keyxXmlBytes.copyOf()
        )
        assertTrue("Expected XML .keyx unlock success, got: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(2, result.getOrThrow().entries.size)
    }

    @Test
    fun keyFileParser_supportsXmlV1AndHexAndRejectsDtd() {
        val rawKey = ByteArray(32) { (it + 1).toByte() }
        val b64 = java.util.Base64.getEncoder().encodeToString(rawKey)
        val xmlV1 = """<?xml version="1.0" encoding="utf-8"?><KeyFile><Meta><Version>1.00</Version></Meta><Key><Data>$b64</Data></Key></KeyFile>"""
        assertTrue(rawKey.contentEquals(KdbxVaultImporter.parseKeePassKeyFileTo32Bytes(xmlV1.toByteArray())))

        val hex64 = rawKey.joinToString("") { "%02x".format(it) }
        assertTrue(rawKey.contentEquals(KdbxVaultImporter.parseKeePassKeyFileTo32Bytes(hex64.toByteArray())))

        val xxeXml = """<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><KeyFile><Meta><Version>1.00</Version></Meta><Key><Data>&xxe;</Data></Key></KeyFile>"""
        val failed = runCatching { KdbxVaultImporter.parseKeePassKeyFileTo32Bytes(xxeXml.toByteArray()) }.isFailure
        assertTrue(failed)
    }

    @Test
    fun kdbx3_passwordOnly_importsCleanly() {
        val creds = Credentials.from(EncryptedValue.fromString("LegacyV3Pass"))
        val kdbxBytes = buildTestKdbxBytes(creds, useV3 = true)

        val headerValidation = KdbxHeaderSafetyValidator.validate(kdbxBytes)
        assertTrue(headerValidation.isSuccess)
        assertEquals(3, headerValidation.getOrThrow().majorVersion)
        assertEquals("AES-KDF", headerValidation.getOrThrow().kdfName)

        val result = KdbxVaultImporter.import(kdbxBytes, passwordChars = "LegacyV3Pass".toCharArray())
        assertTrue("Expected success, got: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(2, result.getOrThrow().entries.size)
    }

    @Test
    fun kdbx4_wrongPassword_returnsClearError() {
        val creds = Credentials.from(EncryptedValue.fromString("CorrectPass"))
        val kdbxBytes = buildTestKdbxBytes(creds, useV3 = false)

        val result = KdbxVaultImporter.import(kdbxBytes, passwordChars = "WrongPass".toCharArray())
        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(msg.contains("decrypt", ignoreCase = true) || msg.contains("password", ignoreCase = true))
    }

    @Test
    fun headerValidator_rejectsExcessiveArgon2MemoryBeforeDecryption() {
        // Craft a minimal KDBX 4.x header requesting 512 MiB Argon2id memory (> 256 MiB cap)
        val variantDict = ByteArrayOutputStream().apply {
            // VariantDictionary version 0x0100 (LE)
            write(byteArrayOf(0x00, 0x01))
            // $UUID = Argon2id
            writeVariantEntry(
                type = 0x42,
                key = "\$UUID",
                value = byteArrayOf(
                    0x9E.toByte(), 0x29.toByte(), 0x8B.toByte(), 0x19.toByte(),
                    0x56.toByte(), 0xDB.toByte(), 0x47.toByte(), 0x73.toByte(),
                    0xB2.toByte(), 0x3D.toByte(), 0xFC.toByte(), 0x3E.toByte(),
                    0xC6.toByte(), 0xF0.toByte(), 0xA1.toByte(), 0xE6.toByte()
                )
            )
            // M = 512 MiB
            writeVariantEntry(type = 0x05, key = "M", value = leLong(512L * 1024L * 1024L))
            // I = 2
            writeVariantEntry(type = 0x05, key = "I", value = leLong(2L))
            // P = 2
            writeVariantEntry(type = 0x04, key = "P", value = leInt(2))
            write(0x00) // End of VariantDictionary
        }.toByteArray()

        val headerBytes = ByteArrayOutputStream().apply {
            write(leInt(0x9AA2D903.toInt()))
            write(leInt(0xB54BFB67.toInt()))
            write(byteArrayOf(0x01, 0x00)) // minor 1
            write(byteArrayOf(0x04, 0x00)) // major 4
            write(11) // KdfParameters field
            write(leInt(variantDict.size))
            write(variantDict)
            write(0) // EndOfHeader
            write(leInt(4))
            write(byteArrayOf(0x0D, 0x0A, 0x0D, 0x0A))
        }.toByteArray()

        val validation = KdbxHeaderSafetyValidator.validate(headerBytes)
        assertTrue(validation.isFailure)
        val msg = validation.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected memory cap error, got: $msg", msg.contains("memory", ignoreCase = true))
    }

    @Test
    fun headerValidator_rejectsUnsignedOverflowArgon2Memory() {
        val variantDict = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x01))
            writeVariantEntry(
                type = 0x42,
                key = "\$UUID",
                value = byteArrayOf(
                    0x9E.toByte(), 0x29.toByte(), 0x8B.toByte(), 0x19.toByte(),
                    0x56.toByte(), 0xDB.toByte(), 0x47.toByte(), 0x73.toByte(),
                    0xB2.toByte(), 0x3D.toByte(), 0xFC.toByte(), 0x3E.toByte(),
                    0xC6.toByte(), 0xF0.toByte(), 0xA1.toByte(), 0xE6.toByte()
                )
            )
            writeVariantEntry(type = 0x05, key = "M", value = leLong(-1L)) // 0xFFFFFFFFFFFFFFFFUL
            writeVariantEntry(type = 0x05, key = "I", value = leLong(2L))
            writeVariantEntry(type = 0x04, key = "P", value = leInt(2))
            write(0x00)
        }.toByteArray()

        val headerBytes = ByteArrayOutputStream().apply {
            write(leInt(0x9AA2D903.toInt()))
            write(leInt(0xB54BFB67.toInt()))
            write(byteArrayOf(0x01, 0x00))
            write(byteArrayOf(0x04, 0x00))
            write(11)
            write(leInt(variantDict.size))
            write(variantDict)
            write(0)
            write(leInt(4))
            write(byteArrayOf(0x0D, 0x0A, 0x0D, 0x0A))
        }.toByteArray()

        val validation = KdbxHeaderSafetyValidator.validate(headerBytes)
        assertTrue(validation.isFailure)
        val msg = validation.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected invalid unsigned memory message, got: $msg", msg.contains("invalid", ignoreCase = true))
    }

    private fun ByteArrayOutputStream.writeVariantEntry(type: Int, key: String, value: ByteArray) {
        val keyBytes = key.toByteArray(Charsets.UTF_8)
        write(type)
        write(leInt(keyBytes.size))
        write(keyBytes)
        write(leInt(value.size))
        write(value)
    }

    private fun leInt(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

    private fun leLong(v: Long): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()
}
