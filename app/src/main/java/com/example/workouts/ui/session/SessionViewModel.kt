package com.example.workouts.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.workouts.data.AutoBackup
import com.example.workouts.data.Exercise
import com.example.workouts.data.ExerciseSummary
import com.example.workouts.data.SetEntry
import com.example.workouts.data.WorkoutRepository
import com.example.workouts.data.WorkoutSession
import com.example.workouts.domain.Coach
import com.example.workouts.domain.SetNotes
import com.example.workouts.ui.components.weight
import com.example.workouts.ui.theme.DayLight
import com.example.workouts.ui.theme.DayLights
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExerciseState(val exercise: Exercise, val sets: List<SetEntry>, val previous: List<SetEntry>)

data class SessionUi(
    val loaded: Boolean = false,
    val groupName: String = "",
    val light: DayLight = DayLights.neutral,
    val session: WorkoutSession? = null,
    val exercises: List<ExerciseState> = emptyList(),
    val currentIndex: Int = 0,
    val doneCount: Int = 0,
    val totalCount: Int = 0,
    val catalog: List<ExerciseSummary> = emptyList(),
    val backupMessage: String? = null,
    val selectedSetId: Long? = null,
) {
    val current: ExerciseState? get() = exercises.getOrNull(currentIndex)
    /** The next unlogged set of the current exercise: what "Log set" confirms. */
    val currentSet: SetEntry? get() = current?.sets?.firstOrNull { !it.done }
    /** The set shown in the number block: one the user tapped, else the next unlogged one. */
    val editingSet: SetEntry? get() = current?.sets?.firstOrNull { it.id == selectedSetId } ?: currentSet
    val allDone: Boolean get() = totalCount > 0 && doneCount == totalCount
    /** The next exercise with something left to log, looking past the current one and wrapping round. */
    val next: ExerciseState? get() = nextAfter(exercises, currentIndex)

    companion object {
        fun nextAfter(exercises: List<ExerciseState>, index: Int): ExerciseState? {
            if (exercises.isEmpty()) return null
            return (1 until exercises.size).map { exercises[(index + it) % exercises.size] }.firstOrNull { st -> st.sets.any { !it.done } }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModel(
    private val repo: WorkoutRepository,
    private val autoBackup: AutoBackup,
    private val groupId: Long,
    private val date: Long?,
    initialExerciseId: Long? = null,
) : ViewModel() {

    private val session = MutableStateFlow<WorkoutSession?>(null)
    private val previous = MutableStateFlow<Map<Long, List<SetEntry>>>(emptyMap())
    private val focus = MutableStateFlow<Long?>(initialExerciseId)     // exercise the user tapped into, else first unfinished
    private val backupMessage = MutableStateFlow<String?>(null)
    private val selectedSet = MutableStateFlow<Long?>(null)   // a set the user tapped to edit

    init {
        viewModelScope.launch {
            val s = if (date == null) repo.getOrCreateTodaySession(groupId) else repo.getOrCreateSession(groupId, date)
            repo.syncSession(s)
            session.value = s
            repo.observeSessionExercises(s.id).collect { exercises ->
                previous.value = exercises.associate { it.id to repo.previousSets(it.id, s.date) }
            }
        }
    }

    val state: StateFlow<SessionUi> = session.filterNotNull().flatMapLatest { s ->
        combine(
            repo.observeGroup(groupId), repo.observeSessionExercises(s.id), repo.observeSets(s.id),
            repo.observeSession(s.id), previous, focus, repo.observeCatalog(groupId), backupMessage, selectedSet,
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val group = values[0] as com.example.workouts.data.MuscleGroup?
            val exercises = values[1] as List<Exercise>
            val sets = values[2] as List<SetEntry>
            val live = values[3] as WorkoutSession?
            val prev = values[4] as Map<Long, List<SetEntry>>
            val focused = values[5] as Long?
            val catalog = values[6] as List<ExerciseSummary>
            val msg = values[7] as String?
            val selected = values[8] as Long?
            val byEx = sets.groupBy { it.exerciseId }
            val states = exercises.map { ex -> ExerciseState(ex, byEx[ex.id].orEmpty().sortedBy { it.setIndex }, prev[ex.id].orEmpty()) }
            val idx = states.indexOfFirst { it.exercise.id == focused }.takeIf { it >= 0 }
                ?: states.indexOfFirst { st -> st.sets.any { !it.done } }.takeIf { it >= 0 }
                ?: 0
            SessionUi(
                loaded = true,
                groupName = group?.name ?: "",
                light = group?.let { DayLights.forDay(it.name, it.sortOrder) } ?: DayLights.neutral,
                session = live ?: s,
                exercises = states,
                currentIndex = idx,
                doneCount = sets.count { it.done },
                totalCount = sets.size,
                catalog = catalog,
                backupMessage = msg,
                selectedSetId = selected,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionUi())

    fun focusExercise(id: Long) { focus.value = id; selectedSet.value = null }

    /** Tap any set pill to edit that set, logged or not. */
    fun selectSet(set: SetEntry) { focus.value = set.exerciseId; selectedSet.value = set.id }
    fun clearSelection() { selectedSet.value = null }

    fun deleteSet(set: SetEntry) {
        viewModelScope.launch { repo.deleteSet(set); if (selectedSet.value == set.id) selectedSet.value = null }
    }

    fun adjustWeight(set: SetEntry, kind: String, direction: Int) {
        val v = (set.weightLb + direction * Coach.step(kind)).coerceAtLeast(0.0)
        viewModelScope.launch { repo.setWeight(set.id, v) }
    }

    fun adjustReps(set: SetEntry, direction: Int) {
        viewModelScope.launch { repo.setReps(set.id, (set.reps + direction).coerceAtLeast(0)) }
    }

    /** An emptied field stores 0, so backspacing the last digit clears the number instead of snapping back. */
    fun setWeightText(set: SetEntry, text: String) {
        val t = text.trim().replace(',', '.')
        val v = if (t.isEmpty() || t == ".") 0.0 else t.toDoubleOrNull() ?: return
        if (v < 0 || !v.isFinite() || v > 9999) return
        viewModelScope.launch { repo.setWeight(set.id, v) }
    }

    fun setRepsText(set: SetEntry, text: String) {
        val t = text.trim()
        val v = if (t.isEmpty()) 0 else t.toIntOrNull() ?: return
        if (v < 0 || v > 999) return
        viewModelScope.launch { repo.setReps(set.id, v) }
    }

    fun logSet(set: SetEntry) {
        viewModelScope.launch {
            val fresh = repo.getSet(set.id) ?: return@launch
            // Only reps are required: 0 lb is a real set (body weight on an exercise usually loaded).
            if (fresh.reps <= 0) return@launch
            repo.setDone(fresh.id, true)
            // Stay on this exercise while it has sets left. After its last set, move on to the
            // next exercise *after* it (wrapping round); if nothing is left anywhere, stay put so
            // the screen never jumps back to an earlier exercise on its own.
            if (repo.setsFor(fresh.sessionId, fresh.exerciseId).any { !it.done }) {
                focus.value = fresh.exerciseId
            } else {
                val ui = state.value
                val idx = ui.exercises.indexOfFirst { it.exercise.id == fresh.exerciseId }
                val refreshed = ui.exercises.map { st -> if (st.exercise.id == fresh.exerciseId) st.copy(sets = st.sets.map { if (it.id == fresh.id) it.copy(done = true) else it }) else st }
                focus.value = SessionUi.nextAfter(refreshed, idx)?.exercise?.id ?: fresh.exerciseId
            }
            selectedSet.value = null
        }
    }

    fun undoSet(set: SetEntry) { viewModelScope.launch { repo.setDone(set.id, false); selectedSet.value = null } }

    fun addSet(st: ExerciseState) {
        val s = session.value ?: return
        viewModelScope.launch { repo.addSet(s.id, st.exercise.id, st.sets.lastOrNull()) }
    }

    /** Tags and free text live in the set's single note string; always re-read before rewriting. */
    fun setFeel(set: SetEntry, feel: SetNotes.Feel?) = editNote(set) { n -> SetNotes.encode(feel, n.drop, n.text) }
    fun toggleDrop(set: SetEntry) = editNote(set) { n -> SetNotes.encode(n.feel, !n.drop, n.text) }
    fun setSetText(set: SetEntry, text: String) = editNote(set) { n -> SetNotes.encode(n.feel, n.drop, text.take(120)) }

    private fun editNote(set: SetEntry, change: (SetNotes.Parsed) -> String) {
        viewModelScope.launch {
            val fresh = repo.getSet(set.id) ?: return@launch
            repo.setNote(fresh.id, change(SetNotes.parse(fresh.note)))
        }
    }

    fun setSessionNote(note: String) {
        val s = state.value.session ?: return
        viewModelScope.launch { repo.updateNote(s, note.take(500)) }
    }

    fun rename(ex: Exercise, name: String) { if (name.isNotBlank()) viewModelScope.launch { repo.renameExercise(ex, name) } }
    fun setLoadKind(ex: Exercise, kind: String) { viewModelScope.launch { repo.setLoadKind(ex, kind) } }

    fun replace(ex: Exercise, newName: String) {
        val s = session.value ?: return
        viewModelScope.launch { val t = repo.replaceExercise(s, ex, newName); focus.value = t.id }
    }

    fun addExercise(name: String) {
        val s = session.value ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            focus.value = repo.addExerciseToSession(s, name)
            selectedSet.value = null
        }
    }

    fun removeFromToday(ex: Exercise) {
        val s = session.value ?: return
        viewModelScope.launch { repo.removeFromToday(s, ex); focus.value = null }
    }

    /** Called on Finish: writes the backup folder if one is set, then reports. */
    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            val r = autoBackup.runIfConfigured()
            backupMessage.value = r.exceptionOrNull()?.let { "Backup folder could not be written: ${it.message}" }
            onDone()
        }
    }

    fun loadText(set: SetEntry?): String = set?.let { if (it.weightLb == 0.0) "" else weight(it.weightLb) } ?: ""
    fun repsText(set: SetEntry?): String = set?.let { if (it.reps == 0) "" else it.reps.toString() } ?: ""
}
