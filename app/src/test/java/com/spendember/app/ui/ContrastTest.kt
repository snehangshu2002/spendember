package com.spendember.app.ui

import androidx.compose.ui.graphics.luminance
import com.spendember.app.ui.theme.DarkPalette
import com.spendember.app.ui.theme.EMBER_COLORS
import com.spendember.app.ui.theme.LightPalette
import org.junit.Assert.assertEquals
import org.junit.Test

/** Small text needs a contrast of 4.5 to 1 against what is behind it. */
class ContrastTest {
    @Test
    fun everyTextCanBeRead() {
        val weak = listOf("light" to LightPalette, "dark" to DarkPalette).flatMap { (name, c) ->
            val everywhere = listOf("surface" to c.surface, "panel" to c.panel, "panelTop" to c.panelTop, "field" to c.field)
            val pairs = listOf("text" to c.text, "muted" to c.muted, "accentText" to c.accentText)
                .flatMap { ink -> everywhere.map { ink to it } } +
                listOf("income" to c.income, "warning" to c.warning, "danger" to c.danger)
                    .flatMap { ink -> everywhere.map { ink to it } } +
                listOf(
                    ("onAccent" to c.onAccent) to ("accent" to c.accent),
                    ("text" to c.text) to ("accentFill" to c.accentFill),
                    ("accentText" to c.accentText) to ("accentFill" to c.accentFill),
                    ("warning" to c.warning) to ("warningFill" to c.warningFill),
                    ("danger" to c.danger) to ("dangerFill" to c.dangerFill),
                ) +
                EMBER_COLORS.map { ("onAccent" to c.onAccent) to ("ember" to it) } +
                CardColors.entries.flatMap { card -> card.colors.map { ("card ink" to CARD_INK) to (card.name to it) } }
            pairs.mapNotNull { (ink, fill) ->
                val light = maxOf(ink.second.luminance(), fill.second.luminance())
                val dark = minOf(ink.second.luminance(), fill.second.luminance())
                val ratio = (light + 0.05f) / (dark + 0.05f)
                if (ratio < 4.5f) "$name: ${ink.first} on ${fill.first} is $ratio" else null
            }
        }
        assertEquals("", weak.joinToString("\n"))
    }
}
