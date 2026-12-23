package com.example.gym.ui

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The History chart's date axis: maps dates from the first session to [end] onto 0..[width].
 *
 * Proportional to time, except that two consecutive session days are never drawn closer than
 * [minGap]: after a year of history, sessions a few days apart would otherwise land on top of each
 * other. The room comes out of the longer gaps, and dates in between (calendar ticks) follow the
 * same mapping, so everything stays in order and every label sits at its true date. With many
 * sessions the minimum shrinks, so it never takes more than [MAX_SPREAD] of the width.
 */
internal class SessionAxis(sessions: List<LocalDate>, end: LocalDate, private val width: Float, minGap: Float) {
    private val dates: List<LocalDate> =
        (sessions.distinct().sorted().let { if (end.isAfter(it.last())) it + end else it })
    private val xs = FloatArray(dates.size)

    init {
        val days = FloatArray(dates.size - 1) { ChronoUnit.DAYS.between(dates[it], dates[it + 1]).toFloat() }
        // Only gaps between sessions get the minimum, not the stretch from the last one to [end].
        val sessionGaps = sessions.distinct().size - 1
        val gap = if (sessionGaps > 0) minOf(minGap, MAX_SPREAD * width / sessionGaps) else 0f
        val widened = BooleanArray(days.size)
        var perDay: Float
        while (true) {
            val rest = days.indices.filter { !widened[it] }.sumOf { days[it].toDouble() }.toFloat()
            perDay = if (rest > 0f) (width - gap * widened.count { it }) / rest else 0f
            // Widening one gap shrinks the scale for the others, which may push more under the minimum.
            val short = (0 until sessionGaps).filter { !widened[it] && days[it] * perDay < gap }
            if (short.isEmpty()) break
            short.forEach { widened[it] = true }
        }
        for (i in days.indices) xs[i + 1] = xs[i] + if (widened[i]) gap else days[i] * perDay
    }

    fun x(date: LocalDate): Float {
        if (dates.size == 1) return width / 2
        val i = dates.indexOfLast { !it.isAfter(date) }.coerceIn(0, dates.size - 2)
        val span = ChronoUnit.DAYS.between(dates[i], dates[i + 1]).toFloat()
        return xs[i] + (xs[i + 1] - xs[i]) * ChronoUnit.DAYS.between(dates[i], date) / span
    }

    private companion object {
        const val MAX_SPREAD = 0.6f
    }
}
