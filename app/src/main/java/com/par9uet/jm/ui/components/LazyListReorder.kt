package com.par9uet.jm.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.isActive
import kotlin.math.abs

@Composable
internal fun rememberLazyListReorder(
    listState: LazyListState,
    onMove: (from: String, to: String) -> Boolean,
    onDrop: () -> Unit = {},
) : LazyListReorder {
    val move = rememberUpdatedState(onMove)
    val drop = rememberUpdatedState(onDrop)
    val reorder = remember(listState) {
        LazyListReorder(listState, { from, to -> move.value(from, to) }, { drop.value() })
    }
    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    val speed = with(LocalDensity.current) { 480.dp.toPx() }
    LaunchedEffect(reorder.draggedKey, edge, speed) {
        if (reorder.draggedKey == null) return@LaunchedEffect
        var lastFrame = withFrameNanos { it }
        while (isActive) {
            val frame = withFrameNanos { it }
            val elapsed = ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
            lastFrame = frame
            val layout = listState.layoutInfo
            val edgeSize = minOf(edge, (layout.viewportEndOffset - layout.viewportStartOffset) / 3f)
                .coerceAtLeast(1f)
            val top = layout.viewportStartOffset + edgeSize
            val bottom = layout.viewportEndOffset - edgeSize
            val direction = when {
                reorder.center < top -> ((reorder.center - top) / edgeSize).coerceAtLeast(-1f)
                reorder.center > bottom -> ((reorder.center - bottom) / edgeSize).coerceAtMost(1f)
                else -> 0f
            }
            if (direction != 0f) listState.scrollBy(direction * speed * elapsed)
            reorder.reorderIfNeeded()
        }
    }
    return reorder
}

internal class LazyListReorder(
    private val listState: LazyListState,
    private val onMove: (String, String) -> Boolean,
    private val onDrop: () -> Unit,
) {
    var draggedKey by mutableStateOf<String?>(null)
        private set
    private var draggedTop by mutableFloatStateOf(0f)
    private var draggedHeight = 0
    private var pendingIndex: Int? = null
    val center: Float get() = draggedTop + draggedHeight / 2f

    fun start(key: String): Boolean {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return false
        if (draggedKey != null) return false
        draggedTop = item.offset.toFloat()
        draggedHeight = item.size
        pendingIndex = null
        draggedKey = key
        return true
    }

    fun drag(key: String, delta: Float) {
        if (draggedKey != key) return
        draggedTop += delta
        reorderIfNeeded()
    }

    fun finish(key: String) {
        if (draggedKey != key) return
        reorderIfNeeded()
        draggedKey = null
        pendingIndex = null
        onDrop()
    }

    fun reorderIfNeeded() {
        val key = draggedKey ?: return
        val layout = listState.layoutInfo
        val current = layout.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        // The item still has its old index until LazyColumn measures the committed swap.
        if (pendingIndex != null && current.index != pendingIndex) return
        pendingIndex = null
        val clampedCenter = center.coerceIn(
            layout.viewportStartOffset.toFloat(),
            layout.viewportEndOffset.toFloat(),
        )
        // Each section supplies a distinct content type. Headers and other sections
        // are not reorder targets, even when they are within reach of the gesture.
        val target = layout.visibleItemsInfo.asSequence()
            .filter { it.contentType == current.contentType && it.key is String }
            .minByOrNull { abs(it.offset + it.size / 2f - clampedCenter) } ?: return
        val targetKey = target.key as? String ?: return
        if (targetKey == key || !onMove(key, targetKey)) return
        pendingIndex = target.index
        val firstIndex = listState.firstVisibleItemIndex
        if (firstIndex in minOf(current.index, target.index)..maxOf(current.index, target.index)) {
            listState.requestScrollToItem(firstIndex, listState.firstVisibleItemScrollOffset)
        }
    }

    fun Modifier.draggedRow(key: String): Modifier = this
        .zIndex(if (draggedKey == key) 1f else 0f)
        .graphicsLayer {
            if (draggedKey == key) {
                val top = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset
                translationY = if (top == null) 0f else draggedTop - top
            } else {
                translationY = 0f
            }
        }
}

@Composable
internal fun LazyListReorderHandle(reorder: LazyListReorder, key: String, label: String) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .pointerInput(reorder, key, haptics) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        if (reorder.start(key)) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        reorder.drag(key, amount.y)
                    },
                    onDragEnd = { reorder.finish(key) },
                    onDragCancel = { reorder.finish(key) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val fontSize = LocalTextStyle.current.fontSize
        Icon(
            Icons.Default.Menu,
            contentDescription = "长按拖动${label}排序",
            modifier = Modifier.size(with(LocalDensity.current) { fontSize.toDp() }),
        )
    }
}
