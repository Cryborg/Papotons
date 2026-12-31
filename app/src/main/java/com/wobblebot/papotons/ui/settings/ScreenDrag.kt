package com.wobblebot.papotons.ui.settings

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback

/** The drag of a row of the screens list: one at a time. */
@Stable
internal class ScreenDrag {
    /** The dragged screen, `null` without a drag. */
    var screenId by mutableStateOf<Long?>(null)
        private set

    /** Since the press, in pixels. Changes every frame: read only in `graphicsLayer`, a `derivedStateOf` and on drop. */
    var offset by mutableFloatStateOf(0f)

    /** Dropped on another rank: the row keeps its offset until the new order, or it would come back one frame to its place. */
    var isDropped by mutableStateOf(false)

    fun start(screenId: Long) {
        this.screenId = screenId
        offset = 0f
        isDropped = false
    }

    fun clear() {
        screenId = null
        offset = 0f
        isDropped = false
    }

    /** A row is off its place: dragged, or dropped while [isAwaitingOrder] (the new order is not read yet). */
    fun isLifted(isAwaitingOrder: Boolean): Boolean = screenId != null && (!isDropped || isAwaitingOrder)

    /** The offset to draw for the row of [screenId]. */
    fun offsetOf(screenId: Long, isAwaitingOrder: Boolean): Float =
        if (this.screenId == screenId && isLifted(isAwaitingOrder)) offset else 0f
}

/**
 * How far the row at [rowIndex] moves to make way for the row dragged from [fromIndex], which would land on
 * [toIndex]: by the dragged row's [draggedHeight], toward the place it left.
 */
internal fun makeWayOffset(rowIndex: Int, fromIndex: Int, toIndex: Int, draggedHeight: Int): Float = when (rowIndex) {
    in (fromIndex + 1)..toIndex -> -draggedHeight.toFloat()
    in toIndex until fromIndex -> draggedHeight.toFloat()
    else -> 0f
}

/**
 * The rank where the row at [fromIndex] dragged by [offset] pixels lands, from the rows' heights: it passes a
 * neighbor once it covered half of it.
 */
internal fun dropIndex(heights: List<Int>, fromIndex: Int, offset: Float): Int {
    var index = fromIndex
    var passed = 0f
    if (offset > 0) {
        while (index < heights.lastIndex && offset >= passed + heights[index + 1] / 2f) passed += heights[++index]
    } else {
        while (index > 0 && -offset >= passed + heights[index - 1] / 2f) passed += heights[--index]
    }
    return index
}

/**
 * The handle follows the finger from the press, without a long press: it has no other gesture. It consumes
 * the drag, so the page does not scroll under it. Inert when [canDrag] is false, the page then scrolls under
 * the finger; a second finger on another handle during a drag is ignored.
 */
@Composable
internal fun Modifier.screenDragHandle(screenId: Long, drag: ScreenDrag, canDrag: Boolean, onDrop: (offset: Float) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentOnDrop by rememberUpdatedState(onDrop)
    return pointerInput(screenId, canDrag) {
        if (!canDrag) return@pointerInput
        var isOwner = false
        try {
            detectVerticalDragGestures(
                onDragStart = {
                    isOwner = drag.screenId == null
                    if (isOwner) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        drag.start(screenId)
                    }
                },
                onVerticalDrag = { change, amount ->
                    change.consume()
                    if (isOwner) drag.offset += amount
                },
                onDragEnd = {
                    if (isOwner) {
                        isOwner = false
                        currentOnDrop(drag.offset)
                    }
                },
                onDragCancel = {
                    if (isOwner) {
                        isOwner = false
                        drag.clear()
                    }
                },
            )
        } finally {
            // Restarted mid-drag (the handles turned inert): the row must not stay lifted.
            if (isOwner) drag.clear()
        }
    }
}
