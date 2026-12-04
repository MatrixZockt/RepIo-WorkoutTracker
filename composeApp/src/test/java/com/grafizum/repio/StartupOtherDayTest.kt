package com.grafizum.repio

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE APP MUST START WHEN ANOTHER DAY WAS LEFT OPEN (found on the owner's phone,
 * 2026-11-11). Picking a different day than today and reopening the app the same
 * day crashed it on launch, every launch: the view model's init switched back to
 * today through [WorkoutViewModel.selectDayForWorkoutNow], which applies the held
 * level-ups and reads the routine list - before that list had been created two
 * dozen lines further down the same init. `allRoutineExercises` was still null.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartupOtherDayTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @After
    fun tearDown() = db.close()

    @Test
    fun reopeningWithAnotherDaySelectedDoesNotCrash() {
        val first = WorkoutViewModel(WorkoutRepository(db.workoutDao()))
        first.setLevelSystemEnabled(true)
        val today = first.workoutNowState.value.selectedDayOfWeek
        val other = listOf("MONDAY", "SATURDAY").first { it != today }
        first.selectDayForWorkoutNow(other)
        assertEquals(other, first.workoutNowState.value.selectedDayOfWeek)

        // A second view model over the same stored state is what a relaunch is. It
        // used to throw here; it now opens - and, as the init has always intended,
        // on today rather than on the day that was left open.
        val second = WorkoutViewModel(WorkoutRepository(db.workoutDao()))
        assertEquals(today, second.workoutNowState.value.selectedDayOfWeek)
    }
}
