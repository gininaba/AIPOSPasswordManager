package com.aipos.aipospm.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Centers content horizontally while capping maximum readable width on wide windows
 * (landscape phones, foldables, tablets, and desktop/split-screen windows).
 */
@Composable
fun AdaptiveCenteredBox(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 640.dp,
    contentAlignment: Alignment = Alignment.TopCenter,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxWidth),
            content = content
        )
    }
}

fun Modifier.adaptiveContentWidth(maxWidth: Dp = 640.dp): Modifier =
    this
        .fillMaxWidth()
        .widthIn(max = maxWidth)

