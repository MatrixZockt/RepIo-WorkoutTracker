package com.grafizum.repio.util

import android.app.Activity
import android.util.Log
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.tasks.await

/**
 * Google Play's in-app review prompt, asked once, after the third completed workout.
 *
 * WHY ONCE AND AFTER THREE WORKOUTS. A review asked before the user has trained has
 * nothing to review, and Play's own quota means a second ask inside the same stretch
 * would draw nothing anyway; the third finished day is the first point where the level
 * system has actually done something for them (three days of progression, a summary, a
 * streak). The ask happens where the day ends, so the summary is on screen when the Play
 * card opens.
 *
 * WHAT THIS IS NOT: a fake five-star dialog. `launchReviewFlow` is Play's own sheet - the
 * user can rate, write, or leave without rating, and the app is never told which. So the
 * only thing stored is THAT it was asked ([ASKED_PREF_KEY]), never the answer: nothing
 * here can be gated on a good rating, and nothing pretends to know one.
 *
 * Everything is best-effort. A build installed with adb is not owned by Play, Play may
 * not be installed at all, and the flow can fail for reasons that are none of the app's
 * business - every one of those ends the ask silently, because a review prompt that
 * crashes the summary screen is worse than no prompt.
 */
object InAppReview {

    private const val TAG = "InAppReview"

    /** The third completed workout is the first one worth asking about. */
    const val PROMPT_AFTER_WORKOUTS = 3

    /** Set once the Play flow has been shown, so the ask happens once and only once. */
    const val ASKED_PREF_KEY = "in_app_review_asked"

    /**
     * Runs Play's review flow. Suspends until the sheet is dismissed, and returns quietly
     * on every failure - including a device where Play cannot answer at all.
     */
    suspend fun request(activity: Activity) {
        try {
            val manager = ReviewManagerFactory.create(activity)
            val info = manager.requestReviewFlow().await()
            manager.launchReviewFlow(activity, info).await()
            Log.i(TAG, "Review flow finished.")
        } catch (exception: Exception) {
            // Not owned by Play, Play missing, task failed: nothing to show and nothing to do.
            Log.i(TAG, "Review flow skipped: ${exception.javaClass.simpleName}: ${exception.message}")
        }
    }
}
