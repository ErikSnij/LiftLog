package com.example.gym.ui

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * How far either side of a week to look for sessions when judging how well an exercise's change
 * that week is evidenced, and how quickly more sessions earn more weight: with n sessions in that
 * span the weight is n / (n + [EVIDENCE_SOFTNESS]), so 1 session counts 0.25, 3 count 0.5, 6 count
 * 0.67 and 12 count 0.8. Never quite zero ([MIN_EVIDENCE]), so something still moves the line.
 */
internal const val EVIDENCE_WINDOW_WEEKS = 6
internal const val EVIDENCE_SOFTNESS = 3.0
internal const val MIN_EVIDENCE = 0.05

/** One logged set, with every level of the tree it sits under (for rolling progress up). */
data class ProgressEntry(
    val date: LocalDate,
    val reps: Float?,
    val weight: Float?,
    val extraKg: Float?,
    val exerciseId: Long,
    val areaId: Long,
    val muscleGroupId: Long,
    val categoryId: Long,
    /** The exercise's add-on weighting (see ExerciseEntity.addOnFactor); 1 = as logged. */
    val addOnFactor: Float = 1f,
    /** The exercise's weight is on top of body weight (see ExerciseEntity.bodyweightBase). */
    val bodyweightBase: Boolean = false,
)

/** The levels of the tree, top to bottom. */
enum class ProgressLevel { OVERALL, CATEGORY, MUSCLE_GROUP, AREA, EXERCISE }

/** A node of the tree the progress index is computed for. [id] is unused for OVERALL. */
data class ProgressNode(val level: ProgressLevel, val id: Long = 0) {
    companion object {
        val OVERALL = ProgressNode(ProgressLevel.OVERALL)
    }
}

/**
 * A node's progress over a window: [points] is a weekly index starting at 100 on [startWeek]
 * (a Monday), one point per week, and [changePct] is how far the last point is from the first,
 * e.g. 8f for +8%.
 */
data class Trend(val points: List<Float>, val changePct: Float, val startWeek: LocalDate = LocalDate.MIN)

data class ProgressTrends(
    val overall: Trend? = null,
    val categories: Map<Long, Trend> = emptyMap(),
    val muscleGroups: Map<Long, Trend> = emptyMap(),
    val areas: Map<Long, Trend> = emptyMap(),
    val exercises: Map<Long, Trend> = emptyMap(),
)

/**
 * The progress index for every node of the tree over its whole history, from which a trend for
 * any window can be cut (see [buildProgressHistory] for how it's computed).
 */
class ProgressHistory internal constructor(
    /** Monday of every week from the first logged week to today's week, oldest first. */
    val weeks: List<LocalDate>,
    /** Per node, per week: the index's log change that week, or null when nothing beneath it was active. */
    private val steps: Map<ProgressNode, Array<Double?>>,
    /** Per node: the latest date anything beneath it was logged. */
    val lastLogged: Map<ProgressNode, LocalDate>,
    /** Per exercise node: the indices (into [weeks]) of the weeks it was actually logged. */
    private val sessionWeeks: Map<ProgressNode, List<Int>> = emptyMap(),
) {
    /** True when nothing usable has been logged at all. */
    val isEmpty: Boolean get() = steps.isEmpty()

    /** Whether anything was ever logged beneath [node]. */
    fun hasData(node: ProgressNode): Boolean = node in steps

    /** All nodes of [level] that have data. */
    fun nodes(level: ProgressLevel): List<ProgressNode> = steps.keys.filter { it.level == level }

    /**
     * [node]'s trend over the last [windowWeeks] weeks (the whole history when null), rebased to
     * 100 at the window's first week. Null when nothing beneath it was active in the window.
     */
    fun trend(node: ProgressNode, windowWeeks: Int?): Trend? {
        val s = steps[node] ?: return null
        val start = if (windowWeeks == null) 0 else maxOf(0, weeks.size - windowWeeks)
        if ((start + 1 until weeks.size).none { s[it] != null }) return null
        var level = 0.0
        val points = ArrayList<Float>(weeks.size - start)
        points += 100f
        for (i in start + 1 until weeks.size) {
            s[i]?.let { level += it }
            points += (100.0 * exp(level)).toFloat()
        }
        return Trend(points, points.last() - 100f, weeks[start])
    }

    companion object {
        /** A history with nothing in it (as opposed to one still loading). */
        val EMPTY = ProgressHistory(emptyList(), emptyMap(), emptyMap())
    }

    /**
     * For an exercise: the points of its [trend] over the same window that are real sessions
     * (as indices into Trend.points); every other point is filled in between sessions.
     */
    fun sessionPoints(node: ProgressNode, windowWeeks: Int?): List<Int> {
        val start = if (windowWeeks == null) 0 else maxOf(0, weeks.size - windowWeeks)
        return sessionWeeks[node].orEmpty().filter { it >= start }.map { it - start }
    }

    /** Category / muscle group / area / exercise trends for the tree. */
    fun headerTrends(windowWeeks: Int): ProgressTrends {
        fun byId(level: ProgressLevel) =
            nodes(level).mapNotNull { n -> trend(n, windowWeeks)?.let { n.id to it } }.toMap()
        return ProgressTrends(
            overall = trend(ProgressNode.OVERALL, windowWeeks),
            categories = byId(ProgressLevel.CATEGORY),
            muscleGroups = byId(ProgressLevel.MUSCLE_GROUP),
            areas = byId(ProgressLevel.AREA),
            exercises = byId(ProgressLevel.EXERCISE),
        )
    }
}

/**
 * Overall-progress index for every level of the tree, built like a stock index:
 *
 * 1. Each exercise's strength in a week is its best e1RM (see [epley]) that week (pin/bar or body
 *    weight, plus any add-on times the exercise's add-on weighting), across all its set rows.
 * 2. Week to week, an exercise contributes its own change (as a log-ratio), so exercises at
 *    very different loads (a 9kg raise, a 120kg squat) count equally.
 * 3. A parent's weekly change is the average of its children's, each weighted by how well
 *    evidenced it is that week (see [EVIDENCE_WINDOW_WEEKS]): exercises → area → muscle group →
 *    category → overall. Siblings with equally steady training count equally; a child with only
 *    a session or two around that week counts for much less than one trained every week, so a
 *    lone fluke can't swing the section.
 * 4. The weekly changes are chained into an index. Only exercises active in both weeks of a step
 *    count towards it, so adding, dropping or swapping an exercise never makes the line jump.
 *
 * Between two sessions of an exercise up to [maxGapWeeks] apart, its strength is taken to change
 * evenly week by week (log-linear), so a gap of a few months still counts the progress made across
 * it, and a window that starts mid-gap starts on that slope rather than flat. After its last
 * session an exercise holds flat; after [staleWeeks] without a log it drops out of the averages, so
 * an abandoned exercise doesn't drag its section towards 0%. A gap longer than [maxGapWeeks] (a
 * long layoff, a swapped machine) isn't bridged: the exercise re-enters without a step.
 *
 * With [peakWeeks] above 1, an exercise's strength in a logged week is the best of that week and the
 * [peakWeeks] - 1 before it, so a single light session (a deload, a bad day) doesn't register as a
 * drop until the heavier ones age out; gains still show straight away. 1 uses each week as logged.
 *
 * Returns null when nothing usable has been logged.
 */
fun buildProgressHistory(
    entries: List<ProgressEntry>,
    bodyWeights: List<Pair<LocalDate, Float>>,
    today: LocalDate,
    staleWeeks: Int = 8,
    maxGapWeeks: Int = 26,
    peakWeeks: Int = 1,
): ProgressHistory? {
    val sortedBw = bodyWeights.sortedBy { it.first }
    fun load(e: ProgressEntry): Float? {
        // Same rule as the History chart: body weight is the latest on or before the set.
        val bodyWeight = sortedBw.lastOrNull { !it.first.isAfter(e.date) }?.second
        return analysisLoad(e.weight, bodyWeight, e.extraKg, e.addOnFactor, e.bodyweightBase)
    }

    // Best e1RM per exercise per week.
    val weekly = HashMap<Long, HashMap<LocalDate, Float>>()
    for (e in entries) {
        val w = load(e) ?: continue
        if (w <= 0f) continue
        val e1rm = epley(e.reps, w) ?: continue
        if (e1rm <= 0f) continue
        val byWeek = weekly.getOrPut(e.exerciseId) { HashMap() }
        val wk = weekStart(e.date)
        if (e1rm > (byWeek[wk] ?: 0f)) byWeek[wk] = e1rm
    }
    if (weekly.isEmpty()) return null

    val first = weekly.values.minOf { it.keys.min() }
    val last = maxOf(weekStart(today), weekly.values.maxOf { it.keys.max() })
    val weekCount = (ChronoUnit.WEEKS.between(first, last) + 1).toInt()
    val weeks = List(weekCount) { first.plusWeeks(it.toLong()) }
    fun indexOf(d: LocalDate) = ChronoUnit.WEEKS.between(first, d).toInt()

    // Per exercise: its log-strength for each week it's active (logged, between two sessions, or
    // within [staleWeeks] after one), then the week-to-week steps of that.
    val exerciseSteps = HashMap<Long, Array<Double?>>()
    val exerciseWeights = HashMap<Long, DoubleArray>()
    val sessionWeeks = HashMap<ProgressNode, List<Int>>()
    for ((exId, byWeek) in weekly) {
        val raw = byWeek.entries.map { indexOf(it.key) to it.value }.sortedBy { it.first }
        val logged = raw.map { (i, v) ->
            val best = if (peakWeeks > 1) raw.filter { it.first in (i - peakWeeks + 1)..i }.maxOf { it.second } else v
            i to ln(best.toDouble())
        }
        sessionWeeks[ProgressNode(ProgressLevel.EXERCISE, exId)] = logged.map { it.first }
        val level = arrayOfNulls<Double>(weekCount)
        for ((k, session) in logged.withIndex()) {
            val (i, v) = session
            level[i] = v
            val next = logged.getOrNull(k + 1)
            if (next != null && next.first - i <= maxGapWeeks) {
                // Bridge the gap: even change per week up to the next session.
                val (j, w) = next
                for (t in i + 1 until j) level[t] = v + (w - v) * (t - i) / (j - i)
            } else {
                // Last session, or a gap too long to bridge: hold flat until it goes stale.
                val until = minOf(i + staleWeeks, (next?.first ?: weekCount) - 1)
                for (t in i + 1..until) level[t] = v
            }
        }
        // Evidence behind each week's change: the real sessions within a few weeks either side.
        val loggedWeeks = logged.map { it.first }
        exerciseWeights[exId] = DoubleArray(weekCount) { t ->
            val n = loggedWeeks.count { abs(it - t) <= EVIDENCE_WINDOW_WEEKS }
            maxOf(MIN_EVIDENCE, n / (n + EVIDENCE_SOFTNESS))
        }
        exerciseSteps[exId] = Array(weekCount) { t ->
            val cur = level[t]
            val prev = if (t > 0) level[t - 1] else null
            if (cur != null && prev != null) cur - prev else null
        }
    }

    // Tree shape, taken from the entries themselves (only nodes that have data), and the latest
    // date anything was logged beneath each node.
    val exToArea = HashMap<Long, Long>()
    val areaToGroup = HashMap<Long, Long>()
    val groupToCategory = HashMap<Long, Long>()
    val lastLogged = HashMap<ProgressNode, LocalDate>()
    fun bump(node: ProgressNode, d: LocalDate) {
        val cur = lastLogged[node]
        if (cur == null || d.isAfter(cur)) lastLogged[node] = d
    }
    for (e in entries) {
        if (e.exerciseId !in weekly) continue
        exToArea[e.exerciseId] = e.areaId
        areaToGroup[e.areaId] = e.muscleGroupId
        groupToCategory[e.muscleGroupId] = e.categoryId
        bump(ProgressNode(ProgressLevel.EXERCISE, e.exerciseId), e.date)
        bump(ProgressNode(ProgressLevel.AREA, e.areaId), e.date)
        bump(ProgressNode(ProgressLevel.MUSCLE_GROUP, e.muscleGroupId), e.date)
        bump(ProgressNode(ProgressLevel.CATEGORY, e.categoryId), e.date)
        bump(ProgressNode.OVERALL, e.date)
    }

    /** A node's weekly changes with the evidence behind each (0 where it has no change). */
    class Series(val steps: Array<Double?>, val weights: DoubleArray)

    // A parent's change is its children's weighted by evidence; its own evidence is their mean, so
    // a section made of thin children is itself thinly evidenced one level up.
    fun combine(children: Collection<Series>): Series {
        val steps = arrayOfNulls<Double>(weekCount)
        val weights = DoubleArray(weekCount)
        for (i in 0 until weekCount) {
            var sum = 0.0
            var total = 0.0
            var n = 0
            for (c in children) c.steps[i]?.let { sum += it * c.weights[i]; total += c.weights[i]; n++ }
            if (n > 0) {
                steps[i] = sum / total
                weights[i] = total / n
            }
        }
        return Series(steps, weights)
    }

    fun rollUp(children: Map<Long, Series>, parentOf: Map<Long, Long>): Map<Long, Series> =
        children.entries.groupBy({ parentOf.getValue(it.key) }, { it.value }).mapValues { combine(it.value) }

    val exerciseSeries = exerciseSteps.mapValues { (id, s) -> Series(s, exerciseWeights.getValue(id)) }
    val areaSeries = rollUp(exerciseSeries, exToArea)
    val groupSeries = rollUp(areaSeries, areaToGroup)
    val categorySeries = rollUp(groupSeries, groupToCategory)

    val all = HashMap<ProgressNode, Array<Double?>>()
    exerciseSteps.forEach { (id, s) -> all[ProgressNode(ProgressLevel.EXERCISE, id)] = s }
    areaSeries.forEach { (id, s) -> all[ProgressNode(ProgressLevel.AREA, id)] = s.steps }
    groupSeries.forEach { (id, s) -> all[ProgressNode(ProgressLevel.MUSCLE_GROUP, id)] = s.steps }
    categorySeries.forEach { (id, s) -> all[ProgressNode(ProgressLevel.CATEGORY, id)] = s.steps }
    all[ProgressNode.OVERALL] = combine(categorySeries.values).steps

    return ProgressHistory(weeks, all, lastLogged, sessionWeeks)
}

/** Header trends over the last [windowWeeks] weeks; see [buildProgressHistory]. */
fun computeProgressTrends(
    entries: List<ProgressEntry>,
    bodyWeights: List<Pair<LocalDate, Float>>,
    today: LocalDate,
    windowWeeks: Int = 26,
    staleWeeks: Int = 8,
    maxGapWeeks: Int = 26,
    peakWeeks: Int = 1,
): ProgressTrends =
    buildProgressHistory(entries, bodyWeights, today, staleWeeks, maxGapWeeks, peakWeeks)
        ?.headerTrends(windowWeeks) ?: ProgressTrends()

internal fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
