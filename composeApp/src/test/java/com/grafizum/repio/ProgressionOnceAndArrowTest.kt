package com.grafizum.repio

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.ExerciseCatalog
import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEntry
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ONE PROGRESSION PER EXERCISE, ONE ASK, AND AN ARROW THAT OUTLIVES ITS RUNG.
 *
 * Owner, 2026-11-21: *"it will ask the user once at the end of the exercise if the switch in the
 * settings is turned on to show otherwise simply show the arrow next to the level when the card
 * comes up of the exercise again but don't block the exercise keep it going … the arrow should
 * get visible even after the progression level has been surpassed"*.
 *
 * Three things are asserted here, each against the real view model, not a copy of its rule:
 *
 *  - the level list marks ONE rung as the progression, however many checkpoints the ladder has;
 *  - the small arrow survives the exercise climbing past the rung it was offered at;
 *  - the arrow stays away until the offer has actually been made once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgressionOnceAndArrowTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    private val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    @After
    fun tearDown() {
        db.close()
    }

    private fun newViewModel(): WorkoutViewModel =
        WorkoutViewModel(WorkoutRepository(db.workoutDao())).also { it.setLevelSystemEnabled(true) }

    /**
     * A rep ladder with more than one checkpoint AND something to progress into: the exact shape
     * the owner reported as "multiple progressions in an exercise".
     */
    private fun multiCheckpointLadder(): ProgressionEntry =
        ExerciseProgression.ENTRIES.first { entry ->
            ProgressionEngine.isProgressionReady(entry) &&
                ProgressionEngine.isRepLadder(entry) &&
                ProgressionEngine.hasProgressionTarget(entry) &&
                ProgressionEngine.progressionOfferLevels(entry).size >= 2 &&
                ProgressionEngine.nextProgressionOfferLevel(
                    entry,
                    ProgressionEngine.progressionOfferLevels(entry).max() + 1
                ) == null
        }

    /** The routine name the catalog gives the entry - the key the view model is asked by. */
    private fun nameOf(entry: ProgressionEntry): String =
        requireNotNull(ExerciseCatalog.entryForId(entry.id)?.name) { "${entry.id} has no catalog name" }

    @Test
    fun theLevelListMarksOnlyTheNextProgressionRung() {
        val entry = multiCheckpointLadder()
        val name = nameOf(entry)
        val offers = ProgressionEngine.progressionOfferLevels(entry)
        // The engine still owns the whole set - a declined checkpoint re-arms at the next one.
        assertTrue("this ladder must carry more than one checkpoint", offers.size >= 2)

        val vm = newViewModel()
        val rows = vm.levelDetails(name)
        assertTrue("the level list must have rows", rows.isNotEmpty())

        val marked = rows.filter { it.isProgression }.map { it.level }
        assertEquals(
            "exactly the NEXT offer is marked, not every checkpoint the ladder reaches",
            listOfNotNull(ProgressionEngine.nextProgressionOfferLevel(entry, offers.min())),
            marked
        )
        // And the mark is not the same as "all offers": that IS the defect being fixed.
        assertTrue("a ladder with several checkpoints must not mark them all", marked.size < offers.size)
    }

    @Test
    fun theArrowNoLongerDependsOnStandingOnTheOfferRung() {
        val entry = multiCheckpointLadder()
        val name = nameOf(entry)
        // The stored level has moved off the offer rung - the user climbed past the checkpoint
        // (or walked back below it). No earned marker, so nothing is pending: this is the exact
        // state where the old rule asked `isMastered(state)` and answered "not on the rung, no
        // arrow", which is the arrow the owner wants to keep ("the arrow should get visible even
        // after the progression level has been surpassed").
        val offTheRung = ProgressionEngine.ProgressionState(1, 1)
        prefs.edit()
            .putString("progression_state_$name", ProgressionEngine.serialize(offTheRung))
            .remove("progression_earned_state_$name")
            .putBoolean("evolution_offered_$name", true)
            .apply()

        val vm = newViewModel()
        assertFalse(
            "nothing is pending - the arrow is the door, not the caption",
            vm.isProgressionAvailable(name)
        )
        assertTrue(
            "the arrow must survive the level moving off the rung it was offered at",
            vm.canReopenProgression(name)
        )
        // The door itself is still gated by the engine: an offer only exists where the ladder
        // has actually reached one. The arrow is not a promise of a card at any level - it is the
        // way back to the offer once it has been made.
        assertTrue(
            "a target must exist for the arrow to lead anywhere",
            ProgressionEngine.hasProgressionTarget(entry)
        )
    }

    @Test
    fun theArrowWaitsUntilTheOfferWasActuallyShown() {
        val entry = multiCheckpointLadder()
        val name = nameOf(entry)
        val state = ProgressionEngine.ProgressionState(1, 1)
        // No "evolution_offered_" flag: this build has never put the offer in front of the user.
        prefs.edit()
            .putString("progression_state_$name", ProgressionEngine.serialize(state))
            .remove("progression_earned_state_$name")
            .remove("evolution_offered_$name")
            .apply()

        val vm = newViewModel()
        assertFalse(
            "an arrow for an offer that was never made would promise something unseen",
            vm.canReopenProgression(name)
        )
    }
}
