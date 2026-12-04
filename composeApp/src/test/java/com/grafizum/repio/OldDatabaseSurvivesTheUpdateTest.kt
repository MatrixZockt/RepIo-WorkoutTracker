package com.grafizum.repio

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.grafizum.repio.data.AppDatabase
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * AN OLD FILE OPENS WITH ITS ROWS STILL IN IT.
 *
 * The other half of [DatabaseMigrationsReachTheCurrentVersionTest]: that one proves the hops are
 * declared and wired, this one proves they work on a real SQLite file shaped like the ones people
 * actually have on their phones. Both are needed - `fallbackToDestructiveMigration` would satisfy
 * every "the app opens" test ever written while quietly emptying the database, so the assertion
 * here is about the ROWS, never about the app starting.
 *
 * The two fixtures are the two shapes that existed in this repository's history, taken from
 * `WorkoutEntities.kt` at the commits that shipped them rather than invented:
 *
 *  - version 1 (6278224): `routine_exercises` had no intensity and no rest columns at all;
 *  - version 4 (5d9a882): the three rest/intensity columns are there, the load is not.
 *
 * Opening either one must reach the current version with the day, the exercise and the logged set
 * intact - the exercise's own numbers included - and the columns the later versions added present
 * on the row that already existed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OldDatabaseSurvivesTheUpdateTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    /** Read from the source so a version bump carries this test with it, never silently drifts. */
    private val declaredVersion: Int = File("src/main/java/com/grafizum/repio/data/AppDatabase.kt")
        .readText()
        .let { Regex("@Database\\([\\s\\S]*?version\\s*=\\s*(\\d+)").find(it)!!.groupValues[1].toInt() }

    /** The three tables as version 1 wrote them: no intensity, no rests. */
    private val version1 = listOf(
        "CREATE TABLE IF NOT EXISTS `routine_days` (`dayOfWeek` TEXT NOT NULL, `title` TEXT NOT NULL, " +
            "`description` TEXT NOT NULL, `isRestDay` INTEGER NOT NULL, PRIMARY KEY(`dayOfWeek`))",
        "CREATE TABLE IF NOT EXISTS `routine_exercises` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`dayOfWeek` TEXT NOT NULL, `name` TEXT NOT NULL, `muscleGroup` TEXT NOT NULL, " +
            "`targetSets` INTEGER NOT NULL, `targetReps` TEXT NOT NULL, `videoUrl` TEXT NOT NULL, " +
            "`orderIndex` INTEGER NOT NULL, FOREIGN KEY(`dayOfWeek`) REFERENCES `routine_days`(`dayOfWeek`) " +
            "ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_routine_exercises_dayOfWeek` ON `routine_exercises` (`dayOfWeek`)",
        "CREATE TABLE IF NOT EXISTS `logged_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`timestamp` INTEGER NOT NULL, `dayOfWeek` TEXT NOT NULL, `exerciseName` TEXT NOT NULL, " +
            "`muscleGroup` TEXT NOT NULL, `setNumber` INTEGER NOT NULL, `weightKg` REAL NOT NULL, " +
            "`reps` INTEGER NOT NULL, `notes` TEXT NOT NULL)",
    )

    /** The same tables as version 4 wrote them: the rests and the intensity were added. */
    private val version4 = listOf(
        "CREATE TABLE IF NOT EXISTS `routine_days` (`dayOfWeek` TEXT NOT NULL, `title` TEXT NOT NULL, " +
            "`description` TEXT NOT NULL, `isRestDay` INTEGER NOT NULL, PRIMARY KEY(`dayOfWeek`))",
        "CREATE TABLE IF NOT EXISTS `routine_exercises` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`dayOfWeek` TEXT NOT NULL, `name` TEXT NOT NULL, `muscleGroup` TEXT NOT NULL, " +
            "`targetSets` INTEGER NOT NULL, `targetReps` TEXT NOT NULL, `targetIntensity` TEXT NOT NULL, " +
            "`restSeconds` INTEGER NOT NULL, `transitionRestSeconds` INTEGER NOT NULL, " +
            "`videoUrl` TEXT NOT NULL, `orderIndex` INTEGER NOT NULL, FOREIGN KEY(`dayOfWeek`) " +
            "REFERENCES `routine_days`(`dayOfWeek`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_routine_exercises_dayOfWeek` ON `routine_exercises` (`dayOfWeek`)",
        "CREATE TABLE IF NOT EXISTS `logged_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`timestamp` INTEGER NOT NULL, `dayOfWeek` TEXT NOT NULL, `exerciseName` TEXT NOT NULL, " +
            "`muscleGroup` TEXT NOT NULL, `setNumber` INTEGER NOT NULL, `weightKg` REAL NOT NULL, " +
            "`reps` INTEGER NOT NULL, `notes` TEXT NOT NULL)",
    )

    @After
    fun forgetTheOpenedDatabase() {
        forgetSingleton()
    }

    @Test
    fun aVersionOneFileKeepsItsDayExerciseAndSet() = anOldFileKeepsEverything(1, version1)

    @Test
    fun aVersionFourFileKeepsItsDayExerciseAndSet() = anOldFileKeepsEverything(4, version4)

    private fun anOldFileKeepsEverything(version: Int, ddl: List<String>) {
        forgetSingleton()
        val path = context.getDatabasePath("workout_tracker_db")
        path.parentFile?.mkdirs()
        path.delete()

        // An old phone's file: the old tables, real rows in them, and the old version number.
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            ddl.forEach(old::execSQL)
            old.execSQL(
                "INSERT INTO routine_days (dayOfWeek, title, description, isRestDay) " +
                    "VALUES ('MONDAY', 'Push', 'Chest and shoulders', 0)"
            )
            val exercise = if (version >= 4) {
                "INSERT INTO routine_exercises (dayOfWeek, name, muscleGroup, targetSets, targetReps, " +
                    "targetIntensity, restSeconds, transitionRestSeconds, videoUrl, orderIndex) " +
                    "VALUES ('MONDAY', 'Barbell Bench Press', 'Chest', 4, '8', 'To Failure (RPE 10)', 180, 210, '', 0)"
            } else {
                "INSERT INTO routine_exercises (dayOfWeek, name, muscleGroup, targetSets, targetReps, " +
                    "videoUrl, orderIndex) " +
                    "VALUES ('MONDAY', 'Barbell Bench Press', 'Chest', 4, '8', '', 0)"
            }
            old.execSQL(exercise)
            old.execSQL(
                "INSERT INTO logged_sets (timestamp, dayOfWeek, exerciseName, muscleGroup, setNumber, " +
                    "weightKg, reps, notes) VALUES (1730000000000, 'MONDAY', 'Barbell Bench Press', " +
                    "'Chest', 1, 80.0, 8, 'felt easy')"
            )
            old.version = version
        }

        // The app opens it the way the app opens it.
        val opened = AppDatabase.getDatabase(context)
        val raw = opened.openHelper.writableDatabase
        try {
            assertEquals(
                "the file must be migrated to the version the app declares",
                declaredVersion,
                raw.version,
            )

            val exerciseRows = raw.query(
                "SELECT dayOfWeek, name, targetSets, targetReps FROM routine_exercises"
            ).use { c ->
                assertTrue("the exercise must still be there", c.moveToFirst())
                listOf(c.getString(0), c.getString(1), c.getInt(2), c.getString(3))
            }
            assertEquals(
                "the exercise keeps its day, name, sets and reps across the update",
                listOf("MONDAY", "Barbell Bench Press", 4, "8"),
                exerciseRows,
            )

            val set = raw.query("SELECT reps, weightKg, notes FROM logged_sets").use { c ->
                assertTrue("the logged set must still be there", c.moveToFirst())
                Triple(c.getInt(0), c.getDouble(1), c.getString(2))
            }
            assertEquals("the set keeps its reps", 8, set.first)
            assertEquals("the set keeps its load", 80.0, set.second, 0.0001)
            assertEquals("the set keeps its note", "felt easy", set.third)

            val day = raw.query("SELECT title FROM routine_days").use { c ->
                assertTrue("the day must still be there", c.moveToFirst())
                c.getString(0)
            }
            assertEquals("the day keeps its title", "Push", day)

            // ...and the columns the later versions added are on the row that already existed.
            listOf("targetWeightKg", "tempo", "locked").forEach { column ->
                assertTrue(
                    "the migration must have added $column to the row that was already there",
                    hasColumn(raw, "routine_exercises", column),
                )
            }
            assertTrue(
                "the user-stats table the later versions created must exist",
                raw.query("SELECT name FROM sqlite_master WHERE type='table' AND name='user_stats'")
                    .use { it.moveToFirst() },
            )
        } finally {
            opened.close()
            forgetSingleton()
        }
    }

    private fun hasColumn(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String, column: String): Boolean =
        db.query("PRAGMA table_info(`$table`)").use { c ->
            val name = c.getColumnIndex("name")
            var found = false
            while (name >= 0 && c.moveToNext()) if (c.getString(name) == column) found = true
            found
        }

    /** The app keeps one database per process; each test needs a file of its own. */
    private fun forgetSingleton() {
        runCatching {
            AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
        }
    }
}
