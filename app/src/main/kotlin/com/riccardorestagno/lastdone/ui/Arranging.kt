package com.riccardorestagno.lastdone.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

/** An order that changes while an item is held and dragged. The items have their ids as keys, and are all that is in the [list]. */
class Arranging(private val list: LazyListState, start: List<Long>, private val onArrange: (List<Long>) -> Unit) {
    var ids by mutableStateOf(start)
        private set

    /** The item that is held. */
    var held by mutableStateOf<Long?>(null)
        private set

    /** Where the held item's top is on the list, which follows the finger. */
    private var top by mutableFloatStateOf(0f)
    private var before = start

    private fun placed(id: Long?): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.find { it.key == id }

    /** How far the held item is drawn from its place. */
    fun shift(id: Long): Float = if (id != held) 0f else placed(id)?.let { top - it.offset } ?: 0f

    /** False when it can't be held, as while another one is: a second finger must not take over from the first. */
    fun hold(id: Long): Boolean {
        if (held != null) return false
        val item = placed(id) ?: return false
        before = ids
        top = item.offset.toFloat()
        held = id
        return true
    }

    fun drag(id: Long, by: Float) {
        if (id == held) top += by
    }

    /** The held item takes the place of the farthest one whose middle it has passed. */
    private fun takePlace() {
        val item = placed(held) ?: return
        val from = ids.indexOf(held)
        // The list has yet to be drawn in the order of the last step.
        if (item.index != from) return
        val bottom = top + item.size
        val shown = list.layoutInfo.visibleItemsInfo
        val to = shown.lastOrNull { it.index > from && bottom > it.offset + it.size / 2f } ?: shown.firstOrNull { it.index < from && top < it.offset + it.size / 2f } ?: return
        // The list holds on to its first item, and would scroll along with it.
        if (minOf(from, to.index) <= list.firstVisibleItemIndex) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        ids = ids.toMutableList().apply { add(to.index, removeAt(from)) }
    }

    /** Every item says this when it scrolls out of sight, also while another one is held. */
    fun drop(id: Long) {
        if (id != held) return
        takePlace()
        held = null
        if (ids != before) onArrange(ids)
    }

    /** For a reader of the screen, which can't drag. */
    fun step(id: Long, by: Int) {
        val from = ids.indexOf(id)
        ids = ids.toMutableList().apply { add((from + by).coerceIn(indices), removeAt(from)) }
        onArrange(ids)
    }

    /** How far the held item reaches past the part of the list that shows: up is below 0. */
    private fun pastEnd(margin: Float): Float {
        val item = placed(held) ?: return 0f
        val end = list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding
        return minOf(top - margin, 0f) + maxOf(top + item.size + margin - end, 0f)
    }

    /**
     * Moves the others out of the way of the held item, each time that the finger or the list has moved. At an end of
     * the list it also scrolls, faster the farther the item reaches past it.
     */
    @Composable
    fun Follow() {
        LaunchedEffect(this) { snapshotFlow { top to list.layoutInfo }.collect { takePlace() } }
        val margin = with(LocalDensity.current) { 24.dp.toPx() }
        LaunchedEffect(this) {
            snapshotFlow { pastEnd(margin) }.collectLatest { past ->
                while (past != 0f && list.scrollBy(past / 6) != 0f) withFrameNanos {}
            }
        }
    }
}

/** Lets an item be moved by holding it. After a clickable, so that letting go of it is not a tap. */
fun Modifier.movable(arranging: Arranging, id: Long, onHold: () -> Unit): Modifier = pointerInput(arranging, id) {
    detectDragGesturesAfterLongPress(
        onDragStart = { if (arranging.hold(id)) onHold() },
        onDragEnd = { arranging.drop(id) },
        onDragCancel = { arranging.drop(id) },
        onDrag = { change, by ->
            change.consume()
            arranging.drag(id, by.y)
        },
    )
}
