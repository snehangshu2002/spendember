package com.moneytrail.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** The terminal look is always dark, whatever the phone's own setting is. */
private val Scheme = darkColorScheme(
    primary = Term.green,
    onPrimary = Term.onGreen,
    primaryContainer = Term.greenFill,
    onPrimaryContainer = Term.green,
    secondary = Term.green,
    onSecondary = Term.onGreen,
    secondaryContainer = Term.greenFill,
    onSecondaryContainer = Term.green,
    tertiary = Term.amber,
    onTertiary = Term.surface,
    tertiaryContainer = Term.panel,
    onTertiaryContainer = Term.amber,
    background = Term.surface,
    onBackground = Term.text,
    surface = Term.surface,
    onSurface = Term.text,
    surfaceVariant = Term.panel,
    onSurfaceVariant = Term.muted,
    surfaceTint = Term.panel,
    surfaceContainerLowest = Term.surface,
    surfaceContainerLow = Term.panel,
    surfaceContainer = Term.panel,
    surfaceContainerHigh = Term.panel,
    surfaceContainerHighest = Term.panel,
    outline = Term.muted,
    outlineVariant = Term.border,
    error = Term.red,
    onError = Term.surface,
)

internal val Square = RoundedCornerShape(2.dp)

@Composable
fun MoneyTrailTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        typography = MoneyTypography,
        shapes = Shapes(Square, Square, Square, Square, Square),
        content = content,
    )
}
