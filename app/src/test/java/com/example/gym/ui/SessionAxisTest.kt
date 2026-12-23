package com.example.gym.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SessionAxisTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun recentSessionsStayApartAfterALongHistory() {
        val s = listOf("2025-11-05", "2026-11-24", "2026-12-20", "2026-12-23").map(::d)
        val axis = SessionAxis(s, s.last(), 252f, 38f)
        val x = s.map(axis::x)
        assertEquals(0f, x[0], 0.01f)
        assertEquals(38f, x[2] - x[1], 0.01f)
        assertEquals(38f, x[3] - x[2], 0.01f)
        assertEquals(252f, x[3], 0.01f)
    }

    @Test
    fun wellSpacedSessionsStayProportionalToTime() {
        val s = listOf("2026-01-01", "2026-01-31", "2026-04-01").map(::d) // 30 and 60 days
        val axis = SessionAxis(s, d("2026-04-01"), 270f, 38f)
        assertEquals(90f, axis.x(s[1]), 0.01f)
        assertEquals(45f, axis.x(d("2026-01-16")), 0.01f)
    }

    @Test
    fun theAxisStillRunsToToday() {
        val s = listOf("2026-06-27", "2026-07-01", "2026-09-18").map(::d)
        val axis = SessionAxis(s, d("2026-12-07"), 252f, 38f)
        assertEquals(252f, axis.x(d("2026-12-07")), 0.01f)
        assertTrue(axis.x(s.last()) < 200f)
    }

    @Test
    fun manySessionsNeverOverflowOrLeaveOrder() {
        val s = (0 until 60).map { d("2025-01-01").plusDays(it * 3L + if (it > 30) 300 else 0) }
        val axis = SessionAxis(s, s.last().plusDays(400), 252f, 38f)
        val x = s.map(axis::x)
        assertTrue(x.zipWithNext().all { (a, b) -> b > a })
        assertEquals(252f, axis.x(s.last().plusDays(400)), 0.01f)
    }

    @Test
    fun oneSessionTodayIsCentredAndSameDaySetsShareAPlace() {
        val t = d("2026-12-23")
        assertEquals(126f, SessionAxis(listOf(t), t, 252f, 38f).x(t), 0.01f)
        assertEquals(0f, SessionAxis(listOf(t, t), t.plusDays(5), 252f, 38f).x(t), 0.01f)
    }
}
