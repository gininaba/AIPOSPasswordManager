package com.aipos.aipospm

import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.autofill.MatchTrustLevel
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.EmergencyPdfPayloadBuilder
import com.aipos.aipospm.security.PassphraseWordlistLoader
import com.aipos.aipospm.security.PasswordGeneratorEngine
import com.aipos.aipospm.security.PdfApiKeyItem
import com.aipos.aipospm.security.PdfEmergencySheetData
import com.aipos.aipospm.security.PdfExportOptions
import com.aipos.aipospm.security.PdfPasskeySummaryItem
import com.aipos.aipospm.security.PdfPasswordItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyPdfAndTrustGuardTest {

    @Test
    fun autofillTrustGuard_flagsSpoofedNativeAppAsUnverifiedAndAllowsExplicitLink() {
        val paypalWebEntry = PasswordEntry(
            id = 42,
            title = "PayPal",
            username = "alice@example.com",
            encryptedPassword = "enc",
            iv = "iv",
            url = "https://www.paypal.com"
        )
        val androidAppEntry = PasswordEntry(
            id = 43,
            title = "Device PIN",
            username = "PIN",
            encryptedPassword = "enc",
            iv = "iv",
            url = "androidapp://com.android.settings"
        )

        // 1. Browser context with webDomain is VERIFIED
        assertEquals(
            MatchTrustLevel.VERIFIED,
            AutofillMatcher.classifyMatchTrust(paypalWebEntry, webDomain = "paypal.com", packageName = "eu.weblibre.gecko")
        )

        // 2. Exact androidapp://<pkg> URL is VERIFIED
        assertEquals(
            MatchTrustLevel.VERIFIED,
            AutofillMatcher.classifyMatchTrust(androidAppEntry, webDomain = null, packageName = "com.android.settings")
        )

        // 3. Spoofed native app matching by package token alone is UNVERIFIED_APP_HEURISTIC
        val spoofedMatches = AutofillMatcher.findMatchesWithTrust(
            entries = listOf(paypalWebEntry),
            webDomain = null,
            packageName = "com.paypal.promo.fake",
            trustedAppLinks = emptySet()
        )
        assertEquals(1, spoofedMatches.size)
        assertEquals(MatchTrustLevel.UNVERIFIED_APP_HEURISTIC, spoofedMatches[0].trustLevel)

        // 4. Explicit user-approved trust link upgrades the real package to VERIFIED
        val linkKey = VaultPreferencesManager.buildTrustedAppLinkKey(42, "com.paypal.android.p2pmobile")
        assertEquals("42|com.paypal.android.p2pmobile", linkKey)
        assertEquals(42 to "com.paypal.android.p2pmobile", VaultPreferencesManager.parseTrustedAppLinkKey(linkKey!!))

        val trustedMatches = AutofillMatcher.findMatchesWithTrust(
            entries = listOf(paypalWebEntry),
            webDomain = null,
            packageName = "com.paypal.android.p2pmobile",
            trustedAppLinks = setOf(linkKey)
        )
        assertEquals(1, trustedMatches.size)
        assertEquals(MatchTrustLevel.VERIFIED, trustedMatches[0].trustLevel)
    }

    @Test
    fun emergencyPdfPayloadBuilder_respectsSectionAndFieldCheckboxes() {
        val raw = PdfEmergencySheetData(
            generatedAtMillis = 1767261600000L,
            passwords = listOf(
                PdfPasswordItem(
                    title = "GitHub",
                    categoryName = "Dev",
                    username = "octocat",
                    password = "SecretPassword!",
                    url = "https://github.com",
                    notes = "Recovery codes: 111-222",
                    totpSecret = "JBSWY3DPEHPK3PXP"
                )
            ),
            apiKeys = listOf(
                PdfApiKeyItem(
                    title = "OpenAI",
                    service = "",
                    categoryName = "Dev",
                    apiKey = "sk-test-123",
                    notes = "Prod key"
                )
            ),
            passkeys = listOf(
                PdfPasskeySummaryItem(
                    rpId = "github.com",
                    rpName = "GitHub",
                    userName = "octocat",
                    userDisplayName = "Octocat",
                    createdAt = 1767261600000L
                )
            )
        )

        val filtered = EmergencyPdfPayloadBuilder.filterForOptions(
            raw,
            PdfExportOptions(
                includePasswords = true,
                includeApiKeys = false,
                includePasskeySummary = false,
                includeNotes = false,
                includeTotpSecrets = false,
                includeTotpQrCodes = false
            )
        )
        assertEquals(1, filtered.passwords.size)
        assertEquals("", filtered.passwords[0].notes)
        assertNull(filtered.passwords[0].totpSecret)
        assertTrue(filtered.apiKeys.isEmpty())
        assertTrue(filtered.passkeys.isEmpty())

        val otpUri = EmergencyPdfPayloadBuilder.buildTotpUri("GitHub", "octocat", "jbsw y3dp ehpk 3pxp")
        assertNotNull(otpUri)
        assertEquals("otpauth://totp/GitHub:octocat?secret=JBSWY3DPEHPK3PXP&issuer=GitHub", otpUri)
    }

    @Test
    fun passphraseGenerator_supports26WordsAnd512CharManualCeiling() {
        assertEquals(26, PasswordGeneratorEngine.MAX_WORD_COUNT)
        assertEquals(512, PasswordGeneratorEngine.MAX_MANUAL_INPUT_LENGTH)

        val words = PassphraseWordlistLoader.FALLBACK_DATA.words
        val phrase26 = PasswordGeneratorEngine.generatePassphrase(
            words = words,
            wordCount = 26,
            separator = "-",
            capitalizeWords = false,
            includeNumber = false
        )
        val parts = phrase26.split("-")
        assertEquals(26, parts.size)
        assertTrue(phrase26.length <= PasswordGeneratorEngine.MAX_MANUAL_INPUT_LENGTH)
    }
}

