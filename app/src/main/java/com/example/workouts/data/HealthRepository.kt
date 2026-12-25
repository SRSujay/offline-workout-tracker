package com.example.workouts.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

/** One calendar day of watch data from Health Connect. A null means nothing was recorded. */
data class DayStats(
    val date: Long,
    val steps: Long?,
    val activeKcal: Double?,
    val distanceM: Double?,
    val restingBpm: Long?,
    val avgBpm: Long?,
    val sleepMinutes: Long?,
)

/**
 * What came back from Health Connect for a stretch of days, plus how it went: [problem] is the
 * reason a read failed (shown on the page instead of pretending the days were empty), and
 * [stepSources] counts the step records each app wrote, so "nothing recorded" can be told apart
 * from "Samsung Health isn't syncing into Health Connect".
 */
data class HealthReading(val days: List<DayStats>, val problem: String?, val stepSources: Map<String, Int>)

/**
 * Reads the watch's numbers out of Health Connect, the on-device store Samsung Health syncs into.
 * Read-only, and only through Health Connect's own permission sheet; the app still has no
 * network access, so the data is read here and goes nowhere.
 */
class HealthRepository(private val context: Context) {

    enum class Availability { UNAVAILABLE, NEEDS_UPDATE, AVAILABLE }

    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    val stepsPermission: String = HealthPermission.getReadPermission(StepsRecord::class)

    /** One read permission per data type the body page shows. */
    val dataPermissions: Set<String> = setOf(
        stepsPermission,
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
    )

    /** Everything to ask for at once: the data types plus leave to read further back than 30 days. */
    val permissions: Set<String> = dataPermissions + HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

    fun availability(): Availability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> Availability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Availability.NEEDS_UPDATE
        else -> Availability.UNAVAILABLE
    }

    suspend fun granted(): Set<String> =
        runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    fun requestContract() = PermissionController.createRequestPermissionResultContract()

    /**
     * Daily totals and averages for the stretch, oldest first; only the granted types are asked
     * for. Aggregation is Health Connect's own (it merges overlapping records from several apps);
     * if that call fails or finds no steps, the raw step records are read and summed per day as
     * a second opinion, so one broken aggregate never blanks the page.
     */
    suspend fun read(from: LocalDate, to: LocalDate, granted: Set<String>): HealthReading {
        val metrics = mutableSetOf<AggregateMetric<*>>()
        if (stepsPermission in granted) metrics += StepsRecord.COUNT_TOTAL
        if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted) metrics += ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL
        if (HealthPermission.getReadPermission(DistanceRecord::class) in granted) metrics += DistanceRecord.DISTANCE_TOTAL
        if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in granted) metrics += RestingHeartRateRecord.BPM_AVG
        if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) metrics += HeartRateRecord.BPM_AVG
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) metrics += SleepSessionRecord.SLEEP_DURATION_TOTAL
        if (metrics.isEmpty()) return HealthReading(emptyList(), null, emptyMap())
        val range = TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay())

        val aggregated = runCatching {
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, range, Period.ofDays(1))).map { b ->
                DayStats(
                    date = b.startTime.toLocalDate().toEpochDay(),
                    steps = b.result[StepsRecord.COUNT_TOTAL],
                    activeKcal = b.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories,
                    distanceM = b.result[DistanceRecord.DISTANCE_TOTAL]?.inMeters,
                    restingBpm = b.result[RestingHeartRateRecord.BPM_AVG],
                    avgBpm = b.result[HeartRateRecord.BPM_AVG],
                    sleepMinutes = b.result[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes(),
                )
            }
        }
        var problem = aggregated.exceptionOrNull()?.let { describe(it) }
        var days = aggregated.getOrDefault(emptyList())

        var sources = emptyMap<String, Int>()
        if (stepsPermission in granted) {
            val raw = runCatching { rawSteps(range) }
            raw.exceptionOrNull()?.let { problem = problem ?: describe(it) }
            raw.getOrNull()?.let { (perDay, perApp) ->
                sources = perApp
                if (days.none { (it.steps ?: 0) > 0 } && perDay.isNotEmpty()) {
                    val byDate = days.associateBy { it.date }.toMutableMap()
                    perDay.forEach { (date, steps) ->
                        val d = byDate[date] ?: DayStats(date, null, null, null, null, null, null)
                        byDate[date] = d.copy(steps = steps)
                    }
                    days = byDate.values.sortedBy { it.date }
                    if (aggregated.isSuccess) problem = null
                }
            }
        }
        days = days.filter { it.steps != null || it.activeKcal != null || it.distanceM != null || it.restingBpm != null || it.avgBpm != null || it.sleepMinutes != null }
        return HealthReading(days, problem, sources)
    }

    /** Step records page by page: steps per day (the busiest app's count, so two apps never add up), and records per app. */
    private suspend fun rawSteps(range: TimeRangeFilter): Pair<Map<Long, Long>, Map<String, Int>> {
        val perDayPerApp = mutableMapOf<Long, MutableMap<String, Long>>()
        val perApp = mutableMapOf<String, Int>()
        var token: String? = null
        var pages = 0
        do {
            val page = client.readRecords(ReadRecordsRequest(StepsRecord::class, range, pageSize = 1000, pageToken = token))
            page.records.forEach { r ->
                val app = r.metadata.dataOrigin.packageName
                val zone = r.startZoneOffset ?: ZoneId.systemDefault()
                val day = r.startTime.atZone(zone).toLocalDate().toEpochDay()
                perDayPerApp.getOrPut(day) { mutableMapOf() }.merge(app, r.count, Long::plus)
                perApp.merge(app, 1, Int::plus)
            }
            token = page.pageToken
        } while (token != null && ++pages < 200)
        return perDayPerApp.mapValues { (_, apps) -> apps.values.max() } to perApp
    }

    private fun describe(t: Throwable): String =
        (t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName).take(160)

    companion object {
        /** A readable name for the app that wrote a record. */
        fun appName(packageName: String): String = when {
            packageName == "com.sec.android.app.shealth" -> "Samsung Health"
            packageName == "com.google.android.apps.fitness" -> "Google Fit"
            packageName == "com.google.android.apps.healthdata" -> "Health Connect"
            packageName == "com.example.workouts" -> "this app"
            // Android's own step counter writes as com.android.healthconnect.phone.<hash>.
            packageName.startsWith("com.android.healthconnect.phone") -> "this phone's step counter"
            else -> packageName
        }
    }
}
