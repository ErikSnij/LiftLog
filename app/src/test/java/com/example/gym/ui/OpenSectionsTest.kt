package com.example.gym.ui

import com.example.gym.CurrentDate
import com.example.gym.LiftLogRule
import com.example.gym.TestLog
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** Android often ends the app between sets; what was open has to survive that, for the workout. */
@RunWith(RobolectricTestRunner::class)
class OpenSectionsTest {
    @get:Rule
    val log = LiftLogRule()

    @Before
    fun sampleLogOnly() = assumeFalse(TestLog.isPersonal)

    /** A view model as a freshly started app gets it. */
    private fun startApp() = TreeViewModel(log.app).also { vm ->
        repeat(100) {
            if (vm.collapsedMuscleGroups.isNotEmpty()) return@also
            Thread.sleep(20)
            ShadowLooper.idleMainLooper()
        }
        error("The tree never loaded")
    }

    private fun TreeViewModel.open(): List<String> = tree.value.categories.flatMap { it.muscleGroups }.flatMap { g ->
        (if (g.id in collapsedMuscleGroups) emptyList() else listOf(g.name)) +
            g.areas.filter { it.id !in collapsedAreas }.map { "${g.name}/${it.name}" }
    }

    private fun TreeViewModel.openBackAndLats() {
        val back = tree.value.categories.flatMap { it.muscleGroups }.single { it.name == "Back" }
        toggleMuscleGroup(back.id)
        toggleArea(back.areas.single { it.name == "Lats" }.id)
    }

    @Test
    fun openSectionsSurviveARestartTheSameDay() {
        startApp().openBackAndLats()
        assertEquals(listOf("Back", "Back/Lats"), startApp().open())
    }

    @Test
    fun aNewDayStartsCollapsed() {
        startApp().openBackAndLats()
        CurrentDate.source = { TestLog.today.plusDays(1) }
        assertEquals(emptyList<String>(), startApp().open())
    }
}
