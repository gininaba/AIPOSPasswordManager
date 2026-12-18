package com.aipos.aipospm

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
        assertEquals("1.8.0-beta.1", latest.versionName)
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

        // Issue #29: Granular lock-screen privacy truth table (all 6 states)
        // 1-2: Screen Privacy ON -> always protected regardless of screen or sub-toggle
        assertTrue(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = true, isProtectLockScreenEnabled = true, isLockOrAuthScreen = false))
        assertTrue(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = true, isProtectLockScreenEnabled = false, isLockOrAuthScreen = true))
        // 3-4: Screen Privacy OFF + Always Protect Lock Screen ON (default) -> vault allowed, lock/auth protected
        assertFalse(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = false, isProtectLockScreenEnabled = true, isLockOrAuthScreen = false))
        assertTrue(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = false, isProtectLockScreenEnabled = true, isLockOrAuthScreen = true))
        // 5-6: Screen Privacy OFF + Always Protect Lock Screen OFF -> allowed everywhere
        assertFalse(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = false, isProtectLockScreenEnabled = false, isLockOrAuthScreen = false))
        assertFalse(WindowSecurityHelper.shouldProtectWindow(isScreenSecurityEnabled = false, isProtectLockScreenEnabled = false, isLockOrAuthScreen = true))
    }
}

