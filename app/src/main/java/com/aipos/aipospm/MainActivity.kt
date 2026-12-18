package com.aipos.aipospm

import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aipos.aipospm.autofill.AutofillSessionCache
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.navigation.NavGraph
import com.aipos.aipospm.navigation.Screen
import com.aipos.aipospm.security.BiometricHelper
import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.security.WindowSecurityHelper
import com.aipos.aipospm.ui.theme.AIPOSPasswordManagerTheme
import com.aipos.aipospm.ui.theme.LocalIsDarkTheme
import com.aipos.aipospm.ui.viewmodels.ApiKeyViewModel
import com.aipos.aipospm.ui.viewmodels.AuthViewModel
import com.aipos.aipospm.ui.viewmodels.CategoryViewModel
import com.aipos.aipospm.ui.viewmodels.PasskeyViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordGeneratorViewModel
import com.aipos.aipospm.ui.viewmodels.PasswordViewModel

class MainActivity : FragmentActivity() {

    private lateinit var authViewModel: AuthViewModel
    private lateinit var passwordViewModel: PasswordViewModel
    private lateinit var apiKeyViewModel: ApiKeyViewModel
    private lateinit var categoryViewModel: CategoryViewModel
    private lateinit var passkeyViewModel: PasskeyViewModel
    private lateinit var generatorViewModel: PasswordGeneratorViewModel
    private val biometricHelper = BiometricHelper()
    private val screenOffReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action == android.content.Intent.ACTION_SCREEN_OFF) {
                lockVault()
                lastBackgroundTime = 0L
            }
        }
    }

    private fun lockVault() {
        setExpectingExternalActivity(false)
        AutofillSessionCache.clear()
        authViewModel.lock()
        // Synchronously engage FLAG_SECURE on lock (e.g. ACTION_SCREEN_OFF while stopped)
        // so lock-screen privacy never waits for an async Compose recomposition (#29).
        val masterMgr = MasterPasswordManager.getInstance(this)
        val shouldProtectLocked = WindowSecurityHelper.shouldProtectWindow(
            isScreenSecurityEnabled = masterMgr.isScreenSecurityEnabled(),
            isProtectLockScreenEnabled = masterMgr.isProtectLockScreenEnabled(),
            isLockOrAuthScreen = true
        )
        if (shouldProtectLocked) {
            val isDark = WindowSecurityHelper.resolveEffectiveDarkTheme(
                themeMode = VaultPreferencesManager.getInstance(this).getThemeMode(),
                isSystemDark = WindowSecurityHelper.isSystemInDarkMode(this)
            )
            WindowSecurityHelper.applyScreenPrivacy(
                activity = this,
                enabled = true,
                isDarkTheme = isDark
            )
        }
        passwordViewModel.clearDecryptionCache()
        passwordViewModel.clearSelection()
        apiKeyViewModel.clearSelection()
        generatorViewModel.clearHistory()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vaultPrefs = VaultPreferencesManager.getInstance(this)
        val initialThemeMode = vaultPrefs.getThemeMode()
        WindowSecurityHelper.applyStartupSplashPreference(this, vaultPrefs.isStartupSplashEnabled())
        WindowSecurityHelper.applySystemNightMode(this, initialThemeMode)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        WindowSecurityHelper.applyOverlayProtection(this)

        // Initialize ViewModels
        authViewModel = ViewModelProvider(this)[AuthViewModel::class.java]
        passwordViewModel = ViewModelProvider(this)[PasswordViewModel::class.java]
        apiKeyViewModel = ViewModelProvider(this)[ApiKeyViewModel::class.java]
        categoryViewModel = ViewModelProvider(this)[CategoryViewModel::class.java]
        passkeyViewModel = ViewModelProvider(this)[PasskeyViewModel::class.java]
        generatorViewModel = ViewModelProvider(this)[PasswordGeneratorViewModel::class.java]

        val masterPasswordManager = MasterPasswordManager.getInstance(this)
        val canUseBiometric = biometricHelper.canAuthenticate(this)
        val initialIsDark = WindowSecurityHelper.resolveEffectiveDarkTheme(
            themeMode = initialThemeMode,
            isSystemDark = WindowSecurityHelper.isSystemInDarkMode(this)
        )

        // Set initial window FLAG_SECURE & theme-matched Recent Apps privacy background (#25 / #26 / #29).
        // Cold start always lands on Auth or Setup, so isLockOrAuthScreen = true.
        WindowSecurityHelper.applyScreenPrivacy(
            activity = this,
            enabled = WindowSecurityHelper.shouldProtectWindow(
                isScreenSecurityEnabled = masterPasswordManager.isScreenSecurityEnabled(),
                isProtectLockScreenEnabled = masterPasswordManager.isProtectLockScreenEnabled(),
                isLockOrAuthScreen = true
            ),
            isDarkTheme = initialIsDark
        )

        // Determine start destination
        val startDestination = when {
            !masterPasswordManager.isMasterPasswordSet() -> Screen.Setup.route
            else -> Screen.Auth.route
        }

        setContent {
            AIPOSPasswordManagerTheme {
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val authState by authViewModel.uiState.collectAsStateWithLifecycle()
                val isDarkTheme = LocalIsDarkTheme.current
                val themeBackgroundArgb = MaterialTheme.colorScheme.background.toArgb()

                val currentRoute = navBackStackEntry?.destination?.route ?: startDestination
                val isLockOrAuthScreen = !authState.isAuthenticated ||
                    currentRoute == Screen.Auth.route ||
                    currentRoute == Screen.Setup.route
                val effectiveScreenPrivacy = WindowSecurityHelper.shouldProtectWindow(
                    isScreenSecurityEnabled = authState.isScreenSecurityEnabled,
                    isProtectLockScreenEnabled = authState.isProtectLockScreenEnabled,
                    isLockOrAuthScreen = isLockOrAuthScreen
                )

                DisposableEffect(effectiveScreenPrivacy, isDarkTheme, themeBackgroundArgb) {
                    WindowSecurityHelper.applyScreenPrivacy(
                        activity = this@MainActivity,
                        enabled = effectiveScreenPrivacy,
                        isDarkTheme = isDarkTheme,
                        fallbackBackgroundColor = themeBackgroundArgb
                    )
                    onDispose { }
                }

                NavGraph(
                    navController = navController,
                    startDestination = startDestination,
                    authViewModel = authViewModel,
                    passwordViewModel = passwordViewModel,
                    apiKeyViewModel = apiKeyViewModel,
                    categoryViewModel = categoryViewModel,
                    passkeyViewModel = passkeyViewModel,
                    generatorViewModel = generatorViewModel,
                    canUseBiometric = canUseBiometric,
                    onLockVault = { lockVault() },
                    onBiometricAuth = {
                        biometricHelper.authenticate(
                            activity = this@MainActivity,
                            onSuccess = {
                                authViewModel.onBiometricSuccess()
                            },
                            onError = { /* Error is handled by the system prompt */ }
                        )
                    }
                )
            }
        }

        // Register screen-off receiver
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Auto-trigger biometric on launch only if locked (prevents re-prompt on rotation while unlocked)
        if (!authViewModel.uiState.value.isAuthenticated &&
            startDestination == Screen.Auth.route &&
            canUseBiometric &&
            masterPasswordManager.isBiometricEnabled()
        ) {
            biometricHelper.authenticate(
                activity = this,
                onSuccess = { authViewModel.onBiometricSuccess() },
                onError = { /* User can fall back to password */ }
            )
        }
    }

    companion object {
        @Volatile
        private var isExpectingExternalActivity = false
        @Volatile
        private var externalActivityLaunchTime = 0L
        @Volatile
        private var lastBackgroundTime = 0L

        private fun monotonicNowMs(): Long {
            return try {
                SystemClock.elapsedRealtime()
            } catch (_: Throwable) {
                System.nanoTime() / 1_000_000L
            }
        }

        fun setExpectingExternalActivity(expecting: Boolean) {
            isExpectingExternalActivity = expecting
            externalActivityLaunchTime = if (expecting) monotonicNowMs() else 0L
        }

        internal const val EXTERNAL_ACTIVITY_GRACE_MS = 2 * 60 * 1000L

        fun consumeExternalActivitySuppression(): Boolean {
            if (!isExpectingExternalActivity) return false
            val now = monotonicNowMs()
            // Allow up to 2 minutes for user to complete an in-flow file picker or system settings toggle
            val valid = (now - externalActivityLaunchTime) in 0L until EXTERNAL_ACTIVITY_GRACE_MS
            isExpectingExternalActivity = false
            externalActivityLaunchTime = 0L
            return valid
        }

        fun getLastBackgroundTime(): Long = lastBackgroundTime
        fun setLastBackgroundTime(time: Long) { lastBackgroundTime = time }
        fun isExpectingExternalActivity(): Boolean = isExpectingExternalActivity
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            lastBackgroundTime = monotonicNowMs()
            // Immediately flush transient plaintext decryption cache when leaving foreground
            passwordViewModel.clearDecryptionCache()
        }
    }

    override fun onStart() {
        super.onStart()
        if (consumeExternalActivitySuppression()) {
            lastBackgroundTime = 0L
            return
        }
        if (lastBackgroundTime > 0L) {
            val timeoutMinutes = authViewModel.uiState.value.autoLockTimeout
            if (timeoutMinutes >= 0) {
                val elapsed = monotonicNowMs() - lastBackgroundTime
                if (elapsed >= timeoutMinutes * 60 * 1000L) {
                    lockVault()
                }
            }
            lastBackgroundTime = 0L
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed to unregister screen-off receiver", e)
        }
    }
}