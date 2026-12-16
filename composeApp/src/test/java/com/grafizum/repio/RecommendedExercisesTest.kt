package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.printToString
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.data.WorkoutTemplates
import com.grafizum.repio.ui.components.recommendedExercisesForDay
import com.grafizum.repio.ui.screens.WorkoutScreen
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.util.getTodayDayOfWeek
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class RecommendedExercisesTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: WorkoutViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = WorkoutViewModel(WorkoutRepository(db.workoutDao()))
    }

    @After
    fun tearDown() {
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
        db.close()
    }

    private fun settle(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            rule.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what\n" + rule.onRoot().printToString())
    }

    @Test
    fun tappingARecommendationAddsItToTheDayWithOneTap() {
        rule.setContent { WorkoutTrackerTheme { WorkoutScreen(viewModel = viewModel) } }
        val day = getTodayDayOfWeek()
        settle("the day's rows and the pool to load") {
            viewModel.allAvailableExercises.value.isNotEmpty() &&
                viewModel.allRoutineExercises.value.isNotEmpty()
        }
        val dayRows = viewModel.allRoutineExercises.value.filter { it.dayOfWeek == day }
        val setupDays = viewModel.setupSelectedDays()
        val setupBodyParts = viewModel.setupBodyParts()
        val duration = viewModel.setupDuration()
        val intensity = viewModel.setupIntensity()
        val goal = viewModel.workoutGoal.value
        val limit = WorkoutTemplates.engineRecommendedSlotCount(goal, duration).coerceAtLeast(1)
        val expected = recommendedExercisesForDay(
            inUseNames = dayRows.map { it.name }.toSet(),
            allAvailableExercises = viewModel.allAvailableExercises.value,
            equipmentCategories = viewModel.userEquipmentCategories(),
            grantedTags = viewModel.userGrantedEquipmentTags(),
            limit = limit,
            dayOfWeek = day,
            selectedDays = setupDays,
            chosenBodyParts = setupBodyParts,
            difficulty = intensity
        )
        assertTrue("the pool must produce a suggestion", expected.isNotEmpty())
        val target = expected.first()
        rule.waitForIdle()
        rule.onNodeWithTag("workout_day_list")
            .performScrollToNode(hasTestTag("recommendation_$target"))
        settle("the recommendation card for $target") {
            rule.onAllNodesWithTag("recommendation_$target").fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithTag("recommendation_$target").performClick()
        settle("the suggested exercise to be saved to the day") {
            viewModel.allRoutineExercises.value.any { it.name == target && it.dayOfWeek == day }
        }
        val added = viewModel.allRoutineExercises.value.first { it.name == target && it.dayOfWeek == day }
        assertTrue("a one-tap add stores the day's row", added.dayOfWeek == day)
        assertFalse("a new row starts unlocked", added.locked)
    }
}
