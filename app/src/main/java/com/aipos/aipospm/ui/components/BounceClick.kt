package com.aipos.aipospm.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.aipos.aipospm.ui.theme.LocalReducedMotion

/**
 * Returns true when the user has disabled or minimized system animations (Remove animations / 0x animator scale).
 */
fun isReducedMotionEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale <= 0f
    } catch (_: Exception) {
        false
    }
}

@Composable
fun rememberReducedMotion(): Boolean = LocalReducedMotion.current

/**
 * Subtle, Material 3-aligned tactile press feedback with standard Material ripple indication.
 * Automatically respects Android's reduced-motion setting.
 */
fun Modifier.bounceClick(
    onClick: () -> Unit
): Modifier = bounceClick(enableHaptic = true, onClick = onClick)

fun Modifier.bounceClick(
    enableHaptic: Boolean,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()

    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bounceClickScale"
    )

    this.graphicsLayer {
        if (!reducedMotion) {
            scaleX = scale
            scaleY = scale
        }
    }.clickable(
        interactionSource = interactionSource,
        indication = LocalIndication.current,
        onClick = {
            if (enableHaptic) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        }
    )
}

/**
 * Applies subtle press scaling to Material 3 Buttons/FABs using an existing InteractionSource,
 * automatically skipping scale animation when reduced motion is enabled.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pressScale"
    )

    this.graphicsLayer {
        if (!reducedMotion) {
            scaleX = scale
            scaleY = scale
        }
    }
}
