package com.spendember.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.spendember.app.ui.theme.DarkPalette
import com.spendember.app.ui.theme.LightPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Small text needs a contrast of 4.5 to 1 against what is behind it. */
class ContrastTest {
    @Test
    fun everyTextCanBeRead() {
        val weak = listOf("light" to LightPalette, "dark" to DarkPalette).flatMap { (name, c) ->
            val everywhere = listOf("surface" to c.surface, "panel" to c.panel, "field" to c.field)
            val pairs = listOf("text" to c.text, "heading" to c.heading, "muted" to c.muted, "accentText" to c.accentText)
                .flatMap { ink -> everywhere.map { ink to it } } +
                listOf("income" to c.income, "warning" to c.warning, "danger" to c.danger, "info" to c.info)
                    .flatMap { ink -> everywhere.map { ink to it } } +
                listOf(
                    ("onAccent" to c.onAccent) to ("accent" to c.accent),
                    ("onAccent" to c.onAccent) to ("accentPressed" to c.accentPressed),
                    ("text" to c.text) to ("raised" to c.raised),
                    ("muted" to c.muted) to ("raised" to c.raised),
                    ("text" to c.text) to ("accentFill" to c.accentFill),
                    ("accentText" to c.accentText) to ("accentFill" to c.accentFill),
                    ("warning" to c.warning) to ("warningFill" to c.warningFill),
                    ("danger" to c.danger) to ("dangerFill" to c.dangerFill),
                    ("info" to c.info) to ("infoFill" to c.infoFill),
                ) +
                CardFinish.entries.flatMap { card ->
                    // The name can lie in the lit corner. Quiet words are away from it, under the band and the texture.
                    fun under(light: Float) = card.sheen.copy(alpha = light).compositeOver(card.colors.first())
                    listOf(("ink" to CARD_INK) to (card.name to under(0.3f)), ("quiet" to CARD_QUIET) to (card.name to under(0.2f)))
                }
            pairs.mapNotNull { (ink, fill) ->
                val ratio = contrast(ink.second, fill.second)
                if (ratio < 4.5f) "$name: ${ink.first} on ${fill.first} is $ratio" else null
            }
        }
        assertEquals("", weak.joinToString("\n"))
    }

    /** Micro labels are fainter by choice. They are never the only place that says something. */
    @Test
    fun microLabelsStayVisible() {
        listOf(LightPalette, DarkPalette).forEach { c ->
            listOf(c.surface, c.panel, c.field).forEach { assertTrue("${contrast(c.faint, it)}", contrast(c.faint, it) >= 3.5f) }
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val light = maxOf(a.luminance(), b.luminance())
        val dark = minOf(a.luminance(), b.luminance())
        return (light + 0.05f) / (dark + 0.05f)
    }
}
