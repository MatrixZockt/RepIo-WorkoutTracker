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
 * THE SHIPPED CURRENT MARK, WHERE THE APP ACTUALLY DRAWS IT: two themes and a narrow phone.
 *
 * The owner asked for the loose ends of the levels redesign to be closed, and two of them were
 * "only the light Beige theme was ever rendered" and "the middle label is a third element in the
 * row - check it on a narrow device". Both are answerable here rather than by opinion, because
 * these frames are the real [LevelDetailRowItem]: BEIGE (what the phone runs), DEVELOPER (the dark
 * scheme the other eight themes borrow their contrasts from), and BEIGE at 360dp - the width a
 * compact phone gets, where "Level 10 · Advanced · CURRENT · 12 kg each" has the least room.
 *
 * The font-scale end of that loose end is already closed in code, not here: `WorkoutTrackerTheme`
 * pins `LocalDensity.fontScale` to `APP_TEXT_SCALE` (1.0), so a phone set to 1.8 draws RepIo at
 * 1.0 and this row cannot be handed a larger sp than the frames below show.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class CurrentMarkContextsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/levels-mark-contexts-2026-11-21").apply { mkdirs() }

    private fun rungs(): List<WorkoutViewModel.LevelDetailRow> = (5..10).map { level ->
        WorkoutViewModel.LevelDetailRow(
            level = level,
            prescribed = null,
            stageReps = listOf(8, 8, 8),
            isCurrent = level == 8,
            isBeyondPlan = false,
            isMax = level == 10,
            tier = ProgressionEngine.strengthTierByPosition(level, 14),
            stages = listOf(
                WorkoutViewModel.LevelStageDetail(1, "I", listOf(8, 8, 8)),
                WorkoutViewModel.LevelStageDetail(2, "II", listOf(9, 8, 8)),
                WorkoutViewModel.LevelStageDetail(3, "III", listOf(9, 9, 8))
            )
        )
    }

    private fun frame(name: String, theme: String, width: Int, title: String) {
        composeTestRule.setContent {
            WorkoutTrackerTheme(themeOption = theme) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(width.dp)
                            .padding(14.dp),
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
                        rungs().forEach { row ->
                            LevelDetailRowItem(
                                row = row,
                                maxSelectableLevel = 14,
                                enabled = false,
                                expanded = false,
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
    fun beigeThePhoneRuns() = frame(
        name = "01-beige-411.png",
        theme = "BEIGE",
        width = 411,
        title = "BEIGE \u00b7 411dp \u00b7 what the phone runs"
    )

    @Test
    fun developerTheDarkScheme() = frame(
        name = "02-developer-411.png",
        theme = "DEVELOPER",
        width = 411,
        title = "DEVELOPER \u00b7 411dp \u00b7 the dark scheme"
    )

    @Test
    fun beigeOnACompactPhone() = frame(
        name = "03-beige-360.png",
        theme = "BEIGE",
        width = 360,
        title = "BEIGE \u00b7 360dp \u00b7 a compact phone"
    )
}
