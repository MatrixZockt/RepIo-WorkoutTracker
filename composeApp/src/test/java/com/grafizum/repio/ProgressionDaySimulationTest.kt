package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.RoutineDayEntity
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.screens.WorkoutNowScreen
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A DAY OF PROGRESSING, SAYING "NOT NOW", AND THE DAY AFTER (owner, 2026-11-12): "simulate a day
 * of doing the progress, denying the progress, and then the day after what it would be
 * displaying ... a small arrow next to the level in the my workout card ... so he can click on the
 * simple arrow button and then he would be able to progress if he accepts it".
 *
 * Driven through the REAL view model and the REAL My Workout screen, on an in-memory database:
 *  1. an exercise with a harder movement to progress into is set one stage short of its
 *     progression level, and every set of the session is logged at its target;
 *  2. the workout finishes and the progression screen appears          -> 01-progression-screen.png
 *  3. "Not now" closes it                                              -> 02-after-not-now.png
 *  4. the next day's workout shows the arrow beside the level          -> 03-next-day-arrow.png
 *  5. tapping the arrow brings the offer back                          -> 04-arrow-reopens-offer.png
 *
 * The frames are written to evidence/progression-simulation-2026-11-12/ when Roborazzi records
 * (-Proborazzi.test.record=true); the assertions run either way.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class ProgressionDaySimulationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    private val out = File("../evidence/progression-simulation-2026-11-12").apply { mkdirs() }
    private val log = StringBuilder()

    @After
    fun tearDown() {
        File(out, "simulation-log.txt").writeText(log.toString())
        db.close()
    }

    private fun note(line: String) {
        log.appendLine(line)
        println(line)
    }

    private fun settle(what: String, timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        assertTrue(what, condition())
    }

    private fun shot(name: String) {
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    private val week = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")

    /** A weighted exercise that HAS a harder movement to progress into, so the offer is real. */
    private fun pickExercise(): String {
        val preferred = listOf("Dumbbell Bench Press", "Goblet Squat", "Dumbbell Shoulder Press")
        val ready = { name: String ->
            ProgressionEngine.entryFor(name)?.let {
                ProgressionEngine.isProgressionReady(it) &&
                    ProgressionEngine.valueKindOf(it) == ProgressionEngine.ValueKind.LOAD &&
                    ProgressionEngine.hasProgressionTarget(it)
            } == true
        }
        return checkNotNull(preferred.firstOrNull(ready)) {
            "none of $preferred is a weighted exercise with a progression to offer any more"
        }
    }

    @Test
    fun aDayOfProgressingSayingNotNowAndTheDayAfter() {
        val repo = WorkoutRepository(db.workoutDao())
        val vm = WorkoutViewModel(repo)
        vm.setLevelSystemEnabled(true)
        // Kilograms, like the owner's phone: the JVM test locale is the US, whose default is
        // pounds, and a pound ladder has its own rung count (15 levels here against 33 in kg).
        vm.setWeightUnit(com.grafizum.repio.data.WeightUnit.KG)
        val today = vm.workoutNowState.value.selectedDayOfWeek
        val tomorrow = week[(week.indexOf(today) + 1) % week.size]

        val name = pickExercise()
        val entry = ProgressionEngine.entryFor(name)!!
        val offerLevel = ProgressionEngine.progressionOfferLevels(entry, vm.weightUnit.value).min()
        val topStage = ProgressionEngine.patternLength(entry)
        val sets = ProgressionEngine.prescribedReps(entry, offerLevel, topStage)!!.size
        note("EXERCISE: $name - progression offered at level $offerLevel (stage ${ProgressionEngine.stageName(topStage)} is the last of its $topStage stages)")
        note("TARGETS: ${ProgressionEngine.branchesFor(entry).joinToString { it.entry }}")

        fun row(day: String, id: Long) = RoutineExerciseEntity(
            id = id, dayOfWeek = day, name = name, muscleGroup = "Chest",
            targetSets = sets, targetReps = "8-12", targetIntensity = "Medium",
            targetWeightKg = 0.0, restSeconds = 60, videoUrl = "", orderIndex = 0
        )
        runBlocking {
            repo.applyProgram(
                listOf(
                    RoutineDayEntity(today, "$today - Push", "", false),
                    RoutineDayEntity(tomorrow, "$tomorrow - Push", "", false)
                ),
                listOf(row(today, 1), row(tomorrow, 2))
            )
        }
        settle("the routine never loaded") { vm.allRoutineExercises.value.size == 2 }

        // DAY 1 - one stage short of the progression level: its last stage.
        vm.setExerciseStateFromEditor(name, offerLevel, topStage)
        vm.commitExerciseEditPass(name)
        vm.selectDayForWorkoutNow(today)
        note("  stored state ${vm.currentProgressionState(name)}, list max ${vm.progressionMaxLevel(name)}, engine max ${ProgressionEngine.effectiveMaxLevel(entry)}")
        settle("the level did not land") { vm.currentProgressionState(name)?.level == offerLevel }
        note("DAY 1 ($today): starts on level $offerLevel, stage ${ProgressionEngine.stageName(topStage)} - ${ProgressionEngine.prescribedReps(entry, offerLevel, topStage)} reps")

        composeTestRule.setContent {
            WorkoutTrackerTheme { WorkoutNowScreen(viewModel = vm) }
        }
        composeTestRule.waitForIdle()

        val todays = { vm.allRoutineExercises.value.filter { it.dayOfWeek == today } }
        repeat(sets) { i ->
            val before = vm.workoutNowState.value.totalSetsLoggedToday
            vm.logCurrentSetAndAdvance(todays())
            settle("set ${i + 1} was not logged") { vm.workoutNowState.value.totalSetsLoggedToday > before }
            note("  set ${i + 1} logged at ${vm.workoutNowState.value.currentReps} reps")
        }
        settle("the workout did not finish") { vm.workoutNowState.value.isWorkoutCompleted }
        val after = vm.currentProgressionState(name)!!
        note("WORKOUT FINISHED: now level ${after.level}, stage ${ProgressionEngine.stageName(after.stage)}; progression pending = ${vm.isProgressionAvailable(name)}")

        // NO FULL SCREEN BY ITSELF (owner, 2026-11-21): completion says one line - "next
        // time you do X, tap the arrow" - and opens nothing.
        settle("the progression line never appeared") {
            composeTestRule.onAllNodesWithTag("progression_hint").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(
            "finishing the workout must not open the full screen by itself",
            0,
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().size,
        )
        note("PROGRESSION: no screen opens; the offer is one line on the completion screen")
        shot("01-progression-hint.png")

        // "Keep" - the outlined pill beside the commit. The line opens the same offer.
        composeTestRule.onNodeWithTag("progression_hint").performClick()
        settle("the line did not open the offer") {
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("progression_not_now").performClick()
        settle("the screen did not close") {
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().isEmpty()
        }
        note("NOT NOW: screen closed; still pending = ${vm.isProgressionAvailable(name)}, reopenable = ${vm.canReopenProgression(name)}")
        shot("02-after-not-now.png")

        // DAY 2 - the next day's workout.
        vm.selectDayForWorkoutNow(tomorrow)
        settle("tomorrow did not open") { vm.workoutNowState.value.selectedDayOfWeek == tomorrow }
        settle("the arrow is not beside the level on the next day") {
            composeTestRule.onAllNodesWithTag("progression_arrow_up", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        note("DAY 2 ($tomorrow): the card shows the arrow beside the level")
        shot("03-next-day-arrow.png")

        composeTestRule.onNodeWithTag("progression_arrow_up", useUnmergedTree = true).performClick()
        settle("the arrow did not reopen the offer") {
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().isNotEmpty()
        }
        note("ARROW TAPPED: the progression screen is back")
        shot("04-arrow-reopens-offer.png")
    }

    /**
     * OWNER, 2026-11-20: "in the settings have a switch to turn off the big progression
     * screen it could be annoying for some users, instead only show the small arrow next
     * to the level when a progression is available".
     *
     * SUPERSEDED, 2026-11-21: the owner asked for no big screen "at the end multiple
     * times" at all, so the switch no longer gates anything - a finished workout lists the
     * offer as one line with the switch ON or OFF, and the screen opens only on request.
     * What this test still pins is the part that must not regress: the offer stays real and
     * pending, and completion never opens the screen by itself.
     */
    @Test
    fun theFullScreenStaysAwayWhenTheSwitchIsOff() {
        val repo = WorkoutRepository(db.workoutDao())
        val vm = WorkoutViewModel(repo)
        vm.setLevelSystemEnabled(true)
        vm.setWeightUnit(com.grafizum.repio.data.WeightUnit.KG)
        vm.setProgressionScreenEnabled(false)
        val today = vm.workoutNowState.value.selectedDayOfWeek

        val name = pickExercise()
        val entry = ProgressionEngine.entryFor(name)!!
        val offerLevel = ProgressionEngine.progressionOfferLevels(entry, vm.weightUnit.value).min()
        val topStage = ProgressionEngine.patternLength(entry)
        val sets = ProgressionEngine.prescribedReps(entry, offerLevel, topStage)!!.size

        runBlocking {
            repo.applyProgram(
                listOf(RoutineDayEntity(today, "$today - Push", "", false)),
                listOf(
                    RoutineExerciseEntity(
                        id = 1, dayOfWeek = today, name = name, muscleGroup = "Chest",
                        targetSets = sets, targetReps = "8-12", targetIntensity = "Medium",
                        targetWeightKg = 0.0, restSeconds = 60, videoUrl = "", orderIndex = 0
                    )
                )
            )
        }
        settle("the routine never loaded") { vm.allRoutineExercises.value.isNotEmpty() }
        vm.setExerciseStateFromEditor(name, offerLevel, topStage)
        vm.commitExerciseEditPass(name)
        vm.selectDayForWorkoutNow(today)
        settle("the level did not land") { vm.currentProgressionState(name)?.level == offerLevel }

        composeTestRule.setContent {
            WorkoutTrackerTheme { WorkoutNowScreen(viewModel = vm) }
        }
        composeTestRule.waitForIdle()

        val todays = { vm.allRoutineExercises.value.filter { it.dayOfWeek == today } }
        repeat(sets) { i ->
            val before = vm.workoutNowState.value.totalSetsLoggedToday
            vm.logCurrentSetAndAdvance(todays())
            settle("set ${i + 1} was not logged") {
                vm.workoutNowState.value.totalSetsLoggedToday > before
            }
        }
        settle("the workout did not finish") { vm.workoutNowState.value.isWorkoutCompleted }
        composeTestRule.waitForIdle()
        assertEquals(
            "the full screen must not open with the switch off",
            0,
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().size,
        )
        assertTrue("and the offer is still there, one tap away", vm.isProgressionAvailable(name))
        note("SWITCH OFF: workout finished, no full screen, offer still pending")

        vm.setProgressionScreenEnabled(true)
        composeTestRule.waitForIdle()
        assertEquals(
            "finishing no longer opens the screen even with the switch on",
            0,
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().size,
        )
        settle("the completion line did not offer the progression") {
            composeTestRule.onAllNodesWithTag("progression_hint").fetchSemanticsNodes().isNotEmpty()
        }
        note("SWITCH ON: still no full screen; the offer is one line, one tap from opening")
    }
}
