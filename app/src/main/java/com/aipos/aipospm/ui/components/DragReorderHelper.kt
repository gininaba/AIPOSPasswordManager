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
    private var pointerYInViewport: Float = 0f
    private var grabOffsetInItem: Float = 0f
    private var autoScrollJob: Job? = null

    val isDragging: Boolean
        get() = draggingItemKey != null

    fun onDragStart(pointerY: Float) {
        val adjustedY = pointerY - lazyListState.layoutInfo.beforeContentPadding
        val hitItem = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
            adjustedY.toInt() in item.offset..(item.offset + item.size)
        } ?: return

        draggingItemKey = hitItem.key
        draggingItemIndex = hitItem.index
        initialDragIndex = hitItem.index
        initialItemInfo = hitItem
        pointerYInViewport = adjustedY
        grabOffsetInItem = adjustedY - hitItem.offset
        draggingItemOffset = 0f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun onDrag(pointerY: Float, deltaY: Float) {
        if (!isDragging) return
        pointerYInViewport = pointerY - lazyListState.layoutInfo.beforeContentPadding

        val currentItem = lazyListState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == draggingItemKey }

        if (currentItem != null) {
            // Pin card directly to the finger's Y position (prevents any cumulative drift during auto-scroll)
            draggingItemOffset = (pointerYInViewport - grabOffsetInItem) - currentItem.offset
        } else {
            draggingItemOffset += deltaY
        }

        checkAndPerformSwap()
        updateEdgeAutoScroll()
    }

    private fun checkAndPerformSwap() {
        val currentItem = lazyListState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == draggingItemKey } ?: return

        val desiredTop = pointerYInViewport - grabOffsetInItem
        val draggedCenter = desiredTop + currentItem.size / 2f

        val targetItem = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { other ->
            other.key != draggingItemKey &&
                draggedCenter.toInt() in other.offset..(other.offset + other.size)
        }

        if (targetItem != null && targetItem.index != draggingItemIndex) {
            val from = draggingItemIndex
            val to = targetItem.index
            val firstVisibleIndex = lazyListState.firstVisibleItemIndex
            val firstVisibleOffset = lazyListState.firstVisibleItemScrollOffset
            val touchesFirstVisible = from == firstVisibleIndex || to == firstVisibleIndex

            if (onPreviewMove(from, to)) {
                draggingItemIndex = to
                // Keep visual top locked to the finger across the layout swap
                draggingItemOffset = desiredTop - targetItem.offset
                // Prevent LazyColumn from scrolling the viewport when swapping the anchored top item (index 0)
                if (touchesFirstVisible) {
                    lazyListState.requestScrollToItem(firstVisibleIndex, firstVisibleOffset)
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    private fun updateEdgeAutoScroll() {
        val currentItem = lazyListState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == draggingItemKey }
        val itemSize = currentItem?.size ?: initialItemInfo?.size ?: 0
        val desiredTop = pointerYInViewport - grabOffsetInItem

        val viewportStart = lazyListState.layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = lazyListState.layoutInfo.viewportEndOffset.toFloat()
        val edgeThreshold = 150f

        val overscroll = computeEdgeAutoScrollDelta(
            desiredTop = desiredTop,
            itemSize = itemSize,
            viewportStart = viewportStart,
            viewportEnd = viewportEnd,
            edgeThreshold = edgeThreshold
        )

        if (overscroll != 0f) {
            if (autoScrollJob?.isActive != true) {
                autoScrollJob = scope.launch {
                    while (isDragging) {
                        val step = computeEdgeAutoScrollDelta(
                            desiredTop = pointerYInViewport - grabOffsetInItem,
                            itemSize = lazyListState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == draggingItemKey }?.size
                                ?: initialItemInfo?.size ?: 0,
                            viewportStart = lazyListState.layoutInfo.viewportStartOffset.toFloat(),
                            viewportEnd = lazyListState.layoutInfo.viewportEndOffset.toFloat(),
                            edgeThreshold = edgeThreshold
                        )
                        if (step == 0f) break
                        val consumed = lazyListState.scrollBy(step)
                        if (consumed == 0f) break

                        // Keep the dragged item locked to finger level as the list scrolls underneath
                        val refreshed = lazyListState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.key == draggingItemKey }
                        if (refreshed != null) {
                            draggingItemOffset = (pointerYInViewport - grabOffsetInItem) - refreshed.offset
                        } else {
                            draggingItemOffset += consumed
                        }
                        checkAndPerformSwap()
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
        pointerYInViewport = 0f
        grabOffsetInItem = 0f
        draggingItemOffset = 0f
    }
}

internal fun computeEdgeAutoScrollDelta(
    desiredTop: Float,
    itemSize: Int,
    viewportStart: Float,
    viewportEnd: Float,
    edgeThreshold: Float = 150f,
    minSpeed: Float = 8f,
    maxSpeed: Float = 24f
): Float {
    val desiredBottom = desiredTop + itemSize
    return when {
        desiredTop < viewportStart + edgeThreshold -> {
            val ratio = ((viewportStart + edgeThreshold - desiredTop) / edgeThreshold).coerceIn(0f, 1f)
            -(minSpeed + (maxSpeed - minSpeed) * ratio)
        }
        desiredBottom > viewportEnd - edgeThreshold -> {
            val ratio = ((desiredBottom - (viewportEnd - edgeThreshold)) / edgeThreshold).coerceIn(0f, 1f)
            minSpeed + (maxSpeed - minSpeed) * ratio
        }
        else -> 0f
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
                state.onDrag(change.position.y, dragAmount.y)
            },
            onDragEnd = { state.onDragEnd() },
            onDragCancel = { state.onDragCancel() }
        )
    }
}

