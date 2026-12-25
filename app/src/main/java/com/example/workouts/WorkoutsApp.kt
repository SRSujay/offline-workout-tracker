package com.example.workouts

import android.app.Application
import com.example.workouts.data.AppDatabase
import com.example.workouts.data.AutoBackup
import com.example.workouts.data.HealthRepository
import com.example.workouts.data.Settings
import com.example.workouts.data.WorkoutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WorkoutsApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.build(this) }
    val repository: WorkoutRepository by lazy { WorkoutRepository(database, filesDir) }
    val settings: Settings by lazy { Settings(this) }
    val autoBackup: AutoBackup by lazy { AutoBackup(this, repository, settings) }
    val health: HealthRepository by lazy { HealthRepository(this) }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            repository.ensureSeeded()
            repository.pruneEmptySessions()
        }
    }
}
