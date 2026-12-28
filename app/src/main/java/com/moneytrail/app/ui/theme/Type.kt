package com.moneytrail.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.moneytrail.app.R

/** Bundled, because the app is offline. Licence: docs/licenses/JetBrainsMono-OFL.txt */
val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private fun mono(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

internal val MoneyTypography = Typography(
    displayLarge = mono(40, 48, FontWeight.Bold),
    displayMedium = mono(32, 38, FontWeight.Bold),
    displaySmall = mono(28, 34, FontWeight.Bold),
    headlineLarge = mono(22, 28, FontWeight.Bold),
    headlineMedium = mono(18, 24, FontWeight.Bold),
    headlineSmall = mono(18, 24, FontWeight.Bold),
    titleLarge = mono(18, 24, FontWeight.Bold),
    titleMedium = mono(16, 22, FontWeight.SemiBold),
    titleSmall = mono(14, 20, FontWeight.SemiBold),
    bodyLarge = mono(16, 24, FontWeight.Normal),
    bodyMedium = mono(14, 20, FontWeight.Normal),
    bodySmall = mono(14, 20, FontWeight.Normal),
    labelLarge = mono(14, 20, FontWeight.SemiBold),
    labelMedium = mono(14, 18, FontWeight.Medium),
    labelSmall = mono(12, 16, FontWeight.Medium),
)

/** Bold tabular figures, so amounts line up in a column. */
fun TextStyle.asAmount(): TextStyle = copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold)
