package com.example.gym

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.example.gym.ui.HistoryScreen
import com.example.gym.ui.ProgressScreen
import com.example.gym.ui.TreeScreen
import com.example.gym.ui.theme.GymTheme
import kotlinx.coroutines.runBlocking

/**
 * The colours the app gets on the phone (sampled from a screenshot of it). Its greys are much closer
 * together than those of the test device, which hid that parts of the tree looked the same.
 */
private val phoneColors: ColorScheme
    @Composable get() = MaterialTheme.colorScheme.copy(
        primary = Color(0xFF93B8FF),
        background = Color(0xFF1D1D1F),
        surface = Color(0xFF1D1D1F),
        onBackground = Color(0xFFE5E5E7),
        onSurface = Color(0xFFE5E5E7),
        onSurfaceVariant = Color(0xFFCDCDCF),
        surfaceContainerLow = Color(0xFF252527),
        surfaceContainer = Color(0xFF2A2A2C),
        surfaceContainerHigh = Color(0xFF343436),
        surfaceContainerHighest = Color(0xFF403F44),
    )

/** Shows one screen the way MainActivity does. */
private fun ComposeContentTestRule.show(screen: @Composable (Modifier) -> Unit) = setContent {
    GymTheme {
        MaterialTheme(phoneColors) { Scaffold(Modifier.fillMaxSize()) { screen(Modifier.padding(it)) } }
    }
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

/** Expands a muscle group and one muscle in it (a muscle that is the whole group opens with it). */
fun ComposeContentTestRule.openMuscle(group: String, muscle: String) {
    await(group).performClick()
    if (muscle != group) await(muscle).performClick()
    waitForIdle()
}

/** The id of the exercise called [name] in [area] (names repeat across muscles). */
fun LiftLogRule.exerciseId(name: String, area: String): Long = runBlocking {
    val areaIds = db.dao().allAreas().filter { it.name == area }.map { it.id }
    db.dao().allExercises().single { it.name == name && it.areaId in areaIds }.id
}
