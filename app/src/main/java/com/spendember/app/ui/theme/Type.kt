package com.spendember.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.spendember.app.R

/** Its licence: docs/licenses. It is bundled, because the app downloads no fonts. */
@OptIn(ExperimentalTextApi::class)
private fun inter(weight: FontWeight) =
    Font(R.font.inter, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** For reading and for amounts. Bengali comes from the phone's own font. */
val Sans = FontFamily(
    inter(FontWeight.Normal), inter(FontWeight.Medium), inter(FontWeight.SemiBold), inter(FontWeight.Bold), inter(FontWeight.ExtraBold),
)

private fun sans(size: Int, line: Int, weight: FontWeight, spacing: Float = 0f) = TextStyle(
    fontFamily = Sans,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing.em,
)

internal val MoneyTypography = Typography(
    displayLarge = sans(56, 62, FontWeight.Bold, -0.045f),
    displayMedium = sans(40, 44, FontWeight.Bold, -0.045f),
    displaySmall = sans(30, 36, FontWeight.Bold, -0.04f),
    headlineLarge = sans(24, 30, FontWeight.SemiBold, -0.03f),
    headlineMedium = sans(20, 26, FontWeight.SemiBold, -0.025f),
    headlineSmall = sans(20, 26, FontWeight.Bold, -0.03f),
    titleLarge = sans(20, 26, FontWeight.Bold, -0.03f),
    titleMedium = sans(16, 22, FontWeight.SemiBold, -0.015f),
    titleSmall = sans(14, 20, FontWeight.SemiBold, -0.01f),
    bodyLarge = sans(16, 24, FontWeight.Normal),
    bodyMedium = sans(14, 20, FontWeight.Normal),
    bodySmall = sans(14, 20, FontWeight.Normal),
    labelLarge = sans(15, 20, FontWeight.SemiBold, -0.01f),
    labelMedium = sans(14, 18, FontWeight.Medium),
    labelSmall = sans(13, 18, FontWeight.Medium),
)

/** Bold tabular figures, so amounts line up in a column. */
fun TextStyle.asAmount(): TextStyle = copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold)
