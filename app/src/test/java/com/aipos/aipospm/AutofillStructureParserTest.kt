package com.aipos.aipospm

import android.text.InputType
import android.view.View
import com.aipos.aipospm.autofill.AutofillStructureParser
import com.aipos.aipospm.autofill.ParsedAutofillStructure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillStructureParserTest {

    @Test
    fun testPasswordFieldByHint() {
        val hints = arrayOf(View.AUTOFILL_HINT_PASSWORD)
        assertTrue(AutofillStructureParser.isPasswordField(hints, InputType.TYPE_CLASS_TEXT, null, null))
        assertFalse(AutofillStructureParser.isUsernameField(hints, InputType.TYPE_CLASS_TEXT, null, null))
    }

    @Test
    fun testPasswordFieldByInputType() {
        val passwordType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        assertTrue(AutofillStructureParser.isPasswordField(null, passwordType, null, null))
        assertFalse(AutofillStructureParser.isUsernameField(null, passwordType, null, null))

        val webPasswordType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        assertTrue(AutofillStructureParser.isPasswordField(null, webPasswordType, null, null))

        val pinPasswordType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        assertTrue(AutofillStructureParser.isPasswordField(null, pinPasswordType, null, null))
    }

    @Test
    fun testPasswordFieldByIdAndHintText() {
        assertTrue(AutofillStructureParser.isPasswordField(null, InputType.TYPE_CLASS_TEXT, "login_pwd_input", null))
        assertTrue(AutofillStructureParser.isPasswordField(null, InputType.TYPE_CLASS_TEXT, null, "Enter account passcode"))
    }

    @Test
    fun testUsernameFieldByHint() {
        val hints = arrayOf(View.AUTOFILL_HINT_USERNAME)
        assertTrue(AutofillStructureParser.isUsernameField(hints, InputType.TYPE_CLASS_TEXT, null, null))
        assertFalse(AutofillStructureParser.isPasswordField(hints, InputType.TYPE_CLASS_TEXT, null, null))

        val emailHints = arrayOf(View.AUTOFILL_HINT_EMAIL_ADDRESS)
        assertTrue(AutofillStructureParser.isUsernameField(emailHints, InputType.TYPE_CLASS_TEXT, null, null))
    }

    @Test
    fun testUsernameFieldByInputType() {
        val emailType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        assertTrue(AutofillStructureParser.isUsernameField(null, emailType, null, null))
        assertFalse(AutofillStructureParser.isPasswordField(null, emailType, null, null))
    }

    @Test
    fun testUsernameFieldByIdAndHintText() {
        assertTrue(AutofillStructureParser.isUsernameField(null, InputType.TYPE_CLASS_TEXT, "user_email_address", null))
        assertTrue(AutofillStructureParser.isUsernameField(null, InputType.TYPE_CLASS_TEXT, null, "Phone or Username"))
    }

    @Test
    fun testGenericTextField() {
        assertFalse(AutofillStructureParser.isPasswordField(null, InputType.TYPE_CLASS_TEXT, "notes_content", "Write notes here"))
        assertFalse(AutofillStructureParser.isUsernameField(null, InputType.TYPE_CLASS_TEXT, "notes_content", "Write notes here"))
    }

    @Test
    fun testNewPasswordAndConfirmPasswordDetection() {
        assertTrue(AutofillStructureParser.isNewPasswordField(arrayOf("newPassword"), null, null))
        assertTrue(AutofillStructureParser.isNewPasswordField(null, "signup_password", null))
        assertTrue(AutofillStructureParser.isNewPasswordField(null, null, "Create password"))
        assertFalse(AutofillStructureParser.isNewPasswordField(arrayOf(View.AUTOFILL_HINT_PASSWORD), "login_password", "Password"))

        assertTrue(AutofillStructureParser.isConfirmPasswordField("confirm_password", null))
        assertTrue(AutofillStructureParser.isConfirmPasswordField(null, "Retype password"))
        assertFalse(AutofillStructureParser.isConfirmPasswordField("current_password", "Enter password"))
    }

    @Test
    fun testMergeSaveStepsTwoStepLogin() {
        val step1UsernameOnly = ParsedAutofillStructure(
            usernameId = null,
            passwordId = null,
            webDomain = "accounts.github.com",
            packageName = "com.android.chrome",
            usernameText = "octocat@github.com",
            passwordText = null
        )
        val step2PasswordOnly = ParsedAutofillStructure(
            usernameId = null,
            passwordId = null,
            webDomain = "accounts.github.com",
            packageName = "com.android.chrome",
            usernameText = null,
            passwordText = "SuperSecret#123"
        )

        // Newest step first
        val merged = AutofillStructureParser.mergeSaveSteps(listOf(step2PasswordOnly, step1UsernameOnly))
        assertNotNull(merged)
        assertEquals("octocat@github.com", merged!!.username)
        assertEquals("SuperSecret#123", merged.password)
        assertEquals("accounts.github.com", merged.webDomain)
        assertEquals("com.android.chrome", merged.packageName)

        // Missing password must return null so we never prompt to save blank passwords
        assertNull(AutofillStructureParser.mergeSaveSteps(listOf(step1UsernameOnly)))
    }

    @Test
    fun testOtpFieldDetection() {
        assertTrue(AutofillStructureParser.isOtpField(arrayOf("one-time-code"), null, null))
        assertTrue(AutofillStructureParser.isOtpField(arrayOf("2faOtp"), null, null))
        assertTrue(AutofillStructureParser.isOtpField(null, "2faAppOtpCode", null))
        assertTrue(AutofillStructureParser.isOtpField(null, "totp_input", null))
        assertTrue(AutofillStructureParser.isOtpField(null, null, "Bestätigungscode eingeben"))
        assertTrue(AutofillStructureParser.isOtpField(null, null, "Enter verification code"))

        assertFalse(AutofillStructureParser.isOtpField(arrayOf(View.AUTOFILL_HINT_PASSWORD), "login_password", "Password"))
        assertFalse(AutofillStructureParser.isOtpField(null, "notes_field", "Personal notes"))
        // Regression: plain words containing substring "otp" must NOT false-positive
        assertFalse(AutofillStructureParser.isOtpField(null, "footpath_route", "Enter hotplate model"))
        assertFalse(AutofillStructureParser.isOtpField(null, "invoice_notpaid", "notpresent"))
    }

    @Test
    fun testSplitOtpDigitBoxLabelDetection() {
        assertTrue(AutofillStructureParser.isSplitDigitLabel("otp_1"))
        assertTrue(AutofillStructureParser.isSplitDigitLabel("digit-3"))
        assertTrue(AutofillStructureParser.isSplitDigitLabel("pin-box-6"))
        assertTrue(AutofillStructureParser.isSplitDigitLabel("ziffer 2"))
        assertTrue(AutofillStructureParser.isSplitDigitLabel("otp-input"))

        assertFalse(AutofillStructureParser.isSplitDigitLabel(""))
        assertFalse(AutofillStructureParser.isSplitDigitLabel("username"))
        assertFalse(AutofillStructureParser.isSplitDigitLabel("password"))
    }

    @Test
    fun nullHintElementsInAutofillHintsArray_doNotThrowNullPointerException() {
        val onlyNullHints: Array<String?> = arrayOf(null, "")
        assertFalse(AutofillStructureParser.isPasswordField(onlyNullHints, InputType.TYPE_CLASS_TEXT, null, null))
        assertFalse(AutofillStructureParser.isNewPasswordField(onlyNullHints, null, null))
        assertFalse(AutofillStructureParser.isOtpField(onlyNullHints, null, null))
        assertFalse(AutofillStructureParser.isUsernameField(onlyNullHints, InputType.TYPE_CLASS_TEXT, null, null))

        val mixedPasswordHints: Array<String?> = arrayOf(null, "password")
        assertTrue(AutofillStructureParser.isPasswordField(mixedPasswordHints, InputType.TYPE_CLASS_TEXT, null, null))

        val mixedNewPwdHints: Array<String?> = arrayOf(null, "newPassword")
        assertTrue(AutofillStructureParser.isNewPasswordField(mixedNewPwdHints, null, null))

        val mixedOtpHints: Array<String?> = arrayOf(null, "one-time-code")
        assertTrue(AutofillStructureParser.isOtpField(mixedOtpHints, null, null))

        val mixedUsernameHints: Array<String?> = arrayOf(null, "username")
        assertTrue(AutofillStructureParser.isUsernameField(mixedUsernameHints, InputType.TYPE_CLASS_TEXT, null, null))
    }

    @Test
    fun chatReplyAndSearchBoxes_areNotTreatedAsLoginFields() {
        val multiLineType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        val personNameType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME
        val uriType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI

        // Messenger reply box, search bars, comment boxes, URL bars must NOT trigger username heuristics
        assertFalse(AutofillStructureParser.isUsernameField(null, multiLineType, "composer_input", "Message"))
        assertFalse(AutofillStructureParser.isUsernameField(null, InputType.TYPE_CLASS_TEXT, "search_edit_text", "Search"))
        assertFalse(AutofillStructureParser.isUsernameField(null, personNameType, "search_people", "Search users"))
        assertFalse(AutofillStructureParser.isUsernameField(null, uriType, "url_bar", "Search or type web address"))

        // Generic editable text without a password field on screen must NOT auto-trigger Autofill
        assertFalse(
            AutofillStructureParser.shouldTreatFocusedFieldAsUsername(
                isUsername = false,
                isEditableText = true,
                hasPasswordOnScreen = false,
                isManualRequest = false
            )
        )

        // Generic editable text WITH a password field on screen (1-step login) SHOULD trigger Autofill
        assertTrue(
            AutofillStructureParser.shouldTreatFocusedFieldAsUsername(
                isUsername = false,
                isEditableText = true,
                hasPasswordOnScreen = true,
                isManualRequest = false
            )
        )

        // Generic editable text on explicit manual long-press -> Autofill SHOULD trigger
        assertTrue(
            AutofillStructureParser.shouldTreatFocusedFieldAsUsername(
                isUsername = false,
                isEditableText = true,
                hasPasswordOnScreen = false,
                isManualRequest = true
            )
        )

        // Explicit username/email field on a 2-step login (no password field yet) SHOULD trigger
        assertTrue(
            AutofillStructureParser.shouldTreatFocusedFieldAsUsername(
                isUsername = true,
                isEditableText = true,
                hasPasswordOnScreen = false,
                isManualRequest = false
            )
        )
    }

    @Test
    fun uriAndDateInputTypes_doNotCollideWithNumberPasswordOrEmailVariations() {
        // Regression (#21, com.android.contacts): TYPE_TEXT_VARIATION_URI (0x10) shares variation bits
        // with TYPE_NUMBER_VARIATION_PASSWORD (0x10). Without checking TYPE_MASK_CLASS, every Website/URL
        // field (e.g. AOSP Contacts "Website") was falsely treated as a password field!
        val uriType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        assertFalse(AutofillStructureParser.isPasswordField(null, uriType, "data", "Website"))
        assertFalse(AutofillStructureParser.isUsernameField(null, uriType, "data", "Website"))
        assertTrue(AutofillStructureParser.isNonLoginInput(uriType, "data", "Website"))

        // TYPE_DATETIME_VARIATION_DATE (0x10) & TIME (0x20) share variation bits with NUMBER_PASSWORD & EMAIL
        val dateType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE
        val timeType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        assertFalse(AutofillStructureParser.isPasswordField(null, dateType, "birthday", "Birthday"))
        assertFalse(AutofillStructureParser.isUsernameField(null, timeType, "alarm_time", "Time"))

        // True numeric PIN password (TYPE_CLASS_NUMBER | TYPE_NUMBER_VARIATION_PASSWORD) MUST still match
        val numericPinType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        assertTrue(AutofillStructureParser.isPasswordField(null, numericPinType, "pin_entry", "PIN"))
        assertFalse(AutofillStructureParser.isNonLoginInput(numericPinType, "pin_entry", "PIN"))
    }

    @Test
    fun buyMeACoffeeHtml_step1AndStep2AttributesAndHeaderSignUpLink_classifyAsLoginNotNewPassword() {
        // Modeled directly on BuyMeACoffee.html & BMAC2.html (#21):
        // Header link "Sign up" must NOT falsely trigger new-password / sign-up flow on /login
        assertFalse(AutofillStructureParser.isNewPasswordPageContextText("Sign up"))
        assertFalse(AutofillStructureParser.isNewPasswordPageContextText("Welcome back"))
        assertFalse(AutofillStructureParser.isNewPasswordPageContextText("Continue with email"))

        // Step 1 input: <input type="text" id="user_email" name="email" autocomplete="email" placeholder="Email">
        assertTrue(AutofillStructureParser.isUsernameField(null, InputType.TYPE_CLASS_TEXT, "user_email", "Email"))
        assertFalse(AutofillStructureParser.isPasswordField(null, InputType.TYPE_CLASS_TEXT, "user_email", "Email"))

        // Step 2 input: <input type="password" id="password" name="password" autocomplete="current-password" placeholder="Password">
        assertTrue(AutofillStructureParser.isPasswordHtmlAttributeValue("type", "password"))
        assertTrue(AutofillStructureParser.isPasswordHtmlAttributeValue("autocomplete", "current-password"))
        assertFalse(AutofillStructureParser.isNewPasswordField(null, "password", "Password"))
    }

    @Test
    fun geckoViewDefaultDimensionsFallback_marksDisplayNonePasswordInvisibleOnStep1() {
        // Live buymeacoffee.com/login Step 1 in WebLibre/GeckoView (#21):
        // Focused visible #user_email has real CSS bounds (~360x48), while hidden #password inside
        // <div style="display:none"> reports 0x0 to GeckoView, which substitutes full surface
        // defaultDimensions (e.g. 1080x2100). Must be flagged as hidden placeholder on Step 1!
        assertTrue(
            AutofillStructureParser.isOversizedDefaultBoundsPlaceholder(
                isBrowserContext = true,
                isFocused = false,
                isPassword = true,
                nodeWidth = 1080,
                nodeHeight = 2100,
                focusedWidth = 360,
                focusedHeight = 48
            )
        )
        // Compact/tablet 1x DPI viewport fallback (720x600 vs 48px email input) -> also detected
        assertTrue(
            AutofillStructureParser.isOversizedDefaultBoundsPlaceholder(
                isBrowserContext = true,
                isFocused = false,
                isPassword = true,
                nodeWidth = 720,
                nodeHeight = 600,
                focusedWidth = 340,
                focusedHeight = 48
            )
        )

        // Normal 1-page login in GeckoView (both #user_email and #password ~360x48) -> MUST stay visible!
        assertFalse(
            AutofillStructureParser.isOversizedDefaultBoundsPlaceholder(
                isBrowserContext = true,
                isFocused = false,
                isPassword = true,
                nodeWidth = 360,
                nodeHeight = 48,
                focusedWidth = 360,
                focusedHeight = 48
            )
        )
        // Normal 1-page login in Chromium 3x DPI (both ~1000x144) -> MUST stay visible!
        assertFalse(
            AutofillStructureParser.isOversizedDefaultBoundsPlaceholder(
                isBrowserContext = true,
                isFocused = false,
                isPassword = true,
                nodeWidth = 1000,
                nodeHeight = 144,
                focusedWidth = 1000,
                focusedHeight = 144
            )
        )
        // Step 2 when #password itself is focused -> NEVER hidden!
        assertFalse(
            AutofillStructureParser.isOversizedDefaultBoundsPlaceholder(
                isBrowserContext = true,
                isFocused = true,
                isPassword = true,
                nodeWidth = 1080,
                nodeHeight = 2100,
                focusedWidth = 1080,
                focusedHeight = 2100
            )
        )
        // Both fields reporting identical defaultDimensions (neither has real CSS bounds) -> safe fallback, stay visible
        assertFalse(
            AutofillStructureParser.isOversizedDefaultBoundsPlaceholder(
                isBrowserContext = true,
                isFocused = false,
                isPassword = true,
                nodeWidth = 1080,
                nodeHeight = 2100,
                focusedWidth = 1080,
                focusedHeight = 2100
            )
        )
        // Non-browser native Android apps are unaffected
        assertFalse(
            AutofillStructureParser.isOversizedDefaultBoundsPlaceholder(
                isBrowserContext = false,
                isFocused = false,
                isPassword = true,
                nodeWidth = 1080,
                nodeHeight = 2100,
                focusedWidth = 360,
                focusedHeight = 48
            )
        )
    }
}
