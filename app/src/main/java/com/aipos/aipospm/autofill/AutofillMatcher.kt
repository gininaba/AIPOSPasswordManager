package com.aipos.aipospm.autofill

import android.content.Context
import com.aipos.aipospm.data.PasswordEntry
import java.net.URI
import java.util.Locale

enum class MatchTrustLevel {
    VERIFIED,
    UNVERIFIED_APP_HEURISTIC
}

data class MatchedCredential(
    val entry: PasswordEntry,
    val score: Int,
    val trustLevel: MatchTrustLevel
)

/**
 * Intelligent credential matching engine for Android Autofill and Credential Manager.
 * Matches active fillable vault credentials against web domains (browser contexts)
 * and Android package names (native app contexts).
 */
object AutofillMatcher {

    val TRUSTED_BROWSER_PACKAGES = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fennec_aurora",
        "org.mozilla.fennec_fdroid",
        "org.mozilla.fenix",
        "org.mozilla.focus",
        "org.mozilla.klar",
        "io.github.forkmaintainers.iceraven",
        "us.spotco.fennec_dos",
        "org.ironfoxoss.ironfox",
        "net.waterfox.android.release",
        "com.brave.browser",
        "com.brave.browser_beta",
        "com.brave.browser_nightly",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.vivaldi.browser",
        "com.vivaldi.browser.snapshot",
        "com.duckduckgo.mobile.android",
        "com.sec.android.app.sbrowser",
        "com.sec.android.app.sbrowser.beta",
        "com.kiwibrowser.browser",
        "org.cromite.cromite",
        "app.vanadium.browser",
        "org.torproject.torbrowser",
        "eu.weblibre.gecko",
        "eu.weblibre.gecko.alpha"
    )

    private val GENERIC_PACKAGE_TOKENS = setOf(
        "com", "org", "net", "io", "co", "app", "apps", "android", "mobile",
        "client", "login", "auth", "corp", "inc", "ltd", "dev", "official",
        "service", "ui", "view", "phone", "tablet", "google", "samsung", "huawei",
        "xiaomi", "oppo", "vivo", "oneplus"
    )

    private val SUBDOMAIN_PREFIXES = setOf(
        "www.", "m.", "mobile.", "login.", "auth.", "accounts.", "account.",
        "identity.", "secure.", "signin.", "app.", "portal.", "my.", "open.",
        "web.", "api.", "id."
    )

    private val PACKAGE_ALIASES = mapOf(
        "com.twitter.android" to listOf("twitter", "x"),
        "com.zhiliaoapp.musically" to listOf("tiktok"),
        "com.ss.android.ugc.trill" to listOf("tiktok"),
        "com.ubercab" to listOf("uber"),
        "com.facebook.katana" to listOf("facebook"),
        "com.google.android.youtube" to listOf("youtube", "google"),
        "com.google.android.gm" to listOf("gmail", "google")
    )

    /**
     * Returns true when an entry contains at least a username, email, or an encrypted password
     * (filters out Note-only vault entries from autofill suggestions).
     */
    fun isFillableCredential(entry: PasswordEntry): Boolean {
        return entry.username.isNotBlank() || entry.email.isNotBlank() || entry.encryptedPassword.isNotBlank()
    }

    /**
     * Selects the best login identifier to fill for a credential entry (#35):
     * - When both [username] and [email] are set, fills [email] on email-specific fields
     *   and [username] on generic username fields.
     * - When only one is populated, always falls back to whichever is non-blank.
     */
    fun resolveLoginIdentifierForField(
        username: String,
        email: String,
        prefersEmail: Boolean
    ): String {
        val cleanUser = username.trim()
        val cleanEmail = email.trim()
        if (cleanUser.isNotEmpty() && cleanEmail.isNotEmpty()) {
            return if (prefersEmail) cleanEmail else cleanUser
        }
        return cleanUser.ifEmpty { cleanEmail }
    }

    /**
     * Extracts the normalized Android package name from an `androidapp://<package>` URI,
     * or returns null if [rawUrl] is not an Android app URI.
     */
    fun extractAndroidAppPackage(rawUrl: String): String? {
        if (rawUrl.isBlank()) return null
        val trimmed = rawUrl.trim().lowercase(Locale.ROOT)
        if (!trimmed.startsWith("androidapp://")) return null
        return trimmed.removePrefix("androidapp://")
            .substringBefore('/')
            .substringBefore('?')
            .trim()
            .takeIf { it.isNotBlank() }
    }

    /**
     * Extracts a normalized, clean host domain from a URL or raw domain string.
     */
    fun extractCleanDomain(rawUrlOrDomain: String): String {
        if (rawUrlOrDomain.isBlank()) return ""

        var candidate = rawUrlOrDomain.trim().lowercase(Locale.ROOT)
        if (candidate.startsWith("androidapp://")) {
            return ""
        }

        if (!candidate.startsWith("http://") && !candidate.startsWith("https://")) {
            candidate = "https://$candidate"
        }

        val host = try {
            URI(candidate).host ?: ""
        } catch (_: Exception) {
            candidate.removePrefix("https://").removePrefix("http://")
                .substringBefore('/').substringBefore(':')
        }

        if (host.isBlank()) return ""

        var cleanHost = host.lowercase(Locale.ROOT).trim()

        for (prefix in SUBDOMAIN_PREFIXES) {
            if (cleanHost.startsWith(prefix) && cleanHost.length > prefix.length) {
                cleanHost = cleanHost.removePrefix(prefix)
                break
            }
        }

        return cleanHost
    }

    /**
     * Extracts significant identifying tokens from an Android package name,
     * including well-known app brand aliases.
     */
    fun extractPackageTokens(packageName: String): List<String> {
        if (packageName.isBlank()) return emptyList()

        val cleanPkg = packageName.lowercase(Locale.ROOT).trim()
        val aliasTokens = PACKAGE_ALIASES[cleanPkg] ?: emptyList()

        val splitTokens = cleanPkg
            .split('.')
            .map { it.trim() }
            .filter { token ->
                token.length > 2 && !GENERIC_PACKAGE_TOKENS.contains(token)
            }

        return (aliasTokens + splitTokens).distinct()
    }

    /**
     * Derives a clean human-readable entry title from a web domain, app label, or package name.
     * Example: "accounts.github.com" -> "Github", "com.spotify.music" -> "Spotify".
     */
    fun deriveDefaultTitle(
        webDomain: String?,
        packageName: String?,
        appLabel: String? = null
    ): String {
        if (!webDomain.isNullOrBlank()) {
            val clean = extractCleanDomain(webDomain)
            val base = clean.substringBefore('.').trim()
            if (base.isNotEmpty()) {
                return base.replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
            return clean
        }

        if (!appLabel.isNullOrBlank()) {
            return appLabel.trim()
        }

        if (!packageName.isNullOrBlank()) {
            val firstToken = extractPackageTokens(packageName).firstOrNull()
            if (!firstToken.isNullOrBlank()) {
                return firstToken.replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
            return packageName.substringAfterLast('.').replaceFirstChar { it.titlecase(Locale.ROOT) }
        }

        return "Saved Login"
    }

    /**
     * Resolves a human-readable context label (clean domain or installed app label)
     * for display in Google-style autofill bottom sheets.
     */
    fun resolveDisplayTarget(
        context: Context,
        webDomain: String?,
        packageName: String?
    ): String? {
        if (!webDomain.isNullOrBlank()) {
            return extractCleanDomain(webDomain).ifBlank { webDomain }
        }
        if (!packageName.isNullOrBlank()) {
            val label = resolveAppLabel(context, packageName)
            if (!label.isNullOrBlank()) return label
            return packageName
        }
        return null
    }

    fun resolveAppLabel(context: Context, packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Scores a credential entry against the target context.
     * Returns 0 if no match or if the entry is not a fillable credential.
     */
    fun scoreEntry(
        entry: PasswordEntry,
        webDomain: String?,
        packageTokens: List<String>,
        packageName: String? = null
    ): Int {
        if (!isFillableCredential(entry)) return 0

        val allEntryUrls = entry.allUrls
        val entryAndroidPkgs = allEntryUrls.mapNotNull { extractAndroidAppPackage(it) }
        val entryUrlDomains = allEntryUrls.map { extractCleanDomain(it) }.filter { it.isNotBlank() }
        val entryTitleClean = entry.title.lowercase(Locale.ROOT).trim()
        val normalizedTargetPkg = packageName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }

        var bestScore = 0

        // 0. Exact androidapp://<package> match across primary or additional URLs
        if (normalizedTargetPkg != null && entryAndroidPkgs.any { it == normalizedTargetPkg }) {
            bestScore = maxOf(bestScore, 100)
        }

        // 1. Web Domain Matching across primary and all additional URLs (#35)
        if (!webDomain.isNullOrBlank()) {
            val targetCleanDomain = extractCleanDomain(webDomain)

            if (targetCleanDomain.isNotBlank()) {
                for (entryUrlDomain in entryUrlDomains) {
                    if (entryUrlDomain == targetCleanDomain) {
                        bestScore = maxOf(bestScore, 100)
                    } else if (entryUrlDomain.endsWith(".$targetCleanDomain") || targetCleanDomain.endsWith(".$entryUrlDomain")) {
                        bestScore = maxOf(bestScore, 85)
                    }
                }
            }

            val baseDomainName = targetCleanDomain.substringBefore('.')
            if (baseDomainName.length > 2 && entryTitleClean.isNotEmpty()) {
                if (entryTitleClean == baseDomainName) {
                    bestScore = maxOf(bestScore, 75)
                } else if (entryTitleClean.contains(baseDomainName) ||
                    (entryTitleClean.length >= 4 && baseDomainName.contains(entryTitleClean))
                ) {
                    bestScore = maxOf(bestScore, 50)
                }
            }
        }

        // 2. Android Package Token Matching
        for (token in packageTokens) {
            if (entryTitleClean.isNotEmpty()) {
                if (entryTitleClean == token) {
                    bestScore = maxOf(bestScore, 80)
                } else if (entryTitleClean.contains(token) ||
                    (entryTitleClean.length >= 4 && token.contains(entryTitleClean))
                ) {
                    bestScore = maxOf(bestScore, 60)
                }
            }

            for (entryUrlDomain in entryUrlDomains) {
                val baseEntryDomain = entryUrlDomain.substringBefore('.')
                if (baseEntryDomain == token || entryUrlDomain.contains(token)) {
                    bestScore = maxOf(bestScore, 70)
                }
            }
        }

        return bestScore
    }

    /**
     * Classifies whether filling [entry] into the given autofill context is explicitly verified
     * or only an unverified heuristic package-token guess for a native Android app (Phishing Guard).
     *
     * Verified contexts:
     * - Any trusted browser request carrying a webDomain (matched against web URLs/domains)
     * - An entry where any configured URL is explicitly `androidapp://<packageName>`
     * - An explicit user-approved `(entryId|packageName)` trust link in [trustedAppLinks]
     */
    fun classifyMatchTrust(
        entry: PasswordEntry,
        webDomain: String?,
        packageName: String?,
        trustedAppLinks: Set<String> = emptySet()
    ): MatchTrustLevel {
        if (!webDomain.isNullOrBlank()) {
            return MatchTrustLevel.VERIFIED
        }
        val cleanPkg = packageName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: return MatchTrustLevel.UNVERIFIED_APP_HEURISTIC

        if (entry.allUrls.any { extractAndroidAppPackage(it) == cleanPkg }) {
            return MatchTrustLevel.VERIFIED
        }
        if ("${entry.id}|$cleanPkg" in trustedAppLinks) {
            return MatchTrustLevel.VERIFIED
        }
        return MatchTrustLevel.UNVERIFIED_APP_HEURISTIC
    }

    /**
     * Finds and ranks matching fillable credentials alongside their [MatchTrustLevel].
     * Verified matches are always prioritized ahead of unverified native-app heuristic matches.
     */
    fun findMatchesWithTrust(
        entries: List<PasswordEntry>,
        webDomain: String?,
        packageName: String?,
        trustedAppLinks: Set<String> = emptySet()
    ): List<MatchedCredential> {
        val isTrustedBrowserWithoutDomain =
            webDomain.isNullOrBlank() &&
                !packageName.isNullOrBlank() &&
                packageName in TRUSTED_BROWSER_PACKAGES

        val packageTokens = if (isTrustedBrowserWithoutDomain) {
            emptyList()
        } else {
            packageName?.let { extractPackageTokens(it) } ?: emptyList()
        }

        val targetPackageForExactMatch = if (isTrustedBrowserWithoutDomain) null else packageName

        if (webDomain.isNullOrBlank() && packageTokens.isEmpty() && targetPackageForExactMatch.isNullOrBlank()) {
            return emptyList()
        }

        return entries
            .asSequence()
            .filter { isFillableCredential(it) }
            .mapNotNull { entry ->
                val trust = classifyMatchTrust(
                    entry = entry,
                    webDomain = webDomain,
                    packageName = targetPackageForExactMatch,
                    trustedAppLinks = trustedAppLinks
                )
                val baseScore = scoreEntry(
                    entry = entry,
                    webDomain = webDomain,
                    packageTokens = packageTokens,
                    packageName = targetPackageForExactMatch
                )
                val finalScore = if (trust == MatchTrustLevel.VERIFIED && baseScore == 0 &&
                    targetPackageForExactMatch != null && "${entry.id}|${targetPackageForExactMatch.trim().lowercase(Locale.ROOT)}" in trustedAppLinks
                ) {
                    100
                } else {
                    baseScore
                }
                if (finalScore > 0) MatchedCredential(entry, finalScore, trust) else null
            }
            .sortedWith(
                compareByDescending<MatchedCredential> { it.trustLevel == MatchTrustLevel.VERIFIED }
                    .thenByDescending { it.score }
                    .thenByDescending { it.entry.updatedAt }
            )
            .toList()
    }

    /**
     * Finds and ranks matching fillable credentials for an autofill or Credential Manager request.
     * Avoids matching against raw browser package tokens when no webDomain was provided.
     */
    fun findMatches(
        entries: List<PasswordEntry>,
        webDomain: String?,
        packageName: String?,
        trustedAppLinks: Set<String> = emptySet()
    ): List<PasswordEntry> {
        return findMatchesWithTrust(entries, webDomain, packageName, trustedAppLinks)
            .map { it.entry }
    }
}
