package com.example.gym

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.example.gym.ui.HiddenDue
import com.example.gym.ui.TreeViewModel
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The due list on top of the tree, some weeks after the invented log ends: Chest and Lats are due. */
@RunWith(RobolectricTestRunner::class)
class DueTest {
    private val today = TestLog.today.plusDays(33)
    private val log = LiftLogRule(today = today)
    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(log).around(compose)

    @Before
    fun sampleLogOnly() = assumeFalse(TestLog.isPersonal)

    private fun settle() = repeat(10) {
        Thread.sleep(50)
        compose.waitForIdle()
    }

    private fun count(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    /** What a freshly started app has hidden. */
    private fun hiddenAfterRestart(): HiddenDue = TreeViewModel(log.app).hiddenDue

    private fun showDue() {
        compose.showTree()
        compose.await("DUE")
        settle()
    }

    @Test
    fun look() {
        showDue()
        compose.onRoot().captureRoboImage("src/test/screenshots/tree_due.png")
    }

    @Test
    fun swipingHidesItForTodayAndUndoBringsItBack() {
        showDue()
        compose.await("6 × 73").performTouchInput { swipeLeft() }
        compose.await("Not today")
        settle()
        assertEquals(0, count("6 × 73"))
        assertEquals("the other one stays", 1, count("6 × 77.5"))
        compose.onRoot().captureRoboImage("src/test/screenshots/tree_due_hidden.png")
        val hidden = hiddenAfterRestart()
        assertEquals(listOf(today.toEpochDay()), hidden.onDay.values.toList())
        assertEquals(emptyMap<Long, Long>(), hidden.untilTrained)

        compose.await("Undo").performClick()
        compose.await("6 × 73")
        settle()
        compose.await("6 × 73").assertIsDisplayed()
        assertEquals(HiddenDue(), hiddenAfterRestart())
    }

    @Test
    fun itCanStayAwayUntilTheMuscleIsTrained() {
        showDue()
        compose.await("6 × 73").performTouchInput { swipeRight() }
        compose.await("Until I train it").performClick()
        compose.await("Not until you train it")
        assertEquals(listOf(LAST_LATS.toEpochDay()), hiddenAfterRestart().untilTrained.values.toList())
        assertEquals(0, count("6 × 73"))
    }

    @Test
    fun aShortSwipeDoesNothing() {
        showDue()
        compose.await("6 × 73").performTouchInput { swipeRight(startX = left, endX = left + width * 0.2f, durationMillis = 600) }
        settle()
        assertEquals(1, count("6 × 73"))
        assertEquals(HiddenDue(), hiddenAfterRestart())
    }

    @Test
    fun loggingFromItCountsForTheExercise() {
        showDue()
        compose.await("6 × 73").performClick()
        compose.await("✓").performClick()
        settle()
        assertEquals("trained, so not due", 0, count("6 × 73"))
        val logged = runBlocking { log.db.dao().allLogEntries() }.filter { it.date == today }
        val rows = runBlocking { log.db.dao().setRowsOf(log.exerciseId("Pulldown", "Lats")) }.map { it.id }
        assertEquals(1, logged.size)
        assertEquals(true, logged.single().setRowId in rows)
    }

    private companion object {
        val LAST_LATS: java.time.LocalDate = java.time.LocalDate.of(2026, 11, 24)
    }
}
