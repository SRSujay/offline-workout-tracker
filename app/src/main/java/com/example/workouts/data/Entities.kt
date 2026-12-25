package com.example.workouts.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "muscle_groups")
data class MuscleGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int,
)

@Entity(
    tableName = "exercises",
    foreignKeys = [ForeignKey(
        entity = MuscleGroup::class,
        parentColumns = ["id"],
        childColumns = ["muscleGroupId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("muscleGroupId")],
)
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val muscleGroupId: Long,
    val name: String,
    val sortOrder: Int,
    val defaultSets: Int = 3,
    val archived: Boolean = false,
    /** How the load is measured: LB (pounds), LEVEL (a machine setting) or BODYWEIGHT. */
    val loadKind: String = LoadKind.LB,
)

object LoadKind {
    const val LB = "LB"
    const val LEVEL = "LEVEL"
    const val BODYWEIGHT = "BODYWEIGHT"
    val all = listOf(LB, LEVEL, BODYWEIGHT)
}

/** One visit to the gym for one muscle group. `date` is LocalDate.toEpochDay(). */
@Entity(
    tableName = "sessions",
    foreignKeys = [ForeignKey(
        entity = MuscleGroup::class,
        parentColumns = ["id"],
        childColumns = ["muscleGroupId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("muscleGroupId"), Index("date"), Index(value = ["muscleGroupId", "date"], unique = true)],
)
data class WorkoutSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val muscleGroupId: Long,
    val date: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val note: String = "",
)

/** One set. `done` = false means it is a pre-filled suggestion the user has not confirmed yet. */
@Entity(
    tableName = "sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId"), Index("exerciseId")],
)
data class SetEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val setIndex: Int,
    val weightLb: Double,
    val reps: Int,
    val done: Boolean = false,
    /** Free text for the set: "+2 neutral", "to failure", "was hard". */
    val note: String = "",
)

// ---- Query projections ----

data class MuscleGroupWithLast(
    val id: Long,
    val name: String,
    val sortOrder: Int,
    val lastDate: Long?,
)

data class HistoryRow(
    val date: Long,
    val sessionId: Long,
    val setIndex: Int,
    val weightLb: Double,
    val reps: Int,
    val note: String,
    val sessionNote: String = "",
)

data class ExerciseSummary(
    val id: Long,
    val name: String,
    val archived: Boolean,
    val loadKind: String,
    val lastDate: Long?,
    val sessions: Int,
)

/** One confirmed set with everything the review page needs, across the whole log. */
data class DoneRow(
    val date: Long,
    val sessionId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val loadKind: String,
    val groupId: Long,
    val groupName: String,
    val groupSort: Int,
    val setIndex: Int,
    val weightLb: Double,
    val reps: Int,
    val note: String,
)
