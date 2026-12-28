package com.aipos.aipospm.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.aipos.aipospm.autofill.AutofillMatcher
import com.aipos.aipospm.security.GeneratorMode
import com.aipos.aipospm.security.GeneratorPreferences
import com.aipos.aipospm.security.PasswordGeneratorEngine
import com.aipos.aipospm.security.SeparatorPreset
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SortOption(val displayName: String) {
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    UPDATED_DESC("Recently Updated"),
    CREATED_DESC("Date Created (Newest)"),
    CREATED_ASC("Date Created (Oldest)"),
    CUSTOM("Custom Order")
}

enum class AppThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@androidx.annotation.Keep
enum class DefaultLandingTab(val tabIndex: Int, val displayName: String) {
    HOME(0, "Home"),
    PASSWORDS(1, "Passwords"),
    API_KEYS(2, "API Keys");

    companion object {
        fun fromNameOrDefault(raw: String?): DefaultLandingTab {
            if (raw.isNullOrBlank()) return HOME
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: HOME
        }
    }
}

/**
 * Manages user sorting preferences, appearance settings, UX toggles, and upgrade-notice tracking.
 */
class VaultPreferencesManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _swipeToDeleteEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_SWIPE_TO_DELETE_ENABLED, DEFAULT_SWIPE_TO_DELETE_ENABLED)
    )
    val swipeToDeleteEnabled: StateFlow<Boolean> = _swipeToDeleteEnabled.asStateFlow()

    private val _autofillSavePromptEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_AUTOFILL_SAVE_PROMPT_ENABLED, DEFAULT_AUTOFILL_SAVE_PROMPT_ENABLED)
    )
    val autofillSavePromptEnabled: StateFlow<Boolean> = _autofillSavePromptEnabled.asStateFlow()

    private val _autofillSaveExceptions = MutableStateFlow(readAutofillSaveExceptions())
    val autofillSaveExceptions: StateFlow<Set<String>> = _autofillSaveExceptions.asStateFlow()

    private val _trustedAutofillAppLinks = MutableStateFlow(readTrustedAutofillAppLinks())
    val trustedAutofillAppLinks: StateFlow<Set<String>> = _trustedAutofillAppLinks.asStateFlow()

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColorEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_DYNAMIC_COLOR_ENABLED, DEFAULT_DYNAMIC_COLOR_ENABLED)
    )
    val dynamicColorEnabled: StateFlow<Boolean> = _dynamicColorEnabled.asStateFlow()

    private val _startupSplashEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_STARTUP_SPLASH_ENABLED, DEFAULT_STARTUP_SPLASH_ENABLED)
    )
    val startupSplashEnabled: StateFlow<Boolean> = _startupSplashEnabled.asStateFlow()

    private val _defaultLandingTab = MutableStateFlow(readDefaultLandingTab())
    val defaultLandingTab: StateFlow<DefaultLandingTab> = _defaultLandingTab.asStateFlow()

    private val _appIconPreset = MutableStateFlow(readAppIconPreset())
    val appIconPreset: StateFlow<AppIconPreset> = _appIconPreset.asStateFlow()

    companion object {
        private const val PREFS_NAME = "aipos_vault_prefs"
        private const val KEY_PASSWORD_SORT_OPTION = "password_sort_option"
        private const val KEY_API_KEY_SORT_OPTION = "api_key_sort_option"
        private const val KEY_PASSWORD_PIN_FAVORITES = "password_pin_favorites"
        private const val KEY_API_KEY_PIN_FAVORITES = "api_key_pin_favorites"
        private const val KEY_HAS_SEEDED_CATEGORY_PRESETS = "has_seeded_category_presets"
        private const val KEY_SWIPE_TO_DELETE_ENABLED = "swipe_to_delete_enabled"
        private const val KEY_AUTOFILL_SAVE_PROMPT_ENABLED = "autofill_save_prompt_enabled"
        private const val KEY_AUTOFILL_SAVE_EXCEPTIONS = "autofill_save_prompt_exceptions"
        private const val KEY_TRUSTED_AUTOFILL_APP_LINKS = "trusted_autofill_app_links"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_DYNAMIC_COLOR_ENABLED = "dynamic_color_enabled"
        private const val KEY_STARTUP_SPLASH_ENABLED = "startup_splash_enabled"
        private const val KEY_DEFAULT_LANDING_TAB = "default_landing_tab"
        private const val KEY_APP_ICON_PRESET = "app_icon_preset"
        private const val KEY_GEN_MODE = "gen_mode"
        private const val KEY_GEN_LENGTH = "gen_length"
        private const val KEY_GEN_UPPERCASE = "gen_uppercase"
        private const val KEY_GEN_LOWERCASE = "gen_lowercase"
        private const val KEY_GEN_DIGITS = "gen_digits"
        private const val KEY_GEN_SYMBOLS = "gen_symbols"
        private const val KEY_GEN_EXCLUDED_CHARS = "gen_excluded_chars"
        private const val KEY_GEN_PWD_SEP_PRESET = "gen_pwd_sep_preset"
        private const val KEY_GEN_PWD_CUSTOM_SEP = "gen_pwd_custom_sep"
        private const val KEY_GEN_PWD_GROUP_SIZE = "gen_pwd_group_size"
        private const val KEY_GEN_WORD_COUNT = "gen_word_count"
        private const val KEY_GEN_CAPITALIZE_WORDS = "gen_capitalize_words"
        private const val KEY_GEN_INCLUDE_NUMBER = "gen_include_number"
        private const val KEY_GEN_PHRASE_SEP_PRESET = "gen_phrase_sep_preset"
        private const val KEY_GEN_PHRASE_CUSTOM_SEP = "gen_phrase_custom_sep"

        const val DEFAULT_SWIPE_TO_DELETE_ENABLED = false
        const val DEFAULT_AUTOFILL_SAVE_PROMPT_ENABLED = true
        const val DEFAULT_DYNAMIC_COLOR_ENABLED = true
        const val DEFAULT_STARTUP_SPLASH_ENABLED = true

        @Volatile
        private var instance: VaultPreferencesManager? = null

        fun getInstance(context: Context): VaultPreferencesManager {
            return instance ?: synchronized(this) {
                instance ?: VaultPreferencesManager(context.applicationContext).also { instance = it }
            }
        }

        /**
         * Returns true when an existing vault has been upgraded to a newer versionCode
         * than the last acknowledged release notes version.
         */
        fun shouldShowWhatsNew(lastSeenVersionCode: Int, currentVersionCode: Int): Boolean {
            return currentVersionCode > 0 && lastSeenVersionCode < currentVersionCode
        }

        /**
         * Safely resolves the installed app's (versionCode, versionName) pair.
         */
        fun resolveAppVersionInfo(
            context: Context,
            fallbackVersionCode: Int = 28,
            fallbackVersionName: String = "1.9.0-beta.1"
        ): Pair<Int, String> {
            return try {
                val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode.toInt()
                } else {
                    @Suppress("DEPRECATION")
                    pkgInfo.versionCode
                }
                val name = pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: fallbackVersionName
                code to name
            } catch (_: Exception) {
                fallbackVersionCode to fallbackVersionName
            }
        }

        /**
         * Normalizes a web domain or Android package into a canonical Save Prompt Exception key.
         * Web domains are stored as clean lowercase domains (e.g. `amazon.de`); native Android
         * apps are stored as `androidapp://<package>`.
         */
        fun normalizeSaveExceptionOrigin(
            webDomain: String?,
            packageName: String?
        ): String? {
            if (!webDomain.isNullOrBlank()) {
                val cleaned = AutofillMatcher.extractCleanDomain(webDomain)
                    .ifBlank { webDomain.trim().lowercase(Locale.ROOT) }
                return cleaned.takeIf { it.isNotBlank() }
            }
            if (!packageName.isNullOrBlank()) {
                val cleanPkg = packageName.trim().lowercase(Locale.ROOT)
                return if (cleanPkg.isNotBlank()) "androidapp://$cleanPkg" else null
            }
            return null
        }

        /**
         * Normalizes and validates user-typed input from the Save Prompt Exceptions Settings dialog.
         * Rejects malformed schemes (e.g. "https://"), whitespace, and bare single-label TLDs
         * (e.g. "de" or "com") that would otherwise match every domain ending in that TLD.
         */
        fun normalizeManualSaveException(rawInput: String): String? {
            val trimmed = rawInput.trim().lowercase(Locale.ROOT)
            if (trimmed.isBlank() || trimmed.any { it.isWhitespace() }) return null
            if (trimmed.startsWith("androidapp://")) {
                val pkg = trimmed.removePrefix("androidapp://").trim().trimEnd('/')
                return if (isValidDotSeparatedIdentifier(pkg)) "androidapp://$pkg" else null
            }
            val cleaned = AutofillMatcher.extractCleanDomain(trimmed)
            if (cleaned.isBlank() || cleaned.contains("://") || cleaned.any { it.isWhitespace() }) {
                return null
            }
            return if (cleaned == "localhost" || isValidDotSeparatedIdentifier(cleaned)) cleaned else null
        }

        private fun isValidDotSeparatedIdentifier(value: String): Boolean {
            if (value.length < 3 || !value.contains('.') || value.startsWith('.') || value.endsWith('.') || value.contains("..")) {
                return false
            }
            return value.all { ch -> ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_' }
        }

        fun buildTrustedAppLinkKey(entryId: Int, packageName: String): String? {
            if (entryId <= 0) return null
            val cleanPkg = packageName.trim().lowercase(Locale.ROOT)
            if (!isValidDotSeparatedIdentifier(cleanPkg)) return null
            return "$entryId|$cleanPkg"
        }

        fun parseTrustedAppLinkKey(linkKey: String): Pair<Int, String>? {
            val sep = linkKey.indexOf('|')
            if (sep <= 0 || sep >= linkKey.lastIndex) return null
            val id = linkKey.substring(0, sep).toIntOrNull()?.takeIf { it > 0 } ?: return null
            val pkg = linkKey.substring(sep + 1).trim().lowercase(Locale.ROOT)
            if (!isValidDotSeparatedIdentifier(pkg)) return null
            return id to pkg
        }

        /**
         * Checks whether a given webDomain / packageName matches any configured Save Prompt Exception.
         * Matches exact domain, subdomains of an excluded domain (e.g. `ap.amazon.de` -> `amazon.de`),
         * and native Android packages (either `androidapp://<pkg>` or bare `<pkg>`).
         */
        fun isOriginInSaveExceptions(
            webDomain: String?,
            packageName: String?,
            exceptions: Set<String>
        ): Boolean {
            if (exceptions.isEmpty()) return false
            if (!webDomain.isNullOrBlank()) {
                val rawHost = webDomain.trim().lowercase(Locale.ROOT)
                val cleanDomain = AutofillMatcher.extractCleanDomain(rawHost).ifBlank { rawHost }
                for (ex in exceptions) {
                    if (ex.startsWith("androidapp://")) continue
                    if (cleanDomain == ex || rawHost == ex ||
                        cleanDomain.endsWith(".$ex") || rawHost.endsWith(".$ex")
                    ) {
                        return true
                    }
                }
                return false
            }
            if (!packageName.isNullOrBlank()) {
                val cleanPkg = packageName.trim().lowercase(Locale.ROOT)
                return ("androidapp://$cleanPkg" in exceptions) || (cleanPkg in exceptions)
            }
            return false
        }
    }

    fun getPasswordSortOption(): SortOption {
        val name = prefs.getString(KEY_PASSWORD_SORT_OPTION, SortOption.UPDATED_DESC.name)
        return try {
            SortOption.valueOf(name ?: SortOption.UPDATED_DESC.name)
        } catch (_: Exception) {
            SortOption.UPDATED_DESC
        }
    }

    fun setPasswordSortOption(option: SortOption) {
        prefs.edit().putString(KEY_PASSWORD_SORT_OPTION, option.name).apply()
    }

    fun getPasswordPinFavorites(): Boolean {
        return prefs.getBoolean(KEY_PASSWORD_PIN_FAVORITES, false)
    }

    fun setPasswordPinFavorites(pin: Boolean) {
        prefs.edit().putBoolean(KEY_PASSWORD_PIN_FAVORITES, pin).apply()
    }

    fun getApiKeySortOption(): SortOption {
        val name = prefs.getString(KEY_API_KEY_SORT_OPTION, SortOption.UPDATED_DESC.name)
        return try {
            SortOption.valueOf(name ?: SortOption.UPDATED_DESC.name)
        } catch (_: Exception) {
            SortOption.UPDATED_DESC
        }
    }

    fun setApiKeySortOption(option: SortOption) {
        prefs.edit().putString(KEY_API_KEY_SORT_OPTION, option.name).apply()
    }

    fun getApiKeyPinFavorites(): Boolean {
        return prefs.getBoolean(KEY_API_KEY_PIN_FAVORITES, false)
    }

    fun setApiKeyPinFavorites(pin: Boolean) {
        prefs.edit().putBoolean(KEY_API_KEY_PIN_FAVORITES, pin).apply()
    }

    fun hasSeededCategoryPresets(): Boolean {
        return prefs.getBoolean(KEY_HAS_SEEDED_CATEGORY_PRESETS, false)
    }

    fun setHasSeededCategoryPresets(seeded: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_SEEDED_CATEGORY_PRESETS, seeded).apply()
    }

    fun isSwipeToDeleteEnabled(): Boolean {
        return prefs.getBoolean(KEY_SWIPE_TO_DELETE_ENABLED, DEFAULT_SWIPE_TO_DELETE_ENABLED)
    }

    fun setSwipeToDeleteEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SWIPE_TO_DELETE_ENABLED, enabled).apply()
        _swipeToDeleteEnabled.value = enabled
    }

    fun isAutofillSavePromptEnabled(): Boolean {
        return prefs.getBoolean(KEY_AUTOFILL_SAVE_PROMPT_ENABLED, DEFAULT_AUTOFILL_SAVE_PROMPT_ENABLED)
    }

    fun setAutofillSavePromptEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTOFILL_SAVE_PROMPT_ENABLED, enabled).apply()
        _autofillSavePromptEnabled.value = enabled
    }

    private fun readAutofillSaveExceptions(): Set<String> {
        // Always copy the Set returned by SharedPreferences to avoid mutating internal state
        return prefs.getStringSet(KEY_AUTOFILL_SAVE_EXCEPTIONS, emptySet())
            ?.mapNotNull { it?.trim()?.lowercase(Locale.ROOT)?.takeIf(String::isNotBlank) }
            ?.toSet()
            ?: emptySet()
    }

    fun getAutofillSaveExceptions(): Set<String> = readAutofillSaveExceptions()

    fun isAutofillSaveExcepted(webDomain: String?, packageName: String?): Boolean {
        return isOriginInSaveExceptions(webDomain, packageName, readAutofillSaveExceptions())
    }

    fun addAutofillSaveException(origin: String): Boolean {
        val normalized = normalizeManualSaveException(origin) ?: return false
        val updated = readAutofillSaveExceptions() + normalized
        prefs.edit().putStringSet(KEY_AUTOFILL_SAVE_EXCEPTIONS, updated.toSet()).apply()
        _autofillSaveExceptions.value = updated
        return true
    }

    fun removeAutofillSaveException(origin: String) {
        val updated = readAutofillSaveExceptions() - origin
        prefs.edit().putStringSet(KEY_AUTOFILL_SAVE_EXCEPTIONS, updated.toSet()).apply()
        _autofillSaveExceptions.value = updated
    }

    fun setAutofillSaveExceptions(origins: Set<String>) {
        val normalized = origins.mapNotNull { normalizeManualSaveException(it) }.toSet()
        prefs.edit().putStringSet(KEY_AUTOFILL_SAVE_EXCEPTIONS, normalized).apply()
        _autofillSaveExceptions.value = normalized
    }

    private fun readTrustedAutofillAppLinks(): Set<String> {
        return prefs.getStringSet(KEY_TRUSTED_AUTOFILL_APP_LINKS, emptySet())
            ?.mapNotNull { raw ->
                val parsed = parseTrustedAppLinkKey(raw ?: "") ?: return@mapNotNull null
                "${parsed.first}|${parsed.second}"
            }
            ?.toSet()
            ?: emptySet()
    }

    fun getTrustedAutofillAppLinks(): Set<String> = readTrustedAutofillAppLinks()

    fun addTrustedAutofillAppLink(entryId: Int, packageName: String): Boolean {
        val key = buildTrustedAppLinkKey(entryId, packageName) ?: return false
        val updated = readTrustedAutofillAppLinks() + key
        prefs.edit().putStringSet(KEY_TRUSTED_AUTOFILL_APP_LINKS, updated.toSet()).apply()
        _trustedAutofillAppLinks.value = updated
        return true
    }

    fun removeTrustedAutofillAppLink(linkKey: String) {
        val updated = readTrustedAutofillAppLinks() - linkKey
        prefs.edit().putStringSet(KEY_TRUSTED_AUTOFILL_APP_LINKS, updated.toSet()).apply()
        _trustedAutofillAppLinks.value = updated
    }

    fun setTrustedAutofillAppLinks(links: Set<String>) {
        val normalized = links.mapNotNull { raw ->
            val parsed = parseTrustedAppLinkKey(raw) ?: return@mapNotNull null
            "${parsed.first}|${parsed.second}"
        }.toSet()
        prefs.edit().putStringSet(KEY_TRUSTED_AUTOFILL_APP_LINKS, normalized).apply()
        _trustedAutofillAppLinks.value = normalized
    }

    fun getLastSeenVersionCode(): Int {
        return prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, -1)
    }

    fun setLastSeenVersionCode(versionCode: Int) {
        prefs.edit().putInt(KEY_LAST_SEEN_VERSION_CODE, versionCode).apply()
    }

    private fun readThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        return runCatching { AppThemeMode.valueOf(raw ?: AppThemeMode.SYSTEM.name) }
            .getOrDefault(AppThemeMode.SYSTEM)
    }

    fun getThemeMode(): AppThemeMode = readThemeMode()

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun isDynamicColorEnabled(): Boolean {
        return prefs.getBoolean(KEY_DYNAMIC_COLOR_ENABLED, DEFAULT_DYNAMIC_COLOR_ENABLED)
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR_ENABLED, enabled).apply()
        _dynamicColorEnabled.value = enabled
    }

    fun isStartupSplashEnabled(): Boolean {
        return prefs.getBoolean(KEY_STARTUP_SPLASH_ENABLED, DEFAULT_STARTUP_SPLASH_ENABLED)
    }

    fun setStartupSplashEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STARTUP_SPLASH_ENABLED, enabled).apply()
        _startupSplashEnabled.value = enabled
    }

    private fun readDefaultLandingTab(): DefaultLandingTab {
        return DefaultLandingTab.fromNameOrDefault(prefs.getString(KEY_DEFAULT_LANDING_TAB, DefaultLandingTab.HOME.name))
    }

    fun getDefaultLandingTab(): DefaultLandingTab = readDefaultLandingTab()

    fun setDefaultLandingTab(tab: DefaultLandingTab) {
        prefs.edit().putString(KEY_DEFAULT_LANDING_TAB, tab.name).apply()
        _defaultLandingTab.value = tab
    }

    private fun readAppIconPreset(): AppIconPreset {
        return AppIconPreset.fromNameOrDefault(prefs.getString(KEY_APP_ICON_PRESET, AppIconPreset.CLASSIC_BLACK.name))
    }

    fun getAppIconPreset(): AppIconPreset = readAppIconPreset()

    fun setAppIconPreset(preset: AppIconPreset) {
        prefs.edit().putString(KEY_APP_ICON_PRESET, preset.name).apply()
        _appIconPreset.value = preset
    }

    fun getGeneratorPreferences(): GeneratorPreferences {
        val mode = runCatching {
            GeneratorMode.valueOf(prefs.getString(KEY_GEN_MODE, GeneratorMode.PASSWORD.name) ?: GeneratorMode.PASSWORD.name)
        }.getOrDefault(GeneratorMode.PASSWORD)
        val length = prefs.getInt(KEY_GEN_LENGTH, PasswordGeneratorEngine.DEFAULT_PASSWORD_LENGTH)
            .coerceIn(PasswordGeneratorEngine.MIN_PASSWORD_LENGTH, PasswordGeneratorEngine.MAX_PASSWORD_LENGTH)
        var upper = prefs.getBoolean(KEY_GEN_UPPERCASE, true)
        val lower = prefs.getBoolean(KEY_GEN_LOWERCASE, true)
        val digits = prefs.getBoolean(KEY_GEN_DIGITS, true)
        val symbols = prefs.getBoolean(KEY_GEN_SYMBOLS, true)
        if (!upper && !lower && !digits && !symbols) {
            upper = true
        }
        val excludedChars = (prefs.getString(KEY_GEN_EXCLUDED_CHARS, "") ?: "")
            .filterNot { it == '\n' || it == '\r' }
            .take(64)
        val pwdSepPreset = runCatching {
            SeparatorPreset.valueOf(prefs.getString(KEY_GEN_PWD_SEP_PRESET, SeparatorPreset.NONE.name) ?: SeparatorPreset.NONE.name)
        }.getOrDefault(SeparatorPreset.NONE)
        val pwdCustomSep = (prefs.getString(KEY_GEN_PWD_CUSTOM_SEP, "") ?: "")
            .filterNot { it == '\n' || it == '\r' }
            .take(1)
        val pwdGroupSize = prefs.getInt(KEY_GEN_PWD_GROUP_SIZE, PasswordGeneratorEngine.DEFAULT_GROUP_SIZE)
            .coerceIn(PasswordGeneratorEngine.MIN_GROUP_SIZE, PasswordGeneratorEngine.MAX_GROUP_SIZE)
        val wordCount = prefs.getInt(KEY_GEN_WORD_COUNT, PasswordGeneratorEngine.DEFAULT_WORD_COUNT)
            .coerceIn(PasswordGeneratorEngine.MIN_WORD_COUNT, PasswordGeneratorEngine.MAX_WORD_COUNT)
        val capitalizeWords = prefs.getBoolean(KEY_GEN_CAPITALIZE_WORDS, true)
        val includeNumber = prefs.getBoolean(KEY_GEN_INCLUDE_NUMBER, false)
        val phraseSepPreset = runCatching {
            SeparatorPreset.valueOf(prefs.getString(KEY_GEN_PHRASE_SEP_PRESET, SeparatorPreset.DASH.name) ?: SeparatorPreset.DASH.name)
        }.getOrDefault(SeparatorPreset.DASH)
        val phraseCustomSep = (prefs.getString(KEY_GEN_PHRASE_CUSTOM_SEP, "") ?: "")
            .filterNot { it == '\n' || it == '\r' }
            .take(1)

        return GeneratorPreferences(
            mode = mode,
            length = length,
            useUppercase = upper,
            useLowercase = lower,
            useDigits = digits,
            useSymbols = symbols,
            excludedChars = excludedChars,
            passwordSeparatorPreset = pwdSepPreset,
            passwordCustomSeparator = pwdCustomSep,
            passwordGroupSize = pwdGroupSize,
            wordCount = wordCount,
            capitalizeWords = capitalizeWords,
            includeNumber = includeNumber,
            passphraseSeparatorPreset = phraseSepPreset,
            passphraseCustomSeparator = phraseCustomSep
        )
    }

    fun saveGeneratorPreferences(config: GeneratorPreferences) {
        prefs.edit()
            .putString(KEY_GEN_MODE, config.mode.name)
            .putInt(
                KEY_GEN_LENGTH,
                config.length.coerceIn(PasswordGeneratorEngine.MIN_PASSWORD_LENGTH, PasswordGeneratorEngine.MAX_PASSWORD_LENGTH)
            )
            .putBoolean(KEY_GEN_UPPERCASE, config.useUppercase)
            .putBoolean(KEY_GEN_LOWERCASE, config.useLowercase)
            .putBoolean(KEY_GEN_DIGITS, config.useDigits)
            .putBoolean(KEY_GEN_SYMBOLS, config.useSymbols)
            .putString(KEY_GEN_EXCLUDED_CHARS, config.excludedChars.filterNot { it == '\n' || it == '\r' }.take(64))
            .putString(KEY_GEN_PWD_SEP_PRESET, config.passwordSeparatorPreset.name)
            .putString(KEY_GEN_PWD_CUSTOM_SEP, config.passwordCustomSeparator.filterNot { it == '\n' || it == '\r' }.take(1))
            .putInt(
                KEY_GEN_PWD_GROUP_SIZE,
                config.passwordGroupSize.coerceIn(PasswordGeneratorEngine.MIN_GROUP_SIZE, PasswordGeneratorEngine.MAX_GROUP_SIZE)
            )
            .putInt(
                KEY_GEN_WORD_COUNT,
                config.wordCount.coerceIn(PasswordGeneratorEngine.MIN_WORD_COUNT, PasswordGeneratorEngine.MAX_WORD_COUNT)
            )
            .putBoolean(KEY_GEN_CAPITALIZE_WORDS, config.capitalizeWords)
            .putBoolean(KEY_GEN_INCLUDE_NUMBER, config.includeNumber)
            .putString(KEY_GEN_PHRASE_SEP_PRESET, config.passphraseSeparatorPreset.name)
            .putString(KEY_GEN_PHRASE_CUSTOM_SEP, config.passphraseCustomSeparator.filterNot { it == '\n' || it == '\r' }.take(1))
            .apply()
    }
}
