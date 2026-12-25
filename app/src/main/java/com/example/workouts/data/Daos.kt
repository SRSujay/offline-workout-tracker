package com.example.workouts.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MuscleGroupDao {
    @Insert suspend fun insert(group: MuscleGroup): Long
    @Insert suspend fun insertAll(groups: List<MuscleGroup>)
    @Update suspend fun update(group: MuscleGroup)
    @Query("SELECT * FROM muscle_groups ORDER BY sortOrder") suspend fun all(): List<MuscleGroup>
    @Query("SELECT * FROM muscle_groups WHERE id = :id") fun observe(id: Long): Flow<MuscleGroup?>
    @Query("SELECT * FROM muscle_groups WHERE id = :id") suspend fun get(id: Long): MuscleGroup?
    @Query("SELECT COUNT(*) FROM muscle_groups") suspend fun count(): Int

    @Query(
        """
        SELECT mg.id AS id, mg.name AS name, mg.sortOrder AS sortOrder,
          (SELECT MAX(s.date) FROM sessions s
             WHERE s.muscleGroupId = mg.id
               AND EXISTS (SELECT 1 FROM sets st WHERE st.sessionId = s.id AND st.done = 1)) AS lastDate
        FROM muscle_groups mg
        ORDER BY mg.sortOrder
        """
    )
    fun observeWithLast(): Flow<List<MuscleGroupWithLast>>
}

@Dao
interface ExerciseDao {
    @Insert suspend fun insert(exercise: Exercise): Long
    @Insert suspend fun insertAll(exercises: List<Exercise>)
    @Update suspend fun update(exercise: Exercise)
    @Query("SELECT * FROM exercises WHERE id = :id") suspend fun get(id: Long): Exercise?
    @Query("SELECT * FROM exercises WHERE id = :id") fun observe(id: Long): Flow<Exercise?>
    @Query("SELECT * FROM exercises ORDER BY muscleGroupId, sortOrder") suspend fun all(): List<Exercise>

    @Query("SELECT * FROM exercises WHERE muscleGroupId = :groupId AND archived = 0 ORDER BY sortOrder")
    fun observeActive(groupId: Long): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises WHERE archived = 0 ORDER BY muscleGroupId, sortOrder")
    fun observeAllActive(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises WHERE muscleGroupId = :groupId AND archived = 0 ORDER BY sortOrder")
    suspend fun active(groupId: Long): List<Exercise>

    /**
     * The exercises that belong to one session: those with a set row in it, logged or not. This
     * is what a session screen shows, so a day never changes shape because the plan changed later.
     */
    @Query(
        """
        SELECT * FROM exercises WHERE id IN (SELECT DISTINCT exerciseId FROM sets WHERE sessionId = :sessionId)
        ORDER BY sortOrder, id
        """
    )
    fun observeInSession(sessionId: Long): Flow<List<Exercise>>

    @Query(
        """
        SELECT * FROM exercises WHERE id IN (SELECT DISTINCT exerciseId FROM sets WHERE sessionId = :sessionId)
        ORDER BY sortOrder, id
        """
    )
    suspend fun inSession(sessionId: Long): List<Exercise>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM exercises WHERE muscleGroupId = :groupId")
    suspend fun nextSortOrder(groupId: Long): Int

    @Query("SELECT * FROM exercises WHERE muscleGroupId = :groupId AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun byName(groupId: Long, name: String): Exercise?

    /** Every exercise ever used for a group, with when it was last done and how often. */
    @Query(
        """
        SELECT e.id AS id, e.name AS name, e.archived AS archived, e.loadKind AS loadKind,
               MAX(s.date) AS lastDate, COUNT(DISTINCT s.id) AS sessions
        FROM exercises e
        LEFT JOIN sets st ON st.exerciseId = e.id AND st.done = 1
        LEFT JOIN sessions s ON s.id = st.sessionId
        WHERE e.muscleGroupId = :groupId
        GROUP BY e.id
        ORDER BY lastDate DESC, e.name
        """
    )
    fun observeCatalog(groupId: Long): Flow<List<ExerciseSummary>>
}

@Dao
interface SessionDao {
    @Insert suspend fun insert(session: WorkoutSession): Long
    @Insert suspend fun insertAll(sessions: List<WorkoutSession>)
    @Update suspend fun update(session: WorkoutSession)
    @Query("SELECT * FROM sessions ORDER BY date") suspend fun all(): List<WorkoutSession>
    @Query("SELECT * FROM sessions WHERE id = :id") fun observe(id: Long): Flow<WorkoutSession?>

    @Query("SELECT * FROM sessions WHERE muscleGroupId = :groupId AND date = :date ORDER BY id LIMIT 1")
    suspend fun forDate(groupId: Long, date: Long): WorkoutSession?

    /** Most recent completed session for a group before `date`. */
    @Query(
        """
        SELECT s.* FROM sessions s WHERE s.muscleGroupId = :groupId AND s.date < :date
          AND EXISTS (SELECT 1 FROM sets st WHERE st.sessionId = s.id AND st.done = 1)
        ORDER BY s.date DESC LIMIT 1
        """
    )
    suspend fun previousForGroup(groupId: Long, date: Long): WorkoutSession?

    /** Dates (epoch day) of every completed session, newest first. */
    @Query(
        """
        SELECT DISTINCT s.date FROM sessions s
        WHERE EXISTS (SELECT 1 FROM sets st WHERE st.sessionId = s.id AND st.done = 1)
        ORDER BY s.date DESC
        """
    )
    fun observeCompletedDates(): Flow<List<Long>>

    @Query("SELECT * FROM sessions WHERE muscleGroupId = :groupId ORDER BY date DESC")
    suspend fun allForGroup(groupId: Long): List<WorkoutSession>

    /** Sessions on one date that have at least one confirmed set. */
    @Query(
        """
        SELECT s.* FROM sessions s WHERE s.date = :date
          AND EXISTS (SELECT 1 FROM sets st WHERE st.sessionId = s.id AND st.done = 1)
        ORDER BY s.id
        """
    )
    fun observeCompletedOn(date: Long): Flow<List<WorkoutSession>>

    /** Every session on one date, confirmed or merely planned, oldest first. */
    @Query("SELECT * FROM sessions WHERE date = :date ORDER BY id")
    fun observeOn(date: Long): Flow<List<WorkoutSession>>

    /** Drops planned (never started) sessions on a date for every group but `keepGroupId`. */
    @Query(
        """
        DELETE FROM sessions WHERE date = :date AND muscleGroupId <> :keepGroupId AND note = ''
          AND NOT EXISTS (SELECT 1 FROM sets st WHERE st.sessionId = sessions.id AND st.done = 1)
        """
    )
    suspend fun deleteUnstartedOn(date: Long, keepGroupId: Long)

    /** Most recent session before `date` in which this exercise has at least one confirmed set. */
    @Query(
        """
        SELECT s.* FROM sessions s
        WHERE s.date < :date
          AND EXISTS (SELECT 1 FROM sets st WHERE st.sessionId = s.id AND st.exerciseId = :exerciseId AND st.done = 1)
        ORDER BY s.date DESC LIMIT 1
        """
    )
    suspend fun previousWithExercise(exerciseId: Long, date: Long): WorkoutSession?

    /**
     * Remove sessions from earlier days that carry no user input at all: no confirmed set, no
     * typed weight or reps beyond the pre-filled suggestion, and no note. Anything the user
     * touched is kept.
     */
    @Query(
        """
        DELETE FROM sessions WHERE date < :today
          AND note = ''
          AND NOT EXISTS (SELECT 1 FROM sets st WHERE st.sessionId = sessions.id AND st.done = 1)
          AND NOT EXISTS (
            SELECT 1 FROM sets st WHERE st.sessionId = sessions.id
              AND NOT EXISTS (
                SELECT 1 FROM sets p JOIN sessions ps ON ps.id = p.sessionId
                WHERE p.exerciseId = st.exerciseId AND p.done = 1 AND ps.date < sessions.date
                  AND p.weightLb = st.weightLb AND p.reps = st.reps
              )
              AND (st.weightLb <> 0 OR st.reps <> 0)
          )
        """
    )
    suspend fun pruneUntouchedBefore(today: Long)
}

@Dao
interface SetDao {
    @Insert suspend fun insert(set: SetEntry): Long
    @Insert suspend fun insertAll(sets: List<SetEntry>)
    @Update suspend fun update(set: SetEntry)
    @Query("UPDATE sets SET weightLb = :weightLb WHERE id = :id") suspend fun setWeight(id: Long, weightLb: Double)
    @Query("UPDATE sets SET reps = :reps WHERE id = :id") suspend fun setReps(id: Long, reps: Int)
    @Query("UPDATE sets SET done = :done WHERE id = :id") suspend fun setDone(id: Long, done: Boolean)
    @Query("UPDATE sets SET note = :note WHERE id = :id") suspend fun setNote(id: Long, note: String)
    @Query("SELECT * FROM sets WHERE id = :id") suspend fun get(id: Long): SetEntry?
    @Query("DELETE FROM sets WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId AND done = 0")
    suspend fun deleteUndone(sessionId: Long, exerciseId: Long)
    @Query("DELETE FROM sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId")
    suspend fun deleteFor(sessionId: Long, exerciseId: Long)
    @Query("SELECT * FROM sets WHERE sessionId = :sessionId AND done = 1 ORDER BY exerciseId, setIndex")
    suspend fun doneForSession(sessionId: Long): List<SetEntry>
    @Query("SELECT * FROM sets ORDER BY sessionId, exerciseId, setIndex") suspend fun all(): List<SetEntry>

    @Query("SELECT * FROM sets WHERE sessionId = :sessionId ORDER BY exerciseId, setIndex")
    fun observeForSession(sessionId: Long): Flow<List<SetEntry>>
    @Query("SELECT COUNT(*) FROM sets WHERE sessionId = :sessionId AND done = 0")
    suspend fun countUndone(sessionId: Long): Int
    @Query("SELECT COUNT(*) FROM sets WHERE sessionId = :sessionId AND done = 1")
    suspend fun countDone(sessionId: Long): Int
    @Query("SELECT * FROM sets WHERE sessionId = :sessionId ORDER BY exerciseId, setIndex")
    suspend fun forSession(sessionId: Long): List<SetEntry>
    @Query("SELECT COUNT(*) FROM sets WHERE exerciseId = :exerciseId AND done = 1")
    suspend fun countDoneForExercise(exerciseId: Long): Int

    @Query("SELECT * FROM sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId AND done = 1 ORDER BY setIndex")
    suspend fun doneFor(sessionId: Long, exerciseId: Long): List<SetEntry>

    @Query("SELECT COUNT(*) FROM sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId")
    suspend fun countFor(sessionId: Long, exerciseId: Long): Int

    @Query("SELECT * FROM sets WHERE sessionId = :sessionId AND exerciseId = :exerciseId ORDER BY setIndex, id")
    suspend fun forExercise(sessionId: Long, exerciseId: Long): List<SetEntry>

    @Query("UPDATE sets SET setIndex = :index WHERE id = :id") suspend fun setIndex(id: Long, index: Int)

    /** Drops unconfirmed sets that duplicate another set's index (left behind by a seeding race in 0.3.0). */
    @Query(
        """
        DELETE FROM sets WHERE sessionId = :sessionId AND done = 0 AND id NOT IN (
            SELECT MIN(id) FROM sets WHERE sessionId = :sessionId GROUP BY exerciseId, setIndex
        )
        """
    )
    suspend fun deleteDuplicateUndone(sessionId: Long): Int

    @Query(
        """
        SELECT s.date AS date, st.sessionId AS sessionId, st.setIndex AS setIndex,
               st.weightLb AS weightLb, st.reps AS reps, st.note AS note, s.note AS sessionNote
        FROM sets st JOIN sessions s ON s.id = st.sessionId
        WHERE st.exerciseId = :exerciseId AND st.done = 1
        ORDER BY s.date DESC, st.setIndex ASC
        """
    )
    fun observeHistory(exerciseId: Long): Flow<List<HistoryRow>>

    @Query(
        """
        SELECT s.date AS date, st.sessionId AS sessionId, st.exerciseId AS exerciseId, e.name AS exerciseName,
               e.loadKind AS loadKind, g.id AS groupId, g.name AS groupName, g.sortOrder AS groupSort,
               st.setIndex AS setIndex, st.weightLb AS weightLb, st.reps AS reps, st.note AS note
        FROM sets st JOIN sessions s ON s.id = st.sessionId
                     JOIN exercises e ON e.id = st.exerciseId
                     JOIN muscle_groups g ON g.id = e.muscleGroupId
        WHERE st.done = 1
        ORDER BY s.date, st.exerciseId, st.setIndex
        """
    )
    fun observeAllDone(): Flow<List<DoneRow>>
}

@Dao
interface MaintenanceDao {
    @Query("DELETE FROM sets") suspend fun clearSets()
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM exercises") suspend fun clearExercises()
    @Query("DELETE FROM muscle_groups") suspend fun clearGroups()
}
