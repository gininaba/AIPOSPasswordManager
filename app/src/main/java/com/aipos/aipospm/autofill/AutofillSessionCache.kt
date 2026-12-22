package com.aipos.aipospm.autofill

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Short-lived, volatile in-memory session cache for multi-step Autofill logins
 * (e.g., Step 1 Username -> Step 2 Password -> Step 3 2FA TOTP on sites like Amazon or eBay).
 *
 * Scoped strictly to the exact (entryId, normalized webDomain / packageName) pair just
 * unlocked by the user, expires after 45 seconds using a monotonic clock, and is wiped
 * immediately when the screen turns off or the vault locks.
 */
object AutofillSessionCache {

    const val DEFAULT_GRACE_WINDOW_MS = 45_000L

    internal enum class SessionOrigin {
        AUTHENTICATED_FILL,
        VAULT_URL_LAUNCH
    }

    private data class SessionRecord(
        val entryId: Int,
        val normalizedDomain: String?,
        val packageName: String?,
        val origin: SessionOrigin,
        val expiresAtElapsedMs: Long
    )

    @Volatile
    private var current: SessionRecord? = null

    private val screenOffObserverRegistered = AtomicBoolean(false)

    /**
     * Registers a single process-wide ACTION_SCREEN_OFF receiver on applicationContext
     * so turning off the screen always wipes the grace cache immediately — even when
     * Android unbinds and destroys AiposAutofillService after its ~5s binder idle timeout
     * between Step 1 and Step 2 of a multi-step login.
     */
    fun ensureScreenOffObserver(context: Context) {
        if (!screenOffObserverRegistered.compareAndSet(false, true)) return
        val appContext = context.applicationContext ?: run {
            screenOffObserverRegistered.set(false)
            return
        }
        try {
            ContextCompat.registerReceiver(
                appContext,
                object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                            clear()
                        }
                    }
                },
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Throwable) {
            screenOffObserverRegistered.set(false)
        }
    }

    internal var clockMillis: () -> Long = {
        try {
            SystemClock.elapsedRealtime()
        } catch (_: Throwable) {
            System.nanoTime() / 1_000_000L
        }
    }

    fun recordAuthenticatedFill(
        entryId: Int,
        webDomain: String?,
        packageName: String?,
        graceWindowMs: Long = DEFAULT_GRACE_WINDOW_MS
    ) {
        if (entryId <= 0) return
        val cleanDomain = normalizeDomain(webDomain)
        val cleanPkg = normalizePackage(packageName)
        if (cleanDomain == null && cleanPkg == null) return

        current = SessionRecord(
            entryId = entryId,
            normalizedDomain = cleanDomain,
            packageName = cleanPkg,
            origin = SessionOrigin.AUTHENTICATED_FILL,
            expiresAtElapsedMs = clockMillis() + graceWindowMs
        )
    }

    /**
     * Records a 45-second domain-scoped grace window when the user explicitly opens a saved
     * credential's http(s) Website URL from inside the unlocked AIPOS vault (#40).
     *
     * Because the target browser package is chosen by Android's Intent resolver, [matchesContext]
     * strictly restricts VAULT_URL_LAUNCH records to verified web browsers in
     * [AutofillMatcher.TRUSTED_BROWSER_PACKAGES] visiting the same-site domain.
     */
    fun recordVaultUrlLaunch(
        entryId: Int,
        url: String?,
        graceWindowMs: Long = DEFAULT_GRACE_WINDOW_MS
    ) {
        if (entryId <= 0) return
        val trimmed = url?.trim().orEmpty()
        if (trimmed.startsWith("androidapp://", ignoreCase = true)) return
        val cleanDomain = normalizeDomain(trimmed) ?: return

        current = SessionRecord(
            entryId = entryId,
            normalizedDomain = cleanDomain,
            packageName = null,
            origin = SessionOrigin.VAULT_URL_LAUNCH,
            expiresAtElapsedMs = clockMillis() + graceWindowMs
        )
    }

    /**
     * Returns the recently authenticated entryId if the current request targets the same
     * domain (or native app package) within the active grace window, or null otherwise.
     */
    fun getRecentEntryForContext(webDomain: String?, packageName: String?): Int? {
        val record = activeRecord() ?: return null
        return if (matchesContext(record, webDomain, packageName)) record.entryId else null
    }

    /**
     * Returns true only when Step 1 has already been filled in this grace session (as opposed to
     * a fresh [SessionOrigin.VAULT_URL_LAUNCH] where the user has not yet filled any login field).
     */
    fun hasCompletedStep1Fill(webDomain: String?, packageName: String?): Boolean {
        val record = activeRecord() ?: return false
        return record.origin == SessionOrigin.AUTHENTICATED_FILL &&
            matchesContext(record, webDomain, packageName)
    }

    /**
     * Transitions an active [SessionOrigin.VAULT_URL_LAUNCH] record to [SessionOrigin.AUTHENTICATED_FILL]
     * and pins it to the active browser [packageName] once Step 1 is filled via the grace window,
     * strictly preserving the original [SessionRecord.expiresAtElapsedMs] (never extending TTL).
     */
    fun markStep1FilledIfActive(entryId: Int, webDomain: String?, packageName: String?) {
        if (entryId <= 0) return
        val record = activeRecord() ?: return
        if (record.entryId != entryId) return
        if (!matchesContext(record, webDomain, packageName)) return
        if (record.origin == SessionOrigin.VAULT_URL_LAUNCH) {
            val cleanPkg = normalizePackage(packageName) ?: record.packageName
            current = record.copy(
                packageName = cleanPkg,
                origin = SessionOrigin.AUTHENTICATED_FILL
            )
        }
    }

    /**
     * Returns true only when [entryId] was authenticated within the grace window for the
     * exact same domain (or native app package). Never cross-authorizes different domains.
     */
    fun isEntryRecentlyUnlocked(
        entryId: Int,
        webDomain: String?,
        packageName: String?
    ): Boolean {
        if (entryId <= 0) return false
        val record = activeRecord() ?: return false
        return record.entryId == entryId && matchesContext(record, webDomain, packageName)
    }

    fun clear() {
        current = null
    }

    private fun activeRecord(): SessionRecord? {
        val record = current ?: return null
        if (clockMillis() > record.expiresAtElapsedMs) {
            current = null
            return null
        }
        return record
    }

    private val COMMON_PUBLIC_SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au", "edu.au",
        "co.jp", "ne.jp", "or.jp",
        "com.br", "com.mx", "com.sg", "com.hk", "com.tw",
        "co.nz", "co.in", "co.za", "co.kr", "com.cn", "com.tr"
    )

    private fun matchesContext(
        record: SessionRecord,
        webDomain: String?,
        packageName: String?
    ): Boolean {
        val reqDomain = normalizeDomain(webDomain)
        val reqPkg = normalizePackage(packageName)

        // Vault URL launches (packageName == null) MUST only match verified web browsers so an
        // untrusted native app cannot spoof ViewStructure.setWebDomain() to claim the grace window.
        if (record.origin == SessionOrigin.VAULT_URL_LAUNCH) {
            if (reqPkg == null || reqPkg !in AutofillMatcher.TRUSTED_BROWSER_PACKAGES) {
                return false
            }
            if (record.normalizedDomain == null || reqDomain == null) {
                return false
            }
            return isSameSiteDomain(record.normalizedDomain, reqDomain)
        }

        // If the original session recorded a specific package (browser or native app), require the same package
        if (record.packageName != null && reqPkg != record.packageName) {
            return false
        }

        // Browser/web context: NEVER fall back to package-only matching when reqDomain is null
        // (prevents cross-tab/about:blank/sandboxed iframe credential leaks within the same browser)
        if (record.normalizedDomain != null) {
            if (reqDomain == null) return false
            return isSameSiteDomain(record.normalizedDomain, reqDomain)
        }

        // Native app context: require exact package match and no conflicting webDomain
        return reqDomain == null && record.packageName != null && record.packageName == reqPkg
    }

    private fun isSameSiteDomain(recordedDomain: String, requestDomain: String): Boolean {
        if (recordedDomain == requestDomain) return true
        if (recordedDomain.endsWith(".$requestDomain") && isRegistrableParent(requestDomain)) {
            return true
        }
        if (requestDomain.endsWith(".$recordedDomain") && isRegistrableParent(recordedDomain)) {
            return true
        }
        return false
    }

    private fun isRegistrableParent(domain: String): Boolean {
        return domain.contains('.') && domain !in COMMON_PUBLIC_SUFFIXES
    }

    private fun normalizeDomain(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return AutofillMatcher.extractCleanDomain(raw).takeIf { it.isNotBlank() }
    }

    private fun normalizePackage(raw: String?): String? {
        return raw?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    }
}

