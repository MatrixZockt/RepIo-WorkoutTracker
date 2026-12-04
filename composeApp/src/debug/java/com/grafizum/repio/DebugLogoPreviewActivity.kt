package com.grafizum.repio

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Text
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grafizum.repio.ui.components.RepIoLogoBeige
import com.grafizum.repio.ui.theme.LocalThemeKey
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme

/**
 * DEBUG SOURCE SET ONLY - not in any release build.
 *
 * Puts [RepIoLogoBeige] on screen at a known size so it can be screenshotted and held against the
 * website's own SVG. The mark otherwise only appears on the onboarding lockup, which a device that
 * has already finished onboarding will not show again without clearing app data, and clearing data
 * is not something a verification run should do.
 *
 * The background is the Warm Beige theme's own `background` (#F7F4EE) so the shadow is judged
 * against the surface it actually sits on.
 */
class DebugLogoPreviewActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WorkoutTrackerTheme(themeOption = "BEIGE") {
                Preview()
            }
        }
    }
}

@Composable
private fun Preview() {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFFF7F4EE)),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // The supplied VectorDrawable beside the Canvas version, same size, same surface.
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("vector", fontSize = 11.sp)
                    Image(
                        painter = painterResource(R.drawable.ic_repio_mark),
                        contentDescription = null,
                        modifier = Modifier.size(168.dp).padding(top = 4.dp)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("canvas", fontSize = 11.sp)
                    RepIoLogoBeige(modifier = Modifier.size(168.dp).padding(top = 4.dp))
                }
            }
            // The onboarding lockup draws this artwork only when the theme resolves to BEIGE, so the
            // resolved key is on screen too - a screenshot then shows the branch's own condition.
            Text(text = "theme = " + LocalThemeKey.current)
        }
    }
}
