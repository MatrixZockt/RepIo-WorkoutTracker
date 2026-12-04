package com.grafizum.repio.ui.screens

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.grafizum.repio.ui.components.RepIoLogoBeige
import com.grafizum.repio.ui.screens.workoutWellFill
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.animation.core.tween
import androidx.compose.runtime.key
import com.grafizum.repio.R
import com.grafizum.repio.data.OverallLevelRank
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.components.LocalSafeArea
import com.grafizum.repio.ui.components.appLanguageOptions
import com.grafizum.repio.ui.components.brandTitleStyle
import com.grafizum.repio.ui.components.LocalWindowSize
import com.grafizum.repio.ui.components.RankBadge
import com.grafizum.repio.ui.components.StrengthTier
import com.grafizum.repio.ui.components.STRENGTH_TIERS
import com.grafizum.repio.ui.components.LevelStageLabel
import com.grafizum.repio.ui.theme.LocalThemeKey
import com.grafizum.repio.util.getString
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * THE LEVEL WALKTHROUGH, ONE REAL PIECE OF THE APP PER SWIPE.
 *
 * Approved by the owner on 2026-11-19 as mockup v2 (`design/level-onboarding-redesign-v2.html` in the analysis
 * worktree). It replaces the framed miniatures of design A: instead of a drawing of a screen, every page lays out the
 * app's OWN composable large and centred on a soft stage - the My Workout level card, the five tier rows of the Levels
 * sheet, a stage row of the editor, four rungs of a ladder, the level-lock chip, the editor's three fields, and the Home
 * Overall Level card - with a 3-5 word title and one line under it.
 *
 * EVERY PAGE LOOPS ON ITS OWN CLOCK. The owner asked for the change to keep happening, endlessly, staggered: the climbs
 * and the typing take 3 s (four steps of a ~0.15 s change and a ~0.6 s hold, the last step's change being the drop back,
 * so there is no idle gap), the two-state toggles 2 s, and each page starts 0.35 s after the one before it. Only the
 * SETTLED page animates - seven simultaneous infinite transitions would neither render for free nor read as one idea.
 * With the system animator scale at 0 every page shows its finished state, as the mockup does under `prefers-reduced-
 * motion`.
 *
 * Stage rows and level rows are rebuilt here rather than imported: [StageCard] and [LevelRowContent] are private to
 * LevelDetailsDialog, and this branch's sheet draws a tier staircase instead of the five rows page 2 needs. The cards,
 * fields and badge on pages 1, 5 and 6 ARE the app's own composables.
 */

/** The title and body of one page. Keys only - every word lives in the three strings.xml files. */
private data class OnboardingCopy(val titleKey: String, val bodyKey: String)

private val ONBOARDING_COPIES = listOf(
    OnboardingCopy("onboarding_welcome_title", "onboarding_welcome_body"),
    OnboardingCopy("onboarding_stages_title", "onboarding_stages_body"),
    OnboardingCopy("onboarding_progression_title", "onboarding_progression_body"),
    OnboardingCopy("onboarding_lock_title", "onboarding_lock_body"),
    // THE FIFTH OF SEVEN, BETWEEN THE LEVELS AND THE EDITOR. Owner, 2026-11-19: *"the user should also understand in the
    // onboarding that this is optional and that he can still customize it ... show the user a simple loop where the
    // level system is currently on ... and once the user clicks on the off switch it changes into the custom"*. It sits
    // after the four pages that teach the level system, so the switch is the answer to "and if I don't want that?" -
    // and before the editor page, which shows the typing that switch unlocks.
    OnboardingCopy("onboarding_optional_title", "onboarding_optional_body"),
    OnboardingCopy("onboarding_custom_title", "onboarding_custom_body"),
    OnboardingCopy("onboarding_progress_title", "onboarding_progress_body")
)

/**
 * THE ONE CURVE AND THE ONE LENGTH. Owner, 2026-11-19: *"the animations are not consistent. You have like jumping
 * movements and everything. We need to make the animations truly consistent"*. Every hand-off on every page - a row
 * lifting, a colour changing, a chip closing, a stage stepping, a number arriving - runs on this single symmetric curve
 * over this single length, so nothing moves faster, slower or later than anything else on the screen.
 */
private val PageEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/** How long any one hand-off takes. The same number everywhere, by design. */
private const val CHANGE_MS = 420

/** A typed character's own arrival: shorter than a page hand-off, because a keystroke is not a page change. */
private const val CHAR_MS = 170

/**
 * THE LOOPS ARE SLOW ON PURPOSE. Owner, 2026-11-19: *"make the loops all slower. They are way too fast for the user to
 * comprehend"*, and *"make the switching between those rings less fast"*. So a climb is 5 s and a toggle 3.2 s, with a
 * 450 ms crossing instead of the old 150 ms - long enough to follow the colour change, short enough that the hold is
 * still most of the step.
 */
private const val CLIMB_CYCLE_MS = 5000
private const val TOGGLE_CYCLE_MS = 3200
private const val TYPING_CYCLE_MS = 7600

/** Where the walkthrough is: the brand's load, the welcome, then the seven pages. */
private enum class OnboardingStage { Loading, Welcome, Pages }

/**
 * THE FIRST RUN: A LOAD, A WELCOME, THEN THE SEVEN PAGES.
 *
 * Owner, 2026-11-19: *"before at the beginning of the onboarding before starting it give it a nice loading screen ... after the
 * loading screen just give it a nice welcome to Repio and give the name of the app the same design with the dumbbell being
 * the I ... top left corner and then at the very bottom in the middle under the continue button a label saying made with
 * Grafizum.com"*.
 *
 * The loading screen is the brand mark on the app's own canvas with a thin indicator: a first launch reads as the app
 * waking up rather than as a blank frame, and it is short (1.2 s) because the walkthrough must not feel gated. The welcome
 * carries the site's own lockup - the dumbbell standing in for the "I" of RepIo, top left - and is the only screen with a
 * Continue; the pages after it keep their own Back/Next chrome.
 */
@Composable
fun OnboardingPagerScreen(
    appLanguage: String,
    onLanguageSelected: (String) -> Unit,
    onFinish: () -> Unit
) {
    var stage by remember { mutableStateOf(OnboardingStage.Loading) }
    when (stage) {
        // Both halves of the intro are the SAME composable: the stage prop only drives the fade, so the mark keeps its
        // place in the layout across the switch.
        OnboardingStage.Loading, OnboardingStage.Welcome -> OnboardingIntroScreen(
            stage = stage,
            appLanguage = appLanguage,
            onLanguageSelected = onLanguageSelected,
            onContinue = { stage = OnboardingStage.Pages },
            onLoaded = { stage = OnboardingStage.Welcome }
        )
        OnboardingStage.Pages -> OnboardingPages(
            appLanguage = appLanguage,
            onLanguageSelected = onLanguageSelected,
            onFinish = onFinish
        )
    }
}


/**
 * THE FIRST RUN IS ONE SCREEN THAT FILLS IN, NOT TWO SCREENS THAT REPLACE EACH OTHER.
 *
 * Owner, 2026-11-19: *"make sure during the loading position of the icon of the app has the same position as the welcome
 * ... not two screens separately, but it looks like the button and the welcome are simply shown on that same screen after
 * it's been loaded"*.
 *
 * So there is no cross-fade between two layouts here - there is one layout, drawn from the first frame, whose contents
 * fade in. The mark never moves and never resizes: it is the same `RepioMark` at the same 108 dp in the same column, and
 * because the greeting's slot and the button block are ALWAYS present (transparent, not absent), nothing reflows when the
 * load finishes. What changes is alpha:
 *
 *  - the hairline indicator under the mark fades OUT as the greeting fades IN, in the same reserved slot, so the switch
 *    happens exactly where the eye already is;
 *  - the globe, the Continue button and the maker's line fade in together over 700 ms;
 *  - the mark's load pulse relaxes at the same rate, so it settles instead of stopping.
 *
 * The load still ends on its own after 1.2 s, and the button cannot be pressed until the fade has begun.
 */
@Composable
private fun OnboardingIntroScreen(
    stage: OnboardingStage,
    appLanguage: String,
    onLanguageSelected: (String) -> Unit,
    onContinue: () -> Unit,
    onLoaded: () -> Unit
) {
    val window = LocalWindowSize.current
    val safeArea = LocalSafeArea.current
    val welcomed = stage == OnboardingStage.Welcome
    val reveal by animateFloatAsState(
        targetValue = if (welcomed) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(700, easing = PageEase),
        label = "onboardingIntroReveal"
    )
    val motionOn = animatorsEnabled()
    val pulse = if (motionOn) {
        val transition = rememberInfiniteTransition(label = "onboardingLoad")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.045f,
            animationSpec = infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(900, easing = PageEase),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "onboardingLoadPulse"
        )
        value
    } else 1f
    // The breath belongs to the load. It relaxes to exactly 1 as the welcome appears rather than cutting out.
    val markScale = 1f + (pulse - 1f) * (1f - reveal)

    // THE LOADING LABELS SIT ON THE CENTRE LINE. Owner, 2026-11-19: *"make sure that the labels are all centered
    // vertically like the old label loading screen was/is"*. The lockup could never be centred by the layout alone:
    // it is the top of a block that also reserves the greeting's slot and the empty indicator slot below it, and it
    // sits between two unequal pieces of chrome (the language row above, the button and maker line below), so it
    // landed 42 dp above the middle of the screen. Measured here instead of guessed: the slot's own centre and the
    // screen's centre are read from the layout, and the difference is applied as a translation that relaxes to zero
    // with the reveal - the lockup is dead centre while loading and rises into its welcome position as the greeting
    // arrives, so the marked-up layout is untouched.
    var screenHeightPx by remember { mutableStateOf(0) }
    var slotCentrePx by remember { mutableStateOf(0f) }
    val loadLift = if (screenHeightPx > 0 && slotCentrePx > 0f) {
        (screenHeightPx / 2f) - slotCentrePx
    } else {
        0f
    } * (1f - reveal)

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1200)
        onLoaded()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { screenHeightPx = it.size.height }
            .padding(
                top = window.screenPadding + safeArea.top,
                bottom = window.screenPadding + safeArea.bottom,
                start = window.screenPadding + safeArea.start,
                end = window.screenPadding + safeArea.end
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.weight(1f))
            Box(modifier = Modifier.graphicsLayer { alpha = reveal }) {
                LanguageCorner(appLanguage = appLanguage, onLanguageSelected = onLanguageSelected)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // THE LOAD IS THE WORDMARK, NOT THE LOCKUP. Owner, 2026-11-19: *"for the loading screen don't actually
            // show the logo at all and only show the RepIo label title with the your workout assistant as a subtitle"*.
            // So the load draws "RepIo" in the welcome's own face, with the dumbbell standing in for the I and the
            // tagline under it; the welcome's mark then fades in as the wordmark fades out. Both sit centred in the
            // mark's own 108 dp slot, so the greeting and the button below never move.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    // positionInRoot, not positionInParent: the slot is nested in the weighted middle column, and it is
                    // the screen's own centre the labels have to meet.
                    .onGloballyPositioned { slotCentrePx = it.positionInRoot().y + it.size.height / 2f }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        alpha = 1f - reveal
                        scaleX = markScale
                        scaleY = markScale
                        translationY = loadLift
                    }
                ) {
                    BrandGreeting(
                        text = getString("app_name"),
                        fontSize = 36.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = getString("onboarding_tagline").uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 2.sp
                        ),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                RepioMark(
                    size = 108.dp,
                    withShadow = true,
                    modifier = Modifier.graphicsLayer {
                        alpha = reveal
                        scaleX = markScale
                        scaleY = markScale
                        translationY = loadLift
                    }
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            // The slot under the mark is reserved in both states: the indicator lives in it while loading, the greeting
            // in it once loaded. Reserving it is what keeps the mark from shifting a single pixel when the text appears.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
            ) {
                BrandGreeting(
                    text = getString("onboarding_welcome_headline"),
                    fontSize = 30.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.graphicsLayer { alpha = reveal }
                )
                LinearProgressIndicator(
                    modifier = Modifier
                        .width(96.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .graphicsLayer { alpha = 1f - reveal },
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                )
            }
        }
        // Present from the first frame, transparent until the fade: the button's height is part of the layout that
        // centres the mark, so removing it while loading would move the mark.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = reveal }
        ) {
            Button(
                onClick = onContinue,
                enabled = welcomed,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = getString("onboarding_continue"),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
            Text(
                text = getString("onboarding_made_with"),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    // Owner, 2026-11-19: sit the maker's line lower, so the gap under it is the screen's own margin
                    // (screenPadding + the safe area) instead of that plus half an inline gap. It now reads as the
                    // last line of the screen rather than as a footnote hanging off the button.
                    .padding(top = window.inlineGap * 1.4f, bottom = 0.dp)
            )
        }
    }
}

/**
 * THE MARK, AS THE OFFICIAL ONE.
 *
 * [R.drawable.repio_mark] is the site's own artwork drawn as geometry - outer collars, plates, bar and the pulse line,
 * measured off `repio-mark.webp` on its 256 grid (x 38..212, y 34..218, 10-unit stroke, 7-10 unit radii). No plate, no
 * invented bevel, no extrusion: the official mark is flat, and the only depth on it is the soft shadow it sits on, which
 * is what this draws (a blurred copy, nudged down and right, in the brand's own darkened tone).
 *
 * ON WARM BEIGE NONE OF THAT APPLIES: the beige mark is the site's own coloured artwork - gradient bells, warm rim and
 * the 45 degree long shadow - so it comes from [RepIoLogoBeige], drawn in the SVG's own lifted palette instead of tinted
 * with the scheme's primary. Every other theme keeps the tinted silhouette below.
 *
 * WHY NOT THE VECTOR DRAWABLE HERE: `ic_repio_mark.xml` is the same artwork, but a VectorDrawable has no blur and
 * ignores `android:alpha` on a group, so its shadow can only be a stack of hard-edged silhouettes that stops dead at
 * the end of its reach (owner, 2026-11-19: *"the shading has to not disappear so abrupt but to kind of fade with the
 * white background"*). On screen the mark is therefore drawn by [RepIoLogoBeige], where the shadow is one blurred mask
 * and the fade is real. The drawable stays the icon/monochrome asset.
 */
@Composable
private fun RepioMark(size: Dp, modifier: Modifier = Modifier, withShadow: Boolean = false) {
    if (LocalThemeKey.current.uppercase() == "BEIGE") {
        RepIoLogoBeige(modifier = modifier.size(size))
        return
    }
    val primary = MaterialTheme.colorScheme.primary
    val painter = painterResource(R.drawable.repio_mark)
    Box(modifier = modifier.size(size)) {
        if (withShadow) {
            Image(
                painter = painter,
                contentDescription = null,
                colorFilter = ColorFilter.tint(lerp(primary, Color.Black, 0.12f).copy(alpha = 0.22f)),
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = size * 0.02f, y = size * 0.03f)
                    .blur(radius = size * 0.055f, edgeTreatment = BlurredEdgeTreatment.Unbounded)
            )
        }
        Image(
            painter = painter,
            contentDescription = null,
            colorFilter = ColorFilter.tint(primary),
            modifier = Modifier.matchParentSize()
        )
    }
}

/**
 * THE GREETING, WITH THE DUMBBELL STANDING UP AS THE CAPITAL I.
 *
 * The letter is [R.drawable.repio_dumbbell_upright] - the official dumbbell rotated onto its end and baked into the
 * geometry, so nothing depends on a rotated layer staying inside its old bounds.
 *
 * The size comes from the face, measured on the device rather than guessed: Bricolage's cap height is 0.673 em (a capital
 * W inks 53 px at a 78.8 px em), so the letter is exactly that tall and its foot sits on the baseline. Bearing is 0.07 em
 * a side, the inline margin the site's own wordmark gives its I, and the greeting carries the wordmark's -0.025 em
 * tracking.
 */
@Composable
internal fun BrandGreeting(text: String, fontSize: TextUnit, color: Color, modifier: Modifier = Modifier) {
    val style = TextStyle(
        fontFamily = FontFamily(Font(R.font.bricolage_wordmark)),
        fontSize = fontSize,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.025f).em,
        color = color
    )
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val layout = remember(text, style) {
        measurer.measure(AnnotatedString(text), style, softWrap = false, maxLines = 1)
    }
    val before = remember(text) { text.substringBeforeLast('I') }
    val after = remember(text) { text.substringAfterLast('I') }
    if (!text.contains('I') || before == text) {
        Text(text = text, style = style, modifier = modifier, maxLines = 1)
        return
    }

    val density = LocalDensity.current
    val em = with(density) { fontSize.toPx() }
    val capHeight = em * 0.673f
    // A hair over the cap so the plates read at text sizes, centred on the cap rather than sitting on the baseline
    // (a dumbbell has flat ends; an overshoot is the honest way to match the letters' weight).
    val letterHeight = capHeight * 1.02f
    val letterWidth = letterHeight * (100f / 174f)
    // The gap either side of the letter, in em. The face spaces its own letters at a few hundredths of an em
    // (measured on the device: 5 px between e and p at 36 sp), and the old 0.09 em bearing plus that natural gap
    // left the dumbbell floating in a hole of its own (owner, 2026-11-19: *"too much spacing on the left and right
    // side of the dumbbell ... evenly spaced like the rest of the letters"*). This is that natural gap and no more.
    val bearing = em * 0.02f
    val baseline = layout.getLineBaseline(0)
    val lift = (baseline - (capHeight - letterHeight) / 2f) - layout.size.height

    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        Text(text = before, style = style, maxLines = 1)
        Spacer(modifier = Modifier.width(with(density) { bearing.toDp() }))
        Image(
            painter = painterResource(R.drawable.repio_dumbbell_upright),
            contentDescription = null,
            colorFilter = ColorFilter.tint(color),
            modifier = Modifier
                .size(
                    width = with(density) { letterWidth.toDp() },
                    height = with(density) { letterHeight.toDp() }
                )
                .offset(y = with(density) { lift.toDp() })
        )
        Spacer(modifier = Modifier.width(with(density) { bearing.toDp() }))
        Text(text = after, style = style, maxLines = 1)
    }
}

/** The seven pages themselves: the pager, its dots and its Back/Next. */
@Composable
private fun OnboardingPages(
    appLanguage: String,
    onLanguageSelected: (String) -> Unit,
    onFinish: () -> Unit
) {
    val window = LocalWindowSize.current
    val safeArea = LocalSafeArea.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { ONBOARDING_COPIES.size })
    val isLast = pager.currentPage == ONBOARDING_COPIES.lastIndex
    val motionOn = animatorsEnabled()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(
                top = window.screenPadding + safeArea.top,
                bottom = window.screenPadding + safeArea.bottom,
                start = window.screenPadding + safeArea.start,
                end = window.screenPadding + safeArea.end
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            // THE WORDMARK, NOT A STEP COUNTER. Owner, 2026-11-19: *"instead of the 1/6, 2/6 in the top left corner
            // show the Repio logo at all times in the top left corner. You now have the coding for it so instead of
            // just pasting an image actually use the coding in the top left corner and resize it accordingly of course.
            // So that it has the same size as the other labels in the other corners"*.
            //
            // So it is the same lockup the launch screen and the welcome use - [BrandGreeting], the real wordmark with
            // the dumbbell standing in for the I - drawn at the corner labels' own size (the height of "Skip" on the
            // right), in the same onSurface ink as the title. No bitmap, no second typeface: the mark the
            // reader has just seen on the welcome screen simply stays in the corner of every page.
            BrandGreeting(
                text = getString("app_name"),
                // 14 sp, not the label's own 12: Bricolage's cap is 0.673 em against the UI face's ~0.71, so the same
                // number drew a mark a fifth shorter than "Skip" beside it (measured on the phone: 26 px of ink against
                // 31). 14 sp puts the ink at the labels' height, which is what "the same size as the other labels in
                // the other corners" means.
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.weight(1f))
            // THE CORNER LANGUAGE SWITCH. On a fresh install the walkthrough is the first and only screen, and it
            // ships in three languages: a reader who cannot read the copy has to be able to change it HERE, without
            // first finding Settings inside an app they have not set up yet.
            LanguageCorner(appLanguage = appLanguage, onLanguageSelected = onLanguageSelected)
            if (!isLast) {
                TextButton(onClick = onFinish) {
                    Text(
                        text = getString("onboarding_skip"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { index ->
            OnboardingPage(
                index = index,
                // LIVE AS SOON AS IT IS THE PAGE YOU ARE LOOKING AT. `settledPage` only flips after the settle
                // animation has finished, so an incoming page spent the whole swipe showing its FINISHED state and
                // then dropped back to the first frame the moment it landed - which is exactly the "starts from the
                // end" the owner kept reporting (2026-11-19: *"the animations are still starting from the end and not
                // from the actual beginning when the user switches to the next screen"*). `currentPage` flips as the
                // drag passes half-way, the first moment the page is actually being looked at, and from there it plays
                // forward from zero.
                active = pager.currentPage == index && motionOn
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(window.inlineGap / 2),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = window.sectionSpacing / 2)
        ) {
            repeat(ONBOARDING_COPIES.size) { index ->
                val current = index == pager.currentPage
                Box(
                    modifier = Modifier
                        .size(if (current) 6.dp else 5.dp)
                        .background(
                            color = if (current) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            shape = CircleShape
                        )
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = window.sectionSpacing / 4)
        ) {
            if (pager.currentPage > 0) {
                TextButton(onClick = {
                    scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                }) {
                    Text(
                        text = getString("onboarding_back"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = {
                    if (isLast) onFinish()
                    else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(
                    text = getString(if (isLast) "onboarding_start" else "onboarding_next"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
    }
}

/** The small globe in the top-right corner, opening the app's own language list. */
@Composable
private fun LanguageCorner(appLanguage: String, onLanguageSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Language,
                contentDescription = getString("change_app_language"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            appLanguageOptions().forEach { (code, label) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (code == appLanguage) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onLanguageSelected(code)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** One page: the soft stage with the app's own element, then the title and the one line. */
@Composable
private fun OnboardingPage(index: Int, active: Boolean) {
    val window = LocalWindowSize.current
    val copy = ONBOARDING_COPIES[index]
    // PLAYS FROM THE START, EVERY TIME. An inactive page holds its FINISHED state (that is what reduced motion shows),
    // so activating it used to drag every spring from the last step back to the first - the backwards sweep the owner
    // kept seeing (2026-11-19: *"they're still starting having the first animation being the end to the beginning"*).
    // The fix has to be SYNCHRONOUS: the content is keyed on `active` itself, so the frame that activates a page builds
    // its clocks fresh at target zero. An activation counter in a LaunchedEffect was a frame late, and that one frame
    // was the backwards sweep.
    // THE STAGE IS AS TALL AS ITS CONTENT, up to a cap. It used to be `weight(1f)`, so a page with three rows drew a
    // half-screen empty box around them (owner: *"make the boxes where the loops are displayed adaptive based on how
    // much space they take. I don't want the boxes to be this big"*). Now the surface wraps, the page centres what is
    // left, and only the tallest pages (the level card, the five tier rows) reach the cap.
    val stageMaxHeight = (window.windowHeightDp * 0.46f).dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize()
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = stageMaxHeight)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                // NOT fillMaxSize: that is what made the surface grow to its cap even when the page's content was a
                // third of it. The box asks for the content's own size, the surface wraps it, and the page centres it.
                modifier = Modifier.padding(window.cardPadding * 0.75f)
            ) {
                key(active) {
                  when (index) {
                    0 -> LevelCardPage(active)
                    1 -> StageRepsPage(active)
                    2 -> LadderRowsPage(active)
                    3 -> LevelLockPage(active)
                    4 -> OptionalPage(active)
                    5 -> CustomFieldsPage(active)
                    else -> OverallLevelPage(active)
                  }
                }
            }
        }
        Spacer(modifier = Modifier.height(window.sectionSpacing))
        Text(
            text = getString(copy.titleKey),
            style = brandTitleStyle(MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp
            )),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
        Spacer(modifier = Modifier.height(window.inlineGap / 2))
        Text(
            text = getString(copy.bodyKey),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = window.inlineGap)
        )
    }
}

// ----------------------------------------------------------------------
// 1 · The My Workout level card climbs a rung's stages I -> IV -> VII -> X
//     while the reps go 8 -> 11. The real card, read-only.
// ----------------------------------------------------------------------

/**
 * WHAT THE CARD SHOWS CHANGING. Owner, 2026-11-19: *"the first tab says every exercise has a level and then inside that
 * card it will show how the level changes, the actual level number not the roman number"*. So the four beats are four
 * LEVELS - 7, 8, 9 and 10 - with the reps stepping 8 -> 11 and the stage held at IV, instead of a level pinned at 7
 * while the numeral walked I -> X.
 */
private val PAGE1_LEVELS = listOf(7, 8, 9, 10)
private val PAGE1_REPS = listOf(8, 9, 10, 11)

/** The stage the card sits on while the level ticks up: held, so the number that moves is the level. */
private const val PAGE1_STAGE = 4

@Composable
private fun LevelCardPage(active: Boolean) {
    val index = stepIndex(
        steps = PAGE1_LEVELS.size,
        cycleMillis = CLIMB_CYCLE_MS,
        offsetMillis = 0,
        active = active,
        // An idle page stands at the FIRST frame: the end state was what an incoming page showed before it went live,
        // and a finished page that later restarts reads as running backwards.
        staticIndex = 0
    )
    // THE CARD IS WHAT MOVES. Every advance lands like a rep: a short springy push outwards that settles back, while
    // the stage inside it steps I -> IV. No band sweeps the card and nothing travels top-to-bottom - the motion is the
    // card doing the thing the page describes.
    val p = springFollow(index.toFloat())
    val bump = (1f - 2f * abs(p - p.roundToInt())).coerceIn(0f, 1f)
    // THE NUMBER CHANGES WITH THE CARD, NOT BEFORE IT: the stage and the reps are read off the animated position, so
    // they turn over half-way through the move instead of snapping a frame before the motion starts.
    val shown = p.roundToInt().coerceIn(0, PAGE1_LEVELS.lastIndex)
    val level = PAGE1_LEVELS[shown]
    val reps = PAGE1_REPS[shown]
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.graphicsLayer {
            val scale = 1f + 0.03f * bump
            scaleX = scale
            scaleY = scale
        }
    ) {
    LevelPrescriptionCard(
        exerciseName = "Dumbbell Floor Press",
        level = level,
        stage = PAGE1_STAGE,
        lastStage = 10,
        adjustable = false,
        locked = false,
        targetSets = 3,
        repTargets = List(3) { reps },
        currentSetNumber = 1,
        fallbackReps = reps.toString(),
        primaryText = reps.toString(),
        loadText = "10 kg",
        isTimeBased = false,
        onOpenEditor = {},
        onOpenDetails = {},
        onBlockedTap = {},
        onToggleLock = {},
        progressionAvailable = false,
        progressionTarget = null
    )
    }
}

// ----------------------------------------------------------------------
// 2 · The Levels sheet's five tier rows are climbed, one rank at a time,
//     and each rank STAYS lit behind you.
// ----------------------------------------------------------------------

// ----------------------------------------------------------------------
// 2 · ONE LEVEL, MANY ROMAN NUMERALS. Every stage of a level is a rep
//     count of its own, named by the numeral the card prints.
// ----------------------------------------------------------------------

/**
 * LEVEL 7'S STAGES, ONE SET AT A TIME. Owner, 2026-11-19: *"don't show the stages on each section so that the reps are
 * always the same. Instead show the stages so that the first one showing is 9 8 8, next one is 9 9 8, next one is 9 9 9
 * ... show the more detailed little steps"*. So a stage is not "10 reps on every set" - it adds ONE rep, to ONE set:
 * 8 / 8 / 8, then 9 / 8 / 8, then 9 / 9 / 8, then 9 / 9 / 9. These are the app's own per-set targets, printed in the
 * card's own "9 / 9 / 9" reading.
 */
private val PAGE2_STAGES = listOf(
    1 to listOf(8, 8, 8),
    2 to listOf(9, 8, 8),
    3 to listOf(9, 9, 8),
    4 to listOf(9, 9, 9)
)

@Composable
private fun StageRepsPage(active: Boolean) {
    val index = stepIndex(
        steps = PAGE2_STAGES.size,
        cycleMillis = CLIMB_CYCLE_MS,
        offsetMillis = 0,
        active = active,
        staticIndex = 0
    )
    val shown = springFollow(index.toFloat()).roundToInt().coerceIn(0, PAGE2_STAGES.lastIndex)
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // THE OWNER OF THESE STAGES. Owner, 2026-11-19: *"take the design from the roman numbers so that we are sure
        // that the display is well and fitting with the rest of the pages"*. This is the card's own [LevelStageLabel],
        // so the page teaches the reading the user will meet on their workout card instead of inventing a second one.
        LevelStageLabel(
            level = 7,
            stage = PAGE2_STAGES[shown].first,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
        )
        PAGE2_STAGES.forEachIndexed { i, (stage, targets) ->
            StageRepRow(stage = stage, targets = targets, current = i == shown)
        }
    }
}

@Composable
private fun StageRepRow(stage: Int, targets: List<Int>, current: Boolean) {
    // The ladder row's own language, re-read for reps: the live row takes the primary rim, the 7 dp lift and the shadow
    // under it, and nothing else on the page moves. Same curve, same 420 ms as every other hand-off in the walkthrough.
    val borderColor by animateColorAsState(
        targetValue = if (current) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f),
        animationSpec = tween(durationMillis = CHANGE_MS, easing = PageEase),
        label = "stageRowBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = if (current) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = CHANGE_MS, easing = PageEase),
        label = "stageRowLabel"
    )
    val lift = springFollow(if (current) 1f else 0f)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (current) 1.5.dp else 1.dp, borderColor),
        shadowElevation = (5f * lift).dp,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = -7.dp.toPx() * lift
                val sc = 1f + 0.02f * lift
                scaleX = sc
                scaleY = sc
            }
            .heightIn(min = 54.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // THE NUMERAL IN ITS OWN BOX, the same bordered chip the level card draws: the stage is the thing being
            // counted, and the reader has already seen it in place on the card.
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, borderColor)
            ) {
                Text(
                    text = ProgressionEngine.stageName(stage),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 15.sp),
                    color = labelColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            // THE SETS, IN THE CARD'S OWN READING - "9 / 9 / 8" - so the one extra rep is the thing you can see moving
            // from row to row instead of a summary number that hides it.
            Text(
                text = targets.joinToString(" / "),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = "  " + getString("reps"),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

// ----------------------------------------------------------------------
// 3 · Four levels of one ladder: the weight rises 10 -> 16 kg.
// ----------------------------------------------------------------------

private val PAGE4_LEVELS = listOf(7 to "10 kg", 8 to "12 kg", 9 to "14 kg", 10 to "16 kg")

@Composable
private fun LadderRowsPage(active: Boolean) {
    val index = stepIndex(steps = PAGE4_LEVELS.size, cycleMillis = CLIMB_CYCLE_MS, offsetMillis = 0, active = active, staticIndex = 0)
    // THE WEIGHT GOES UP, SO THE ROW DOES. The level you are on lifts off the list and takes a shadow; the one you were
    // on settles back down. The pile of levels below stays lit, so the loop reads as load added, not as a cursor.
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val shown = springFollow(index.toFloat()).roundToInt()
        PAGE4_LEVELS.forEachIndexed { i, (level, load) ->
            LadderRow(
                level = level,
                load = load,
                current = i == shown
            )
        }
    }
}

@Composable
private fun LadderRow(level: Int, load: String, current: Boolean) {
    // NO TINT ON THE LIVE ROW. A 14% primary wash on the beige surface read as mud (owner, 2026-11-19: *"a horrible
    // selection color"*); the selection is carried by the app's own card language instead - the primary rim, the lift
    // and the shadow under it - so the row stays a clean surface.
    val borderColor by animateColorAsState(
        targetValue = if (current) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f),
        animationSpec = tween(durationMillis = 420, easing = PageEase),
        label = "ladderRowBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = if (current) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 420, easing = PageEase),
        label = "ladderRowLabel"
    )
    // The lift: whichever level is live sits a few dp higher with a shadow under it.
    val lift = springFollow(if (current) 1f else 0f)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (current) 1.5.dp else 1.dp, borderColor),
        shadowElevation = (5f * lift).dp,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = -7.dp.toPx() * lift
                val sc = 1f + 0.02f * lift
                scaleX = sc
                scaleY = sc
            }
            .heightIn(min = 54.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = getString("level_word_n", level),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                color = labelColor,
                maxLines = 1
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = load,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = "  \u00b7  8 / 8 / 8 " + getString("reps"),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ----------------------------------------------------------------------
// 4 · The level-lock chip: open ("Level lock") then closed ("Locked").
// ----------------------------------------------------------------------

@Composable
private fun LevelLockPage(active: Boolean) {
    val step = stepIndex(steps = 2, cycleMillis = TOGGLE_CYCLE_MS, offsetMillis = 0, active = active, staticIndex = 0)
    // THE LOCK CLICKS. The state change itself is a spring, so the second chip does not fade into "Locked" - it snaps
    // and overshoots a little, the way a shackle does, and the arrow leans into it.
    val closed = springFollow(step.toFloat())
    val snap = (1f - abs(closed - 1f)).coerceIn(0f, 1f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        LockChipRow(locked = false, showPencil = true, pop = 1f - snap * 0.02f)
        Icon(
            imageVector = Icons.Default.ArrowDownward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f + 0.65f * closed.coerceIn(0f, 1f)),
            modifier = Modifier
                .padding(vertical = 10.dp)
                .size(26.dp)
                .graphicsLayer { translationY = 3.dp.toPx() * closed }
        )
        LockChipRow(locked = closed > 0.5f, showPencil = false, pop = 1f + snap * 0.05f)
    }
}

/** The card's header arrangement: the level box, the pencil, then the lock chip closing the row. */
@Composable
private fun LockChipRow(locked: Boolean, showPencil: Boolean, pop: Float) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = workoutCardFill(MaterialTheme.colorScheme, true),
        border = BorderStroke(1.dp, workoutCardRim(MaterialTheme.colorScheme, true)),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = pop; scaleY = pop }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    LevelStageLabel(
                        level = 7,
                        stage = 7,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (showPencil) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    if (locked) 1.5.dp else 1.dp,
                    if (locked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = null,
                        tint = if (locked) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = getString(if (locked) "level_locked_short" else "level_lock_short"),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                        color = if (locked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// 5 · THE LEVEL SYSTEM IS OPTIONAL. One switch, and the same three numbers
//     under it change hands: prescribed by the app, or yours to type.
// ----------------------------------------------------------------------

/**
 * HOW LONG THE SWITCH HOLDS EACH SIDE. Two beats of the loop, 2.8 s each: long enough to read both states, and the switch
 * itself crosses in the page's own [CHANGE_MS], so nothing on this card moves at a speed the rest of the walkthrough does
 * not use.
 */
private const val OPTIONAL_CYCLE_MS = 5600

/** The exercise the card is about: the same level and stage the level page above it shows. */
private const val OPTIONAL_LEVEL = 7
private const val OPTIONAL_PRESCRIBED_STAGE = 4

/**
 * THE PAGE THAT SAYS THE LEVEL SYSTEM IS A CHOICE, NOT THE RULES.
 *
 * Owner, 2026-11-19: *"the user should also understand in the onboarding that this is optional and that he can still
 * customize it ... show the user a simple loop where he can have let's say the level system is currently on and it shows
 * with the switch on with the level system under it the way that level system shows and once the user clicks on the off
 * switch it changes into the custom where you can completely customize every set, rep, weight and whatever"*.
 *
 * So the card is one card, with the app's own switch at the top and the exercise underneath it. ON, the numbers are the
 * prescription the workout card prints - the level and stage chip, then 3 sets of 9 / 9 / 9 at 10 kg, filled and
 * untouchable. OFF, the SAME numbers are outlined fields with the unit as a suffix: nothing else changes, which is the
 * point being made - switching the system off doesn't change your training, it hands it over.
 *
 * The switch is not tappable (`onCheckedChange = null`): this is a loop, and a tap that did nothing would be a lie about
 * what the real switch in Settings does. The loop does the tapping for the reader, every 2.8 s.
 */
@Composable
private fun OptionalPage(active: Boolean) {
    // ON FIRST. A page that arrived already off would look like the system ships switched off; the loop opens on the
    // default state and turns it off half-way, so the crossing is always something the reader sees happen.
    val clock = linearClock(cycleMillis = OPTIONAL_CYCLE_MS, offsetMillis = 0, active = active)
    val on = clock < 0.5f
    // TWO PIECES, NOT ONE CARD WITH EVERYTHING IN IT. Owner, 2026-11-19: *"make sure that it has a nice separate display
    // so the level switch is one part of the app and then the other part would be showing how the exercise is being
    // changed ... a small separation indicating that this is not all inside one card"*. So the switch is a card and the
    // exercise is a well under it - the same card-and-well pair the workout screen uses for the exercise itself
    // ([workoutCardFill] / [workoutWellFill]), which is what makes them read as two things rather than one list.
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = workoutCardFill(MaterialTheme.colorScheme, true),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.FormatListNumbered,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = getString("level_system_toggle_title"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = on,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
                // The app's own description of the two states, so the page teaches the exact words the setting uses.
                AnimatedContent(
                    targetState = on,
                    transitionSpec = {
                        fadeIn(tween(durationMillis = CHANGE_MS, easing = PageEase)) togetherWith
                            fadeOut(tween(durationMillis = CHANGE_MS, easing = PageEase))
                    },
                    label = "optionalDescription"
                ) { state ->
                    Text(
                        text = getString(
                            if (state) "level_system_toggle_desc_on" else "level_system_toggle_desc_off"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            }
        }
        // WHAT THE SWITCH CHANGES. Its own well, one gap below the switch, so the reader sees a control and the thing it
        // acts on instead of a single card that happens to contain a switch.
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = workoutWellFill(MaterialTheme.colorScheme, true),
            modifier = Modifier.fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = on,
                transitionSpec = {
                    (fadeIn(tween(durationMillis = CHANGE_MS, easing = PageEase)) togetherWith
                        fadeOut(tween(durationMillis = CHANGE_MS, easing = PageEase)))
                        .using(SizeTransform(clip = false) { _, _ -> tween(durationMillis = CHANGE_MS, easing = PageEase) })
                },
                label = "optionalNumbers",
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    // The two states are a row of boxes and a row of fields, which are not the same height. This
                    // animates the difference on the page's own curve instead of letting the well jump between them.
                    .animateContentSize(tween(durationMillis = CHANGE_MS, easing = PageEase))
            ) { state ->
                if (state) PrescribedNumbers() else CustomNumbers()
            }
        }
    }
}

/** ON: the prescription, printed the way the workout card prints it - the stage chip, then the untouched numbers. */
@Composable
private fun PrescribedNumbers() {
    val caption = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
    // THE LABELS GET AIR ABOVE THEM. Owner, 2026-11-20: *"make sure that the card on the onboarding for
    // the level system has enough spacing between your numbers label and the sets label under it ... so
    // that it has a nice spacing and is not all compressed"*. The chip row and the "Sets / Reps / Weight"
    // labels sat 8 dp apart and each label then touched its own number, so the block read as one dense
    // stack. 14 dp between the two rows, and 3 dp between a label and its number below (see
    // [PrescribedStat]), keeps the same widgets but lets each line breathe.
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelStageLabel(
                level = OPTIONAL_LEVEL,
                stage = OPTIONAL_PRESCRIBED_STAGE,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 15.sp),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = getString("onboarding_optional_prescribed"),
                style = caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrescribedStat(getString("sets"), "3", Modifier.weight(0.7f))
            PrescribedStat(getString("reps"), "9 / 9 / 9", Modifier.weight(1.35f))
            PrescribedStat(getString("weight"), "10 kg", Modifier.weight(1f))
        }
    }
}

/** One prescribed number: a filled box, not a field, because there is nothing here to type into. */
@Composable
private fun PrescribedStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * OFF: the same three numbers as the editor's own fields. Same values, same order, same widths as the boxes above - the
 * only difference is that these are outlined, carry the unit as a suffix, and are yours.
 */
@Composable
private fun CustomNumbers() {
    // Same 14 dp as the ON state (see [PrescribedNumbers]), so the well does not change its rhythm when
    // the switch is turned off.
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = getString("onboarding_optional_custom"),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PagerFieldShell("3", getString("sets"), false, Modifier.weight(0.7f)) { FieldValue("3") }
            PagerFieldShell("9 / 9 / 9", getString("reps"), false, Modifier.weight(1.35f)) { FieldValue("9 / 9 / 9") }
            PagerFieldShell(
                value = "10",
                label = getString("weight"),
                focused = false,
                modifier = Modifier.weight(1f),
                suffix = {
                    Text(
                        text = "kg",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            ) { FieldValue("10") }
        }
    }
}

/** A field's value at rest: the editor's own 16 sp on the surface colour, with no arrival animation of its own. */
@Composable
private fun FieldValue(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1
    )
}

// ----------------------------------------------------------------------
// 6 · The editor's three fields, typed by a caret. The fields are the
//     app's Material outlined ones; the focus is emitted INTO them so the
//     label float and the border come from Material itself.
// ----------------------------------------------------------------------

private const val TYPED_SETS = "3"
private const val TYPED_REPS = "10"
private const val TYPED_WEIGHT = "12.5"

/** The same load in pounds: 12.5 kg = 27.6 lb. */
private const val TYPED_WEIGHT_LB = "27.6"

/**
 * ONE CADENCE, NOT A JITTER. Owner, 2026-11-19: *"the input boxes ... is still showing too fast. It looks like it's just
 * being pasted in instead of actually typed in. It's not consistent"*. The gaps between characters were random
 * (150-260 ms), which read as stutter, and every character blinked on as a whole string swap. Now each character lands
 * exactly [TYPED_CHAR_MS] after the one before it - on every field, every loop - and each glyph fades and rises the last
 * 4 dp into place, so a field fills the way a keyboard fills it.
 */
private const val TYPED_CHAR_MS = 240f

/** When each field starts being typed. The same rhythm carries through all three, and then the unit flips. */
private const val TYPED_SETS_AT = 700f
private const val TYPED_REPS_AT = 1_400f
private const val TYPED_WEIGHT_AT = 2_400f

/** When the weight turns into pounds, and when the form is wiped for the next loop. */
private const val TYPED_UNIT_AT = 4_600f
private const val TYPED_CLEAR_AT = 7_000f

/** How much of [value] has been typed [startMs] after the field took focus. */
private fun typeOut(value: String, startMs: Float, ms: Float): String {
    val landed = ((ms - startMs) / TYPED_CHAR_MS).toInt().coerceIn(0, value.length)
    return value.take(landed)
}

@Composable
private fun CustomFieldsPage(active: Boolean) {
    // 0..1 over the cycle; the typing positions below are read off it in milliseconds. An idle page shows the EMPTY
    // form - the beginning of the loop - rather than the finished one, so a page arriving is never seen at its end.
    val clock = linearClock(cycleMillis = TYPING_CYCLE_MS, offsetMillis = 0, active = active)
    val ms = clock * TYPING_CYCLE_MS
    // THE FORM IS TYPED, THEN IT CHANGES UNITS. Owner, 2026-11-19: *"at the end when the weight is being inputted, I
    // also want the animation to show how the weight can be changed to pounds ... make that implemented in the same
    // loop"*. So after the last character of the load lands, the same field flips to pounds - the number becomes its
    // conversion and the suffix rolls kg -> lb in one hand-off - and only then is the form cleared.
    val cleared = ms >= TYPED_CLEAR_AT
    val setsText = if (cleared) "" else typeOut(TYPED_SETS, TYPED_SETS_AT, ms)
    val repsText = if (cleared) "" else typeOut(TYPED_REPS, TYPED_REPS_AT, ms)
    val weightText = if (cleared) "" else typeOut(TYPED_WEIGHT, TYPED_WEIGHT_AT, ms)
    val pounds = !cleared && ms >= TYPED_UNIT_AT
    val focus = when {
        cleared -> 0
        ms >= TYPED_WEIGHT_AT -> 2
        ms >= TYPED_REPS_AT -> 1
        else -> 0
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            // "(custom)" BESIDE IT. Owner, 2026-11-19: *"for the edit exercise maybe indicated that's only for when switching
            // to custom so make it in parentheses custom"*. This page comes straight after the switch page, and it is the
            // custom half of it: the fields below only exist when the level system is off for that exercise.
            text = getString("onboarding_edit_exercise_custom"),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 2.dp)
        )
        Text(
            text = "Dumbbell Pullover",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PagerNumericField(
                value = setsText,
                label = getString("sets"),
                focused = focus == 0,
                modifier = Modifier.weight(1f)
            )
            PagerNumericField(
                value = repsText,
                label = getString("reps"),
                focused = focus == 1,
                modifier = Modifier.weight(1f)
            )
        }
        PagerWeightField(
            typed = weightText,
            pounds = pounds,
            label = getString("weight"),
            focused = focus == 2,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * THE VALUE, ONE CHARACTER AT A TIME.
 *
 * Each glyph is its own node, keyed by its index, so adding a character never re-renders the ones already there: the new
 * one fades in and rises the last 4 dp on [PageEase] while the rest stand still. That is the difference between a value
 * being typed and a string being pasted in.
 */
@Composable
private fun TypedValue(text: String) {
    val style = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 16.sp,
        color = MaterialTheme.colorScheme.onSurface
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        text.forEachIndexed { index, character ->
            key(index) {
                var arrived by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { arrived = true }
                val alpha by animateFloatAsState(
                    targetValue = if (arrived) 1f else 0f,
                    animationSpec = tween(durationMillis = CHAR_MS, easing = PageEase),
                    label = "typedCharacter"
                )
                Text(
                    text = character.toString(),
                    style = style,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        this.alpha = alpha
                        translationY = (1f - alpha) * 4.dp.toPx()
                    }
                )
            }
        }
    }
}

/**
 * One outlined field, drawn by Material's own decoration box, focused from the OUTSIDE, with the value drawn by whoever
 * calls it - so the weight can change units mid-loop and the other fields can animate their characters in.
 *
 * [CompactNumericField] keeps its interaction source private, so it cannot be told to look focused; this is the same
 * decoration with the source in hand, and the emitted [FocusInteraction] is what floats the label and turns the border
 * primary - the field itself is read-only, so nothing here can open a keyboard on a walkthrough page.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PagerFieldShell(
    value: String,
    label: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    suffix: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focusInteraction = remember { FocusInteraction.Focus() }
    LaunchedEffect(focused) {
        if (focused) interactionSource.emit(focusInteraction)
        else interactionSource.emit(FocusInteraction.Unfocus(focusInteraction))
    }
    BasicTextField(
        value = value,
        onValueChange = {},
        modifier = modifier.defaultMinSizeHeight(),
        interactionSource = interactionSource,
        enabled = true,
        readOnly = true,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            textAlign = TextAlign.Start,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurface
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = {
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = content,
                enabled = true,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                isError = false,
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp) },
                // THE UNIT IS A SUFFIX, NOT PART OF THE CONTENT. Drawn inside the content it sat in the same slot the
                // resting label occupies, so "Weight" and "kg" printed on top of each other; the decoration's own
                // suffix slot lays it out beside the value and keeps the label clear of both.
                suffix = suffix,
                contentPadding = OutlinedTextFieldDefaults.contentPadding()
            )
        }
    )
}

@Composable
private fun PagerNumericField(
    value: String,
    label: String,
    focused: Boolean,
    modifier: Modifier = Modifier
) {
    PagerFieldShell(value = value, label = label, focused = focused, modifier = modifier) {
        TypedValue(value)
    }
}

/** The load field: typed like the others, then rolled over to pounds - number and suffix together. */
@Composable
private fun PagerWeightField(
    typed: String,
    pounds: Boolean,
    label: String,
    focused: Boolean,
    modifier: Modifier = Modifier
) {
    PagerFieldShell(
        value = if (pounds) TYPED_WEIGHT_LB else typed,
        label = label,
        focused = focused,
        modifier = modifier,
        suffix = {
            AnimatedContent(
                targetState = pounds,
                transitionSpec = {
                    (fadeIn(tween(durationMillis = CHANGE_MS, easing = PageEase)) +
                        slideInVertically(tween(durationMillis = CHANGE_MS, easing = PageEase)) { it / 2 }) togetherWith
                        (fadeOut(tween(durationMillis = CHAR_MS, easing = PageEase)) +
                            slideOutVertically(tween(durationMillis = CHANGE_MS, easing = PageEase)) { -it / 2 })
                },
                label = "weightUnit"
            ) { inPounds ->
                Text(
                    text = if (inPounds) "lb" else "kg",
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    ) {
        AnimatedContent(
            targetState = pounds,
            transitionSpec = {
                (fadeIn(tween(durationMillis = CHANGE_MS, easing = PageEase)) +
                    slideInVertically(tween(durationMillis = CHANGE_MS, easing = PageEase)) { it / 2 }) togetherWith
                    (fadeOut(tween(durationMillis = CHAR_MS, easing = PageEase)) +
                        slideOutVertically(tween(durationMillis = CHANGE_MS, easing = PageEase)) { -it / 2 })
            },
            label = "weightValue"
        ) { inPounds ->
            TypedValue(if (inPounds) TYPED_WEIGHT_LB else typed)
        }
    }
}

private fun Modifier.defaultMinSizeHeight(): Modifier = this.heightIn(min = 56.dp)

// ----------------------------------------------------------------------
// 7 · The overall level, unboxed: the number rolls too fast to read while the
//     rank badge on its left walks every rank from E to SS+, exactly as the app
//     ranks them.
// ----------------------------------------------------------------------

/** How long one level of the overall-level roll lasts: short enough to blur, long enough that the loop is not a blur. */
private const val PAGE6_LEVEL_MS = 105

/** The top of the roll - where the ladder ends, so the badge reaches SS+ before it wraps. */
private const val PAGE6_TOP_LEVEL = 100

/** Extra steps spent sitting on the top, so the narrowest band (SS+, six levels) holds as long as the rest. */
private const val PAGE6_TOP_HOLD = 10

@Composable
private fun OverallLevelPage(active: Boolean) {
    // SEVERAL LEVELS, FAST, AND THE BADGE IS THE POINT. Owner, 2026-11-19: *"don't show the background box only show the
    // level and also don't only show one level increase but show multiple level increase but fairly fast so that user
    // doesn't really need to look at the level but looks more at the Rank Letter on the left side of the level which
    // also increases based on the level"*. The overall level IS the app's percent, so the letters come from
    // [OverallLevelRank.of] - 24 and 25 are D, and the run crosses 27.1 where C takes the badge - instead of a table
    // invented for this page.
    // ONE LEVEL AT A TIME, AND THE LETTER TAKES ITS TIME. Owner, 2026-11-19: *"for the level increase I still want
    // you to increase the level by one ... so that it's so fast the user doesn't see it and actually have it take a
    // little bit longer. Don't go through the letters so fast"*. So this is no longer a hand-picked list of stops:
    // it counts 1, 2, 3 ... 100 with nothing skipped, one level every 105 ms - 20 levels a second, which the eye
    // reads as a rolling number rather than as digits - and because a band is ~13.5 levels wide, each letter now
    // holds for about 1.4 s instead of the 0.5 s the stops gave it. The loop is 11.6 s: longer, not busier. The last
    // ten steps sit on the top, because SS+ is the narrowest band in the ladder (six levels) and would otherwise be
    // the one letter that still flashed past.
    val steps = PAGE6_TOP_LEVEL + PAGE6_TOP_HOLD
    val index = stepIndex(
        steps = steps,
        cycleMillis = PAGE6_LEVEL_MS * steps,
        offsetMillis = 0,
        active = active,
        staticIndex = 0
    )
    val level = (index + 1).coerceAtMost(PAGE6_TOP_LEVEL)
    val rank = remember(level) {
        OverallLevelRank.of(level.toDouble())?.rank ?: OverallLevelRank.Letter.E
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        RankBadge(rank = rank, contentDescription = null, size = 46.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = getString("overall_level_label"),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = getString("overall_level_value_format", level),
                style = brandTitleStyle(MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

// ----------------------------------------------------------------------
// THE CLOCKS. One infinite transition per settled page.
// ----------------------------------------------------------------------

/**
 * WHICH STEP THE LOOP IS ON, snapped. The pages no longer read a smoothly interpolated clock: each one takes the index
 * and animates its own elements towards that state on a spring, so the motion belongs to the card instead of a band
 * travelling over it.
 */
@Composable
private fun stepIndex(steps: Int, cycleMillis: Int, offsetMillis: Int, active: Boolean, staticIndex: Int): Int {
    if (!active) return staticIndex
    val clock = linearClock(cycleMillis = cycleMillis, offsetMillis = offsetMillis, active = true)
    return (clock * steps).toInt().coerceIn(0, steps - 1)
}

/**
 * THE SHARED MOTION PRIMITIVE. Follow a changing target with a spring - light damping so it arrives with a little
 * weight and no linear ramp anywhere. Every page's motion is built from this, which is why the walkthrough feels like one
 * hand even though each card moves for its own reason.
 */
@Composable
private fun springFollow(target: Float): Float {
    // EASE IN, EASE OUT, EVERYWHERE. A spring starts at full speed the instant it is released, which is what made the
    // hand-offs feel abrupt even when they were the right length; this is one symmetric curve, so each step of every
    // loop accelerates away and settles into the next (owner, 2026-11-19: *"have each animation have an ease in and
    // ease out effect ... so that the general animation is smooth"*).
    val value by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = CHANGE_MS, easing = PageEase),
        label = "onboardingSpringFollow"
    )
    return value
}

/**
 * A stepped climb: [steps] values held one after another, each entered over [CHANGE_MS].
 *
 * The LAST step's change is the drop back - once the top settles the cycle restarts at 0 - which is what removes the
 * idle gap the owner asked not to have. [staticIndex] is what an idle page (or an animator scale of 0) shows.
 */
@Composable
private fun stepClock(steps: Int, cycleMillis: Int, offsetMillis: Int, active: Boolean, staticIndex: Int): Float {
    if (!active) return staticIndex.toFloat()
    val transition = rememberInfiniteTransition(label = "onboardingStep")
    val value by transition.animateFloat(
        initialValue = 0f,
        targetValue = (steps - 1).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = cycleMillis
                val hold = cycleMillis / steps
                0f at 0
                for (i in 0 until steps) {
                    val settle = i * hold + minOf(CHANGE_MS, hold / 2)
                    val end = (i + 1) * hold
                    i.toFloat() at settle using PageEase
                    i.toFloat() at end
                }
            },
            initialStartOffset = StartOffset(offsetMillis)
        ),
        label = "onboardingStepValue"
    )
    return value
}

/** A two-state toggle: 240 ms in, hold, 240 ms out, hold. 0 at rest, 1 when [on]. */
@Composable
private fun toggleClock(cycleMillis: Int, offsetMillis: Int, active: Boolean, on: Boolean = true): Float {
    if (!active) return if (on) 1f else 0f
    val transition = rememberInfiniteTransition(label = "onboardingToggle")
    val value by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = cycleMillis
                val change = cycleMillis * 12 / 100
                0f at 0
                1f at change using PageEase
                1f at cycleMillis / 2
                0f at cycleMillis / 2 + change using PageEase
            },
            initialStartOffset = StartOffset(offsetMillis)
        ),
        label = "onboardingToggleValue"
    )
    return value
}

/** A plain 0..1 clock, for the typing timeline. Idle shows the finished state (see [CustomFieldsPage]). */
@Composable
private fun linearClock(cycleMillis: Int, offsetMillis: Int, active: Boolean): Float {
    // 0, not 1: an idle page shows the beginning of its loop, never the end of it.
    if (!active) return 0f
    val transition: InfiniteTransition = rememberInfiniteTransition(label = "onboardingLinear")
    val value by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = cycleMillis
                0f at 0 using LinearEasing
                1f at cycleMillis using LinearEasing
            },
            initialStartOffset = StartOffset(offsetMillis)
        ),
        label = "onboardingLinearValue"
    )
    return value
}

/**
 * False when the system animator scale is 0 ("Remove animations").
 *
 * Compose honours the same scale by finishing every animation instantly, which would make an ENDLESS loop restart many
 * times a second instead of standing still - so the pages are switched to their finished state instead, exactly as the
 * mockup does under `prefers-reduced-motion`.
 */
@Composable
private fun animatorsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}
