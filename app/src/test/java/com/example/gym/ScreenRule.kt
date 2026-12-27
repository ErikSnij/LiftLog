package com.example.gym

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.example.gym.ui.HistoryScreen
import com.example.gym.ui.ProgressScreen
import com.example.gym.ui.TreeScreen
import com.example.gym.ui.theme.GymTheme
import kotlinx.coroutines.runBlocking

/** Shows one screen the way MainActivity does. */
private fun ComposeContentTestRule.show(screen: @Composable (Modifier) -> Unit) = setContent {
    GymTheme { Scaffold(Modifier.fillMaxSize()) { screen(Modifier.padding(it)) } }
}

fun ComposeContentTestRule.showTree(onOpenHistory: (Long) -> Unit = {}) =
    show { TreeScreen(onOpenHistory, onOpenBodyWeight = {}, onOpenSettings = {}, onOpenProgress = {}, modifier = it) }

fun ComposeContentTestRule.showProgress() = show { ProgressScreen(onBack = {}, onOpenHistory = {}, modifier = it) }

fun ComposeContentTestRule.showHistory(exerciseId: Long) = show { HistoryScreen(exerciseId, onBack = {}, modifier = it) }

/** Waits for the database to deliver [text] to the screen; returns its first appearance. */
fun ComposeContentTestRule.await(text: String, substring: Boolean = false): SemanticsNodeInteraction {
    waitUntil(10_000) { onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }
    return onAllNodesWithText(text, substring)[0]
}

/** Expands a muscle group and one muscle in it (everything starts collapsed). */
fun ComposeContentTestRule.openMuscle(group: String, muscle: String) {
    await(group).performClick()
    if (group == muscle) {
        // Same name twice: the group's header comes first, the muscle's second.
        waitUntil(10_000) { onAllNodes(hasText(muscle)).fetchSemanticsNodes().size > 1 }
        onAllNodesWithText(muscle)[1].performClick()
    } else {
        await(muscle).performClick()
    }
    waitForIdle()
}

/** The id of the exercise called [name] in [area] (names repeat across muscles). */
fun LiftLogRule.exerciseId(name: String, area: String): Long = runBlocking {
    val areaIds = db.dao().allAreas().filter { it.name == area }.map { it.id }
    db.dao().allExercises().single { it.name == name && it.areaId in areaIds }.id
}
