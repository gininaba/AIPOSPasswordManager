package com.aipos.aipospm

import com.aipos.aipospm.autofill.AiposAutofillService
import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.autofill.AutofillStructureParser
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.ui.components.computeEdgeAutoScrollDelta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillAndDragFixesTest {

    // -------------------------------------------------------------------------
    // 1. androidapp:// exact package matching (e.g., German "Einstellungen" for com.android.settings)
    // -------------------------------------------------------------------------

    @Test
    fun androidAppUri_matchesExactPackageRegardlessOfLocalizedTitle() {
        assertEquals("com.android.settings", AutofillMatcher.extractAndroidAppPackage("androidapp://com.android.settings"))
        assertEquals("", AutofillMatcher.extractCleanDomain("androidapp://com.android.settings"))
        assertNull(AutofillMatcher.extractAndroidAppPackage("https://amazon.de"))

        val germanSettingsPin = PasswordEntry(
            id = 10,
            title = "Einstellungen",
            username = "",
            encryptedPassword = "enc",
            iv = "iv",
            url = "androidapp://com.android.settings"
        )
        val unrelatedEntry = PasswordEntry(
            id = 11,
            title = "Amazon",
            username = "user@example.de",
            encryptedPassword = "enc",
            iv = "iv",
            url = "https://amazon.de"
        )

        val matches = AutofillMatcher.findMatches(
            entries = listOf(unrelatedEntry, germanSettingsPin),
            webDomain = null,
            packageName = "com.android.settings"
        )
        assertEquals(1, matches.size)
        assertEquals(10, matches.first().id)
    }

    // -------------------------------------------------------------------------
    // 2. Amazon DE visible password ("Passwort einblenden" -> type="text") & German 2FA OTP keywords
    // -------------------------------------------------------------------------

    @Test
    fun amazonDeVisiblePasswordHtmlAttributes_areRecognizedAsPassword() {
        assertTrue(AutofillStructureParser.isPasswordHtmlAttributeValue("placeholder", "amazon passwort"))
        assertTrue(AutofillStructureParser.isPasswordHtmlAttributeValue("aria-label", "passwort eingeben"))
        assertTrue(AutofillStructureParser.isPasswordHtmlAttributeValue("type", "password"))
        assertFalse(AutofillStructureParser.isPasswordHtmlAttributeValue("placeholder", "e-mail-adresse"))
    }

    @Test
    fun expandedGermanAndEnglishOtpKeywords_areRecognized() {
        assertTrue(AutofillStructureParser.isOtpField(null, null, "Prüfcode eingeben"))
        assertTrue(AutofillStructureParser.isOtpField(null, null, "Verifizierungscode"))
        assertTrue(AutofillStructureParser.isOtpField(null, "tan_input", null))
        assertTrue(AutofillStructureParser.isOtpField(null, null, "6-stelliger Code"))
        assertTrue(AutofillStructureParser.isOtpField(null, null, "Authenticator"))
        assertTrue(AutofillStructureParser.isOtpField(null, null, "Code eingeben"))
    }

    // -------------------------------------------------------------------------
    // 3. SaveInfo gating & Step 2 Password chip labels
    // -------------------------------------------------------------------------

    @Test
    fun shouldAttachSaveInfo_suppressesSavedEntriesUnknownBrowserAndSystemSettings() {
        // Already saved site on normal login -> suppress
        assertFalse(
            AiposAutofillService.shouldAttachSaveInfo(
                savePromptEnabled = true,
                hasPasswordField = true,
                hasMatches = true,
                isNewPasswordFlow = false,
                webDomain = "amazon.de",
                packageName = "eu.weblibre.gecko"
            )
        )

        // Trusted browser with missing webDomain -> suppress (don't falsely assume new account)
        assertFalse(
            AiposAutofillService.shouldAttachSaveInfo(
                savePromptEnabled = true,
                hasPasswordField = true,
                hasMatches = false,
                isNewPasswordFlow = false,
                webDomain = null,
                packageName = "eu.weblibre.gecko"
            )
        )

        // Android Settings PIN once already saved -> suppress even on PIN re-entry / confirm screen
        assertFalse(
            AiposAutofillService.shouldAttachSaveInfo(
                savePromptEnabled = true,
                hasPasswordField = true,
                hasMatches = true,
                isNewPasswordFlow = true,
                webDomain = null,
                packageName = "com.android.settings"
            )
        )

        // Brand-new website login -> allow SaveInfo
        assertTrue(
            AiposAutofillService.shouldAttachSaveInfo(
                savePromptEnabled = true,
                hasPasswordField = true,
                hasMatches = false,
                isNewPasswordFlow = false,
                webDomain = "newsite.example.org",
                packageName = "eu.weblibre.gecko"
            )
        )

        // Explicit change-password flow on a saved website -> allow SaveInfo
        assertTrue(
            AiposAutofillService.shouldAttachSaveInfo(
                savePromptEnabled = true,
                hasPasswordField = true,
                hasMatches = true,
                isNewPasswordFlow = true,
                webDomain = "amazon.de",
                packageName = "eu.weblibre.gecko"
            )
        )
    }

    @Test
    fun formatCredentialChipLabels_clarifiesStep2PasswordOnlyScreen() {
        val (step2Title, step2Sub) = AiposAutofillService.formatCredentialChipLabels(
            title = "Amazon",
            username = "koala@example.de",
            url = "https://amazon.de",
            isPasswordOnlyScreen = true
        )
        assertEquals("Password • Amazon", step2Title)
        assertEquals("koala@example.de", step2Sub)

        val (step1Title, step1Sub) = AiposAutofillService.formatCredentialChipLabels(
            title = "Amazon",
            username = "koala@example.de",
            url = "https://amazon.de",
            isPasswordOnlyScreen = false
        )
        assertEquals("koala@example.de", step1Title)
        assertEquals("Amazon", step1Sub)
    }

    // -------------------------------------------------------------------------
    // 4. DragReorder edge auto-scroll math
    // -------------------------------------------------------------------------

    @Test
    fun edgeAutoScrollDelta_scrollsNearEdgesAndStopsInMiddle() {
        val mid = computeEdgeAutoScrollDelta(
            desiredTop = 400f,
            itemSize = 180,
            viewportStart = 0f,
            viewportEnd = 1200f
        )
        assertEquals(0f, mid, 0.001f)

        val nearBottom = computeEdgeAutoScrollDelta(
            desiredTop = 1000f,
            itemSize = 180,
            viewportStart = 0f,
            viewportEnd = 1200f
        )
        assertTrue("Expected positive downward scroll delta, got $nearBottom", nearBottom > 0f)

        val nearTop = computeEdgeAutoScrollDelta(
            desiredTop = 20f,
            itemSize = 180,
            viewportStart = 0f,
            viewportEnd = 1200f
        )
        assertTrue("Expected negative upward scroll delta, got $nearTop", nearTop < 0f)
    }
}

