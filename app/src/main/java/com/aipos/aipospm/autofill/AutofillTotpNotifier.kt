package com.aipos.aipospm.autofill

import android.content.Context
import android.widget.Toast
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.security.ClipboardHelper
import com.aipos.aipospm.security.CryptoManager
import com.aipos.aipospm.security.TotpHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Automatically copies a 6-digit RFC 6238 TOTP code to the system clipboard
 * (with sensitive marking and 60-second auto-clear for multi-step logins) whenever
 * a filled entry has 2FA TOTP configured.
 */
object AutofillTotpNotifier {

    const val TOTP_CLIPBOARD_CLEAR_DELAY_MS = 60_000L
    private const val ROLLOVER_THRESHOLD_SECONDS = 5

    /**
     * Generates a fresh 6-digit TOTP code. When fewer than [ROLLOVER_THRESHOLD_SECONDS]
     * remain in the current 30-second window (e.g., right before navigating to a 2FA page),
     * rolls forward to the upcoming window so the code stays valid while the next page loads.
     */
    fun generateFreshCode(
        base32Secret: String,
        nowMillis: Long = System.currentTimeMillis(),
        allowRollover: Boolean = true
    ): String? {
        val targetMillis = if (allowRollover && TotpHelper.secondsRemaining(nowMillis) <= ROLLOVER_THRESHOLD_SECONDS) {
            nowMillis + (ROLLOVER_THRESHOLD_SECONDS * 1000L)
        } else {
            nowMillis
        }
        return TotpHelper.generateCode(base32Secret, targetMillis)
    }

    suspend fun decryptAndGenerateCode(
        entry: PasswordEntry,
        cryptoManager: CryptoManager = CryptoManager.shared,
        allowRollover: Boolean = true
    ): String? {
        val encSecret = entry.encryptedTotpSecret
        val totpIv = entry.totpIv
        if (encSecret.isNullOrBlank() || totpIv.isNullOrBlank()) return null

        return withContext(Dispatchers.Default) {
            try {
                val secret = cryptoManager.decrypt(encSecret, totpIv)
                generateFreshCode(secret, allowRollover = allowRollover)
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun copyTotpIfConfigured(
        context: Context,
        entry: PasswordEntry,
        cryptoManager: CryptoManager = CryptoManager.shared
    ): Boolean {
        val code = decryptAndGenerateCode(entry, cryptoManager, allowRollover = true) ?: return false
        copyCodeWithToast(context, code)
        return true
    }

    suspend fun copyCodeWithToast(
        context: Context,
        code: String,
        showToast: Boolean = true,
        isSingleCharFirstBox: Boolean = false
    ) {
        val appContext = context.applicationContext ?: context
        withContext(Dispatchers.Main) {
            ClipboardHelper.copyAndScheduleClear(
                context = appContext,
                label = "AIPOS 2FA Code",
                text = code,
                customDelayMillis = TOTP_CLIPBOARD_CLEAR_DELAY_MS
            )
            if (showToast) {
                val message = if (isSingleCharFirstBox) {
                    "2FA code copied (60s) — long-press box 1 → Paste to fill all 6 digits"
                } else {
                    "2FA code copied to clipboard (60s)"
                }
                Toast.makeText(
                    appContext,
                    message,
                    if (isSingleCharFirstBox) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
