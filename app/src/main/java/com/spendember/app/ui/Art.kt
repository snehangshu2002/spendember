package com.spendember.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.theme.FieldShape
import com.spendember.app.ui.theme.Tone

/** What an empty screen is about. */
enum class Art(val icon: ImageVector) {
    WALLET(Icons.Accounts),
    RECEIPT(Icons.Entries),
    CALENDAR(Icons.Plan),
    PEOPLE(Icons.People),
}

/** A quiet tile with the icon of an empty screen. */
@Composable
fun PictureTile(art: Art, modifier: Modifier = Modifier) {
    Box(
        modifier.size(52.dp).background(Tone.field, FieldShape).border(1.dp, Tone.fieldEdge, FieldShape),
        contentAlignment = Alignment.Center,
    ) { Icon(art.icon, null, Modifier.size(24.dp), tint = Tone.muted) }
}
