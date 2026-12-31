package com.spendember.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// The few icons the app needs, drawn as rounded lines on a 24 by 24 grid.

private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

object Icons {
    val Home = icon("home", "M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val Entries = icon("entries", "M4 6h16M4 12h16M4 18h10")
    val Plan = icon("plan", "M4 6h16v14H4zM4 11h16M8.5 3.5V8M15.5 3.5V8")
    val People = icon(
        "people",
        "M9 4.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7zM2.5 20c0-4 3-5.5 6.5-5.5s6.5 1.5 6.5 5.5" +
            "M16 5a3.5 3.5 0 0 1 0 6.2M18.5 15c2 .8 3 2.6 3 5",
    )
    val Accounts = icon("accounts", "M4 8h16v12H4zM4 8l12-4v4M15.5 14h.5")
    val Bank = icon("bank", "M4 9.5l8-5.5 8 5.5zM6 10v7M10 10v7M14 10v7M18 10v7M4 20h16")
    val Cash = icon("cash", "M3 7h18v10H3zM12 9.8a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 1 0 0-4.4M6.5 12h.01M17.5 12h.01")
    val In = icon("in", "M17 7L7 17M7 9v8h8")
    val Out = icon("out", "M7 17L17 7M9 7h8v8")
    val Swap = icon("swap", "M7 4L4 7l3 3M4 7h14M17 14l3 3-3 3M20 17H6")
    val Unclear = icon("unclear", "M9 9a3 3 0 1 1 4.2 2.8c-.8.4-1.2 1-1.2 2.2M12 17.5h.01")
    val Reports = icon("reports", "M5 20v-7M12 20V4M19 20v-11")
    val Back = icon("back", "M19 12H5M11 6l-6 6 6 6")
    val Forward = icon("forward", "M9 6l6 6-6 6")
    val Plus = icon("plus", "M12 5v14M5 12h14")
    val Close = icon("close", "M6 6l12 12M18 6L6 18")
    val Check = icon("check", "M5 12.5l4.5 4.5L19 7.5")
    val Mic = icon(
        "mic",
        "M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3",
    )
    val Settings = icon(
        "settings",
        "M4 7h9M17 7h3M15 5a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM4 17h3M11 17h9M9 15a2 2 0 1 0 0 4a2 2 0 1 0 0-4z",
    )
    val Sun = icon(
        "sun",
        "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4" +
            "M17.3 17.3l1.4 1.4M18.7 5.3l-1.4 1.4M6.7 17.3l-1.4 1.4",
    )
    val Moon = icon("moon", "M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z")
}
