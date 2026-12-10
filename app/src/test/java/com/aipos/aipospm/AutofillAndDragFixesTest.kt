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
        // Regression (Posteo.de): "Einmal-Passwort" / "One-time password" must be OTP, never login password
        assertTrue(AutofillStructureParser.isOtpField(null, null, "Einmal-Passwort"))
        assertTrue(AutofillStructureParser.isOtpField(null, null, "One-time password"))
        assertFalse(AutofillStructureParser.isPasswordField(null, android.text.InputType.TYPE_CLASS_TEXT, null, "Einmal-Passwort"))
        assertFalse(AutofillStructureParser.isPasswordHtmlAttributeValue("placeholder", "einmal-passwort"))
        assertFalse(AutofillStructureParser.isPasswordHtmlAttributeValue("aria-label", "one-time password"))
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

    // -------------------------------------------------------------------------
    // 5. Issue #21 follow-up: Amazon DE Step 2 checkbox/hidden DOM filtering & chip label
    // -------------------------------------------------------------------------

    @Test
    fun amazonDeStep2_rejectsShowPasswordCheckboxHiddenEmailAndLabels() {
        // Show-password checkbox ("Passwort einblenden") must NEVER be treated as a password/confirm field
        assertFalse(
            AutofillStructureParser.isFillableHtmlInput(
                tag = "input",
                attributes = listOf(
                    "type" to "checkbox",
                    "id" to "auth-show-password-checkbox",
                    "aria-label" to "Passwort einblenden"
                )
            )
        )

        // Hidden step-1 email input & readonly email input must NEVER count as visible username fields
        assertFalse(
            AutofillStructureParser.isFillableHtmlInput(
                tag = "input",
                attributes = listOf("type" to "hidden", "name" to "email", "value" to "koala@example.de")
            )
        )
        assertFalse(
            AutofillStructureParser.isFillableHtmlInput(
                tag = "input",
                attributes = listOf("type" to "email", "readonly" to "readonly", "value" to "koala@example.de")
            )
        )

        // Non-input HTML elements (<label>, <a>, <button>) must NEVER be fillable fields
        assertFalse(AutofillStructureParser.isFillableHtmlInput("label", listOf("for" to "ap_password")))
        assertFalse(AutofillStructureParser.isFillableHtmlInput("a", listOf("id" to "auth-fpp-link-bottom")))
        assertFalse(AutofillStructureParser.isFillableHtmlInput("button", listOf("id" to "signInSubmit")))

        // Actual visible Amazon DE password box (type="text" when "Passwort einblenden" is checked) MUST pass
        assertTrue(
            AutofillStructureParser.isFillableHtmlInput(
                tag = "input",
                attributes = listOf("type" to "text", "id" to "ap_password", "placeholder" to "Amazon Passwort")
            )
        )

        // Hidden ancestor containers (Amazon aok-hidden / display:none / aria-hidden)
        assertTrue(AutofillStructureParser.isHiddenHtmlElement(listOf("class" to "a-section aok-hidden")))
        assertTrue(AutofillStructureParser.isHiddenHtmlElement(listOf("style" to "display: none;")))
        assertTrue(AutofillStructureParser.isHiddenHtmlElement(listOf("aria-hidden" to "true")))
        // Must NOT false-positive on overflow-hidden
        assertFalse(AutofillStructureParser.isHiddenHtmlElement(listOf("class" to "overflow-hidden a-box")))
    }

    @Test
    fun shouldLabelAsPasswordStep_labelsStep2AndPrefilledPasswordFocus() {
        // Pure Step 2 (password only, no username field) -> "Password • amazon.de"
        assertTrue(
            AiposAutofillService.shouldLabelAsPasswordStep(
                hasPasswordId = true,
                hasUsernameId = false,
                isPasswordFocused = true,
                usernameText = null
            )
        )
        // Focused password box when username is already filled -> "Password • amazon.de"
        assertTrue(
            AiposAutofillService.shouldLabelAsPasswordStep(
                hasPasswordId = true,
                hasUsernameId = true,
                isPasswordFocused = true,
                usernameText = "koala@example.de"
            )
        )
        // Normal 1-step empty login form with focus on Username -> "<email> • amazon.de"
        assertFalse(
            AiposAutofillService.shouldLabelAsPasswordStep(
                hasPasswordId = true,
                hasUsernameId = true,
                isPasswordFocused = false,
                usernameText = null
            )
        )
        // Step 1 username-only screen -> "<email> • amazon.de"
        assertFalse(
            AiposAutofillService.shouldLabelAsPasswordStep(
                hasPasswordId = false,
                hasUsernameId = true,
                isPasswordFocused = false,
                usernameText = null
            )
        )
    }

    // -------------------------------------------------------------------------
    // 6. Issue #21 follow-up: Posteo.de 6-box split TOTP detection
    // -------------------------------------------------------------------------

    @Test
    fun posteoSplitOtpBoxes_htmlAttributesAndPageContextAreRecognized() {
        assertTrue(AutofillStructureParser.isOtpPageContextText("Zwei-Faktor-Authentifizierung."))
        assertTrue(
            AutofillStructureParser.isOtpPageContextText(
                "Bitte geben Sie das aktuelle Einmal-Passwort ein, um die Anmeldung abzuschließen:"
            )
        )
        assertFalse(AutofillStructureParser.isOtpPageContextText("Anmelden mit E-Mail und Passwort"))
        assertFalse(AutofillStructureParser.isOtpPageContextText("Authentifizierung erforderlich"))

        assertTrue(AutofillStructureParser.isNumericOrTelHtmlInput(listOf("type" to "number")))
        assertTrue(AutofillStructureParser.isNumericOrTelHtmlInput(listOf("type" to "text", "inputmode" to "numeric")))
        assertTrue(AutofillStructureParser.isSingleCharOtpHtmlInput(listOf("max" to "9")))
        assertTrue(AutofillStructureParser.isSingleCharOtpHtmlInput(listOf("size" to "1")))
        assertTrue(AutofillStructureParser.isSingleCharOtpHtmlInput(listOf("pattern" to "[0-9]")))
        assertTrue(AutofillStructureParser.isSingleCharOtpHtmlInput(listOf("class" to "form-control totp-digit")))
    }

    @Test
    fun resolveOtpFieldIndices_detectsAllSixPosteoSplitBoxesAcrossAllPatterns() {
        fun box(
            focused: Boolean = false,
            visible: Boolean = true,
            isOtp: Boolean = false,
            isSingleChar: Boolean = false,
            isNumeric: Boolean = false,
            isPassword: Boolean = false,
            isUsername: Boolean = false,
            isNonLogin: Boolean = false
        ) = AutofillStructureParser.OtpCandidateDescriptor(
            isFocused = focused,
            isVisible = visible,
            isPassword = isPassword,
            isUsername = isUsername,
            isOtp = isOtp,
            isSingleCharOtpBox = isSingleChar,
            isNumericOrTel = isNumeric,
            isEditableText = true,
            isNonLogin = isNonLogin
        )

        // Pattern A: Box 1 has autocomplete="one-time-code" (no maxlength=1), Boxes 2..6 are plain numeric boxes
        val anchoredNumericBoxes = listOf(
            box(focused = true, isOtp = true, isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true)
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = anchoredNumericBoxes,
                hasOtpPageContext = false,
                hasVisiblePasswords = false
            )
        )

        // Pattern B: Box 1 omits maxlength=1 for paste support (isOtp=true), Boxes 2..6 have maxlength=1
        val pasteFriendlyBox1 = listOf(
            box(focused = true, isOtp = true, isSingleChar = false),
            box(isSingleChar = true),
            box(isSingleChar = true),
            box(isSingleChar = true),
            box(isSingleChar = true),
            box(isSingleChar = true)
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = pasteFriendlyBox1,
                hasOtpPageContext = false,
                hasVisiblePasswords = false
            )
        )

        // Pattern C (Posteo worst case): Search bar + 6 bare <input type="number"> with ZERO box hints,
        // confirmed by page text "Zwei-Faktor-Authentifizierung" / "Einmal-Passwort"
        val bareNumericWithContext = listOf(
            box(isNonLogin = true), // e.g. header search / URL bar
            box(focused = true, isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true),
            box(isNumeric = true)
        )
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = bareNumericWithContext,
                hasOtpPageContext = true,
                hasVisiblePasswords = false
            )
        )

        // Negative 1: 6 plain text inputs on a normal non-OTP page must NOT false-positive
        val normalSixFieldForm = List(6) { i -> box(focused = i == 0) }
        assertEquals(
            emptyList<Int>(),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = normalSixFieldForm,
                hasOtpPageContext = false,
                hasVisiblePasswords = false
            )
        )

        // Negative 2: Single-box OTP input followed by unrelated non-numeric text fields must NOT expand
        val singleOtpWithUnrelatedText = listOf(
            box(focused = true, isOtp = true),
            box(),
            box(),
            box()
        )
        assertEquals(
            listOf(0),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = singleOtpWithUnrelatedText,
                hasOtpPageContext = false,
                hasVisiblePasswords = false
            )
        )

        // Negative 3: Normal login screen with username + password
        val normalLogin = listOf(
            box(isUsername = true),
            box(focused = true, isPassword = true)
        )
        assertEquals(
            emptyList<Int>(),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = normalLogin,
                hasOtpPageContext = false,
                hasVisiblePasswords = true
            )
        )

        // GeckoView Posteo Pattern D: Box 1 focused numeric keypad (no page headings in GeckoView),
        // Boxes 2..6 reported as plain editable text inputs -> must expand to all 6 boxes
        val geckoPosteoFocusedNumeric = listOf(
            box(focused = true, isNumeric = true),
            box(),
            box(),
            box(),
            box(),
            box()
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = geckoPosteoFocusedNumeric,
                hasOtpPageContext = false,
                hasVisiblePasswords = false
            )
        )

        // GeckoView Posteo Pattern E: Box 1 focused & enabled, Boxes 2..6 readonly/disabled until Box 1 typed
        val geckoPosteoLockedSiblings = listOf(
            box(focused = true, isNumeric = true),
            AutofillStructureParser.OtpCandidateDescriptor(
                isFocused = false, isVisible = true, isPassword = false, isUsername = false,
                isOtp = false, isSingleCharOtpBox = false, isNumericOrTel = false,
                isEditableText = false, isNonLogin = false, isLockedOtpSibling = true
            ),
            AutofillStructureParser.OtpCandidateDescriptor(
                isFocused = false, isVisible = true, isPassword = false, isUsername = false,
                isOtp = false, isSingleCharOtpBox = false, isNumericOrTel = false,
                isEditableText = false, isNonLogin = false, isLockedOtpSibling = true
            ),
            AutofillStructureParser.OtpCandidateDescriptor(
                isFocused = false, isVisible = true, isPassword = false, isUsername = false,
                isOtp = false, isSingleCharOtpBox = false, isNumericOrTel = false,
                isEditableText = false, isNonLogin = false, isLockedOtpSibling = true
            ),
            AutofillStructureParser.OtpCandidateDescriptor(
                isFocused = false, isVisible = true, isPassword = false, isUsername = false,
                isOtp = false, isSingleCharOtpBox = false, isNumericOrTel = false,
                isEditableText = false, isNonLogin = false, isLockedOtpSibling = true
            ),
            AutofillStructureParser.OtpCandidateDescriptor(
                isFocused = false, isVisible = true, isPassword = false, isUsername = false,
                isOtp = false, isSingleCharOtpBox = false, isNumericOrTel = false,
                isEditableText = false, isNonLogin = false, isLockedOtpSibling = true
            )
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5),
            AutofillStructureParser.resolveOtpFieldIndices(
                candidates = geckoPosteoLockedSiblings,
                hasOtpPageContext = false,
                hasVisiblePasswords = false
            )
        )

        // isLockedOtpSiblingHtmlInput accepts disabled/readonly text/number inputs but rejects password/email/hidden/checkbox
        assertTrue(
            AutofillStructureParser.isLockedOtpSiblingHtmlInput(
                "input",
                listOf("type" to "text", "disabled" to "true")
            )
        )
        assertTrue(
            AutofillStructureParser.isLockedOtpSiblingHtmlInput(
                "input",
                listOf("type" to "tel", "readonly" to "readonly")
            )
        )
        assertFalse(
            AutofillStructureParser.isLockedOtpSiblingHtmlInput(
                "input",
                listOf("type" to "password", "disabled" to "true")
            )
        )
        assertFalse(
            AutofillStructureParser.isLockedOtpSiblingHtmlInput(
                "input",
                listOf("type" to "email", "readonly" to "true")
            )
        )
        assertFalse(
            AutofillStructureParser.isLockedOtpSiblingHtmlInput(
                "input",
                listOf("type" to "checkbox", "disabled" to "true")
            )
        )
    }

    @Test
    fun amazonStep2LabelAndSelfPackageAndExceptionSaveGating() {
        // Amazon DE Step 2 on GeckoView: ghost usernameId with blank text, password focused -> Password • amazon.de
        assertTrue(
            AiposAutofillService.shouldLabelAsPasswordStep(
                hasPasswordId = true,
                hasUsernameId = true,
                isPasswordFocused = true,
                usernameText = null,
                hasRecentStep1Session = false
            )
        )
        // Within 45s Step 1 -> Step 2 grace window -> Password • amazon.de even before password focus event
        assertTrue(
            AiposAutofillService.shouldLabelAsPasswordStep(
                hasPasswordId = true,
                hasUsernameId = true,
                isPasswordFocused = false,
                usernameText = null,
                hasRecentStep1Session = true
            )
        )
        // Normal 1-step login with focus on Username box -> keep username label
        assertFalse(
            AiposAutofillService.shouldLabelAsPasswordStep(
                hasPasswordId = true,
                hasUsernameId = true,
                isPasswordFocused = false,
                usernameText = "prefilled@example.com",
                hasRecentStep1Session = false
            )
        )

        // Self-package exclusion (#21 Point 4): AIPOS must never attach SaveInfo inside com.aipos.aipospm
        assertFalse(
            AiposAutofillService.shouldAttachSaveInfo(
                savePromptEnabled = true,
                hasPasswordField = true,
                hasMatches = false,
                isNewPasswordFlow = true,
                webDomain = null,
                packageName = "com.aipos.aipospm",
                ownPackageName = "com.aipos.aipospm",
                isOriginExcepted = false
            )
        )

        // User Save Prompt Exception (#21 Point 5): excluded site/app must never attach SaveInfo
        assertFalse(
            AiposAutofillService.shouldAttachSaveInfo(
                savePromptEnabled = true,
                hasPasswordField = true,
                hasMatches = false,
                isNewPasswordFlow = true,
                webDomain = "amazon.de",
                packageName = "eu.weblibre.gecko",
                ownPackageName = "com.aipos.aipospm",
                isOriginExcepted = true
            )
        )
    }
}

