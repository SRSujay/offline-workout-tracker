package com.example.workouts.domain

import com.example.workouts.data.Exercise
import com.example.workouts.data.LoadKind
import com.example.workouts.data.SetEntry
import com.example.workouts.ui.components.weight

/** A sentence with the part worth emphasising. Rendered as text, with `emphasis` in the day's tint. */
data class Sentence(val before: String, val emphasis: String = "", val after: String = "") {
    val plain get() = before + emphasis + after
}

/** The app speaks in sentences. Every rule reads only from the user's own log. */
object Coach {

    /** A load of 0 is the person's own weight, whatever the exercise is usually measured in. */
    fun loadLabel(kind: String, value: Double): String = when {
        kind == LoadKind.BODYWEIGHT || value == 0.0 -> "body weight"
        kind == LoadKind.LEVEL -> "level ${weight(value)}"
        else -> "${weight(value)} lb"
    }

    fun step(kind: String): Double = if (kind == LoadKind.LEVEL) 1.0 else 5.0

    /**
     * What to say on the day screen before training.
     * @param previous the exercise's sets from the last time it was done, in order
     * @param twoBack the sets from the time before that
     */
    fun beforeSession(
        restedDays: Long?,
        exercise: Exercise?,
        previous: List<SetEntry>,
        twoBack: List<SetEntry>,
        lastNote: String,
    ): Sentence {
        if (exercise == null || previous.isEmpty()) {
            return Sentence("First time here. ", "Start light", " and find your numbers.")
        }
        val note = lastNote.lowercase()
        val top = previous.first()
        val load = loadLabel(exercise.loadKind, top.weightLb)
        if ("hard" in note || "tough" in note || "fail" in note || previous.any { "hard" in it.note.lowercase() }) {
            return Sentence("${cap(load)} felt hard last time. ", "Hold it today", " and go for the reps.")
        }
        val sameLoad = previous.all { it.weightLb == top.weightLb } && twoBack.isNotEmpty() && twoBack.all { it.weightLb == top.weightLb }
        val topReps = previous.minOf { it.reps }
        if (sameLoad && topReps >= 12 && twoBack.minOf { it.reps } >= 12 && exercise.loadKind != LoadKind.BODYWEIGHT) {
            // On an assisted machine the number is help, so progress is *less* of it; at 0 there
            // is nothing left to take away and the reps are the progress.
            val assisted = exercise.name.contains("assist", ignoreCase = true)
            val nextLoad = if (assisted) top.weightLb - step(exercise.loadKind) else top.weightLb + step(exercise.loadKind)
            if (!assisted || top.weightLb > 0) {
                val next = loadLabel(exercise.loadKind, nextLoad.coerceAtLeast(0.0))
                return Sentence("$topReps on every set, twice in a row. ", "Try $next", " today.")
            }
        }
        if ("same" in note) {
            return Sentence("You wrote ", "\"do the same\"", ". Last time: $load × ${previous.joinToString(" · ") { it.reps.toString() }}.")
        }
        return Sentence("Last time $load × ${previous.joinToString(" · ") { it.reps.toString() }}. ", "Match it", " or beat one set.")
    }

    fun restedLine(restedDays: Long?, dayIndex: Int, totalDays: Int): String {
        val rest = when {
            restedDays == null -> "first session"
            restedDays <= 1L -> "trained yesterday"
            restedDays < 7L -> "rested $restedDays days"
            restedDays == 7L -> "rested a week"
            else -> "rested $restedDays days"
        }
        return "Day $dayIndex of $totalDays · $rest"
    }

    private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
}
