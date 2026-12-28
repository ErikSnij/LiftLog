package com.example.gym.ui

import com.example.gym.data.Flag
import com.example.gym.data.LogEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TreeHintsTest {
    private val today = LocalDate.of(2026, 11, 28)

    private fun exercise(id: Long, last: LocalDate?) = ExerciseUi(
        id, "Exercise $id", last,
        listOf(SetRowUi(id, 8f, 50f, null, null, Flag.NONE, last, last != null, false)),
    )

    /** One muscle, trained this many days ago; its two exercises were last done on the last two days. */
    private fun due(vararg daysAgo: Int, hidden: HiddenDue = HiddenDue(), on: LocalDate = today): DueMuscle? {
        val days = daysAgo.map { today.minusDays(it.toLong()) }
        val exercises = days.sortedDescending().take(2).mapIndexed { i, d -> exercise(i + 1L, d) }
        val area = AreaUi(7, "Fly chest", days.max(), exercises)
        val tree = TreeUi(
            listOf(CategoryUi(1, "Upper", null, listOf(MuscleGroupUi(1, "Chest", null, listOf(area))))),
            trainingDays = mapOf(7L to days),
        )
        return dueMuscles(tree, on, hidden).singleOrNull()
    }

    @Test
    fun dueAfterMoreThanTwiceTheUsualGap() {
        assertNull(due(35, 28, 21, 14))
        val late = due(36, 29, 22, 15)!!
        assertEquals(listOf(15, 7), listOf(late.daysSince, late.usualGap))
        assertEquals("the exercise done last", "Exercise 1", late.exercise.name)
    }

    @Test
    fun neverDueWithoutARhythmOrOnceDropped() {
        assertNull("three days say little", due(29, 22, 15))
        assertNull("dropped", due(82, 75, 68, 61))
        assertEquals(60, due(81, 74, 67, 60)!!.daysSince)
    }

    @Test
    fun hiddenForTodayOnly() {
        val hidden = HiddenDue(onDay = mapOf(7L to today.toEpochDay()))
        assertNull(due(36, 29, 22, 15, hidden = hidden))
        assertEquals(16, due(36, 29, 22, 15, hidden = hidden, on = today.plusDays(1))!!.daysSince)
    }

    @Test
    fun hiddenUntilTrainedAgain() {
        val hidden = HiddenDue(untilTrained = mapOf(7L to today.minusDays(40).toEpochDay()))
        assertNull(due(61, 54, 47, 40, hidden = hidden))
        assertEquals("trained since", 20, due(61, 54, 47, 40, 20, hidden = hidden)!!.daysSince)
    }

    private fun set(reps: Float?, weight: Float?, daysAgo: Long, extra: Float? = null) =
        LogEntryEntity(setRowId = 1, reps = reps, weight = weight, extraKg = extra, date = today.minusDays(daysAgo))

    private fun hint(sets: List<LogEntryEntity>, reps: Float?, weight: Float?, extra: Float? = null, base: Boolean = false) =
        PastSets(sets, addOnFactor = 1f, bodyweightBase = base).toBeat(reps, weight, extra)?.label()

    @Test
    fun theBestSetAtThisWeightOrHeavier() {
        val sets = listOf(set(6f, 120f, 21), set(4f, 120f, 8), set(9f, 100f, 40), set(null, 140f, 3))
        assertEquals("best 6 × 120 · nov 07", hint(sets, 4f, 120f))
        assertEquals("equal is not better", "best 6 × 120 · nov 07", hint(sets, 6f, 120f))
        assertEquals("new best · was 6 × 120", hint(sets, 7f, 120f))
        assertEquals("a lighter weight is beaten by the heavier set", "best 6 × 120 · nov 07", hint(sets, 5f, 110f))
        assertEquals("best 9 × 100 · oct 19", hint(sets, 7f, 100f))
        assertEquals("heaviest yet · was 6 × 120", hint(sets, 1f, 125f))
        assertNull(hint(emptyList(), 5f, 100f))
    }

    @Test
    fun bodyWeightAndAddOnWeight() {
        val dips = listOf(set(14f, null, 5), set(5f, 30f, 9))
        assertEquals("best 14 × BW · nov 23", hint(dips, 12f, null, base = true))
        assertEquals("best 5 × 30 · nov 19", hint(dips, 4f, 20f, base = true))
        assertEquals("a load can't be compared with none", "best 14 × BW · nov 23", hint(dips, 12f, null))
        val machine = listOf(set(8f, 36f, 5, extra = 5f))
        assertEquals("best 8 × 36 +5 · nov 23", hint(machine, 8f, 36f, extra = 5f))
        assertEquals("heaviest yet · was 8 × 36 +5", hint(machine, 8f, 36f, extra = 7f))
    }

    @Test
    fun foldsWhatWasNotDoneForFourMonths() {
        val recent = exercise(1, today.minusDays(3))
        val edge = exercise(2, today.minusMonths(4))
        val old = exercise(3, today.minusMonths(4).minusDays(1))
        val older = exercise(4, today.minusYears(1))
        val new = exercise(5, null)
        assertEquals(listOf(recent, edge, new) to listOf(old, older), foldOld(listOf(recent, edge, old, older, new), today))
        assertEquals("one line for one line", listOf(recent, old) to emptyList<ExerciseUi>(), foldOld(listOf(recent, old), today))
        assertEquals("nothing else to show", listOf(old, older) to emptyList<ExerciseUi>(), foldOld(listOf(old, older), today))
    }
}
