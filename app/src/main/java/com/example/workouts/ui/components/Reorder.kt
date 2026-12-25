package com.example.workouts.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A column of equal-height rows that can be picked up with a long press and dragged to a new
 * position, or dragged away to a bin. Rows are drawn in the order of [items]; a drag only moves
 * them visually until the finger lifts, then [onReorder] receives the new id order and the
 * caller persists it. If [trash] is given and the finger is released over the bin, [onRemove]
 * is called instead and the row hides until the data drops it.
 *
 * Every row must be exactly [rowHeight] tall, and [divider] (drawn between rows) exactly
 * [dividerHeight], so a slot is a fixed size and no measuring is needed.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    key: (T) -> Long,
    rowHeight: Dp,
    dividerHeight: Dp,
    enabled: Boolean,
    onReorder: (List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    trash: TrashState? = null,
    onRemove: (Long) -> Unit = {},
    divider: @Composable () -> Unit,
    row: @Composable (item: T, lifted: Boolean) -> Unit,
) {
    val slot = with(LocalDensity.current) { (rowHeight + dividerHeight).toPx() }
    val ids = items.map(key)
    var display by remember { mutableStateOf(ids) }
    var dragged by remember { mutableStateOf<Long?>(null) }
    var removed by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(ids) {
        if (dragged == null) display = ids
        if (removed != null && removed !in ids) removed = null
    }

    Column(modifier) {
        items.forEachIndexed { i, item ->
            val id = key(item)
            if (i > 0) divider()
            key(id) {
                val pos = remember { Animatable(i * slot) }     // absolute y of this row within the column
                val shift = remember { Animatable(0f) }         // sideways follow while dragging
                val scope = rememberCoroutineScope()
                val haptic = LocalHapticFeedback.current
                val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
                val lifted = dragged == id
                val hidden = removed == id
                val shown = display.indexOf(id).let { if (it < 0) i else it }
                LaunchedEffect(shown, lifted) {
                    if (!lifted) pos.animateTo(shown * slot, spring(stiffness = Spring.StiffnessMediumLow))
                }
                val scale by animateFloatAsState(if (lifted) 1.03f else 1f, label = "lift")

                Box(
                    Modifier
                        .onGloballyPositioned { coords[0] = it }
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            translationY = pos.value - i * slot
                            translationX = shift.value
                            scaleX = scale; scaleY = scale
                            alpha = if (hidden) 0f else 1f
                        }
                        .pointerInput(enabled, slot) {
                            if (!enabled) return@pointerInput
                            var pickup = 0f
                            var startRoot = Offset.Zero
                            var raw = Offset.Zero
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start ->
                                    pickup = pos.value; raw = Offset.Zero; dragged = id
                                    startRoot = coords[0]?.localToRoot(start) ?: start
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    trash?.drag = DragInfo(id, startRoot)
                                },
                                onDrag = { change, delta ->
                                    change.consume()
                                    raw += delta
                                    val y = pickup + raw.y
                                    scope.launch { pos.snapTo(y); shift.snapTo(if (trash != null) raw.x else 0f) }
                                    trash?.drag = DragInfo(id, startRoot + raw)
                                    val last = display.size - 1
                                    val want = (y / slot).roundToInt().coerceIn(0, last)
                                    val cur = display.indexOf(id)
                                    if (cur >= 0 && want != cur) {
                                        display = display.toMutableList().apply { removeAt(cur); add(want, id) }
                                    }
                                },
                                onDragEnd = {
                                    dragged = null
                                    val pointer = startRoot + raw
                                    trash?.drag = null
                                    if (trash != null && trash.hit(pointer)) {
                                        removed = id; display = ids; onRemove(id)
                                    } else {
                                        scope.launch { shift.animateTo(0f) }
                                        onReorder(display)
                                    }
                                },
                                onDragCancel = {
                                    dragged = null; trash?.drag = null; display = ids
                                    scope.launch { shift.animateTo(0f) }
                                },
                            )
                        },
                ) { row(item, lifted) }
            }
        }
    }
}
