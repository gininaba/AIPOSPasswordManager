package com.aipos.aipospm.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.Keep

/**
 * Curated launcher icon color presets backed by `<activity-alias>` declarations in AndroidManifest (#41).
 * Every preset adaptive icon also includes a clean transparent `<monochrome>` vector layer (#43).
 */
@Keep
enum class AppIconPreset(
    val displayName: String,
    val aliasClassName: String,
    val bgColorArgb: Long,
    val fgColorArgb: Long,
    val isDefaultAlias: Boolean = false
) {
    CLASSIC_BLACK(
        displayName = "Classic",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasDefault",
        bgColorArgb = 0xFFFFFFFFL,
        fgColorArgb = 0xFF111111L,
        isDefaultAlias = true
    ),
    ROSE_PINK(
        displayName = "Rose Pink",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasPink",
        bgColorArgb = 0xFFFFFFFFL,
        fgColorArgb = 0xFFE91E63L
    ),
    OCEAN_BLUE(
        displayName = "Ocean Blue",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasBlue",
        bgColorArgb = 0xFFFFFFFFL,
        fgColorArgb = 0xFF1565C0L
    ),
    EMERALD_GREEN(
        displayName = "Emerald",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasEmerald",
        bgColorArgb = 0xFFFFFFFFL,
        fgColorArgb = 0xFF0F766EL
    ),
    ROYAL_VIOLET(
        displayName = "Violet",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasViolet",
        bgColorArgb = 0xFFFFFFFFL,
        fgColorArgb = 0xFF6D28D9L
    ),
    WARM_AMBER(
        displayName = "Amber",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasAmber",
        bgColorArgb = 0xFFFFFFFFL,
        fgColorArgb = 0xFFD97706L
    ),
    OBSIDIAN_WHITE(
        displayName = "Obsidian",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasObsidianWhite",
        bgColorArgb = 0xFF121212L,
        fgColorArgb = 0xFFFFFFFFL
    ),
    OBSIDIAN_PINK(
        displayName = "Dark Pink",
        aliasClassName = "com.aipos.aipospm.MainActivityAliasObsidianPink",
        bgColorArgb = 0xFF121212L,
        fgColorArgb = 0xFFF472B6L
    );

    companion object {
        fun fromNameOrDefault(raw: String?): AppIconPreset {
            if (raw.isNullOrBlank()) return CLASSIC_BLACK
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: CLASSIC_BLACK
        }
    }
}

/**
 * Safely switches between the 8 launcher `<activity-alias>` components using `DONT_KILL_APP`,
 * enabling the target alias BEFORE disabling others so the app always retains a valid launcher entry.
 */
object AppIconManager {

    /**
     * Applies [target] as the active launcher icon alias.
     * Returns `true` if any component enabled state actually changed, `false` if already active.
     */
    fun applyPreset(context: Context, target: AppIconPreset): Boolean {
        val pm = context.packageManager
        val pkgName = context.packageName
        var anyChanged = false

        // 1. Enable the target alias first so Android never sees 0 enabled LAUNCHER components.
        val targetComponent = ComponentName(pkgName, target.aliasClassName)
        val desiredTargetState = if (target.isDefaultAlias) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        val currentTargetState = runCatching { pm.getComponentEnabledSetting(targetComponent) }.getOrNull()
        val isTargetAlreadyEnabled = currentTargetState == desiredTargetState ||
            (target.isDefaultAlias && currentTargetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        if (!isTargetAlreadyEnabled) {
            runCatching {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    desiredTargetState,
                    PackageManager.DONT_KILL_APP
                )
                anyChanged = true
            }
        }

        // 2. Disable every non-target alias (skipping ones already disabled).
        for (preset in AppIconPreset.entries) {
            if (preset == target) continue
            val comp = ComponentName(pkgName, preset.aliasClassName)
            val currentState = runCatching { pm.getComponentEnabledSetting(comp) }.getOrNull()
            val alreadyDisabled = currentState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                (!preset.isDefaultAlias && currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (!alreadyDisabled) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                    anyChanged = true
                }
            }
        }

        return anyChanged
    }
}

