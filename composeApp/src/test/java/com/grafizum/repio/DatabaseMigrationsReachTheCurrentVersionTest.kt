package com.grafizum.repio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * EVERY DATABASE VERSION THE APP SHIPS MUST BE REACHABLE FROM EVERY OLDER ONE.
 *
 * This is the alarm for the failure that has no other symptom: add a column, bump
 * `@Database(version = N)`, forget the ALTER, ship. The app then meets a file it cannot convert -
 * and until 2026-12-04 the builder answered that with `fallbackToDestructiveMigration`, which
 * deleted every table and opened empty. The owner asked for exactly this guarantee (dashboard
 * task_075i565v3y4i5n2w4428093n): updating must not delete progress.
 *
 * Room only discovers a missing hop at runtime, on a real phone, with the user's data at stake, so
 * the rule is checked against the source here instead - the same way the progression guard checks
 * the drawing it cannot render. Three things are pinned:
 *
 *  1. no destructive fallback in the code (the comment explaining why it was removed may say the
 *     words, so comments are stripped first - the guard must not pass on prose);
 *  2. walking the `MIGRATION_a_b` names from [OLDEST] reaches the declared version, one hop at a
 *     time, never backwards;
 *  3. every hop that exists is actually wired into the builder - a migration that is declared but
 *     not passed to `addMigrations` is the same bug with a friendlier diff.
 *
 * The behavioural half - an old file really opening with its rows intact - is
 * [OldDatabaseSurvivesTheUpdateTest], because that needs a real SQLite file.
 */
class DatabaseMigrationsReachTheCurrentVersionTest {

    private val source = File("src/main/java/com/grafizum/repio/data/AppDatabase.kt").readText()

    /** The source without comments: a rule about code must not be satisfied by a sentence. */
    private val code = source
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .replace(Regex("//[^\\n]*"), "")

    private val currentVersion: Int =
        Regex("@Database\\([\\s\\S]*?version\\s*=\\s*(\\d+)").find(source)?.groupValues?.get(1)?.toInt()
            ?: error("AppDatabase.kt must declare @Database(version = N)")

    private val oldestReadable: Int =
        Regex("OLDEST_READABLE_VERSION\\s*=\\s*(\\d+)").find(source)?.groupValues?.get(1)?.toInt()
            ?: error("AppDatabase.kt must declare OLDEST_READABLE_VERSION")

    /** a -> b for every declared `MIGRATION_a_b`. */
    private val hops: Map<Int, Int> = Regex("MIGRATION_(\\d+)_(\\d+)")
        .findAll(source)
        .associate { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

    @Test
    fun theDatabaseIsNeverOpenedByDeletingIt() {
        assertFalse(
            "no destructive fallback: a file that cannot be converted must be kept, not deleted " +
                "(see OLDEST_READABLE_VERSION in AppDatabase.kt)",
            code.contains("fallbackToDestructiveMigration"),
        )
        assertFalse(
            "and nothing else in the app may drop the tables either",
            code.contains("dropAllTables"),
        )
    }

    @Test
    fun everyOlderFileCanWalkUpToTheCurrentVersion() {
        var version = oldestReadable
        val walked = mutableListOf(version)
        while (version < currentVersion) {
            val next = hops[version]
            assertNotNull(
                "database version $version has no MIGRATION_${version}_x: a phone still on it can " +
                    "never open the current file. Walked so far: " + walked.joinToString(" -> "),
                next,
            )
            assertTrue(
                "MIGRATION_${version}_${next} must move forwards, not backwards",
                next!! > version,
            )
            version = next
            walked += version
            assertTrue("the chain loops at $version", walked.size <= currentVersion + 1)
        }
        assertTrue(
            "the walk must end exactly on the declared version, got $version of $currentVersion",
            version == currentVersion,
        )
    }

    @Test
    fun everyDeclaredHopIsWiredIntoTheBuilder() {
        val builder = code.substringAfter(".addMigrations(", "").substringBefore(")")
        assertTrue("the builder must add migrations at all", builder.isNotBlank())
        hops.forEach { (from, to) ->
            assertTrue(
                "MIGRATION_${from}_$to is declared but never added to the builder, so Room will " +
                    "never use it",
                builder.contains("MIGRATION_${from}_$to"),
            )
        }
    }

    /** A version older than the oldest readable one is a programming error, not a silent wipe. */
    @Test
    fun theOldestReadableVersionIsTheOneTheChainStartsAt() {
        if (oldestReadable > 1) {
            fail(
                "OLDEST_READABLE_VERSION is $oldestReadable: a file older than it has no path and " +
                    "the app now refuses to open instead of converting. Only raise this when that " +
                    "is a decision, not a convenience.",
            )
        }
    }
}
