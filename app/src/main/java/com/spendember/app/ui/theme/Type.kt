package com.spendember.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.spendember.app.R

/** Bundled, because the app downloads nothing. Licence: docs/licenses/JetBrainsMono-OFL.txt */
val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private fun sans(size: Int, line: Int, weight: FontWeight, spacing: Float = 0f) = TextStyle(
    fontFamily = FontFamily.Default,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing.sp,
)

/** The phone's own font for reading; [Mono] only for small labels. */
internal val MoneyTypography = Typography(
    displayLarge = sans(44, 50, FontWeight.Bold, -1f),
    displayMedium = sans(38, 44, FontWeight.Bold, -1f),
    displaySmall = sans(30, 36, FontWeight.Bold, -0.5f),
    headlineLarge = sans(24, 30, FontWeight.Bold, -0.5f),
    headlineMedium = sans(20, 26, FontWeight.Bold, -0.25f),
    headlineSmall = sans(20, 26, FontWeight.Bold, -0.25f),
    titleLarge = sans(20, 26, FontWeight.Bold, -0.25f),
    titleMedium = sans(16, 22, FontWeight.SemiBold),
    titleSmall = sans(14, 20, FontWeight.SemiBold),
    bodyLarge = sans(16, 24, FontWeight.Normal),
    bodyMedium = sans(14, 20, FontWeight.Normal),
    bodySmall = sans(14, 20, FontWeight.Normal),
    labelLarge = sans(15, 20, FontWeight.SemiBold),
    labelMedium = sans(14, 18, FontWeight.Medium),
    labelSmall = TextStyle(
        fontFamily = Mono, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp,
    ),
)

/** Bold tabular figures, so amounts line up in a column. */
fun TextStyle.asAmount(): TextStyle = copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold)
