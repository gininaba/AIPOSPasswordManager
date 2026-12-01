package com.aipos.aipospm

import androidx.compose.ui.graphics.Color
import com.aipos.aipospm.ui.components.computeCategoryColorsForHue
import com.aipos.aipospm.ui.theme.DarkSemanticColors
import com.aipos.aipospm.ui.theme.LightSemanticColors
import com.aipos.aipospm.ui.theme.SurfaceContainerLowDark
import com.aipos.aipospm.ui.theme.SurfaceContainerLowLight
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class UiThemeTokenTest {

    private fun relativeLuminance(color: Color): Double {
        fun channel(c: Float): Double {
            val v = c.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun testLightSemanticColorsMeetWcagAA() {
        assertTrue(
            "Light success on SurfaceContainerLow >= 4.5",
            contrastRatio(LightSemanticColors.success, SurfaceContainerLowLight) >= 4.5
        )
        assertTrue(
            "Light warning on SurfaceContainerLow >= 4.5",
            contrastRatio(LightSemanticColors.warning, SurfaceContainerLowLight) >= 4.5
        )
        assertTrue(
            "Light danger on SurfaceContainerLow >= 4.5",
            contrastRatio(LightSemanticColors.danger, SurfaceContainerLowLight) >= 4.5
        )
        assertTrue(
            "Light onSuccessContainer >= 4.5",
            contrastRatio(LightSemanticColors.onSuccessContainer, LightSemanticColors.successContainer) >= 4.5
        )
        assertTrue(
            "Light onWarningContainer >= 4.5",
            contrastRatio(LightSemanticColors.onWarningContainer, LightSemanticColors.warningContainer) >= 4.5
        )
        assertTrue(
            "Light onDangerContainer >= 4.5",
            contrastRatio(LightSemanticColors.onDangerContainer, LightSemanticColors.dangerContainer) >= 4.5
        )
    }

    @Test
    fun testDarkSemanticColorsMeetWcagAA() {
        assertTrue(
            "Dark success on SurfaceContainerLow >= 4.5",
            contrastRatio(DarkSemanticColors.success, SurfaceContainerLowDark) >= 4.5
        )
        assertTrue(
            "Dark warning on SurfaceContainerLow >= 4.5",
            contrastRatio(DarkSemanticColors.warning, SurfaceContainerLowDark) >= 4.5
        )
        assertTrue(
            "Dark danger on SurfaceContainerLow >= 4.5",
            contrastRatio(DarkSemanticColors.danger, SurfaceContainerLowDark) >= 4.5
        )
        assertTrue(
            "Dark onSuccessContainer >= 4.5",
            contrastRatio(DarkSemanticColors.onSuccessContainer, DarkSemanticColors.successContainer) >= 4.5
        )
        assertTrue(
            "Dark onWarningContainer >= 4.5",
            contrastRatio(DarkSemanticColors.onWarningContainer, DarkSemanticColors.warningContainer) >= 4.5
        )
        assertTrue(
            "Dark onDangerContainer >= 4.5",
            contrastRatio(DarkSemanticColors.onDangerContainer, DarkSemanticColors.dangerContainer) >= 4.5
        )
    }

    @Test
    fun testCategoryColorsMeetWcagAAAcrossAll360Hues() {
        for (hue in 0 until 360 step 5) {
            val (lightBg, lightFg) = computeCategoryColorsForHue(hue.toFloat(), isDark = false)
            val lightRatio = contrastRatio(lightFg, lightBg)
            assertTrue("Light category hue=$hue contrast=$lightRatio < 4.5", lightRatio >= 4.5)

            val (darkBg, darkFg) = computeCategoryColorsForHue(hue.toFloat(), isDark = true)
            val darkRatio = contrastRatio(darkFg, darkBg)
            assertTrue("Dark category hue=$hue contrast=$darkRatio < 4.5", darkRatio >= 4.5)
        }
    }
}

