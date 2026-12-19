package com.aipos.aipospm

import androidx.test.ext.junit.runners.AndroidJUnit4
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
import com.aipos.aipospm.security.KdbxVaultImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class KdbxAndroidTest {

    @Test
    fun kdbx4_passwordAndXmlV2KeyFile_decryptsOnAndroidArt() {
        val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val keyxBytes = Credentials.createKeyfile(rawKey).toByteArray(Charsets.UTF_8)
        val creds = Credentials.from(EncryptedValue.fromString("ComboPass123"), rawKey.copyOf())

        val meta = Meta(generator = "AIPOS-AndroidTest", name = "TestDB")
        val entry = Entry(
            uuid = UUID.randomUUID(),
            fields = EntryFields(
                mapOf(
                    BasicField.Title() to EntryValue.Plain("Android KeyFile Entry"),
                    BasicField.UserName() to EntryValue.Plain("alice"),
                    BasicField.Password() to EntryValue.Encrypted(EncryptedValue.fromString("Secret#1"))
                )
            )
        )
        val root = Group(uuid = UUID.randomUUID(), name = "Root", entries = listOf(entry))
        val base = KeePassDatabase.Ver4x.create("Root", meta, creds)
        val kdf = (base.header.kdfParameters as KdfParameters.Argon2).copy(
            parallelism = 1U,
            memory = 1024UL * 1024UL,
            iterations = 1UL
        )
        val db = base.copy(
            header = base.header.copy(kdfParameters = kdf),
            content = DatabaseContent(meta = meta, group = root, deletedObjects = emptyList())
        )
        val out = ByteArrayOutputStream()
        db.encode(out)

        val result = KdbxVaultImporter.import(
            kdbxBytes = out.toByteArray(),
            passwordChars = "ComboPass123".toCharArray(),
            keyFileBytes = keyxBytes
        )
        assertTrue("ART KDBX decrypt failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals(1, result.getOrThrow().entries.size)
    }
}
