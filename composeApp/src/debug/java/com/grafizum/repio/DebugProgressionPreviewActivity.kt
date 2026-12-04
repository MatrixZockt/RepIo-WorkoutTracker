package com.grafizum.repio

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * DEBUG SOURCE SET ONLY - not in any release build.
 *
 * The progression rail as it will ship: the A x C card (A's tinted container, C's hairline rim and
 * lift), 16 dp between cards, the list centred in the rail, and a magnetic snap so a release always
 * lands on a card. Exists to be FELT on a device - a still cannot show a release, and the real
 * screen only appears at the end of a workout that mastered an exercise, which adb cannot provoke.
 *
 * The snap is the same model that was measured in `design/progression-styles-v2.html`: the rail
 * picks the nearest card on release, springs to its centre with the fling's own velocity, and the
 * phone buzzes once when it arrives.
 */
class DebugProgressionPreviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WorkoutTrackerTheme(themeOption = "BEIGE") {
                ProgressionPreview()
            }
        }
    }
}

private data class Offer(val name: String, val why: String)

private val OFFERS = listOf(
    Offer("Pike Push-Up", "Presses overhead — the shoulders take the load."),
    Offer("Decline Push-Up", "Feet raised — more weight through the chest."),
    Offer("Archer Push-Up", "One arm straightens while the other presses."),
    Offer("Pseudo Planche Push-Up", "Hands back by the hips, whole body forward."),
)

private val CARD_SHAPE = RoundedCornerShape(16.dp)
private val CARD_HEIGHT = 126.dp  // total, padding included

/** Gap between the list's top edge and the slot a chosen card lands in. */
private val SLOT = 30.dp

/** Three cards and the two gaps between them: one in the slot, two showing what is next. */
private val LIST_HEIGHT = 410.dp  // 3 x 126 dp cards + 2 x 16 dp gaps
private val CARD_GAP = 16.dp

@Composable
private fun ProgressionPreview() {
    val colors = MaterialTheme.colorScheme
    var selected by remember { mutableStateOf(0) }
    var confirmed by remember { mutableStateOf(0) }

    // A x C: A's tinted field, C's hairline rim; warmed fill, primary rim and lift when chosen.
    val restFill = lerp(colors.surface, colors.surfaceVariant, 0.45f)
    val restRim = lerp(colors.surface, colors.outlineVariant, 0.55f)
    val chosenFill = lerp(colors.surface, colors.primary, 0.10f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Progression",
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
            )
            Text(
                "Not now",
                modifier = Modifier
                    .border(1.dp, restRim, RoundedCornerShape(999.dp))
                    .clickable { }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = colors.primary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        // The exercise you just finished, drawn in the workout screen's own card language: the same
        // level pill and the same set banner. Reading it is optional - it looks like the card you
        // were standing over a minute ago, which is the point.
        Text(
            "YOU ARE HERE",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            color = colors.onSurfaceVariant,
            fontSize = 9.5.sp,
            letterSpacing = 0.9.sp,
            textAlign = TextAlign.Center,
        )
        CurrentExerciseCard(
            name = "Diamond Push-Ups",
            fill = chosenFill,
            rim = restRim,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
        )

        Text(
            "NEXT LEVEL — SWIPE OR TAP",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 2.dp),
            color = colors.onSurfaceVariant,
            fontSize = 9.5.sp,
            letterSpacing = 0.9.sp,
            textAlign = TextAlign.Center,
        )

        // A three-card window, anchored under the caption: the chosen card sits in the top slot and
        // the two below show what is next. A full-height rail would leave either a hole above the
        // first card or a dead band below the last one, which is what "empty" looked like.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(LIST_HEIGHT),
        ) {
            SnapRail(
                offers = OFFERS,
                selected = selected,
                onSelected = { selected = it },
                onSettled = { confirmed = it },
                restFill = restFill,
                restRim = restRim,
                chosenFill = chosenFill,
                modifier = Modifier.fillMaxSize(),
            )
            // a card leaving upward dissolves under the block above instead of colliding with it
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(colors.background, colors.background.copy(alpha = 0f)),
                        ),
                    ),
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Not now",
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, restRim, RoundedCornerShape(999.dp))
                    .clickable { }
                    .padding(vertical = 13.dp),
                color = colors.onSurfaceVariant,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.primary)
                    .clickable { }
                    .padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                JumpArrow(color = colors.onPrimary, replayKey = confirmed)
                Spacer(Modifier.width(6.dp))
                Text(
                    OFFERS[selected].name,
                    color = colors.onPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The workout screen's level card, scaled down: level pill, then the set banner with its rail. */
@Composable
private fun CurrentExerciseCard(
    name: String,
    fill: Color,
    rim: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CARD_SHAPE)
            .background(fill, CARD_SHAPE)
            .border(1.dp, rim, CARD_SHAPE)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Level 7  |  III",
                modifier = Modifier
                    .border(1.dp, colors.primary.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                color = colors.primary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.width(9.dp))
            Text(
                name,
                modifier = Modifier.weight(1f),
                color = colors.onSurface,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.primary),
            )
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Text(
                    "SET 1 OF 3",
                    color = colors.primary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "11",
                        color = colors.onSurface,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1).sp,
                        lineHeight = 26.sp,
                    )
                    Text(
                        "reps",
                        modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                        color = colors.onSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("bodyweight", color = colors.onSurfaceVariant, fontSize = 10.5.sp)
                Text("11 · 11 · 11", color = colors.onSurfaceVariant, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
private fun JumpArrow(color: Color, replayKey: Int) {
    val lift = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }

    LaunchedEffect(replayKey) {
        var start = 0L
        while (true) {
            val now = withFrameMillis { it }
            if (start == 0L) start = now
            val frame = heavyAt((now - start).toFloat())
            if (frame == null) {
                lift.snapTo(0f)
                squash.snapTo(1f)
                break
            }
            lift.snapTo(frame.first)
            squash.snapTo(frame.second)
        }
    }

    Text(
        "↑",
        modifier = Modifier.offset { IntOffset(0, lift.value.roundToInt()) },
        color = color,
        fontSize = 15.sp,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 15.sp,
    )
}

/**
 * Heavy: the same true projectile, but a denser one. 6 px instead of 8, 1700 px/s² instead of 900
 * and a single bounce, so it lands sooner and squashes harder - it reads as weight, not as a hop.
 */
private fun heavyAt(ms: Float): Pair<Float, Float>? {
    if (ms > 620f) return null
    val g = 1700f
    var v = sqrt(2f * g * 6f)
    var start = 0f
    repeat(2) {
        val span = 2f * v / g * 1000f
        val elapsed = ms - start
        if (elapsed >= 0f && elapsed <= span) {
            val d = elapsed / 1000f
            val y = -(v * d - 0.5f * g * d * d)
            val toFloor = span - elapsed
            val sy = if (toFloor < 36f) 0.88f + 0.12f * (toFloor / 36f)
            else 1f + 0.05f * (elapsed / (span * 0.3f)).coerceAtMost(1f)
            return y to sy
        }
        start += span
        v *= 0.45f
    }
    return null
}

/**
 * The rail: cards centred in the viewport, dragged by hand, and pulled to the nearest centre on
 * release with the fling's own velocity — the spinning wheel, then the magnet.
 */
@Composable
private fun SnapRail(
    offers: List<Offer>,
    selected: Int,
    onSelected: (Int) -> Unit,
    onSettled: (Int) -> Unit,
    restFill: Color,
    restRim: Color,
    chosenFill: Color,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val density = LocalDensity.current
    // Every card is the same height, so the geometry is arithmetic instead of measured: a card
    // that has scrolled out of the window was never being re-measured, and its snap point went
    // missing with it.
    val step = with(density) { (CARD_HEIGHT + CARD_GAP).toPx() }
    val slot = with(density) { SLOT.toPx() }
    val last = offers.lastIndex
    val maxOffset = last * step

    fun nearestIndex(scroll: Float): Int = ((scroll + slot) / step).roundToInt().coerceIn(0, last)
    fun targetFor(index: Int): Float = index * step

    // the highlight is a function of where the list is, not of what was tapped: a tap scrolls, and
    // the card becomes the chosen one as it arrives
    LaunchedEffect(Unit) {
        snapshotFlow { offset.value }.collect { onSelected(nearestIndex(it)) }
    }

    fun land(index: Int, flingVelocity: Float) {
        val target = targetFor(index).coerceIn(0f, maxOffset)
        scope.launch {
            offset.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                initialVelocity = -flingVelocity,
            )
            onSettled(index)
        }
    }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                // the cards move by hand, so nothing else stops them painting over the footer
                .clipToBounds()
                .draggable(
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            offset.snapTo((offset.value - delta).coerceIn(0f, maxOffset))
                        }
                    },
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity -> land(nearestIndex(offset.value), velocity) },
                )

        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // unbounded: the column is taller than the window on purpose, and a Column
                    // measured inside the window hands its later children zero height - which is
                    // why the fourth card never appeared
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .offset { IntOffset(0, -offset.value.roundToInt()) },
            ) {
                Spacer(Modifier.height(SLOT))
                offers.forEachIndexed { index, offer ->
                    val isChosen = index == selected
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            // the last 22 dp are the tick track's own lane, so it never sits on a card
                            .padding(start = 4.dp, end = 22.dp)
                            .height(CARD_HEIGHT)
                            .then(
                                if (isChosen) {
                                    Modifier
                                        .shadow(
                                            elevation = 7.dp,
                                            shape = CARD_SHAPE,
                                            ambientColor = Color.Black.copy(alpha = 0.35f),
                                            spotColor = Color.Black.copy(alpha = 0.35f),
                                        )
                                        .background(chosenFill, CARD_SHAPE)
                                } else {
                                    Modifier.background(restFill, CARD_SHAPE)
                                },
                            )
                            .border(1.dp, if (isChosen) MaterialTheme.colorScheme.primary else restRim, CARD_SHAPE)
                            // a direct tap gesture, not clickable: the theme installs its own
                            // LocalIndication and clickable's press cycle never completes under it
                            .pointerInput(index) { detectTapGestures { land(index, 0f) } }
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                    ) {
                        Text(
                            "RECOMMENDED · HARDER",
                            color = MaterialTheme.colorScheme.primary.copy(alpha = if (isChosen) 1f else 0f),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp,
                        )
                        Text(
                            offer.name,
                            modifier = Modifier.padding(top = 3.dp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isChosen) 1f else 0.42f),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            offer.why,
                            modifier = Modifier.padding(top = 3.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isChosen) 1f else 0.35f),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (index != last) Spacer(Modifier.height(CARD_GAP))
                }
            }
        }

        SelectionTrack(
            count = offers.size,
            selected = selected,
            modifier = Modifier.padding(end = 4.dp, start = 2.dp),
        )
    }
}

@Composable
private fun SelectionTrack(count: Int, selected: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .width(3.dp)
            .height(84.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.outlineVariant),
    ) {
        val step = 84.dp / count
        Box(
            modifier = Modifier
                .offset(y = step * selected)
                .width(3.dp)
                .height(step * 0.6f)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.primary),
        )
    }
}
