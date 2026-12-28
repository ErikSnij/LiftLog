package com.example.gym

import androidx.compose.ui.semantics.SemanticsActions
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
import androidx.compose.ui.text.TextLayoutResult
import com.example.gym.data.BodyWeightEntity
import com.example.gym.data.ExerciseEntity
import com.example.gym.data.LogEntryEntity
import com.example.gym.data.SetRowEntity
import com.example.gym.ui.trimFloat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs

/** Logging, correcting and deleting sets: what is on screen is what ends up in the database. */
@RunWith(RobolectricTestRunner::class)
class LoggingTest {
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
    fun typedWeightReplacesTheOldOne() {
        startTypingBenchWeight()
        compose.onNode(hasSetTextAction()).performTextInput("80")
        assertEquals(80f, confirmAndReadToday("Bench press", "Chest").weight)
    }

    @Test
    fun emptiedWeightIsNotLoggedAsBodyWeight() {
        startTypingBenchWeight()
        compose.onNode(hasSetTextAction()).performTextClearance()
        assertNotNull(confirmAndReadToday("Bench press", "Chest").weight)
    }

    @Test
    fun wheelShowsTheWeightThatWillBeLogged() {
        runBlocking { dao.updateLogEntry(entries("Pulldown", "Lats").maxBy { it.date }.copy(weight = 70f)) }
        compose.showTree()
        compose.openMuscle("Back", "Lats")
        compose.await("6 × 70").performClick()
        val shown = wheels()
        val logged = trimFloat(confirmAndReadToday("Pulldown", "Lats").weight!!)
        assertTrue("wheels show $shown, logged $logged", logged in shown)
    }

    @Test
    fun historyEditorShowsTheEntryTappedLast() {
        compose.showHistory(log.exerciseId("Pulldown", "Lats"))
        compose.await("9 × 59").performClick()
        compose.await("6 × 73").performClick()
        assertEquals(listOf("6", "×", "73"), wheels().take(3))
    }

    @Test
    fun addInHistoryKeepsTheOtherRepSchemesRow() {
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
    fun addInHistoryDoesNotDuplicateToday() {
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
    fun emptiedWeightShowsTheOneThatWillBeLogged() {
        startTypingBenchWeight()
        compose.onNode(hasSetTextAction()).performTextInput("8")
        compose.onNode(hasSetTextAction()).performTextClearance()
        val shown = wheels()
        assertEquals(77.5f, confirmAndReadToday("Bench press", "Chest").weight)
        assertTrue("shows $shown", "77.5" in shown)
    }

    @Test
    fun aBodyWeightSetCanStillBeChosenOnTheWheel() {
        runBlocking { dao.updateLogEntry(entries("Bench press", "Chest").first { it.weight == 77.5f }.copy(weight = 0f, date = TestLog.today.minusDays(1))) }
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        compose.await("6 × 0").performClick()
        compose.onAllNodesWithText("BW")[1].performClick() // after the top bar's own BW button
        settle()
        assertNull(confirmAndReadToday("Bench press", "Chest").weight)
    }

    @Test
    fun addInHistoryCanTargetAnotherRow() {
        val id = log.exerciseId("Bench press", "Chest")
        compose.showHistory(id)
        compose.await("HISTORY (12)")
        compose.onNodeWithText("+ Add").performClick()
        compose.waitForIdle()
        // The rows' latest sets are offered above the wheels; the list has the same text below.
        compose.await("1 × 95").performClick()
        assertEquals(listOf("1", "×", "95"), wheels().take(3))
        compose.await("Save").performClick()
        compose.await("HISTORY (13)")
        val today = entries("Bench press", "Chest").single { it.date == TestLog.today }
        assertEquals(runBlocking { dao.setRowsOf(id).first().id }, today.setRowId)
    }

    @Test
    fun movingAnEntryOntoATakenDayIsRefused() {
        val before = entries("Pulldown", "Lats")
        val (latest, previous) = before.sortedByDescending { it.date }
        runBlocking { dao.updateLogEntry(previous.copy(date = latest.date.minusDays(1))) }
        compose.showHistory(log.exerciseId("Pulldown", "Lats"))
        compose.await("6 × 73").performClick()
        compose.await("−1d").performClick()
        compose.await("Save").performClick()
        settle()
        assertEquals(before.size, entries("Pulldown", "Lats").distinctBy { it.date }.size)
        compose.onNodeWithText("Save").assertExists() // the edit isn't lost either
    }

    @Test
    fun deletingAsksFirstAndSaysHowMuchGoes() {
        val before = runBlocking { dao.allLogEntries().size }
        compose.showTree()
        compose.await("Back").performTouchInput { longClick() }
        compose.await("Delete muscle group").performClick()
        settle()
        assertEquals(before, runBlocking { dao.allLogEntries().size })
        compose.await("13 logged sets", substring = true).assertExists()
        compose.await("Cancel").performClick()
        settle()
        assertEquals(before, runBlocking { dao.allLogEntries().size })

        compose.await("Back").performTouchInput { longClick() }
        compose.await("Delete muscle group").performClick()
        compose.await("Delete").performClick()
        settle()
        assertEquals(before - 13, runBlocking { dao.allLogEntries().size })
        compose.await("Undo").performClick()
        settle()
        assertEquals(before, runBlocking { dao.allLogEntries().size })
    }

    @Test
    fun aGroupWithOneMuscleOpensInOneTap() {
        compose.showTree()
        compose.await("Arms").performClick()
        compose.await("Preacher machine").assertExists()
    }

    @Test
    fun longNamesAreReadable() {
        val long = "Cable overhead extension"
        runBlocking { dao.renameExercise(log.exerciseId("Cable fly", "Chest"), long) }
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        val layouts = mutableListOf<TextLayoutResult>()
        compose.await(long).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        assertFalse(layouts.single().hasVisualOverflow)
    }

    @Test
    fun theEditorSaysWhatToBeat() {
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        compose.await("6 × 77.5").performClick()
        compose.await("best 6 × 77.5 · nov 23")
        compose.await("6").performClick() // type the reps
        compose.onNode(hasSetTextAction()).performTextInput("7")
        compose.await("new best · was 6 × 77.5")
    }

    /** Correcting today's set: that set itself is not the one to beat. */
    @Test
    fun todaysOwnSetIsNotTheOneToBeat() {
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        compose.await("9 × 25").performClick()
        compose.await("9").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("11")
        compose.onNodeWithText("✓").performClick()
        compose.await("11 × 25").performClick()
        compose.await("new best · was 9 × 25")
    }

    @Test
    fun oldExercisesFoldIntoOneLine() {
        runBlocking {
            val lats = dao.allAreas().single { it.name == "Lats" }.id
            listOf("Old row", "Older row").forEachIndexed { i, name ->
                val row = dao.insertSetRow(SetRowEntity(exerciseId = dao.insertExercise(ExerciseEntity(areaId = lats, name = name))))
                dao.insertLogEntry(
                    LogEntryEntity(setRowId = row, reps = 8f, weight = 40f, date = TestLog.today.minusMonths(13L + i)),
                )
            }
        }
        compose.showTree()
        compose.openMuscle("Back", "Lats")
        compose.await("2 older")
        assertTrue(compose.onAllNodesWithText("Old row").fetchSemanticsNodes().isEmpty())
        compose.await("2 older").performClick()
        compose.await("Old row").assertExists()
        compose.await("Older row").assertExists()
    }

    /** Handstand presses at a changing body weight: converted, 6 reps used to show as fewer. */
    @Test
    fun bodyWeightExercisesShowTheRepsDone() {
        runBlocking { dao.upsertBodyWeight(BodyWeightEntity(date = TestLog.today.minusMonths(3), weight = 100f)) }
        compose.showHistory(log.exerciseId("Handstand press", "Front delts"))
        compose.await("6 reps", substring = true).assertExists()
        compose.await("+2 reps").assertExists()
        assertTrue(compose.onAllNodesWithText("@", substring = true).fetchSemanticsNodes().isEmpty())
        compose.await("Est. 1RM").performClick()
        compose.await("1RM ", substring = true).assertExists()
    }

    @Test
    fun aSingleAtTheTopWeightIsOneRep() {
        compose.showHistory(log.exerciseId("Bench press", "Chest"))
        compose.await("1 @ max").assertExists()
        compose.await("Est. 1RM").performClick()
        compose.await("1RM 95").assertExists()
        assertTrue(compose.onAllNodesWithText("1RM 98.2").fetchSemanticsNodes().isEmpty())
    }
}
