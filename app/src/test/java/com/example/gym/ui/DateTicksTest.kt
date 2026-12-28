package com.example.gym.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class DateTicksTest {
    private fun labels(first: String, last: String) =
        dateTicks(LocalDate.parse(first), LocalDate.parse(last)).map { it.label }

    /** The last label used to be "nov", so sets from December read as November ones. */
    @Test
    fun theNewestMonthIsLabelled() {
        assertEquals(listOf("apr", "jun", "aug", "oct", "dec"), labels("2026-03-12", "2026-12-28"))
    }

    @Test
    fun theLastLabelIsNeverFarFromTheEnd() {
        val last = LocalDate.of(2026, 12, 28)
        for (days in 14L..1500L) {
            for (end in listOf(last, last.minusDays(40), last.minusDays(75))) {
                val ticks = dateTicks(end.minusDays(days), end).ifEmpty { continue }
                val tick = ticks.last().date
                assertTrue(
                    "$days days to $end ends with $tick",
                    YearMonth.from(tick) == YearMonth.from(end) || ChronoUnit.DAYS.between(tick, end) < 7,
                )
                assertTrue(ticks.size in 2..6 && ticks.first().date >= end.minusDays(days))
            }
        }
    }

    @Test
    fun theYearShowsWhereItChanges() {
        assertEquals(listOf("sep '25", "dec", "mar '26", "jun", "sep", "dec"), labels("2025-08-20", "2026-12-28"))
        assertEquals(listOf("nov '25", "dec", "jan '26", "feb"), labels("2025-10-20", "2026-02-10"))
        assertEquals(listOf("dec '23", "dec '24", "dec '25", "dec '26"), labels("2023-03-01", "2026-12-28"))
    }
}
