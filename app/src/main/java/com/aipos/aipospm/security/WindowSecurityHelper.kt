package com.aipos.aipospm.security

import android.app.Activity
import android.os.Build

/**
 * Applies overlay and tapjacking protection to sensitive AIPOS windows:
 * - Android 12+ (API 31+): hides non-system SYSTEM_ALERT_WINDOW overlays drawn above AIPOS
 *   (requires HIDE_NON_SYSTEM_OVERLAY_WINDOWS, a local AOSP protection permission with zero network access).
 * - All API levels (API 24+): drops touch events whenever the window is obscured by another window.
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
}

