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

/** All figures are equally wide, so amounts and dates line up in a column and do not shake while they count. */
private const val FIGURES = "tnum"

private fun sans(size: Int, line: Int, weight: FontWeight, spacing: Float = 0f) = TextStyle(
    fontFamily = Sans,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing.em,
    fontFeatureSettings = FIGURES,
)

internal val MoneyTypography = Typography(
    displayLarge = sans(48, 54, FontWeight.Bold, -0.03f),
    // The balance.
    displayMedium = sans(40, 46, FontWeight.Bold, -0.03f),
    // Titles of screens.
    displaySmall = sans(24, 30, FontWeight.SemiBold, -0.02f),
    headlineLarge = sans(24, 30, FontWeight.SemiBold, -0.02f),
    headlineMedium = sans(18, 24, FontWeight.SemiBold, -0.015f),
    headlineSmall = sans(18, 24, FontWeight.SemiBold, -0.015f),
    titleLarge = sans(17, 24, FontWeight.SemiBold, -0.01f),
    // The first line of a row.
    titleMedium = sans(15, 20, FontWeight.Medium),
    // Titles of sections.
    titleSmall = sans(15, 20, FontWeight.SemiBold),
    bodyLarge = sans(15, 22, FontWeight.Normal),
    // The second line of a row.
    bodyMedium = sans(13, 18, FontWeight.Normal),
    bodySmall = sans(13, 18, FontWeight.Normal),
    labelLarge = sans(15, 20, FontWeight.SemiBold),
    labelMedium = sans(13, 18, FontWeight.Medium),
    // Micro labels in capitals.
    labelSmall = sans(11, 16, FontWeight.Medium, 0.06f),
)

/** The number on a card: figures and dots of one width, as if they were pressed into it. */
internal val CardNumber = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.04.em)

fun TextStyle.asAmount(): TextStyle = copy(fontWeight = FontWeight.SemiBold)
