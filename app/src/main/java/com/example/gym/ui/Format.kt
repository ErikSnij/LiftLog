package com.example.gym.ui

import com.example.gym.currentDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Drops a trailing ".0" so 120.0 → "120" but keeps 117.5 → "117.5". */
internal fun trimFloat(value: Float): String =
    if (value % 1f == 0f) value.toInt().toString() else value.toString()

/**
 * "reps × weight" with the seed's null conventions: null weight → BW, null reps → ?. A bodyweight
 * set shows the body weight it was done at ("6 × 82 BW") when [bodyWeight] is known.
 */
internal fun formatValue(
    reps: Float?,
    weight: Float?,
    bodyWeight: Float? = null,
    bodyweightBase: Boolean = false,
): String {
    if (reps == null && weight == null && !(bodyweightBase && bodyWeight != null)) return "—"
    val r = reps?.let(::trimFloat) ?: "?"
    val w = when {
        // Weight on top of body weight: "91+30", or "91 BW" for none.
        bodyweightBase && bodyWeight != null ->
            if (weight != null) "${round1(bodyWeight)}+${trimFloat(weight)}" else "${round1(bodyWeight)} BW"
        weight != null -> trimFloat(weight)
        bodyWeight != null -> "${round1(bodyWeight)} BW"
        else -> "BW"
    }
    return "$r × $w"
}

/** Three-letter month + day, dropping the year when it's the current year. */
internal fun formatDate(date: LocalDate?): String {
    if (date == null) return "—"
    val mon = date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase()
    return if (date.year == currentDate().year)
        "%s %02d".format(mon, date.dayOfMonth)
    else "%s %02d %d".format(mon, date.dayOfMonth, date.year)
}

/** Just the lowercase 3-letter month + day, e.g. "jun 05" (never includes the year). */
internal fun formatMonthDay(date: LocalDate): String {
    val mon = date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase()
    return "%s %02d".format(mon, date.dayOfMonth)
}

/** A labelled position on the History chart's date axis. */
internal data class DateTick(val date: LocalDate, val label: String)

/** Candidate tick spacings, finest first, as (days, months) — exactly one of the two is non-zero. */
private val DATE_TICK_STEPS = listOf(7 to 0, 14 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 6, 0 to 12, 0 to 24)

/**
 * Evenly spaced, calendar-aligned ticks for a date axis running [first]..[last]: Mondays for short
 * ranges, otherwise the 1st of every 1/2/3/6/12/24 months (aligned to the calendar, so a 3-month
 * step is always Jan/Apr/Jul/Oct). Uses the finest spacing that fits in [maxTicks] labels, so
 * the gaps between sessions can be read off the axis. Empty when the range is too short for two
 * ticks (or too long for any spacing), in which case the caller labels the data points instead.
 */
internal fun dateTicks(first: LocalDate, last: LocalDate, maxTicks: Int = 6): List<DateTick> {
    if (!last.isAfter(first)) return emptyList()
    for ((days, months) in DATE_TICK_STEPS) {
        val dates = tickDates(first, last, days, months)
        if (dates.size > maxTicks) continue // too crowded — try a coarser spacing
        if (dates.size < 2) return emptyList()
        // Months drop the day number; the year shows on January and where the axis crosses a year.
        val crossesYear = first.year != last.year
        return dates.mapIndexed { i, d ->
            val label = if (months == 0) formatMonthDay(d)
            else monthLabel(d, showYear = d.month == Month.JANUARY || (i == 0 && crossesYear))
            DateTick(d, label)
        }
    }
    return emptyList()
}

private fun tickDates(first: LocalDate, last: LocalDate, days: Int, months: Int): List<LocalDate> {
    val out = mutableListOf<LocalDate>()
    if (days > 0) {
        var d = first.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        while (!d.isAfter(last)) { out += d; d = d.plusDays(days.toLong()) }
    } else {
        var d = first.withDayOfMonth(1)
        if (d.isBefore(first)) d = d.plusMonths(1)
        // Align to the calendar: month index 0 is January of year 0, so step 3 lands on Jan/Apr/...
        while ((d.year * 12 + d.monthValue - 1) % months != 0) d = d.plusMonths(1)
        while (!d.isAfter(last)) { out += d; d = d.plusMonths(months.toLong()) }
    }
    return out
}

private fun monthLabel(date: LocalDate, showYear: Boolean): String {
    val mon = date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase()
    return if (showYear) "%s '%02d".format(mon, date.year % 100) else mon
}

/** The year to show beside a date when it predates the current year (signals "old"), else null. */
internal fun olderYear(date: LocalDate?): Int? =
    if (date != null && date.year < currentDate().year) date.year else null

/**
 * Estimated 1RM. From two reps on it is Epley: weight × (1 + reps / 30). A single is its own 1RM,
 * though Epley would add 3% to it; between one and two reps (and below one) the estimate runs on
 * evenly, so more reps always count for more. Needs both values present.
 */
internal fun epley(reps: Float?, weight: Float?): Float? = if (reps != null && weight != null) {
    weight * when {
        reps >= 2f -> 1f + reps / 30f
        reps >= 1f -> 1f + (reps - 1f) / 15f
        else -> 1f + (reps - 1f) / 30f
    }
} else null

/**
 * The load actually lifted: [weight] (pin/bar) plus any hand-added [extraKg]. An entry with only
 * an add-on counts as that load alone; null when neither is known.
 */
internal fun totalWeight(weight: Float?, extraKg: Float?): Float? =
    if (weight != null) weight + (extraKg ?: 0f) else extraKg

/**
 * The load for analysis: like [totalWeight], but the add-on counts [addOnFactor] times its kilos
 * (an exercise's add-on weighting; 1 = as logged).
 */
internal fun effectiveWeight(weight: Float?, extraKg: Float?, addOnFactor: Float): Float? =
    totalWeight(weight, extraKg?.let { it * addOnFactor })

/**
 * The whole load of a set for analysis. Normally the logged [weight] (or [bodyWeight] when none was
 * logged: a bodyweight set); for an exercise whose weight is on top of body weight
 * ([bodyweightBase]) it is body weight plus the logged weight (none = body weight alone). Any
 * add-on counts as [effectiveWeight] says. Null when no load can be worked out.
 */
internal fun analysisLoad(
    weight: Float?,
    bodyWeight: Float?,
    extraKg: Float?,
    addOnFactor: Float,
    bodyweightBase: Boolean = false,
): Float? {
    val base = if (bodyweightBase) {
        if (bodyWeight != null) bodyWeight + (weight ?: 0f) else weight
    } else weight ?: bodyWeight
    return effectiveWeight(base, extraKg, addOnFactor)
}

/** Round to 1 decimal place and trim a trailing ".0" (avoids float-artifact labels). */
internal fun round1(value: Float): String = trimFloat(Math.round(value * 10f) / 10f)

/**
 * The inverse of [epley]: how many reps would this e1RM be at [targetWeight]? Anchoring to the
 * heaviest weight ever lifted turns performance at any weight into a single comparable rep count,
 * so progress reads as a trend even as the working weight changes.
 *
 * A set at the target itself comes out as the reps that were done. 1 therefore means "exactly good
 * for one rep at your max", less means it falls short of that (0 and below: by about 3% per rep).
 * It runs on evenly below 1 so that it always follows actual strength; the chart handles negative
 * values on its own axis.
 */
internal fun repsAtWeight(e1RM: Float, targetWeight: Float): Float? {
    if (targetWeight <= 0f) return null
    val above = e1RM / targetWeight - 1f
    return when {
        above >= 2f / 30f -> 30f * above
        above >= 0f -> 1f + 15f * above
        else -> 1f + 30f * above
    }
}
