package com.spendember.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/**
 * One set of colours: neutral obsidian by night, neutral white by day. Ember is only for the main action and for what
 * is active. Red, amber, green and blue say how serious something is, always with words or signs beside them.
 * ContrastTest checks that every text can be read.
 */
data class Palette(
    /** The page. */
    val surface: Color,
    /** Level 1: cards on the page. */
    val panel: Color,
    /** Level 2: inputs, choices and quiet buttons. */
    val field: Color,
    /** Level 3: what floats above the page, such as the bar and dialogs. */
    val raised: Color,
    val text: Color,
    /** Titles of sections. */
    val heading: Color,
    /** Second lines. */
    val muted: Color,
    /** Micro labels only, which repeat what is clear from their place. */
    val faint: Color,
    /** Fill of main actions, always with [onAccent] on it. */
    val accent: Color,
    val accentPressed: Color,
    val onAccent: Color,
    /** Ember that is dark or light enough for text. */
    val accentText: Color,
    /** A soft fill for what is chosen, with [accentEdge] around it. */
    val accentFill: Color,
    val accentEdge: Color,
    /** The hairline around level 1. See-through, as are the next two. */
    val outline: Color,
    /** The hairline around level 2. */
    val fieldEdge: Color,
    /** The light on the upper edge of level 3. */
    val highlight: Color,
    /** Thin line between rows. */
    val line: Color,
    /** The unfilled part of a chart, and bars that are not chosen. */
    val track: Color,
    /** Money coming in, and budgets with room left. */
    val income: Color,
    /** Dues, and what is nearly used up. */
    val warning: Color,
    val warningFill: Color,
    /** Late, over budget, errors and delete. */
    val danger: Color,
    val dangerFill: Color,
    /** What needs a look but is not a problem. */
    val info: Color,
    val infoFill: Color,
    /** The light around the microphone while it listens. See-through. */
    val glow: Color,
    val shadow: Color,
)

private const val TINT = 0.12f

/** A tint mixed with what is behind it, because widgets and the colours of system parts cannot be see-through. */
private fun Color.on(behind: Color, part: Float = TINT) = copy(alpha = part).compositeOver(behind)

private val EMBER = Color(0xFFF97316)
private val EMBER_PRESSED = Color(0xFFEA580C)
private val INK = Color(0xFF09090B)
private val PAPER = Color(0xFFFFFFFF)

val LightPalette = Palette(
    surface = Color(0xFFF4F4F5),
    panel = PAPER,
    field = Color(0xFFECECEF),
    raised = PAPER,
    text = INK,
    heading = Color(0xFF27272A),
    muted = Color(0xFF52525B),
    faint = Color(0xFF63636C),
    accent = EMBER,
    accentPressed = EMBER_PRESSED,
    onAccent = INK,
    accentText = Color(0xFFB93A06),
    accentFill = EMBER.on(PAPER),
    accentEdge = EMBER.copy(alpha = 0.45f),
    outline = Color(0x1409090B),
    fieldEdge = Color(0x1A09090B),
    highlight = Color(0x1409090B),
    line = Color(0xFFE9E9EC),
    track = Color(0xFFE0E0E4),
    income = Color(0xFF04724D),
    warning = Color(0xFF8A4B05),
    warningFill = Color(0xFFF59E0B).on(PAPER),
    danger = Color(0xFFB91C1C),
    dangerFill = Color(0xFFEF4444).on(PAPER),
    info = Color(0xFF0369A1),
    infoFill = Color(0xFF38BDF8).on(PAPER),
    glow = EMBER.copy(alpha = 0.3f),
    shadow = Color(0x2609090B),
)

val DarkPalette = Palette(
    surface = INK,
    panel = Color(0xFF121215),
    field = Color(0xFF1A1A1F),
    raised = Color(0xFF1E1E24),
    text = Color(0xFFFAFAFA),
    heading = Color(0xFFE4E4E7),
    muted = Color(0xFFA1A1AA),
    faint = Color(0xFF71717A),
    accent = EMBER,
    accentPressed = EMBER_PRESSED,
    onAccent = INK,
    accentText = EMBER,
    accentFill = EMBER.on(INK),
    accentEdge = EMBER.copy(alpha = 0.28f),
    outline = Color.White.copy(alpha = 0.07f),
    fieldEdge = Color.White.copy(alpha = 0.09f),
    highlight = Color.White.copy(alpha = 0.12f),
    line = Color.White.on(Color(0xFF121215), 0.06f),
    track = Color(0xFF27272A),
    income = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    warningFill = Color(0xFFF59E0B).on(INK),
    danger = Color(0xFFEF4444),
    dangerFill = Color(0xFFEF4444).on(INK),
    info = Color(0xFF38BDF8),
    infoFill = Color(0xFF38BDF8).on(INK),
    glow = EMBER.copy(alpha = 0.22f),
    shadow = Color(0x99000000),
)

/** The end of a gauge that starts in ember. */
val AMBER = Color(0xFFF59E0B)

/**
 * Categories in charts, in this order: ember, teal, amber, sky, rose, violet. Neighbours stay apart for colour-blind
 * eyes too. Ember beside amber, or sky beside violet, would not.
 */
val CHART_COLORS = listOf(EMBER, Color(0xFF14B8A6), AMBER, Color(0xFF38BDF8), Color(0xFFFB7185), Color(0xFFA78BFA))

internal val LocalPalette = staticCompositionLocalOf { LightPalette }

/** The colours in use: `Tone.accent`. */
object Tone {
    val surface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surface
    val panel: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panel
    val field: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.field
    val raised: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.raised
    val text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val heading: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.heading
    val muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val faint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.faint
    val accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val accentPressed: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentPressed
    val onAccent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
    val accentText: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentText
    val accentFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentFill
    val accentEdge: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentEdge
    val outline: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.outline
    val fieldEdge: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.fieldEdge
    val highlight: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.highlight
    val line: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.line
    val track: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.track
    val income: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.income
    val warning: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warning
    val warningFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warningFill
    val danger: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.danger
    val dangerFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.dangerFill
    val info: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.info
    val infoFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.infoFill
    val glow: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.glow
    val shadow: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.shadow
}
