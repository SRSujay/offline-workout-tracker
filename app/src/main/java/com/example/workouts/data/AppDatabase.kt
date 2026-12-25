package com.example.workouts.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MuscleGroup::class, Exercise::class, WorkoutSession::class, SetEntry::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun muscleGroups(): MuscleGroupDao
    abstract fun exercises(): ExerciseDao
    abstract fun sessions(): SessionDao
    abstract fun sets(): SetDao
    abstract fun maintenance(): MaintenanceDao

    companion object {
        /** v1 -> v2: load kind per exercise, free-text note per set. Additive, no data touched. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN loadKind TEXT NOT NULL DEFAULT 'LB'")
                db.execSQL("ALTER TABLE sets ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "workouts.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}

/** The user's current split. Used only when the database is empty. */
object DefaultProgram {
    val days: List<Pair<String, List<String>>> = listOf(
        "Chest" to listOf("Chest Machine Press", "Machine Flies"),
        "Triceps" to listOf("Tricep Pushdown", "Overhead Extension"),
        "Back" to listOf("Lat Pulldown", "Seated Row"),
        "Biceps" to listOf("Bicep Curl", "Hammer Curl"),
        "Shoulders" to listOf("Shoulder Press", "Lateral Raise"),
        "Legs" to listOf("Leg Press", "Leg Extension"),
    )
}
