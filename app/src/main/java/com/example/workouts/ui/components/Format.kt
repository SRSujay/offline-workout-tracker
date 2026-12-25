package com.example.workouts.ui.components

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val shortDateYear = DateTimeFormatter.ofPattern("MMM d yyyy", Locale.getDefault())
private val longDate = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.getDefault())
private val longDateYear = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())

/** "Today", "Yesterday", "3 days ago", "Oct 30". */
fun relativeDay(epochDay: Long?, today: LocalDate = LocalDate.now()): String {
    if (epochDay == null) return "Not yet"
    val date = LocalDate.ofEpochDay(epochDay)
    val days = ChronoUnit.DAYS.between(date, today)
    return when {
        days <= 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 14L -> "$days days ago"
        // Another year gets its year: "Dec 30" alone read as a date still to come.
        date.year != today.year -> date.format(shortDateYear)
        else -> date.format(shortDate)
    }
}

fun fullDay(epochDay: Long, today: LocalDate = LocalDate.now()): String {
    val date = LocalDate.ofEpochDay(epochDay)
    return if (date.year == today.year) date.format(longDate) else date.format(longDateYear)
}

fun shortDay(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(shortDate)

/** 90.0 -> "90", 92.5 -> "92.5" */
fun weight(lb: Double): String =
    if (lb == Math.floor(lb)) lb.toLong().toString() else String.format(Locale.US, "%.1f", lb)

fun setSummary(weightLb: Double, reps: Int): String = "${weight(weightLb)} × $reps"

/** "1 session", "12 sessions". */
fun sessions(n: Int): String = if (n == 1) "1 session" else "$n sessions"

/**
 * "90 × 10"; just "10" for a body-weight exercise, where the load is the person; and "BW × 10" for
 * a 0-lb set on an exercise that is usually loaded (pull-ups done without the belt today).
 */
fun setLabel(loadKind: String, weightLb: Double, reps: Int): String = when {
    loadKind == com.example.workouts.data.LoadKind.BODYWEIGHT -> reps.toString()
    weightLb == 0.0 -> "BW × $reps"
    else -> setSummary(weightLb, reps)
}
