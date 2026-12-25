package com.example.workouts.ui.training

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.workouts.data.WorkoutRepository
import com.example.workouts.domain.Frame
import com.example.workouts.domain.Review
import com.example.workouts.domain.Reviews
import com.example.workouts.ui.app
import com.example.workouts.ui.components.Eyebrow
import com.example.workouts.ui.components.GlassIconButton
import com.example.workouts.ui.components.GlassPanel
import com.example.workouts.ui.components.Hairline
import com.example.workouts.ui.theme.DayLights
import com.example.workouts.ui.theme.LitSurface
import com.example.workouts.ui.theme.LocalPalette
import com.example.workouts.ui.theme.glass
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class TrainingViewModel(repo: WorkoutRepository) : ViewModel() {
    val frame = MutableStateFlow(Frame.THREE_MONTHS)
    val state = combine(repo.observeAllDone(), frame) { rows, f -> Reviews.build(rows, f) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * The one page for looking back: pick a stretch of time at the top and everything below
 * follows it. Sessions a week as bars, every exercise with its own line to open, then what
 * the log says about that stretch.
 */
@Composable
fun TrainingScreen(onBack: () -> Unit, onOpenExercise: (Long, Int) -> Unit) {
    val repo = app().repository
    val vm: TrainingViewModel = viewModel { TrainingViewModel(repo) }
    val review by vm.state.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val p = LocalPalette.current

    LitSurface(DayLights.blue) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 60.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
                FrameChips(frame) { vm.frame.value = it }
            }
            Spacer(Modifier.height(44.dp))
            val r = review
            if (r == null) return@LitSurface
            Text("Your training", style = MaterialTheme.typography.titleLarge, color = p.textSecondary)
            Spacer(Modifier.height(6.dp))
            Text(if (r.sessions == 0) "—" else "${r.sessions}", style = MaterialTheme.typography.displayLarge, color = p.text)
            Spacer(Modifier.height(10.dp))
            Text(r.line1, style = MaterialTheme.typography.headlineMedium, color = p.textSecondary)
            if (r.line2.isNotEmpty()) Text(r.line2, style = MaterialTheme.typography.headlineMedium, color = p.text)

            if (r.bars.size >= 2) {
                Spacer(Modifier.height(26.dp))
                GlassPanel(radius = 30.dp, padding = 20.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Eyebrow("Sessions a ${r.barUnit}")
                        Eyebrow("${r.bars.size} ${r.barUnit}s")
                    }
                    Spacer(Modifier.height(14.dp))
                    WeekBars(r.bars, p.text, DayLights.blue.tint, if (r.barUnit == "month") 26 else 6, Modifier.fillMaxWidth().height(110.dp))
                }
            }

            if (r.exercises.isNotEmpty()) {
                Spacer(Modifier.height(30.dp))
                Eyebrow("Exercises")
                Spacer(Modifier.height(10.dp))
                GlassPanel(radius = 24.dp, padding = 0.dp) {
                    var lastGroup = ""
                    r.exercises.forEachIndexed { i, t ->
                        if (i > 0) Hairline(Modifier.padding(horizontal = 18.dp))
                        val light = DayLights.forDay(t.groupName, t.groupSort)
                        Row(
                            Modifier.fillMaxWidth().height(64.dp).clickable { onOpenExercise(t.id, r.frame.days) }.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(t.name, style = MaterialTheme.typography.titleMedium, color = p.text, maxLines = 1)
                                Text(
                                    (if (t.groupName != lastGroup) t.groupName + " · " else "") + com.example.workouts.ui.components.sessions(t.sessions),
                                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 1,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            if (t.points.size >= 2) Sparkline(t.points, light.primary, Modifier.width(64.dp).height(22.dp))
                            Spacer(Modifier.width(14.dp))
                            Text(
                                t.deltaText,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (t.up) p.text else p.textSecondary,
                                modifier = Modifier.width(92.dp), maxLines = 1,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            )
                        }
                        lastGroup = t.groupName
                    }
                }
            }

            Spacer(Modifier.height(30.dp))
            Eyebrow("What it says")
            Spacer(Modifier.height(10.dp))
            if (r.findings.isEmpty()) {
                Text("Nothing to say yet. Log a few sessions.", style = MaterialTheme.typography.headlineMedium, color = p.textSecondary)
            }
            r.findings.forEach { f ->
                GlassPanel(radius = 22.dp, padding = 0.dp) {
                    Row(
                        Modifier.fillMaxWidth().then(if (f.exerciseId != null) Modifier.clickable { onOpenExercise(f.exerciseId, r.frame.days) } else Modifier)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(f.title, style = MaterialTheme.typography.titleMedium, color = p.text)
                            Spacer(Modifier.height(3.dp))
                            Text(f.detail, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                        }
                        Spacer(Modifier.size(12.dp))
                        Box(Modifier.size(8.dp).background(if (f.bright) p.text else p.text.copy(alpha = 0.35f), CircleShape))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** 4 wk · 3 mo · 6 mo · All, one glass pill with the chosen stretch filled. */
@Composable
fun FrameChips(selected: Frame, onPick: (Frame) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.height(44.dp).glass(22.dp, p).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Frame.values().forEach { f ->
            val on = f == selected
            Box(
                Modifier.fillMaxSize().width(0.dp).weight(1f, fill = false).widthIn()
                    .background(if (on) p.pill else Color.Transparent, CircleShape)
                    .clickable { onPick(f) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(f.label.uppercase(), style = MaterialTheme.typography.labelMedium, color = if (on) p.onPill else p.text, maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun Modifier.widthIn(): Modifier = this

@Composable
fun WeekBars(weekly: List<Int>, color: Color, accent: Color, floor: Int, modifier: Modifier) {
    Canvas(modifier) {
        val max = (weekly.maxOrNull() ?: 0).coerceAtLeast(floor)
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (weekly.size - 1)) / weekly.size
        val r = CornerRadius(w.coerceAtMost(8.dp.toPx()) / 2)
        weekly.forEachIndexed { i, n ->
            val h = size.height * (n.toFloat() / max)
            val x = i * (w + gap)
            drawRoundRect(color.copy(alpha = 0.10f), Offset(x, 0f), Size(w, size.height), r)
            if (n > 0) drawRoundRect(if (i == weekly.lastIndex) accent else color, Offset(x, size.height - h), Size(w, h), r)
        }
    }
}

@Composable
fun Sparkline(points: List<Double>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val min = points.min(); val max = points.max()
        val span = (max - min).takeIf { it > 0 } ?: 1.0
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)
        fun y(v: Double) = size.height * 0.1f + size.height * 0.8f * (1f - ((v - min) / span).toFloat())
        val path = Path()
        points.forEachIndexed { i, v -> if (i == 0) path.moveTo(0f, y(v)) else path.lineTo(i * stepX, y(v)) }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = 3.dp.toPx(), center = Offset((points.size - 1) * stepX, y(points.last())))
    }
}
