package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.screens.WorkoutScreen
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.util.getTodayDayOfWeek
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * DRAGGING A CARD UP TO THE TOP EDGE GLIDES THE LIST TOWARDS THE TOP.
 *
 * Owner, 2026-12-05: *"Drag and drop only puts the card dragging upward, above on other card
 * when moving it to the top edge of the screen, instead it should scroll the whole list upwards
 * until he stop holding."* This drives the real [WorkoutScreen]: scroll the day down, grab the
 * last visible card's grip, carry the finger off the top of the list and HOLD it there with no
 * further pointer events. The rows above must slide back into view while the finger stays put.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class DragUpAutoScrollTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var db: AppDatabase
    private lateinit var viewModel: WorkoutViewModel

    private val names = listOf(
        "Barbell Bench Press", "Cable Fly", "Dumbbell Bench Press", "Incline Dumbbell Press",
        "Overhead Press", "Lateral Raise", "Triceps Pushdown", "Pull-Up", "Barbell Row", "Face Pull"
    )

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        viewModel = WorkoutViewModel(WorkoutRepository(db.workoutDao()))
        viewModel.setLevelSystemEnabled(true)
        val day = getTodayDayOfWeek()
        kotlinx.coroutines.runBlocking {
            val repo = WorkoutRepository(db.workoutDao())
            names.forEachIndexed { i, n ->
                repo.saveExercise(RoutineExerciseEntity(
                    id = 0, dayOfWeek = day, name = n, muscleGroup = "Chest", targetSets = 3,
                    targetReps = "8-12", targetIntensity = "Medium", targetWeightKg = 0.0,
                    restSeconds = 60, videoUrl = "", orderIndex = i + 1
                ))
            }
        }
    }

    @After fun tearDown() {
        // Let any view-model write started by the drag/release finish before Room closes,
        // otherwise its coroutine reports a closed connection inside the next test.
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
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            rule.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("timeout: $what")
    }

    /** The card header of a named exercise that is not the one being dragged. */
    private fun cardTopOf(name: String): Float =
        rule.onAllNodesWithTag("exercise_card_header").fetchSemanticsNodes()
            .first { node ->
                node.config.contains(SemanticsProperties.Text) &&
                    node.config[SemanticsProperties.Text].any { it.text.startsWith(name) }
            }.boundsInRoot.top

    @Test
    fun holdingADraggedCardAtTheTopEdgeScrollsTheListBackUp() {
        rule.setContent { WorkoutTrackerTheme { WorkoutScreen(viewModel = viewModel) } }
        settle("rows") { rule.onAllNodesWithTag("exercise_card_header").fetchSemanticsNodes().size >= 3 }

        // Walk the list down first so there is room above it to glide back into.
        rule.onAllNodesWithTag("exercise_card_header").onFirst().performTouchInput { swipeUp() }
        for (i in 0 until 30) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            rule.mainClock.advanceTimeBy(100)
            rule.waitForIdle()
        }
        val scrolledTop = cardTopOf("Barbell Bench Press")

        val grip = rule.onAllNodesWithContentDescription("Reorder", useUnmergedTree = true).onLast()
        grip.performTouchInput {
            down(center)
            advanceEventTime(20)
            moveBy(Offset(0f, -30f))
            advanceEventTime(20)
            moveBy(Offset(0f, -60f))
            advanceEventTime(16)
            repeat(8) {
                moveBy(Offset(0f, -200f))
                advanceEventTime(16)
            }
        }
        // NO MORE INPUT EVENTS: the finger is simply held near the top edge of the screen.
        for (i in 0 until 60) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(30))
            rule.mainClock.advanceTimeBy(30)
            rule.waitForIdle()
        }
        val heldTop = cardTopOf("Barbell Bench Press")
        assertTrue(
            "the list must glide upward while the finger is held at the top edge " +
                "(top moved from $scrolledTop to $heldTop)",
            heldTop > scrolledTop + 40f
        )
        try {
            rule.onAllNodesWithContentDescription("Reorder", useUnmergedTree = true).onFirst()
                .performTouchInput { up() }
        } catch (_: Throwable) {
        }
        for (i in 0 until 10) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            rule.waitForIdle()
        }
    }
}
