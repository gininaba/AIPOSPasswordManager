package com.aipos.aipospm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Theme-aware semantic status color roles (WCAG AA >= 4.5:1 verified in both Light & Dark schemes).
 * Stays visually meaningful and accessible even when Android 12+ Dynamic Color is active.
 */
@Immutable
data class AiposSemanticColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color
)

val LightSemanticColors = AiposSemanticColors(
    success = SuccessLight,
    successContainer = SuccessContainerLight,
    onSuccessContainer = OnSuccessContainerLight,
    warning = WarningLight,
    warningContainer = WarningContainerLight,
    onWarningContainer = OnWarningContainerLight,
    danger = DangerLight,
    dangerContainer = DangerContainerLight,
    onDangerContainer = OnDangerContainerLight
)

val DarkSemanticColors = AiposSemanticColors(
    success = SuccessDark,
    successContainer = SuccessContainerDark,
    onSuccessContainer = OnSuccessContainerDark,
    warning = WarningDark,
    warningContainer = WarningContainerDark,
    onWarningContainer = OnWarningContainerDark,
    danger = DangerDark,
    dangerContainer = DangerContainerDark,
    onDangerContainer = OnDangerContainerDark
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

val LocalIsDarkTheme = staticCompositionLocalOf { false }

val LocalReducedMotion = staticCompositionLocalOf { false }

val MaterialTheme.semanticColors: AiposSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalSemanticColors.current

