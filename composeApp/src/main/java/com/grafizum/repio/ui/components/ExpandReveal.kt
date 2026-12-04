package com.grafizum.repio.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize

/**
 * WHAT AN "EXTEND" TAP LOOKS LIKE - the app's one reveal animation.
 *
 * Owner, 2026-11-21: *"for general buttons that extend something I don't want it to simply appear
 * I wanted to give it a small animation ... a very slight animation which is not really
 * understandable for the human but still gives a premium feeling - like a simple ease in ease out
 * should be enough"*.
 *
 * So: 200ms on FastOutSlowIn - the curve every other transition in the app already uses - with the
 * panel fading in while it grows from its own TOP edge, so the block under it is pushed down
 * instead of the new text landing on top of it. Short enough that nobody would call it an
 * animation; long enough that the tap has an answer.
 *
 * Used by every collapsible that had none - the "why we ask" block and the Settings guide cards.
 */
private const val EXPAND_MS = 200

@Composable
internal fun ExpandReveal(visible: Boolean, content: @Composable () -> Unit) {
    val fade = tween<Float>(durationMillis = EXPAND_MS, easing = FastOutSlowInEasing)
    val size = tween<IntSize>(durationMillis = EXPAND_MS, easing = FastOutSlowInEasing)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(fade) + expandVertically(size, expandFrom = Alignment.Top),
        exit = fadeOut(fade) + shrinkVertically(size, shrinkTowards = Alignment.Top)
    ) { content() }
}
