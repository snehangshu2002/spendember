package com.spendember.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.theme.Ember
import com.spendember.app.ui.theme.Tone

/** What an empty screen is about. */
enum class Art(val icon: ImageVector) {
    WALLET(Icons.Accounts),
    RECEIPT(Icons.Entries),
    CALENDAR(Icons.Plan),
    PEOPLE(Icons.People),
}

private val TILE = RoundedCornerShape(28.dp)

/** Three tiles of glass in the ember's light, for the top of an empty screen. They open once and lean with the phone. */
@Composable
fun PictureBand(art: Art, modifier: Modifier = Modifier) {
    val open by rememberEntrance(100)
    val tilt by rememberTilt()
    val glass = Brush.verticalGradient(listOf(Tone.panelTop, Tone.field))
    val edge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.04f)))
    Box(
        modifier.fillMaxWidth().height(172.dp).emberGlow(reach = 0.42f) { open.coerceIn(0f, 1f) },
        contentAlignment = Alignment.Center,
    ) {
        listOf(-1f, 1f, 0f).forEach { side ->
            val front = side == 0f
            Box(
                Modifier.size(96.dp).graphicsLayer {
                    // The nearer tile moves more than the ones behind it.
                    val near = if (front) 1f else 0.4f
                    translationX = side * 46.dp.toPx() * open + tilt.x * near * 10.dp.toPx()
                    translationY = if (front) tilt.y * 6.dp.toPx() else 10.dp.toPx() * open
                    rotationZ = side * 14f * open
                    rotationY = tilt.x * 16f + side * 18f
                    rotationX = -tilt.y * 12f
                    val scale = if (front) 1f else 0.84f
                    scaleX = scale
                    scaleY = scale
                    cameraDistance = 10f * density
                }.background(if (front) Ember else glass, TILE).border(1.dp, edge, TILE),
                contentAlignment = Alignment.Center,
            ) {
                if (front) Icon(art.icon, null, Modifier.size(44.dp), tint = Tone.onAccent)
            }
        }
    }
}
