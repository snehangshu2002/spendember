package com.spendember.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * One set of colours: black with an ember glow by night, soft white by day, orange for both. Meaning is always
 * carried by words and signs as well as colour. ContrastTest checks that every text can be read.
 */
data class Palette(
    /** The page. */
    val surface: Color,
    /** Cards on the page. */
    val panel: Color,
    /** The top of a card, where the light falls. */
    val panelTop: Color,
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
    /** The thin edge where light meets a card. See-through. */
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
    /** The ember's light behind the main thing of a screen. See-through. */
    val glow: Color,
    /** Under cards and buttons. On black nothing shows. */
    val shadow: Color,
)

val LightPalette = Palette(
    surface = Color(0xFFF4F2EE),
    panel = Color(0xFFFFFFFF),
    panelTop = Color(0xFFFFFFFF),
    field = Color(0xFFEAE6DF),
    text = Color(0xFF14120E),
    muted = Color(0xFF5E594E),
    accent = Color(0xFFFF6B1A),
    onAccent = Color(0xFF14120E),
    accentText = Color(0xFFA83C00),
    accentFill = Color(0xFFFFE0CC),
    outline = Color(0x1F14120E),
    line = Color(0xFFE6E1D8),
    income = Color(0xFF1B6B3A),
    warning = Color(0xFF7A4B00),
    warningFill = Color(0xFFFFEBC2),
    danger = Color(0xFFB3261E),
    dangerFill = Color(0xFFFBDDD9),
    glow = Color(0x66FF8A3D),
    shadow = Color(0x33503A28),
)

val DarkPalette = Palette(
    surface = Color(0xFF000000),
    panel = Color(0xFF141211),
    panelTop = Color(0xFF201D1B),
    field = Color(0xFF292523),
    text = Color(0xFFFFFFFF),
    muted = Color(0xFFA8A099),
    accent = Color(0xFFFF6B1A),
    onAccent = Color(0xFF14120E),
    accentText = Color(0xFFFF9254),
    accentFill = Color(0xFF45220C),
    outline = Color(0x24FFFFFF),
    line = Color(0xFF2A2725),
    income = Color(0xFF7FD69B),
    warning = Color(0xFFFFC966),
    warningFill = Color(0xFF3A2B0C),
    danger = Color(0xFFFF9A8F),
    dangerFill = Color(0xFF45170F),
    glow = Color(0x80E2571A),
    shadow = Color(0x00000000),
)

internal val LocalPalette = staticCompositionLocalOf { LightPalette }

/** The colours in use: `Tone.accent`. */
object Tone {
    val surface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surface
    val panel: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panel
    val panelTop: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panelTop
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
    val glow: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.glow
    val shadow: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.shadow
}

/** Fill of main actions and of what is chosen, always with [Palette.onAccent] on it. */
val EMBER_COLORS = listOf(Color(0xFFFF8F45), Color(0xFFF2560D))
val Ember = Brush.verticalGradient(EMBER_COLORS)
