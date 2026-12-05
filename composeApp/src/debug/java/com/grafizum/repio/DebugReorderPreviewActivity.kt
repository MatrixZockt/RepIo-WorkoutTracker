package com.grafizum.repio

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grafizum.repio.ui.components.ReorderableList
import com.grafizum.repio.ui.components.ReorderableRow
import com.grafizum.repio.ui.components.ReorderableStrings
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme

/**
 * DEBUG SOURCE SET ONLY - not in any release build.
 *
 * The reorder list as it is meant to feel on a phone, with Monday's ten movements and nothing else
 * on the screen. It exists because the gesture cannot be judged from a still: the lift, the closing
 * gap, the staggered parting, the edge auto-scroll and the drop are all timing, and the real screen
 * is buried under the routine's header and day wheel.
 *
 * Launch it with:
 *   adb shell am start -n com.grafizum.repio/.DebugReorderPreviewActivity
 *
 * It writes nothing. The committed order is printed under the list so a drop can be checked, and
 * the same ids are what the real screen would persist through [WorkoutViewModel.reorderExercises].
 */
class DebugReorderPreviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WorkoutTrackerTheme(themeOption = "BEIGE") {
                ReorderPreview()
            }
        }
    }
}

/** Ten real exercises from Monday, in the order the routine stores them. */
private val PREVIEW_ROWS = listOf(
    ReorderableRow(1, "Dumbbell Bench Press", "Chest · 3 × 8 · 60 s rest"),
    ReorderableRow(2, "Incline Dumbbell Press", "Chest · 3 × 10 · 60 s rest"),
    ReorderableRow(3, "Cable Fly", "Chest · 3 × 12 · 45 s rest"),
    ReorderableRow(4, "Overhead Press", "Shoulders · 3 × 8 · 90 s rest"),
    ReorderableRow(5, "Lateral Raise", "Shoulders · 3 × 15 · 45 s rest"),
    ReorderableRow(6, "Triceps Pushdown", "Triceps · 3 × 12 · 45 s rest"),
    ReorderableRow(7, "Skull Crusher", "Triceps · 3 × 10 · 60 s rest"),
    ReorderableRow(8, "Pull-Up", "Back · 3 × 8 · 90 s rest"),
    ReorderableRow(9, "Barbell Row", "Back · 3 × 10 · 90 s rest"),
    ReorderableRow(10, "Face Pull", "Back · 3 × 15 · 45 s rest")
)

@Composable
private fun ReorderPreview() {
    val colors = MaterialTheme.colorScheme
    val strings = remember {
        ReorderableStrings(listLabel = "Monday's exercises")
    }
    var order by remember { mutableStateOf(PREVIEW_ROWS) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Reorder exercises",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.onBackground
                )
                Text(
                    text = "Hold the grip and drag. Hold it near the top or bottom " +
                        "edge and the list scrolls for you.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }

        Text(
            text = "PREVIEW · nothing is saved",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.primary,
            modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp)
        )

        ReorderableList(
            rows = order,
            strings = strings,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 20.dp),
            onReorder = { ids ->
                // The same shape the routine writes: the ids in their new order.
                order = ids.mapNotNull { id -> order.firstOrNull { it.id == id } }
            }
        )

        Text(
            text = "Order: " + order.joinToString(" → ") { it.label.substringBefore(' ') },
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        )
    }
}
