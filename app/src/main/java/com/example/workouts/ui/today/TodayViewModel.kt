package com.example.workouts.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.workouts.data.Exercise
import com.example.workouts.data.HealthRepository
import com.example.workouts.data.LoadKind
import com.example.workouts.data.MuscleGroupWithLast
import com.example.workouts.data.WorkoutRepository
import com.example.workouts.data.WorkoutSession
import com.example.workouts.domain.Bodies
import com.example.workouts.domain.Coach
import com.example.workouts.domain.Sentence
import com.example.workouts.ui.components.relativeDay
import com.example.workouts.ui.components.setLabel
import com.example.workouts.ui.components.shortDay
import com.example.workouts.ui.components.weight
import com.example.workouts.ui.theme.DayLight
import com.example.workouts.ui.theme.DayLights
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** [logged]: sets confirmed for this exercise on the shown day, so the bin can say what a drop deletes. */
data class ExerciseRow(val id: Long, val name: String, val detail: String, val load: String, val unit: String, val logged: Int = 0)

/** A second (third…) muscle trained on the same day, shown as its own block under the first. */
data class DaySession(val groupId: Long, val name: String, val setsLine: String, val light: DayLight, val exercises: List<ExerciseRow>)

/** One earlier session of the shown muscle, for the history below the fold. */
data class PastDay(val date: Long, val dayLine: String, val ago: String, val exercises: List<PastExercise>)
data class PastExercise(val name: String, val sets: String, val unit: String)

enum class DayMode { TODAY, PAST_LOGGED, PAST_EMPTY, FUTURE }
enum class PillTarget { SESSION, DAYS, NONE }

/** The watch's side of the selected day, for the panel under the exercises. */
data class BodyDay(
    val eyebrow: String,
    val steps: Long?,
    val goal: Int,
    /** "412 kcal" and friends, label first: only what the watch recorded. */
    val cells: List<Pair<String, String>>,
)

data class TodayUi(
    val loaded: Boolean = false,
    val mode: DayMode = DayMode.TODAY,
    val selectedDate: Long = 0,
    val weekStart: Long = 0,
    val todayDate: Long = 0,
    val groupId: Long = 0,
    val headline: String = "",
    val light: DayLight = DayLights.neutral,
    val dateLine: String = "",
    val restedLine: String = "",
    val sentence: Sentence = Sentence(""),
    val week: List<Boolean> = List(7) { false },
    val exercises: List<ExerciseRow> = emptyList(),
    /** Every other session logged on this day, so two muscles on one day are both on the screen. */
    val more: List<DaySession> = emptyList(),
    val pillLabel: String = "Begin",
    val pillTarget: PillTarget = PillTarget.SESSION,
    /** The day's watch numbers, when the app may read them and the day is not in the future. */
    val body: BodyDay? = null,
    /** One quiet line instead of the panel: the watch's numbers could sit here but the app isn't allowed yet. */
    val bodyHint: String? = null,
    /** The shown muscle's earlier sessions, newest first; lives below the fold, found by dragging up. */
    val past: List<PastDay> = emptyList(),
)

private data class Inputs(val groups: List<MuscleGroupWithLast>, val exercises: List<Exercise>, val dates: List<Long>, val selected: Long)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(private val repo: WorkoutRepository, private val health: HealthRepository, private val requestedGroupId: Long?, initialDate: Long?) : ViewModel() {

    private val selected = MutableStateFlow(initialDate ?: LocalDate.now().toEpochDay())
    fun selectDay(epochDay: Long) { selected.value = epochDay }
    /** Swipe on the week strip: the same weekday one week earlier or later (on a Monday, yesterday is last week). */
    fun shiftWeek(weeks: Int) { selected.value += 7L * weeks }

    /** Today's steps keep moving; the screen asks for a fresh read whenever it comes back. */
    private val bodyTick = MutableStateFlow(0)
    fun refreshBody() { bodyTick.value++ }

    /** Dragged to the bin: off the day, history kept. */
    fun remove(exerciseId: Long) { val date = state.value.selectedDate; viewModelScope.launch { repo.removeExerciseFromDay(exerciseId, date) } }

    /** New top-to-bottom order of today's exercises, after a drag. */
    fun reorder(ids: List<Long>) {
        val groupId = state.value.groupId.takeIf { it != 0L } ?: return
        viewModelScope.launch { repo.reorderExercises(groupId, ids) }
    }

    val state: StateFlow<TodayUi> = combine(
        repo.observeGroupsWithLast(), repo.observeAllActiveExercises(), repo.observeCompletedDates(), selected, bodyTick,
    ) { g, e, d, s, _ -> Inputs(g, e, d, s) }
        .flatMapLatest { input ->
            combine(repo.observeCompletedOn(input.selected), repo.observeSessionsOn(input.selected)) { logged, all -> logged to all }
                .mapLatest { (logged, all) ->
                    val ui = withPast(build(input, logged.map { it.id to it.muscleGroupId }, all))
                    if (ui.mode == DayMode.FUTURE) ui else withBody(ui)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi())

    /** The selected day's watch numbers from Health Connect, read on the IO thread. */
    private suspend fun withBody(ui: TodayUi): TodayUi = withContext(Dispatchers.IO) {
        if (health.availability() != HealthRepository.Availability.AVAILABLE) return@withContext ui
        val granted = health.granted()
        if (granted.none { it in health.dataPermissions }) {
            return@withContext ui.copy(bodyHint = "Steps, calories and sleep from your watch can sit here too.")
        }
        val date = LocalDate.ofEpochDay(ui.selectedDate)
        val day = runCatching { health.read(date, date, granted).days.firstOrNull() }.getOrNull()
        val eyebrow = when {
            ui.selectedDate == ui.todayDate -> "Today so far"
            ui.selectedDate == ui.todayDate - 1 -> "Yesterday"
            else -> date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        }
        val cells = buildList {
            day?.activeKcal?.takeIf { it > 0 }?.let { add("Active" to "${Bodies.n(it)} kcal") }
            day?.distanceM?.takeIf { it > 0 }?.let { add("Distance" to String.format(Locale.getDefault(), "%.1f km", it / 1000)) }
            day?.restingBpm?.let { add("Resting" to "$it bpm") }
            day?.sleepMinutes?.takeIf { it > 0 }?.let { add("Sleep" to Bodies.hours(it.toDouble())) }
        }
        ui.copy(body = BodyDay(eyebrow, day?.steps, Bodies.STEP_GOAL, cells))
    }

    /** Every set of each earlier session of the shown muscle, exercise by exercise. */
    private suspend fun withPast(ui: TodayUi): TodayUi {
        if (ui.groupId == 0L) return ui
        val today = LocalDate.ofEpochDay(ui.todayDate)
        val names = mutableMapOf<Long, Exercise?>()
        val past = repo.pastSessions(ui.groupId, ui.selectedDate).map { (session, sets) ->
            val exercises = sets.groupBy { it.exerciseId }
                .mapNotNull { (id, s) -> names.getOrPut(id) { repo.exercise(id) }?.let { it to s.sortedBy { x -> x.setIndex } } }
                .sortedWith(compareBy({ it.first.sortOrder }, { it.first.id }))
                .map { (ex, s) ->
                    val loaded = ex.loadKind != LoadKind.BODYWEIGHT && s.any { it.weightLb > 0.0 }
                    PastExercise(
                        name = ex.name,
                        sets = s.joinToString("  ·  ") { setLabel(ex.loadKind, it.weightLb, it.reps) },
                        unit = if (!loaded) "" else if (ex.loadKind == LoadKind.LEVEL) "lvl" else "lb",
                    )
                }
            val date = LocalDate.ofEpochDay(session.date)
            PastDay(
                date = session.date,
                dayLine = date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", Locale.getDefault())),
                ago = ChronoUnit.DAYS.between(date, today).let { d ->
                    when {
                        d < 14 -> relativeDay(session.date, today)
                        d < 63 -> "${d / 7} weeks ago"
                        else -> "${d / 30} months ago"
                    }
                },
                exercises = exercises,
            )
        }
        return ui.copy(past = past)
    }

    private suspend fun build(input: Inputs, loggedOn: List<Pair<Long, Long>>, sessionsOn: List<WorkoutSession>): TodayUi {
        val (groups, exercises, dates, sel) = input
        val today = LocalDate.now()
        val todayEpoch = today.toEpochDay()
        val date = LocalDate.ofEpochDay(sel)
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = (0..6).map { dates.contains(monday.plusDays(it.toLong()).toEpochDay()) }
        val dateLine = date.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.getDefault()))
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        val base = TodayUi(loaded = true, selectedDate = sel, weekStart = monday.toEpochDay(), todayDate = todayEpoch, dateLine = dateLine, week = week)

        if (sel > todayEpoch) {
            // A planned day: a session pencilled in from the days grid, nothing logged yet.
            val planned = sessionsOn.firstOrNull()?.let { s -> groups.firstOrNull { it.id == s.muscleGroupId } }
            if (planned != null) {
                return base.copy(
                    mode = DayMode.FUTURE, groupId = planned.id, headline = planned.name,
                    light = DayLights.forDay(planned.name, planned.sortOrder),
                    restedLine = "$weekday · planned",
                    sentence = Sentence("Pencilled in. ", "Open it", " to get set."),
                    // Relative to the planned date, so a session logged today is "last time" for it.
                    exercises = plannedRows(planned.id, exercises, sel),
                    pillLabel = "Open", pillTarget = PillTarget.SESSION,
                )
            }
            return base.copy(
                mode = DayMode.FUTURE, headline = weekday, restedLine = "Not yet",
                sentence = Sentence("Rest, or ", "plan it", " now."),
                pillLabel = "Plan ${date.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault()))}", pillTarget = PillTarget.DAYS,
            )
        }

        if (sel < todayEpoch) {
            val first = loggedOn.firstOrNull()
            if (first == null) {
                return base.copy(
                    mode = DayMode.PAST_EMPTY, headline = "Nothing logged", restedLine = weekday,
                    sentence = Sentence("Trained but forgot to log it? ", "Add it", " and it goes into your history."),
                    pillLabel = "Log for ${date.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault()))}", pillTarget = PillTarget.DAYS,
                )
            }
            return logged(base, first, loggedOn, groups, weekday, Sentence("Logged. ", "Open it", " to change anything."))
        }

        // Finished (or started) a session today: keep showing it. Moving on to the next muscle
        // here made a finished Back day read as "Biceps · Begin", as if Back had been replaced.
        // A second muscle on the same day is still reachable from the days grid.
        val loggedToday = loggedOn.firstOrNull { (_, g) -> requestedGroupId == null || g == requestedGroupId }
        if (loggedToday != null) {
            val open = repo.hasUndoneSets(loggedToday.first)
            val sentence = if (open) Sentence("Logged. ", "Open it", " to carry on or change anything.") else Sentence("Done for today. ", "Rest well", ".")
            return logged(base, loggedToday, loggedOn, groups, weekday, sentence)
        }

        val startedIds = loggedOn.map { it.first }.toSet()
        val plannedToday = sessionsOn.firstOrNull { it.id !in startedIds }?.let { s -> groups.firstOrNull { it.id == s.muscleGroupId } }
        val group = groups.firstOrNull { it.id == requestedGroupId }
            ?: plannedToday
            ?: groups.filter { it.lastDate != todayEpoch }.minWithOrNull(compareBy { it.lastDate ?: Long.MIN_VALUE })
            ?: groups.firstOrNull()
            ?: return base
        val doneThisWeek = week.count { it }
        val doneToday = group.lastDate == todayEpoch
        val rested = group.lastDate?.let { ChronoUnit.DAYS.between(LocalDate.ofEpochDay(it), today).coerceAtLeast(0) }
        val active = exercises.filter { it.muscleGroupId == group.id }
        val prevSession = repo.previousSessionForGroup(group.id, todayEpoch)
        val rows = plannedRows(group.id, exercises, todayEpoch)
        val first = active.firstOrNull()
        val prevSets = first?.let { repo.previousSets(it.id, todayEpoch) }.orEmpty()
        val twoBack = if (first != null && prevSession != null) repo.previousSets(first.id, prevSession.date) else emptyList()
        return base.copy(
            mode = DayMode.TODAY, groupId = group.id, headline = group.name,
            light = DayLights.forDay(group.name, group.sortOrder),
            restedLine = Coach.restedLine(rested, doneThisWeek + if (doneToday) 0 else 1, groups.size),
            sentence = if (doneToday) Sentence("Done for today. ", "Rest well", ".") else Coach.beforeSession(rested, first, prevSets, twoBack, prevSession?.note.orEmpty()),
            exercises = rows,
            pillLabel = if (doneToday) "Open" else "Begin", pillTarget = PillTarget.SESSION,
            more = moreSessions(loggedOn, groups),
        )
    }

    /**
     * A day with sets already logged: the session exactly as the session screen shows it, one
     * row per exercise on the day, logged ones with their numbers and the rest marked not logged.
     */
    private suspend fun logged(base: TodayUi, first: Pair<Long, Long>, loggedOn: List<Pair<Long, Long>>, groups: List<MuscleGroupWithLast>, weekday: String, sentence: Sentence): TodayUi {
        val (sessionId, groupId) = first
        val group = groups.firstOrNull { it.id == groupId } ?: return base
        val (rows, done) = sessionRows(sessionId)
        return base.copy(
            mode = DayMode.PAST_LOGGED, groupId = group.id, headline = group.name,
            light = DayLights.forDay(group.name, group.sortOrder),
            restedLine = "$weekday · " + sets(done),
            sentence = sentence, exercises = rows, pillLabel = "Open", pillTarget = PillTarget.SESSION,
            more = moreSessions(loggedOn.filter { it.first != sessionId }, groups),
        )
    }

    /** The other muscles logged on the day, each with its own rows, in the order they were started. */
    private suspend fun moreSessions(others: List<Pair<Long, Long>>, groups: List<MuscleGroupWithLast>): List<DaySession> =
        others.mapNotNull { (sid, gid) ->
            val g = groups.firstOrNull { it.id == gid } ?: return@mapNotNull null
            val (rows, done) = sessionRows(sid)
            DaySession(g.id, g.name, sets(done), DayLights.forDay(g.name, g.sortOrder), rows)
        }

    private fun sets(n: Int) = "$n " + if (n == 1) "set" else "sets"

    /** One row per exercise with a set row in the session, plus how many sets are logged. */
    private suspend fun sessionRows(sessionId: Long): Pair<List<ExerciseRow>, Int> {
        val all = repo.allSets(sessionId)
        val rows = all.groupBy { it.exerciseId }.mapNotNull { (exId, sets) -> repo.exercise(exId)?.let { it to sets } }
            .sortedWith(compareBy({ it.first.sortOrder }, { it.first.id }))
            .map { (ex, sets) ->
                val logged = sets.filter { it.done }.sortedBy { it.setIndex }
                if (logged.isEmpty()) ExerciseRow(id = ex.id, name = ex.name, detail = "Not logged", load = "—", unit = unitFor(ex.loadKind, null))
                else {
                    val top = logged.maxOf { it.weightLb }
                    ExerciseRow(
                        id = ex.id, name = ex.name,
                        detail = logged.joinToString(" · ") { it.reps.toString() } + " reps" + (sets.size - logged.size).let { if (it > 0) " · $it left" else "" },
                        load = loadFor(ex.loadKind, top),
                        unit = unitFor(ex.loadKind, top),
                        logged = logged.size,
                    )
                }
            }
        return rows to all.count { it.done }
    }

    /** One tile per active exercise of the group, showing what was done last time. */
    private suspend fun plannedRows(groupId: Long, exercises: List<Exercise>, before: Long): List<ExerciseRow> {
        return exercises.filter { it.muscleGroupId == groupId }.map { ex ->
            // Each exercise's own last time: one skipped today must not borrow today's date.
            val prevSession = repo.previousSession(ex.id, before)
            val prev = if (prevSession == null) emptyList() else repo.previousSets(ex.id, before)
            val top = prev.firstOrNull()
            ExerciseRow(
                id = ex.id, name = ex.name,
                detail = if (prev.isEmpty()) "No history yet"
                else prev.joinToString(" · ") { it.reps.toString() } + " reps · " + shortDay(prevSession!!.date),
                load = if (top == null) "—" else loadFor(ex.loadKind, top.weightLb),
                unit = unitFor(ex.loadKind, top?.weightLb),
            )
        }
    }

    /** "BW" for a body-weight exercise and for a 0-lb set on any other; the number otherwise. */
    private fun loadFor(loadKind: String, weightLb: Double): String =
        if (loadKind == LoadKind.BODYWEIGHT || weightLb == 0.0) "BW" else weight(weightLb)

    private fun unitFor(loadKind: String, weightLb: Double?): String = when {
        loadKind == LoadKind.BODYWEIGHT || weightLb == 0.0 -> ""
        loadKind == LoadKind.LEVEL -> "LVL"
        else -> "LB"
    }
}
