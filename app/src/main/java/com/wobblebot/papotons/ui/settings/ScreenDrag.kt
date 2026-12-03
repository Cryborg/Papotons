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

/** Le glisser d'une ligne de la liste des écrans : un seul à la fois. */
@Stable
internal class ScreenDrag {
    /** L'écran tiré, `null` sans glisser. */
    var screenId by mutableStateOf<Long?>(null)
        private set

    /** Depuis l'appui, en pixels. Change à chaque image : lu seulement dans `graphicsLayer`. */
    var offset by mutableFloatStateOf(0f)

    /** Lâché sur un autre rang : la ligne garde son décalage jusqu'au nouvel ordre, sinon elle reviendrait une image à sa place. */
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

    /** Le décalage à dessiner pour la ligne de [screenId] : [isAwaitingOrder] tant que le nouvel ordre n'est pas relu. */
    fun offsetOf(screenId: Long, isAwaitingOrder: Boolean): Float =
        if (this.screenId == screenId && (!isDropped || isAwaitingOrder)) offset else 0f
}

/**
 * Le rang où se pose la ligne de rang [fromIndex] tirée de [offset] pixels, d'après les hauteurs des lignes :
 * elle passe une voisine dès qu'elle en a parcouru la moitié.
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
 * La poignée suit le doigt dès l'appui, sans appui long : elle n'a pas d'autre geste. Elle consomme le
 * glisser, la page ne défile pas dessous. Inerte quand [canMove] est faux ; un second doigt sur une autre
 * poignée pendant un glisser est ignoré.
 */
@Composable
internal fun Modifier.screenDragHandle(screenId: Long, drag: ScreenDrag, canMove: Boolean, onDrop: (offset: Float) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentCanMove by rememberUpdatedState(canMove)
    val currentOnDrop by rememberUpdatedState(onDrop)
    return pointerInput(screenId) {
        var isOwner = false
        detectVerticalDragGestures(
            onDragStart = {
                isOwner = currentCanMove && drag.screenId == null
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
    }
}
