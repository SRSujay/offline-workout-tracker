package com.example.workouts.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Plain JSON snapshot of everything the app knows. Human-readable on purpose so the user can
 * always get their data out, even without this app.
 */
@Serializable
data class Backup(
    val formatVersion: Int = 2,
    val exportedAt: String,
    val muscleGroups: List<MuscleGroupDto>,
    val exercises: List<ExerciseDto>,
    val sessions: List<SessionDto>,
    val sets: List<SetDto>,
) {
    companion object {
        const val CURRENT_FORMAT = 2
        /** Formats this build can read. v1 files simply lack loadKind and set notes. */
        val READABLE_FORMATS = setOf(1, 2)
    }
}

@Serializable
data class MuscleGroupDto(val id: Long, val name: String, val sortOrder: Int)

@Serializable
data class ExerciseDto(
    val id: Long,
    val muscleGroupId: Long,
    val name: String,
    val sortOrder: Int,
    val defaultSets: Int = 3,
    val archived: Boolean = false,
    val loadKind: String = LoadKind.LB,
)

@Serializable
data class SessionDto(
    val id: Long,
    val muscleGroupId: Long,
    /** ISO date, e.g. 2026-11-02 */
    val date: String,
    val createdAt: Long = 0,
    val note: String = "",
)

@Serializable
data class SetDto(
    val id: Long,
    val sessionId: Long,
    val exerciseId: Long,
    val setIndex: Int,
    val weightLb: Double,
    val reps: Int,
    val note: String = "",
)

val BackupJson = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
}
