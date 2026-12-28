package com.example.gym.ui

import com.example.gym.data.LogEntryEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

// What the tree works out from the log to help during a workout: which muscles are due, the set to
// beat while logging, and which exercises are old enough to fold away.

// ---- Due ------------------------------------------------------------------

/** A muscle left much longer than usual, with the set that was done last for it. */
data class DueMuscle(
    val areaId: Long,
    val name: String,
    val exercise: ExerciseUi,
    val row: SetRowUi,
    val daysSince: Int,
    val usualGap: Int,
)

/** Due hints swiped away: muscle id to the day (as epoch day) it counts from. */
data class HiddenDue(
    /** Hidden on this day only. */
    val onDay: Map<Long, Long> = emptyMap(),
    /** Hidden until the muscle is trained after this day (its last training when it was hidden). */
    val untilTrained: Map<Long, Long> = emptyMap(),
)

private const val DUE_AFTER_GAPS = 2.0
private const val DUE_HISTORY_DAYS = 180L
private const val DUE_MIN_DAYS_TRAINED = 4
/** Left this long, a muscle isn't late any more: it was dropped. */
private const val DUE_GIVE_UP_DAYS = 60
private const val DUE_MAX_SHOWN = 3

/**
 * The muscles that are due on [today], the latest compared with their own rhythm first: more than
 * twice their usual (median) gap over the last half year. Replacing an exercise by another one for
 * the same muscle therefore never makes anything due.
 */
internal fun dueMuscles(tree: TreeUi, today: LocalDate, hidden: HiddenDue): List<DueMuscle> =
    tree.categories.flatMap { it.muscleGroups }.flatMap { it.areas }.mapNotNull { area ->
        val days = tree.trainingDays[area.id].orEmpty()
            .filter { it <= today && it >= today.minusDays(DUE_HISTORY_DAYS) }.distinct().sorted()
        if (days.size < DUE_MIN_DAYS_TRAINED) return@mapNotNull null
        val gaps = days.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }.sorted()
        val usual = (gaps[(gaps.size - 1) / 2] + gaps[gaps.size / 2]) / 2.0
        val last = days.last()
        val since = ChronoUnit.DAYS.between(last, today).toInt()
        if (since <= DUE_AFTER_GAPS * usual || since > DUE_GIVE_UP_DAYS) return@mapNotNull null
        if (hidden.onDay[area.id] == today.toEpochDay()) return@mapNotNull null
        if (hidden.untilTrained[area.id]?.let { last.toEpochDay() <= it } == true) return@mapNotNull null
        val (exercise, row) = area.exercises.filter { !it.archived }
            .flatMap { e -> e.setRows.filter { it.hasEntry }.map { e to it } }
            .maxByOrNull { it.second.date ?: LocalDate.MIN } ?: return@mapNotNull null
        (since / usual) to DueMuscle(area.id, area.name, exercise, row, since, usual.roundToInt())
    }.sortedByDescending { it.first }.take(DUE_MAX_SHOWN).map { it.second }

// ---- The set to beat --------------------------------------------------------

/** The earlier sets of the exercise being logged, and how its weights add up. */
data class PastSets(val sets: List<LogEntryEntity>, val addOnFactor: Float, val bodyweightBase: Boolean) {
    /** Kilos that can be compared; a plain body weight set only compares with another one. */
    internal fun load(weight: Float?, extraKg: Float?): Float = effectiveWeight(weight ?: 0f, extraKg, addOnFactor) ?: 0f

    internal fun comparable(a: Float?, b: Float?) = bodyweightBase || (a == null) == (b == null)
}

/** The [set] to beat, and whether the wheels already beat it (with more reps, or a new top weight). */
data class SetToBeat(val set: LogEntryEntity, val beaten: Boolean, val heaviest: Boolean = false)

/**
 * The best earlier set at this weight or a heavier one: the most reps, then the heaviest. When
 * nothing that heavy was ever done, any set is a new top weight and the heaviest so far is returned.
 */
internal fun PastSets.toBeat(reps: Float?, weight: Float?, extraKg: Float?): SetToBeat? {
    val target = load(weight, extraKg)
    val others = sets.filter { it.reps != null && comparable(it.weight, weight) }
    val order = compareBy<LogEntryEntity>({ it.reps }, { load(it.weight, it.extraKg) }, { it.date })
    val best = others.filter { load(it.weight, it.extraKg) >= target - 0.005f }.maxWithOrNull(order)
    if (best != null) return SetToBeat(best, beaten = reps != null && reps > best.reps!!)
    val top = others.maxWithOrNull(compareBy({ load(it.weight, it.extraKg) }, { it.reps }, { it.date }))
    return top?.let { SetToBeat(it, beaten = reps != null && reps > 0, heaviest = true) }
}

internal fun SetToBeat.label(): String {
    val done = formatValue(set.reps, set.weight) + (set.extraKg?.let { " +${trimFloat(it)}" } ?: "")
    return when {
        heaviest && beaten -> "heaviest yet · was $done"
        beaten -> "new best · was $done"
        heaviest -> "heaviest $done · ${formatDate(set.date)}"
        else -> "best $done · ${formatDate(set.date)}"
    }
}

// ---- Old exercises ----------------------------------------------------------

private const val OLD_AFTER_MONTHS = 4L

/**
 * Splits a muscle's exercises (latest first) into the ones to show and the ones to fold into one
 * line: not done for four months. Never folds a new exercise, a single one (that saves nothing),
 * or everything there is.
 */
internal fun foldOld(exercises: List<ExerciseUi>, today: LocalDate): Pair<List<ExerciseUi>, List<ExerciseUi>> {
    val limit = today.minusMonths(OLD_AFTER_MONTHS)
    val (old, current) = exercises.partition { it.lastPerformed != null && it.lastPerformed < limit }
    return if (old.size < 2 || current.none { it.lastPerformed != null }) exercises to emptyList() else current to old
}
