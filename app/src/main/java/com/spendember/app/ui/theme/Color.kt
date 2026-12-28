package com.spendember.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * One set of colours: warm paper by day, near black by night, orange for both. Meaning is always
 * carried by words and signs as well as colour. ContrastTest checks that every text can be read.
 */
data class Palette(
    /** The page. */
    val surface: Color,
    /** Cards on the page. */
    val panel: Color,
    /** Inputs, choices and quiet buttons. */
    val field: Color,
    val text: Color,
    val muted: Color,
    /** Fill of main actions, always with [onAccent] on it. */
    val accent: Color,
    val onAccent: Color,
    /** Orange that is dark or light enough for text. */
    val accentText: Color,
    /** A soft fill for what is chosen. */
    val accentFill: Color,
    /** Pen line around things, and their hard shadow. */
    val outline: Color,
    /** Thin line between rows. */
    val line: Color,
    /** Money coming in. */
    val income: Color,
    /** Dues and warnings. */
    val warning: Color,
    val warningFill: Color,
    /** Errors and delete only. */
    val danger: Color,
    val dangerFill: Color,
)

val LightPalette = Palette(
    surface = Color(0xFFF3F0E8),
    panel = Color(0xFFFFFFFF),
    field = Color(0xFFE9E4D8),
    text = Color(0xFF14120E),
    muted = Color(0xFF5E594E),
    accent = Color(0xFFFF6B1A),
    onAccent = Color(0xFF14120E),
    accentText = Color(0xFFA83C00),
    accentFill = Color(0xFFFFE0CC),
    outline = Color(0xFF14120E),
    line = Color(0xFFD8D3C4),
    income = Color(0xFF1B6B3A),
    warning = Color(0xFF7A4B00),
    warningFill = Color(0xFFFFEBC2),
    danger = Color(0xFFB3261E),
    dangerFill = Color(0xFFFBDDD9),
)

val DarkPalette = Palette(
    surface = Color(0xFF0E0D0B),
    panel = Color(0xFF1B1916),
    field = Color(0xFF2B2823),
    text = Color(0xFFF3F0E8),
    muted = Color(0xFFB0A99B),
    accent = Color(0xFFFF6B1A),
    onAccent = Color(0xFF14120E),
    accentText = Color(0xFFFF9254),
    accentFill = Color(0xFF45220C),
    outline = Color(0xFFF3F0E8),
    line = Color(0xFF3B382F),
    income = Color(0xFF7FD69B),
    warning = Color(0xFFFFC966),
    warningFill = Color(0xFF3A2B0C),
    danger = Color(0xFFFF9A8F),
    dangerFill = Color(0xFF45170F),
)

internal val LocalPalette = staticCompositionLocalOf { LightPalette }

/** The colours in use: `Tone.accent`. */
object Tone {
    val surface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surface
    val panel: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panel
    val field: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.field
    val text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val onAccent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
    val accentText: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentText
    val accentFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentFill
    val outline: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.outline
    val line: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.line
    val income: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.income
    val warning: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warning
    val warningFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warningFill
    val danger: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.danger
    val dangerFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.dangerFill
}
