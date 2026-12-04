package com.grafizum.repio.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath

/**
 * THE WARM BEIGE MARK, DRAWN FROM THE SITE'S OWN ARTWORK.
 *
 * Laid out from `repio.grafizum.com/public/assets/brand/repio-mark.svg`, on the app's 108-unit
 * adaptive-icon grid. No bitmap and no VectorDrawable: the fills and the 44-copy 45 degree shadow
 * are drawn here, in the units the SVG uses, scaled to whatever box the caller gives.
 *
 * TWO DELIBERATE DEPARTURES FROM THE FILE, both at the owner's request after seeing it on the phone:
 *
 *  1. NO BORDER. The SVG rings the bells with a 0.5 `#6A4421` stroke and floats a blurred
 *     `#E2A15A` halo behind them. At the 80 dp the app draws this mark, both read as a border
 *     drawn round the dumbbell, so neither is drawn - the body is the only thing at the edge.
 *  2. THE OUTER WEIGHTS SIT BEHIND. With no outline to separate them, the collars are a shade
 *     darker than the plates (see [COLLAR_TOP]) and the plates are drawn over them, so the lights
 *     read as the front of the dumbbell and the outer weights as the part it is bolted through.
 *     The pieces still overlap exactly as the SVG has them: no gaps, no spacings.
 *
 * The body ramp is the SVG's own hue lifted about 7% (see [BODY_TOP]); everything else - geometry,
 * shadow reach, fade curve, gradient direction, paint order - is the file's.
 *
 * The SVG crops its viewBox to the mark's own bounds *including* the shadow (x 32.4..84.2,
 * y 31.4..85.4) rather than centring the dumbbell, so the mark sits up and to the left of the box.
 * [RepIoLogoBeige] reproduces that crop, so a square box gets the picture the site shows.
 */
@Composable
fun RepIoLogoBeige(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (size.minDimension <= 0f) return@Canvas
        // The SVG's own viewBox, fitted into the box the way a browser fits `preserveAspectRatio`
        // (meet, centred). `scale` is px per grid unit; ox/oy place grid 0,0.
        val scale = min(size.width / VIEW_WIDTH, size.height / VIEW_HEIGHT)
        // CENTRED ON THE MARK, NOT ON THE CROP. The SVG's viewBox carries the long shadow's room on the
        // right and below it, so fitting that crop dead centre left the dumbbell itself up and to the
        // left of the box's middle (owner, 2026-11-19: *"the dumbbell is off centered ... make sure
        // that it's centered"*). The ink below is the dumbbell and the pulse only; the shadow is
        // allowed to spill past the box, which is what a shadow should do.
        val ox = size.width / 2f - (INK_LEFT + INK_WIDTH / 2f) * scale
        val oy = size.height / 2f - (INK_TOP + INK_HEIGHT / 2f) * scale

        drawLongShadow(scale, ox, oy)
        drawBody(scale, ox, oy)
    }
}

// ---------------------------------------------------------------- the SVG's own numbers

/** viewBox of `repio-mark.svg`: the mark plus its shadow, not the 108 canvas. */
private const val VIEW_LEFT = 32.4f
private const val VIEW_TOP = 31.4f
private const val VIEW_WIDTH = 51.8f
private const val VIEW_HEIGHT = 54.0f

/**
 * What is actually drawn - the five bells (x 34..73, y 33..55.5) and the pulse under them (its 1.5 stroke
 * reaches y 74.6). This, not [VIEW_LEFT], is what the box is centred on.
 */
private const val INK_LEFT = 34.0f
private const val INK_TOP = 33.0f
private const val INK_WIDTH = 39.0f
private const val INK_HEIGHT = 41.6f

private const val PULSE_STROKE = 1.5f   // the path's own stroke-width, caps and joins round
private const val PULSE_CORE_WIDTH = PULSE_STROKE

private const val SHADOW_BLUR = 0.7f    // stdDeviation of #rp-soft
private const val SHADOW_ALPHA = 0.2f   // fill-opacity of the shadow rect
private const val SHADOW_REACH = 11.0f  // translate of the farthest copy
private const val SHADOW_STEPS = 44     // copies in the mask, 1 unit per 0.25
private const val SHADOW_STEP = 0.25f
private const val SHADOW_FADE = 1.4f    // the mask's brightness curve

// The SVG's own body ramp (#8A623A -> #714F2E), lifted about 7% so the mark sits lighter on the
// beige. Same hue, same top-to-bottom spread.
private val BODY_TOP = Color(0xFF946A41)
private val BODY_BOTTOM = Color(0xFF7B5734)
private val LINE_TOP = Color(0xFF906841)

// The outer weights, a shade darker than the plates: 12% down the same ramp. Dark enough to read as
// a separate, recessed piece, light enough to stay in the same beige family.
private val COLLAR_TOP = Color(0xFF855F3A)
private val COLLAR_BOTTOM = Color(0xFF6F4E2F)

// THE BEVEL, one set per pair above. Every weight is filled with four stops instead of two: a light
// band across its top, the body ramp, then a shaded band at its foot. That is what makes the flat
// rectangles read as metal with a round top and a shadow under it, and it costs nothing at draw time
// because it is still one fill per weight.
private val BODY_HIGHLIGHT = Color(0xFFAC8254)
private val BODY_SHADE = Color(0xFF644426)
private val COLLAR_HIGHLIGHT = Color(0xFF987046)
private val COLLAR_SHADE = Color(0xFF583B23)

/** Where the highlight ends and where the foot shade starts, as fractions of each weight's height. */
private const val HIGHLIGHT_STOP = 0.14f
private const val SHADE_STOP = 0.78f

/** The cross-axis shading: how far in from each side it fades out, and how strong it is. */
private const val EDGE_STOP = 0.30f
private const val EDGE_LIGHT_ALPHA = 0.07f
private const val EDGE_SHADE_ALPHA = 0.09f
private val SHADOW = Color(0xFF3A2F27)

/** One rounded rect of #rp-bells, in grid units. [recessed] ones are the darker outer weights. */
private class Bell(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val r: Float,
    val recessed: Boolean = false
)

/**
 * The five bells exactly as the SVG has them: the bar runs under both plates and each collar runs
 * under its plate, so the pieces overlap and the plates are painted last, over the joints.
 *
 * The collars carry [Bell.recessed] instead of a gap: they are filled a shade darker, which is what
 * separates them from the plates now that nothing draws an outline.
 */
private val BELLS = listOf(
    Bell(45.00f, 42.25f, 17.00f, 3.75f, 0.5f),   // bar, running under both plates
    Bell(34.00f, 37f, 4.60f, 14f, 1f, recessed = true),   // outer weights, behind the plates
    Bell(68.40f, 37f, 4.60f, 14f, 1f, recessed = true),
    Bell(38.25f, 33f, 7.50f, 22.5f, 1.2f),       // plates, over everything
    Bell(61.00f, 33f, 7.75f, 22.5f, 1.2f)
)

/** #rp-pulse: x, y pairs, in grid units. */
private val PULSE = floatArrayOf(
    34.7f, 67.1f, 43.75f, 67.1f, 46f, 62.2f, 50f, 73.8f, 54f, 67.1f, 72.3f, 67.1f
)

// ---------------------------------------------------------------- layers

/**
 * THE 45 DEGREE LONG SHADOW.
 *
 * 44 copies of the silhouette, offset 0.25..11 units along (+1,+1), painted FAR to NEAR inside one
 * offscreen layer with [PorterDuff.Mode.SRC]: a nearer copy *replaces* the pixels a farther one
 * put down, so every pixel ends up carrying the alpha of the closest copy that covers it. That is
 * what makes the shadow fade with distance instead of piling up darker the more copies overlap.
 *
 * The alphas are the SVG mask's own numbers: (k/44)^1.4 of 20%, k counting from the farthest copy.
 * (The brief that asked for this described the same curve inverted, "(1-(k-1)/44)^1.4"; read
 * against the file, copy 1 - offset 11 - is rgb(1,1,1) and copy 44 is rgb(255,255,255), so the
 * power rises towards the *nearest* copy and that is what is implemented here.)
 */
private fun DrawScope.drawLongShadow(scale: Float, ox: Float, oy: Float) {
    val silhouette = silhouettePath(scale, ox, oy)
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = SHADOW.toArgb()
            // SRC, not SRC_OVER: see above.
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
            maskFilter = blurFor(SHADOW_BLUR * scale)
        }
        val layer = native.saveLayer(null, null)
        var offset = SHADOW_REACH * scale
        val step = SHADOW_STEP * scale
        for (k in 1..SHADOW_STEPS) {
            paint.alpha = (255f * SHADOW_ALPHA * (k / SHADOW_STEPS.toFloat()).pow(SHADOW_FADE))
                .roundToInt().coerceIn(0, 255)
            silhouette.offset(offset, offset)
            native.drawPath(silhouette, paint)
            silhouette.offset(-offset, -offset)
            offset -= step
        }
        native.restoreToCount(layer)
    }
}

/** The bells as gradient fills, then the pulse's gradient core. Nothing else: no outline, no halo. */
private fun DrawScope.drawBody(scale: Float, ox: Float, oy: Float) {
    for (bell in BELLS) {
        val topLeft = Offset(ox + bell.x * scale, oy + bell.y * scale)
        val bellSize = Size(bell.w * scale, bell.h * scale)
        val highlight = if (bell.recessed) COLLAR_HIGHLIGHT else BODY_HIGHLIGHT
        val top = if (bell.recessed) COLLAR_TOP else BODY_TOP
        val bottom = if (bell.recessed) COLLAR_BOTTOM else BODY_BOTTOM
        val shade = if (bell.recessed) COLLAR_SHADE else BODY_SHADE
        drawRoundRect(
            // The SVG's gradient is objectBoundingBox, so every bell runs its own top-to-bottom
            // ramp; the recessed ones run the same ramp a shade darker, and both carry the bevel.
            brush = Brush.verticalGradient(
                *arrayOf(
                    0f to highlight,
                    HIGHLIGHT_STOP to top,
                    SHADE_STOP to bottom,
                    1f to shade
                ),
                startY = topLeft.y,
                endY = topLeft.y + bellSize.height
            ),
            topLeft = topLeft,
            size = bellSize,
            cornerRadius = CornerRadius(bell.r * scale, bell.r * scale)
        )
        // Second pass, across the short axis: a hair of light down the leading edge and a hair of
        // shade down the trailing one. The vertical ramp alone reads as a flat card lit from above;
        // this is what rounds it into a weight. Both are under 10% and stop well short of the
        // middle, so they shade the piece rather than outline it.
        drawRoundRect(
            brush = Brush.horizontalGradient(
                0f to Color.White.copy(alpha = EDGE_LIGHT_ALPHA),
                EDGE_STOP to Color.Transparent,
                1f - EDGE_STOP to Color.Transparent,
                1f to Color.Black.copy(alpha = EDGE_SHADE_ALPHA)
            ),
            topLeft = topLeft,
            size = bellSize,
            cornerRadius = CornerRadius(bell.r * scale, bell.r * scale)
        )
    }

    drawPath(
        path = pulsePath(scale, ox, oy),
        // #rp-line is userSpaceOnUse, y 62..74 on the 108 grid.
        brush = Brush.verticalGradient(
            colors = listOf(LINE_TOP, BODY_BOTTOM),
            startY = oy + 62f * scale,
            endY = oy + 74f * scale
        ),
        style = Stroke(
            width = PULSE_CORE_WIDTH * scale,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

// ---------------------------------------------------------------- geometry helpers

private fun bellRect(bell: Bell, scale: Float, ox: Float, oy: Float) = RectF(
    ox + bell.x * scale,
    oy + bell.y * scale,
    ox + (bell.x + bell.w) * scale,
    oy + (bell.y + bell.h) * scale
)

private fun pulsePath(scale: Float, ox: Float, oy: Float) = Path().apply {
    moveTo(ox + PULSE[0] * scale, oy + PULSE[1] * scale)
    var i = 2
    while (i < PULSE.size) {
        lineTo(ox + PULSE[i] * scale, oy + PULSE[i + 1] * scale)
        i += 2
    }
}

private fun pulseAndroidPath(scale: Float, ox: Float, oy: Float) = AndroidPath().apply {
    moveTo(ox + PULSE[0] * scale, oy + PULSE[1] * scale)
    var i = 2
    while (i < PULSE.size) {
        lineTo(ox + PULSE[i] * scale, oy + PULSE[i + 1] * scale)
        i += 2
    }
}

/**
 * What the shadow is a shadow OF: the five bells filled, plus the pulse flattened from its 1.5
 * stroke into a fill (the mask strokes `#rp-pulse` and fills nothing).
 *
 * The bells are added as separate subpaths rather than unioned: they no longer touch, so there is
 * nothing to union, and a single Path still means one blurred draw per copy - drawing them one by
 * one would let a blurred edge cut a lighter line into a piece already painted.
 */
private fun silhouettePath(scale: Float, ox: Float, oy: Float): AndroidPath {
    val pulseFill = AndroidPath()
    AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = PULSE_STROKE * scale
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }.getFillPath(pulseAndroidPath(scale, ox, oy), pulseFill)

    return AndroidPath(pulseFill).apply {
        for (bell in BELLS) {
            addRoundRect(
                bellRect(bell, scale, ox, oy),
                bell.r * scale,
                bell.r * scale,
                AndroidPath.Direction.CW
            )
        }
    }
}

/**
 * An SVG `filter: feGaussianBlur stdDeviation="s"` expressed as the radius [BlurMaskFilter] wants.
 *
 * Skia goes the other way with `sigma = 0.57735 * radius + 0.5` (`SkBlurMask::ConvertRadiusToSigma`),
 * so this inverts that instead of guessing. [BlurMaskFilter] is used rather than a RenderEffect
 * because it works on every API level the app supports (24+), while RenderEffect needs 31.
 */
private fun blurFor(sigmaPx: Float): BlurMaskFilter? {
    if (sigmaPx <= 0f) return null
    val radius = ((sigmaPx - 0.5f) / 0.57735f).coerceAtLeast(0.1f)
    return BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
}
