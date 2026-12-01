package com.aipos.aipospm.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.aipos.aipospm.ui.theme.LocalIsDarkTheme

/**
 * Pure deterministic WCAG-AA (>= 4.5:1) color pair generator for category tags across all 360° hues
 * in both Light and Dark themes.
 */
fun computeCategoryColorsForHue(hueDegrees: Float, isDark: Boolean): Pair<Color, Color> {
    val hue = ((hueDegrees % 360f) + 360f) % 360f
    return if (isDark) {
        val containerColor = Color.hsv(hue, 0.35f, 0.22f)
        val contentColor = Color.hsv(hue, 0.30f, 0.97f)
        Pair(containerColor, contentColor)
    } else {
        val containerColor = Color.hsv(hue, 0.14f, 0.96f)
        val contentColor = Color.hsv(hue, 0.85f, 0.34f)
        Pair(containerColor, contentColor)
    }
}

fun computeCategoryColors(name: String, isDark: Boolean): Pair<Color, Color> {
    val hue = ((name.hashCode() and 0x7FFFFFFF) % 360).toFloat()
    return computeCategoryColorsForHue(hue, isDark)
}

/**
 * Deterministically computes a theme-aware, WCAG-AA balanced (containerColor, contentColor) pair
 * from a category name. Uses [LocalIsDarkTheme] so manual Light/Dark overrides stay accurate.
 */
@Composable
fun getCategoryColors(name: String): Pair<Color, Color> {
    val isDark = LocalIsDarkTheme.current
    return remember(name, isDark) { computeCategoryColors(name, isDark) }
}
