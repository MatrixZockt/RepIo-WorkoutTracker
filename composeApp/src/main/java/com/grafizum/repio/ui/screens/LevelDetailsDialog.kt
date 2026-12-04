package com.grafizum.repio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.grafizum.repio.ui.components.STRENGTH_TIERS
import com.grafizum.repio.ui.components.StrengthTier
import com.grafizum.repio.ui.components.strengthTierFor
import com.grafizum.repio.ui.components.translateExerciseName
import com.grafizum.repio.ui.theme.LocalDeveloperSkin
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.util.getString

/**
 * The level picker, opened by tapping the level on the live card. Lists every
 * level of the exercise's own program with its prescribed weight/variation and
 * the reps of its first stage, so the user can see what each rung means and jump
 * there directly — the fast path next to the card's one-level-at-a-time arrows.
 *
 * The ladder ends at the exercise's own researched max
 * ([com.grafizum.repio.data.ProgressionEngine.effectiveMaxLevel]). It used to run on
 * past it, 50 rows at a time through a "Show 50 more levels" button that could walk
 * the list all the way to
 * [com.grafizum.repio.data.ProgressionEngine.PICKER_LEVEL_LIMIT] (500) — rungs nobody
 * trains on. Owner, 2026-11-19: that button *"increases the level across the maximum
 * amount possible"*, which is the bug. The button is gone and the max is the end.
 *
 * The dialog is a sized surface rather than a platform AlertDialog (whose ~280dp
 * default was too thin for the row's level + prescription + tag, and whose text
 * slot inset the sides 24dp against 16dp top and bottom). `weight(1f)` keeps the
 * title, the lock row and Done in place while the ladder scrolls between them, and
 * the list opens on the user's current level with a couple of rungs above it kept
 * visible — on a long ladder, starting at the top would hide the one row that matters
 * most, but opening exactly ON it hid the levels BELOW the start, which is where a
 * user goes when the prescribed weight is too heavy.
 */
@Composable
fun LevelDetailsDialog(
    viewModel: WorkoutViewModel,
    exerciseName: String,
    onDismiss: () -> Unit,
    /**
     * True when this picker was opened FROM AN EXERCISE EDITOR, which is an edit
     * pass in itself: the exercise editor now carries its own level control, so
     * a level chosen here has to land exactly as it would on the card.
     *
     * Without it the rungs would refuse every tap on a committed exercise, and
     * the editor's "change the level" would be a door to a list that cannot be
     * used — the "greyed field swallows the tap" failure this project has paid
     * for twice. The writer ([WorkoutViewModel.setExerciseLevelFromEditor]) skips
     * the lock GATE for exactly that reason, and it does not CLEAR the pin either,
     * so an exercise the user locked stays locked through an edit
     * (owner, 2026-10-31: never auto unlock).
     */
    fromEditorEditPass: Boolean = false
) {
    val isDeveloper = LocalDeveloperSkin.current
    // A locked exercise (routine_exercises.locked) pins its level, and the sheet opened from
    // the CARD is now INFORMATION ONLY (owner, 2026-10-08: "when clicking on the level card
    // show only informations dont allow to change anything"). Changing a level has exactly one
    // home - the exercise editor, behind the card's pencil - so this sheet never writes one
    // unless it was opened FROM that editor, where the user is already in an edit context.
    //
    // That also fixed a real mismatch: the sheet's lock switch wrote the GLOBAL
    // `level_lock_enabled` pref while its label read like the exercise's own pin. The
    // exercise's own lock is now a control on the card, and the global pin lives in
    // Settings, so neither is disguised as the other.
    val rungsSelectable = fromEditorEditPass
    val details = remember(exerciseName) { viewModel.levelDetails(exerciseName) }

    // THE WHOLE LADDER, ONE LIST. This used to show ONE strength band at a time, chosen on the
    // five-bar scale above it. The owner removed that scale (2026-11-21: *"the legend above is
    // useless I want the legend removed"*) - and once every rung wears its own rank colour and
    // names it on the card, the strip had nothing left to explain: a legend that repeats what
    // the thing it labels already says is furniture. So the sheet lists every level of the
    // exercise, and the rank is read off the rungs themselves.
    val rows = details
    // ONE LEVEL OPEN, ONE RANGE OPEN. Owner, 2026-11-19: *"the level is minimized to its own
    // card and the [Roman] numbers of the level is only extended for when the level is
    // extended … the level 6 box would then be a minus and not a plus since it's extended"*.
    //
    // So a closed level draws nothing but its card (and a '+'), an open level draws its range
    // boxes (and a '−', because something IS open), only one level is open at a time, and
    // inside that level only one range is unfolded - so a minus always sits where the contents
    // are, and a plus never appears over something already visible.
    // EVERY LEVEL OPENS MINIMIZED, even the current one. Owner, 2026-11-19: *"when opening a
    // card or a group or a section like Novus, Intermediate, Advanced, Elite, etc. make sure
    // that all the level boxes are minimized even for the one that is currently"*. So the
    // ladder is a column of closed cards both when it opens and when another band is picked: a
    // level is unfolded only by tapping its own '+', which is also the only way a '−' appears.
    var expandedLevel by rememberSaveable(exerciseName) { mutableStateOf<Int?>(null) }
    var expandedRangeFirst by rememberSaveable(exerciseName) { mutableStateOf(1) }
    val listState = rememberLazyListState()
    // Opens on the current rung inside its own band (the couple of rungs above it kept
    // visible - see [levelPickerInitialIndex]), returns to the top when the user picks
    // another band, so a band always starts at its own first level.
    //
    // AND IT STARTS WITH NOTHING UNFOLDED. This used to re-open the current level of the band
    // it was scrolling to, so picking Novice left Intermediate's level open below the new
    // list; the owner asked for the opposite - every card minimized on arrival, the current
    // rung included (see the note on `expandedLevel`).
    LaunchedEffect(exerciseName, details.size) {
        expandedLevel = null
        expandedRangeFirst = 1
        listState.scrollToItem(
            levelPickerInitialIndex(
                currentIndex = rows.indexOfFirst { it.isCurrent },
                totalRows = rows.size
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            // THE SHEET IS AS TALL AS ITS LADDER, UP TO A CAP.
            //
            // It used to be `fillMaxHeight(0.88f)` unconditionally: an exercise with six
            // rungs - Superman's whole program is six - opened a sheet that was 88% of the
            // screen tall holding six rows and then a wall of empty surface. Owner, 2026-10-09:
            // *"adapt the size of the level card if there is not many levels to show a less
            // high tall card popup"*.
            //
            // So the height is a MAXIMUM rather than a size, and the ladder is allowed to be
            // shorter than the space left for it. `fill = false` on the list's weight is the
            // half that does the work: a plain `weight(1f)` is measured against the remaining
            // space and always takes ALL of it, which is where the empty surface came from -
            // with fill off, the list takes only the height its rows need and the sheet wraps
            // them. A long ladder (500 rows after extending) still stops at the cap and scrolls
            // inside it, so nothing about the tall case changed.
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * SHEET_MAX_HEIGHT_FRACTION)
        ) {
            // One even 16dp on all four sides, matching the rest of the app's
            // dialogs: the platform's asymmetric 24/16 inset showed up as a step
            // in the left edge of every row.
            // fillMaxWidth, NOT fillMaxSize: the Column used to be told to fill the sheet,
            // so the sheet always reached its cap whatever the ladder held - the empty
            // surface under a six-rung list that the owner asked to stop drawing. Wrapping the
            // height is what lets the surface be as tall as its content and no taller; the
            // list inside is still bounded by the cap and scrolls when a ladder is long.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = getString("level_details_title", translateExerciseName(exerciseName)),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = getString(
                        if (fromEditorEditPass) "level_details_intro"
                        else "level_details_intro_info"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )


                // THE ONE THING THE LADDER CANNOT SAY BY BEING A LADDER: that it walks
                // itself. Every row below shows where a rung sits and what it asks for,
                // which leaves the obvious question - do I have to come back here and
                // pick the next one? - unanswered. So it is answered the same way the rest
                // of the system is explained, as a picture: the finished sets, then the
                // chip the exercise becomes. Owner, 2026-10-09: *"the app should also
                // explain that the levels increase automatically after finishing that
                // exercise (show that graphically the same as the other informations for
                // the level panel)"*.
                //
                // It sits ABOVE the ladder rather than below it for the same reason the
                // intro is above it: it is about the ladder as a whole, and the ladder is
                // a scroller - a caption parked at the end of it is a caption nobody
                // scrolls to. It is also the honest place for it, because it is read
                // BEFORE the rows rather than after the user has already wondered.
                details.firstOrNull { it.isCurrent }?.let { current ->
                    LevelAutoAdvanceBlock(
                        currentLevel = current.level,
                        setCount = current.stageReps.size,
                        nextLevel = autoLevelTarget(current.level, details.map { it.level })
                    )
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    // `fill = false`: the ladder is as tall as its rows, never padded out to
                    // the sheet's cap. See the note on the surface above.
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    // Every shown level is genuinely selectable: extrapolated
                    // ladders give each row a real prescription, so picking one
                    // switches to it and closes the dialog — one tap, not two.
                    // Locked exercises are the exception: rows gray out and the
                    // tap hint below explains how to get the stepper back.
                    items(rows.size, key = { "rung_${rows[it].level}" }) { index ->
                        LevelDetailRowItem(
                            row = rows[index],
                            maxSelectableLevel = details.size,
                            enabled = rungsSelectable,
                            expanded = expandedLevel == rows[index].level,
                            onToggleLevel = {
                                expandedLevel = if (expandedLevel == rows[index].level) null
                                                else rows[index].level
                                expandedRangeFirst = 1
                            },
                            expandedRangeFirst = expandedRangeFirst,
                            onToggleRange = { first ->
                                expandedRangeFirst = if (expandedRangeFirst == first) -1 else first
                            }
                        ) { level ->
                            if (fromEditorEditPass) {
                                viewModel.setExerciseLevelFromEditor(exerciseName, level)
                            } else {
                                viewModel.setExerciseLevel(exerciseName, level)
                            }
                        }
                    }

                    item(key = "ladder_hint") {
                        Text(
                            text = getString(
                                if (rungsSelectable) "level_details_tap_hint"
                                else "level_details_hint_info"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(top = 2.dp, start = 4.dp)
                        )
                    }
                }

                // NO lock control here any more. The owner asked for it out of this popup and
                // onto the card (2026-10-08), where the exercise it locks is the exercise in
                // front of the user; [LevelPrescriptionCard] carries it as a label + icon.
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = getString("done"),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}/**
 * How many rungs ABOVE the current one stay on screen when the picker opens.
 *
 * Every weighted exercise in the pool starts at level 4 of its own ladder (the
 * CSV's Medium rung), so opening the list exactly on the current rung put level 4
 * at the top of the screen and pushed levels 1–3 above the fold. The owner's
 * report — "exercises below level 4 (starting level) are not even shown" — is
 * this: the rungs were in the list, just scrolled out of sight, which reads
 * exactly like their being absent.
 *
 * Two is the lead-in that makes the ladder read as a ladder: enough to show there
 * is something above the current rung, without turning the dialog into a scroller
 * whose position has to be re-found every time.
 */
private const val LEVEL_PICKER_LEAD_IN_ROWS = 2

/**
 * The tallest the level sheet may grow: the fraction of the screen it has always
 * been allowed to occupy.
 *
 * Kept as the CAP rather than the size, because the sheet now wraps a short ladder
 * (owner, 2026-10-09: *"adapt the size of the level card if there is not many levels
 * to show a less high tall card popup"*). 0.88 is not a new number: it is what this
 * sheet used to be pinned to on every ladder, long or short.
 */
private const val SHEET_MAX_HEIGHT_FRACTION = 0.88f

/**
 * The row the picker opens on: the current rung, kept comfortably inside the
 * viewport rather than pinned to its top edge. Public so the behaviour is
 * testable without a composition.
 */
fun levelPickerInitialIndex(currentIndex: Int, totalRows: Int): Int {
    if (totalRows <= 0) return 0
    val current = currentIndex.coerceIn(0, totalRows - 1)
    return (current - LEVEL_PICKER_LEAD_IN_ROWS).coerceIn(0, totalRows - 1)
}

/**
 * HOW THE CURRENT RUNG IS MARKED - ONE DESIGN, THE ONE THE OWNER PICKED.
 *
 * 2026-11-21, in his own words over four rounds: *"I don't want a simple current label shown but
 * I want the level to be either expanded or maybe have a dot or a line or something"* -> *"make
 * sure that the line is outside the box and the line is slightly thinner but not hairline thin"*
 * -> *"move the current card more to the right so that the line that is outside of the card aligns
 * with the border of the other cards"* -> *"make the separated line slightly smaller so the
 * vertical size is less"* and *"have a small label say current somewhere but don't put it on the
 * right side I don't want it either next to the level or maybe in the middle"* -> option A.
 *
 * What the losing frames were (the word alone, a dot before the numeral, the row painted solid,
 * the word in a pill / after a dot / after a dash / ruled on both sides) is settled and gone from
 * the code: five `CurrentLevelMark` values and six `CurrentLabel` values existed only so he could
 * look at them, and a switch with one reachable arm is not a design, it is a museum. The frames
 * themselves are kept where evidence belongs - `evidence/levels-current-2026-11-21/` and
 * `evidence/levels-label-2026-11-21/` - so the decision stays readable without the dead code.
 *
 * The mark, therefore, is exactly this: a 2.5dp line in the band's colour, 26dp tall, standing
 * OUTSIDE the marked card on the list's left edge (where the other cards' borders are), with the
 * card stepped in past it; plus the word "current" in the middle of the row, between the band chip
 * and the numbers. It says where you are and never what to lift.
 */

/** How wide the current rung's line is, outside the card. 4dp read as a block; a hairline
 * disappears at a glance. 2.5dp sits between them. */
private val CURRENT_RAIL_WIDTH = 2.5.dp

/** The line is a marker, not a bracket: 26dp of it, centred on the card it belongs to, so it no
 * longer runs from one end of the card to the other (owner, 2026-11-21: *"slightly smaller so the
 * vertical size is less and it's not going from one end to the other"*). */
private val CURRENT_RAIL_HEIGHT = 26.dp

/** The air between the line and the card it belongs to. */
private val CURRENT_RAIL_GAP = 6.dp

/**
 * HOW MUCH OF THE BAND COLOUR A RUNG WEARS - the frame the owner is choosing between.
 *
 * Owner, 2026-11-21: *"let's drop the full color level cards instead have the border and all the
 * labels be in the color but not the background color"*. [TINTED] is what ships today and is what
 * every screen still draws; the other values exist so the choice can be LOOKED AT as the real row
 * (see `LevelCardOutlineVariantsTest`) instead of being described - and they are the only thing
 * this round renders: no call site passes anything but the default until he picks.
 *
 * [OUTLINE] leaves the surface alone and puts the band colour on the border and in the ink;
 * [OUTLINE_SOFT] does the same but holds the border back on every rung except the current or the
 * open one, so a 15-rung list does not read as fifteen boxes shouting.
 */
internal enum class LevelCardStyle { TINTED, OUTLINE, OUTLINE_SOFT }

/** Line plus air: how far the marked card steps in so the line can take its border's place. */
private val CURRENT_RAIL_SLOT = CURRENT_RAIL_WIDTH + CURRENT_RAIL_GAP

/**
 * One rung of the ladder, drawn graphically: the level label on the left and a
 * weight bar whose fill grows with the level — heavier rungs literally read
 * heavier. Every rung is tappable for a direct jump.
 *
 * [enabled] is the SELECTABILITY of the row, not its legibility. When the sheet
 * is opened from the card it is information only, so the rows answer no taps — but
 * they must still read as the rows they are. It used to pass Material's own
 * `enabled`, which dims the entire content to a disabled alpha: a read-only sheet
 * would have greyed the whole ladder out, and "the graph is grey" is this project's
 * recurring way of saying something is broken rather than merely refused. So a
 * non-selectable row is drawn as a PLAIN surface — same colours, same border, no
 * click surface at all, so it cannot even ripple a promise it will not keep.
 */
@Composable
internal fun LevelDetailRowItem(
    row: WorkoutViewModel.LevelDetailRow,
    maxSelectableLevel: Int,
    enabled: Boolean = true,
    expanded: Boolean = false,
    onToggleLevel: () -> Unit = {},
    expandedRangeFirst: Int = 1,
    onToggleRange: (Int) -> Unit = {},
    // BEFORE onSelect on purpose: a trailing lambda binds to the LAST parameter.
    style: LevelCardStyle = LevelCardStyle.TINTED,
    onSelect: (Int) -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    // THE RANK, WORN BY THE CARD. Owner, 2026-11-21, after seeing the strong options on every
    // theme: *"the colors actually look fine when they're completely the same"*. So the five band
    // colours are used exactly as [STRENGTH_TIERS] defines them and nothing is derived from the
    // theme - Beginner is #8A97A6 on Beige and #8A97A6 on Flame, and the sheet never has to be
    // re-tuned for a new one.
    //
    // What carries the rank is the BOX (the D6 treatment the owner picked): the fill is the
    // rank's own colour as a wash, the border is that colour at full strength while the level is
    // open, and the band's NAME sits in a solid chip beside the numeral. The name is the part a
    // colour cannot lie about - "Intermediate" reads even where a blue and a violet are a
    // glance apart.
    // THE BAND COMES FROM THE ENGINE, NOT FROM FIFTHS OF THIS LIST. Dividing the listed
    // rungs into five equal parts put the "progression" rung inside the Elite band - the
    // owner saw exactly that (2026-11-21: *"the progression is inside the last elite step
    // that shouldn't be possible"*). The offer sits on the ADVANCED rung (the exercise's
    // researched working load); only the climb above it is Elite. [LevelDetailRow.tier] is
    // that answer from [ProgressionEngine.strengthTierAt], so the colour, the chip and the
    // "progression" mark can no longer disagree.
    val rank = row.tier
        ?.let { STRENGTH_TIERS.getOrNull(it.ordinal) }
        ?: strengthTierFor(row.level, maxSelectableLevel)
    // NO FILL IN THE OUTLINE FRAMES: the surface keeps the screen's own paper, and the band
    // colour comes from the border and the ink instead. The tinted frame is untouched.
    val tinted = style == LevelCardStyle.TINTED
    val color = if (tinted) {
        rank.color.copy(alpha = if (expanded) 0.18f else 0.12f)
    } else {
        Color.Transparent
    }
    // The ink that has to stay readable ON that surface - the band's own colour darkened only as
    // far as 4.5:1 needs (Beginner's #8A97A6 is ~2.6:1 on the beige paper, which is why the border
    // and the words cannot simply share one alpha).
    val ink = if (tinted) null else rank.color.forLabelOn(MaterialTheme.colorScheme.background)
    val contentColor = MaterialTheme.colorScheme.onSurface
    // The open level's border says "this is the one you unfolded" in the rank's own colour, so
    // the state and the band are one mark instead of a second colour system on the card.
    val border = BorderStroke(
        if (expanded) 2.dp else 1.5.dp,
        rank.color.copy(
            alpha = when (style) {
                LevelCardStyle.TINTED -> if (expanded) 1f else 0.55f
                // A list of fifteen full-strength outlines is a fence; the current and the open
                // rung are the two that earn it.
                LevelCardStyle.OUTLINE_SOFT -> if (expanded || row.isCurrent) 1f else 0.5f
                LevelCardStyle.OUTLINE -> 1f
            }
        )
    )
    val header: @Composable () -> Unit = {
        LevelRowContent(
            row = row,
            maxSelectableLevel = maxSelectableLevel,
            rank = rank,
            expanded = expanded,
            onToggleExpand = onToggleLevel,
            ink = ink,
            outlined = !tinted
        )
    }

    // A CLOSED LEVEL IS ONE CARD AND NOTHING ELSE. Owner, 2026-11-19: *"the level is minimized
    // to its own card and the [Roman] numbers of the level is only extended for when the level
    // is extended"* - so no range box, no rail and no numerals until the card is opened, which
    // also keeps the list a list of LEVELS instead of a list of level-and-a-box.
    //
    // The steps themselves hang off the card's own edge (see [LevelStageRanges]).
    Column(modifier = Modifier.fillMaxWidth()) {
        // THE CURRENT RUNG'S LINE, OUTSIDE THE CARD - AND IN THE LINE OF ITS BORDERS. Owner,
        // 2026-11-21, picking the rail: *"make sure that the line is outside the box and the line
        // is slightly thinner"*, then: *"move the current card more to the right so that the line
        // that is outside of the card aligns with the border of the other cards"*.
        //
        // So the marked row alone pays for the mark: the line sits at the list's own left edge,
        // exactly where every other card's left border runs, and only THAT card steps in by the
        // line plus its gap. Neighbours keep their full width, so the list's right edge stays
        // flush and the current rung reads as one card picked out of the stack instead of a list
        // that starts 9dp in.
        val railed = row.isCurrent
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            if (railed) {
                Box(
                    modifier = Modifier
                        .width(CURRENT_RAIL_WIDTH)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(CURRENT_RAIL_WIDTH)
                            .height(CURRENT_RAIL_HEIGHT)
                            .clip(RoundedCornerShape(CURRENT_RAIL_WIDTH / 2))
                            .background(rank.color)
                            .semantics { testTag = "level_current_rail_${row.level}" }
                    )
                }
                Spacer(modifier = Modifier.width(CURRENT_RAIL_GAP))
            }
            if (enabled) {
                Surface(
                    onClick = { onSelect(row.level) },
                    shape = shape,
                    color = color,
                    contentColor = contentColor,
                    border = border,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { testTag = "level_row_card_${row.level}" }
                ) { header() }
            } else {
                Surface(
                    shape = shape,
                    color = color,
                    contentColor = contentColor,
                    border = border,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleLevel)
                        .semantics { testTag = "level_row_toggle_${row.level}" }
                ) { header() }
            }
        }
        if (expanded) {
            // Both ladders open with the same block - see [LevelStageBlock], which is the
            // owner's four/three-column rule - so what an open level says is the same on the
            // card and in the editor. The editor then keeps its Roman ranges underneath: there
            // a level is a step to be inspected, so the grouped numerals are still readable.
            LevelStageBlock(
                row = row,
                // Shifted with the card, so the steps still hang the same distance inside the
                // edge they belong to now that the card spends the rail's slot on its left.
                modifier = Modifier.padding(
                    start = (if (railed) CURRENT_RAIL_SLOT else 0.dp) + 12.dp,
                    top = 5.dp,
                    bottom = 2.dp,
                    end = 2.dp
                )
            )
            if (enabled) {
                LevelStageRanges(
                    row = row,
                    expandedFirst = expandedRangeFirst,
                    onToggleRange = onToggleRange
                )
            }
        }
    }
}

/**
 * The Roman steps OF ONE LEVEL, drawn as sublevels: a rail down the level's own edge, a range
 * box per group of steps, and one card per numeral inside the open box.
 *
 * THE RAIL is what makes them sublevels. Cards at the list's left margin read as three more
 * levels - which is what the owner saw and asked to stop (2026-11-19: *"I want … the [Roman]
 * numbers be displayed well that they are on a sublevel from that level so that when a user
 * presses on level 5 the [numbers] are not popping out as if they would be levels on their
 * own"*).
 *
 * THE RANGE BOX is the level's one child and the thing that extends: *"show the ranges of
 * each wraps so that it shows from 1 to 3 then from 4 to 7 … the user can extend the [Roman]
 * range as a box"*. A three-step pattern is one box (I — III); a longer one becomes I — III,
 * IV — VI, VII — IX, and only the open box draws its cards.
 *
 * THE CARDS show the numeral alone - no reps under it (owner, 2026-11-19: *"only show the
 * [Roman] numbers as a list, I mean as cards aligned like they are now but simply don't show
 * the reps number under it"*). The block's own caption already names the load and the rep span,
 * so the cards only have to say which step they are. See [StageCard].
 *
 * Read from [WorkoutViewModel.LevelDetailRow.stages], the engine's own pattern, so a timed
 * exercise (whose work is seconds and whose stage rows carry no reps) draws no steps at all
 * rather than a row of zeroes.
 */
@Composable
private fun LevelStageRanges(
    row: WorkoutViewModel.LevelDetailRow,
    expandedFirst: Int,
    onToggleRange: (Int) -> Unit
) {
    val steps = row.stages.filter { it.reps.isNotEmpty() }
    if (steps.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(start = 12.dp, top = 5.dp, bottom = 8.dp, end = 2.dp)
    ) {
        // The rail: the level's own edge, continued - in the THEME's ink, not in a band
        // colour. Owner, 2026-11-19: *"you added random colors I want them removed again so
        // the color is based on the theme"*. The band palette is the scale's job (it is what
        // names the groups); inside one band's list a coloured rail was decoration that read
        // as a different status per row.
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(1.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .weight(1f)
                .padding(start = 9.dp)
        ) {
            // ONE RANGE PER LEVEL WHEN THERE IS NO LOAD. Owner, 2026-11-21: *"when there is
            // no weight for an exercise and only reps, the roman numbers will be a level or at
            // least a small range inside a level ... one range of roman numbers per level"*.
            // Without a load the level IS the rep count, so cutting its stages into three-step
            // boxes invented sub-groups a bodyweight ladder does not have. A loaded ladder
            // keeps the three-step ranges, because there each box is a load step.
            val singleRange = row.prescribed?.kind != com.grafizum.repio.data.ProgressionEngine.ValueKind.LOAD
            stageRangesFor(steps.size, singleRange).forEach { range ->
                val rangeSteps = steps.filter { it.stage in range }
                val open = range.first == expandedFirst
                Surface(
                    // Reading only, so it answers taps even in the information-only sheet:
                    // unfolding a range is not a level being changed.
                    onClick = { onToggleRange(range.first) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (open) 0.10f else 0.05f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = if (open) 0.75f else 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { testTag = "level_range_${row.level}_${range.first}" }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = rangeLabel(rangeSteps),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                        // WHAT THE RANGE COSTS, not how many numerals are in it. Owner,
                        // 2026-11-19: *"for the roman range don't show three steps but instead
                        // show the weight for that range or the rep range"* - so the box says
                        // "60 kg · 8–10 reps", which is what the box is FOR: the numeral group
                        // is a block of work, and the block is described by its load and its
                        // rep span. "3 steps" only counted the cards underneath.
                        val summary = rangeSummaryText(row = row, steps = rangeSteps)
                        if (summary.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        ExpandGlyph(
                            expanded = open,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 11.dp
                        )
                    }
                }
                if (open) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rangeSteps.forEach { step ->
                            StageCard(
                                step = step,
                                currentRow = row.isCurrent,
                                level = row.level,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * " (3RM)" / " (2RM)" / " (1RM)" on the rungs that ask for one to three reps.
 *
 * The top of a load ladder is a max-effort weight, and a load row prints no rep count any more
 * (owner, 2026-11-21: *"it should only show the weight if the weight is the one changing"*). Bare,
 * "74 kg" on the last rung reads as one more working set; "74 kg (1RM)" says what it is, and the
 * two rungs under it (2RM, 3RM) are explained by the same notation - which is exactly what the
 * owner asked for: *"the last one being 1 rep and showing something like (1RM) for the users to
 * understand thats the absolute max"*.
 *
 * Only a LOAD gets the tag, and ONLY ABOVE ITS WORKING MAX. A bodyweight ladder's three reps are
 * just three reps, and a clean's working sets are two or three reps - keying the tag to the rep
 * count alone labelled a clean's LEVEL 1 as max effort. The rung has to be past the working load
 * for the word to be true, which is what [WorkoutViewModel.LevelDetailRow.isAboveWorkingMax] says
 * ([ProgressionEngine.isMaxEffortRung]).
 */
@Composable
private fun maxEffortTag(row: WorkoutViewModel.LevelDetailRow): String {
    if (row.prescribed?.kind != com.grafizum.repio.data.ProgressionEngine.ValueKind.LOAD) return ""
    if (!row.isAboveWorkingMax) return ""
    val reps = row.stageReps.maxOrNull() ?: return ""
    if (reps !in 1..3) return ""
    return " " + getString("level_rep_max_tag", reps)
}

/** One fact of an open level: a micro-label over its value. */
private data class BlockCell(val label: String, val value: String, val accent: Boolean = false)

/**
 * "12 Reps", or "10–12 Reps" when the sets differ: the rep count a rung asks for, written as
 * ONE number rather than the per-set row ("10 / 10 / 8").
 *
 * The per-set pattern belongs on the card you are training, where each set is a set. In a level
 * list the question is "what does this rung ask of me", and the answer is the count, not three of
 * them. Owner, 2026-11-21: the reps show *"when there is no weight for an exercise"* - and then
 * only as the value that changes level to level.
 */
@Composable
private fun repSpanText(reps: List<Int>, unitKey: String): String {
    if (reps.isEmpty()) return ""
    val span = if (reps.min() == reps.max()) "${reps.min()}"
               else "${reps.min()}\u2013${reps.max()}"
    return "$span ${getString(unitKey)}"
}

/**
 * WHAT THE OPEN LEVEL ASKS FOR, as one row of columns.
 *
 * Owner, 2026-11-21: *"let's make it four columns when there is a weight"*, then, on what each
 * column says: *"the reps are supposed to show when there is no weight for an exercise, otherwise
 * if there is a weight then show the weight"*, and finally *"for the reps I want them completely
 * removed. It should only show the weight if the weight is the one changing."*
 *
 * So the block carries the changing value and nothing else:
 *
 *  - a loaded rung:     STAGES | WEIGHT | SETS
 *  - a timed rung:      STAGES | TIME   | SETS
 *  - a bodyweight rung: STAGES | REPS   | SETS
 *
 * Three columns in every case: never two numbers that move for different reasons side by side.
 * (The fourth column existed only because the reps were printed next to a load.) The numerals of
 * the level are its STAGES, written as the run they make ("I — XI"), so the card still says how
 * many steps the level is climbed in without a strip of empty boxes.
 */
@Composable
private fun LevelStageBlock(
    row: WorkoutViewModel.LevelDetailRow,
    modifier: Modifier = Modifier
) {
    val steps = row.stages.filter { it.reps.isNotEmpty() }
    val prescribed = row.prescribed
    val isLoad = prescribed?.kind == com.grafizum.repio.data.ProgressionEngine.ValueKind.LOAD
    val isDuration = prescribed?.kind == com.grafizum.repio.data.ProgressionEngine.ValueKind.DURATION
    val reps = steps.flatMap { it.reps }.ifEmpty { row.stageReps }
    val stageText = when {
        steps.isEmpty() -> "\u2014"
        steps.size == 1 -> steps.first().roman
        else -> "${steps.first().roman} \u2014 ${steps.last().roman}"
    }
    val cells = buildList {
        add(BlockCell(getString("level_block_stages"), stageText, accent = true))
        when {
            isLoad && prescribed != null ->
                add(
                    BlockCell(
                        getString("level_block_weight"),
                        prescriptionDisplayText(prescribed) + maxEffortTag(row)
                    )
                )
            isDuration && prescribed != null ->
                add(BlockCell(getString("level_block_time"), prescriptionDisplayText(prescribed)))
            else -> add(BlockCell(getString("level_block_reps"), repSpanText(reps, row.repUnitKey)))
        }
        add(BlockCell(getString("level_block_sets"), "${row.stageReps.size.coerceAtLeast(1)}"))
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { testTag = "level_block_${row.level}" }
    ) {
        cells.forEach { cell ->
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cell.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.4.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
                Text(
                    text = cell.value,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.sp
                    ),
                    color = if (cell.accent) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** How many Roman steps one range box holds. */
private const val STAGE_RANGE_SIZE = 3

/**
 * The ranges a ladder of [count] Roman steps is read in: 3 steps give one range (1..3), 9 give
 * three (1..3, 4..6, 7..9). Pure, so the grouping is testable without a composition.
 */
internal fun romanRanges(count: Int, chunk: Int = STAGE_RANGE_SIZE): List<IntRange> {
    if (count < 1 || chunk < 1) return emptyList()
    return (1..count).chunked(chunk).map { it.first()..it.last() }
}

/**
 * The range boxes one level draws.
 *
 * A row with a load reads in [romanRanges]' three-step boxes - each box is a load step. A
 * WEIGHTLESS row (or a rep-progressed one) draws a SINGLE box around every stage of the level:
 * there the level itself is the rep count, so the numerals are its steps rather than sub-groups
 * of a load (owner, 2026-11-21).
 */
internal fun stageRangesFor(
    count: Int,
    singleRange: Boolean,
    chunk: Int = STAGE_RANGE_SIZE
): List<IntRange> = if (singleRange && count >= 1) listOf(1..count) else romanRanges(count, chunk)

/**
 * The range box's caption: the block's load and its rep span, whichever of the two this
 * exercise actually has.
 *
 * A loaded ladder prints both - "60 kg · 8–10 reps" - because the box exists to say what the
 * block costs, and a lifter reads weight and reps together. A bodyweight ladder has no
 * weight to print, so the span stands alone ("8–10 reps"); a single-rep block collapses to
 * one number instead of "10–10". A timed exercise's stages carry no reps, so the duration is
 * what the box says.
 *
 * The unit is the exercise's own word ([WorkoutViewModel.LevelDetailRow.repUnitKey]), which is
 * "steps" for something counted in steps, never an assumed "reps".
 */
@Composable
private fun rangeSummaryText(
    row: WorkoutViewModel.LevelDetailRow,
    steps: List<WorkoutViewModel.LevelStageDetail>
): String {
    val reps = steps.flatMap { it.reps }
    val load = row.prescribed
        ?.takeIf { it.kind == com.grafizum.repio.data.ProgressionEngine.ValueKind.LOAD }
        ?.let { prescriptionDisplayText(it) }
    return when {
        reps.isNotEmpty() -> {
            val span = if (reps.min() == reps.max()) "${reps.min()}"
                       else "${reps.min()}\u2013${reps.max()}"
            listOfNotNull(load, "$span ${getString(row.repUnitKey)}").joinToString(" \u00b7 ")
        }
        row.prescribed != null -> prescriptionDisplayText(row.prescribed)
        else -> ""
    }
}

/** "I — III", or the single numeral when a range holds one step. */
private fun rangeLabel(steps: List<WorkoutViewModel.LevelStageDetail>): String {
    if (steps.isEmpty()) return ""
    val first = steps.first().roman
    return if (steps.size == 1) first else "$first \u2014 ${steps.last().roman}"
}

/**
 * One Roman numeral, and nothing else.
 *
 * THE REPS ARE GONE FROM THIS CARD. Owner, 2026-11-19: *"for the level overview let's use the
 * currently displayed thing but don't show the reps inside each roman number. So when the
 * [Roman] range is being dropped down only show the [Roman] numbers as a list, I mean as cards
 * aligned like they are now but simply don't show the reps number under it"*.
 *
 * The card used to print the step's per-set pattern under the numeral ("10 10 8"), which was
 * right when this sheet was where a step was READ. It is information only now - the editor is
 * where a step is chosen, and its cards still carry the reps because picking one has to say what
 * it asks. Here the numeral is the whole answer: the block it sits in already names the load and
 * the rep span, so repeating the span set by set under each numeral was the third telling of the
 * same fact. The cards keep their grid, their shape and their current-step fill; only the second
 * line is gone.
 */
@Composable
private fun StageCard(
    step: WorkoutViewModel.LevelStageDetail,
    currentRow: Boolean,
    level: Int,
    modifier: Modifier = Modifier
) {
    val textColor = if (currentRow) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (currentRow) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(
            if (currentRow) 1.2.dp else 1.dp,
            if (currentRow) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier.semantics { testTag = "level_stage_${level}_${step.stage}" }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp, vertical = 9.dp)
        ) {
            Text(
                text = step.roman,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.sp
                ),
                color = textColor.copy(alpha = if (currentRow) 0.9f else 0.65f),
                maxLines = 1
            )
        }
    }
}

/**
 * The sheet's expand mark, plus that becomes minus: two 1.6dp rounded strokes. Owner,
 * 2026-11-19: the little solid triangle was replaced by this (*"arrow type 3"*), which says
 * "there is more here" without pointing anywhere, and the vertical stroke fades out as the
 * level opens so the same glyph reads as a minus once it is open.
 */
@Composable
private fun ExpandGlyph(
    expanded: Boolean,
    tint: Color,
    size: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val verticalFraction by animateFloatAsState(
        targetValue = if (expanded) 0f else 1f,
        label = "expandGlyph"
    )
    Canvas(modifier = modifier.size(size)) {
        val stroke = 1.6.dp.toPx()
        drawLine(
            color = tint,
            start = Offset(0f, this.size.height / 2f),
            end = Offset(this.size.width, this.size.height / 2f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        if (verticalFraction > 0.01f) {
            drawLine(
                color = tint.copy(alpha = tint.alpha * verticalFraction),
                start = Offset(this.size.width / 2f, 0f),
                end = Offset(this.size.width / 2f, this.size.height),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

/** The inside of one rung — identical whether the row can be tapped or not. */
@Composable
private fun LevelRowContent(
    row: WorkoutViewModel.LevelDetailRow,
    maxSelectableLevel: Int,
    rank: StrengthTier,
    expanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    /** The band's own colour made readable on the card, when the card is no longer tinted. */
    ink: Color? = null,
    outlined: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // NO MARK LEADS THE ROW ANY MORE. The line is drawn OUTSIDE the card by
        // [LevelDetailRowItem] - content inside the card would be clipped by its shape - and the
        // word sits in the middle (see [CurrentLabelText]); what used to lead the numeral (a dot,
        // then a meter) only repeated the band a third time. So the numeral still starts the row.
        // THE NUMERAL, IN THE RANK'S COLOUR. The dot and the meter that used to lead the row are
        // gone: the card is already tinted in the band's colour and named by the chip beside it,
        // so a dot repeated the rank a third time and a meter drew a second number on a row whose
        // numbers are the point (owner, 2026-11-21).
        Text(
            text = getString("adjust_levels_n", row.level),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = ink ?: rank.color,
            // widthIn(min), not width: the column has to hold "Level 12", and at a font scale of
            // 1.8 that label is wider than the 72dp it is given on the 411dp phone - with the
            // default overflow the numeral was CLIPPED, and a half-printed "Level 1" is not a
            // level at all.
            modifier = Modifier.widthIn(min = 72.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        // THE PROGRESSION MARK IS NO LONGER A CHIP BESIDE THE NUMERAL. Owner, 2026-11-21: *"make
        // the progression label inside the levels list to show the exact same as the current
        // label"* - so it moved to the row's middle and wears the same 8sp, letter-spaced stamp
        // as CURRENT (see the `labelled` block below). "max" stays a chip: it is a property of the
        // rung's own ceiling, not a position on the ladder the way progression and current are.
        if (row.isMax) {
            com.grafizum.repio.ui.components.LevelMarkChip(
                "level_max",
                Modifier.padding(start = 5.dp)
            )
        }
        Spacer(modifier = Modifier.width(5.dp))
        RankNameChip(rank, outlined = outlined, ink = ink)
        // WHAT THE RUNG COSTS, while it is folded. Open, the block underneath says it and the row
        // stops repeating it - owner, 2026-11-21: *"remove the weight from the status bar of the
        // level above if it's being extended and put it back when it's being minimized … Same
        // goes for the reps showing"*. The current marker stays: it is a position, not a
        // prescription.
        val prescription = when {
            expanded -> ""
            // ONE VALUE: THE ONE THAT MOVES. Owner, 2026-11-21: *"for the reps I want them
            // completely removed. It should only show the weight if the weight is the one
            // changing. And if it's only reps showing without the weight changing then it
            // should be reps which is showing changed."*
            //
            // So a loaded rung prints its load and nothing else - the "8 / 8 / 8 Reps" tail that
            // used to follow the plates was a second number on a row whose point is the first,
            // and it made every weighted ladder read like a rep ladder. A bodyweight rung has no
            // load at all, so there the rep count IS the prescription and it is what is printed.
            // A timed rung prints its seconds.
            row.prescribed?.kind == com.grafizum.repio.data.ProgressionEngine.ValueKind.LOAD ->
                prescriptionDisplayText(row.prescribed) + maxEffortTag(row)
            row.prescribed?.kind == com.grafizum.repio.data.ProgressionEngine.ValueKind.DURATION ->
                prescriptionDisplayText(row.prescribed)
            row.stageReps.isNotEmpty() -> repSpanText(row.stageReps, row.repUnitKey)
            row.prescribed != null -> prescriptionDisplayText(row.prescribed)
            else -> ""
        }
        // THE CURRENT MARKER IS A POSITION, NOT A PRESCRIPTION, so it is ADDED to the rung's
        // numbers instead of standing in for them. The device pass of 2026-11-11 found this: the
        // current row printed "current" and nothing else, "while every other rung prints '27.5 kg'
        // … it is the one row a user opens the sheet to read, so it should probably keep its
        // numbers". Now it reads "27.5 kg · current".
        // THE WORD IS IN THE MIDDLE NOW, so the numbers never carry it: the row used to read
        // "27.5 kg \u00b7 current", which made the marker compete with the load on the same line and
        // put it on the side the owner explicitly ruled out.
        val summary = prescription
        // THE MIDDLE, WHERE THE WORD LIVES NOW. The row's middle is the one stretch with air in
        // it - between the band chip and the numbers - so a label there reads as a position on
        // the line rather than as a second name for the level (owner, 2026-11-21: not on the
        // right, not beside the level). The label takes the free space and centres itself in it;
        // the numbers keep their place at the end.
        // ONE WORD IN THE MIDDLE, AND IT IS THE STRONGER OF THE TWO. A rung can be both the level
        // the user is on AND the rung where a harder movement is offered; the owner's rule for
        // that case (2026-11-21: *"if the current level is a progressive level then remove the
        // current label and only show the progressive label with the line on the left side of
        // it"*) is that PROGRESSION wins, because it is the one that asks something of the user.
        // The line still says "you are here" - it is drawn from [row.isCurrent], not from the
        // word - so nothing is lost by the word stepping aside.
        val middleLabel = when {
            row.isProgression -> getString("level_progression")
            row.isCurrent -> getString("level_details_current")
            else -> null
        }
        val labelled = middleLabel != null
        if (middleLabel != null) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                MiddleLabelText(middleLabel, rank, ink)
            }
        }
        if (summary.isNotEmpty()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                color = ink?.copy(alpha = 0.9f)
                    ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                modifier = if (labelled) Modifier else Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
        } else if (!labelled) {
            Spacer(modifier = Modifier.weight(1f))
        }

        // THE CHEVRON: the half of the expansion that works where tapping the row means "switch
        // to this level". Drawn only when there is something to unfold, so it is never a control
        // that does nothing.
        val hasSteps = row.stages.any { it.reps.isNotEmpty() }
        if (hasSteps && onToggleExpand != null) {
            val expandLabel = getString(
                if (expanded) "level_details_collapse" else "level_details_expand"
            )
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier
                    .size(28.dp)
                    .semantics {
                        testTag = "level_row_expand_${row.level}"
                        contentDescription = expandLabel
                    }
            ) {
                // The plus that becomes a minus ("arrow type 3"): same footprint as the old
                // triangle, no triangle.
                ExpandGlyph(
                    expanded = expanded,
                    tint = ink ?: rank.color,
                    size = 12.dp
                )
            }
        }
    }
}

/**
 * The band's own name, in a chip solid in its own colour: "Novice", "Elite".
 *
 * THE CHIP IS SOLID rather than a wash because it is the only part of the rank that is words.
 * A 12% wash behind 8sp type is illegible on half the themes; a filled chip is not, and its
 * label is white or near-black - whichever measures better against the fill - so the colour
 * itself can stay exactly the same on all nine themes (owner, 2026-11-21: *"the colors actually
 * look fine when they're completely the same"*).
 */
@Composable
private fun RankNameChip(rank: StrengthTier, outlined: Boolean = false, ink: Color? = null) {
    if (outlined) {
        // THE SAME WORD, AS INK AND A HAIRLINE: a solid chip was a background in the band's
        // colour, which is the thing this frame is dropping.
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, rank.color.copy(alpha = 0.9f), RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = getString(rank.labelKey),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp
                ),
                color = ink ?: rank.color.forLabelOn(MaterialTheme.colorScheme.background),
                maxLines = 1
            )
        }
        return
    }
    // WHITE, ALWAYS. Owner, 2026-11-21: *"make the label white and not black"*. The chip used to
    // pick black or white per band by luminance, so Beginner and Elite printed black while
    // Novice and Intermediate printed white - one label style that looked like two. The fill is
    // now the band's own colour darkened only as far as white needs (4.5:1, the small-text bar),
    // which keeps the five colours recognisable and makes the word identical on every band.
    val fill = rank.color.forWhiteLabel()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(fill)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = getString(rank.labelKey),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.sp
            ),
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * THE WORD IN THE MIDDLE: "CURRENT" or "PROGRESSION", spaced out like a stamp, between the band
 * chip and the numbers.
 *
 * Both words are shipped strings (`level_details_current`, `level_progression`), so they are
 * already translated ("aktuell"/"attuale", "progressione"). "PROGRESSION" used to be a chip
 * beside the numeral; the owner asked for it to look exactly like CURRENT - 2026-11-21: *"make the
 * progression label inside the levels list to show the exact same as the current label"* - so the
 * two are now one component in one place.
 *
 * It is small and quiet on purpose - the line outside the card does the pointing, and the word
 * only has to name what the line points at.
 *
 * ITS INK IS DARKER THAN THE BAND. Drawn in the band's own colour it was ~2.4:1 on Beginner's
 * #8A97A6 against the tinted card - legible on a screenshot, not on a phone in daylight, and well
 * under the 4.5:1 the band chip beside it clears. [forWhiteLabel] is the same darkening the chip
 * uses, so the label and the chip share one ink rule instead of two.
 */
@Composable
private fun MiddleLabelText(text: String, rank: StrengthTier, ink: Color? = null) {
    // THE CARD UNDER THE WORD, not the screen: a row is the band's colour at 12% over the page,
    // and 12% is enough to move the number the ink has to clear.
    val card = lerp(MaterialTheme.colorScheme.background, rank.color, 0.12f)
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp
        ),
        color = ink ?: rank.color.forLabelOn(card),
        maxLines = 1,
        // PROGRESSION IS LONGER THAN CURRENT, so the one place it could collide with the band
        // chip or the numbers gives way rather than pushing them: it shrinks the spacing of its
        // own type (never the words) and only truncates on the narrowest screen.
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * An 8dp word that has to stay readable ON [surface], whichever theme that surface belongs to.
 *
 * [forWhiteLabel] alone was wrong here: it darkens, which is right on Beige and turns the word
 * into near-black on ink in a dark theme. So the direction is chosen by the surface - dark surface,
 * step toward white; light surface, step toward black - and the stepping stops at 4.5:1, the
 * small-text bar, so a band whose colour is already readable keeps its own hue.
 */
private fun Color.forLabelOn(surface: Color): Color {
    val target = if (surface.luminance() < 0.4f) Color.White else Color.Black
    var ink = this
    var step = 0f
    while (step < 0.7f && contrastRatio(ink, surface) < 4.5f) {
        step += 0.05f
        ink = lerp(this, target, step)
    }
    return ink
}

/** WCAG relative-luminance contrast between two opaque colours. */
private fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    val hi = kotlin.math.max(la, lb)
    val lo = kotlin.math.min(la, lb)
    return (hi + 0.05f) / (lo + 0.05f)
}

/**
 * The band colour, darkened just enough for white 8sp type to clear 4.5:1 on it.
 *
 * Measured against the five tiers as they are: Beginner #8A97A6 needs ~24% black, Novice
 * #3FA36B ~20%, Intermediate #3B82D6 ~10%, Advanced and Elite none. The hue is untouched, so
 * the chip still reads as its band next to the row's tint.
 */
private fun Color.forWhiteLabel(): Color {
    var ink = this
    var step = 0f
    while (step < 0.45f && ink.luminance() > 0.20f) {
        step += 0.04f
        ink = lerp(this, Color.Black, step)
    }
    return ink
}

/**
 * The rung this exercise moves to BY ITSELF once its sets are met, or null when
 * there is nothing above it to move to.
 *
 * Null is not a failure here, it is the top of the ladder: the picker lists
 * rungs from 1 up to [com.grafizum.repio.data.ProgressionEngine.effectiveMaxLevel]
 * — the exercise's own humane ceiling, the same number
 * [com.grafizum.repio.data.ProgressionEngine.levelUp] refuses past — so "is the
 * next level in this list" is the engine's own answer to "will finishing this
 * move it up", read from the data the panel is already showing rather than
 * guessed from a level count.
 *
 * WHICH IS THE POINT OF IT BEING A FUNCTION. The alternative — drawing the arrow
 * and printing `current + 1` unconditionally — promises a level-up at the top of
 * a ladder where the engine returns null and the mastery flow takes over, which
 * is the one state where the graphic would be a lie. Pure, so
 * [com.grafizum.repio.LevelDetailsAutoAdvanceTest] can pin that state without a
 * composition.
 */
fun autoLevelTarget(current: Int?, ladder: List<Int>): Int? {
    val from = current ?: return null
    val next = from + 1
    return if (ladder.contains(next)) next else null
}

/** The tick count used when the pattern carries no rep row to count sets in. */
private const val DEFAULT_TICK_COUNT = 3

/**
 * How many set ticks the graphic will draw at most.
 *
 * A pattern row is three values wide in this pool and the card pads toward the
 * routine's own set count, so this is headroom rather than a real case — but it
 * is headroom on a fixed-width row, and an unbounded `repeat` here would push the
 * chip off the edge of a narrow phone instead of merely looking wrong.
 */
private const val MAX_TICKS = 5

/** Test handle for the block: the panel's explanation that the ladder walks itself. */
const val LEVEL_AUTO_BLOCK_TAG = "level_auto_advance"

/** Test handle for one finished-set tick inside it. */
const val LEVEL_AUTO_TICK_TAG = "level_auto_set_tick"

/**
 * The panel's picture of how a level is earned: the sets, then the chip.
 *
 * Owner, 2026-10-09: *"the app should also explain that the levels increase
 * automatically after finishing that exercise (show that graphically the same as
 * the other informations for the level panel)"*. The "other informations" in
 * this sheet are read at a glance — a rung is a level chip, a bar and its
 * prescription — so this says its piece the same way instead of as a paragraph: a
 * tick per working set (the thing the user actually does), an arrow ("and then"),
 * and the level chip this exercise becomes, drawn from
 * [levelPillStyle] so it is literally the same pill as the one on the card rather
 * than a second design of it.
 *
 * [setCount] comes from the pattern's own rep row, so the number of ticks is the
 * number of sets this exercise is prescribed — not a decorative three.
 * [nextLevel] is null at the top of the ladder, where the same picture is drawn
 * without the arrow and [currentLevel] takes the chip's place: finishing it there
 * genuinely keeps it where it is, and that is worth saying rather than showing an
 * ascent that cannot happen.
 */
@Composable
fun LevelAutoAdvanceBlock(
    currentLevel: Int,
    setCount: Int,
    nextLevel: Int?,
    modifier: Modifier = Modifier
) {
    val pillStyle = levelPillStyle(editing = false, progressionAvailable = false)
    val ticks = setCount.coerceIn(1, MAX_TICKS)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .semantics { testTag = LEVEL_AUTO_BLOCK_TAG }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = getString("level_details_auto_title"),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                // One tick per prescribed set: the work, and the only thing the user
                // does. Filled rather than outlined so "finished" is what it reads as.
                repeat(ticks) { index ->
                    if (index > 0) Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .semantics { testTag = LEVEL_AUTO_TICK_TAG }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(14.dp)
                )

                // The chip this exercise becomes - the card's own pill, and its own chip
                // reading ("Level 5"), so the panel teaches the shape the user will see
                // on the card after they finish.
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(
                        pillStyle.borderWidthDp.dp,
                        MaterialTheme.colorScheme.primary
                    ),
                    shadowElevation = pillStyle.shadowElevationDp.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            horizontal = pillStyle.horizontalPaddingDp.dp,
                            vertical = pillStyle.verticalPaddingDp.dp
                        )
                    ) {
                        Text(
                            text = getString("level_word_n", nextLevel ?: currentLevel),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                        if (nextLevel != null) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                if (nextLevel != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = getString("level_details_auto_arrow"),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = getString(
                    if (nextLevel == null) "level_details_auto_top_caption"
                    else "level_details_auto_caption"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
