package com.example.workouts.domain

import com.example.workouts.data.DayStats
import com.example.workouts.data.DoneRow
import com.example.workouts.ui.components.fullDay
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Everything on the body page for one stretch of time. */
data class BodyReview(
    val frame: Frame,
    /** Days in the stretch with anything recorded. */
    val days: Int,
    val headline: String,
    val line1: String,
    val line2: String,
    /** Steps: per day for four weeks, else averages per week (per month past half a year). */
    val bars: List<Int>,
    val barUnit: String,
    /** Weekly averages of resting heart rate, oldest first; empty when the watch has none. */
    val resting: List<Double>,
    val restingText: String,
    /** Weekly averages of sleep in hours; empty when nothing was recorded (no watch in bed). */
    val sleep: List<Double>,
    val sleepText: String,
    val kcalText: String,
    val distanceText: String,
    val findings: List<Finding>,
    /** "Watch data starts 5 Nov." when the first recorded day is inside the stretch, so earlier days don't read as empty. */
    val startNote: String = "",
)

/** Pure: a list of days from Health Connect and the lifting log in, the page out. */
object Bodies {
    /** The day's target; steps are a per-day game, so the page is built around it. */
    const val STEP_GOAL = 10_000

    private val ints: NumberFormat get() = NumberFormat.getIntegerInstance(Locale.getDefault())
    fun n(v: Long): String = ints.format(v)
    fun n(v: Double): String = ints.format(Math.round(v))
    fun hours(minutes: Double): String = "${(minutes / 60).toInt()}h ${String.format(Locale.getDefault(), "%02d", (minutes % 60).toInt())}"

    fun build(all: List<DayStats>, lifts: List<DoneRow>, frame: Frame, today: LocalDate = LocalDate.now()): BodyReview {
        val todayEpoch = today.toEpochDay()
        val firstEver = all.minOfOrNull { it.date } ?: todayEpoch
        val start = if (frame.days == 0) firstEver else maxOf(firstEver, todayEpoch - frame.days + 1)
        val rows = all.filter { it.date in start..todayEpoch }.sortedBy { it.date }
        val byDate = rows.associateBy { it.date }
        val stepDays = rows.filter { (it.steps ?: 0) > 0 }
        val avgSteps = stepDays.map { it.steps!! }.average().takeIf { stepDays.isNotEmpty() }
        val weeks = (((todayEpoch - start) / 7) + 1).toInt().coerceAtLeast(1)

        // ---- steps bars ----
        val (bars, unit) = when {
            frame == Frame.FOUR_WEEKS -> (0 until 28).map { i -> (byDate[todayEpoch - 27 + i]?.steps ?: 0L).toInt() } to "day"
            weeks > 26 -> {
                val first = LocalDate.ofEpochDay(start).withDayOfMonth(1)
                val months = ((today.year - first.year) * 12 + today.monthValue - first.monthValue + 1)
                (0 until months).map { m ->
                    val ms = first.plusMonths(m.toLong()); val me = ms.plusMonths(1)
                    val inMonth = stepDays.filter { it.date >= ms.toEpochDay() && it.date < me.toEpochDay() }
                    if (inMonth.isEmpty()) 0 else inMonth.map { it.steps!! }.average().toInt()
                } to "month"
            }
            else -> (0 until weeks).map { w ->
                val ws = todayEpoch - (weeks - 1 - w) * 7L - today.dayOfWeek.value + 1
                val inWeek = stepDays.filter { it.date >= ws && it.date < ws + 7 }
                if (inWeek.isEmpty()) 0 else inWeek.map { it.steps!! }.average().toInt()
            } to "week"
        }

        // ---- weekly lines ----
        fun weekly(pick: (DayStats) -> Double?): List<Double> = (0 until weeks).mapNotNull { w ->
            val ws = todayEpoch - (weeks - 1 - w) * 7L - today.dayOfWeek.value + 1
            rows.filter { it.date >= ws && it.date < ws + 7 }.mapNotNull(pick).takeIf { it.isNotEmpty() }?.average()
        }
        val resting = weekly { it.restingBpm?.toDouble() }
        val sleep = weekly { it.sleepMinutes?.takeIf { m -> m > 0 }?.let { m -> m / 60.0 } }
        val restingDelta = if (resting.size >= 2) resting.last() - resting.first() else 0.0
        val restingText = when {
            resting.isEmpty() -> ""
            restingDelta <= -2 -> "${n(resting.last())} · down ${n(-restingDelta)}"
            restingDelta >= 2 -> "${n(resting.last())} · up ${n(restingDelta)}"
            else -> "${n(resting.last())} · steady"
        }
        val sleepAvg = rows.mapNotNull { it.sleepMinutes?.takeIf { m -> m > 0 } }.average().takeIf { sleep.isNotEmpty() }
        val sleepText = sleepAvg?.let { hours(it) + " a night" } ?: ""
        val kcal = rows.mapNotNull { it.activeKcal?.takeIf { k -> k > 0 } }.average().takeIf { rows.any { (it.activeKcal ?: 0.0) > 0 } }
        val km = rows.mapNotNull { it.distanceM?.takeIf { d -> d > 0 } }.average().takeIf { rows.any { (it.distanceM ?: 0.0) > 0 } }?.div(1000)
        val kcalText = kcal?.let { "${n(it)} active kcal a day" } ?: ""
        val distanceText = km?.let { String.format(Locale.getDefault(), "%.1f km a day", it) } ?: ""

        // ---- headline: the per-day target is the game, so lead with how often it was met ----
        val over = stepDays.count { it.steps!! >= STEP_GOAL }
        val headline = if (avgSteps == null) "—" else "$over of ${stepDays.size}"
        val line1 = if (avgSteps == null) "No steps recorded ${frame.phrase}." else "days over ${n(STEP_GOAL.toLong())} steps ${frame.phrase}."
        val line2 = when {
            avgSteps != null && resting.isNotEmpty() -> "${n(avgSteps)} a day on average. Resting heart rate " + when {
                restingDelta <= -2 -> "${n(resting.last())}, down ${n(-restingDelta)}."
                restingDelta >= 2 -> "${n(resting.last())}, up ${n(restingDelta)}."
                else -> "${n(resting.last())}."
            }
            avgSteps != null -> "${n(avgSteps)} a day on average."
            else -> ""
        }

        // ---- findings ----
        val findings = mutableListOf<Finding>()
        val liftDates = lifts.map { it.date }.toSet()
        val liftDays = stepDays.filter { it.date in liftDates }
        val restDays = stepDays.filter { it.date !in liftDates }
        if (liftDays.size >= 3 && restDays.size >= 3) {
            val l = liftDays.map { it.steps!! }.average(); val r = restDays.map { it.steps!! }.average()
            findings += when {
                r > l * 1.1 -> Finding("You walk more on rest days", "Rest days ${n(r)} steps, lift days ${n(l)}. The gym day is the quieter one.", null, true)
                l > r * 1.1 -> Finding("Lift days are your walking days too", "Lift days ${n(l)} steps, rest days ${n(r)}.", null, true)
                else -> Finding("Steps don't depend on training", "Lift days ${n(l)} steps, rest days ${n(r)}. Same either way.", null, false)
            }
        }
        if (stepDays.size >= 7) {
            var best = 0; var run = 0; var prev = Long.MIN_VALUE
            stepDays.forEach { d -> run = if (d.steps!! >= STEP_GOAL && d.date == prev + 1) run + 1 else if (d.steps >= STEP_GOAL) 1 else 0; prev = d.date; best = maxOf(best, run) }
            if (best >= 2) findings += Finding("Longest run over ${n(STEP_GOAL.toLong())}: $best days", "That many days in a row ${frame.phrase}.", null, best >= 5)
            val top = stepDays.maxBy { it.steps!! }
            findings += Finding("Best day: ${n(top.steps!!)} steps", fullDay(top.date) + (if (top.date in liftDates) ", a lift day." else "."), null, false)
        }
        // Resting heart rate already sits in the headline and the watch panel; no third mention.
        val hardDates = lifts.filter { SetNotes.feelIn(it.note) == SetNotes.Feel.HARD }.map { it.date }.toSet()
        if (sleepAvg != null && hardDates.size >= 3) {
            // The night before a day: sleep sessions are stored on the day they end.
            val nightBefore = { d: Long -> byDate[d]?.sleepMinutes?.takeIf { it > 0 } }
            val hard = hardDates.mapNotNull(nightBefore); val other = liftDates.filter { it !in hardDates }.mapNotNull(nightBefore)
            if (hard.size >= 3 && other.size >= 3) {
                val h = hard.average(); val o = other.average()
                findings += if (h < o - 30) Finding("Hard sets follow shorter nights", "Before days you tagged hard: ${hours(h)}. Before other lift days: ${hours(o)}.", null, true)
                else Finding("Sleep isn't behind the hard sets", "Before days you tagged hard: ${hours(h)}. Before other lift days: ${hours(o)}.", null, false)
            }
        }
        if (stepDays.size >= 14) {
            val byDow = stepDays.groupBy { LocalDate.ofEpochDay(it.date).dayOfWeek }.filterValues { it.size >= 2 }.mapValues { (_, v) -> v.map { it.steps!! }.average() }
            if (byDow.size >= 5) {
                val low = byDow.minBy { it.value }; val high = byDow.maxBy { it.value }
                fun name(d: DayOfWeek) = d.getDisplayName(TextStyle.FULL, Locale.getDefault())
                if (high.value > low.value * 1.3) findings += Finding("${name(low.key)}s are your quietest", "${n(low.value)} steps on average, against ${n(high.value)} on ${name(high.key)}s.", null, false)
            }
        }
        if (kcal != null && liftDays.size >= 3 && restDays.size >= 3) {
            val l = rows.filter { it.date in liftDates }.mapNotNull { it.activeKcal }.average()
            val r = rows.filter { it.date !in liftDates }.mapNotNull { it.activeKcal }.average()
            if (l > 0 && r > 0 && l > r * 1.15) findings += Finding("Lift days burn about ${n(l - r)} more", "${n(l)} active kcal on lift days, ${n(r)} on rest days, by the watch's count.", null, false)
        }

        val startNote = if (rows.isNotEmpty() && frame.days > 0 && firstEver > todayEpoch - frame.days + 1) "Watch data starts ${fullDay(firstEver, today)}." else ""
        return BodyReview(frame, rows.size, headline, line1, line2, bars, unit, resting, restingText, sleep, sleepText, kcalText, distanceText, findings, startNote)
    }
}
