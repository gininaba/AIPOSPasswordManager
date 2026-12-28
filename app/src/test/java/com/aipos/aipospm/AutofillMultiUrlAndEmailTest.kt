package com.aipos.aipospm

import android.text.InputType
import android.view.View
import com.aipos.aipospm.autofill.AiposAutofillService
import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.autofill.AutofillSaveActivity
import com.aipos.aipospm.autofill.AutofillStructureParser
import com.aipos.aipospm.autofill.MatchTrustLevel
import com.aipos.aipospm.data.EntryFieldCodec
import com.aipos.aipospm.data.PasswordEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests verifying multi-URL Autofill matching, secondary `androidapp://` verified trust,
 * email-only fillable credentials, and smart Username vs. Email field routing (#35).
 */
class AutofillMultiUrlAndEmailTest {

    @Test
    fun multiUrlEntry_matchesPrimarySecondarySubdomainAndNativeAppUri() {
        val extrasJson = EntryFieldCodec.encodeAdditionalUrls(
            primaryUrl = "https://github.com",
            additionalUrls = listOf(
                "https://gist.github.com",
                "https://enterprise.octocorp.io",
                "androidapp://com.github.android"
            )
        )
        val entry = PasswordEntry(
            id = 42,
            title = "GitHub",
            username = "octocat",
            email = "octocat@github.com",
            encryptedPassword = "enc",
            iv = "iv",
            url = "https://github.com",
            additionalUrlsJson = extrasJson
        )

        // Exact match on additional web domain (and stripped login. prefix)
        assertEquals(100, AutofillMatcher.scoreEntry(entry, "enterprise.octocorp.io", emptyList()))
        assertEquals(100, AutofillMatcher.scoreEntry(entry, "login.enterprise.octocorp.io", emptyList()))
        // Subdomain match against additional web domain
        assertEquals(85, AutofillMatcher.scoreEntry(entry, "billing.enterprise.octocorp.io", emptyList()))
        // Exact match + VERIFIED trust on secondary androidapp:// URI
        assertEquals(
            100,
            AutofillMatcher.scoreEntry(entry, null, listOf("github"), packageName = "com.github.android")
        )
        assertEquals(
            MatchTrustLevel.VERIFIED,
            AutofillMatcher.classifyMatchTrust(entry, webDomain = null, packageName = "com.github.android")
        )
        // Unrelated native app remains UNVERIFIED_APP_HEURISTIC
        assertEquals(
            MatchTrustLevel.UNVERIFIED_APP_HEURISTIC,
            AutofillMatcher.classifyMatchTrust(entry, webDomain = null, packageName = "com.fake.github.clone")
        )
    }

    @Test
    fun emailOnlyEntry_isFillableAndRoutesSmartlyBetweenUsernameAndEmail() {
        val emailOnly = PasswordEntry(
            id = 7,
            title = "Posteo",
            username = "",
            email = "alice@posteo.de",
            encryptedPassword = "",
            iv = "",
            url = "https://posteo.de"
        )
        assertTrue(AutofillMatcher.isFillableCredential(emailOnly))
        assertEquals("alice@posteo.de", AutofillMatcher.resolveLoginIdentifierForField("", "alice@posteo.de", prefersEmail = false))
        assertEquals("alice@posteo.de", AutofillMatcher.resolveLoginIdentifierForField("", "alice@posteo.de", prefersEmail = true))

        // When BOTH username and email are populated, route based on prefersEmail
        assertEquals(
            "alice@corp.example",
            AutofillMatcher.resolveLoginIdentifierForField("alice_dev", "alice@corp.example", prefersEmail = true)
        )
        assertEquals(
            "alice_dev",
            AutofillMatcher.resolveLoginIdentifierForField("alice_dev", "alice@corp.example", prefersEmail = false)
        )

        // Username-only falls back to username even on email-typed fields
        assertEquals(
            "legacy_user",
            AutofillMatcher.resolveLoginIdentifierForField("legacy_user", "", prefersEmail = true)
        )
    }

    @Test
    fun isEmailSpecificField_distinguishesStrictEmailInputsFromGenericUsernameFields() {
        // HTML type="email"
        assertTrue(
            AutofillStructureParser.isEmailSpecificField(
                hints = null,
                inputType = 0,
                idEntry = null,
                hintText = null,
                htmlAttributes = listOf("type" to "email")
            )
        )
        // Android email variation
        assertTrue(
            AutofillStructureParser.isEmailSpecificField(
                hints = null,
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                idEntry = "login_field",
                hintText = null
            )
        )
        // Explicit AUTOFILL_HINT_EMAIL_ADDRESS
        assertTrue(
            AutofillStructureParser.isEmailSpecificField(
                hints = arrayOf(View.AUTOFILL_HINT_EMAIL_ADDRESS),
                inputType = InputType.TYPE_CLASS_TEXT,
                idEntry = null,
                hintText = null
            )
        )
        // Combined "Username or email" prompt stays generic (prefers username when both exist)
        assertFalse(
            AutofillStructureParser.isEmailSpecificField(
                hints = arrayOf(View.AUTOFILL_HINT_USERNAME),
                inputType = InputType.TYPE_CLASS_TEXT,
                idEntry = "login_field",
                hintText = "Username or email address"
            )
        )
        // Pure username input
        assertFalse(
            AutofillStructureParser.isEmailSpecificField(
                hints = null,
                inputType = InputType.TYPE_CLASS_TEXT,
                idEntry = "username",
                hintText = "Username"
            )
        )
    }

    @Test
    fun spaStep2UsernameSuppression_recognizesPreFilledSeparateEmail() {
        // On SPA Step 2 password focus, if #user_email already contains the entry's separate email,
        // omit usernameId so React onChange cannot reset Step 2 (#21 + #35).
        val skipped = AiposAutofillService.resolveEntryUsernameTargetId(
            usernameId = "userField",
            passwordId = "passField",
            focusedId = "passField",
            usernameText = "alice@corp.example",
            entryUsername = "alice_handle",
            entryEmail = "alice@corp.example",
            hasCompletedStep1Session = false
        )
        assertNull(skipped)
    }

    @Test
    fun autofillSaveUpdate_preservesSeparateUsernameWhenUpdatingViaEmail() {
        // Logging in with separate email and updating password must NOT overwrite username handle
        val (u1, e1) = AutofillSaveActivity.resolveUpdatedIdentifiers(
            existingUsername = "octocat",
            existingEmail = "octo@example.com",
            submittedIdentifier = "OCTO@example.com"
        )
        assertEquals("octocat", u1)
        assertEquals("octo@example.com", e1)

        // Email-only entry stays email-only without duplicating email into username
        val (u2, e2) = AutofillSaveActivity.resolveUpdatedIdentifiers(
            existingUsername = "",
            existingEmail = "solo@example.com",
            submittedIdentifier = "solo@example.com"
        )
        assertEquals("", u2)
        assertEquals("solo@example.com", e2)

        // Explicit new username edits still update username while keeping email intact
        val (u3, e3) = AutofillSaveActivity.resolveUpdatedIdentifiers(
            existingUsername = "old_handle",
            existingEmail = "octo@example.com",
            submittedIdentifier = "new_handle"
        )
        assertEquals("new_handle", u3)
        assertEquals("octo@example.com", e3)
    }
}

