package com.example.workouts.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.workouts.data.Exercise
import com.example.workouts.data.HistoryRow
import com.example.workouts.data.LoadKind
import com.example.workouts.data.WorkoutRepository
import com.example.workouts.domain.Coach
import com.example.workouts.domain.SetNotes
import com.example.workouts.ui.app
import com.example.workouts.ui.components.Eyebrow
import com.example.workouts.ui.components.GlassChip
import com.example.workouts.ui.components.GlassIconButton
import com.example.workouts.ui.components.GlassPanel
import com.example.workouts.ui.components.Hairline
import com.example.workouts.ui.components.fullDay
import com.example.workouts.ui.components.setLabel
import com.example.workouts.ui.components.weight
import com.example.workouts.ui.theme.DayLights
import com.example.workouts.ui.theme.LitSurface
import com.example.workouts.ui.theme.LocalPalette
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SessionDay(val sessionId: Long, val date: Long, val sets: List<HistoryRow>, val note: String)
data class ProgressUi(
    val exercise: Exercise? = null,
    val groupName: String = "",
    val light: com.example.workouts.ui.theme.DayLight = DayLights.neutral,
    val headline: String = "",
    val line1: String = "",
    val line2: String = "",
    val points: List<Double> = emptyList(),
    val days: List<SessionDay> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModel(private val repo: WorkoutRepository, exerciseId: Long, private val frameDays: Int) : ViewModel() {
    val state = combine(repo.observeExercise(exerciseId), repo.observeHistory(exerciseId)) { e, h -> e to h }
        .mapLatest { (exercise, allRows) ->
            val rows = if (frameDays > 0) allRows.filter { it.date > LocalDate.now().toEpochDay() - frameDays } else allRows
            if (exercise == null) return@mapLatest ProgressUi()
            val group = repo.group(exercise.muscleGroupId)
            val days = rows.groupBy { it.sessionId }.values
                .map { s -> SessionDay(s.first().sessionId, s.first().date, s.sortedBy { it.setIndex }, s.first().sessionNote) }
                .sortedByDescending { it.date }
            val tops = days.sortedBy { it.date }.map { d -> d.sets.maxOf { it.weightLb } }
            val recent = if (frameDays > 0) tops else tops.takeLast(14)
            val assisted = exercise.name.contains("assist", ignoreCase = true)
            val first = recent.firstOrNull() ?: 0.0
            val last = recent.lastOrNull() ?: 0.0
            val delta = last - first
            val since = days.sortedBy { it.date }.let { if (frameDays > 0) it else it.takeLast(14) }.firstOrNull()?.let { LocalDate.ofEpochDay(it.date).format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())) } ?: ""
            val unit = when (exercise.loadKind) { LoadKind.LEVEL -> "levels"; LoadKind.BODYWEIGHT -> ""; else -> "lb" }
            val (headline, l1, l2) = when {
                days.isEmpty() -> Triple("—", "No sessions yet.", "")
                exercise.loadKind == LoadKind.BODYWEIGHT -> Triple("${days.sumOf { d -> d.sets.sumOf { it.reps } }}", "reps in ${com.example.workouts.ui.components.sessions(days.size)}.", "")
                delta == 0.0 -> Triple(Coach.loadLabel(exercise.loadKind, last).replaceFirstChar { it.uppercase() }, "Steady since $since.", "Reps are where the progress is.")
                assisted && delta < 0 -> Triple("${weight(delta)} $unit", "less assist since $since.", "You now lift ${weight(-delta)} lb more of yourself.")
                assisted -> Triple("+${weight(delta)} $unit", "more assist since $since.", "A step back, which is fine. Build the reps.")
                delta > 0 -> Triple("+${weight(delta)} $unit", "since $since.", "That is real strength.")
                else -> Triple("${weight(delta)} $unit", "since $since.", "Lighter than $since. Reps and form first.")
            }
            ProgressUi(
                exercise = exercise,
                groupName = group?.name ?: "",
                light = group?.let { DayLights.forDay(it.name, it.sortOrder) } ?: DayLights.neutral,
                headline = headline, line1 = l1, line2 = l2,
                points = recent, days = days,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUi())
}

@Composable
fun ProgressScreen(exerciseId: Long, days: Int, onBack: () -> Unit) {
    val repo = app().repository
    val vm: ProgressViewModel = viewModel(key = "progress-$exerciseId-$days") { ProgressViewModel(repo, exerciseId, days) }
    val ui by vm.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current

    LitSurface(ui.light) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 60.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
                GlassChip(ui.groupName)
                Spacer(Modifier.size(44.dp))
            }
            Spacer(Modifier.height(44.dp))
            Text(ui.exercise?.name ?: "", style = MaterialTheme.typography.titleLarge, color = p.textSecondary)
            Spacer(Modifier.height(6.dp))
            Text(ui.headline, style = MaterialTheme.typography.displayLarge, color = p.text)
            Spacer(Modifier.height(10.dp))
            Text(ui.line1, style = MaterialTheme.typography.headlineMedium, color = p.textSecondary)
            if (ui.line2.isNotEmpty()) Text(ui.line2, style = MaterialTheme.typography.headlineMedium, color = p.text)

            if (ui.points.size >= 2) {
                Spacer(Modifier.height(26.dp))
                GlassPanel(radius = 30.dp, padding = 20.dp) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Eyebrow("Top set")
                        Eyebrow(if (ui.exercise?.name?.contains("assist", true) == true) "lower is stronger" else com.example.workouts.ui.components.sessions(ui.points.size))
                    }
                    Spacer(Modifier.height(14.dp))
                    LineChart(ui.points, p.text, Modifier.fillMaxWidth().height(130.dp))
                }
            }

            if (ui.days.isNotEmpty()) {
                Spacer(Modifier.height(30.dp))
                Eyebrow("Sessions")
                Spacer(Modifier.height(10.dp))
                GlassPanel(radius = 24.dp, padding = 0.dp) {
                    ui.days.take(30).forEachIndexed { i, d ->
                        if (i > 0) Hairline(Modifier.padding(horizontal = 18.dp))
                        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                            Text(fullDay(d.date), style = MaterialTheme.typography.titleMedium, color = p.text)
                            Spacer(Modifier.height(4.dp))
                            SetsLine(d.sets, ui.exercise?.loadKind ?: LoadKind.LB)
                            if (d.note.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(d.note, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, fontStyle = FontStyle.Italic)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "60 × 10 hard   60 × 8   60 × 6 drop set": numbers bright, what the set felt like in secondary. */
@Composable
fun SetsLine(sets: List<HistoryRow>, loadKind: String) {
    val p = LocalPalette.current
    Text(
        buildAnnotatedString {
            sets.forEachIndexed { i, s ->
                if (i > 0) append("   ")
                withStyle(SpanStyle(color = p.text)) { append(setLabel(loadKind, s.weightLb, s.reps)) }
                SetNotes.display(s.note).takeIf { it.isNotBlank() }?.let { withStyle(SpanStyle(color = p.textSecondary)) { append(" $it") } }
            }
        },
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
fun LineChart(points: List<Double>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val min = points.min()
        val max = points.max()
        val span = (max - min).takeIf { it > 0 } ?: 1.0
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)
        fun y(v: Double) = (size.height * 0.08f + (size.height * 0.78f) * (1f - ((v - min) / span).toFloat()))
        val path = Path()
        val fill = Path()
        points.forEachIndexed { i, v ->
            val x = i * stepX
            if (i == 0) { path.moveTo(x, y(v)); fill.moveTo(x, size.height); fill.lineTo(x, y(v)) } else { path.lineTo(x, y(v)); fill.lineTo(x, y(v)) }
        }
        fill.lineTo(size.width, size.height); fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.26f), Color.Transparent)))
        drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val lx = (points.size - 1) * stepX
        drawCircle(color.copy(alpha = 0.35f), radius = 10.dp.toPx(), center = Offset(lx, y(points.last())))
        drawCircle(color, radius = 5.dp.toPx(), center = Offset(lx, y(points.last())))
    }
}
