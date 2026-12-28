package com.moneytrail.app.ui.theme

import androidx.compose.ui.graphics.Color

/** The terminal palette. Meaning is always carried by words and signs as well as colour. */
object Term {
    val surface = Color(0xFF0B0F0C)
    val panel = Color(0xFF111813)
    val border = Color(0xFF26352B)
    val text = Color(0xFFD7E5DA)
    val muted = Color(0xFF8FA396)

    /** Active items, main actions and money coming in. */
    val green = Color(0xFF4ADE80)
    val onGreen = Color(0xFF00210C)
    val greenFill = Color(0xFF003919)

    /** Dues and warnings. */
    val amber = Color(0xFFFBBF24)

    /** Errors and delete only. */
    val red = Color(0xFFF87171)
}
