package com.aipos.aipospm.security

import android.app.Activity
import android.app.ActivityManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager

/**
 * Applies overlay, tapjacking, and Recent Apps screen-privacy protection to sensitive AIPOS windows:
 * - Android 12+ (API 31+): hides non-system SYSTEM_ALERT_WINDOW overlays drawn above AIPOS
 *   (requires HIDE_OVERLAY_WINDOWS, a local AOSP normal protection permission with zero network access).
 * - All API levels (API 24+): drops touch events whenever the window is obscured by another window.
 * - Screen Privacy (FLAG_SECURE): pairs FLAG_SECURE with a true-black (#000000) window background
 *   and ActivityManager.TaskDescription background color so Android's Recent Apps switcher renders
 *   a clean true-black privacy card instead of a bright white placeholder with grey bars (#25).
 */
object WindowSecurityHelper {

    fun applyOverlayProtection(activity: Activity) {
        activity.window?.decorView?.filterTouchesWhenObscured = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                activity.window?.setHideOverlayWindows(true)
            }
        }
    }

    fun applyScreenPrivacy(
        activity: Activity,
        enabled: Boolean,
        fallbackBackgroundColor: Int = Color.BLACK
    ) {
        val window = activity.window ?: return
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
            applyTaskDescriptionBackgroundColor(activity, Color.BLACK)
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
