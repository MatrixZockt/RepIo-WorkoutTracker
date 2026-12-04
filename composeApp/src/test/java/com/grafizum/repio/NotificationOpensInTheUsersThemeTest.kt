package com.grafizum.repio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Owner, 2026-12-02 (board task_122s0a6h591t112s68484o0h): *"When clicking on the notification bar
 * to open the app, the theme automatically switch back to default white and beige."*
 *
 * The cause was not the theme picker: a notification's content intent came from
 * `getLaunchIntentForPackage`, which resolves to the enabled LAUNCHER entry - and every colour theme
 * has its own entry (an activity-alias cannot carry a themed splash, so each theme owns a class),
 * with only Beige enabled in the manifest. That entry hands MainActivity its own EXTRA_THEME_KEY, and
 * MainActivity writes whatever arrives into the stored preference silently, because for a launcher
 * tap that extra IS the source of truth. So a notification tap quietly re-wrote the theme to the
 * default cream one.
 *
 * Guarded at the SOURCE, like the project's other drawing-and-intent code: the rule is the shape of
 * the intent, and the shape is what regressed.
 */
class NotificationOpensInTheUsersThemeTest {

    private fun codeOf(relativePath: String): String =
        File("src/main/java/com/grafizum/repio/$relativePath").readText()
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("//[^\\n]*"), "")

    @Test
    fun aNotificationNeverLaunchesThroughAThemeEntry() {
        val code = codeOf("util/NotificationHelper.kt")
        assertFalse(
            "the package launch intent resolves to the default (Beige) theme entry, which " +
                "rewrites the user's theme on open",
            code.contains("getLaunchIntentForPackage"),
        )
        assertTrue(
            "a notification must name MainActivity directly, carrying no theme extra",
            code.contains("Intent(context, com.grafizum.repio.MainActivity::class.java)"),
        )
        assertFalse(
            "no notification may hand MainActivity a theme key",
            code.contains("EXTRA_THEME_KEY"),
        )
    }

    /**
     * And the extra keeps its one legitimate writer: the launcher hand-off. If a future change makes
     * MainActivity stop honouring it, the icon and the theme would drift apart - the same bug from the
     * other side - so this half is pinned too.
     */
    @Test
    fun theLauncherHandOffStillOwnsTheThemeExtra() {
        val activity = codeOf("MainActivity.kt")
        assertTrue(
            "the launcher entry's theme must still reach the preference",
            activity.contains("getStringExtra(ThemeLauncherEntry.EXTRA_THEME_KEY)"),
        )
        assertTrue(
            "the hand-off must hand a theme",
            codeOf("AppActivityVariants.kt").contains("putExtra(EXTRA_THEME_KEY, themeKey)"),
        )
    }
}
