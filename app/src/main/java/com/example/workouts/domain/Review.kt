package com.example.workouts.domain

import com.example.workouts.data.DoneRow
import com.example.workouts.data.LoadKind
import com.example.workouts.ui.components.weight
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The stretch of history the review page looks at. `days` 0 means everything. */
enum class Frame(val label: String, val days: Int, val phrase: String) {
    FOUR_WEEKS("4 wk", 28, "in the last four weeks"),
    THREE_MONTHS("3 mo", 91, "in the last three months"),
    SIX_MONTHS("6 mo", 182, "in the last six months"),
    ALL("All", 0, "since you started"),
}

data class ExerciseTrend(
    val id: Long, val name: String, val groupName: String, val groupSort: Int, val loadKind: String,
    /** Top set per session, oldest first. */
    val points: List<Double>,
    val sessions: Int,
    val deltaText: String,
    val up: Boolean,
)

data class Review(
    val frame: Frame,
    val sessions: Int,
    val weeks: Int,
    val line1: String,
    val line2: String,
    /** Sessions per week, or per month when the stretch is longer than half a year; oldest first. */
    val bars: List<Int>,
    val barUnit: String,
    val exercises: List<ExerciseTrend>,
    val findings: List<Finding>,
)

data class Finding(val title: String, val detail: String, val exerciseId: Long?, val bright: Boolean)

/** Everything on the review page, computed from the whole log in one pass. Pure, so it is easy to check. */
object Reviews {
    private val monthName = DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())

    fun build(all: List<DoneRow>, frame: Frame, today: LocalDate = LocalDate.now()): Review {
        val todayEpoch = today.toEpochDay()
        val firstEver = all.minOfOrNull { it.date } ?: todayEpoch
        val start = if (frame.days == 0) firstEver else maxOf(firstEver, todayEpoch - frame.days + 1)
        val rows = all.filter { it.date >= start }
        val sessionKeys = rows.map { it.date to it.groupId }.distinct()
        val weeks = (((todayEpoch - start) / 7) + 1).toInt().coerceAtLeast(1)
        val weekly = IntArray(weeks).also { arr ->
            sessionKeys.forEach { (d, _) -> val i = weeks - 1 - ((todayEpoch - d) / 7).toInt(); if (i in arr.indices) arr[i]++ }
        }.toList()

        val monthly = if (weeks > 26) {
            val first = LocalDate.ofEpochDay(start).withDayOfMonth(1)
            val months = (java.time.temporal.ChronoUnit.MONTHS.between(first, today.withDayOfMonth(1)) + 1).toInt()
            IntArray(months).also { arr ->
                sessionKeys.forEach { (d, _) ->
                    val i = java.time.temporal.ChronoUnit.MONTHS.between(first, LocalDate.ofEpochDay(d).withDayOfMonth(1)).toInt()
                    if (i in arr.indices) arr[i]++
                }
            }.toList()
        } else null
        val byGroup = sessionKeys.groupBy { it.second }.mapValues { it.value.size }
        val groupNames = rows.associate { it.groupId to it.groupName }
        val lead = byGroup.maxByOrNull { it.value }?.let { groupNames[it.key] }
        val perWeek = sessionKeys.size.toDouble() / weeks
        val line1 = if (sessionKeys.isEmpty()) "No sessions ${frame.phrase}." else "sessions ${frame.phrase}."
        val line2 = when {
            sessionKeys.isEmpty() -> ""
            weeks <= 1 -> lead?.let { "$it leads." } ?: ""
            else -> "About ${"%.1f".format(perWeek).removeSuffix(".0")} a week." + (lead?.let { " $it leads." } ?: "")
        }

        val trends = rows.groupBy { it.exerciseId }.map { (id, ex) ->
            val first = ex.first()
            val assisted = first.exerciseName.contains("assist", ignoreCase = true)
            val perSession = ex.groupBy { it.date }.toSortedMap().values.map { s ->
                if (first.loadKind == LoadKind.BODYWEIGHT) s.maxOf { it.reps }.toDouble() else s.maxOf { it.weightLb }
            }
            val delta = perSession.last() - perSession.first()
            val unit = when (first.loadKind) { LoadKind.LEVEL -> "lvl"; LoadKind.BODYWEIGHT -> "reps"; else -> "lb" }
            val better = if (assisted) delta < 0 else delta > 0
            val text = when {
                perSession.size < 2 -> "once"
                delta == 0.0 -> "steady"
                assisted -> "${weight(delta)} assist"
                else -> "${if (delta > 0) "+" else ""}${weight(delta)} $unit"
            }
            ExerciseTrend(id, first.exerciseName, first.groupName, first.groupSort, first.loadKind, perSession, perSession.size, text, better)
        }.sortedWith(compareBy({ it.groupSort }, { it.name }))

        return Review(frame, sessionKeys.size, weeks, line1, line2, monthly ?: weekly, if (monthly != null) "month" else "week", trends, findings(all, rows, trends, start, todayEpoch, weeks, byGroup, groupNames))
    }

    private fun findings(
        all: List<DoneRow>, rows: List<DoneRow>, trends: List<ExerciseTrend>, start: Long, todayEpoch: Long, weeks: Int,
        byGroup: Map<Long, Int>, groupNames: Map<Long, String>,
    ): List<Finding> {
        val out = mutableListOf<Finding>()
        if (rows.isEmpty()) return out
        val since = LocalDate.ofEpochDay(start).format(monthName)

        // Biggest gain: the exercise that moved most in the right direction.
        trends.filter { it.sessions >= 2 && it.up && it.loadKind != LoadKind.BODYWEIGHT }
            .maxByOrNull { kotlin.math.abs(it.points.last() - it.points.first()) }
            ?.let { t ->
                val from = Coach.loadLabel(t.loadKind, t.points.first()); val to = Coach.loadLabel(t.loadKind, t.points.last())
                out += Finding("${t.name} ${t.deltaText}", "From $from to $to since $since. That is real strength.", t.id, true)
            }

        // Personal bests: all-time top set landed inside this stretch.
        val bests = all.filter { it.loadKind == LoadKind.LB || it.loadKind == LoadKind.LEVEL }
            .groupBy { it.exerciseId }
            .mapNotNull { (id, ex) ->
                if (ex.first().exerciseName.contains("assist", ignoreCase = true)) return@mapNotNull null
                val best = ex.maxOf { it.weightLb }
                val firstBestDate = ex.filter { it.weightLb == best }.minOf { it.date }
                if (firstBestDate >= start && ex.any { it.date < start }) ex.first().exerciseName else null
            }
        if (bests.isNotEmpty()) {
            out += Finding(
                if (bests.size == 1) "A personal best on ${bests.first().lowercase()}" else "${bests.size} personal bests",
                if (bests.size == 1) "Your heaviest ever, set since $since." else bests.joinToString(", ") + ". Heaviest ever, all since $since.",
                null, true,
            )
        }

        // Stuck: four or more sessions at exactly the same top load.
        trends.filter { it.sessions >= 4 && it.loadKind != LoadKind.BODYWEIGHT && it.points.takeLast(4).distinct().size == 1 }
            .maxByOrNull { it.sessions }
            ?.let { t ->
                val n = t.points.reversed().takeWhile { it == t.points.last() }.size
                out += Finding(
                    "${t.name} has sat at ${Coach.loadLabel(t.loadKind, t.points.last())}",
                    "$n sessions running. Add a rep each time, then take the next step up.", t.id, false,
                )
            }

        // Marked hard most often.
        rows.filter { SetNotes.feelIn(it.note) == SetNotes.Feel.HARD }.groupBy { it.exerciseId }
            .maxByOrNull { it.value.size }?.takeIf { it.value.size >= 2 }
            ?.let { (id, hard) ->
                val days = hard.map { it.date }.distinct().size
                out += Finding("${hard.first().exerciseName} felt hard $days times", "Marked hard more than anything else. Hold the load and build reps.", id, false)
            }

        // Consistency across the stretch.
        if (weeks >= 2) {
            val weekly = IntArray(weeks).also { arr ->
                rows.map { it.date to it.groupId }.distinct().forEach { (d, _) -> val i = weeks - 1 - ((todayEpoch - d) / 7).toInt(); if (i in arr.indices) arr[i]++ }
            }
            val full = weekly.count { it >= 5 }
            val weekdays = rows.map { LocalDate.ofEpochDay(it.date).dayOfWeek }.toSet()
            val missing = DayOfWeek.values().filter { it !in weekdays && it != DayOfWeek.SUNDAY }
            out += Finding(
                "$full of $weeks weeks with five days or more",
                (if (full >= weeks * 0.6) "That is the habit doing the work." else "The weeks that slipped are where the misses are.") +
                    (missing.firstOrNull()?.let { " ${it.getDisplayName(TextStyle.FULL, Locale.getDefault())}s are empty." } ?: ""),
                null, full >= weeks * 0.6,
            )
        }

        // Fewest sessions by muscle.
        if (byGroup.size >= 2) {
            val least = byGroup.minByOrNull { it.value }!!
            val most = byGroup.maxByOrNull { it.value }!!
            if (most.value - least.value >= 3) {
                out += Finding(
                    "${groupNames[least.key]} had ${least.value}, the fewest",
                    "${groupNames[most.key]} had ${most.value}. Even it out before adding load anywhere.", null, false,
                )
            }
        }
        return out
    }
}
