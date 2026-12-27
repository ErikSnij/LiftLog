package com.example.gym

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.example.gym.data.LogEntryEntity
import com.example.gym.data.SyncQueueEntity
import com.example.gym.ui.epley
import com.example.gym.ui.trimFloat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs

/** The audit's findings, one failing test each. A fix moves its test next to the code it covers. */
@RunWith(RobolectricTestRunner::class)
class AuditTest {
    private val log = LiftLogRule()
    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(log).around(compose)

    private val dao get() = log.db.dao()

    @Before
    fun sampleLogOnly() = assumeFalse(TestLog.isPersonal)

    private fun entries(exercise: String, area: String) = runBlocking {
        dao.setRowsOf(log.exerciseId(exercise, area)).flatMap { dao.getEntriesFor(it.id) }
    }

    /** Lets a write to the database finish and reach the screen. */
    private fun settle() = repeat(10) {
        Thread.sleep(50)
        compose.waitForIdle()
    }

    private fun confirmAndReadToday(exercise: String, area: String): LogEntryEntity {
        compose.onNodeWithText("✓").performClick()
        settle()
        return entries(exercise, area).single { it.date == TestLog.today }
    }

    /** The texts on the open editor's middle line, i.e. what its wheels are set to. */
    private fun wheels(): List<String> {
        compose.waitForIdle()
        val line = compose.onAllNodesWithText("×").onFirst().fetchSemanticsNode().boundsInRoot.center.y
        return compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { abs(it.boundsInRoot.center.y - line) < 6 }
            .sortedBy { it.boundsInRoot.left }
            .map { it.config[SemanticsProperties.Text].joinToString("") }
    }

    private fun startTypingBenchWeight() {
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        compose.await("6 × 77.5").performClick()
        compose.await("77.5").performClick()
        compose.waitForIdle()
    }

    @Test
    fun finding1_typedWeightReplacesTheOldOne() {
        startTypingBenchWeight()
        compose.onNode(hasSetTextAction()).performTextInput("80")
        assertEquals(80f, confirmAndReadToday("Bench press", "Chest").weight)
    }

    @Test
    fun finding1_emptiedWeightIsNotLoggedAsBodyWeight() {
        startTypingBenchWeight()
        compose.onNode(hasSetTextAction()).performTextClearance()
        assertNotNull(confirmAndReadToday("Bench press", "Chest").weight)
    }

    @Test
    fun finding2_wheelShowsTheWeightThatWillBeLogged() {
        runBlocking { dao.updateLogEntry(entries("Pulldown", "Lats").maxBy { it.date }.copy(weight = 70f)) }
        compose.showTree()
        compose.openMuscle("Back", "Lats")
        compose.await("6 × 70").performClick()
        val shown = wheels()
        val logged = trimFloat(confirmAndReadToday("Pulldown", "Lats").weight!!)
        assertTrue("wheels show $shown, logged $logged", logged in shown)
    }

    @Test
    fun finding4_historyEditorShowsTheEntryTappedLast() {
        compose.showHistory(log.exerciseId("Pulldown", "Lats"))
        compose.await("9 × 59").performClick()
        compose.await("6 × 73").performClick()
        assertEquals(listOf("6", "×", "73"), wheels().take(3))
    }

    @Test
    fun finding5_addInHistoryKeepsTheOtherRepSchemesRow() {
        val id = log.exerciseId("Bench press", "Chest")
        compose.showHistory(id)
        compose.await("HISTORY (12)")
        compose.onNodeWithText("+ Add").performClick()
        compose.await("Save").performClick()
        compose.await("HISTORY (13)")
        val latest = runBlocking { dao.setRowsOf(id).map { row -> dao.getEntriesFor(row.id).maxBy { it.date } } }
        assertEquals(listOf(1f to 95f, 6f to 77.5f), latest.map { it.reps to it.weight })
    }

    @Test
    fun finding5_addInHistoryDoesNotDuplicateToday() {
        val id = log.exerciseId("Cable fly", "Chest")
        runBlocking {
            val row = dao.setRowsOf(id).single().id
            dao.insertLogEntry(LogEntryEntity(setRowId = row, reps = 9f, weight = 25f, date = TestLog.today))
        }
        compose.showHistory(id)
        compose.await("HISTORY", substring = true)
        compose.onNodeWithText("+ Add").performClick()
        compose.await("Save").performClick()
        settle()
        assertEquals(1, entries("Cable fly", "Chest").count { it.date == TestLog.today })
    }

    @Test
    fun finding8_aSingleIsItsOwnMax() = assertEquals(95f, epley(1f, 95f)!!, 0.01f)

    @Test
    fun finding9_deletedGroupCanBeRestoredAfterTheNextLog() {
        val before = runBlocking { dao.allLogEntries().size }
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        compose.await("Back").performTouchInput { longClick() }
        compose.await("Delete muscle group").performClick()
        settle()
        compose.await("6 × 77.5").performClick()
        compose.await("✓").performClick()
        settle()
        compose.await("Undo").performClick()
        settle()
        assertEquals(before, runBlocking { dao.allLogEntries().size })
    }

    @Test
    fun finding10_aSentDayIsSentAgainAfterAChange() = runBlocking {
        dao.enqueueDateForSync(SyncQueueEntity(date = TestLog.today))
        dao.markSynced(TestLog.today)
        dao.enqueueDateForSync(SyncQueueEntity(date = TestLog.today))
        assertTrue(dao.pendingSyncs().any { it.date == TestLog.today })
    }
}
