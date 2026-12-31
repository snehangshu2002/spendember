package com.spendember.app.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.spendember.app.ui.theme.DarkPalette
import com.spendember.app.ui.theme.LightPalette
import com.spendember.app.ui.theme.Palette
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Widget shapes are drawn from XML colours, which must stay the same as the app's own. */
class WidgetColoursTest {
    @Test
    fun widgetShapesUseTheAppsColours() {
        assertEquals(colours(LightPalette), saved("values"))
        assertEquals(colours(DarkPalette), saved("values-night"))
    }

    private fun colours(c: Palette) = mapOf(
        "panel" to c.panel, "field" to c.field, "field_edge" to c.fieldEdge, "text" to c.text, "muted" to c.muted,
        "faint" to c.faint, "accent" to c.accent, "on_accent" to c.onAccent, "line" to c.line, "warning" to c.warning,
        "info" to c.info,
    ).mapValues { (_, colour) -> hex(colour) }

    /** Only a see-through colour says how much of it shows. */
    private fun hex(colour: Color) = "%08X".format(colour.toArgb()).removePrefix("FF")

    private fun saved(folder: String): Map<String, String> =
        Regex("""name="widget_(\w+)">#(\w{6,8})<""").findAll(File("src/main/res/$folder/widget_colors.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2] }
}
