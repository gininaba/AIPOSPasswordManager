package com.aipos.aipospm.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure Jetpack Compose long-press drag-and-drop state for LazyColumn items in Custom Order mode.
 * Supports smooth visual item swapping, haptic ticks, automatic edge scrolling, and section
 * boundary rules (e.g., keeping pinned favorites within the Favorites section).
 */
class DragReorderState(
    val lazyListState: LazyListState,
    private val scope: CoroutineScope,
    private val haptic: HapticFeedback,
    private val onPreviewMove: (fromIndex: Int, toIndex: Int) -> Boolean,
    private val onDragComplete: (startIndex: Int, endIndex: Int) -> Unit,
    private val onDragCancelCallback: () -> Unit = {}
) {
    var draggingItemKey by mutableStateOf<Any?>(null)
        private set
    var draggingItemIndex by mutableIntStateOf(-1)
        private set
    var draggingItemOffset by mutableFloatStateOf(0f)
        private set

    private var initialDragIndex: Int = -1
    private var initialItemInfo: LazyListItemInfo? = null
    private var autoScrollJob: Job? = null

    val isDragging: Boolean
        get() = draggingItemKey != null

    fun onDragStart(pointerY: Float) {
        val adjustedY = pointerY.toInt() - lazyListState.layoutInfo.beforeContentPadding
        val hitItem = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
            adjustedY in item.offset..(item.offset + item.size)
        } ?: return

        draggingItemKey = hitItem.key
        draggingItemIndex = hitItem.index
        initialDragIndex = hitItem.index
        initialItemInfo = hitItem
        draggingItemOffset = 0f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun onDrag(deltaY: Float) {
        if (!isDragging) return
        draggingItemOffset += deltaY

        val currentItem = lazyListState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == draggingItemKey } ?: return

        val draggedTop = currentItem.offset + draggingItemOffset
        val draggedCenter = draggedTop + currentItem.size / 2f

        // Check whether the dragged card's center crossed an adjacent visible item
        val targetItem = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { other ->
            other.key != draggingItemKey &&
                draggedCenter.toInt() in other.offset..(other.offset + other.size)
        }

        if (targetItem != null && targetItem.index != draggingItemIndex) {
            val from = draggingItemIndex
            val to = targetItem.index
            if (onPreviewMove(from, to)) {
                draggingItemOffset -= (targetItem.offset - currentItem.offset)
                draggingItemIndex = to
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

        // Smooth edge auto-scrolling when dragging near top or bottom of the list viewport
        val viewportStart = lazyListState.layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = lazyListState.layoutInfo.viewportEndOffset.toFloat()
        val edgeThreshold = 140f

        val overscroll = when {
            draggedTop < viewportStart + edgeThreshold -> -18f
            (draggedTop + currentItem.size) > viewportEnd - edgeThreshold -> 18f
            else -> 0f
        }

        if (overscroll != 0f) {
            if (autoScrollJob?.isActive != true) {
                autoScrollJob = scope.launch {
                    while (isDragging) {
                        val consumed = lazyListState.scrollBy(overscroll)
                        if (consumed == 0f) break
                        delay(16L)
                    }
                }
            }
        } else {
            autoScrollJob?.cancel()
            autoScrollJob = null
        }
    }

    fun onDragEnd() {
        autoScrollJob?.cancel()
        autoScrollJob = null
        val start = initialDragIndex
        val end = draggingItemIndex
        reset()
        if (start >= 0 && end >= 0 && start != end) {
            onDragComplete(start, end)
        }
    }

    fun onDragCancel() {
        autoScrollJob?.cancel()
        autoScrollJob = null
        reset()
        onDragCancelCallback()
    }

    private fun reset() {
        draggingItemKey = null
        draggingItemIndex = -1
        initialDragIndex = -1
        initialItemInfo = null
        draggingItemOffset = 0f
    }
}

@Composable
fun rememberDragReorderState(
    lazyListState: LazyListState,
    haptic: HapticFeedback,
    onPreviewMove: (fromIndex: Int, toIndex: Int) -> Boolean,
    onDragComplete: (startIndex: Int, endIndex: Int) -> Unit,
    onDragCancel: () -> Unit = {}
): DragReorderState {
    val scope = rememberCoroutineScope()
    val latestPreviewMove by rememberUpdatedState(onPreviewMove)
    val latestDragComplete by rememberUpdatedState(onDragComplete)
    val latestDragCancel by rememberUpdatedState(onDragCancel)

    return remember(lazyListState) {
        DragReorderState(
            lazyListState = lazyListState,
            scope = scope,
            haptic = haptic,
            onPreviewMove = { from, to -> latestPreviewMove(from, to) },
            onDragComplete = { start, end -> latestDragComplete(start, end) },
            onDragCancelCallback = { latestDragCancel() }
        )
    }
}

fun Modifier.dragReorderPointerInput(
    enabled: Boolean,
    state: DragReorderState
): Modifier {
    if (!enabled) return this
    return pointerInput(state, enabled) {
        detectDragGesturesAfterLongPress(
            onDragStart = { offset -> state.onDragStart(offset.y) },
            onDrag = { change, dragAmount ->
                change.consume()
                state.onDrag(dragAmount.y)
            },
            onDragEnd = { state.onDragEnd() },
            onDragCancel = { state.onDragCancel() }
        )
    }
}

