package com.example.workouts

import androidx.activity.ComponentActivity

/** Release builds: nothing. The debug source set has the emulator data seeder. */
object DebugHooks {
    @Suppress("UNUSED_PARAMETER")
    fun onCreate(activity: ComponentActivity) = Unit
}
