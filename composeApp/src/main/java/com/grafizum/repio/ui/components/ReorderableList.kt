package com.grafizum.repio.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * One row of a [ReorderableList]: an id the caller persists against, the label the handle
 * announces, and the quiet second line under it.
 */
data class ReorderableRow(
    val id: Long,
    val label: String,
    val detail: String = ""
)

/**
 * The words the list speaks. Supplied by the host so the component can be driven from a preview
 * harness without a resource lookup.
 */
data class ReorderableStrings(
    val listLabel: String = "Reorder exercises",
    val instructions: String =
        "Press Space or Enter to pick it up, arrow keys to move it, Space or Enter to drop it, " +
            "Escape to put it back. Drag the grip to move it with a finger.",
    val pickedUp: String = "Picked up %1\$s. Position %2\$d of %3\$d. " +
        "Use the arrow keys to move, Space to drop, Escape to cancel.",
    val moved: String = "Moved to position %1\$d of %2\$d.",
    val dropped: String = "Dropped %1\$s at position %2\$d of %3\$d.",
    val cancelled: String = "Cancelled. %1\$s stayed at position %2\$d of %3\$d.",
    val firstPosition: String = "Already at the first position.",
    val lastPosition: String = "Already at the last position.",
    val pickedUpState: String = "Picked up",
    val restState: String = "Not picked up"
)

private val ROW_HEIGHT = 76.dp
private val ROW_GAP = 12.dp
private val GRIP_SIZE = 44.dp
private val NUDGE = 8.dp
private val EDGE_MARGIN = 64.dp

/** The first tenth of the band does nothing, so a finger passing through it does not scroll. */
private const val AUTOSCROLL_DEADZONE = 0.12f
private val GAP_LINE_HEIGHT = 2.dp

/** 250 ms, transform only, and it must not overshoot: a reorder that bounces reads as a mistake. */
private val ROW_EASE = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** 150 ms ease-out for the gap line; it glides, it does not travel. */
private val GAP_LINE_EASE = LinearOutSlowInEasing

/** One row's placement animation. */
private class RowMotion {
    val anim = Animatable(0f)

    /**
     * Until this instant the row is in flight. A retarget while it is set starts immediately: a
     * delay on a moving row stops it mid-air, and a fast drag queues those stops up.
     */
    var animatingUntil: Long = 0L

    /** The commit epoch this row has already snapped for. */
    var seenEpoch: Int = -1

    /** Whether the handle held focus on the previous frame, so losing it is a real move away. */
    var shownFocus: Boolean = false
}

/**
 * A list you reorder by lifting a row out of it.
 *
 * The held row leaves the arrangement, every row under it closes the space up, and the gap at the
 * pointer opens by NUDGING the rows on either side away from it - nearest pair first, each further
 * pair later and by less. The held row is painted from the pointer with no transition of its own,
 * so it never trails the finger. Holding it inside the top or bottom band scrolls the list under
 * the finger, which is the difference between "professional drag and drop" and a drag that stalls
 * at the edge of the screen.
 *
 * ## Why it is built this way
 *
 * - **Equal-height rows, measured once.** The slot distance is a constant derived from [ROW_HEIGHT]
 *   and [ROW_GAP], so no frame of the drag reads layout between its writes.
 * - **Only the grip lifts.** Every row is also a button, so a tap picks it up for a keyboard or
 *   TalkBack user; the list still scrolls over the rest of the row, because the drag lives on a
 *   44 dp grip rather than on the row. A `touch-action: none` equivalent on the whole row would
 *   strand the page on a phone.
 * - **The gap is a nudge, not an empty slot.** Nothing holds a full row of blank space: rows shift
 *   by one slot each, and the 8 px parting is what says "here".
 * - **The array is not touched mid-drag.** Rows are translated and the order is committed once on
 *   release, so the row under the pointer never swaps its own box mid-gesture.
 * - **Reduced motion.** With the system animator scale off, rows jump to their slots, only the pair
 *   beside the gap parts (by 8 px, in place, no delay), the line only fades, and the held row still
 *   follows the pointer - the gesture is the feature, the easing is the decoration.
 *
 * @param rows the rows in their committed order. The list keeps its own copy while a drag is in
 *   progress and syncs back whenever the caller's ids change.
 * @param onReorder called once, after the drop has landed, with the ids in their new order.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun ReorderableList(
    rows: List<ReorderableRow>,
    modifier: Modifier = Modifier,
    strings: ReorderableStrings = ReorderableStrings(),
    onReorder: (List<Long>) -> Unit = {}
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val rowDistance = with(density) { (ROW_HEIGHT + ROW_GAP).toPx() }
    val rowGap = with(density) { ROW_GAP.toPx() }
    val nudgeUnit = with(density) { NUDGE.toPx() }
    val edgeMargin = with(density) { EDGE_MARGIN.toPx() }

    val animationsOff = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }

    val scrollState = rememberScrollState()
    var viewportHeight by remember { mutableIntStateOf(0) }

    // THE COMMITTED ORDER. It only changes on a drop, never while a row is being dragged.
    val incomingIds = rows.map { it.id }
    var order by remember { mutableStateOf(incomingIds) }
    var liftedId by remember { mutableStateOf<Long?>(null) }
    var pickedUpId by remember { mutableStateOf<Long?>(null) }
    var gap by remember { mutableIntStateOf(0) }
    var settling by remember { mutableStateOf(false) }
    var settleOffset by remember { mutableStateOf(0f) }
    var commitEpoch by remember { mutableIntStateOf(0) }

    // Pointer-drag geometry. `pointerAnchor` is the finger's content Y at lift; the pointer's
    // current content Y is `pointerAnchor + dragDelta`, which is where the held row follows from.
    var dragDelta by remember { mutableStateOf(0f) }
    var pointerAnchor by remember { mutableStateOf(0f) }
    var scrollAtLift by remember { mutableIntStateOf(0) }
    var pointerViewportY by remember { mutableStateOf(Float.NaN) }

    var announcement by remember { mutableStateOf("") }

    val focusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val motions = remember { mutableMapOf<Long, RowMotion>() }

    val byId = rows.associateBy { it.id }
    val visibleOrder = order.filter { byId.containsKey(it) }.ifEmpty { incomingIds }
    val liftedIndex = liftedId?.let { visibleOrder.indexOf(it) } ?: -1
    val lifting = liftedId != null

    // THE CALLER'S ORDER WINS WHENEVER NO GESTURE IS RUNNING. A row that arrived from the database
    // mid-drag must not renumber the drag, and a committed drop has already made the two agree.
    LaunchedEffect(incomingIds, lifting) {
        if (!lifting) order = incomingIds
    }

    // ---- geometry -------------------------------------------------------------------------

    /** Where the row would sit after a drop at [gap]; the arithmetic itself is tested. */
    fun slotIndex(index: Int): Int =
        ReorderPlacement.slotIndex(index, liftedIndex, gap)

    fun slotStepsFromGap(index: Int): Int =
        ReorderPlacement.stepsFromGap(index, liftedIndex, gap)

    /**
     * The row's translation from the slot it is laid out in. Reduced motion only parts the pair
     * beside the gap, and it does so in place.
     */
    fun targetFor(index: Int): Float {
        if (!lifting) return 0f
        if (animationsOff && slotStepsFromGap(index) > 0) {
            return (slotIndex(index) * rowDistance) - (index * rowDistance)
        }
        return ReorderPlacement.translationPx(
            index = index,
            liftedIndex = liftedIndex,
            gap = gap,
            rowDistance = rowDistance,
            nudgeUnit = nudgeUnit
        )
    }

    /** The held row's translation: the pointer while dragging, the gap slot on a keyboard move. */
    val liftedTranslation: Float = when {
        liftedIndex < 0 -> 0f
        settling -> settleOffset
        pickedUpId != null -> (gap * rowDistance) - (liftedIndex * rowDistance)
        else -> dragDelta + (scrollState.value - scrollAtLift)
    }

    // ---- the gap line ---------------------------------------------------------------------

    // Content coordinates minus the scroll, because the line is painted in the viewport's frame.
    val gapLineY = if (lifting) {
        gap * rowDistance - scrollState.value - rowGap / 2f
    } else {
        0f
    }
    val animatedLineY by animateFloatAsState(
        targetValue = gapLineY,
        animationSpec = tween(
            durationMillis = if (animationsOff) 0 else 150,
            easing = GAP_LINE_EASE
        ),
        label = "gapLineY"
    )
    // It fades in at the first gap instead of gliding in from the top of the list.
    val lineAlpha by animateFloatAsState(
        targetValue = if (lifting) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsOff) 0 else 150),
        label = "gapLineAlpha"
    )

    // ---- edge auto-scroll -----------------------------------------------------------------

    LaunchedEffect(lifting) {
        if (!lifting) return@LaunchedEffect
        while (isActive) {
            val height = viewportHeight
            val pointerY = pointerViewportY
            if (height > 0 && !pointerY.isNaN()) {
                // A SMALL DEAD ZONE, so entering the band is a decision rather than a twitch: the
                // first tenth of the band does nothing, and the ramp starts above it.
                val rawDepth = when {
                    pointerY < edgeMargin -> -((edgeMargin - pointerY) / edgeMargin)
                    pointerY > height - edgeMargin ->
                        (pointerY - (height - edgeMargin)) / edgeMargin
                    else -> 0f
                }
                val depth = when {
                    rawDepth < 0f ->
                        -((-rawDepth - AUTOSCROLL_DEADZONE).coerceIn(0f, 1f - AUTOSCROLL_DEADZONE) /
                            (1f - AUTOSCROLL_DEADZONE))
                    rawDepth > 0f ->
                        (rawDepth - AUTOSCROLL_DEADZONE).coerceIn(0f, 1f - AUTOSCROLL_DEADZONE) /
                            (1f - AUTOSCROLL_DEADZONE)
                    else -> 0f
                }
                // Nothing at an end: a band that scrolls a list already at its top reads as the
                // list being dragged with the finger.
                val allowed = when {
                    depth < 0f -> scrollState.canScrollBackward
                    depth > 0f -> scrollState.canScrollForward
                    else -> false
                }
                if (depth != 0f && allowed) {
                    // Squared in depth, capped at one viewport per 32 ticks: a finger a tenth of
                    // the way into the band asks for a hundredth of the speed, not a tenth.
                    val maxSpeed = height / 32f
                    scrollState.dispatchRawDelta(maxSpeed * depth * kotlin.math.abs(depth))
                    // AND THE GAP MOVES WITH THE LIST. A finger held still at the border sends no
                    // further pointer events, so without this the list would glide while the gap
                    // stayed at the slot it had when the finger arrived - the row would land
                    // somewhere along the way instead of where the user is holding it.
                    val heldIndex = liftedIndex
                    if (heldIndex >= 0) {
                        val translation = dragDelta + (scrollState.value - scrollAtLift)
                        gap = ReorderPlacement.gapAt(
                            liftedIndex = heldIndex,
                            translationPx = translation,
                            rowDistance = rowDistance,
                            closedSize = (visibleOrder.size - 1).coerceAtLeast(0)
                        )
                    }
                }
            }
            delay(16)
        }
    }

    // ---- committing -----------------------------------------------------------------------

    fun resetGesture() {
        liftedId = null
        pickedUpId = null
        settling = false
        settleOffset = 0f
        dragDelta = 0f
        pointerViewportY = Float.NaN
        scrollAtLift = 0
        commitEpoch++
    }

    fun commit() {
        val id = liftedId ?: return
        val from = visibleOrder.indexOf(id)
        if (from < 0) {
            resetGesture()
            return
        }
        val next = visibleOrder.toMutableList().apply {
            val row = removeAt(from)
            add(gap.coerceIn(0, size), row)
        }
        // The array and the transforms are cleared in one snapshot, so nothing visibly moves: every
        // row is already painted exactly where its new slot puts it.
        order = next
        resetGesture()
        onReorder(next)
    }

    fun settleTo(start: Float, target: Float, thenCommit: Boolean) {
        if (animationsOff) {
            if (thenCommit) commit() else resetGesture()
            return
        }
        settleOffset = start
        settling = true
        val animation = Animatable(start)
        scope.launch {
            animation.animateTo(target, tween(durationMillis = 250, easing = ROW_EASE)) {
                settleOffset = value
            }
            if (thenCommit) commit() else resetGesture()
        }
    }

    fun drop() {
        val id = liftedId ?: return
        val index = visibleOrder.indexOf(id)
        if (index < 0) {
            commit()
            return
        }
        // From where the row is NOW, not from the last frame composition saw: the pointer event
        // that dropped it has already moved the finger.
        val start = if (pickedUpId != null) {
            (gap * rowDistance) - (index * rowDistance)
        } else {
            dragDelta + (scrollState.value - scrollAtLift)
        }
        // The glide stops at the drop: a row landing in its slot while the list keeps scrolling
        // under it would be the row arriving somewhere else.
        pointerViewportY = Float.NaN
        settleTo(start, (gap * rowDistance) - (index * rowDistance), thenCommit = true)
    }

    fun cancelDrop() {
        val id = liftedId ?: return
        val label = byId[id]?.label.orEmpty()
        val position = visibleOrder.indexOf(id) + 1
        val total = visibleOrder.size
        val start = if (pickedUpId != null) {
            (gap * rowDistance) - (visibleOrder.indexOf(id) * rowDistance)
        } else {
            dragDelta + (scrollState.value - scrollAtLift)
        }
        pointerViewportY = Float.NaN
        settleTo(start, 0f, thenCommit = false)
        announcement = strings.cancelled.format(label, position, total)
    }

    // ---- keyboard -------------------------------------------------------------------------

    fun pickUp(id: Long) {
        if (settling) return
        val index = visibleOrder.indexOf(id)
        if (index < 0) return
        liftedId = id
        pickedUpId = id
        gap = index.coerceIn(0, (visibleOrder.size - 1).coerceAtLeast(0))
        dragDelta = 0f
        pointerViewportY = Float.NaN
        announcement = strings.pickedUp.format(
            byId[id]?.label.orEmpty(),
            gap + 1,
            visibleOrder.size
        )
        scope.launch {
            delay(16)
            focusRequesters[id]?.requestFocus()
        }
    }

    fun moveBy(steps: Int) {
        val id = pickedUpId ?: return
        val next = (gap + steps).coerceIn(0, visibleOrder.size - 1)
        if (next == gap) {
            announcement = if (steps < 0) strings.firstPosition else strings.lastPosition
            return
        }
        gap = next
        announcement = strings.moved.format(gap + 1, visibleOrder.size)
        scope.launch {
            delay(8)
            focusRequesters[id]?.requestFocus()
        }
    }

    fun keyboardDrop() {
        val id = pickedUpId ?: return
        val label = byId[id]?.label.orEmpty()
        val position = gap + 1
        val total = visibleOrder.size
        // Keyboard moves jump without animating: they repeat too often, and the ring and the
        // announcement already say where the row went.
        commit()
        announcement = strings.dropped.format(label, position, total)
    }

    // ---- rows -----------------------------------------------------------------------------

    // The card's own round, shared by the shape, the rim and the shadow so the three agree.
    val rowShape = RoundedCornerShape(16.dp)
    // A held card is lit from above, not cut out of the page: the shadow is the surface's own
    // colour at low alpha rather than a black blur, which is what made it read as a sticker.
    val shadowTint = MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { viewportHeight = it.height }
            // THE GESTURE LIVES HERE, ON THE SURFACE THAT DOES NOT MOVE.
            //
            // It used to live on the grip inside the row, and that was wrong in a way only a
            // finger finds: Compose reports a pointer in the coordinate space of the node that
            // received it, and the row is translated by exactly the distance the finger has
            // travelled. The two cancel, so the row chased the finger at half rate and stopped
            // short - measured on the S22 as a lift that sat 740 px below the finger at the end of
            // a 1560 px drag. Reading the finger in the list's own space and hit-testing the grip
            // from the press position makes the travel absolute again.
            //
            // Rows are equal height, so the row under a press is one division, no layout read.
            .pointerInput(visibleOrder.size) {
                detectReorderDrag(
                    touchSlopPx = with(density) { 10.dp.toPx() },
                    mouseSlopPx = 3f,
                    gripWidthPx = with(density) { (GRIP_SIZE + 8.dp).toPx() },
                    rowCount = { visibleOrder.size },
                    rowDistancePx = rowDistance,
                    scrollOffset = { scrollState.value },
                    onLift = { index, pressY ->
                        if (settling) return@detectReorderDrag
                        val id = visibleOrder.getOrNull(index) ?: return@detectReorderDrag
                        liftedId = id
                        pickedUpId = null
                        gap = index.coerceIn(0, (visibleOrder.size - 1).coerceAtLeast(0))
                        dragDelta = 0f
                        scrollAtLift = scrollState.value
                        // The finger's own Y on the surface; the held row is placed from this and
                        // the scroll that happens under it, never from its own box.
                        pointerAnchor = pressY
                        pointerViewportY = pressY
                    },
                    onDrag = { totalY ->
                        val id = liftedId ?: return@detectReorderDrag
                        dragDelta = totalY
                        pointerViewportY = pointerAnchor + totalY
                        val i = visibleOrder.indexOf(id)
                        if (i >= 0) {
                            gap = ReorderPlacement.gapAt(
                                liftedIndex = i,
                                translationPx = totalY + (scrollState.value - scrollAtLift),
                                rowDistance = rowDistance,
                                closedSize = (visibleOrder.size - 1).coerceAtLeast(0)
                            )
                        }
                    },
                    onRelease = { moved ->
                        val id = liftedId ?: return@detectReorderDrag
                        if (moved) {
                            announcement = strings.dropped.format(
                                byId[id]?.label.orEmpty(),
                                gap + 1,
                                visibleOrder.size
                            )
                            drop()
                        } else {
                            // A press that never crossed the slop is a click on the row.
                            cancelDrop()
                        }
                    },
                    onCancel = { if (liftedId != null) cancelDrop() }
                )
            }
    ) {
        // THE GAP, DRAWN UNDER THE LIST. Two pixels, centered in the gap, gliding 150 ms.
        //
        // It used to be painted AFTER the rows, which put it on top of the held card: a line
        // straight through the thing being dragged, so the card looked cut in half over the gap.
        // Behind the rows it can only ever show through the empty space it marks, and the held
        // card covers it while it passes - which is also what a line under a lifted card means.
        if (lineAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .offset { IntOffset(0, animatedLineY.roundToInt()) }
                    .height(GAP_LINE_HEIGHT)
                    .graphicsLayer { alpha = lineAlpha }
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp))
                    .semantics { invisibleToUser() }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                // THE VIEWPORT HEIGHT IS MEASURED ON THE BOX ABOVE, NOT HERE. This node is the
                // scrolling CONTENT, so its height is the whole list (about 2400 px for ten
                // rows) - and the bottom band, computed from it, sat below the screen, which is
                // exactly why dragging down never scrolled. See the Box.
                // THE LIST CARRIES THE NAME, not the wrapper: the wrapper is a generic box and
                // nothing would be announced for it.
                .semantics { contentDescription = strings.listLabel }
                .padding(vertical = 4.dp)
        ) {
            visibleOrder.forEachIndexed { index, id ->
                val row = byId[id] ?: return@forEachIndexed
                val motion = motions.getOrPut(id) { RowMotion() }
                val isLifted = id == liftedId
                val isPickedUp = id == pickedUpId
                val position = when {
                    isLifted && pickedUpId != null -> gap + 1
                    isLifted -> gap + 1
                    lifting -> slotIndex(index) + 1
                    else -> index + 1
                }

                val target = targetFor(index)
                val delayMs = ReorderPlacement.delayMs(slotStepsFromGap(index))

                LaunchedEffect(target, commitEpoch) {
                    if (isLifted) return@LaunchedEffect
                    if (motion.seenEpoch != commitEpoch) {
                        // Just committed: every transform drops to zero in the same frame the new
                        // order is laid out, so the row is already where it should be.
                        motion.seenEpoch = commitEpoch
                        motion.anim.snapTo(target)
                        return@LaunchedEffect
                    }
                    if (animationsOff) {
                        motion.anim.snapTo(target)
                        return@LaunchedEffect
                    }
                    val now = System.currentTimeMillis()
                    val inFlight = now < motion.animatingUntil
                    motion.animatingUntil = now + 250L + if (inFlight) 0 else delayMs
                    motion.anim.animateTo(
                        targetValue = target,
                        animationSpec = tween(
                            durationMillis = 250,
                            delayMillis = if (inFlight) 0 else delayMs,
                            easing = ROW_EASE
                        )
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (index == visibleOrder.lastIndex) 0.dp else ROW_GAP)
                        .height(ROW_HEIGHT)
                        .graphicsLayer {
                            translationY = if (isLifted) liftedTranslation else motion.anim.value
                            // A hair of scale under the shadow, half a percent each way: enough to
                            // read as picked up, too little to look like it jumped at the finger.
                            val liftScale = if (isLifted) 1.015f else 1f
                            scaleX = liftScale
                            scaleY = liftScale
                        }
                        .zIndex(if (isLifted || (isPickedUp && settling)) 1f else 0f)
                        // SHADOW: TIGHT AND DARK UNDER THE CARD, WIDE AND FAINT AROUND IT.
                        //
                        // A single 18 dp black blur is the generic drop shadow that makes a card
                        // look pasted on, and at low alpha it barely shows at all - measured on
                        // the S22 as about a pixel of grey under the bottom edge. Two tinted
                        // layers instead: a short, dense contact shadow that says the card is
                        // close to the page, and a wide, faint one that says it is above it.
                        .shadow(
                            elevation = if (isLifted) 3.dp else 0.dp,
                            shape = rowShape,
                            ambientColor = shadowTint.copy(alpha = 0.45f),
                            spotColor = shadowTint.copy(alpha = 0.40f)
                        )
                        .shadow(
                            elevation = if (isLifted) 18.dp else 0.dp,
                            shape = rowShape,
                            ambientColor = shadowTint.copy(alpha = 0.16f),
                            spotColor = shadowTint.copy(alpha = 0.26f)
                        )
                        .background(
                            color = if (isLifted) {
                                // The lifted card is a shade brighter than its neighbours: it has
                                // been picked up out of the page, not merely outlined on it.
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = rowShape
                        )
                        // THE RIM STAYS ONE PIXEL. A 2 dp accent ring around the held card is
                        // what actually looked cheap: at that weight it stopped being an edge and
                        // became an outline, and it hid the shadow doing the elevation.
                        .border(
                            width = 1.dp,
                            color = if (isLifted) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else if (isPickedUp) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            shape = rowShape
                        )
                        // The row IS the button: a tap picks it up, so a pointer is not the only way.
                        .clickable(
                            interactionSource = null,
                            indication = null
                        ) {
                            if (isPickedUp) keyboardDrop() else pickUp(id)
                        }
                        .focusable()
                        .focusRequester(focusRequesters.getOrPut(id) { FocusRequester() })
                        .onFocusChanged { state ->
                            if (motion.shownFocus && !state.isFocused && isPickedUp) {
                                keyboardDrop()
                            }
                            motion.shownFocus = state.isFocused
                        }
                        .onPreviewKeyEvent { event ->
                            handleReorderKey(
                                event = event,
                                isPickedUp = isPickedUp,
                                onToggle = { if (isPickedUp) keyboardDrop() else pickUp(id) },
                                onMove = { moveBy(it) },
                                onHome = { moveBy(-visibleOrder.size) },
                                onEnd = { moveBy(visibleOrder.size) },
                                onEscape = { cancelDrop() }
                            )
                        }
                        .semantics(mergeDescendants = true) {
                            // The row is the button, and the instructions ride with its name: this
                            // is the Compose shape of aria-describedby, which has no equivalent.
                            role = Role.Button
                            contentDescription = "${row.label}. ${strings.instructions}"
                            stateDescription =
                                if (isPickedUp) strings.pickedUpState else strings.restState
                        }
                        .padding(horizontal = 8.dp)
                ) {
                    // The number is visible but hidden from the screen reader: the announcements
                    // already say it, and reading it twice is noise.
                    Text(
                        text = position.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .width(28.dp)
                            .semantics { invisibleToUser() }
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (row.detail.isNotEmpty()) {
                            Text(
                                text = row.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // THE GRIP, drawn. The GESTURE for it lives on the list surface above - see
                    // the comment there: a handler on this box reads the finger in a coordinate
                    // space that this row's own translation moves, so the travel cancels itself.
                    Box(
                        modifier = Modifier.size(GRIP_SIZE),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // The announcements: one polite node, changed in place, so each step is said once.
        Box(modifier = Modifier.size(1.dp)) {
            Text(
                text = announcement,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        if (visibleOrder.isEmpty()) {
            Text(
                text = "No rows to reorder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

/**
 * A pointer gesture that lifts on the grip and nothing else.
 *
 * The threshold is the spec's: 10 dp with a finger, and every press under it is a click rather than
 * a lift. Everywhere else on the row the page still scrolls, because there is no handler there.
 *
 * ## Why it reads the events in the INITIAL pass
 *
 * The scrollable `Column` lives INSIDE the box that owns this gesture, and Compose walks the tree
 * deeper-first on the Main pass. So on a vertical drag the list's own `verticalScroll` consumed the
 * movement before this handler was given it - the list scrolled under the finger while a row was
 * also being dragged, on a press nowhere near either edge. Consuming the down did not stop it:
 * a ScrollableNode tracks slop and only starts consuming once it is passed, and it does not require
 * an unconsumed down. The Initial pass walks ancestor-first, so taking and consuming every event
 * here leaves the scroll container nothing to consume, and a lift on the grip can no longer move
 * the list. Auto-scroll remains the ONLY thing that scrolls during a drag, because it is dispatched
 * deliberately from the band.
 */
private suspend fun PointerInputScope.detectReorderDrag(
    touchSlopPx: Float,
    mouseSlopPx: Float,
    gripWidthPx: Float,
    rowCount: () -> Int,
    rowDistancePx: Float,
    scrollOffset: () -> Int,
    onLift: (index: Int, pressY: Float) -> Unit,
    onDrag: (totalY: Float) -> Unit,
    onRelease: (moved: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = down.position

        // ONLY THE GRIP LIFTS. A press anywhere else is left alone - nothing is consumed - so the
        // row's tap and the list's scroll both still work over the rest of the row.
        if (start.x < size.width - gripWidthPx) return@awaitEachGesture
        if (rowDistancePx <= 0f || rowCount() <= 0) return@awaitEachGesture
        // Equal-height rows: the row under the press is one division, no layout read.
        val index = ((start.y + scrollOffset()) / rowDistancePx).toInt()
        if (index !in 0 until rowCount()) return@awaitEachGesture

        down.consume()
        val pointerId = down.id
        // A mouse is precise; a finger is not. Three pixels of mouse travel is a drag, ten of a
        // finger is the point where it stops being a tap.
        val clickSlop = if (down.type == PointerType.Mouse) mouseSlopPx else touchSlopPx
        var lifted = false
        try {
            while (true) {
                // INITIAL, not Main: this node is an ancestor of the scroll container, so this is
                // the pass that reaches it first. Consuming every move here means the list cannot
                // scroll itself under a drag that started on the grip.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                val delta = change.position - start
                if (!change.pressed) {
                    change.consume()
                    break
                }
                // Consumed even below the slop: those first few pixels are exactly the ones the
                // scrollable would take to start a scroll of its own.
                change.consume()
                if (!lifted && delta.getDistance() > clickSlop) {
                    lifted = true
                    onLift(index, start.y)
                }
                if (lifted) onDrag(delta.y)
            }
            onRelease(lifted)
        } catch (cancelled: CancellationException) {
            if (lifted) onCancel()
            throw cancelled
        }
    }
}

/**
 * Space or Enter picks up and drops, the arrows move one place (Home and End jump), Escape puts the
 * row back. Auto-repeat is swallowed on purpose: holding Space must not pick up and drop over and
 * over, which reads as a stutter rather than a gesture.
 */
private fun handleReorderKey(
    event: KeyEvent,
    isPickedUp: Boolean,
    onToggle: () -> Unit,
    onMove: (Int) -> Unit,
    onHome: () -> Unit,
    onEnd: () -> Unit,
    onEscape: () -> Unit
): Boolean {
    if (event.type == KeyEventType.KeyUp) {
        return isToggleKey(event.key)
    }
    if (event.type != KeyEventType.KeyDown) return false
    // On Android the Compose key event IS the platform key event, so the auto-repeat counter is
    // read straight off it.
    val repeating = event.nativeKeyEvent.repeatCount > 0
    return when (event.key) {
        Key.Spacebar, Key.Enter, Key.NumPadEnter -> {
            if (!repeating) onToggle()
            true
        }
        Key.DirectionUp -> {
            if (isPickedUp && !repeating) onMove(-1)
            isPickedUp
        }
        Key.DirectionDown -> {
            if (isPickedUp && !repeating) onMove(1)
            isPickedUp
        }
        Key.MoveHome -> {
            if (isPickedUp && !repeating) onHome()
            isPickedUp
        }
        Key.MoveEnd -> {
            if (isPickedUp && !repeating) onEnd()
            isPickedUp
        }
        Key.Escape -> {
            if (isPickedUp) onEscape()
            isPickedUp
        }
        else -> false
    }
}

private fun isToggleKey(key: Key): Boolean =
    key == Key.Spacebar || key == Key.Enter || key == Key.NumPadEnter
