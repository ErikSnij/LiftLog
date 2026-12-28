package com.example.gym.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneRepMaxTest {
    @Test
    fun aSingleIsItsOwnMax() {
        assertEquals(115f, epley(1f, 115f)!!, 0.001f)
    }

    @Test
    fun fromTwoRepsOnItIsEpley() {
        assertEquals(110f * (1 + 2 / 30f), epley(2f, 110f)!!, 0.001f)
        assertEquals(120f, epley(6f, 100f)!!, 0.001f)
    }

    /** "Reps @ Max" of a set done at the max is the number of reps it was. */
    @Test
    fun repsAtItsOwnWeightAreTheRepsDone() {
        for (reps in listOf(0.5f, 1f, 1.5f, 2f, 3f, 7.5f, 15f)) {
            assertEquals(reps, repsAtWeight(epley(reps, 140f)!!, 140f)!!, 0.001f)
        }
    }

    @Test
    fun moreRepsAlwaysCountForMore() {
        val estimates = (0..80).map { epley(it / 4f, 100f)!! }
        assertTrue(estimates.zipWithNext().all { (a, b) -> b > a })
    }
}
