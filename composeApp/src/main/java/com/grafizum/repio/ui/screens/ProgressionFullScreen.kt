package com.grafizum.repio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.grafizum.repio.data.ExerciseCatalog
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.components.LocalWindowSize
import com.grafizum.repio.ui.theme.LocalLightTheme
import com.grafizum.repio.ui.components.brandTitleStyle
import com.grafizum.repio.ui.components.strengthTierColor
import com.grafizum.repio.ui.components.strengthTierLabelKey
import com.grafizum.repio.ui.components.translateExerciseName
import com.grafizum.repio.ui.viewmodel.MasteryCardData
import com.grafizum.repio.util.getString
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.material.icons.Icons
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * How the progression is chosen, which is decided by how many there are.
 *
 * A wheel with one row is a lie: it invites a scroll that cannot happen and a
 * comparison that has nothing to compare against. With a single progression the
 * card simply says what the exercise becomes, and there is nothing to scroll.
 */
enum class ProgressionChoiceMode { NONE, WHEEL }

fun progressionChoiceMode(offerCount: Int): ProgressionChoiceMode =
    if (offerCount > 1) ProgressionChoiceMode.WHEEL else ProgressionChoiceMode.NONE

/**
 * The screen's spacing, chosen by eye on 2026-11-20 out of five rendered
 * examples - the fifth, the airiest. Every gap in here is one base number times
 * this scale, so retuning the screen is one number instead of a hunt through
 * paddings.
 */
private const val SPACING_SCALE = 1.45f

/**
 * Every gap of the screen, resolved from the chosen spacing.
 *
 * The bases only multiply and round to whole dp, so no gap sits on a 4.55 dp
 * padding.
 */
private class Space(private val scale: Float = SPACING_SCALE) {
    private fun gap(base: Dp): Dp = (base.value * scale).roundToInt().dp

    /** A full screen's title needs a screen's worth of air above it, not a card's. */
    val top = gap(12.dp)
    val subtitleTop = gap(4.dp)
    val subtitleBottom = gap(12.dp)
    val caption = gap(8.dp)
    val finished = gap(14.dp)
    /**
     * Air around the arrow's glyph.
     *
     * IT SITS ON THE BOX IT LEAVES (owner, 2026-12-02: *"the bare arrow is too far from the level
     * box"*). At the old gap the hand-off floated in a band of its own between the two steps and
     * read as decoration in the middle of the page; a few dp is what makes it read as the box's
     * own edge being drawn down toward the card.
     */
    val arrow = gap(2.dp)
    val card = gap(15.dp)
    val cardName = gap(6.dp)
    val cardFacts = gap(9.dp)
    val cardDescription = gap(11.dp)
    val pickerTop = gap(18.dp)
    val pickerBottom = gap(4.dp)
    /** The action pair's air under the wheel. */
    val actionGap = gap(12.dp)
    val actionBottom = gap(12.dp)
}

private val SPACE = Space()

/**
 * The row sitting in the fixed centre band.
 *
 * Pure arithmetic on the list's own two values - the first visible index and how
 * far it has scrolled - rather than on the viewport, whose padding moves the
 * answer by half a row. A row is in the band once more than half of it has
 * passed the band's top edge; the ends are clamped so the first and last rows
 * are reachable.
 */
fun wheelCentredIndex(
    firstIndex: Int,
    firstOffsetPx: Float,
    rowHeightPx: Float,
    lastIndex: Int,
): Int {
    val last = lastIndex.coerceAtLeast(0)
    val index = if (firstOffsetPx > rowHeightPx / 2f) firstIndex + 1 else firstIndex
    return index.coerceIn(0, last)
}

/** The hand-off arrow: a soft bounce between the two steps. */
private val ARROW_SIZE = 26.dp
/** How far it lifts: a nudge, not a jump. */
private val ARROW_LIFT = 7.dp
private const val ARROW_LOOP_MS = 2800
private const val ARROW_RISE_MS = 900
private const val ARROW_BEAT_MS = 120
private const val ARROW_REST_MS = 1200
/** How far behind the solid arrow its echo follows (design 2, owner 2026-11-20). */
private const val ARROW_ECHO_MS = 200
private val ARROW_EASE = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val BAND_HEIGHT = 58.dp
/** How many rows the wheel's window shows at once: the pick plus the two below. */
private const val WHEEL_VISIBLE_ROWS = 3
/** The room above the chosen row. It is exactly the fade band, so the fade never
 *  washes over the picked row and no empty hole opens under the picker label when
 *  the first row is the pick. */
private val WHEEL_TOP_ROOM = 22.dp
/** The label's own line; its gaps come from the preset, not from here. */
private val PICKER_LABEL_HEIGHT = 20.dp
private val BOX_CORNER = 16.dp
/** How far the wheel fades at its top and bottom edges. */
private val WHEEL_EDGE_FADE = 22.dp

/**
 * The end-of-workout progression.
 *
 * Two steps, told apart without a line between them: the exercise that was
 * finished sits in its own hairline box under a small FINISHED caption, and what
 * it becomes opens below as a tinted card under NEXT. The subtitle under the
 * title says the hand-off in words, so nothing has to be joined by a connector.
 *
 * Inside the wheel every row carries a whisper of a box and the chosen one is
 * tinted and underlined, so the list reads as boxes being snapped onto the
 * selection rather than as a plain list.
 *
 * Ranks are drawn in their own tier colour - the only colour in here besides the
 * accent - because a rank is a category, not an instruction.
 */
@Composable
fun ProgressionFullScreen(
    card: MasteryCardData,
    offers: List<ProgressionEngine.EvolutionOffer>,
    onEvolve: (targetName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val space = SPACE
    // The app's own page margin, not a number of its own: a full screen is still a
    // screen, and its edges have to line up with every other page (owner, 2026-11-20).
    val window = LocalWindowSize.current
    val recommended = offers.indexOfFirst { it.tag == "advanced" }.takeIf { it >= 0 } ?: 0
    var selected by remember(card.exerciseName) {
        mutableIntStateOf(recommended.coerceIn(0, offers.lastIndex.coerceAtLeast(0)))
    }
    val chosen = offers.getOrNull(selected)
    val mode = progressionChoiceMode(offers.size)
    // The card opens on tap - the whole description, and the wheel gives up the room
    // it needs. Touching the wheel again closes it, so the wheel is full size the
    // moment the user goes back to comparing (owner, 2026-11-20).
    var expanded by remember(card.exerciseName) { mutableStateOf(false) }

    // Picking another exercise folds the card again, however the pick happened:
    // the description belongs to the exercise the card is showing, not to the one
    // it showed a moment ago (owner, 2026-11-20).
    LaunchedEffect(selected) { expanded = false }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // The system bars stay visible AND the dialog window is edge-to-edge: without
        // the window covering the display, the bar area showed the dimmed app behind it
        // as a grey strip and `systemBarsPadding` was zero (owner, 2026-12-16: *"the top
        // bar still comes down during progression, it looks like a completely different
        // screen than part of the app"*). Inside the Dialog content `LocalView` is the
        // dialog's own view; its window is made full-display, transparent and painted with
        // the theme's bar-icon colour, so the page background runs under the bars and the
        // content pads itself by the real insets.
        val dialogView = LocalView.current
        val lightTheme = LocalLightTheme.current
        SideEffect {
            var node: android.view.View? = dialogView
            var dialogWindow: android.view.Window? = null
            while (node != null) {
                if (node is DialogWindowProvider) {
                    dialogWindow = node.window
                    break
                }
                node = node.parent as? android.view.View
            }
            if (dialogWindow == null) {
                val candidates: List<Any?> = listOf(dialogView.rootView, dialogView.rootView.parent)
                for (candidate in candidates) {
                    if (candidate == null) continue
                    var cls: Class<*>? = candidate.javaClass
                    while (cls != null && dialogWindow == null) {
                        for (field in cls.declaredFields) {
                            if (android.view.Window::class.java.isAssignableFrom(field.type)) {
                                try {
                                    field.isAccessible = true
                                    val value = field.get(candidate)
                                    if (value is android.view.Window) {
                                        dialogWindow = value
                                        break
                                    }
                                } catch (_: Throwable) {
                                    // Try the next field or parent class.
                                }
                            }
                        }
                        cls = cls.superclass
                    }
                    if (dialogWindow != null) break
                }
            }
            val dw = dialogWindow ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(dw, false)
            dw.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            dw.attributes = dw.attributes.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Let the window frame cover the whole display, bars and cutout
                    // included. `decorFitsSystemWindows = false` alone does not clear
                    // the dialog window's fit-insets, so it stayed inset below the
                    // status bar (measured on the phone: frame [0,74][1080,2298]).
                    fitInsetsTypes = 0
                    layoutInDisplayCutoutMode =
                        android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            }
            dw.setLayout(
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
                android.view.WindowManager.LayoutParams.MATCH_PARENT,
            )
            @Suppress("DEPRECATION")
            dw.statusBarColor = android.graphics.Color.TRANSPARENT
            @Suppress("DEPRECATION")
            dw.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                dw.isNavigationBarContrastEnforced = false
            }
            val controller = WindowCompat.getInsetsController(dw, dialogView)
            controller.isAppearanceLightStatusBars = lightTheme
            controller.isAppearanceLightNavigationBars = lightTheme
        }
        Surface(
            color = colors.background,
            modifier = Modifier
                .fillMaxSize()
                .testTag("progression_screen"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // THE PAGE HAS A TOP, NOT JUST AN EDGE. The canvas on its own is a flat white
                    // field and the two tinted steps looked pasted onto it (owner, 2026-12-02:
                    // *"better colour"*). A whisper of the accent bleeding down from the top edge -
                    // the same wash the cards are made of, at a third of its strength - gives the
                    // screen the warm top it was missing without adding a colour to the palette.
                    .background(
                        Brush.verticalGradient(
                            0f to colors.primary.copy(alpha = 0.05f),
                            0.42f to colors.primary.copy(alpha = 0.012f),
                            1f to Color.Transparent,
                        ),
                    )
                    .systemBarsPadding()
                    .padding(horizontal = window.screenPadding),
            ) {
                // Everything above the action is measured once: the write-up learns how
                // much room the picker needs, and the picker takes exactly what the
                // write-up leaves. So the card ends where "Choose your exercise" begins
                // and no empty band is left between them (owner, 2026-11-20).
                // fill = false: the content is packed at the top and the action row
                // follows the wheel, instead of being pinned to the bottom of a screen
                // with a hole above it. Opening the description does not move it off
                // the screen - the write-up gets the ceiling and scrolls.
                // fill = true: the action pair is anchored to the bottom of a full screen instead
                // of riding up under the wheel and leaving a hand's width of empty canvas beneath
                // it (owner, 2026-12-02: *"better spacing"*). The steps stay packed at the top and
                // the wheel follows them, so the air collects where it belongs - between the
                // choice and the commit - rather than below both.
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f, fill = true)
                        .fillMaxWidth(),
                ) {
                    // THREE ROWS, measured here so both the picker and the write-up
                    // above it know what is left (owner, 2026-11-20).
                    val wheelHeight =
                        if (mode == ProgressionChoiceMode.WHEEL) {
                            WHEEL_TOP_ROOM + BAND_HEIGHT * minOf(offers.size, WHEEL_VISIBLE_ROWS)
                        } else {
                            0.dp
                        }
                    val labelRoom =
                        if (mode == ProgressionChoiceMode.WHEEL) {
                            PICKER_LABEL_HEIGHT + space.pickerTop + space.pickerBottom
                        } else {
                            0.dp
                        }
                    val stepsMax = (maxHeight - labelRoom - wheelHeight).coerceAtLeast(0.dp)

                    // THE AIR IS SPLIT, NOT POOLED. With the pair pinned to the bottom, a steps
                    // group that is shorter than the screen left one tall hole under the wheel
                    // (owner, 2026-12-02: *"better spacing"*). Two equal weights put the choice
                    // band in the lower half of the page, where the thumb already is, and halve
                    // the emptiness into two margins that read as breathing room.
                    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = stepsMax)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                text = getString("progression_title"),
                                style = brandTitleStyle(MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.5).sp,
                                )),
                                color = colors.onBackground,
                                modifier = Modifier.padding(top = space.top),
                            )

                            if (chosen != null) {
                                Text(
                                    text = getString(
                                        "progression_subtitle",
                                        translateExerciseName(chosen.from.exerciseName)
                                            .ifBlank { card.exerciseName },
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        top = space.subtitleTop,
                                        bottom = space.subtitleBottom,
                                    ),
                                )
                                Caption(getString("progression_finished"), gap = space.caption)
                                FinishedBox(
                                    offer = chosen,
                                    fallbackName = card.exerciseName,
                                    gap = space.finished,
                                )
                                FloatingArrow(gap = space.arrow)
                                NextCard(
                                    offer = chosen,
                                    isRecommended = mode == ProgressionChoiceMode.WHEEL &&
                                        selected == recommended,
                                    expanded = expanded,
                                    onToggle = { expanded = !expanded },
                                    space = space,
                                )
                            }
                        }

                        if (mode == ProgressionChoiceMode.WHEEL) {
                            Spacer(modifier = Modifier.weight(1f))
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = space.pickerTop, bottom = space.pickerBottom),
                            ) {
                                Text(
                                    text = getString("progression_choose_exercise").uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                    ),
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = getString("progression_n_of_n", selected + 1, offers.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            // The window holds the chosen row and the two under it, and
                            // is laid out in the flow above the action, never behind it, so
                            // every row can be dragged into the band (owner, 2026-11-20).
                            ProgressionWheel(
                                offers = offers,
                                initialIndex = selected.coerceAtLeast(0),
                                recommendedIndex = recommended,
                                height = wheelHeight,
                                onSelected = { index ->
                                    // Only a real change moves the pick: the wheel
                                    // also reports its position while the layout
                                    // resizes, and that must not swallow the touch
                                    // that opened it.
                                    if (index != selected) selected = index
                                },
                            )
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            // Nothing to choose: the steps keep the room the wheel would have had.
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // THE PAIR (owner's own drawing, 2026-11-20): "Keep" as an outlined pill at
                // its own width, the commit as a filled pill that takes the rest - the up
                // arrow inside it, the exercise's NAME as its label, no "Start" word. The
                // two sit closer to the bottom edge than the link-under-a-bar version did.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = space.actionGap, bottom = space.actionBottom),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .testTag("progression_not_now")
                            .clip(RoundedCornerShape(28.dp))
                            .border(1.dp, colors.primary.copy(alpha = 0.30f), RoundedCornerShape(28.dp))
                            .background(colors.primary.copy(alpha = 0.03f))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 24.dp),
                    ) {
                        Text(
                            text = getString("progression_keep"),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.onBackground,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag("progression_start")
                            .clip(RoundedCornerShape(28.dp))
                            .background(colors.primary)
                            .clickable(enabled = chosen != null) {
                                chosen?.let { onEvolve(it.targetName) }
                            }
                            .padding(horizontal = 16.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = chosen?.let { translateExerciseName(it.targetName) } ?: "",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The hand-off: the live card's arrow, turned down.
 *
 * A stock Material glyph at 26 dp, so the edges are proper vector curves rather
 * than anything hand-made. It holds still and lifts 5 dp on the spot, easing out
 * at both ends and always returning (owner, 2026-11-20).
 */
@Composable
private fun FloatingArrow(gap: Dp) {
    val colors = MaterialTheme.colorScheme
    val moves = arrowMotionEnabled()
    val bounce: Float
    val echo: Float
    if (moves) {
        val transition = rememberInfiniteTransition(label = "progressionArrow")
        val lift = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                // Up, a beat, back down, a longer rest: two eased legs, so the arrow
                // slows into the top and out of it instead of snapping between ends.
                animation = keyframes {
                    durationMillis = ARROW_LOOP_MS
                    0f at 0
                    1f at ARROW_RISE_MS using ARROW_EASE
                    1f at ARROW_RISE_MS + ARROW_BEAT_MS
                    0f at ARROW_LOOP_MS - ARROW_REST_MS using ARROW_EASE
                    0f at ARROW_LOOP_MS
                },
            ),
            label = "progressionArrowLift",
        )
        // The echo: the same loop a fifth of a second behind, so the hand-off reads as
        // a movement with a trail rather than one lonely glyph on an empty line
        // (design 2, chosen by the owner 2026-11-20).
        val trail = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = ARROW_LOOP_MS
                    0f at 0
                    0f at ARROW_ECHO_MS
                    1f at ARROW_ECHO_MS + ARROW_RISE_MS using ARROW_EASE
                    1f at ARROW_ECHO_MS + ARROW_RISE_MS + ARROW_BEAT_MS
                    0f at ARROW_LOOP_MS - ARROW_REST_MS using ARROW_EASE
                    0f at ARROW_LOOP_MS
                },
            ),
            label = "progressionArrowEcho",
        )
        bounce = lift.value
        echo = trail.value
    } else {
        // "Remove animations": both rest at the bottom of the bounce.
        bounce = 0f
        echo = 0f
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(ARROW_SIZE + gap)
            .testTag("progression_arrow"),
    ) {
        // The ghost first, so the solid arrow always draws over it.
        Icon(
            imageVector = Icons.Default.ArrowDownward,
            contentDescription = null,
            tint = colors.primary.copy(alpha = 0.22f),
            modifier = Modifier
                .size(ARROW_SIZE)
                .graphicsLayer { translationY = -echo * ARROW_LIFT.toPx() },
        )
        Icon(
            imageVector = Icons.Default.ArrowDownward,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier
                .size(ARROW_SIZE)
                .graphicsLayer { translationY = -bounce * ARROW_LIFT.toPx() },
        )
    }
}

/** False when the system animator scale is 0 ("Remove animations"). */
@Composable
private fun arrowMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) != 0f
    }
}

/** The tiny all-caps caption that names a step. */
@Composable
private fun Caption(text: String, gap: Dp, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        modifier = modifier.padding(bottom = gap),
    )
}

/** Where the user is: the finished exercise, in the one hairline box of the screen. */
@Composable
private fun FinishedBox(
    offer: ProgressionEngine.EvolutionOffer,
    fallbackName: String,
    gap: Dp,
) {
    val colors = MaterialTheme.colorScheme
    val name = translateExerciseName(offer.from.exerciseName).ifBlank { fallbackName }
    Surface(
        shape = RoundedCornerShape(BOX_CORNER),
        color = colors.surface,
        // NO GREY HAIRLINE. Owner, 2026-12-02: *"better coloring nothing grey"*. The box that says
        // where the user is wears the accent's wash instead of `outlineVariant`, which on every
        // theme is a neutral step and read as a disabled field beside the tinted card under it.
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = gap),
        ) {
            // A SOLID DISC, NOT A PALE ONE: the step is DONE, and the only mark on the page
            // that says so should be the accent at full strength rather than a 12% tint that
            // disappeared into the box (owner, 2026-12-02: *"better colour"*).
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            ) {
                Text(
                    text = "✓",
                    color = colors.onPrimary,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MetaLine(
                    level = offer.from.level,
                    reps = offer.from.reps,
                    exerciseName = offer.from.exerciseName,
                    tierLevel = offer.from.level,
                )
            }
        }
    }
}

/** What it becomes: the tinted card, its rank, and a short read. */
@Composable
private fun NextCard(
    offer: ProgressionEngine.EvolutionOffer,
    isRecommended: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    space: Space,
) {
    val colors = MaterialTheme.colorScheme
    val description = ExerciseCatalog.descriptionFor(offer.targetName)
    // Nothing to read means nothing to open: no chevron and no tap on an exercise
    // without a description (owner, 2026-11-20).
    val canExpand = !description.isNullOrBlank()
    val tier = tierAt(offer.to.exerciseName, offer.to.level)
    val tierColour = tier?.let { strengthTierColor(it) } ?: colors.onSurfaceVariant
    // The chevron turns over as the card opens, so the gesture has a result you can
    // read without the words moving first.
    val turn by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "progressionCardChevron",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            // THE TINTED CARD, NOT THE GREY ONE. Owner, 2026-12-02: *"better coloring nothing grey"*.
            // `surfaceVariant` is a neutral rung by definition, so the one card that announces what
            // the exercise BECOMES was the flattest thing on the page. It now sits in the accent's
            // own wash over the canvas with a soft accent rim, and the rank colour inside is the
            // only other hue - the same two-layer language as the recap and level cards.
            .background(colors.primary.copy(alpha = 0.055f))
            .border(1.dp, colors.primary.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
            .clickable(enabled = canExpand, onClick = onToggle)
            .testTag("progression_next_card")
            .animateContentSize(
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            )
            .padding(horizontal = 16.dp, vertical = space.card),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = (if (isRecommended) getString("progression_next_recommended")
                else getString("progression_next")).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                ),
                color = colors.primary,
                modifier = Modifier.weight(1f),
            )
            if (canExpand) {
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = getString(
                        if (expanded) "progression_collapse" else "progression_expand",
                    ),
                    tint = colors.primary,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(turn),
                )
            }
        }
        Text(
            text = translateExerciseName(offer.targetName),
            style = brandTitleStyle(MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
            )),
            color = colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = space.cardName),
        )

        // The rank as its own dot and name. The card is about what the exercise
        // becomes, not about a prescription the session will set anyway, so the rep
        // boxes are gone (owner, 2026-11-20).
        if (tier != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = space.cardFacts),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(tierColour),
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = getString(strengthTierLabelKey(tier)),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = tierColour,
                )
            }
        }

        if (!description.isNullOrBlank()) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = space.cardDescription),
            )
        }
    }
}

/**
 * "8 · 8 · 8 Reps · Novice", with the rank in its own colour: a tier is a
 * category, and categories are the one thing the app draws in hue.
 */
@Composable
private fun MetaLine(
    level: Int?,
    reps: List<Int>,
    exerciseName: String,
    tierLevel: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall
    val tier = tierAt(exerciseName, tierLevel)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        if (level != null) {
            Text(
                text = getString("progression_level_short", level),
                style = style,
                color = colors.onSurfaceVariant,
            )
            Dot()
        }
        if (reps.isNotEmpty()) {
            Text(
                text = reps.joinToString(" · ") + " " + getString("reps"),
                style = style,
                color = colors.onSurfaceVariant,
            )
            if (tier != null) Dot()
        }
        if (tier != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(strengthTierColor(tier)),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = getString(strengthTierLabelKey(tier)),
                style = style.copy(fontWeight = FontWeight.Medium),
                color = strengthTierColor(tier),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Dot() {
    Text(
        text = "·",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 5.dp),
    )
}

/**
 * The wheel: a LazyColumn that snaps, with content padding as tall as half the
 * window so the first and last rows can reach the centre band.
 *
 * Every row carries a whisper of a box; the chosen one is tinted and underlined
 * in the accent, so the list reads as a box being snapped onto the band.
 */
@Composable
private fun ProgressionWheel(
    offers: List<ProgressionEngine.EvolutionOffer>,
    initialIndex: Int,
    recommendedIndex: Int,
    height: Dp,
    onSelected: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val snap = rememberSnapFlingBehavior(lazyListState = listState)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val top = WHEEL_TOP_ROOM.coerceAtMost(((height - BAND_HEIGHT) / 2).coerceAtLeast(0.dp))
    val bandBottom = (height - top - BAND_HEIGHT).coerceAtLeast(0.dp)
    val rowHeightPx = with(density) { BAND_HEIGHT.toPx() }

    val firstIndex = listState.firstVisibleItemIndex
    val firstOffset = listState.firstVisibleItemScrollOffset
    val centredIndex = wheelCentredIndex(firstIndex, firstOffset.toFloat(), rowHeightPx, offers.lastIndex)

    LaunchedEffect(listState) {
        if (listState.firstVisibleItemIndex != initialIndex) {
            listState.scrollToItem(initialIndex)
        }
        snapshotFlow {
            wheelCentredIndex(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset.toFloat(),
                rowHeightPx,
                offers.lastIndex,
            )
        }
            .distinctUntilChanged()
            .collect { index ->
                onSelected(index)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            // The rows carry a 3D tilt, which draws outside its own bounds without a
            // clip - and the edges fade into the screen's own colour, so a half-visible
            // row never sits against the card or the action (owner, 2026-11-20).
            .graphicsLayer { clip = true }
            .drawWithContent {
                drawContent()
                val stop = (WHEEL_EDGE_FADE.toPx() / size.height).coerceIn(0f, 0.5f)
                drawRect(Brush.verticalGradient(0f to colors.background, stop to Color.Transparent))
                drawRect(
                    Brush.verticalGradient(
                        1f - stop to Color.Transparent,
                        1f to colors.background,
                    ),
                )
            }
            .testTag("progression_wheel"),
        contentAlignment = Alignment.Center,
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = snap,
            contentPadding = PaddingValues(top = top, bottom = bandBottom),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(offers, key = { _, offer -> offer.targetName }) { index, offer ->
                WheelRow(
                    offer = offer,
                    recommended = index == recommendedIndex,
                    centred = index == centredIndex,
                    distance = (index - firstIndex) - firstOffset / rowHeightPx,
                    onClick = { scope.launch { listState.animateScrollToItem(index) } },
                )
            }
        }
    }
}

/** One row of the wheel: its box and its name. */
@Composable
private fun WheelRow(
    offer: ProgressionEngine.EvolutionOffer,
    recommended: Boolean,
    centred: Boolean,
    /** How many rows this one sits from the band: 0 in it, +1 below, -1 above. */
    distance: Float,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(BAND_HEIGHT)
            // A PILL INSIDE ITS SLOT, so consecutive rows have air between them without the
            // wheel's geometry having to account for another gap: the slot is still exactly
            // BAND_HEIGHT tall, which is what the centring and the snapping are measured in.
            .padding(vertical = 3.dp)
            .graphicsLayer {
                val clamped = distance.coerceIn(-2f, 2f)
                // A SHALLOW TILT. At 20 degrees the two rows above and below were squeezed
                // enough to read as a smear behind the pick instead of as the choices they are.
                rotationX = -clamped * 12f
                val scale = 1f - 0.045f * abs(clamped)
                scaleX = scale
                scaleY = scale
                // AND THEY STAY LEGIBLE: the old 0.55 alpha floor is the "grey" the owner was
                // pointing at - a warm name at half strength reads as a disabled control, not as
                // the next row of a wheel. An eighth of the way down is the most a row may fade,
                // and the colour below is carried at full strength on top of it.
                alpha = (1f - 0.12f * abs(clamped)).coerceIn(0.7f, 1f)
                cameraDistance = 40f * density
            }
            .clip(RoundedCornerShape(16.dp))
            // COLOUR, NOT GREY (owner: *"better spacing and colour with no grey"*). A black wash
            // at 3.5% over a warm paper is the one thing that does go grey - it drains the amber
            // out of the page - so both states are mixed from the accent instead, and the centred
            // row is simply more of it. The page behind them is warm, so the unselected rows also
            // read as part of the sheet rather than as disabled controls.
            .background(
                if (centred) accent.copy(alpha = 0.12f) else accent.copy(alpha = 0.03f)
            )
            // A rim on the pick, a hairline on the rest: `border(0.dp)` is a device hairline, and
            // leaving the width to chance made the two states differ by a stroke the eye could not
            // place. Both are set here, so the rim is the pick's alone.
            .border(
                width = if (centred) 1.dp else 0.6.dp,
                color = accent.copy(alpha = if (centred) 0.24f else 0.10f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        if (recommended) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (centred) accent else accent.copy(alpha = 0.5f)),
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = translateExerciseName(offer.targetName),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (centred) FontWeight.Bold else FontWeight.Normal,
            ),
            color = if (centred) colors.onSurface else colors.onSurface.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun tierAt(exerciseName: String, level: Int): ProgressionEngine.StrengthTier? {
    val entry = ProgressionEngine.entryFor(exerciseName) ?: return null
    return ProgressionEngine.strengthTierAt(entry, level.coerceAtLeast(1))
}
