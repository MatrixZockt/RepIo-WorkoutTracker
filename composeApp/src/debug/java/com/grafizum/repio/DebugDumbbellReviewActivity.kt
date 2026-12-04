package com.grafizum.repio

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme

/**
 * DEBUG SOURCE SET ONLY.
 *
 * The dumbbell that stands in for the I of RepIo, five ways, so the owner can pick one. Number 1 is the glyph the
 * app ships today (`res/drawable/repio_dumbbell_upright.xml`, untouched) - the other four are drawn here in code and
 * are not in the app anywhere.
 */
class DebugDumbbellReviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WorkoutTrackerTheme(themeOption = "BEIGE") {
                Review()
            }
        }
    }
}

private enum class Glyph { Current, Capsule, Slab, Outline, Beige }

private val VARIANTS = listOf(
    "1  current in the app - unchanged" to Glyph.Current,
    "2  capsule ends, no collars" to Glyph.Capsule,
    "3  slab plates, no collars" to Glyph.Slab,
    "4  outlined parts" to Glyph.Outline,
    "5  the mark's own beige palette" to Glyph.Beige
)

@Composable
private fun Review() {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFFF7F4EE)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text("RepIo - the dumbbell as the I", fontSize = 13.sp, color = ink.copy(alpha = 0.65f))
            VARIANTS.forEach { (label, glyph) ->
                Column {
                    Text(label, fontSize = 11.sp, color = ink.copy(alpha = 0.55f))
                    Wordmark(glyph, 46.sp, ink, Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** "Rep" + the dumbbell as the I + "o", in the wordmark's own face, at the face's cap height. */
@Composable
private fun Wordmark(glyph: Glyph, fontSize: TextUnit, color: Color, modifier: Modifier = Modifier) {
    val style = TextStyle(
        fontFamily = FontFamily(Font(R.font.bricolage_wordmark)),
        fontSize = fontSize,
        letterSpacing = (-0.025f).em,
        color = color
    )
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val layout = remember(style) { measurer.measure(AnnotatedString("Rep"), style, maxLines = 1) }
    val em = with(density) { fontSize.toPx() }
    val cap = em * 0.673f
    val glyphWidth = cap * (101f / 175f)
    val bearing = with(density) { (em * 0.09f).toDp() }
    // The same lift the onboarding's own lockup uses: the letter is cap height and its foot sits on the baseline.
    val baseline = layout.getLineBaseline(0)
    val lift = (baseline - (cap - cap) / 2f) - layout.size.height
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        Text("Rep", style = style, maxLines = 1)
        Spacer(Modifier.width(bearing))
        Canvas(
            modifier = Modifier
                .size(
                    width = with(density) { glyphWidth.toDp() },
                    height = with(density) { cap.toDp() }
                )
                .offset(y = with(density) { lift.toDp() })
        ) { drawGlyph(glyph, color) }
        Spacer(Modifier.width(bearing))
        Text("o", style = style, maxLines = 1)
    }
}

/** The glyph on a 101 x 175 grid: the shipped letter's own measurements, upright. */
private fun DrawScope.drawGlyph(glyph: Glyph, ink: Color) {
    val ux = size.width / 101f
    val uy = size.height / 175f

    fun rounded(x: Float, y: Float, w: Float, h: Float, r: Float, brush: Brush, stroke: Float = 0f) {
        val topLeft = Offset(x * ux, y * uy)
        val sz = Size(w * ux, h * uy)
        val cr = CornerRadius(r * ux, r * uy)
        if (stroke > 0f) {
            drawRoundRect(
                color = (brush as? SolidColor)?.value ?: ink,
                topLeft = topLeft,
                size = sz,
                cornerRadius = cr,
                style = Stroke(width = stroke * ux)
            )
        } else {
            drawRoundRect(brush = brush, topLeft = topLeft, size = sz, cornerRadius = cr)
        }
    }

    val flat = SolidColor(ink)
    val bodyRamp = Brush.verticalGradient(
        listOf(Color(0xFF946A41), Color(0xFF7B5734)),
        startY = 0f,
        endY = size.height
    )
    val collarRamp = Brush.verticalGradient(
        listOf(Color(0xFF855F3A), Color(0xFF6F4E2F)),
        startY = 0f,
        endY = size.height
    )
    val wire = 6f

    when (glyph) {
        Glyph.Current -> {
            rounded(17f, 0f, 66f, 19f, 9.5f, flat)
            rounded(0f, 20f, 101f, 39f, 10f, flat)
            rounded(39f, 58f, 22f, 59f, 4f, flat)
            rounded(0f, 117f, 101f, 39f, 10f, flat)
            rounded(17f, 156f, 66f, 19f, 9.5f, flat)
        }
        Glyph.Capsule -> {
            rounded(4f, 20f, 92f, 39f, 19.5f, flat)
            rounded(44f, 56f, 12f, 63f, 6f, flat)
            rounded(4f, 117f, 92f, 39f, 19.5f, flat)
        }
        Glyph.Slab -> {
            rounded(0f, 26f, 101f, 33f, 7f, flat)
            rounded(39f, 57f, 22f, 61f, 4f, flat)
            rounded(0f, 117f, 101f, 33f, 7f, flat)
        }
        Glyph.Outline -> {
            rounded(17f, 0f, 66f, 19f, 9.5f, flat, wire)
            rounded(0f, 20f, 101f, 39f, 10f, flat, wire)
            rounded(39f, 58f, 22f, 59f, 4f, flat, wire)
            rounded(0f, 117f, 101f, 39f, 10f, flat, wire)
            rounded(17f, 156f, 66f, 19f, 9.5f, flat, wire)
        }
        Glyph.Beige -> {
            rounded(17f, 0f, 66f, 19f, 9.5f, collarRamp, 2.5f)
            rounded(0f, 20f, 101f, 39f, 10f, bodyRamp, 2.5f)
            rounded(39f, 58f, 22f, 59f, 4f, bodyRamp, 2.5f)
            rounded(0f, 117f, 101f, 39f, 10f, bodyRamp, 2.5f)
            rounded(17f, 156f, 66f, 19f, 9.5f, collarRamp, 2.5f)
        }
    }
}
