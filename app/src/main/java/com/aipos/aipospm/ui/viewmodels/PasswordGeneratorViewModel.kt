package com.aipos.aipospm.ui.viewmodels

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.GeneratorMode
import com.aipos.aipospm.security.GeneratorPreferences
import com.aipos.aipospm.security.PassphraseWordCheck
import com.aipos.aipospm.security.PassphraseWordlistLoader
import com.aipos.aipospm.security.PasswordBreachChecker
import com.aipos.aipospm.security.PasswordGeneratorEngine
import com.aipos.aipospm.security.PasswordRobustness
import com.aipos.aipospm.security.PasswordStrengthEvaluator
import com.aipos.aipospm.security.SeparatorPreset
import com.aipos.aipospm.security.WordlistData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class GeneratorUiState(
    val mode: GeneratorMode = GeneratorMode.PASSWORD,
    val generatedPassword: String = "",
    val length: Int = PasswordGeneratorEngine.DEFAULT_PASSWORD_LENGTH,
    val useUppercase: Boolean = true,
    val useLowercase: Boolean = true,
    val useDigits: Boolean = true,
    val useSymbols: Boolean = true,
    val excludedChars: String = "",
    val passwordSeparatorPreset: SeparatorPreset = SeparatorPreset.NONE,
    val passwordCustomSeparator: String = "",
    val passwordGroupSize: Int = PasswordGeneratorEngine.DEFAULT_GROUP_SIZE,
    val wordCount: Int = PasswordGeneratorEngine.DEFAULT_WORD_COUNT,
    val capitalizeWords: Boolean = true,
    val includeNumber: Boolean = false,
    val passphraseSeparatorPreset: SeparatorPreset = SeparatorPreset.DASH,
    val passphraseCustomSeparator: String = "",
    val isManuallyEdited: Boolean = false,
    val strength: PasswordStrength = PasswordStrength.NONE,
    val robustness: PasswordRobustness = PasswordRobustness(),
    val wordChecks: List<PassphraseWordCheck> = emptyList(),
    val poolWarning: String? = null,
    val wordlistSize: Int = PassphraseWordlistLoader.FALLBACK_DATA.words.size,
    val history: List<String> = emptyList()
)

class PasswordGeneratorViewModel(application: Application) : AndroidViewModel(application) {

    private val vaultPrefs = VaultPreferencesManager.getInstance(application)

    private val _uiState = MutableStateFlow(loadInitialUiState())
    val uiState: StateFlow<GeneratorUiState> = _uiState.asStateFlow()

    private fun loadInitialUiState(): GeneratorUiState {
        val saved = vaultPrefs.getGeneratorPreferences()
        return GeneratorUiState(
            mode = saved.mode,
            length = saved.length,
            useUppercase = saved.useUppercase,
            useLowercase = saved.useLowercase,
            useDigits = saved.useDigits,
            useSymbols = saved.useSymbols,
            excludedChars = saved.excludedChars,
            passwordSeparatorPreset = saved.passwordSeparatorPreset,
            passwordCustomSeparator = saved.passwordCustomSeparator,
            passwordGroupSize = saved.passwordGroupSize,
            wordCount = saved.wordCount,
            capitalizeWords = saved.capitalizeWords,
            includeNumber = saved.includeNumber,
            passphraseSeparatorPreset = saved.passphraseSeparatorPreset,
            passphraseCustomSeparator = saved.passphraseCustomSeparator
        )
    }

    private fun persistGeneratorPreferences(state: GeneratorUiState) {
        vaultPrefs.saveGeneratorPreferences(
            GeneratorPreferences(
                mode = state.mode,
                length = state.length,
                useUppercase = state.useUppercase,
                useLowercase = state.useLowercase,
                useDigits = state.useDigits,
                useSymbols = state.useSymbols,
                excludedChars = state.excludedChars,
                passwordSeparatorPreset = state.passwordSeparatorPreset,
                passwordCustomSeparator = state.passwordCustomSeparator,
                passwordGroupSize = state.passwordGroupSize,
                wordCount = state.wordCount,
                capitalizeWords = state.capitalizeWords,
                includeNumber = state.includeNumber,
                passphraseSeparatorPreset = state.passphraseSeparatorPreset,
                passphraseCustomSeparator = state.passphraseCustomSeparator
            )
        )
    }

    // In-memory handoff channel (avoids serializing plaintext passwords to SavedStateHandle/Bundle)
    private val _pendingGeneratedPassword = MutableStateFlow<String?>(null)
    val pendingGeneratedPassword: StateFlow<String?> = _pendingGeneratedPassword.asStateFlow()

    @Volatile
    private var wordlistData: WordlistData = PassphraseWordlistLoader.getCachedOrFallback()

    init {
        generatePassword()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                PasswordBreachChecker.init(application)
                PassphraseWordlistLoader.load(application)
            }
            wordlistData = loaded
            val current = _uiState.value
            if (current.mode == GeneratorMode.PASSPHRASE) {
                if (current.isManuallyEdited) {
                    applyManualEditEvaluation(current.copy(wordlistSize = loaded.words.size), current.generatedPassword)
                } else {
                    _uiState.value = current.copy(wordlistSize = loaded.words.size)
                    generatePassword()
                }
            } else {
                _uiState.value = current.copy(wordlistSize = loaded.words.size)
            }
        }
    }

    fun selectGeneratedPassword(password: String) {
        _pendingGeneratedPassword.value = password
    }

    fun consumePendingGeneratedPassword() {
        _pendingGeneratedPassword.value = null
    }

    fun clearHistory() {
        _pendingGeneratedPassword.value = null
        _uiState.value = _uiState.value.copy(history = emptyList())
    }

    fun recordCurrentPasswordInHistory() {
        val current = _uiState.value.generatedPassword
        if (current.isNotEmpty() && !_uiState.value.history.contains(current)) {
            _uiState.value = _uiState.value.copy(
                history = (listOf(current) + _uiState.value.history).take(10)
            )
        }
    }

    fun setMode(mode: GeneratorMode) {
        if (_uiState.value.mode == mode) return
        val updated = _uiState.value.copy(mode = mode, isManuallyEdited = false, poolWarning = null)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun updateLength(length: Int) {
        val clamped = length.coerceIn(
            PasswordGeneratorEngine.MIN_PASSWORD_LENGTH,
            PasswordGeneratorEngine.MAX_PASSWORD_LENGTH
        )
        val updated = _uiState.value.copy(length = clamped)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun toggleUppercase(enabled: Boolean) {
        if (!enabled && !hasOtherCharSets(uppercase = false)) return
        val updated = _uiState.value.copy(useUppercase = enabled)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun toggleLowercase(enabled: Boolean) {
        if (!enabled && !hasOtherCharSets(lowercase = false)) return
        val updated = _uiState.value.copy(useLowercase = enabled)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun toggleDigits(enabled: Boolean) {
        if (!enabled && !hasOtherCharSets(digits = false)) return
        val updated = _uiState.value.copy(useDigits = enabled)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun toggleSymbols(enabled: Boolean) {
        if (!enabled && !hasOtherCharSets(symbols = false)) return
        val updated = _uiState.value.copy(useSymbols = enabled)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun updateExcludedChars(excluded: String) {
        val cleaned = excluded.filterNot { it == '\n' || it == '\r' }.take(64)
        val updated = _uiState.value.copy(excludedChars = cleaned)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun toggleAmbiguousExclusion() {
        val current = _uiState.value.excludedChars
        val ambiguous = PasswordGeneratorEngine.AMBIGUOUS_CHARS
        val allPresent = ambiguous.all { it in current }
        val updated = if (allPresent) {
            current.filterNot { it in ambiguous }
        } else {
            val missing = ambiguous.filterNot { it in current }
            current + missing
        }
        updateExcludedChars(updated)
    }

    fun setPasswordSeparatorPreset(preset: SeparatorPreset) {
        val updated = _uiState.value.copy(passwordSeparatorPreset = preset)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun updatePasswordCustomSeparator(custom: String) {
        val single = extractSingleSeparatorChar(_uiState.value.passwordCustomSeparator, custom)
        val updated = _uiState.value.copy(passwordCustomSeparator = single)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun updatePasswordGroupSize(size: Int) {
        val clamped = size.coerceIn(
            PasswordGeneratorEngine.MIN_GROUP_SIZE,
            PasswordGeneratorEngine.MAX_GROUP_SIZE
        )
        val updated = _uiState.value.copy(passwordGroupSize = clamped)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun updateWordCount(count: Int) {
        val clamped = count.coerceIn(
            PasswordGeneratorEngine.MIN_WORD_COUNT,
            PasswordGeneratorEngine.MAX_WORD_COUNT
        )
        val updated = _uiState.value.copy(wordCount = clamped)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun toggleCapitalizeWords(enabled: Boolean) {
        val updated = _uiState.value.copy(capitalizeWords = enabled)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun toggleIncludeNumber(enabled: Boolean) {
        val updated = _uiState.value.copy(includeNumber = enabled)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun setPassphraseSeparatorPreset(preset: SeparatorPreset) {
        val updated = _uiState.value.copy(passphraseSeparatorPreset = preset)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    fun updatePassphraseCustomSeparator(custom: String) {
        val single = extractSingleSeparatorChar(_uiState.value.passphraseCustomSeparator, custom)
        val updated = _uiState.value.copy(passphraseCustomSeparator = single)
        _uiState.value = updated
        persistGeneratorPreferences(updated)
        generatePassword()
    }

    /**
     * Handles direct manual edits to the generated password or passphrase (#27 follow-up),
     * live-recalculating robustness entropy and verifying each word against the offline
     * wordlist when in Passphrase mode. Capped at [PasswordGeneratorEngine.MAX_MANUAL_INPUT_LENGTH]
     * characters so accidental huge clipboard pastes cannot stall the UI.
     */
    fun onManualPasswordChanged(newText: String) {
        val cleaned = newText
            .replace("\r", "")
            .replace("\n", "")
            .take(PasswordGeneratorEngine.MAX_MANUAL_INPUT_LENGTH)
        applyManualEditEvaluation(_uiState.value, cleaned)
    }

    private fun extractSingleSeparatorChar(current: String, incoming: String): String {
        val cleaned = incoming.filterNot { it == '\n' || it == '\r' }
        if (cleaned.length <= 1) return cleaned
        // When typing a new character next to an existing 1-char separator, replace immediately
        return if (current.length == 1 && cleaned.length == 2 && cleaned.startsWith(current)) {
            cleaned.last().toString()
        } else {
            cleaned.take(1)
        }
    }

    private fun applyManualEditEvaluation(baseState: GeneratorUiState, newText: String) {
        val app = getApplication<Application>()
        val isBreached = newText.isNotBlank() && PasswordBreachChecker.isPasswordBreached(app, newText)
        val strength = PasswordStrengthEvaluator.evaluate(newText)

        if (baseState.mode == GeneratorMode.PASSPHRASE) {
            val activeSep = PasswordGeneratorEngine.resolveSeparator(
                baseState.passphraseSeparatorPreset,
                baseState.passphraseCustomSeparator
            )
            val data = wordlistData
            val checks = PasswordGeneratorEngine.analyzePassphraseWords(
                input = newText,
                separator = activeSep,
                wordSet = data.wordSet
            )
            val robustness = PasswordGeneratorEngine.evaluateManualPassphraseRobustness(
                input = newText,
                wordChecks = checks,
                wordlistSize = data.words.size,
                isBreached = isBreached
            )
            _uiState.value = baseState.copy(
                generatedPassword = newText,
                isManuallyEdited = true,
                strength = strength,
                robustness = robustness,
                wordChecks = checks,
                poolWarning = null
            )
        } else {
            val robustness = PasswordGeneratorEngine.evaluateManualPasswordRobustness(
                password = newText,
                isBreached = isBreached
            )
            _uiState.value = baseState.copy(
                generatedPassword = newText,
                isManuallyEdited = true,
                strength = strength,
                robustness = robustness,
                wordChecks = emptyList(),
                poolWarning = null
            )
        }
    }

    fun generatePassword(): String {
        val state = _uiState.value
        val app = getApplication<Application>()

        return if (state.mode == GeneratorMode.PASSPHRASE) {
            val data = wordlistData
            val activeSep = PasswordGeneratorEngine.resolveSeparator(
                state.passphraseSeparatorPreset,
                state.passphraseCustomSeparator
            )
            val phrase = PasswordGeneratorEngine.generatePassphrase(
                words = data.words,
                wordCount = state.wordCount,
                separator = activeSep,
                capitalizeWords = state.capitalizeWords,
                includeNumber = state.includeNumber
            )
            val checks = PasswordGeneratorEngine.analyzePassphraseWords(
                input = phrase,
                separator = activeSep,
                wordSet = data.wordSet
            )
            val robustness = PasswordGeneratorEngine.evaluateGeneratedPassphraseRobustness(
                wordCount = state.wordCount,
                wordlistSize = data.words.size,
                includeNumber = state.includeNumber,
                isBreached = false
            )
            val strength = PasswordStrengthEvaluator.evaluate(phrase)
            _uiState.value = state.copy(
                generatedPassword = phrase,
                isManuallyEdited = false,
                strength = strength,
                robustness = robustness,
                wordChecks = checks,
                poolWarning = null,
                wordlistSize = data.words.size
            )
            phrase
        } else {
            val activeSep = PasswordGeneratorEngine.resolveSeparator(
                state.passwordSeparatorPreset,
                state.passwordCustomSeparator
            )
            val result = PasswordGeneratorEngine.generatePassword(
                length = state.length,
                useUppercase = state.useUppercase,
                useLowercase = state.useLowercase,
                useDigits = state.useDigits,
                useSymbols = state.useSymbols,
                excludedChars = state.excludedChars,
                separator = activeSep,
                groupSize = state.passwordGroupSize
            )
            val isBreached = result.value.isNotEmpty() &&
                PasswordBreachChecker.isPasswordBreached(app, result.value)
            val robustness = PasswordGeneratorEngine.evaluateGeneratedPasswordRobustness(
                rawCharCount = result.rawCharCount,
                effectivePoolSize = result.effectivePoolSize,
                isBreached = isBreached
            )
            val strength = PasswordStrengthEvaluator.evaluate(result.value)
            _uiState.value = state.copy(
                generatedPassword = result.value,
                isManuallyEdited = false,
                strength = strength,
                robustness = robustness,
                wordChecks = emptyList(),
                poolWarning = result.warning
            )
            result.value
        }
    }

    companion object {
        fun generateRandomPassword(
            length: Int = PasswordGeneratorEngine.DEFAULT_PASSWORD_LENGTH,
            useUppercase: Boolean = true,
            useLowercase: Boolean = true,
            useDigits: Boolean = true,
            useSymbols: Boolean = true,
            excludedChars: String = "",
            separator: String = "",
            groupSize: Int = 0
        ): String {
            return PasswordGeneratorEngine.generatePassword(
                length = length,
                useUppercase = useUppercase,
                useLowercase = useLowercase,
                useDigits = useDigits,
                useSymbols = useSymbols,
                excludedChars = excludedChars,
                separator = separator,
                groupSize = groupSize
            ).value
        }
    }

    private fun hasOtherCharSets(
        uppercase: Boolean = _uiState.value.useUppercase,
        lowercase: Boolean = _uiState.value.useLowercase,
        digits: Boolean = _uiState.value.useDigits,
        symbols: Boolean = _uiState.value.useSymbols
    ): Boolean {
        return listOf(uppercase, lowercase, digits, symbols).count { it } >= 1
    }
}
