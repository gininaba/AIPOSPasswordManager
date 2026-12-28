package com.aipos.aipospm

import com.aipos.aipospm.autofill.AiposAutofillService
import com.aipos.aipospm.autofill.AutofillSessionCache
import com.aipos.aipospm.autofill.AutofillTotpNotifier
import com.aipos.aipospm.data.AppThemeMode
import com.aipos.aipospm.data.ReleaseChangelogCatalog
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.TotpHelper
import com.aipos.aipospm.security.WindowSecurityHelper
import com.aipos.aipospm.ui.viewmodels.AppSettingsBackup
import com.aipos.aipospm.ui.viewmodels.BackupPayload
import com.google.gson.Gson
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AutofillSessionAndSettingsBackupTest {

    private val originalClock = AutofillSessionCache.clockMillis
    private var fakeNowMs = 100_000L

    @Before
    fun setUp() {
        fakeNowMs = 100_000L
        AutofillSessionCache.clear()
        AutofillSessionCache.clockMillis = { fakeNowMs }
    }

    @After
    fun tearDown() {
        AutofillSessionCache.clear()
        AutofillSessionCache.clockMillis = originalClock
    }

    @Test
    fun testAutofillSessionCacheSameDomainAndSubdomain() {
        AutofillSessionCache.recordAuthenticatedFill(
            entryId = 42,
            webDomain = "www.amazon.de",
            packageName = "eu.weblibre.gecko"
        )

        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(42, "amazon.de", "eu.weblibre.gecko"))
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(42, "signin.amazon.de", "eu.weblibre.gecko"))
        assertEquals(42, AutofillSessionCache.getRecentEntryForContext("amazon.de", "eu.weblibre.gecko"))

        // Wrong entryId must never match
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(99, "amazon.de", "eu.weblibre.gecko"))

        // Cross-domain must NEVER match, even inside the same browser package
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(42, "evil.com", "eu.weblibre.gecko"))
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(42, "notamazon.de", "eu.weblibre.gecko"))
        assertNull(AutofillSessionCache.getRecentEntryForContext("evil.com", "eu.weblibre.gecko"))

        // Regression: null webDomain in the SAME browser (e.g. about:blank / cross-tab) must NEVER bypass auth
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(42, null, "eu.weblibre.gecko"))
        assertNull(AutofillSessionCache.getRecentEntryForContext(null, "eu.weblibre.gecko"))

        // Regression: different browser package for same domain must NEVER reuse session cache
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(42, "amazon.de", "com.android.chrome"))
    }

    @Test
    fun testAutofillSessionCacheRejectsPublicSuffixCrossOrigin() {
        AutofillSessionCache.recordAuthenticatedFill(
            entryId = 55,
            webDomain = "amazon.co.uk",
            packageName = "com.android.chrome"
        )
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(55, "signin.amazon.co.uk", "com.android.chrome"))
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(55, "co.uk", "com.android.chrome"))
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(55, "evil.co.uk", "com.android.chrome"))
    }

    @Test
    fun testAutofillSessionCacheNativeAppAndExpiration() {
        AutofillSessionCache.recordAuthenticatedFill(
            entryId = 7,
            webDomain = null,
            packageName = "com.ebay.mobile"
        )

        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(7, null, "com.ebay.mobile"))
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(7, null, "com.other.app"))

        // Just before 45s TTL expires
        fakeNowMs += 44_999L
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(7, null, "com.ebay.mobile"))

        // Past 45s TTL
        fakeNowMs += 2L
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(7, null, "com.ebay.mobile"))
        assertNull(AutofillSessionCache.getRecentEntryForContext(null, "com.ebay.mobile"))
    }

    @Test
    fun testAutofillSessionCacheClearWipesImmediately() {
        AutofillSessionCache.recordAuthenticatedFill(15, "ebay.de", "eu.weblibre.gecko")
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(15, "ebay.de", "eu.weblibre.gecko"))

        AutofillSessionCache.clear()
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(15, "ebay.de", "eu.weblibre.gecko"))
        assertNull(AutofillSessionCache.getRecentEntryForContext("ebay.de", "eu.weblibre.gecko"))
    }

    @Test
    fun testVaultUrlLaunchGraceWindow_trustedBrowsersOnlyAndNonExtendableTtl() {
        // Issue #40: opening https://github.com/login from unlocked PasswordDetailScreen seeds a 45s grace window
        AutofillSessionCache.recordVaultUrlLaunch(
            entryId = 88,
            url = "https://github.com/login"
        )

        // Matches verified browsers on same-site domain / subdomain
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(88, "github.com", "eu.weblibre.gecko"))
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(88, "signin.github.com", "com.android.chrome"))
        assertEquals(88, AutofillSessionCache.getRecentEntryForContext("github.com", "org.mozilla.fennec_fdroid"))

        // Before Step 1 is filled, hasCompletedStep1Fill MUST be false so 1-page logins fill BOTH username & password
        assertFalse(AutofillSessionCache.hasCompletedStep1Fill("github.com", "com.android.chrome"))

        // SECURITY: Untrusted native app spoofing ViewStructure.setWebDomain("github.com") MUST be rejected!
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(88, "github.com", "com.evil.phisher"))
        assertNull(AutofillSessionCache.getRecentEntryForContext("github.com", "com.evil.phisher"))
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(88, "github.com", null))

        // SECURITY: Cross-domain tab in a trusted browser MUST be rejected!
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(88, "evil.com", "com.android.chrome"))
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(88, null, "com.android.chrome"))

        // Advance 20s and simulate Step 1 fill via grace window -> transitions to AUTHENTICATED_FILL
        // pinned to com.android.chrome WITHOUT extending the original 45s expiry
        fakeNowMs += 20_000L
        AutofillSessionCache.markStep1FilledIfActive(88, "github.com", "com.android.chrome")
        assertTrue(AutofillSessionCache.hasCompletedStep1Fill("github.com", "com.android.chrome"))
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(88, "github.com", "com.android.chrome"))
        // Now pinned strictly to com.android.chrome (other browsers can no longer use it)
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(88, "github.com", "eu.weblibre.gecko"))

        // Original expiry is at 145_000ms (25s remaining, NOT 45s)
        fakeNowMs += 24_999L
        assertTrue(AutofillSessionCache.isEntryRecentlyUnlocked(88, "github.com", "com.android.chrome"))
        fakeNowMs += 2L
        assertFalse(AutofillSessionCache.isEntryRecentlyUnlocked(88, "github.com", "com.android.chrome"))

        // androidapp:// URLs must never seed a browser VAULT_URL_LAUNCH record
        AutofillSessionCache.recordVaultUrlLaunch(entryId = 89, url = "androidapp://com.example.bank")
        assertNull(AutofillSessionCache.getRecentEntryForContext("com.example.bank", "com.android.chrome"))
    }

    @Test
    fun testResolveLoginDatasetTargetIds_spaStep2IsolationVsStandard1PageLogin() {
        // Case A: Standard 1-page login (username focused, empty) -> targets BOTH username & password
        assertEquals(
            listOf("user_email", "password"),
            AiposAutofillService.resolveLoginDatasetTargetIds(
                usernameId = "user_email",
                passwordId = "password",
                confirmPasswordId = null,
                focusedId = "user_email",
                usernameText = null,
                hasCompletedStep1Session = false
            )
        )

        // Case B: Standard 1-page login (password focused first while username is still blank) -> targets BOTH
        assertEquals(
            listOf("user_email", "password"),
            AiposAutofillService.resolveLoginDatasetTargetIds(
                usernameId = "user_email",
                passwordId = "password",
                confirmPasswordId = null,
                focusedId = "password",
                usernameText = "",
                hasCompletedStep1Session = false
            )
        )

        // Case C: BMAC2.html SPA Step 2 (#user_email already populated, #password dynamically mounted & focused)
        // -> targets ONLY #password so React onChange / Chromium Partition 1 is never disturbed (#21)
        assertEquals(
            listOf("password"),
            AiposAutofillService.resolveLoginDatasetTargetIds(
                usernameId = "user_email",
                passwordId = "password",
                confirmPasswordId = null,
                focusedId = "password",
                usernameText = "alice@example.com",
                hasCompletedStep1Session = false
            )
        )

        // Case D: Step 2 after Step 1 authenticated fill (even if usernameText not reported) -> targets ONLY #password
        assertEquals(
            listOf("password"),
            AiposAutofillService.resolveLoginDatasetTargetIds(
                usernameId = "user_email",
                passwordId = "password",
                confirmPasswordId = null,
                focusedId = "password",
                usernameText = null,
                hasCompletedStep1Session = true
            )
        )

        // Multi-account check: when #user_email already matches the selected entry, skip redundant username fill;
        // when a user picks a DIFFERENT account on a pre-filled 1-page login, still update #user_email!
        assertNull(
            AiposAutofillService.resolveEntryUsernameTargetId(
                usernameId = "user_email",
                passwordId = "password",
                focusedId = "password",
                usernameText = "alice@example.com",
                entryUsername = "ALICE@example.com",
                hasCompletedStep1Session = false
            )
        )
        assertEquals(
            "user_email",
            AiposAutofillService.resolveEntryUsernameTargetId(
                usernameId = "user_email",
                passwordId = "password",
                focusedId = "password",
                usernameText = "alice@example.com",
                entryUsername = "bob@example.com",
                hasCompletedStep1Session = false
            )
        )
        assertNull(
            AiposAutofillService.resolveEntryUsernameTargetId(
                usernameId = "user_email",
                passwordId = "password",
                focusedId = "password",
                usernameText = "alice@example.com",
                entryUsername = "bob@example.com",
                hasCompletedStep1Session = true
            )
        )
    }

    @Test
    fun testTotpGenerateFreshCodeWindowRollover() {
        // RFC 6238 test secret ("12345678901234567890" in Base32)
        val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

        // 20 seconds into a 30s period -> 10 seconds remaining -> no rollover
        val normalTimeMs = 20_000L
        assertEquals(
            TotpHelper.generateCode(secret, normalTimeMs),
            AutofillTotpNotifier.generateFreshCode(secret, normalTimeMs, allowRollover = true)
        )

        // 27 seconds into a 30s period -> 3 seconds remaining (<= 5s) -> rolls into next 30s window
        val nearExpiryTimeMs = 27_000L
        val expectedNextWindowCode = TotpHelper.generateCode(secret, 32_000L)
        assertEquals(
            expectedNextWindowCode,
            AutofillTotpNotifier.generateFreshCode(secret, nearExpiryTimeMs, allowRollover = true)
        )
    }

    @Test
    fun testBackupPayloadV8SettingsRoundTripAndV7Compat() {
        val gson = Gson()
        val settings = AppSettingsBackup(
            autoLockTimeout = 5,
            screenSecurityEnabled = false,
            protectLockScreenEnabled = true,
            biometricEnabled = true,
            passwordSortOption = "CUSTOM",
            passwordPinFavorites = true,
            apiKeySortOption = "NAME_ASC",
            apiKeyPinFavorites = false,
            swipeToDeleteEnabled = false,
            autofillSavePromptEnabled = true,
            autofillSaveExceptions = listOf("amazon.de", "androidapp://com.example.bank"),
            themeMode = "DARK",
            dynamicColorEnabled = false,
            startupSplashEnabled = false
        )
        val payloadV8 = BackupPayload(
            version = 8,
            categories = emptyList(),
            passwords = emptyList(),
            apiKeys = emptyList(),
            passkeys = emptyList(),
            appSettings = settings
        )

        val jsonV8 = gson.toJson(payloadV8)
        val parsedV8 = gson.fromJson(jsonV8, BackupPayload::class.java)
        assertEquals(8, parsedV8.version)
        assertNotNull(parsedV8.appSettings)
        assertEquals(5, parsedV8.appSettings?.autoLockTimeout)
        assertEquals(false, parsedV8.appSettings?.screenSecurityEnabled)
        assertEquals(true, parsedV8.appSettings?.protectLockScreenEnabled)
        assertEquals("CUSTOM", parsedV8.appSettings?.passwordSortOption)
        assertEquals(false, parsedV8.appSettings?.swipeToDeleteEnabled)
        assertEquals(true, parsedV8.appSettings?.autofillSavePromptEnabled)
        assertEquals(listOf("amazon.de", "androidapp://com.example.bank"), parsedV8.appSettings?.autofillSaveExceptions)
        assertEquals("DARK", parsedV8.appSettings?.themeMode)
        assertEquals(false, parsedV8.appSettings?.dynamicColorEnabled)
        assertEquals(false, parsedV8.appSettings?.startupSplashEnabled)

        // Legacy v7 backup without appSettings must deserialize cleanly with null appSettings
        val legacyV7Json = """{"version":7,"categories":[],"passwords":[],"apiKeys":[],"passkeys":[]}"""
        val parsedV7 = gson.fromJson(legacyV7Json, BackupPayload::class.java)
        assertEquals(7, parsedV7.version)
        assertNull(parsedV7.appSettings)
    }

    @Test
    fun testWhatsNewUpgradeLogicAndCatalog() {
        assertTrue(VaultPreferencesManager.shouldShowWhatsNew(lastSeenVersionCode = -1, currentVersionCode = 14))
        assertTrue(VaultPreferencesManager.shouldShowWhatsNew(lastSeenVersionCode = 13, currentVersionCode = 14))
        assertFalse(VaultPreferencesManager.shouldShowWhatsNew(lastSeenVersionCode = 14, currentVersionCode = 14))
        assertFalse(VaultPreferencesManager.shouldShowWhatsNew(lastSeenVersionCode = 15, currentVersionCode = 14))
        assertFalse(VaultPreferencesManager.shouldShowWhatsNew(lastSeenVersionCode = -1, currentVersionCode = 0))

        val latest = ReleaseChangelogCatalog.latestRelease()
        assertEquals("1.9.0-beta.1", latest.versionName)
        assertTrue(latest.highlights.isNotEmpty())
        assertTrue(ReleaseChangelogCatalog.historicalReleases().isNotEmpty())
        assertTrue(ReleaseChangelogCatalog.GITHUB_RELEASES_URL.startsWith("https://github.com/"))
        assertTrue(ReleaseChangelogCatalog.FDROID_URL.startsWith("https://f-droid.org/"))
        assertTrue(ReleaseChangelogCatalog.OBTAINIUM_DEEPLINK_URL.startsWith("obtainium://add/https://github.com/"))
        assertTrue(ReleaseChangelogCatalog.GITHUB_SPONSORS_URL.startsWith("https://github.com/sponsors/"))
        assertTrue(ReleaseChangelogCatalog.BUY_ME_A_COFFEE_URL.startsWith("https://buymeacoffee.com/"))
    }

    @Test
    fun testSavePromptExceptionNormalizationAndMatching() {
        assertEquals(
            "amazon.de",
            VaultPreferencesManager.normalizeSaveExceptionOrigin("https://www.amazon.de/ap/signin", "eu.weblibre.gecko")
        )
        assertEquals(
            "androidapp://com.example.bank",
            VaultPreferencesManager.normalizeSaveExceptionOrigin(null, "com.example.bank")
        )
        assertEquals(
            "posteo.de",
            VaultPreferencesManager.normalizeManualSaveException("  https://www.posteo.de/login ")
        )
        assertEquals(
            "androidapp://com.example.app",
            VaultPreferencesManager.normalizeManualSaveException("androidapp://com.example.app/")
        )
        assertEquals(
            "localhost",
            VaultPreferencesManager.normalizeManualSaveException("localhost")
        )
        // Reject malformed schemes, spaces, and bare TLDs that would over-match subdomains
        assertNull(VaultPreferencesManager.normalizeManualSaveException(""))
        assertNull(VaultPreferencesManager.normalizeManualSaveException("https://"))
        assertNull(VaultPreferencesManager.normalizeManualSaveException("de"))
        assertNull(VaultPreferencesManager.normalizeManualSaveException("com"))
        assertNull(VaultPreferencesManager.normalizeManualSaveException("androidapp://"))
        assertNull(VaultPreferencesManager.normalizeManualSaveException("bad domain.com"))
        assertNull(VaultPreferencesManager.normalizeManualSaveException(".amazon.de"))

        val exceptions = setOf("amazon.de", "androidapp://com.example.bank", "com.bare.pkg")
        assertTrue(VaultPreferencesManager.isOriginInSaveExceptions("amazon.de", "eu.weblibre.gecko", exceptions))
        assertTrue(VaultPreferencesManager.isOriginInSaveExceptions("ap.amazon.de", "eu.weblibre.gecko", exceptions))
        assertFalse(VaultPreferencesManager.isOriginInSaveExceptions("fakeamazon.de", "eu.weblibre.gecko", exceptions))
        assertFalse(VaultPreferencesManager.isOriginInSaveExceptions("posteo.de", "eu.weblibre.gecko", exceptions))
        assertTrue(VaultPreferencesManager.isOriginInSaveExceptions(null, "com.example.bank", exceptions))
        assertTrue(VaultPreferencesManager.isOriginInSaveExceptions(null, "com.bare.pkg", exceptions))
        assertFalse(VaultPreferencesManager.isOriginInSaveExceptions(null, "com.other.app", exceptions))
    }

    @Test
    fun testThemeAwarePrivacyCardAndEffectiveDarkThemeResolution() {
        assertTrue(WindowSecurityHelper.resolveEffectiveDarkTheme(AppThemeMode.DARK, isSystemDark = false))
        assertTrue(WindowSecurityHelper.resolveEffectiveDarkTheme(AppThemeMode.DARK, isSystemDark = true))
        assertFalse(WindowSecurityHelper.resolveEffectiveDarkTheme(AppThemeMode.LIGHT, isSystemDark = true))
        assertFalse(WindowSecurityHelper.resolveEffectiveDarkTheme(AppThemeMode.LIGHT, isSystemDark = false))
        assertTrue(WindowSecurityHelper.resolveEffectiveDarkTheme(AppThemeMode.SYSTEM, isSystemDark = true))
        assertFalse(WindowSecurityHelper.resolveEffectiveDarkTheme(AppThemeMode.SYSTEM, isSystemDark = false))

        assertEquals(android.graphics.Color.BLACK, WindowSecurityHelper.resolvePrivacyCardColor(isDarkTheme = true))
        assertEquals(android.graphics.Color.WHITE, WindowSecurityHelper.resolvePrivacyCardColor(isDarkTheme = false))

        // Issue #37 Option A: Single global Screen Privacy switch
        assertTrue(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = true))
        assertFalse(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = false))
    }
}

