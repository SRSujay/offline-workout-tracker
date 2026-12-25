package com.example.workouts.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.time.LocalDate

class WorkoutRepository(private val db: AppDatabase, private val filesDir: File) {

    private val groups = db.muscleGroups()
    private val exercises = db.exercises()
    private val sessions = db.sessions()
    private val sets = db.sets()

    // ---- startup ----

    suspend fun ensureSeeded() {
        if (groups.count() > 0) return
        db.withTransaction {
            DefaultProgram.days.forEachIndexed { gi, (groupName, exerciseNames) ->
                val groupId = groups.insert(MuscleGroup(name = groupName, sortOrder = gi))
                exerciseNames.forEachIndexed { ei, exName ->
                    exercises.insert(Exercise(muscleGroupId = groupId, name = exName, sortOrder = ei))
                }
            }
        }
    }

    suspend fun pruneEmptySessions() = sessions.pruneUntouchedBefore(LocalDate.now().toEpochDay())

    // ---- home ----

    fun observeGroupsWithLast(): Flow<List<MuscleGroupWithLast>> = groups.observeWithLast()
    fun observeGroup(id: Long): Flow<MuscleGroup?> = groups.observe(id)
    suspend fun group(id: Long): MuscleGroup? = groups.get(id)
    suspend fun renameGroup(group: MuscleGroup, name: String) = groups.update(group.copy(name = name.trim()))

    // ---- exercises ----

    fun observeActiveExercises(groupId: Long): Flow<List<Exercise>> = exercises.observeActive(groupId)
    fun observeAllActiveExercises(): Flow<List<Exercise>> = exercises.observeAllActive()
    fun observeExercise(id: Long): Flow<Exercise?> = exercises.observe(id)
    suspend fun exercise(id: Long): Exercise? = exercises.get(id)

    suspend fun addExercise(groupId: Long, name: String): Long =
        exercises.insert(
            Exercise(muscleGroupId = groupId, name = name.trim(), sortOrder = exercises.nextSortOrder(groupId))
        )

    /**
     * Put an exercise called `name` on this group's day. If the group already knows the name
     * (active or archived), that exercise is used, so history is never split across duplicates.
     */
    suspend fun addOrReviveExercise(groupId: Long, name: String): Long {
        val n = name.trim()
        require(n.isNotEmpty())
        return db.withTransaction {
            val existing = exercises.byName(groupId, n)
            when {
                existing == null -> exercises.insert(Exercise(muscleGroupId = groupId, name = n, sortOrder = exercises.nextSortOrder(groupId)))
                existing.archived -> { exercises.update(existing.copy(archived = false, sortOrder = exercises.nextSortOrder(groupId))); existing.id }
                else -> existing.id
            }
        }
    }

    /**
     * Dragged to the bin on the home screen: the exercise leaves the session on `date`, its sets
     * there included (the bin names how many logged sets go before the finger lifts). Its sets on
     * every other day stay. On today or a coming day it also leaves the group's plan, so the next
     * session does not bring it back; tidying a past day leaves the plan alone.
     */
    suspend fun removeExerciseFromDay(exerciseId: Long, date: Long = LocalDate.now().toEpochDay()) {
        db.withTransaction {
            val ex = exercises.get(exerciseId) ?: return@withTransaction
            if (date >= LocalDate.now().toEpochDay()) exercises.update(ex.copy(archived = true))
            sessions.forDate(ex.muscleGroupId, date)?.let { sets.deleteFor(it.id, ex.id) }
        }
    }

    suspend fun renameExercise(exercise: Exercise, name: String) = exercises.update(exercise.copy(name = name.trim()))

    /** Archived exercises keep their history but no longer appear on the day screen. */
    suspend fun archiveExercise(exercise: Exercise) = exercises.update(exercise.copy(archived = true))

    fun observeCatalog(groupId: Long): Flow<List<ExerciseSummary>> = exercises.observeCatalog(groupId)

    /**
     * Persist a new order for a group's active exercises. Ids not in `orderedIds` keep their
     * relative order after the listed ones, so a stale list from the UI cannot drop anything.
     */
    suspend fun reorderExercises(groupId: Long, orderedIds: List<Long>) {
        db.withTransaction {
            val active = exercises.active(groupId)
            val byId = active.associateBy { it.id }
            val ordered = orderedIds.mapNotNull { byId[it] } + active.filter { it.id !in orderedIds }
            ordered.forEachIndexed { i, ex -> if (ex.sortOrder != i) exercises.update(ex.copy(sortOrder = i)) }
        }
    }

    /**
     * Swap `old` for an exercise called `newName` in this group, for today's session onward.
     * History of both is kept. If `newName` was used before, it is revived with its history.
     */
    suspend fun replaceExercise(session: WorkoutSession, old: Exercise, newName: String): Exercise {
        val name = newName.trim()
        require(name.isNotEmpty())
        return db.withTransaction {
            val revived = exercises.byName(old.muscleGroupId, name)
            val target = if (revived != null) {
                exercises.update(revived.copy(archived = false, sortOrder = old.sortOrder)); revived.copy(archived = false, sortOrder = old.sortOrder)
            } else {
                val id = exercises.insert(Exercise(muscleGroupId = old.muscleGroupId, name = name, sortOrder = old.sortOrder, loadKind = old.loadKind))
                exercises.get(id)!!
            }
            if (target.id != old.id) {
                exercises.update(old.copy(archived = true))
                sets.deleteUndone(session.id, old.id)
            }
            if (sets.countFor(session.id, target.id) == 0) seedSetsFor(session.id, target, session.date)
            target
        }
    }

    /** Remove an exercise from today only (and from the day's template). Its history stays. */
    suspend fun removeFromToday(session: WorkoutSession, exercise: Exercise) {
        db.withTransaction {
            sets.deleteUndone(session.id, exercise.id)
            exercises.update(exercise.copy(archived = true))
        }
    }

    /**
     * A muscle's logged sessions before `before`, newest first, each with its confirmed sets:
     * every one in the last [days] days, and at least [atLeast] when it was trained less often.
     */
    suspend fun pastSessions(groupId: Long, before: Long, days: Int = 35, atLeast: Int = 3, atMost: Int = 10): List<Pair<WorkoutSession, List<SetEntry>>> {
        val out = mutableListOf<Pair<WorkoutSession, List<SetEntry>>>()
        for (s in sessions.allForGroup(groupId)) {
            if (s.date >= before) continue
            if (out.size >= atMost || (out.size >= atLeast && s.date < before - days)) break
            val done = sets.doneForSession(s.id)
            if (done.isNotEmpty()) out += s to done
        }
        return out
    }

    suspend fun previousSessionForGroup(groupId: Long, beforeDate: Long): WorkoutSession? =
        sessions.previousForGroup(groupId, beforeDate)

    fun observeCompletedDates(): Flow<List<Long>> = sessions.observeCompletedDates()

    // ---- logging ----

    /**
     * Returns today's session for the group, creating it (with pre-filled suggestion sets copied from
     * the last time each exercise was done) if it does not exist yet.
     */
    suspend fun getOrCreateTodaySession(groupId: Long): WorkoutSession =
        getOrCreateSession(groupId, LocalDate.now().toEpochDay())

    /** The session for a group on a date, created with pre-filled suggestion sets if missing. */
    suspend fun getOrCreateSession(groupId: Long, date: Long): WorkoutSession {
        // Lookup and insert share one transaction. Room serializes write transactions, so two
        // callers racing (e.g. a double-tap that opens the day twice) cannot both insert.
        return db.withTransaction {
            sessions.forDate(groupId, date) ?: run {
                val id = sessions.insert(WorkoutSession(muscleGroupId = groupId, date = date))
                exercises.active(groupId).forEach { ex -> seedSetsFor(id, ex, date) }
                sessions.forDate(groupId, date)!!
            }
        }
    }

    fun observeCompletedOn(date: Long): Flow<List<WorkoutSession>> = sessions.observeCompletedOn(date)
    fun observeSessionsOn(date: Long): Flow<List<WorkoutSession>> = sessions.observeOn(date)

    /**
     * Pencil a muscle group in for a coming day: creates its session (pre-filled from last time)
     * and drops any other never-started plan on that date, so a day has one plan.
     */
    suspend fun planSession(groupId: Long, date: Long): WorkoutSession = db.withTransaction {
        sessions.deleteUnstartedOn(date, groupId)
        getOrCreateSession(groupId, date)
    }
    suspend fun doneSets(sessionId: Long): List<SetEntry> = sets.doneForSession(sessionId)
    suspend fun allSets(sessionId: Long): List<SetEntry> = sets.forSession(sessionId)
    suspend fun hasUndoneSets(sessionId: Long): Boolean = sets.countUndone(sessionId) > 0

    /**
     * The exercises of one session: everything with a set row in it, logged or not, in plan
     * order. A session is defined by its own sets, not by the group's current plan, so what the
     * home screen lists for a day and what the session screen opens are always the same thing.
     */
    fun observeSessionExercises(sessionId: Long): Flow<List<Exercise>> = exercises.observeInSession(sessionId)

    /**
     * Bring a session in line before it is shown. For a session nothing has been logged in yet
     * (today's, or a planned day) the plan is still in charge: exercises added to the plan since
     * it was created get their suggestion sets, exercises taken off the plan lose their unlogged
     * placeholders. Once anything is logged the session is its own record and only its existing
     * rows are tidied: duplicates from the 0.3.0 seeding race go, and untouched 0 × 0
     * placeholders re-seed when history has arrived since (a merged backup).
     */
    suspend fun syncSession(session: WorkoutSession) {
        // One transaction: two callers racing here used to both see "no sets" and each seed three.
        db.withTransaction {
            val untouched = sets.countDone(session.id) == 0
            val active = exercises.active(session.muscleGroupId)
            if (untouched && session.date >= LocalDate.now().toEpochDay()) {
                val activeIds = active.map { it.id }.toSet()
                exercises.inSession(session.id).filter { it.id !in activeIds }.forEach { sets.deleteUndone(session.id, it.id) }
                active.forEach { ex -> if (sets.countFor(session.id, ex.id) == 0) seedSetsFor(session.id, ex, session.date) }
            }
            val members = exercises.inSession(session.id)
            if (sets.deleteDuplicateUndone(session.id) > 0) members.forEach { renumber(session.id, it.id) }
            members.forEach { ex ->
                val existing = sets.forExercise(session.id, ex.id)
                if (existing.isNotEmpty() && existing.all { !it.done && it.weightLb == 0.0 && it.reps == 0 && it.note.isEmpty() }
                    && previousSets(ex.id, session.date).isNotEmpty()
                ) {
                    sets.deleteUndone(session.id, ex.id)
                    seedSetsFor(session.id, ex, session.date)
                }
            }
        }
    }

    /**
     * Put an exercise on this session (and on the group's plan for next time). An exercise the
     * group already knows, active or archived, is reused so its history stays in one place; if
     * it has no sets in this session yet it gets suggestion sets from the last time it was done.
     */
    suspend fun addExerciseToSession(session: WorkoutSession, name: String): Long = db.withTransaction {
        val id = addOrReviveExercise(session.muscleGroupId, name)
        if (sets.countFor(session.id, id) == 0) seedSetsFor(session.id, exercises.get(id)!!, session.date)
        id
    }

    private suspend fun seedSetsFor(sessionId: Long, ex: Exercise, date: Long) {
        val previous = previousSets(ex.id, date)
        val count = ex.defaultSets      // always the default (3); the user adds a fourth by hand
        val rows = (0 until count).map { i ->
            val p = previous.getOrNull(i) ?: previous.lastOrNull()
            SetEntry(
                sessionId = sessionId,
                exerciseId = ex.id,
                setIndex = i,
                weightLb = p?.weightLb ?: 0.0,
                reps = p?.reps ?: 0,
                done = false,
            )
        }
        sets.insertAll(rows)
    }

    /** Confirmed sets from the most recent earlier session for this exercise, in set order. */
    suspend fun previousSets(exerciseId: Long, beforeDate: Long): List<SetEntry> {
        val prev = sessions.previousWithExercise(exerciseId, beforeDate) ?: return emptyList()
        return sets.doneFor(prev.id, exerciseId)
    }

    suspend fun previousSession(exerciseId: Long, beforeDate: Long): WorkoutSession? =
        sessions.previousWithExercise(exerciseId, beforeDate)

    fun observeSession(id: Long): Flow<WorkoutSession?> = sessions.observe(id)
    fun observeSets(sessionId: Long): Flow<List<SetEntry>> = sets.observeForSession(sessionId)

    /** Column-level writes: a stale UI snapshot can never overwrite a field the user just changed. */
    suspend fun setWeight(setId: Long, weightLb: Double) = sets.setWeight(setId, weightLb)
    suspend fun setReps(setId: Long, reps: Int) = sets.setReps(setId, reps)
    suspend fun setDone(setId: Long, done: Boolean) = sets.setDone(setId, done)
    suspend fun setNote(setId: Long, note: String) = sets.setNote(setId, note.take(200))
    suspend fun setLoadKind(exercise: Exercise, kind: String) {
        require(kind in LoadKind.all)
        exercises.update(exercise.copy(loadKind = kind))
    }
    suspend fun getSet(setId: Long): SetEntry? = sets.get(setId)
    suspend fun setsFor(sessionId: Long, exerciseId: Long): List<SetEntry> = sets.forExercise(sessionId, exerciseId)

    suspend fun addSet(sessionId: Long, exerciseId: Long, after: SetEntry?) {
        val index = sets.countFor(sessionId, exerciseId)
        sets.insert(
            SetEntry(
                sessionId = sessionId,
                exerciseId = exerciseId,
                setIndex = index,
                weightLb = after?.weightLb ?: 0.0,
                reps = after?.reps ?: 0,
            )
        )
    }

    suspend fun deleteSet(set: SetEntry) {
        db.withTransaction {
            sets.delete(set.id)
            renumber(set.sessionId, set.exerciseId)
        }
    }

    private suspend fun renumber(sessionId: Long, exerciseId: Long) {
        sets.forExercise(sessionId, exerciseId).forEachIndexed { i, s -> if (s.setIndex != i) sets.setIndex(s.id, i) }
    }

    suspend fun updateNote(session: WorkoutSession, note: String) = sessions.update(session.copy(note = note))

    // ---- history ----

    fun observeHistory(exerciseId: Long): Flow<List<HistoryRow>> = sets.observeHistory(exerciseId)
    fun observeAllDone(): Flow<List<DoneRow>> = sets.observeAllDone()

    // ---- Keep-style text export ----

    /**
     * One text per muscle group in the exact style of the Google Keep notes the app replaced, newest first:
     *
     *     10/28/2026
     *     Weight assisted pull ups
     *     1st set - 50p - 9 reps
     *     ...
     *     Do the same
     */
    suspend fun keepStyleNotes(): Map<String, String> = db.withTransaction {
        val exById = exercises.all().associateBy { it.id }
        groups.all().associate { g ->
            val sb = StringBuilder()
            for (s in sessions.allForGroup(g.id)) {
                val done = sets.doneForSession(s.id)
                if (done.isEmpty()) continue
                val d = LocalDate.ofEpochDay(s.date)
                sb.append("${d.monthValue}/${d.dayOfMonth}/${d.year}\n")
                done.groupBy { it.exerciseId }.forEach { (exId, exSets) ->
                    val ex = exById[exId] ?: return@forEach
                    sb.append(ex.name).append('\n')
                    exSets.sortedBy { it.setIndex }.forEachIndexed { i, st ->
                        val ord = when (i + 1) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${i + 1}th" }
                        val w = formatLoad(st.weightLb)
                        val unit = if (ex.loadKind == LoadKind.LB) "p" else ""
                        sb.append("$ord set - $w$unit - ${st.reps} reps")
                        if (st.note.isNotBlank()) sb.append(' ').append(st.note)
                        sb.append('\n')
                    }
                    sb.append('\n')
                }
                if (s.note.isNotBlank()) sb.append(s.note).append("\n\n")
            }
            g.name to sb.toString()
        }
    }

    private fun formatLoad(v: Double): String =
        if (v == Math.floor(v)) v.toLong().toString() else String.format(java.util.Locale.US, "%.1f", v)

    // ---- backup ----

    /** One consistent snapshot: all four reads happen inside a single transaction. */
    suspend fun exportBackup(): Backup = db.withTransaction {
        Backup(
            exportedAt = java.time.Instant.now().toString(),
            muscleGroups = groups.all().map { MuscleGroupDto(it.id, it.name, it.sortOrder) },
            exercises = exercises.all().map {
                ExerciseDto(it.id, it.muscleGroupId, it.name, it.sortOrder, it.defaultSets, it.archived, it.loadKind)
            },
            sessions = sessions.all().map {
                SessionDto(it.id, it.muscleGroupId, LocalDate.ofEpochDay(it.date).toString(), it.createdAt, it.note)
            },
            sets = sets.all().filter { it.done }.map {
                SetDto(it.id, it.sessionId, it.exerciseId, it.setIndex, it.weightLb, it.reps, it.note)
            },
        )
    }

    /** Throws with a readable message if the backup is not something we can safely load. */
    fun validateBackup(backup: Backup) {
        require(backup.formatVersion in Backup.READABLE_FORMATS) {
            "Backup format ${backup.formatVersion} is not supported by this version of the app"
        }
        require(backup.exercises.all { it.loadKind in LoadKind.all }) { "Exercise with an unknown load kind" }
        require(backup.sets.all { it.note.length <= 200 }) { "Set note longer than 200 characters" }
        require(backup.muscleGroups.isNotEmpty()) { "Backup has no muscle groups" }
        require(backup.exercises.all { it.defaultSets in 1..20 }) { "Exercise with invalid default set count" }
        require(backup.sets.all { it.weightLb >= 0 && it.weightLb.isFinite() && it.reps >= 0 && it.setIndex >= 0 }) {
            "Set with a negative or invalid weight, reps or index"
        }
        require(backup.sessions.all { runCatching { LocalDate.parse(it.date) }.isSuccess }) { "Session with an invalid date" }
    }

    // ---- pre-restore safety copies (app-private, excluded from backups) ----

    private val safetyDir get() = File(filesDir, "pre-restore").apply { mkdirs() }

    fun latestSafetyCopy(): File? = safetyDir.listFiles { f -> f.extension == "json" }?.maxByOrNull { it.name }

    private suspend fun writeSafetyCopy() {
        val json = BackupJson.encodeToString(Backup.serializer(), exportBackup())
        val stamp = java.time.LocalDateTime.now().toString().replace(':', '-')
        File(safetyDir, "pre-restore-$stamp.json").writeText(json)
        safetyDir.listFiles { f -> f.extension == "json" }?.sortedByDescending { it.name }?.drop(3)?.forEach { it.delete() }
    }

    /** Undo the most recent restore by loading the safety copy taken just before it. */
    suspend fun undoLastRestore() {
        val f = latestSafetyCopy() ?: error("No restore to undo")
        val backup = BackupJson.decodeFromString(Backup.serializer(), f.readText())
        validateBackup(backup)
        replaceAll(backup)
        f.delete()
    }

    /** Replaces everything in the database with the backup contents, after saving a safety copy. */
    suspend fun importBackup(backup: Backup) {
        validateBackup(backup)
        writeSafetyCopy()
        replaceAll(backup)
    }

    /** What a merge did: days added, days this phone already had, exercises created on the way. */
    data class MergeResult(val added: Int, val skipped: Int, val newExercises: Int)

    /**
     * Adds the backup's sessions this phone does not have yet (matched by muscle name + date) and
     * leaves everything else alone. Muscles and exercises are matched by name, created when
     * missing, revived when archived. A safety copy is taken first so Undo works for this too.
     */
    suspend fun mergeBackup(backup: Backup): MergeResult {
        validateBackup(backup)
        writeSafetyCopy()
        return db.withTransaction {
            val groupIds = HashMap<Long, Long>()      // backup group id -> local id
            val existingGroups = groups.all().toMutableList()
            backup.muscleGroups.forEach { g ->
                val local = existingGroups.firstOrNull { it.name.equals(g.name.trim(), ignoreCase = true) }
                    ?: MuscleGroup(groups.insert(MuscleGroup(name = g.name.trim(), sortOrder = (existingGroups.maxOfOrNull { it.sortOrder } ?: -1) + 1)), g.name.trim(), g.sortOrder).also { existingGroups += it }
                groupIds[g.id] = local.id
            }
            val exerciseIds = HashMap<Long, Long>()   // backup exercise id -> local id
            var newExercises = 0
            backup.exercises.forEach { e ->
                val gid = groupIds[e.muscleGroupId] ?: return@forEach
                val n = e.name.trim()
                if (n.isEmpty()) return@forEach
                val existing = exercises.byName(gid, n)
                exerciseIds[e.id] = when {
                    existing == null -> { newExercises++; exercises.insert(Exercise(muscleGroupId = gid, name = n, sortOrder = exercises.nextSortOrder(gid), defaultSets = e.defaultSets, archived = e.archived, loadKind = e.loadKind)) }
                    else -> {
                        // An exercise with no history yet (a placeholder) takes the backup's load kind:
                        // a cable curl logged in levels must not come in as pounds.
                        val kind = if (sets.countDoneForExercise(existing.id) == 0) e.loadKind else existing.loadKind
                        val revive = existing.archived && !e.archived
                        if (kind != existing.loadKind || revive) {
                            exercises.update(existing.copy(loadKind = kind, archived = if (revive) false else existing.archived, sortOrder = if (revive) exercises.nextSortOrder(gid) else existing.sortOrder))
                        }
                        existing.id
                    }
                }
            }
            val setsBySession = backup.sets.groupBy { it.sessionId }
            var added = 0; var skipped = 0
            backup.sessions.forEach { s ->
                val gid = groupIds[s.muscleGroupId] ?: return@forEach
                val date = LocalDate.parse(s.date).toEpochDay()
                if (sessions.forDate(gid, date) != null) { skipped++; return@forEach }
                val id = sessions.insert(WorkoutSession(muscleGroupId = gid, date = date, createdAt = if (s.createdAt > 0) s.createdAt else System.currentTimeMillis(), note = s.note))
                setsBySession[s.id].orEmpty().forEach { st ->
                    val ex = exerciseIds[st.exerciseId] ?: return@forEach
                    sets.insert(SetEntry(sessionId = id, exerciseId = ex, setIndex = st.setIndex, weightLb = st.weightLb, reps = st.reps, done = true, note = st.note))
                }
                added++
            }
            MergeResult(added, skipped, newExercises)
        }
    }

    private suspend fun replaceAll(backup: Backup) {
        db.withTransaction {
            val m = db.maintenance()
            m.clearSets(); m.clearSessions(); m.clearExercises(); m.clearGroups()
            groups.insertAll(backup.muscleGroups.map { MuscleGroup(it.id, it.name, it.sortOrder) })
            exercises.insertAll(backup.exercises.map {
                Exercise(it.id, it.muscleGroupId, it.name, it.sortOrder, it.defaultSets, it.archived, it.loadKind)
            })
            sessions.insertAll(backup.sessions.map {
                WorkoutSession(it.id, it.muscleGroupId, LocalDate.parse(it.date).toEpochDay(), it.createdAt, it.note)
            })
            sets.insertAll(backup.sets.map {
                SetEntry(it.id, it.sessionId, it.exerciseId, it.setIndex, it.weightLb, it.reps, done = true, note = it.note)
            })
        }
    }
}
