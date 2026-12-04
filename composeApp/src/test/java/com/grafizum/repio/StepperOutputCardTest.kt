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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.ui.components.LevelStepperCard
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE FINAL-OUTPUT LINE, AS SHIPPED.
 *
 * Owner, 2026-11-21: *"I want you to use option 3 but make the sizing and spacing slightly better
 * to match with the rest of the information on that edit screen"*. Option 3 was the quiet line
 * under the steps; what changed is the type: the level now rides in `labelMedium` and the load and
 * reps in `bodySmall`, the same sizes the editor's own "Sets" label and its values use, with a
 * 12 dp gap above and none of the extra hairlines the study drew.
 *
 * The frames are the real stepper with the real numbers the line prints (level 27 of Dumbbell
 * Deadlift, step I, four sets), at the width it ships and at 360 dp where a long value would clip,
 * and once in the dark theme.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class StepperOutputCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/output-card-2026-11-21").apply { mkdirs() }

    private fun frame(
        name: String,
        title: String,
        caption: String,
        theme: String = "BEIGE",
        widthDp: Int = 411
    ) {
        composeTestRule.setContent {
            WorkoutTrackerTheme(themeOption = theme) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(widthDp.dp)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        LevelStepperCard(
                            levelName = "Dumbbell Deadlift",
                            level = 27,
                            maxLevel = 40,
                            selectedStage = 1,
                            repUnitKey = "reps",
                            onSelectLevel = {},
                            onSelectStage = { _, _ -> },
                            onOpenLadder = {},
                            setCount = 4
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    @Test
    fun aTheLineAtItsShippingWidth() = frame(
        name = "05-shipped-411.png",
        title = "3 \u00b7 shipped \u2014 Level 27 \u00b7 30 kg each \u00b7 8 / 8 / 8 / 8 reps",
        caption = "labelMedium level, bodySmall facts, 12dp under the steps \u2014 the editor's own type sizes."
    )

    @Test
    fun bTheLineOnANarrowPhone() = frame(
        name = "06-shipped-360dp.png",
        title = "3b \u00b7 the same line on a 360dp phone",
        caption = "The narrowest supported width \u2014 German is longer, so the facts ellipsise at the end.",
        widthDp = 360
    )

    @Test
    fun cTheLineInTheDarkTheme() = frame(
        name = "07-shipped-dark.png",
        title = "3c \u00b7 the same line, dark theme",
        caption = "Muted facts on the dark surface, the level still in the primary colour.",
        theme = "DEVELOPER"
    )

    @Test
    fun theLineIsActuallyInTheTree() {
        // The tag is what a real integration test would look for, and it proves the branch draws
        // something rather than silently composing nothing.
        frame("tmp-shipped.png", "check", "check")
        composeTestRule.onNodeWithTag("stepper_output_card").assertExists()
        // Two now, not one: the stepper header prints "Level 27" and so does the line under the
        // steps - which is exactly what the card is for, the same answer where the eye lands.
        composeTestRule.onAllNodesWithText("Level 27").assertCountEquals(2)
    }
}
