package com.example.workouts.ui.days

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.workouts.data.LoadKind
import com.example.workouts.data.WorkoutRepository
import com.example.workouts.domain.Coach
import com.example.workouts.ui.app
import com.example.workouts.ui.components.BrightPill
import com.example.workouts.ui.components.Eyebrow
import com.example.workouts.ui.components.FloatingBar
import com.example.workouts.ui.components.GlassChip
import com.example.workouts.ui.components.GlassIconButton
import com.example.workouts.ui.components.relativeDay
import com.example.workouts.ui.theme.DayLight
import com.example.workouts.ui.theme.DayLights
import com.example.workouts.ui.theme.LitSurface
import com.example.workouts.ui.theme.LocalPalette
import com.example.workouts.ui.theme.glass
import com.example.workouts.ui.today.BarIcon
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

data class DayTile(val id: Long, val name: String, val eyebrow: String, val detail: String, val light: DayLight, val done: Boolean, val upNext: Boolean)
data class DaysUi(val week: Int = 0, val doneCount: Int = 0, val total: Int = 6, val upNextName: String = "", val tiles: List<DayTile> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
class DaysViewModel(private val repo: WorkoutRepository) : ViewModel() {
    val state = combine(repo.observeGroupsWithLast(), repo.observeAllActiveExercises()) { g, e -> g to e }
        .mapLatest { (groups, exercises) ->
            val today = LocalDate.now()
            val todayEpoch = today.toEpochDay()
            val upNext = groups.filter { it.lastDate != todayEpoch }.minWithOrNull(compareBy { it.lastDate ?: Long.MIN_VALUE })
            val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong()).toEpochDay()
            val tiles = groups.map { g ->
                val first = exercises.firstOrNull { it.muscleGroupId == g.id }
                val top = first?.let { repo.previousSets(it.id, todayEpoch + 1).firstOrNull() }
                val rested = g.lastDate?.let { ChronoUnit.DAYS.between(LocalDate.ofEpochDay(it), today).coerceAtLeast(0) }
                val done = g.lastDate == todayEpoch
                DayTile(
                    id = g.id, name = g.name,
                    eyebrow = when {
                        done -> "Done"
                        g.id == upNext?.id -> "Up next"
                        g.lastDate == null -> "New"
                        rested != null && rested <= 0 -> "Today"
                        else -> "${rested}D"
                    },
                    detail = when {
                        top == null || first == null -> if (g.lastDate == null) "No log yet" else relativeDay(g.lastDate)
                        else -> relativeDay(g.lastDate) + " · " + Coach.loadLabel(first.loadKind, top.weightLb).let { if (first.loadKind == LoadKind.LB) it else it }
                    },
                    light = DayLights.forDay(g.name, g.sortOrder),
                    done = done,
                    upNext = g.id == upNext?.id,
                )
            }
            DaysUi(
                week = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
                doneCount = groups.count { (it.lastDate ?: -1L) >= weekStart },
                total = groups.size,
                upNextName = upNext?.name ?: "",
                tiles = tiles,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DaysUi())

    /** Pencil a group in for a coming day, then hand back to the caller (usually: pop to Today). */
    fun plan(groupId: Long, date: Long, onDone: () -> Unit) {
        viewModelScope.launch { repo.planSession(groupId, date); onDone() }
    }
}

@Composable
fun DaysScreen(date: Long?, onBack: () -> Unit, onOpenDay: (Long) -> Unit, onMore: () -> Unit) {
    val repo = app().repository
    val vm: DaysViewModel = viewModel { DaysViewModel(repo) }
    val ui by vm.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current

    LitSurface(DayLights.neutral) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 130.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
                GlassChip("Week ${ui.week}")
                Spacer(Modifier.size(44.dp))
            }
            Spacer(Modifier.height(44.dp))
            val future = date != null && date > LocalDate.now().toEpochDay()
            Text(if (date == null) "Your week" else "Which day?", style = MaterialTheme.typography.displayMedium, color = p.text)
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    date == null -> "${ui.doneCount} of ${ui.total} done" + (if (ui.upNextName.isNotEmpty()) " · ${ui.upNextName} is up" else "")
                    future -> "Pick what you'll train on " + com.example.workouts.ui.components.fullDay(date) + "."
                    else -> "Pick what you trained on " + com.example.workouts.ui.components.fullDay(date) + "."
                },
                style = MaterialTheme.typography.bodyLarge, color = p.textSecondary,
            )
            Spacer(Modifier.height(26.dp))
            ui.tiles.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { tile ->
                        DayTileView(tile, Modifier.weight(1f)) { if (future) vm.plan(tile.id, date!!, onBack) else onOpenDay(tile.id) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        FloatingBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp)) {
            Row { BarIcon(Icons.Outlined.Tune, "More", onMore) }
            BrightPill("Today", onClick = onBack)
        }
    }
}

@Composable
private fun DayTileView(tile: DayTile, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val strength = if (p.dark) 1f else 0.5f
    Column(
        modifier
            .height(128.dp)
            .glass(26.dp, p, fill = if (tile.upNext) p.glassFill.copy(alpha = p.glassFill.alpha * 1.4f) else null)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(tile.light.primary.copy(alpha = (if (tile.upNext) 0.75f else 0.5f) * strength), Color.Transparent),
                        center = Offset(size.width * 0.1f, size.height * -0.1f),
                        radius = size.width * 0.75f,
                    ),
                )
            }
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(tile.eyebrow, color = if (tile.upNext) tile.light.tint else null)
            if (tile.done) Box(Modifier.size(18.dp).glass(9.dp, p, fill = p.pill), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Check, contentDescription = "Done", tint = p.onPill, modifier = Modifier.size(11.dp))
            }
        }
        Column {
            Text(tile.name, style = MaterialTheme.typography.titleLarge, color = p.text)
            Text(tile.detail, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
    }
}
