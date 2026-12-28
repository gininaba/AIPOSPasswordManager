package com.aipos.aipospm

import androidx.sqlite.db.SupportSQLiteDatabase
import com.aipos.aipospm.data.AppDatabase
import com.aipos.aipospm.data.AppIconPreset
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.DefaultLandingTab
import com.aipos.aipospm.data.EntryFieldCodec
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.ui.components.formatUtcMillisToIsoDate
import com.aipos.aipospm.ui.components.parseIsoDateToUtcMillis
import com.aipos.aipospm.ui.viewmodels.AppSettingsBackup
import com.google.gson.Gson
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests for v1.9.0-beta.1 data models, Room v8 -> v9 migration SQL,
 * EntryFieldCodec normalization/caps, UTC DatePicker formatting, launcher icon presets (#41/#43),
 * and Default Landing Tab preferences (#16).
 */
class CustomFieldsAndMultiUrlTest {

    @Test
    fun customFieldsCodec_roundTripsAllTypesAndPreservesWhitespaceInValues() {
        val original = listOf(
            VaultCustomField("  Support PIN  ", " 0492 ", CustomFieldType.HIDDEN),
            VaultCustomField("Renewal Date", "2027-08-15", CustomFieldType.DATE),
            VaultCustomField("Recovery Phone", "+1 555-0199", CustomFieldType.PHONE),
            VaultCustomField("Organization", "Acme Corp", CustomFieldType.TEXT),
            VaultCustomField("   ", "   ", CustomFieldType.TEXT) // Blank row must be dropped
        )

        val encoded = EntryFieldCodec.encodeCustomFields(original)
        assertTrue(encoded.isNotBlank())

        val decoded = EntryFieldCodec.decodeCustomFields(encoded)
        assertEquals(4, decoded.size)
        assertEquals("Support PIN", decoded[0].label)
        assertEquals(" 0492 ", decoded[0].value) // Leading/trailing whitespace preserved verbatim
        assertEquals(CustomFieldType.HIDDEN, decoded[0].type)
        assertEquals(CustomFieldType.DATE, decoded[1].type)
        assertEquals(CustomFieldType.PHONE, decoded[2].type)
        assertEquals(CustomFieldType.TEXT, decoded[3].type)
    }

    @Test
    fun customFieldsCodec_emptyOrMalformedReturnsEmpty() {
        assertEquals("", EntryFieldCodec.encodeCustomFields(emptyList()))
        assertEquals("", EntryFieldCodec.encodeCustomFields(listOf(VaultCustomField("", "   ", CustomFieldType.TEXT))))
        assertTrue(EntryFieldCodec.decodeCustomFields("").isEmpty())
        assertTrue(EntryFieldCodec.decodeCustomFields("not-json").isEmpty())
        assertTrue(EntryFieldCodec.decodeCustomFields("{\"not\":\"array\"}").isEmpty())
    }

    @Test
    fun customFieldsCodec_enforcesFiftyFieldCap() {
        val sixty = (1..60).map { idx ->
            VaultCustomField("Field $idx", "Val $idx", CustomFieldType.TEXT)
        }
        val decoded = EntryFieldCodec.decodeCustomFields(EntryFieldCodec.encodeCustomFields(sixty))
        assertEquals(EntryFieldCodec.MAX_CUSTOM_FIELDS, decoded.size)
        assertEquals("Field 1", decoded.first().label)
        assertEquals("Field 50", decoded.last().label)
    }

    @Test
    fun additionalUrlsCodec_deduplicatesCaseInsensitivelyAndCapsAtTwentyTotal() {
        val extras = listOf(
            "HTTPS://EXAMPLE.COM", // Duplicate of primary
            "  https://auth.example.com  ",
            "https://auth.example.com", // Duplicate extra
            "androidapp://com.example.app",
            ""
        ) + (1..25).map { "https://site$it.example.org" }

        val encoded = EntryFieldCodec.encodeAdditionalUrls("https://example.com", extras)
        val decoded = EntryFieldCodec.decodeAdditionalUrls(encoded)
        assertEquals(EntryFieldCodec.MAX_ADDITIONAL_URLS - 1, decoded.size)
        assertEquals("https://auth.example.com", decoded[0])
        assertEquals("androidapp://com.example.app", decoded[1])

        val entry = PasswordEntry(
            title = "Example",
            username = "",
            email = "alice@example.com",
            encryptedPassword = "enc",
            iv = "iv",
            url = "https://example.com",
            additionalUrlsJson = encoded
        )
        assertEquals(EntryFieldCodec.MAX_ADDITIONAL_URLS, entry.allUrls.size)
        assertEquals("https://example.com", entry.allUrls.first())
        assertEquals("alice@example.com", entry.displayIdentifier)
    }

    @Test
    fun migration8To9_executesExpectedNonNullDefaultAlterStatements() {
        val executedSql = mutableListOf<String>()
        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            null
        } as SupportSQLiteDatabase

        AppDatabase.MIGRATION_8_9.migrate(fakeDb)

        assertEquals(6, executedSql.size)
        assertTrue(executedSql.contains("ALTER TABLE passwords ADD COLUMN email TEXT NOT NULL DEFAULT ''"))
        assertTrue(executedSql.contains("ALTER TABLE passwords ADD COLUMN additionalUrlsJson TEXT NOT NULL DEFAULT ''"))
        assertTrue(executedSql.contains("ALTER TABLE passwords ADD COLUMN encryptedCustomFields TEXT NOT NULL DEFAULT ''"))
        assertTrue(executedSql.contains("ALTER TABLE passwords ADD COLUMN customFieldsIv TEXT NOT NULL DEFAULT ''"))
        assertTrue(executedSql.contains("ALTER TABLE api_keys ADD COLUMN encryptedCustomFields TEXT NOT NULL DEFAULT ''"))
        assertTrue(executedSql.contains("ALTER TABLE api_keys ADD COLUMN customFieldsIv TEXT NOT NULL DEFAULT ''"))
    }

    @Test
    fun datePickerUtcHelpers_roundTripIsoDatesWithoutTimezoneShift() {
        val millis = parseIsoDateToUtcMillis("2028-02-29")
        assertNotNull(millis)
        assertEquals("2028-02-29", formatUtcMillisToIsoDate(millis!!))

        // Partial or non-ISO dates safely return null so picker opens with no crash
        assertNull(parseIsoDateToUtcMillis("12/2028"))
        assertNull(parseIsoDateToUtcMillis("2027-02-30"))
        assertNull(parseIsoDateToUtcMillis(""))
    }

    @Test
    fun appIconPresetsAndDefaultLandingTab_validateEnumsAndSettingsBackupSerialization() {
        assertEquals(8, AppIconPreset.entries.size)
        assertEquals(1, AppIconPreset.entries.count { it.isDefaultAlias })
        assertEquals(AppIconPreset.entries.size, AppIconPreset.entries.map { it.aliasClassName }.toSet().size)
        assertTrue(AppIconPreset.entries.any { it == AppIconPreset.ROSE_PINK })
        assertTrue(AppIconPreset.entries.any { it == AppIconPreset.OBSIDIAN_PINK })
        assertEquals(AppIconPreset.CLASSIC_BLACK, AppIconPreset.fromNameOrDefault("UNKNOWN_PRESET"))

        assertEquals(0, DefaultLandingTab.HOME.tabIndex)
        assertEquals(1, DefaultLandingTab.PASSWORDS.tabIndex)
        assertEquals(2, DefaultLandingTab.API_KEYS.tabIndex)
        assertEquals(DefaultLandingTab.HOME, DefaultLandingTab.fromNameOrDefault(null))
        assertEquals(DefaultLandingTab.PASSWORDS, DefaultLandingTab.fromNameOrDefault("PASSWORDS"))

        val gson = Gson()
        val settings = AppSettingsBackup(
            defaultLandingTab = DefaultLandingTab.PASSWORDS.name,
            appIconPreset = AppIconPreset.ROSE_PINK.name
        )
        val roundTripped = gson.fromJson(gson.toJson(settings), AppSettingsBackup::class.java)
        assertEquals("PASSWORDS", roundTripped.defaultLandingTab)
        assertEquals("ROSE_PINK", roundTripped.appIconPreset)

        // Legacy v8 settings JSON without new fields deserializes cleanly with null defaults
        val legacy = gson.fromJson("""{"themeMode":"DARK","dynamicColorEnabled":true}""", AppSettingsBackup::class.java)
        assertNull(legacy.defaultLandingTab)
        assertNull(legacy.appIconPreset)
        assertFalse(DefaultLandingTab.fromNameOrDefault(legacy.defaultLandingTab) == DefaultLandingTab.PASSWORDS)
    }
}

