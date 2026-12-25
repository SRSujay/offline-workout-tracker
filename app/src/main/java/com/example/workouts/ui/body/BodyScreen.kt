package com.example.workouts.ui.body

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.workouts.data.DoneRow
import com.example.workouts.data.HealthRepository
import com.example.workouts.data.WorkoutRepository
import com.example.workouts.domain.Bodies
import com.example.workouts.domain.BodyReview
import com.example.workouts.domain.Frame
import com.example.workouts.ui.app
import com.example.workouts.ui.components.BrightPill
import com.example.workouts.ui.components.Eyebrow
import com.example.workouts.ui.components.FloatingBar
import com.example.workouts.ui.components.GlassIconButton
import com.example.workouts.ui.components.GlassPanel
import com.example.workouts.ui.components.Hairline
import com.example.workouts.ui.theme.DayLights
import com.example.workouts.ui.theme.LitSurface
import com.example.workouts.ui.theme.LocalPalette
import com.example.workouts.ui.training.FrameChips
import com.example.workouts.ui.training.Sparkline
import com.example.workouts.ui.training.WeekBars
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.LocalDate

sealed interface BodyUi {
    data object Loading : BodyUi
    data class Unavailable(val needsUpdate: Boolean) : BodyUi
    data object Ask : BodyUi
    data class Ready(val review: BodyReview, val partial: Boolean, val problem: String?, val sources: Map<String, Int>) : BodyUi
}

@OptIn(ExperimentalCoroutinesApi::class)
class BodyViewModel(private val health: HealthRepository, repo: WorkoutRepository) : ViewModel() {
    val frame = MutableStateFlow(Frame.THREE_MONTHS)
    private val tick = MutableStateFlow(0)
    fun refresh() { tick.value++ }

    val state = combine(frame, tick, repo.observeAllDone()) { f, _, lifts -> f to lifts }
        .mapLatest { (f, lifts) -> withContext(Dispatchers.IO) { load(f, lifts) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BodyUi.Loading)

    private suspend fun load(frame: Frame, lifts: List<DoneRow>): BodyUi {
        when (health.availability()) {
            HealthRepository.Availability.UNAVAILABLE -> return BodyUi.Unavailable(false)
            HealthRepository.Availability.NEEDS_UPDATE -> return BodyUi.Unavailable(true)
            HealthRepository.Availability.AVAILABLE -> Unit
        }
        val granted = health.granted()
        if (granted.none { it in health.dataPermissions }) return BodyUi.Ask
        val today = LocalDate.now()
        val from = if (frame.days == 0) today.minusYears(3) else today.minusDays(frame.days - 1L)
        val reading = health.read(from, today, granted)
        return BodyUi.Ready(Bodies.build(reading.days, lifts, frame, today), partial = !health.dataPermissions.all { it in granted }, problem = reading.problem, sources = reading.stepSources)
    }
}

/**
 * The watch's side of the story, from Health Connect: steps, calories, distance, heart rate,
 * and sleep when there is any. Same stretch picker as Your training, and the findings look
 * across both: what the body data says about the lifting.
 */
@Composable
fun BodyScreen(onBack: () -> Unit) {
    val application = app()
    val health = application.health
    val vm: BodyViewModel = viewModel { BodyViewModel(health, application.repository) }
    val ui by vm.state.collectAsStateWithLifecycle()
    val frame by vm.frame.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(health.requestContract()) { vm.refresh() }
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } }

    LitSurface(DayLights.teal) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 130.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
                FrameChips(frame) { vm.frame.value = it }
            }
            Spacer(Modifier.height(44.dp))
            Text("Your body", style = MaterialTheme.typography.titleLarge, color = p.textSecondary)
            Spacer(Modifier.height(6.dp))
            when (val u = ui) {
                BodyUi.Loading -> Unit
                is BodyUi.Unavailable -> {
                    Text("Not here yet", style = MaterialTheme.typography.displayMedium, color = p.text)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (u.needsUpdate) "Health Connect on this phone needs an update before the app can read your watch."
                        else "This phone has no Health Connect, which is where Samsung Health puts the watch's numbers. On Android 14 and up it is built in.",
                        style = MaterialTheme.typography.headlineMedium, color = p.textSecondary,
                    )
                }
                BodyUi.Ask -> {
                    Text("Your watch", style = MaterialTheme.typography.displayMedium, color = p.text)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Steps, calories, distance, heart rate and sleep live in Health Connect, where Samsung Health puts them. Let the app read them and they show up here, next to your lifting. Nothing leaves the phone.",
                        style = MaterialTheme.typography.headlineMedium, color = p.textSecondary,
                    )
                }
                is BodyUi.Ready -> ReadyBody(u, onOpenSettings = {
                    runCatching { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                })
            }
        }
        if (ui is BodyUi.Ask) {
            FloatingBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp)) {
                Spacer(Modifier.width(4.dp))
                BrightPill("Allow", onClick = { ask.launch(health.permissions) }, glow = DayLights.teal.primary)
            }
        }
    }
}

@Composable
private fun ReadyBody(u: BodyUi.Ready, onOpenSettings: () -> Unit) {
    val p = LocalPalette.current
    val r = u.review
    Text(r.headline, style = MaterialTheme.typography.displayLarge, color = p.text)
    Spacer(Modifier.height(10.dp))
    Text(r.line1, style = MaterialTheme.typography.headlineMedium, color = p.textSecondary)
    if (r.line2.isNotEmpty()) Text(r.line2, style = MaterialTheme.typography.headlineMedium, color = p.text)
    if (r.startNote.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text(r.startNote, style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
    }

    if (r.days == 0) {
        Spacer(Modifier.height(14.dp))
        Text(
            when {
                u.problem != null -> "Health Connect wouldn't answer. It said: ${u.problem}"
                u.sources.isEmpty() -> "Health Connect holds no steps from any app for this stretch, so the watch's numbers aren't reaching it yet. In Samsung Health, open Settings, then Health Connect, turn on sync, and allow Samsung Health to write steps and the rest. Recent days arrive after its next sync."
                else -> "Nothing recorded in this stretch."
            },
            style = MaterialTheme.typography.bodyLarge, color = p.textSecondary,
        )
    } else if (u.problem != null) {
        Spacer(Modifier.height(14.dp))
        Text("Part of the read failed: ${u.problem}", style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    }

    if (r.bars.count { it > 0 } >= 2) {
        Spacer(Modifier.height(26.dp))
        GlassPanel(radius = 30.dp, padding = 20.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Eyebrow(if (r.barUnit == "day") "Steps a day" else "Steps a day, by ${r.barUnit}")
                Eyebrow("${r.bars.size} ${r.barUnit}s")
            }
            Spacer(Modifier.height(14.dp))
            WeekBars(r.bars, p.text, DayLights.teal.tint, 10_000, Modifier.fillMaxWidth().height(110.dp))
        }
    }

    val lines = buildList {
        if (r.resting.size >= 2) add(Triple("Resting heart rate", r.restingText, r.resting))
        if (r.sleep.size >= 2) add(Triple("Sleep", r.sleepText, r.sleep))
        if (r.kcalText.isNotEmpty()) add(Triple("Active calories", r.kcalText, emptyList()))
        if (r.distanceText.isNotEmpty()) add(Triple("Distance", r.distanceText, emptyList()))
    }
    if (lines.isNotEmpty()) {
        Spacer(Modifier.height(30.dp))
        Eyebrow("From the watch")
        Spacer(Modifier.height(10.dp))
        GlassPanel(radius = 24.dp, padding = 0.dp) {
            lines.forEachIndexed { i, (name, text, points) ->
                if (i > 0) Hairline(Modifier.padding(horizontal = 18.dp))
                Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, color = p.text, maxLines = 1)
                        Text(text, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 1)
                    }
                    if (points.size >= 2) { Spacer(Modifier.width(12.dp)); Sparkline(points, DayLights.teal.primary, Modifier.width(64.dp).height(22.dp)) }
                }
            }
        }
    }

    Spacer(Modifier.height(30.dp))
    Eyebrow("What it says")
    Spacer(Modifier.height(10.dp))
    if (r.findings.isEmpty()) {
        Text("Nothing to say yet. A couple of weeks of wearing the watch is enough.", style = MaterialTheme.typography.headlineMedium, color = p.textSecondary)
    }
    r.findings.forEach { f ->
        GlassPanel(radius = 22.dp, padding = 0.dp) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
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

    Spacer(Modifier.height(22.dp))
    val from = u.sources.entries.sortedByDescending { it.value }.joinToString { "${HealthRepository.appName(it.key)} (${it.value} records)" }
    Text(
        (if (u.partial) "Some types aren't allowed yet. " else "") + (if (from.isNotEmpty()) "Steps written by $from. " else "") +
            "Read from Health Connect on this phone, nothing leaves it. Change what the app can read in Health Connect.",
        style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
        modifier = Modifier.clickable(onClick = onOpenSettings),
    )
}
