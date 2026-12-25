package com.example.workouts.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.workouts.domain.Bodies
import com.example.workouts.ui.app
import com.example.workouts.ui.components.BrightPill
import com.example.workouts.ui.components.Eyebrow
import com.example.workouts.ui.components.FloatingBar
import com.example.workouts.ui.components.GlassChip
import com.example.workouts.ui.components.GlassIconButton
import com.example.workouts.ui.components.GlassPanel
import com.example.workouts.ui.components.Hairline
import com.example.workouts.ui.components.ReorderableColumn
import com.example.workouts.ui.components.TrashZone
import com.example.workouts.ui.components.rememberTrashState
import com.example.workouts.ui.theme.LitSurface
import com.example.workouts.ui.theme.LocalPalette
import com.example.workouts.ui.theme.glass

@Composable
fun TodayScreen(groupId: Long?, date: Long?, onBegin: (groupId: Long, date: Long, exerciseId: Long) -> Unit, onDays: (Long) -> Unit, onInsights: () -> Unit, onBody: () -> Unit, onMore: () -> Unit) {
    val application = app()
    val vm: TodayViewModel = viewModel(key = "today-${groupId ?: 0}-${date ?: 0}") { TodayViewModel(application.repository, application.health, groupId, date) }
    val ui by vm.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    val trash = rememberTrashState()
    LifecycleResumeEffect(Unit) { vm.refreshBody(); onPauseOrDispose { } }

    LitSurface(ui.light) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        // The day fills exactly one screen, so the screen reads as finished; the muscle's history
        // waits just under the bottom edge and only appears when the page is dragged up.
        val fold = maxHeight - WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - 14.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(top = 14.dp, bottom = 130.dp),
        ) {
          Column(Modifier.fillMaxWidth().heightIn(min = fold)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable(enabled = ui.selectedDate != ui.todayDate) { vm.selectDay(ui.todayDate) }) { GlassChip(ui.dateLine) }
                GlassIconButton(Icons.Outlined.GridView, "All days", { onDays(if (ui.selectedDate == ui.todayDate) 0L else ui.selectedDate) })
            }

            Spacer(Modifier.height(54.dp))
            Text(ui.headline, style = MaterialTheme.typography.displayLarge, color = p.text)
            Spacer(Modifier.height(10.dp))
            Text(ui.restedLine, style = MaterialTheme.typography.bodyLarge, color = p.textSecondary)

            Spacer(Modifier.height(26.dp))
            Text(
                buildAnnotatedString {
                    append(ui.sentence.before)
                    withStyle(SpanStyle(color = ui.light.tint)) { append(ui.sentence.emphasis) }
                    append(ui.sentence.after)
                },
                style = MaterialTheme.typography.headlineMedium,
                color = p.text,
            )

            Spacer(Modifier.height(30.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .glass(26.dp, p)
                    // Swipe the strip to move a week back or forward; the date chip comes home to today.
                    .pointerInput(Unit) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onHorizontalDrag = { change, delta -> change.consume(); total += delta },
                            onDragEnd = { if (total < -60.dp.toPx()) vm.shiftWeek(1) else if (total > 60.dp.toPx()) vm.shiftWeek(-1) },
                        )
                    }
                    .padding(4.dp),
            ) {
                val letters = listOf("M", "T", "W", "T", "F", "S", "S")
                ui.week.forEachIndexed { i, done ->
                    val dayEpoch = ui.weekStart + i
                    val isSelected = dayEpoch == ui.selectedDate
                    val isToday = dayEpoch == ui.todayDate
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .then(if (isSelected) Modifier.background(p.text.copy(alpha = if (p.dark) 0.18f else 0.10f), CircleShape) else Modifier)
                            .clickable { vm.selectDay(dayEpoch) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                letters[i],
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected || isToday) p.text else if (done) p.text.copy(alpha = 0.75f) else p.textFaint,
                            )
                            if (done) Box(Modifier.size(6.dp).shadow(6.dp, CircleShape, ambientColor = p.text, spotColor = p.text).background(p.text, CircleShape))
                        }
                    }
                }
            }

            if (ui.exercises.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                GlassPanel(clip = false) {
                    ReorderableColumn(
                        items = ui.exercises,
                        key = { it.id },
                        rowHeight = 76.dp,
                        dividerHeight = 1.dp,
                        // Every day with tiles: a started or logged day must be tidyable too
                        // (0.10.0–0.10.2 only allowed it before Begin, so extra exercises stuck).
                        enabled = true,
                        onReorder = vm::reorder,
                        trash = trash,
                        onRemove = vm::remove,
                        divider = { Hairline(Modifier.padding(horizontal = 18.dp)) },
                    ) { ex, lifted ->
                        val lift = RoundedCornerShape(24.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(76.dp)
                                .then(
                                    if (lifted) Modifier
                                        .shadow(18.dp, lift, ambientColor = p.shadow, spotColor = p.shadow)
                                        .background(if (p.dark) Color(0xFF26262C) else Color.White, lift)
                                    else Modifier
                                )
                                .clickable { if (ui.pillTarget == PillTarget.SESSION) onBegin(ui.groupId, ui.selectedDate, ex.id) }
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            ExerciseRowContent(ex)
                        }
                    }
                }
            }

            // A second muscle on the same day gets its own block, so nothing trained is ever hidden
            // behind "also Biceps". Each row opens that session at that exercise.
            ui.more.forEach { s ->
                Spacer(Modifier.height(26.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { onBegin(s.groupId, ui.selectedDate, 0L) }.padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.name, style = MaterialTheme.typography.headlineMedium, color = s.light.tint)
                    Text(s.setsLine, style = MaterialTheme.typography.bodyLarge, color = p.textSecondary)
                }
                Spacer(Modifier.height(10.dp))
                GlassPanel {
                    s.exercises.forEachIndexed { i, ex ->
                        if (i > 0) Hairline(Modifier.padding(horizontal = 18.dp))
                        Row(
                            Modifier.fillMaxWidth().height(76.dp).clickable { onBegin(s.groupId, ui.selectedDate, ex.id) }.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                        ) { ExerciseRowContent(ex) }
                    }
                }
            }
            if (ui.mode == DayMode.PAST_LOGGED) {
                Spacer(Modifier.height(18.dp))
                Text(
                    "+ another muscle",
                    style = MaterialTheme.typography.bodyMedium, color = p.textSecondary,
                    modifier = Modifier.align(Alignment.CenterHorizontally).clickable { onDays(if (ui.selectedDate == ui.todayDate) 0L else ui.selectedDate) }.padding(8.dp),
                )
            }
          }

            if (ui.past.isNotEmpty()) PastSessions(ui.past, ui.headline, ui.light.tint) { date -> onBegin(ui.groupId, date, 0L) }

            // The watch's numbers sit last, under the history (0.12.0): steps were never looked at
            // on the day itself, so they stay out of sight, there only for whoever scrolls down.
            ui.body?.let { b ->
                Spacer(Modifier.height(40.dp))
                DayBodyPanel(b, ui.light.tint, onBody)
            }
            ui.bodyHint?.let { hint ->
                Spacer(Modifier.height(40.dp))
                Text(hint, style = MaterialTheme.typography.bodyLarge, color = p.textSecondary, modifier = Modifier.clickable(onClick = onBody).padding(horizontal = 2.dp))
            }
        }
        }

        FloatingBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp)) {
            if (trash.drag != null) {
                val logged = ui.exercises.firstOrNull { it.id == trash.drag?.id }?.logged ?: 0
                TrashZone(trash, if (logged > 0) "Drop to delete $logged logged " + (if (logged == 1) "set" else "sets") else "Drop here to remove from this day")
                return@FloatingBar
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                BarIcon(Icons.Outlined.Insights, "Your training", onInsights)
                BarIcon(Icons.Outlined.MonitorHeart, "Your body", onBody)
                BarIcon(Icons.Outlined.Tune, "More", onMore)
            }
            BrightPill(
                ui.pillLabel,
                onClick = {
                    when (ui.pillTarget) {
                        PillTarget.SESSION -> onBegin(ui.groupId, ui.selectedDate, 0L)
                        PillTarget.DAYS -> onDays(ui.selectedDate)
                        PillTarget.NONE -> Unit
                    }
                },
                glow = ui.light.primary,
                enabled = ui.loaded && ui.pillTarget != PillTarget.NONE,
            )
        }
    }
}

/**
 * Below the fold: the shown muscle's earlier sessions, newest first. A date, then every exercise
 * of that day with all its sets. Tapping a day opens that session.
 */
@Composable
private fun PastSessions(days: List<PastDay>, muscle: String, tint: Color, onOpen: (Long) -> Unit) {
    val p = LocalPalette.current
    Spacer(Modifier.height(40.dp))
    Eyebrow("$muscle before", color = tint)
    days.forEach { d ->
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(d.dayLine, style = MaterialTheme.typography.titleLarge, color = p.text)
            Text(d.ago, style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
        }
        Spacer(Modifier.height(10.dp))
        GlassPanel(radius = 28.dp, padding = 0.dp) {
            Column(Modifier.fillMaxWidth().clickable { onOpen(d.date) }.padding(vertical = 6.dp)) {
                d.exercises.forEachIndexed { i, ex ->
                    if (i > 0) Hairline(Modifier.padding(horizontal = 18.dp))
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
                        Text(ex.name, style = MaterialTheme.typography.titleMedium, color = p.text)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            buildAnnotatedString {
                                append(ex.sets)
                                if (ex.unit.isNotEmpty()) withStyle(SpanStyle(color = p.textFaint)) { append("  " + ex.unit) }
                            },
                            style = MaterialTheme.typography.bodyMedium, color = p.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

/** Name over the reps line, the top load on the right: one exercise of a logged or planned day. */
@Composable
private fun RowScope.ExerciseRowContent(ex: ExerciseRow) {
    val p = LocalPalette.current
    Column(Modifier.weight(1f)) {
        Text(ex.name, style = MaterialTheme.typography.titleMedium, color = p.text)
        Spacer(Modifier.height(4.dp))
        Text(ex.detail, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    }
    Spacer(Modifier.width(12.dp))
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(ex.load, style = MaterialTheme.typography.displaySmall, color = p.text)
        if (ex.unit.isNotEmpty()) Text(ex.unit, style = MaterialTheme.typography.labelSmall, color = p.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
    }
}

/**
 * The watch's numbers for the selected day: steps against the day's target with a thin bar, and
 * one cell per other thing the watch recorded. Tapping opens the longer story on Your body.
 */
@Composable
private fun DayBodyPanel(b: BodyDay, accent: Color, onOpen: () -> Unit) {
    val p = LocalPalette.current
    val goal = Bodies.n(b.goal.toLong())
    GlassPanel(radius = 28.dp, padding = 0.dp) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 18.dp)) {
            Eyebrow(b.eyebrow)
            Spacer(Modifier.height(6.dp))
            if (b.steps == null) {
                Text("Nothing from the watch", style = MaterialTheme.typography.titleLarge, color = p.textSecondary)
            } else {
                val over = b.steps >= b.goal
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Bodies.n(b.steps), style = MaterialTheme.typography.displaySmall, color = p.text)
                    Text(
                        if (over) "steps · over $goal" else "of $goal steps",
                        style = MaterialTheme.typography.bodyMedium, color = if (over) accent else p.textSecondary,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(5.dp).background(p.text.copy(alpha = 0.10f), CircleShape)) {
                    Box(
                        Modifier.fillMaxWidth((b.steps.toFloat() / b.goal).coerceIn(0.02f, 1f)).fillMaxHeight()
                            .shadow(if (over) 8.dp else 0.dp, CircleShape, ambientColor = accent, spotColor = accent)
                            .background(if (over) accent else p.text, CircleShape),
                    )
                }
            }
            if (b.cells.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth()) {
                    b.cells.forEach { (label, value) ->
                        Column(Modifier.weight(1f)) {
                            Text(value, style = MaterialTheme.typography.titleMedium, color = p.text, maxLines = 1)
                            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = p.textSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.size(48.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = label, tint = p.text, modifier = Modifier.size(22.dp))
    }
}
