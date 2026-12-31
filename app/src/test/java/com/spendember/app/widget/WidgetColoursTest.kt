package com.spendember.app.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.spendember.app.ui.theme.DarkPalette
import com.spendember.app.ui.theme.EMBER_COLORS
import com.spendember.app.ui.theme.LightPalette
import com.spendember.app.ui.theme.Palette
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Widget shapes are drawn from XML colours, which must stay the same as the app's own. */
class WidgetColoursTest {
    @Test
    fun widgetShapesUseTheAppsColours() {
        // The ember is the same by day and by night.
        val ember = mapOf("ember_top" to hex(EMBER_COLORS.first()), "ember" to hex(EMBER_COLORS.last()))
        assertEquals(colours(LightPalette) + ember, saved("values"))
        assertEquals(colours(DarkPalette), saved("values-night"))
    }

    private fun colours(c: Palette) = mapOf(
        "panel" to c.panel, "panel_top" to c.panelTop, "field" to c.field, "text" to c.text, "muted" to c.muted,
        "accent" to c.accent, "on_accent" to c.onAccent, "line" to c.line, "warning" to c.warning,
        "warning_fill" to c.warningFill,
    ).mapValues { (_, colour) -> hex(colour) }

    private fun hex(colour: Color) = "%06X".format(colour.toArgb() and 0xFFFFFF)

    private fun saved(folder: String): Map<String, String> =
        Regex("""name="widget_(\w+)">#(\w{6})<""").findAll(File("src/main/res/$folder/widget_colors.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2] }
}
