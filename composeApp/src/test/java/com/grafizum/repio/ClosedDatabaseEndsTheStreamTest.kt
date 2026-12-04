package com.grafizum.repio

import com.grafizum.repio.data.endingWhenTheDatabaseCloses
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * A CLOSED DATABASE ENDS THE STREAM; IT DOES NOT THROW INTO THE MAIN THREAD.
 *
 * Found by an app-wide audit rather than by a test looking for it: the suite failed on
 * `NewExerciseLevelEditTest` with `UncaughtExceptionsBeforeTest`, and the exception underneath
 * belonged to a different test — `IllegalStateException: Cannot perform this operation because the
 * connection pool has been closed`, thrown out of Room's read in the collector the view model
 * starts with `stateIn(viewModelScope, WhileSubscribed(5000))`. `viewModelScope` installs no
 * handler, so one test's `@After` closing its in-memory database while that five-second
 * subscription timeout was still running threw on the main thread, and the next test inherited the
 * crash. On a device the same race is a crash at shutdown.
 *
 * The rule is tested here as a rule, with flows that throw the exact failure, because a real
 * closed Room database cannot reproduce it reliably: closing one usually CANCELS the collector
 * instead of throwing into it, so a Room-based case would pass with or without the fix.
 */
class ClosedDatabaseEndsTheStreamTest {

    /** The real message, as it arrived in the audit's stack trace. */
    private val closedPool = IllegalStateException(
        "Cannot perform this operation because the connection pool has been closed."
    )

    @Test
    fun theClosedPoolFailureEndsTheStreamAfterWhatItAlreadyEmitted() {
        val source = flow {
            emit(listOf("kept"))
            throw closedPool
        }
        val seen = runBlocking { source.endingWhenTheDatabaseCloses().toList() }
        assertEquals(
            "a closed pool must end the stream, keeping the emissions before it",
            listOf(listOf("kept")),
            seen,
        )
    }

    /**
     * The half that must NOT change: every other failure still reaches the collector. Without this
     * case a blanket `catch { }` would pass the one above and quietly swallow a real query error.
     */
    @Test
    fun anyOtherFailureStillReachesTheCollector() {
        val source = flow<List<String>> {
            throw IllegalStateException("no such column: exercise_name")
        }
        try {
            runBlocking { source.endingWhenTheDatabaseCloses().toList() }
            fail("a real query failure must not be swallowed")
        } catch (expected: IllegalStateException) {
            assertTrue(
                "the original failure must arrive unchanged, got: ${expected.message}",
                expected.message.orEmpty().contains("no such column"),
            )
        }
    }

    /** A healthy stream is untouched. */
    @Test
    fun aHealthyStreamIsUnchanged() {
        val seen = runBlocking { flowOf(listOf("a", "b")).endingWhenTheDatabaseCloses().toList() }
        assertEquals(listOf(listOf("a", "b")), seen)
    }
}
