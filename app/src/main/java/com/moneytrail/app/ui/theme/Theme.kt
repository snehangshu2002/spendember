package com.moneytrail.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colours Material has no slot for. Meaning is always carried by words and signs as well. */
data class KhataColors(
    val cover: Color,
    val onCover: Color,
    val thread: Color,
    val moneyIn: Color,
)

private val LightKhata = KhataColors(KhataRed, Color(0xFFFFF8F6), Marigold, Color(0xFF17684A))
private val DarkKhata = KhataColors(KhataRedDeep, Color(0xFFFFF1EE), Marigold, Color(0xFF82D4AE))

val LocalKhataColors = staticCompositionLocalOf { LightKhata }

private val LightScheme = lightColorScheme(
    primary = KhataRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF8D9DE),
    onPrimaryContainer = Color(0xFF45081A),
    secondary = Color(0xFF34557C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7E3F3),
    onSecondaryContainer = Ink,
    tertiary = Color(0xFF17684A),
    onTertiary = Color.White,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = PaperShade,
    onSurfaceVariant = InkSoft,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PaperRaised,
    surfaceContainer = PaperShade,
    surfaceContainerHigh = PaperRaised,
    surfaceContainerHighest = PaperShade,
    outline = Color(0xFF6E7B8F),
    outlineVariant = Rule,
    error = Color(0xFFA81B12),
    onError = Color.White,
)

private val DarkScheme = darkColorScheme(
    primary = KhataRedSoft,
    onPrimary = Color(0xFF4A0A18),
    primaryContainer = Color(0xFF6E1A2C),
    onPrimaryContainer = Color(0xFFFFDADF),
    secondary = Color(0xFFA9C6EE),
    onSecondary = Color(0xFF10294A),
    secondaryContainer = Color(0xFF2D4364),
    onSecondaryContainer = Chalk,
    tertiary = Color(0xFF82D4AE),
    onTertiary = Color(0xFF00391F),
    background = Night,
    onBackground = Chalk,
    surface = Night,
    onSurface = Chalk,
    surfaceVariant = NightShade,
    onSurfaceVariant = ChalkSoft,
    surfaceContainerLowest = Night,
    surfaceContainerLow = NightRaised,
    surfaceContainer = NightRaised,
    surfaceContainerHigh = NightShade,
    surfaceContainerHighest = NightShade,
    outline = Color(0xFF8996AB),
    outlineVariant = NightRule,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun MoneyTrailTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalKhataColors provides if (dark) DarkKhata else LightKhata) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = MoneyTypography,
            content = content,
        )
    }
}
