package com.grafizum.repio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.screens.LevelCardStyle
import com.grafizum.repio.ui.screens.LevelDetailRowItem
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE LEVEL CARD WITHOUT ITS COLOURED FILL - three ways, drawn by the real row.
 *
 * Owner, 2026-11-21: *"let's drop the full color level cards instead have the border and all the
 * labels be in the color but not the background color"*, and *"show me the color change design
 * first before implementing"*. So nothing here is wired into the sheet: these frames pass
 * [LevelCardStyle] explicitly, the app keeps drawing the tinted card until he picks.
 *
 * What every frame keeps: the same rows (a normal rung, the current one, the open one, the top),
 * the same band colours, the same white band chip rule unless the frame outlines it, and the same
 * word in the middle. What changes is where the colour comes from - the border, the ink, or both.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LevelCardOutlineVariantsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/levels-outline-2026-11-21").apply { mkdirs() }

    private fun rungs(): List<WorkoutViewModel.LevelDetailRow> = (5..12).map { level ->
        WorkoutViewModel.LevelDetailRow(
            level = level,
            prescribed = null,
            stageReps = listOf(8, 8, 8),
            isCurrent = level == 8,
            isBeyondPlan = false,
            isMax = level == 12,
            tier = ProgressionEngine.strengthTierByPosition(level, 14),
            stages = listOf(
                WorkoutViewModel.LevelStageDetail(1, "I", listOf(8, 8, 8)),
                WorkoutViewModel.LevelStageDetail(2, "II", listOf(9, 8, 8)),
                WorkoutViewModel.LevelStageDetail(3, "III", listOf(9, 9, 8))
            )
        )
    }

    private fun frame(name: String, style: LevelCardStyle, title: String, caption: String) {
        composeTestRule.setContent {
            WorkoutTrackerTheme(themeOption = "BEIGE") {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(411.dp)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        rungs().forEach { row ->
                            LevelDetailRowItem(
                                row = row,
                                maxSelectableLevel = 14,
                                enabled = false,
                                // The open rung is the current one, so every frame shows all four
                                // states at once: plain, current, current-and-open, and the top.
                                expanded = row.isCurrent,
                                style = style,
                                onToggleLevel = {},
                                onSelect = {}
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    @Test
    fun aOutlineEveryRung() = frame(
        name = "01-outline-all.png",
        style = LevelCardStyle.OUTLINE,
        title = "A \u00b7 outline on every rung",
        caption = "No fill anywhere. Border and ink in the band colour; the band chip is outlined too."
    )

    @Test
    fun bOutlineCalmList() = frame(
        name = "02-outline-soft.png",
        style = LevelCardStyle.OUTLINE_SOFT,
        title = "B \u00b7 full border only where it matters",
        caption = "Same ink, but only the current and the open rung get a full-strength border."
    )

    @Test
    fun cWhatShipsToday() = frame(
        name = "03-tinted-today.png",
        style = LevelCardStyle.TINTED,
        title = "C \u00b7 what ships today, for comparison",
        caption = "The filled card: the band colour as a 12% wash under every label."
    )
}
