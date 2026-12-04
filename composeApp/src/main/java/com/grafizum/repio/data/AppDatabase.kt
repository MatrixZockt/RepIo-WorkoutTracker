package com.grafizum.repio.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RoutineDayEntity::class,
        RoutineExerciseEntity::class,
        LoggedSetEntity::class,
        UserStatsEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun workoutDao(): WorkoutDao

    companion object {
        /**
         * NO FILE IS EVER THROWN AWAY TO OPEN THIS DATABASE.
         *
         * This used to end in `.fallbackToDestructiveMigration(dropAllTables = true)`, and the
         * manifest sets `android:allowBackup="false"` with no export anywhere in the app, so the
         * database on the phone is the ONLY copy of somebody's training history. That line meant
         * two ways to lose it, both silent, both on an ordinary update:
         *
         *  - a schema change shipped without its migration (add a column, bump the version, forget
         *    the ALTER) - the next launch finds a file it cannot convert, deletes every table and
         *    opens empty. No dialog, no error, no undo;
         *  - a file older than the oldest migration. The chain used to start at 5, so a phone that
         *    had not updated since version 4 had no path at all and hit the same wipe.
         *
         * Found by the owner asking, in as many words, that updating must not delete progress
         * (task_075i565v3y4i5n2w4428093n). The fallback is gone: an unconvertible file now throws
         * instead, which leaves the file on disk for a fixed build to convert, and
         * DatabaseMigrationsReachTheCurrentVersionTest fails the build when a version is bumped
         * without the migration that carries it - so the mistake is caught here, not by a user
         * losing a year of sets.
         *
         * The old hops were reconstructed from this repository's own history rather than guessed:
         * `WorkoutEntities.kt` at 6278224 (database 1) had no `targetIntensity`, `restSeconds` or
         * `transitionRestSeconds` on `routine_exercises`; 5d9a882 (database 4) has all three;
         * b4efdd7 (database 5) adds `targetWeightKg`; 75e9d4f (database 6) adds `tempo`. Versions
         * 2 and 3 were never in the history, but a file claiming them is treated exactly like a
         * version-1 one, so no install can be stranded on a number nobody wrote down.
         */
        const val OLDEST_READABLE_VERSION = 1

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** v5 -> v6: adds the per-exercise tempo cue column (training style). */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN tempo TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * v6 -> v7: adds the cached overall-level row (see [UserStatsEntity] and
         * [OverallLevelCalculator]). Created empty: the first recomputation fills it
         * in, and an empty table reads as "not enough exercises yet", which is the
         * right answer for an upgrade that has not recomputed yet.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS user_stats (" +
                        "id INTEGER NOT NULL PRIMARY KEY, " +
                        "overallStrengthLevel REAL, " +
                        "overallLevelReady INTEGER NOT NULL, " +
                        "overallLevelLastComputed INTEGER NOT NULL, " +
                        "exercisesCountForLevel INTEGER NOT NULL)"
                )
            }
        }

        /**
         * v7 -> v8: adds the per-exercise level-lock column (see
         * [RoutineExerciseEntity.locked]). Everything starts unlocked; the flag
         * is only ever set by the user from the workout card's lock icon.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE routine_exercises ADD COLUMN locked INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * True when [table] already carries [column].
         *
         * The hops below run against files whose exact shape was never recorded (no schema export
         * was kept), so each column is added only when it is actually missing. A file caught
         * half-way through an older change - one column added, the next not - still lands on the
         * version-4 shape instead of failing validation and leaving the app unable to open.
         */
        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean =
            db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val name = cursor.getColumnIndex("name")
                var found = false
                while (name >= 0 && cursor.moveToNext()) {
                    if (cursor.getString(name) == column) found = true
                }
                found
            }

        /**
         * Everything older than 4 walked up to 4: the three columns the version-4 shape gained on
         * `routine_exercises`. Each is NOT NULL with the default the entity declared at the time,
         * so an existing row keeps its sets, reps and video and simply reads an empty intensity
         * and the 60/90 second rests - never a dropped row.
         */
        private fun upToVersion4(from: Int) = object : Migration(from, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "routine_exercises", "targetIntensity")) {
                    db.execSQL("ALTER TABLE routine_exercises ADD COLUMN targetIntensity TEXT NOT NULL DEFAULT ''")
                }
                if (!hasColumn(db, "routine_exercises", "restSeconds")) {
                    db.execSQL("ALTER TABLE routine_exercises ADD COLUMN restSeconds INTEGER NOT NULL DEFAULT 60")
                }
                if (!hasColumn(db, "routine_exercises", "transitionRestSeconds")) {
                    db.execSQL("ALTER TABLE routine_exercises ADD COLUMN transitionRestSeconds INTEGER NOT NULL DEFAULT 90")
                }
            }
        }

        /** v1 -> v4, for the file that predates every rest and intensity column. */
        val MIGRATION_1_4 = upToVersion4(1)

        /**
         * v2 and v3 are treated exactly like v1.
         *
         * No commit here ever declared them, so either they were never released or they were a
         * version-1 file under a different number. The column check above answers both, and it can
         * only ever ADD a column that is missing - it cannot drop a row.
         */
        val MIGRATION_2_4 = upToVersion4(2)
        val MIGRATION_3_4 = upToVersion4(3)

        /** v4 -> v5: the per-exercise load, the column that made a prescription say kilos. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "routine_exercises", "targetWeightKg")) {
                    db.execSQL("ALTER TABLE routine_exercises ADD COLUMN targetWeightKg REAL NOT NULL DEFAULT 0.0")
                }
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "workout_tracker_db"
                )
                // Every hop from the oldest file anyone can still have (1) to the current shape.
                // No destructive fallback: see the note on OLDEST_READABLE_VERSION.
                .addMigrations(
                    MIGRATION_1_4,
                    MIGRATION_2_4,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                )
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}