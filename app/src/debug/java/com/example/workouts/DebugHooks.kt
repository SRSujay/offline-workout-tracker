package com.example.workouts

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * Debug builds only. `adb shell am start -n com.example.workouts/.MainActivity --ez seedHealth true`
 * asks Health Connect for write access and plants 120 days of made-up watch data so the body
 * page can be looked at on an emulator, which has no Samsung Health.
 */
object DebugHooks {
    private val writes = setOf(
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(RestingHeartRateRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class),
    )

    fun onCreate(activity: ComponentActivity) {
        val wanted = activity.intent?.getBooleanExtra("seedHealth", false) == true
        val launcher = activity.registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
            if (granted.containsAll(writes)) activity.lifecycleScope.launch { seed(activity) }
            else Log.w("DebugHooks", "write permissions not granted: $granted")
        }
        if (wanted) launcher.launch(writes)
    }

    private suspend fun seed(activity: ComponentActivity) {
        val client = HealthConnectClient.getOrCreate(activity)
        val zone = ZoneId.systemDefault()
        val rnd = Random(7)
        val today = LocalDate.now()
        val records = mutableListOf<androidx.health.connect.client.records.Record>()
        val now = Instant.now().minusSeconds(60)
        // Re-running the seeder must not double the counts: drop what this app wrote before.
        val whole = TimeRangeFilter.between(today.minusDays(121).atStartOfDay(zone).toInstant(), now.plusSeconds(60))
        runCatching {
            listOf(StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class, RestingHeartRateRecord::class, HeartRateRecord::class, SleepSessionRecord::class)
                .forEach { client.deleteRecords(it, whole) }
        }
        for (i in 0..120) {   // today is a part day: Health Connect rejects records that end in the future
            val d = today.minusDays(i.toLong())
            val off = zone.rules.getOffset(d.atStartOfDay(zone).toInstant())
            val start = d.atTime(LocalTime.of(7, 0)).atZone(zone).toInstant()
            val end = d.atTime(LocalTime.of(22, 0)).atZone(zone).toInstant().let { if (it.isAfter(now)) now else it }
            if (!end.isAfter(start)) continue
            val weekend = d.dayOfWeek.value >= 6
            val fraction = (end.epochSecond - start.epochSecond).toDouble() / (15 * 3600)
            val steps = (((if (weekend) 13_500 else 10_200) + rnd.nextInt(-3_000, 4_000) + (if (i > 60) -1_500 else 0)) * fraction).toInt()
            records += StepsRecord(start, off, end, off, steps.toLong(), Metadata.manualEntry())
            records += DistanceRecord(start, off, end, off, Length.meters(steps * 0.72), Metadata.manualEntry())
            records += ActiveCaloriesBurnedRecord(start, off, end, off, Energy.kilocalories(380.0 + steps / 40.0 + rnd.nextInt(-60, 60)), Metadata.manualEntry())
            records += RestingHeartRateRecord(d.atTime(LocalTime.of(6, 30)).atZone(zone).toInstant(), off, (62 - i / 40 + rnd.nextInt(-2, 3)).toLong(), Metadata.manualEntry())
            val t = d.atTime(LocalTime.of(12, 0)).atZone(zone).toInstant()
            if (t.plusSeconds(600).isAfter(now)) continue
            records += HeartRateRecord(t, off, t.plusSeconds(600), off, listOf(HeartRateRecord.Sample(t, (70 + rnd.nextInt(-5, 15)).toLong())), Metadata.manualEntry())
            if (i <= 10) {
                val sleepStart = d.minusDays(1).atTime(LocalTime.of(23, 30)).atZone(zone).toInstant()
                records += SleepSessionRecord(sleepStart, off, sleepStart.plusSeconds((5.5 * 3600 + rnd.nextInt(0, 7200)).toLong()), off, metadata = Metadata.manualEntry())
            }
        }
        val r = runCatching { records.chunked(500).forEach { client.insertRecords(it) } }
        Log.i("DebugHooks", r.fold({ "seeded ${records.size} records" }, { "seed failed: $it" }))
    }
}
