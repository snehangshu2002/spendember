package com.spendember.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

// Frosted glass for what floats above a page.

/** Draws as usual, and keeps the picture in [layer] for [frosted]. Must start at the corner of the screen. */
fun Modifier.keepIn(layer: GraphicsLayer?): Modifier = if (layer == null) this else drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** The blur works on a picture this many times smaller in each direction. Nobody can tell, and it costs far less. */
private const val SMALLER = 4f

/** What lies behind this in [page], blurred, under a [tint] that is a little see-through. Null shows only the tint. */
@Composable
fun Modifier.frosted(page: GraphicsLayer?, shape: Shape, tint: Color, blur: Dp = 16.dp): Modifier {
    val glass = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }.clip(shape).drawBehind {
        if (page == null) {
            drawRect(tint.copy(alpha = 1f))
            return@drawBehind
        }
        val radius = blur.toPx() / SMALLER
        glass.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        glass.record(size = IntSize(ceil(size.width / SMALLER).toInt(), ceil(size.height / SMALLER).toInt())) {
            scale(1f / SMALLER, Offset.Zero) { translate(-at.x, -at.y) { drawLayer(page) } }
        }
        scale(SMALLER, Offset.Zero) { drawLayer(glass) }
        drawRect(tint)
    }
}
