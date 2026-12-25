package com.example.workouts.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.workouts.ui.theme.LocalPalette
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/** Where a long-pressed element is right now, in root (window) coordinates. */
data class DragInfo(val id: Long, val pointer: Offset)

/**
 * Screen-level state for "drag it to the bin": remembers the live drag and the bin's bounds,
 * and answers whether the finger is over the bin. One per screen.
 */
class TrashState {
    var drag by mutableStateOf<DragInfo?>(null)
    var bounds by mutableStateOf<Rect?>(null)
    val over: Boolean get() = drag?.let { d -> bounds?.contains(d.pointer) == true } ?: false
    fun hit(pointer: Offset): Boolean = bounds?.contains(pointer) == true
}

@Composable
fun rememberTrashState(): TrashState {
    val state = remember { TrashState() }
    val haptic = LocalHapticFeedback.current
    val over = state.over
    LaunchedEffect(over) { if (over) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    return state
}

/** The bin itself. Fills the floating bar while something is being dragged. */
@Composable
fun TrashZone(state: TrashState, label: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val over = state.over
    val red = Color(0xFFFF5A4E)
    Row(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { state.bounds = it.boundsInRoot() }
            .background(if (over) red.copy(alpha = 0.22f) else Color.Transparent, RoundedCornerShape(24.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.Delete, contentDescription = null, tint = if (over) red else p.text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(if (over) "Release to remove" else label, style = MaterialTheme.typography.labelLarge, color = if (over) red else p.text)
    }
}

/**
 * Long-press, then drag this element anywhere; it follows the finger. On release [onDrop] gets
 * the finger's root position and returns true if it took the element (e.g. dropped on the bin),
 * in which case the element hides until the data removes it; otherwise it springs back.
 */
fun Modifier.dragToTrash(id: Long, enabled: Boolean, state: TrashState, onDrop: (Offset) -> Boolean): Modifier = composed {
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var lifted by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val scale by animateFloatAsState(if (lifted) 1.08f else 1f, label = "lift")

    this
        .onGloballyPositioned { coords[0] = it }
        .zIndex(if (lifted) 1f else 0f)
        .graphicsLayer {
            translationX = offset.value.x; translationY = offset.value.y
            scaleX = scale; scaleY = scale
            alpha = if (gone) 0f else 1f
        }
        .pointerInput(enabled, id) {
            if (!enabled) return@pointerInput
            var startRoot = Offset.Zero
            var raw = Offset.Zero
            detectDragGesturesAfterLongPress(
                onDragStart = { start ->
                    startRoot = coords[0]?.localToRoot(start) ?: start
                    raw = Offset.Zero; lifted = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.drag = DragInfo(id, startRoot)
                },
                onDrag = { change, delta ->
                    change.consume()
                    raw += delta
                    scope.launch { offset.snapTo(raw) }
                    state.drag = DragInfo(id, startRoot + raw)
                },
                onDragEnd = {
                    lifted = false
                    val pointer = startRoot + raw
                    state.drag = null
                    if (onDrop(pointer)) gone = true
                    else scope.launch { offset.animateTo(Offset.Zero, spring(stiffness = Spring.StiffnessMediumLow)) }
                },
                onDragCancel = {
                    lifted = false; state.drag = null
                    scope.launch { offset.animateTo(Offset.Zero, spring(stiffness = Spring.StiffnessMediumLow)) }
                },
            )
        }
}
