package com.aipos.aipospm

import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.passkey.CredentialRequestValidator
import com.aipos.aipospm.security.MasterPasswordManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningTest {

    // -------------------------------------------------------------------------
    // CredentialRequestValidator — Passkey rpId binding
    // -------------------------------------------------------------------------

    @Test
    fun passkeyRpIdAuthorized_exactAndCaseInsensitiveMatch() {
        assertTrue(CredentialRequestValidator.isPasskeyRpIdAuthorized("github.com", "github.com"))
        assertTrue(CredentialRequestValidator.isPasskeyRpIdAuthorized("GitHub.COM", "github.com"))
        assertTrue(CredentialRequestValidator.isPasskeyRpIdAuthorized(" github.com ", "github.com"))
    }

    @Test
    fun passkeyRpIdAuthorized_rejectsMismatchBlankAndSubdomain() {
        assertFalse(CredentialRequestValidator.isPasskeyRpIdAuthorized("evil.com", "github.com"))
        assertFalse(CredentialRequestValidator.isPasskeyRpIdAuthorized("sub.github.com", "github.com"))
        assertFalse(CredentialRequestValidator.isPasskeyRpIdAuthorized("", "github.com"))
        assertFalse(CredentialRequestValidator.isPasskeyRpIdAuthorized(null, "github.com"))
        assertFalse(CredentialRequestValidator.isPasskeyRpIdAuthorized("github.com", ""))
    }

    // -------------------------------------------------------------------------
    // CredentialRequestValidator — PasswordCredential caller binding
    // -------------------------------------------------------------------------

    private fun sampleNativeEntry(pkg: String) = PasswordEntry(
        id = 42,
        title = "Example Bank",
        username = "alice@example.com",
        encryptedPassword = "enc",
        iv = "iv",
        url = "androidapp://$pkg"
    )

    @Test
    fun passwordCallerAuthorized_acceptsMatchingNativePackage() {
        val entry = sampleNativeEntry("com.example.bank")
        assertTrue(
            CredentialRequestValidator.isPasswordCallerAuthorized(
                entry = entry,
                callingPackageName = "com.example.bank",
                isOriginPopulated = false
            )
        )
    }

    @Test
    fun passwordCallerAuthorized_rejectsDifferentPackageAndOriginCalls() {
        val entry = sampleNativeEntry("com.example.bank")
        assertFalse(
            CredentialRequestValidator.isPasswordCallerAuthorized(
                entry = entry,
                callingPackageName = "com.evil.phish",
                isOriginPopulated = false
            )
        )
        assertFalse(
            CredentialRequestValidator.isPasswordCallerAuthorized(
                entry = entry,
                callingPackageName = "com.example.bank",
                isOriginPopulated = true
            )
        )
        assertFalse(
            CredentialRequestValidator.isPasswordCallerAuthorized(
                entry = entry,
                callingPackageName = null,
                isOriginPopulated = false
            )
        )
    }

    // -------------------------------------------------------------------------
    // MasterPasswordManager — Persisted exponential brute-force lockout
    // -------------------------------------------------------------------------

    @Test
    fun lockoutDelay_exponentialBackoffCappedAt80Seconds() {
        assertEquals(0L, MasterPasswordManager.computeLockoutDelayMs(0))
        assertEquals(0L, MasterPasswordManager.computeLockoutDelayMs(4))
        assertEquals(5_000L, MasterPasswordManager.computeLockoutDelayMs(5))
        assertEquals(10_000L, MasterPasswordManager.computeLockoutDelayMs(6))
        assertEquals(20_000L, MasterPasswordManager.computeLockoutDelayMs(7))
        assertEquals(40_000L, MasterPasswordManager.computeLockoutDelayMs(8))
        assertEquals(80_000L, MasterPasswordManager.computeLockoutDelayMs(9))
        assertEquals(80_000L, MasterPasswordManager.computeLockoutDelayMs(25))
    }

    @Test
    fun remainingLockoutMs_persistsAcrossSameBootForceStop() {
        val savedElapsed = 1_000_000L
        val untilElapsed = savedElapsed + 20_000L
        val savedWall = 1_700_000_000_000L
        val untilWall = savedWall + 20_000L

        // App reopened 5 seconds later on same boot
        val remaining = MasterPasswordManager.computeRemainingLockoutMs(
            lockoutUntilElapsedMs = untilElapsed,
            savedElapsedMs = savedElapsed,
            lockoutUntilWallMs = untilWall,
            nowElapsedMs = savedElapsed + 5_000L,
            nowWallMs = savedWall + 5_000L
        )
        assertEquals(15_000L, remaining)
    }

    @Test
    fun remainingLockoutMs_fallsBackToWallClockAfterRebootAndClampsBackwardClock() {
        val savedElapsed = 1_000_000L
        val untilElapsed = savedElapsed + 40_000L
        val savedWall = 1_700_000_000_000L
        val untilWall = savedWall + 40_000L

        // Reboot occurred (nowElapsedMs < savedElapsedMs), 10 seconds elapsed on wall clock
        val remainingAfterReboot = MasterPasswordManager.computeRemainingLockoutMs(
            lockoutUntilElapsedMs = untilElapsed,
            savedElapsedMs = savedElapsed,
            lockoutUntilWallMs = untilWall,
            nowElapsedMs = 2_000L,
            nowWallMs = savedWall + 10_000L
        )
        assertEquals(30_000L, remainingAfterReboot)

        // Device clock jumped backwards by 1 year after reboot -> safely clamped to MAX_LOCKOUT_DELAY_MS
        val remainingClockBackward = MasterPasswordManager.computeRemainingLockoutMs(
            lockoutUntilElapsedMs = untilElapsed,
            savedElapsedMs = savedElapsed,
            lockoutUntilWallMs = untilWall,
            nowElapsedMs = 2_000L,
            nowWallMs = savedWall - 31_536_000_000L
        )
        assertEquals(MasterPasswordManager.MAX_LOCKOUT_DELAY_MS, remainingClockBackward)

        // Lockout expired -> 0
        val remainingExpired = MasterPasswordManager.computeRemainingLockoutMs(
            lockoutUntilElapsedMs = untilElapsed,
            savedElapsedMs = savedElapsed,
            lockoutUntilWallMs = untilWall,
            nowElapsedMs = untilElapsed + 1_000L,
            nowWallMs = untilWall + 1_000L
        )
        assertEquals(0L, remainingExpired)
    }

    // -------------------------------------------------------------------------
    // MainActivity — External activity suppression bounds
    // -------------------------------------------------------------------------

    @Test
    fun externalActivityGraceWindow_isTwoMinutesAndClearable() {
        assertEquals(2 * 60 * 1000L, MainActivity.EXTERNAL_ACTIVITY_GRACE_MS)
        MainActivity.setExpectingExternalActivity(true)
        assertTrue(MainActivity.isExpectingExternalActivity())
        MainActivity.setExpectingExternalActivity(false)
        assertFalse(MainActivity.isExpectingExternalActivity())
        assertFalse(MainActivity.consumeExternalActivitySuppression())
    }
}

