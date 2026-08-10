package com.linz.smartgallery.ui.gallery

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.State
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import android.util.Log
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.selection.DragSelectionMode
import com.linz.smartgallery.domain.selection.DragSelectionSession
import com.linz.smartgallery.domain.selection.dragSelectionMode
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope

fun Modifier.dragMediaSelection(
    gridState: LazyGridState,
    mediaByKey: Map<String, MediaItem>,
    selectedKeys: State<Set<String>>,
    hapticFeedback: HapticFeedback,
    onSelectionChange: (MediaItem, Boolean) -> Unit,
): Modifier = pointerInput(gridState, mediaByKey) {
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val start = mediaAt(gridState, mediaByKey, longPress.position) ?: return@awaitEachGesture
            val startKey = mediaKey(start)
            val session = DragSelectionSession(dragSelectionMode(startKey in selectedKeys.value))
            val startedAt = System.nanoTime()
            val shouldSelect = session.mode == DragSelectionMode.SELECT
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            longPress.consume()
            var pointerPosition = longPress.position

            fun applyAt(position: Offset) {
                val item = mediaAt(gridState, mediaByKey, position) ?: return
                val key = mediaKey(item)
                if (session.visit(key)) onSelectionChange(item, shouldSelect)
            }

            fun applySegment(from: Offset, to: Offset) {
                val distance = (to - from).getDistance()
                val steps = (distance / DRAG_SAMPLE_PX).toInt().coerceAtLeast(1)
                repeat(steps + 1) { step ->
                    val fraction = step.toFloat() / steps
                    applyAt(from + (to - from) * fraction)
                }
            }

            applyAt(pointerPosition)
            var autoScrollSteps = 0
            var autoScrollDistancePx = 0f
            var measuredViewportStart = 0f
            var measuredViewportEnd = 0f
            val autoScroll = launch {
                // Take ownership after long press so the grid's ordinary drag mutator
                // cannot cancel edge auto-scroll while the pointer remains down.
                gridState.scroll(MutatePriority.PreventUserInput) {
                    while (isActive) {
                        withFrameNanos { }
                        val viewportStart = gridState.layoutInfo.viewportStartOffset.toFloat()
                        val viewportEnd = gridState.layoutInfo.viewportEndOffset.toFloat()
                        measuredViewportStart = viewportStart
                        measuredViewportEnd = viewportEnd
                        val viewportHeight = (viewportEnd - viewportStart).coerceAtLeast(1f)
                        val zone = (viewportHeight * EDGE_ZONE_FRACTION).coerceAtLeast(MIN_EDGE_ZONE_PX)
                        val delta = when {
                            pointerPosition.y < viewportStart + zone ->
                                -MAX_AUTO_SCROLL_PX * ((viewportStart + zone - pointerPosition.y) / zone).coerceIn(0f, 1f)
                            pointerPosition.y > viewportEnd - zone ->
                                MAX_AUTO_SCROLL_PX * ((pointerPosition.y - (viewportEnd - zone)) / zone).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        if (delta != 0f) {
                            val consumed = scrollBy(delta)
                            if (consumed != 0f) {
                                autoScrollSteps += 1
                                autoScrollDistancePx += consumed
                                applyAt(pointerPosition)
                            }
                        }
                    }
                }
            }
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val previousPosition = pointerPosition
                    pointerPosition = change.position
                    applySegment(previousPosition, pointerPosition)
                    change.consume()
                }
            } finally {
                autoScroll.cancel()
                Log.i(
                    TAG,
                        "Drag selection completed: mode=${session.mode}, visited=${session.visitedCount}, " +
                        "autoScrollSteps=$autoScrollSteps, autoScrollPx=${autoScrollDistancePx.toInt()}, " +
                        "pointerY=${pointerPosition.y.toInt()}, viewport=${measuredViewportStart.toInt()}..${measuredViewportEnd.toInt()}, " +
                        "elapsed=${(System.nanoTime() - startedAt) / 1_000_000L} ms",
                )
            }
        }
    }
}

fun Modifier.pinchGridDensity(
    minColumns: Int,
    maxColumns: Int,
    currentColumns: () -> Int,
    onColumnsChange: (Int) -> Unit,
): Modifier = pointerInput(minColumns, maxColumns) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var accumulatedZoom = 1f
        var pinching = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val pressed = event.changes.count { it.pressed }
            if (pressed >= 2) {
                pinching = true
                accumulatedZoom *= event.calculateZoom()
                event.changes.forEach { it.consume() }
                val columns = currentColumns()
                when {
                    accumulatedZoom >= ZOOM_IN_THRESHOLD && columns > minColumns -> {
                        onColumnsChange(columns - 1)
                        accumulatedZoom = 1f
                    }
                    accumulatedZoom <= ZOOM_OUT_THRESHOLD && columns < maxColumns -> {
                        onColumnsChange(columns + 1)
                        accumulatedZoom = 1f
                    }
                }
            }
        } while (event.changes.any { it.pressed })
        if (!pinching) return@awaitEachGesture
    }
}

private fun mediaAt(
    gridState: LazyGridState,
    mediaByKey: Map<String, MediaItem>,
    position: Offset,
): MediaItem? {
    val info = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
        val key = item.key as? String ?: return@firstOrNull false
        key in mediaByKey &&
            position.x >= item.offset.x && position.x < item.offset.x + item.size.width &&
            position.y >= item.offset.y && position.y < item.offset.y + item.size.height
    } ?: return null
    return mediaByKey[info.key as String]
}

private fun mediaKey(item: MediaItem): String = "media:${item.mediaType}:${item.id}"

private const val EDGE_ZONE_FRACTION = 0.12f
private const val MIN_EDGE_ZONE_PX = 72f
private const val MAX_AUTO_SCROLL_PX = 24f
private const val DRAG_SAMPLE_PX = 48f
private const val ZOOM_IN_THRESHOLD = 1.20f
private const val ZOOM_OUT_THRESHOLD = 0.83f
private const val TAG = "GalleryGestures"
