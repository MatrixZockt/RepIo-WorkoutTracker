package com.grafizum.repio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview

/**
 * DEBUG SOURCE SET ONLY - not compiled into a release build.
 *
 * Android Studio preview for [RepIoLogoBeige], on the Warm Beige background the in-app mark sits on.
 * The comparison source is the website's own SVG (`repio-mark.svg`, viewBox 32.4 31.4 51.8 54),
 * rendered at the same box size with `rsvg-convert`.
 */
@Preview(name = "RepIo mark - Warm Beige", widthDp = 180, heightDp = 180, showBackground = true)
@Composable
private fun RepIoLogoBeigePreview() {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFFF7F4EE)),
        contentAlignment = Alignment.Center
    ) {
        RepIoLogoBeige(modifier = Modifier.fillMaxSize())
    }
}
