package com.grafizum.repio

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import com.grafizum.repio.data.ExerciseEquipmentTags
import com.grafizum.repio.data.WorkoutTemplates
import com.grafizum.repio.ui.components.EquipmentIcon
import com.grafizum.repio.ui.components.equipmentCategoryIcon
import com.grafizum.repio.ui.components.equipmentTagIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * THE MACHINES DRAW MACHINES.
 *
 * Owner: *"for the machines the icons are not showing the actual machines but random shapes"*.
 * The seven selectorized stations (leg press, lat pulldown, smith, leg extension, leg curl,
 * chest press, seated row) had no branch in [equipmentTagIcon] and fell to
 * `Icons.Outlined.Category` - a triangle, a circle and a square - on every tile of the
 * Machines group. Nothing failed, because a fallback still draws *something*.
 *
 * So the fallback itself is what is asserted against: no stored tag may reach it, every machine
 * tick draws its own picture, and the machine family is drawn in one hand (the Material
 * outlined style of SelfImprovement and FitnessCenter, which the owner named as the target).
 */
class MachineIconTest {

    private val fallback = EquipmentIcon.Vector(Icons.Outlined.Category)

    @Test
    fun noStoredTagFallsBackToTheShapesIcon() {
        // No exceptions: every tag the data can store has a drawing of its own.
        val fallingBack = ExerciseEquipmentTags.ALL_TAGS.filter { equipmentTagIcon(it) == fallback }
        assertEquals("these tags draw the triangle-circle-square fallback", emptyList<String>(), fallingBack)

        // The pre-split chair-or-bench tag is no longer in ALL_TAGS but can still be persisted.
        assertNotEquals(fallback, equipmentTagIcon(ExerciseEquipmentTags.CHAIR_OR_BENCH))
    }

    @Test
    fun theFallbackIsReachedOnlyByAnUnknownString() {
        // A sanity check that the case above is not vacuous: the fallback still exists, and it is
        // exactly what an unknown tag gets.
        assertEquals(fallback, equipmentTagIcon("a_tag_from_a_future_version"))
    }

    @Test
    fun everyMachineTickDrawsItsOwnMachine() {
        val icons = ExerciseEquipmentTags.MACHINE_EQUIPMENT_TAGS.associateWith { equipmentTagIcon(it) }
        for ((tag, icon) in icons) {
            assertTrue("$tag is not drawn from a machine drawable: $icon", icon is EquipmentIcon.Res)
        }
        val ids = icons.values.map { (it as EquipmentIcon.Res).id }
        assertEquals(
            "two machine ticks share one drawing, so one of them shows the wrong machine",
            ids.size,
            ids.toSet().size,
        )
        assertEquals(R.drawable.ic_eq_leg_press, (icons.getValue(ExerciseEquipmentTags.LEG_PRESS_MACHINE) as EquipmentIcon.Res).id)
        assertEquals(R.drawable.ic_eq_lat_pulldown, (icons.getValue(ExerciseEquipmentTags.LAT_PULLDOWN_MACHINE) as EquipmentIcon.Res).id)
        assertEquals(R.drawable.ic_eq_smith, (icons.getValue(ExerciseEquipmentTags.SMITH_MACHINE) as EquipmentIcon.Res).id)
        assertEquals(R.drawable.ic_eq_leg_extension, (icons.getValue(ExerciseEquipmentTags.LEG_EXTENSION_MACHINE) as EquipmentIcon.Res).id)
        assertEquals(R.drawable.ic_eq_leg_curl, (icons.getValue(ExerciseEquipmentTags.LEG_CURL_MACHINE) as EquipmentIcon.Res).id)
        assertEquals(R.drawable.ic_eq_chest_press, (icons.getValue(ExerciseEquipmentTags.CHEST_PRESS_MACHINE) as EquipmentIcon.Res).id)
        assertEquals(R.drawable.ic_eq_seated_row, (icons.getValue(ExerciseEquipmentTags.SEATED_ROW_MACHINE) as EquipmentIcon.Res).id)
    }

    @Test
    fun everyCategoryAChipCanShowHasAGlyph() {
        for (category in WorkoutTemplates.filterableEquipmentCategories) {
            assertNotEquals("the $category chip draws the fallback shapes", fallback, equipmentCategoryIcon(category))
        }
        assertEquals(
            "a Machine chip and the generic machine tick must be the same drawing",
            equipmentTagIcon(ExerciseEquipmentTags.MACHINE_OTHER),
            equipmentCategoryIcon(WorkoutTemplates.EQUIPMENT_MACHINE),
        )
        assertEquals(
            "a Cable chip and the cable tick must be the same drawing",
            equipmentTagIcon(ExerciseEquipmentTags.CABLE_MACHINE),
            equipmentCategoryIcon(WorkoutTemplates.EQUIPMENT_CABLE),
        )
    }

    /**
     * ONE HAND FOR THE WHOLE FAMILY: the Material outlined style is a single FILLED shape on the
     * 24dp / 24-unit grid, never a stroke. A stroked path slipped into one of these would be the
     * thinner line-art style the owner rejected, and would also read as a different family next
     * to its neighbours in the Machines group.
     */
    @Test
    fun theMachineFamilyIsDrawnInTheMaterialOutlinedHand() {
        val files = listOf(
            "ic_eq_machine", "ic_eq_cable", "ic_eq_leg_press", "ic_eq_lat_pulldown", "ic_eq_smith",
            "ic_eq_leg_extension", "ic_eq_leg_curl", "ic_eq_chest_press", "ic_eq_seated_row",
        )
        val drawn = mutableMapOf<String, List<String>>()
        for (file in files) {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(File("src/main/res/drawable/$file.xml")).documentElement
            assertEquals("$file width", "24dp", root.getAttribute("android:width"))
            assertEquals("$file height", "24dp", root.getAttribute("android:height"))
            assertEquals("$file viewport", "24", root.getAttribute("android:viewportWidth"))
            assertEquals("$file viewport", "24", root.getAttribute("android:viewportHeight"))
            val paths = (0 until root.childNodes.length)
                .mapNotNull { root.childNodes.item(it) as? Element }
                .filter { it.tagName == "path" }
            assertTrue("$file draws nothing", paths.isNotEmpty())
            for (path in paths) {
                assertEquals("$file must be filled in opaque black so the tint applies", "#FF000000", path.getAttribute("android:fillColor"))
                assertTrue("$file carries a STROKE - the old thin line-art hand", path.getAttribute("android:strokeWidth").isBlank())
                assertTrue("$file has an empty path", path.getAttribute("android:pathData").isNotBlank())
            }
            drawn[file] = paths.map { it.getAttribute("android:pathData") }
        }
        assertEquals("two machine files draw the same picture", drawn.size, drawn.values.toSet().size)
    }

    /**
     * THE ICONS FOLLOW THE THEME (owner, 2026-11-12). Guarded at the source, the way this project
     * guards drawing code it cannot lay out in a unit test: the shared renderer must default to
     * the theme's glyph tint - Color.Unspecified drew every untinted call site in raw black - and
     * the setup grid's unticked tile must not fall back to the neutral grey.
     */
    @Test
    fun everyEquipmentGlyphIsDrawnInTheThemesColour() {
        val visuals = java.io.File("src/main/java/com/grafizum/repio/ui/components/EquipmentVisuals.kt").readText()
        assertTrue(
            "EquipmentIconImage must default to the theme's tint, not draw the drawable's raw black",
            Regex("""tint: Color = equipmentGlyphTint\(\)""").containsMatchIn(visuals),
        )
        val setup = java.io.File("src/main/java/com/grafizum/repio/ui/screens/FirstTimeSetupScreen.kt").readText()
        val tile = setup.substringAfter("private fun EquipmentIconTile(").substringBefore("Text(")
        assertTrue("the unticked tile's glyph went back to the neutral grey", "colorScheme.onSurfaceVariant" !in tile)
    }
}
