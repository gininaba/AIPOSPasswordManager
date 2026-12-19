package com.aipos.aipospm.ui.viewmodels

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aipos.aipospm.security.KeyFileCrypto
import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.security.PasswordBreachChecker
import com.aipos.aipospm.security.PasswordStrengthEvaluator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class AuthUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val isMasterPasswordSet: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val isKeyFileEnabled: Boolean = false,
    val keyFileLabel: String? = null,
    val error: String? = null,
    val passwordStrength: PasswordStrength = PasswordStrength.NONE,
    val autoLockTimeout: Int = 5,
    val isPasswordBreached: Boolean = false,
    val isScreenSecurityEnabled: Boolean = true,
    val isProtectLockScreenEnabled: Boolean = true
)

enum class PasswordStrength {
    NONE, WEAK, MEDIUM, STRONG
}

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val MIN_MASTER_PASSWORD_LENGTH = 8
    }

    private val masterPasswordManager = MasterPasswordManager.getInstance(application)

    private val _uiState = MutableStateFlow(
        AuthUiState(
            isMasterPasswordSet = masterPasswordManager.isMasterPasswordSet(),
            isBiometricEnabled = masterPasswordManager.isBiometricEnabled(),
            isKeyFileEnabled = masterPasswordManager.isKeyFileEnabled(),
            keyFileLabel = masterPasswordManager.getKeyFileLabel(),
            autoLockTimeout = masterPasswordManager.getAutoLockTimeout(),
            isScreenSecurityEnabled = masterPasswordManager.isScreenSecurityEnabled(),
            isProtectLockScreenEnabled = masterPasswordManager.isProtectLockScreenEnabled()
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            PasswordBreachChecker.init(application)
        }
    }

    fun setupMasterPassword(
        password: String,
        confirmPassword: String,
        enableBiometric: Boolean = false,
        onError: (String) -> Unit = {},
        onSuccess: (recoveryKey: String) -> Unit = {}
    ) {
        if (_uiState.value.isLoading) {
            onError("Setup already in progress")
            return
        }
        if (password != confirmPassword) {
            val msg = "Passwords do not match"
            _uiState.value = _uiState.value.copy(error = msg)
            onError(msg)
            return
        }
        if (password.length < MIN_MASTER_PASSWORD_LENGTH) {
            val msg = "Password must be at least $MIN_MASTER_PASSWORD_LENGTH characters"
            _uiState.value = _uiState.value.copy(error = msg)
            onError(msg)
            return
        }
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            try {
                val recoveryKey = withContext(Dispatchers.Default) {
                    masterPasswordManager.setMasterPassword(password)
                    if (enableBiometric) {
                        masterPasswordManager.setBiometricEnabled(true)
                    }
                    masterPasswordManager.generateRecoveryKey()
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isMasterPasswordSet = true,
                    isAuthenticated = true,
                    isBiometricEnabled = if (enableBiometric) true else _uiState.value.isBiometricEnabled,
                    error = null
                )
                onSuccess(recoveryKey)
            } catch (e: Exception) {
                val msg = e.message ?: "Failed to initialize master password"
                _uiState.value = _uiState.value.copy(isLoading = false, error = msg)
                onError(msg)
            }
        }
    }

    fun verifyMasterPassword(password: String, onResult: (Boolean) -> Unit = {}) {
        if (_uiState.value.isLoading) return
        if (password.isBlank()) {
            _uiState.value = _uiState.value.copy(error = "Please enter your master password")
            onResult(false)
            return
        }
        val lockoutSec = masterPasswordManager.getRemainingLockoutSeconds()
        if (lockoutSec > 0L) {
            _uiState.value = _uiState.value.copy(error = "Too many attempts. Try again in ${lockoutSec}s.")
            onResult(false)
            return
        }
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                masterPasswordManager.verifyMasterPassword(password)
            }
            _uiState.value = if (result) {
                _uiState.value.copy(isLoading = false, isAuthenticated = true, error = null)
            } else {
                val remaining = masterPasswordManager.getRemainingLockoutSeconds()
                val msg = if (remaining > 0L) {
                    "Too many attempts. Try again in ${remaining}s."
                } else {
                    "Incorrect password"
                }
                _uiState.value.copy(isLoading = false, error = msg)
            }
            onResult(result)
        }
    }

    /**
     * Verifies the master password for in-dialog actions (e.g., viewing the recovery key)
     * without mutating global AuthUiState.error so callers can show inline errors cleanly.
     */
    fun verifyMasterPasswordForAction(
        password: String,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        val lockoutSec = masterPasswordManager.getRemainingLockoutSeconds()
        if (lockoutSec > 0L) {
            onResult(false, "Too many attempts. Try again in ${lockoutSec}s.")
            return
        }
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) {
                masterPasswordManager.verifyMasterPassword(password)
            }
            if (valid) {
                onResult(true, null)
            } else {
                val remaining = masterPasswordManager.getRemainingLockoutSeconds()
                val msg = if (remaining > 0L) {
                    "Too many attempts. Try again in ${remaining}s."
                } else {
                    "Incorrect master password"
                }
                onResult(false, msg)
            }
        }
    }

    /**
     * Verifies an enrolled Local Key File for sensitive in-app actions (e.g., Printable PDF export #31)
     * without mutating global AuthUiState.error.
     */
    fun verifyKeyFileForAction(
        uri: Uri,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        val lockoutSec = masterPasswordManager.getRemainingLockoutSeconds()
        if (lockoutSec > 0L) {
            onResult(false, "Too many attempts. Try again in ${lockoutSec}s.")
            return
        }
        viewModelScope.launch {
            when (val res = masterPasswordManager.verifyKeyFileUri(getApplication<Application>().contentResolver, uri)) {
                is MasterPasswordManager.KeyFileVerifyResult.Success -> onResult(true, null)
                is MasterPasswordManager.KeyFileVerifyResult.Error -> onResult(false, res.message)
            }
        }
    }

    fun onBiometricSuccess() {
        _uiState.value = _uiState.value.copy(isAuthenticated = true, error = null)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        masterPasswordManager.setBiometricEnabled(enabled)
        _uiState.value = _uiState.value.copy(isBiometricEnabled = enabled)
    }

    private fun resolveUriDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Verifies a user-selected local key file without keyboard input (#23).
     */
    fun verifyKeyFile(uri: Uri, onResult: (Boolean) -> Unit = {}) {
        if (_uiState.value.isLoading) return
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            when (val res = masterPasswordManager.verifyKeyFileUri(getApplication<Application>().contentResolver, uri)) {
                is MasterPasswordManager.KeyFileVerifyResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, isAuthenticated = true, error = null)
                    onResult(true)
                }
                is MasterPasswordManager.KeyFileVerifyResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = res.message)
                    onResult(false)
                }
            }
        }
    }

    /**
     * Enrolls an existing local file (e.g. a KeePassDX .keyx file or any local file) as the vault key file.
     */
    fun enrollExistingKeyFile(
        uri: Uri,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        viewModelScope.launch {
            val readResult = withContext(Dispatchers.IO) {
                try {
                    val label = resolveUriDisplayName(uri)
                    val digestRes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        KeyFileCrypto.hashStreamToHex(stream)
                    } ?: Result.failure(IllegalStateException("Could not open the selected file."))
                    digestRes.map { it to label }
                } catch (e: Exception) {
                    Result.failure(IllegalStateException("Could not read file: ${e.message}", e))
                }
            }

            val (digestHex, label) = readResult.getOrElse { err ->
                onResult(false, err.message ?: "Could not enroll key file")
                return@launch
            }

            withContext(Dispatchers.Default) {
                masterPasswordManager.setKeyFile(digestHex, label)
            }
            _uiState.value = _uiState.value.copy(
                isKeyFileEnabled = true,
                keyFileLabel = masterPasswordManager.getKeyFileLabel()
            )
            onResult(true, null)
        }
    }

    /**
     * Generates a fresh 512-bit printable UTF-8 key file (86 Base64url chars, no BOM, no trailing
     * newline, no spaces), writes it to the user-chosen SAF destination URI, and enrolls its
     * salted hash for Key File Unlock.
     */
    fun generateAndEnrollKeyFile(
        uri: Uri,
        onResult: (success: Boolean, generatedKeyText: String?, errorMessage: String?) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val keyChars = KeyFileCrypto.generatePrintableKeyText()
                val keyBytes = KeyFileCrypto.asciiCharsToUtf8Bytes(keyChars)
                try {
                    val contentResolver = getApplication<Application>().contentResolver
                    val outputStream = try {
                        contentResolver.openOutputStream(uri, "wt")
                    } catch (_: Exception) {
                        contentResolver.openOutputStream(uri)
                    } ?: return@withContext Result.failure<Triple<String, String?, String>>(
                        IllegalStateException("Could not write to the selected location.")
                    )
                    outputStream.use { out ->
                        out.write(keyBytes)
                        out.flush()
                    }
                    val digestHex = KeyFileCrypto.hashBytesToHex(keyBytes).getOrThrow()
                    val label = resolveUriDisplayName(uri)
                    val printableText = String(keyChars)
                    Result.success(Triple(digestHex, label, printableText))
                } catch (e: Exception) {
                    Result.failure(IllegalStateException("Failed to create key file: ${e.message}", e))
                } finally {
                    keyBytes.fill(0)
                    keyChars.fill('\u0000')
                }
            }

            val (digestHex, label, printableText) = result.getOrElse { err ->
                onResult(false, null, err.message ?: "Failed to generate key file")
                return@launch
            }

            withContext(Dispatchers.Default) {
                masterPasswordManager.setKeyFile(digestHex, label)
            }
            _uiState.value = _uiState.value.copy(
                isKeyFileEnabled = true,
                keyFileLabel = masterPasswordManager.getKeyFileLabel()
            )
            onResult(true, printableText, null)
        }
    }

    /**
     * Runs a non-lockout diagnostic check on a user-selected file inside Settings to confirm
     * whether it opens the vault, has formatting drift, is a wrong file, or is damaged/empty.
     */
    fun diagnoseKeyFile(
        uri: Uri,
        onResult: (MasterPasswordManager.KeyFileDiagnosticResult) -> Unit
    ) {
        viewModelScope.launch {
            val label = withContext(Dispatchers.IO) { resolveUriDisplayName(uri) }
            val result = masterPasswordManager.diagnoseKeyFileUri(
                contentResolver = getApplication<Application>().contentResolver,
                uri = uri,
                label = label
            )
            onResult(result)
        }
    }

    fun disableKeyFile() {
        masterPasswordManager.removeKeyFile()
        _uiState.value = _uiState.value.copy(
            isKeyFileEnabled = false,
            keyFileLabel = null
        )
    }

    fun changeMasterPassword(
        oldPassword: String,
        newPassword: String,
        confirmNew: String,
        onResult: (Boolean) -> Unit = {}
    ) {
        if (_uiState.value.isLoading) return
        if (newPassword != confirmNew) {
            _uiState.value = _uiState.value.copy(error = "New passwords do not match")
            onResult(false)
            return
        }
        if (newPassword.length < MIN_MASTER_PASSWORD_LENGTH) {
            _uiState.value = _uiState.value.copy(error = "Password must be at least $MIN_MASTER_PASSWORD_LENGTH characters")
            onResult(false)
            return
        }
        val lockoutSec = masterPasswordManager.getRemainingLockoutSeconds()
        if (lockoutSec > 0L) {
            _uiState.value = _uiState.value.copy(error = "Too many attempts. Try again in ${lockoutSec}s.")
            onResult(false)
            return
        }
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                masterPasswordManager.changeMasterPassword(oldPassword, newPassword)
            }
            _uiState.value = if (result) {
                _uiState.value.copy(isLoading = false, error = null)
            } else {
                val remaining = masterPasswordManager.getRemainingLockoutSeconds()
                val msg = if (remaining > 0L) {
                    "Too many attempts. Try again in ${remaining}s."
                } else {
                    "Current password is incorrect"
                }
                _uiState.value.copy(isLoading = false, error = msg)
            }
            onResult(result)
        }
    }

    fun evaluatePasswordStrength(password: String): PasswordStrength {
        if (password.isEmpty()) {
            _uiState.value = _uiState.value.copy(passwordStrength = PasswordStrength.NONE, isPasswordBreached = false)
            return PasswordStrength.NONE
        }
        val isBreached = PasswordBreachChecker.isPasswordBreached(getApplication(), password)
        val strength = PasswordStrengthEvaluator.evaluate(password)
        _uiState.value = _uiState.value.copy(passwordStrength = strength, isPasswordBreached = isBreached)
        return strength
    }

    fun lock() {
        _uiState.value = _uiState.value.copy(isAuthenticated = false)
    }

    fun setAutoLockTimeout(timeoutMinutes: Int) {
        masterPasswordManager.setAutoLockTimeout(timeoutMinutes)
        _uiState.value = _uiState.value.copy(autoLockTimeout = timeoutMinutes)
    }

    fun setScreenSecurity(enabled: Boolean) {
        masterPasswordManager.setScreenSecurityEnabled(enabled)
        _uiState.value = _uiState.value.copy(isScreenSecurityEnabled = enabled)
    }

    /**
     * One-way hardening shortcut available on the unauthenticated Lock Screen (#37):
     * allows immediately turning Screen Privacy ON if it was previously disabled in Settings,
     * while never allowing an unauthenticated caller to weaken or disable FLAG_SECURE.
     */
    fun enableScreenSecurityFromLockScreen() {
        masterPasswordManager.setScreenSecurityEnabled(true)
        _uiState.value = _uiState.value.copy(isScreenSecurityEnabled = true)
    }

    fun setProtectLockScreen(enabled: Boolean) {
        masterPasswordManager.setProtectLockScreenEnabled(enabled)
        _uiState.value = _uiState.value.copy(isProtectLockScreenEnabled = enabled)
    }

    fun refreshSettingsFromStorage() {
        _uiState.value = _uiState.value.copy(
            isMasterPasswordSet = masterPasswordManager.isMasterPasswordSet(),
            isBiometricEnabled = masterPasswordManager.isBiometricEnabled(),
            isKeyFileEnabled = masterPasswordManager.isKeyFileEnabled(),
            keyFileLabel = masterPasswordManager.getKeyFileLabel(),
            autoLockTimeout = masterPasswordManager.getAutoLockTimeout(),
            isScreenSecurityEnabled = masterPasswordManager.isScreenSecurityEnabled(),
            isProtectLockScreenEnabled = masterPasswordManager.isProtectLockScreenEnabled()
        )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun getDecryptedRecoveryKeyAsync(onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val key = withContext(Dispatchers.Default) {
                masterPasswordManager.getDecryptedRecoveryKey()
            }
            onResult(key)
        }
    }

    fun resetMasterPasswordWithRecoveryKey(
        key: String,
        newPw: String,
        onResult: (success: Boolean, errorMessage: String?) -> Unit = { _, _ -> }
    ) {
        if (_uiState.value.isLoading) return
        if (newPw.length < MIN_MASTER_PASSWORD_LENGTH) {
            val msg = "Password must be at least $MIN_MASTER_PASSWORD_LENGTH characters"
            onResult(false, msg)
            return
        }
        val lockoutSec = masterPasswordManager.getRemainingLockoutSeconds()
        if (lockoutSec > 0L) {
            onResult(false, "Too many attempts. Try again in ${lockoutSec}s.")
            return
        }
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            val success = withContext(Dispatchers.Default) {
                masterPasswordManager.resetMasterPasswordWithRecoveryKey(key, newPw)
            }
            if (success) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isMasterPasswordSet = true,
                    isAuthenticated = true,
                    error = null
                )
                onResult(true, null)
            } else {
                val remaining = masterPasswordManager.getRemainingLockoutSeconds()
                val msg = if (remaining > 0L) {
                    "Too many attempts. Try again in ${remaining}s."
                } else {
                    "Invalid recovery key"
                }
                _uiState.value = _uiState.value.copy(isLoading = false)
                onResult(false, msg)
            }
        }
    }
}
