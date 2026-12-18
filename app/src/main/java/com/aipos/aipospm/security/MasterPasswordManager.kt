package com.aipos.aipospm.security

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Manages master password creation, verification, and change.
 * Uses EncryptedSharedPreferences to store the salted PBKDF2 hash.
 */
class MasterPasswordManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "aipos_master_prefs"
        private const val KEY_PASSWORD_HASH = "master_password_hash"
        private const val KEY_SALT = "master_salt"
        private const val KEY_PASSWORD_ITERATIONS = "master_password_iterations"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_AUTO_LOCK_TIMEOUT = "auto_lock_timeout"
        private const val KEY_SCREEN_SECURITY_ENABLED = "screen_security_enabled"
        private const val KEY_PROTECT_LOCK_SCREEN_ENABLED = "protect_lock_screen_enabled"
        private const val KEY_RECOVERY_KEY_HASH = "recovery_key_hash"
        private const val KEY_RECOVERY_SALT = "recovery_salt"
        private const val KEY_RECOVERY_ITERATIONS = "recovery_key_iterations"
        private const val KEY_RECOVERY_KEY_ENCRYPTED = "recovery_key_encrypted"
        private const val KEY_RECOVERY_KEY_IV = "recovery_key_iv"
        private const val KEY_FILE_HASH = "key_file_hash"
        private const val KEY_FILE_SALT = "key_file_salt"
        private const val KEY_FILE_ITERATIONS = "key_file_iterations"
        private const val KEY_FILE_LABEL = "key_file_label"
        private const val KEY_FAILED_ATTEMPTS = "auth_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL_ELAPSED_MS = "auth_lockout_until_elapsed_ms"
        private const val KEY_LOCKOUT_SAVED_ELAPSED_MS = "auth_lockout_saved_elapsed_ms"
        private const val KEY_LOCKOUT_UNTIL_WALL_MS = "auth_lockout_until_wall_ms"
        internal const val LEGACY_PBKDF2_ITERATIONS = 120_000
        internal const val PBKDF2_ITERATIONS = 210_000
        private const val KEY_LENGTH = 256
        private const val SALT_LENGTH = 32
        private const val DEFAULT_AUTO_LOCK_TIMEOUT_MINUTES = 5
        private const val MAX_FREE_ATTEMPTS = 5
        internal const val MAX_LOCKOUT_DELAY_MS = 80_000L

        private val SECURE_RANDOM = SecureRandom()

        internal fun resolveEffectiveIterations(storedIterations: Int): Int {
            return if (storedIterations > 0) storedIterations else LEGACY_PBKDF2_ITERATIONS
        }

        internal fun needsIterationUpgrade(storedIterations: Int): Boolean {
            return resolveEffectiveIterations(storedIterations) < PBKDF2_ITERATIONS
        }

        internal fun derivePbkdf2HashBytes(
            secret: String,
            salt: ByteArray,
            iterations: Int = PBKDF2_ITERATIONS
        ): ByteArray {
            val chars = secret.toCharArray()
            val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH)
            return try {
                val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                factory.generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
                chars.fill('\u0000')
            }
        }

        /**
         * Pure exponential-backoff helper (5s, 10s, 20s, 40s, capped at 80s from attempt #5 onward).
         */
        internal fun computeLockoutDelayMs(failedAttempts: Int): Long {
            if (failedAttempts < MAX_FREE_ATTEMPTS) return 0L
            val penaltySteps = (failedAttempts - MAX_FREE_ATTEMPTS).coerceAtMost(4)
            return (5_000L shl penaltySteps).coerceAtMost(MAX_LOCKOUT_DELAY_MS)
        }

        /**
         * Computes remaining lockout milliseconds across both same-boot restarts (monotonic clock)
         * and device reboots (wall-clock fallback, safely clamped to [MAX_LOCKOUT_DELAY_MS] so
         * backward clock changes can never permanently lock out a user).
         */
        internal fun computeRemainingLockoutMs(
            lockoutUntilElapsedMs: Long,
            savedElapsedMs: Long,
            lockoutUntilWallMs: Long,
            nowElapsedMs: Long,
            nowWallMs: Long
        ): Long {
            if (lockoutUntilElapsedMs <= 0L && lockoutUntilWallMs <= 0L) return 0L
            val sameBoot = savedElapsedMs > 0L && nowElapsedMs >= savedElapsedMs
            val remaining = if (sameBoot && lockoutUntilElapsedMs > 0L) {
                lockoutUntilElapsedMs - nowElapsedMs
            } else if (lockoutUntilWallMs > 0L) {
                lockoutUntilWallMs - nowWallMs
            } else {
                0L
            }
            return remaining.coerceIn(0L, MAX_LOCKOUT_DELAY_MS)
        }

        @Volatile
        private var instance: MasterPasswordManager? = null

        fun getInstance(context: Context): MasterPasswordManager {
            return instance ?: synchronized(this) {
                instance ?: MasterPasswordManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext ?: context
    private val prefs: SharedPreferences
    private val cryptoManager = CryptoManager.shared

    @Volatile
    private var failedAttempts = 0

    @Volatile
    private var lockoutUntilElapsedMs = 0L

    @Volatile
    private var lockoutSavedElapsedMs = 0L

    @Volatile
    private var lockoutUntilWallMs = 0L

    init {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        prefs = EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        // Restore persisted brute-force lockout state so force-stopping cannot reset backoff
        failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0).coerceAtLeast(0)
        lockoutUntilElapsedMs = prefs.getLong(KEY_LOCKOUT_UNTIL_ELAPSED_MS, 0L)
        lockoutSavedElapsedMs = prefs.getLong(KEY_LOCKOUT_SAVED_ELAPSED_MS, 0L)
        lockoutUntilWallMs = prefs.getLong(KEY_LOCKOUT_UNTIL_WALL_MS, 0L)
    }

    private fun monotonicNowMs(): Long {
        return try {
            SystemClock.elapsedRealtime()
        } catch (_: Throwable) {
            System.nanoTime() / 1_000_000L
        }
    }

    /**
     * Returns remaining brute-force lockout seconds, or 0 if attempts are allowed.
     */
    fun getRemainingLockoutSeconds(): Long {
        val remainingMs = computeRemainingLockoutMs(
            lockoutUntilElapsedMs = lockoutUntilElapsedMs,
            savedElapsedMs = lockoutSavedElapsedMs,
            lockoutUntilWallMs = lockoutUntilWallMs,
            nowElapsedMs = monotonicNowMs(),
            nowWallMs = System.currentTimeMillis()
        )
        return if (remainingMs > 0L) (remainingMs + 999L) / 1000L else 0L
    }

    private fun recordFailedAttempt() {
        synchronized(this) {
            failedAttempts++
            val delayMs = computeLockoutDelayMs(failedAttempts)
            val nowElapsed = monotonicNowMs()
            val nowWall = System.currentTimeMillis()
            if (delayMs > 0L) {
                lockoutSavedElapsedMs = nowElapsed
                lockoutUntilElapsedMs = nowElapsed + delayMs
                lockoutUntilWallMs = nowWall + delayMs
            }
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, failedAttempts)
                .putLong(KEY_LOCKOUT_SAVED_ELAPSED_MS, lockoutSavedElapsedMs)
                .putLong(KEY_LOCKOUT_UNTIL_ELAPSED_MS, lockoutUntilElapsedMs)
                .putLong(KEY_LOCKOUT_UNTIL_WALL_MS, lockoutUntilWallMs)
                .commit()
        }
    }

    private fun resetFailedAttempts() {
        synchronized(this) {
            failedAttempts = 0
            lockoutUntilElapsedMs = 0L
            lockoutSavedElapsedMs = 0L
            lockoutUntilWallMs = 0L
            prefs.edit()
                .remove(KEY_FAILED_ATTEMPTS)
                .remove(KEY_LOCKOUT_SAVED_ELAPSED_MS)
                .remove(KEY_LOCKOUT_UNTIL_ELAPSED_MS)
                .remove(KEY_LOCKOUT_UNTIL_WALL_MS)
                .commit()
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }

    /**
     * Check if a master password has been set up.
     */
    fun isMasterPasswordSet(): Boolean {
        return prefs.contains(KEY_PASSWORD_HASH)
    }

    /**
     * Set the master password for the first time.
     */
    fun setMasterPassword(password: String) {
        val salt = generateSalt()
        val hash = hashPassword(password, salt, PBKDF2_ITERATIONS)

        prefs.edit()
            .putString(KEY_PASSWORD_HASH, hash)
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putInt(KEY_PASSWORD_ITERATIONS, PBKDF2_ITERATIONS)
            .apply()
        resetFailedAttempts()
    }

    /**
     * Verify the entered password against the stored hash using constant-time comparison.
     * Transparently upgrades legacy 120k PBKDF2 hashes to 210k iterations on successful unlock.
     */
    fun verifyMasterPassword(password: String): Boolean {
        if (getRemainingLockoutSeconds() > 0L) return false
        val storedHash = prefs.getString(KEY_PASSWORD_HASH, null) ?: return false
        val saltBase64 = prefs.getString(KEY_SALT, null) ?: return false
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val storedIterations = prefs.getInt(KEY_PASSWORD_ITERATIONS, 0)
        val effectiveIterations = resolveEffectiveIterations(storedIterations)

        val inputHash = hashPassword(password, salt, effectiveIterations)
        val matched = constantTimeEquals(storedHash, inputHash)
        if (matched) {
            if (needsIterationUpgrade(storedIterations)) {
                val upgradedSalt = generateSalt()
                val upgradedHash = hashPassword(password, upgradedSalt, PBKDF2_ITERATIONS)
                prefs.edit()
                    .putString(KEY_PASSWORD_HASH, upgradedHash)
                    .putString(KEY_SALT, Base64.encodeToString(upgradedSalt, Base64.NO_WRAP))
                    .putInt(KEY_PASSWORD_ITERATIONS, PBKDF2_ITERATIONS)
                    .apply()
            }
            resetFailedAttempts()
        } else {
            recordFailedAttempt()
        }
        return matched
    }

    /**
     * Change the master password.
     */
    fun changeMasterPassword(oldPassword: String, newPassword: String): Boolean {
        if (!verifyMasterPassword(oldPassword)) return false
        setMasterPassword(newPassword)
        return true
    }

    /**
     * Check if local key file unlock is enabled.
     */
    fun isKeyFileEnabled(): Boolean {
        return prefs.contains(KEY_FILE_HASH) && prefs.contains(KEY_FILE_SALT)
    }

    /**
     * Returns the display filename hint of the configured key file, if available.
     */
    fun getKeyFileLabel(): String? {
        return prefs.getString(KEY_FILE_LABEL, null)?.takeIf { it.isNotBlank() }
    }

    /**
     * Enrolls or replaces the local key file by storing a salted PBKDF2-HMAC-SHA256 hash
     * of the file's SHA-256 hex digest inside EncryptedSharedPreferences.
     */
    fun setKeyFile(fileDigestHex: String, label: String? = null) {
        val salt = generateSalt()
        val hash = hashPassword(fileDigestHex, salt, PBKDF2_ITERATIONS)
        val editor = prefs.edit()
            .putString(KEY_FILE_HASH, hash)
            .putString(KEY_FILE_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putInt(KEY_FILE_ITERATIONS, PBKDF2_ITERATIONS)
        if (!label.isNullOrBlank()) {
            editor.putString(KEY_FILE_LABEL, label.trim())
        } else {
            editor.remove(KEY_FILE_LABEL)
        }
        editor.apply()
    }

    /**
     * Disables local key file unlock and removes its stored hash and salt.
     */
    fun removeKeyFile() {
        prefs.edit()
            .remove(KEY_FILE_HASH)
            .remove(KEY_FILE_SALT)
            .remove(KEY_FILE_ITERATIONS)
            .remove(KEY_FILE_LABEL)
            .apply()
    }

    sealed class KeyFileVerifyResult {
        data object Success : KeyFileVerifyResult()
        data class Error(val message: String) : KeyFileVerifyResult()
    }

    /**
     * Diagnostic result returned by the authenticated Settings "Verify Key File" action.
     * Distinguishes a valid key file, a regenerated file with formatting drift (BOM / trailing
     * newline / edge spaces), a readable wrong file, and an empty/damaged/unreadable file.
     */
    sealed class KeyFileDiagnosticResult {
        data class Valid(val label: String?, val byteCount: Long) : KeyFileDiagnosticResult()
        data class FormattingDrift(
            val label: String?,
            val byteCount: Long,
            val hasUtf8Bom: Boolean,
            val hasTrailingNewline: Boolean,
            val hasEdgeWhitespace: Boolean
        ) : KeyFileDiagnosticResult()
        data class WrongFile(
            val label: String?,
            val byteCount: Long,
            val hasFormattingArtifacts: Boolean
        ) : KeyFileDiagnosticResult()
        data class DamagedOrInvalid(val label: String?, val reason: String) : KeyFileDiagnosticResult()
    }

    /**
     * Canonical suspend helper that enforces lockout, streams and hashes the user-selected
     * SAF key file on Dispatchers.IO, verifies its digest on Dispatchers.Default, and returns
     * a typed result shared across AuthViewModel, AutofillAuthActivity, and PasskeyAuthActivity.
     */
    suspend fun verifyKeyFileUri(
        contentResolver: ContentResolver,
        uri: Uri
    ): KeyFileVerifyResult {
        val lockoutSec = getRemainingLockoutSeconds()
        if (lockoutSec > 0L) {
            return KeyFileVerifyResult.Error("Too many attempts. Try again in ${lockoutSec}s.")
        }

        val digestResult = withContext(Dispatchers.IO) {
            try {
                contentResolver.openInputStream(uri)?.use { stream ->
                    KeyFileCrypto.hashStreamToHex(stream)
                } ?: Result.failure(IllegalStateException("Could not open the selected key file."))
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Could not open the selected key file: ${e.message}", e))
            }
        }

        val digestHex = digestResult.getOrElse { err ->
            return KeyFileVerifyResult.Error(
                "Damaged or unreadable key file: ${err.message ?: "Failed to read key file"}"
            )
        }

        val matched = withContext(Dispatchers.Default) {
            verifyKeyFileDigest(digestHex)
        }
        return if (matched) {
            KeyFileVerifyResult.Success
        } else {
            val remaining = getRemainingLockoutSeconds()
            val msg = if (remaining > 0L) {
                "Too many attempts. Try again in ${remaining}s."
            } else {
                "This file does not match your enrolled key file"
            }
            KeyFileVerifyResult.Error(msg)
        }
    }

    /**
     * Non-lockout diagnostic verification for the authenticated Settings "Verify Key File" action.
     * Never modifies failed-attempt counters and never loosens strict vault unlock matching.
     */
    suspend fun diagnoseKeyFileUri(
        contentResolver: ContentResolver,
        uri: Uri,
        label: String? = null
    ): KeyFileDiagnosticResult {
        if (!isKeyFileEnabled()) {
            return KeyFileDiagnosticResult.DamagedOrInvalid(
                label = label,
                reason = "No key file is currently configured."
            )
        }

        val inspectionResult = withContext(Dispatchers.IO) {
            try {
                contentResolver.openInputStream(uri)?.use { stream ->
                    KeyFileCrypto.inspectStream(stream)
                } ?: Result.failure(IllegalStateException("Could not open the selected file."))
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Could not read file: ${e.message}", e))
            }
        }

        val inspection = inspectionResult.getOrElse { err ->
            return KeyFileDiagnosticResult.DamagedOrInvalid(
                label = label,
                reason = err.message ?: "The file could not be read or appears damaged."
            )
        }

        return withContext(Dispatchers.Default) {
            if (matchesStoredKeyFileDigestReadOnly(inspection.exactDigestHex)) {
                KeyFileDiagnosticResult.Valid(
                    label = label,
                    byteCount = inspection.byteCount
                )
            } else if (
                inspection.strippedDigestHex != null &&
                matchesStoredKeyFileDigestReadOnly(inspection.strippedDigestHex)
            ) {
                KeyFileDiagnosticResult.FormattingDrift(
                    label = label,
                    byteCount = inspection.byteCount,
                    hasUtf8Bom = inspection.hasUtf8Bom,
                    hasTrailingNewline = inspection.hasTrailingNewline,
                    hasEdgeWhitespace = inspection.hasEdgeWhitespace
                )
            } else {
                KeyFileDiagnosticResult.WrongFile(
                    label = label,
                    byteCount = inspection.byteCount,
                    hasFormattingArtifacts = inspection.hasFormattingArtifacts
                )
            }
        }
    }

    /**
     * Constant-time read-only check against the enrolled key file verifier without touching
     * brute-force lockout counters or triggering key upgrades.
     */
    private fun matchesStoredKeyFileDigestReadOnly(fileDigestHex: String): Boolean {
        val storedHash = prefs.getString(KEY_FILE_HASH, null) ?: return false
        val saltBase64 = prefs.getString(KEY_FILE_SALT, null) ?: return false
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val storedIterations = prefs.getInt(KEY_FILE_ITERATIONS, 0)
        val effectiveIterations = resolveEffectiveIterations(storedIterations)
        val inputHash = hashPassword(fileDigestHex, salt, effectiveIterations)
        return constantTimeEquals(storedHash, inputHash)
    }

    /**
     * Verifies a key file's SHA-256 hex digest using constant-time comparison and
     * the shared persisted brute-force lockout policy.
     */
    fun verifyKeyFileDigest(fileDigestHex: String): Boolean {
        if (getRemainingLockoutSeconds() > 0L) return false
        val storedHash = prefs.getString(KEY_FILE_HASH, null) ?: return false
        val saltBase64 = prefs.getString(KEY_FILE_SALT, null) ?: return false
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val storedIterations = prefs.getInt(KEY_FILE_ITERATIONS, 0)
        val effectiveIterations = resolveEffectiveIterations(storedIterations)

        val inputHash = hashPassword(fileDigestHex, salt, effectiveIterations)
        val matched = constantTimeEquals(storedHash, inputHash)
        if (matched) {
            if (needsIterationUpgrade(storedIterations)) {
                val upgradedSalt = generateSalt()
                val upgradedHash = hashPassword(fileDigestHex, upgradedSalt, PBKDF2_ITERATIONS)
                prefs.edit()
                    .putString(KEY_FILE_HASH, upgradedHash)
                    .putString(KEY_FILE_SALT, Base64.encodeToString(upgradedSalt, Base64.NO_WRAP))
                    .putInt(KEY_FILE_ITERATIONS, PBKDF2_ITERATIONS)
                    .apply()
            }
            resetFailedAttempts()
        } else {
            recordFailedAttempt()
        }
        return matched
    }

    /**
     * Check if biometric unlock is enabled.
     */
    fun isBiometricEnabled(): Boolean {
        return prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
    }

    /**
     * Enable or disable biometric unlock.
     */
    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    }

    /**
     * Get auto-lock timeout in minutes.
     * -1 represents "Never". Defaults to 5 minutes for safety.
     */
    fun getAutoLockTimeout(): Int {
        return prefs.getInt(KEY_AUTO_LOCK_TIMEOUT, DEFAULT_AUTO_LOCK_TIMEOUT_MINUTES)
    }

    /**
     * Set auto-lock timeout in minutes.
     */
    fun setAutoLockTimeout(timeoutMinutes: Int) {
        prefs.edit().putInt(KEY_AUTO_LOCK_TIMEOUT, timeoutMinutes).apply()
    }

    /**
     * Check if screen security (FLAG_SECURE) is enabled.
     * Defaults to true to protect against screenshots and recent apps switcher leaks.
     */
    fun isScreenSecurityEnabled(): Boolean {
        return prefs.getBoolean(KEY_SCREEN_SECURITY_ENABLED, true)
    }

    /**
     * Enable or disable screen security (FLAG_SECURE).
     */
    fun setScreenSecurityEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREEN_SECURITY_ENABLED, enabled).apply()
    }

    /**
     * Check if the lock, setup, and unlock screens remain protected with FLAG_SECURE
     * even when general in-app Screen Privacy is turned off (#29). Defaults to true.
     */
    fun isProtectLockScreenEnabled(): Boolean {
        return prefs.getBoolean(KEY_PROTECT_LOCK_SCREEN_ENABLED, true)
    }

    /**
     * Enable or disable always protecting the lock/setup/unlock screens when Screen Privacy is off.
     */
    fun setProtectLockScreenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PROTECT_LOCK_SCREEN_ENABLED, enabled).apply()
    }

    private fun generateSalt(): ByteArray {
        val salt = ByteArray(SALT_LENGTH)
        SECURE_RANDOM.nextBytes(salt)
        return salt
    }

    private fun hashPassword(
        password: String,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS
    ): String {
        val hash = derivePbkdf2HashBytes(password, salt, iterations)
        return try {
            Base64.encodeToString(hash, Base64.NO_WRAP)
        } finally {
            hash.fill(0)
        }
    }

    /**
     * Generate a new recovery key, hash it for lockout recovery,
     * encrypt it for retrieval in settings, and save both.
     * Format: AIPOS-XXXX-XXXX-XXXX-XXXX
     */
    fun generateRecoveryKey(): String {
        val alphabet = "CDEFHJKLMNPRTUVWXY23456789" // 26 unambiguous chars
        val builder = StringBuilder(16)
        
        for (i in 0 until 16) {
            val idx = SECURE_RANDOM.nextInt(alphabet.length)
            builder.append(alphabet[idx])
        }
        
        val key = builder.toString()
        val formattedKey = "AIPOS-${key.substring(0, 4)}-${key.substring(4, 8)}-${key.substring(8, 12)}-${key.substring(12, 16)}"
        
        val cleanKey = cleanRecoveryKey(formattedKey)
        val salt = generateSalt()
        val hash = hashPassword(cleanKey, salt, PBKDF2_ITERATIONS)
        
        val (encrypted, iv) = cryptoManager.encrypt(formattedKey)
        
        prefs.edit()
            .putString(KEY_RECOVERY_KEY_HASH, hash)
            .putString(KEY_RECOVERY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putInt(KEY_RECOVERY_ITERATIONS, PBKDF2_ITERATIONS)
            .putString(KEY_RECOVERY_KEY_ENCRYPTED, encrypted)
            .putString(KEY_RECOVERY_KEY_IV, iv)
            .apply()
            
        return formattedKey
    }

    /**
     * Retrieve the decrypted recovery key if it exists.
     */
    fun getDecryptedRecoveryKey(): String? {
        val encrypted = prefs.getString(KEY_RECOVERY_KEY_ENCRYPTED, null) ?: return null
        val iv = prefs.getString(KEY_RECOVERY_KEY_IV, null) ?: return null
        return try {
            cryptoManager.decrypt(encrypted, iv)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Verify the entered recovery key against the stored PBKDF2 hash.
     * Supports keys entered with or without the 'AIPOS-' prefix for robust recovery,
     * and transparently upgrades legacy 120k PBKDF2 hashes to 210k iterations on match.
     */
    fun verifyRecoveryKey(key: String): Boolean {
        if (getRemainingLockoutSeconds() > 0L) return false
        val storedHash = prefs.getString(KEY_RECOVERY_KEY_HASH, null) ?: return false
        val saltBase64 = prefs.getString(KEY_RECOVERY_SALT, null) ?: return false
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val storedIterations = prefs.getInt(KEY_RECOVERY_ITERATIONS, 0)
        val effectiveIterations = resolveEffectiveIterations(storedIterations)

        val cleanKey = cleanRecoveryKey(key)
        if (cleanKey.isBlank()) return false

        val candidates = buildList {
            add(cleanKey)
            if (!cleanKey.startsWith("AIPOS")) add("AIPOS$cleanKey")
            if (cleanKey.startsWith("AIPOS")) add(cleanKey.removePrefix("AIPOS"))
        }

        for (candidate in candidates) {
            val inputHash = hashPassword(candidate, salt, effectiveIterations)
            if (constantTimeEquals(storedHash, inputHash)) {
                if (needsIterationUpgrade(storedIterations)) {
                    val upgradedSalt = generateSalt()
                    val upgradedHash = hashPassword(candidate, upgradedSalt, PBKDF2_ITERATIONS)
                    prefs.edit()
                        .putString(KEY_RECOVERY_KEY_HASH, upgradedHash)
                        .putString(KEY_RECOVERY_SALT, Base64.encodeToString(upgradedSalt, Base64.NO_WRAP))
                        .putInt(KEY_RECOVERY_ITERATIONS, PBKDF2_ITERATIONS)
                        .apply()
                }
                resetFailedAttempts()
                return true
            }
        }

        recordFailedAttempt()
        return false
    }

    /**
     * Reset the master password if the recovery key is correct.
     */
    fun resetMasterPasswordWithRecoveryKey(key: String, newPw: String): Boolean {
        if (!verifyRecoveryKey(key)) return false
        setMasterPassword(newPw)
        return true
    }

    internal fun cleanRecoveryKey(key: String): String {
        return key.replace("-", "").filterNot { it.isWhitespace() }.uppercase()
    }
}
