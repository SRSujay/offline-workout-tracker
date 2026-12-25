package com.example.workouts.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.workouts.ui.theme.LocalPalette
import com.example.workouts.ui.theme.glass

@Composable
fun GlassChip(text: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(
        modifier
            .height(34.dp)
            .glass(17.dp, p)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = p.text)
    }
}

@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color? = null) {
    val p = LocalPalette.current
    Box(
        modifier
            .size(44.dp)
            .glass(22.dp, p)
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint ?: p.text, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun GlassTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(
        modifier
            .height(44.dp)
            .glass(22.dp, p)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = p.text, maxLines = 1, softWrap = false)
    }
}

/** The one bright action per screen. */
@Composable
fun BrightPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, glow: Color? = null, enabled: Boolean = true) {
    val p = LocalPalette.current
    Box(
        modifier
            .height(48.dp)
            .shadow(if (glow != null && enabled) 18.dp else 6.dp, CircleShape, ambientColor = glow ?: p.shadow, spotColor = glow ?: p.shadow)
            .background(if (enabled) p.pill else p.pill.copy(alpha = 0.35f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = p.onPill, maxLines = 1, softWrap = false)
    }
}

/** The floating glass bar that holds the primary action at the bottom of a screen. */
@Composable
fun FloatingBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .shadow(24.dp, RoundedCornerShape(34.dp), ambientColor = p.shadow, spotColor = p.shadow)
            .height(68.dp)
            .glass(34.dp, p, fill = p.glassFill.copy(alpha = if (p.dark) 0.12f else 0.75f))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        content = content,
    )
}

@Composable
fun GlassPanel(modifier: Modifier = Modifier, radius: Dp = 28.dp, padding: Dp = 4.dp, clip: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier
            .fillMaxWidth()
            .glass(radius, p, clip = clip)
            .padding(padding),
        content = content,
    )
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier.fillMaxWidth().height(1.dp).background(p.glassEdge.copy(alpha = p.glassEdge.alpha * 0.7f)))
}

@Composable
fun Eyebrow(text: String, color: Color? = null) {
    val p = LocalPalette.current
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = color ?: p.textSecondary, fontWeight = FontWeight.SemiBold)
}

/** Small pill for a logged or pending set: "3 × 12". */
@Composable
fun SetPill(text: String, state: SetPillState, accent: Color, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val shape = CircleShape
    val base = Modifier.height(44.dp)
    val styled = when (state) {
        SetPillState.DONE -> base.then(if (selected) Modifier.border(2.dp, accent, shape) else Modifier).background(p.pill, shape)
        SetPillState.CURRENT -> base.border(1.5.dp, accent, shape).background(accent.copy(alpha = 0.14f), shape)
        SetPillState.PENDING -> base.border(1.dp, p.glassEdge, shape).background(p.glassFill.copy(alpha = p.glassFill.alpha * 0.6f), shape)
    }
    Box(
        styled.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1, softWrap = false,
            color = when (state) { SetPillState.DONE -> p.onPill; SetPillState.CURRENT -> p.text; SetPillState.PENDING -> p.textSecondary },
        )
    }
}

enum class SetPillState { DONE, CURRENT, PENDING }
