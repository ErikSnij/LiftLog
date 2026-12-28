package com.example.gym

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The three main screens on a 360dp-wide dark phone (see robolectric.properties).
 * `./gradlew recordRoborazziDebug` rewrites the reference images; look at them before committing.
 */
@RunWith(RobolectricTestRunner::class)
class ScreenshotTest {
    private val log = LiftLogRule()
    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(log).around(compose)

    /** The reference images show the invented log, never a personal one. */
    @Before
    fun sampleLogOnly() = assumeFalse(TestLog.isPersonal)

    @Test
    fun treeAsItOpens() {
        compose.showTree()
        compose.await("Chest")
        capture("tree_collapsed")
    }

    @Test
    fun treeWithExercises() {
        compose.showTree()
        compose.openMuscle("Back", "Lats")
        compose.openMuscle("Chest", "Chest")
        compose.await("Bench press")
        capture("tree")
    }

    @Test
    fun treeWhileLogging() {
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        compose.await("6 × 77.5").performClick()
        compose.await("best 6 × 77.5 · nov 23") // loaded just after the wheels open
        capture("tree_logging")
    }

    @Test
    fun treeWhileTyping() {
        compose.showTree()
        compose.openMuscle("Chest", "Chest")
        compose.await("6 × 77.5").performClick()
        compose.await("best 6 × 77.5 · nov 23")
        compose.await("77.5").performClick()
        capture("tree_typing")
    }

    @Test
    fun history() {
        compose.showHistory(log.exerciseId("Bench press", "Chest"))
        compose.await("HISTORY (12)")
        capture("history")
    }

    @Test
    fun historyOfABodyWeightExercise() {
        compose.showHistory(log.exerciseId("Handstand press", "Front delts"))
        compose.await("HISTORY (3)")
        capture("history_bodyweight")
    }

    @Test
    fun historyWhileEditing() {
        compose.showHistory(log.exerciseId("Pulldown", "Lats"))
        compose.await("7 × 66").performClick()
        capture("history_editing")
    }

    @Test
    fun historyWhileAdding() {
        compose.showHistory(log.exerciseId("Bench press", "Chest"))
        compose.await("HISTORY (12)")
        compose.await("+ Add").performClick()
        capture("history_adding")
    }

    @Test
    fun progress() {
        compose.showProgress()
        compose.await("CATEGORIES")
        capture("progress")
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
