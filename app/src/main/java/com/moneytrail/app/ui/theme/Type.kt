package com.moneytrail.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val base = Typography()

/** Serif for headings, like a printed account book. Everything else stays in the system sans. */
internal val MoneyTypography = base.copy(
    headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.Serif),
    headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.Serif),
    titleLarge = base.titleLarge.copy(fontFamily = FontFamily.Serif),
)

/** Tabular figures, so amounts line up in a column. */
fun TextStyle.asAmount(): TextStyle = copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold)
