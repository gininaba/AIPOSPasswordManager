package com.aipos.aipospm.security

import android.app.Activity
import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Window
import android.view.WindowManager
import com.aipos.aipospm.R
import com.aipos.aipospm.data.AppThemeMode

/**
 * Applies overlay, tapjacking, Recent Apps screen-privacy protection, and Android 12+
 * cold-start splash / night-mode sync to sensitive AIPOS windows:
 * - Android 12+ (API 31+): hides non-system SYSTEM_ALERT_WINDOW overlays drawn above AIPOS
 *   (requires HIDE_OVERLAY_WINDOWS, a local AOSP normal protection permission with zero network access).
 * - All API levels (API 24+): drops touch events whenever the window is obscured by another window.
 * - Screen Privacy (FLAG_SECURE): pairs FLAG_SECURE with a theme-matched privacy window background
 *   and ActivityManager.TaskDescription color — true black (#000000) in Dark mode (#25) and clean
 *   white (#FFFFFF) in Light mode (#26).
 * - Startup Splash & Theme Persistence (API 31+): syncs AIPOS's chosen Theme (System / Light / Dark)
 *   with UiModeManager.setApplicationNightMode and toggles the OS splash theme between the themed
 *   logo splash and an instant blank NoSplash theme (#26).
 */
object WindowSecurityHelper {

    fun applyOverlayProtection(activity: Activity) {
        activity.window?.let { applyOverlayProtection(it) }
    }

    fun applyOverlayProtection(window: Window) {
        window.decorView.filterTouchesWhenObscured = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                window.setHideOverlayWindows(true)
            }
        }
    }

    /**
     * Evaluates whether FLAG_SECURE and the Recent Apps privacy card should be active for a window.
     * - When general Screen Privacy is ON: always protected everywhere.
     * - When Screen Privacy is OFF and Always Protect Lock Screen is ON (default):
     *   lock, setup, and authentication windows remain protected (#29).
     * - When both are OFF: screenshots and Recent Apps previews are allowed everywhere.
     */
    internal fun shouldProtectWindow(
        isScreenSecurityEnabled: Boolean,
        isProtectLockScreenEnabled: Boolean,
        isLockOrAuthScreen: Boolean
    ): Boolean {
        return isScreenSecurityEnabled || (isProtectLockScreenEnabled && isLockOrAuthScreen)
    }

    internal fun resolveEffectiveDarkTheme(
        themeMode: AppThemeMode,
        isSystemDark: Boolean
    ): Boolean = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemDark
    }

    internal fun resolvePrivacyCardColor(isDarkTheme: Boolean): Int {
        return if (isDarkTheme) Color.BLACK else Color.WHITE
    }

    fun isSystemInDarkMode(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    fun applySystemNightMode(context: Context, themeMode: AppThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching {
            val uiModeManager = context.getSystemService(UiModeManager::class.java) ?: return
            val targetNightMode = when (themeMode) {
                AppThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                AppThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
                AppThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            }
            uiModeManager.setApplicationNightMode(targetNightMode)
        }
    }

    tailrec fun findActivity(context: Context?): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }

    /**
     * Opens the system Passkey / Credential Provider settings screen:
     * - Android 15+ (API 35+): direct `ACTION_CREDENTIAL_PROVIDER` deep link.
     * - Android 14 (API 34): unified `ACTION_REQUEST_SET_AUTOFILL_SERVICE` ("Passwords, passkeys & autofill").
     * - Final fallback: top-level Android Settings.
     * Returns true if an activity was launched.
     */
    fun openPasskeyProviderSettings(context: Context): Boolean {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                add(Intent(Settings.ACTION_CREDENTIAL_PROVIDER).apply { data = packageUri })
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply { data = packageUri })
            }
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in intents) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next fallback
            }
        }
        return false
    }

    fun applyStartupSplashPreference(activity: Activity, enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching {
            val splashThemeRes = if (enabled) {
                R.style.Theme_AIPOSPasswordManager
            } else {
                R.style.Theme_AIPOSPasswordManager_NoSplash
            }
            activity.splashScreen.setSplashScreenTheme(splashThemeRes)
            if (!enabled) {
                activity.splashScreen.setOnExitAnimationListener { splashView ->
                    splashView.remove()
                }
            }
        }
    }

    fun applyScreenPrivacy(
        activity: Activity,
        enabled: Boolean,
        isDarkTheme: Boolean = true,
        fallbackBackgroundColor: Int = resolvePrivacyCardColor(isDarkTheme)
    ) {
        val window = activity.window ?: return
        if (enabled) {
            val privacyColor = resolvePrivacyCardColor(isDarkTheme)
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
            window.setBackgroundDrawable(ColorDrawable(privacyColor))
            applyTaskDescriptionBackgroundColor(activity, privacyColor)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            window.setBackgroundDrawable(ColorDrawable(fallbackBackgroundColor))
            applyTaskDescriptionBackgroundColor(activity, fallbackBackgroundColor)
        }
    }

    private fun applyTaskDescriptionBackgroundColor(activity: Activity, color: Int) {
        runCatching {
            val taskDescription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ActivityManager.TaskDescription.Builder()
                    .setPrimaryColor(color)
                    .setBackgroundColor(color)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                ActivityManager.TaskDescription(null, null, color)
            }
            activity.setTaskDescription(taskDescription)
        }
    }
}
