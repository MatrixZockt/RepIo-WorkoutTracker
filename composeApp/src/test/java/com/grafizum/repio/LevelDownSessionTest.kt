package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.LoggedSetEntity
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * THE LEVEL COMES DOWN AT THE DAY'S END, the same moment the level-ups land
 * (owner, 2026-11-11: "decreases correctly"). The pure rules are pinned in
 * [LevelDownRulesTest]; this drives them through the view model's own state:
 * the missed-session flag a short set writes, the streak it builds, the one
 * level a second missed session takes, the level-up that clears the streak, and
 * the detraining drop an old last set triggers exactly once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LevelDownSessionTest {

    private lateinit var db: AppDatabase
    private lateinit var viewModel: WorkoutViewModel

    private val exercise = "Barbell Deadlift"
    private val startLevel = 12

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = WorkoutViewModel(WorkoutRepository(db.workoutDao()))
        viewModel.setLevelSystemEnabled(true)
        checkNotNull(ProgressionEngine.entryFor(exercise))
        viewModel.saveExercise(
            RoutineExerciseEntity(
                id = 1L, dayOfWeek = "Monday", name = exercise, muscleGroup = "Back",
                targetSets = 3, targetReps = "8-12", targetIntensity = "Medium",
                targetWeightKg = 0.0, restSeconds = 90, videoUrl = "", orderIndex = 0
            )
        )
        settle("$exercise must be on the routine") {
            viewModel.allRoutineExercises.value.any { it.name == exercise }
        }
        viewModel.setExerciseLevelFromEditor(exercise, startLevel)
        viewModel.commitExerciseEditPass(exercise)
        assertEquals(startLevel, viewModel.currentProgressionState(exercise)!!.level)
    }

    @After
    fun tearDown() = db.close()

    private fun level() = viewModel.currentProgressionState(exercise)!!.level

    @Test
    fun oneMissedSessionOnlyCountsAndTheSecondTakesOneLevel() {
        viewModel.markSessionMissedForTest(exercise)
        viewModel.applyPendingLevelUps()
        assertEquals("one miss is a streak of one, not a deload", startLevel, level())
        assertEquals(1, viewModel.failStreakForTest(exercise))

        viewModel.markSessionMissedForTest(exercise)
        viewModel.applyPendingLevelUps()
        assertEquals("the second consecutive miss takes one level", startLevel - 1, level())
        assertEquals(1, viewModel.currentProgressionState(exercise)!!.stage)
        assertEquals("the streak starts over after a deload", 0, viewModel.failStreakForTest(exercise))

        // A day's end with nothing missed changes nothing.
        viewModel.applyPendingLevelUps()
        assertEquals(startLevel - 1, level())
    }

    @Test
    fun aLevelUpClearsTheStreak() {
        viewModel.markSessionMissedForTest(exercise)
        viewModel.applyPendingLevelUps()
        assertEquals(1, viewModel.failStreakForTest(exercise))

        viewModel.holdLevelUpForTest(exercise, ProgressionEngine.ProgressionState(startLevel + 1, 1))
        viewModel.applyPendingLevelUps()
        assertEquals(startLevel + 1, level())
        assertEquals(0, viewModel.failStreakForTest(exercise))
    }

    @Test
    fun aLongAbsenceTakesLevelsOnceAndNotAgainForTheSameAbsence() {
        val sixtyDaysAgo = System.currentTimeMillis() - 60L * 24 * 60 * 60 * 1000
        runBlocking {
            db.workoutDao().insertLoggedSet(
                LoggedSetEntity(
                    timestamp = sixtyDaysAgo, dayOfWeek = "Monday", exerciseName = exercise,
                    muscleGroup = "Back", setNumber = 1, weightKg = 60.0, reps = 8
                )
            )
        }
        settle("the old set must reach the view model") { viewModel.loggedSetsSeenForTest() > 0 }

        viewModel.applyPendingLevelUps()
        val expectedDrop = ProgressionEngine.detrainingLevelDrop(60)
        assertEquals(2, expectedDrop)
        assertEquals(startLevel - expectedDrop, level())

        // Reopening the day does not keep taking levels for the same absence.
        viewModel.applyPendingLevelUps()
        assertEquals(startLevel - expectedDrop, level())
    }

    @Test
    fun aRecentSessionCostsNothing() {
        runBlocking {
            db.workoutDao().insertLoggedSet(
                LoggedSetEntity(
                    timestamp = System.currentTimeMillis() - 5L * 24 * 60 * 60 * 1000,
                    dayOfWeek = "Monday", exerciseName = exercise,
                    muscleGroup = "Back", setNumber = 1, weightKg = 60.0, reps = 8
                )
            )
        }
        settle("the set must reach the view model") { viewModel.loggedSetsSeenForTest() > 0 }
        viewModel.applyPendingLevelUps()
        assertEquals(startLevel, level())
    }

    private fun settle(what: String, timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(what, condition())
    }
}
