package com.spendember.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.theme.Tone

// The pictures: black pen lines, paper and one orange thing in each. Drawn on a 200 by 120 sheet.

enum class Art { WALLET, RECEIPT, CALENDAR, PEOPLE }

/** A picture on a darker strip, for the top of a card. Its parts pop up one after another. */
@Composable
fun PictureBand(art: Art, modifier: Modifier = Modifier) {
    val edge = Tone.outline
    Box(
        modifier.fillMaxWidth().clipToBounds().background(Tone.field)
            .drawBehind { drawLine(edge, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val time by rememberEntrance(150, tween(1000, easing = LinearEasing))
        val ink = Tone.outline
        val paper = Tone.panel
        val orange = Tone.accent
        val floor = Tone.line
        Canvas(Modifier.width(200.dp).height(120.dp)) {
            val unit = size.width / 200f
            scale(unit, unit, Offset.Zero) {
                val pen = Pen(this, ink, paper, orange, floor, time)
                when (art) {
                    Art.WALLET -> pen.wallet()
                    Art.RECEIPT -> pen.receipt()
                    Art.CALENDAR -> pen.calendar()
                    Art.PEOPLE -> pen.people()
                }
            }
        }
    }
}

private class Pen(
    val on: DrawScope,
    val ink: Color,
    val paper: Color,
    val orange: Color,
    val floor: Color,
    time: Float,
) {
    private val clock = time

    /** How far part [index] has popped up. */
    fun part(index: Int) = backOut((clock - index * 0.12f) / 0.4f)

    private val stroke = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun shape(path: Path, fill: Color = paper) {
        on.drawPath(path, fill)
        on.drawPath(path, ink, style = stroke)
    }

    fun box(x: Float, y: Float, w: Float, h: Float, r: Float = 6f, fill: Color = paper) {
        on.drawRoundRect(fill, Offset(x, y), Size(w, h), CornerRadius(r))
        on.drawRoundRect(ink, Offset(x, y), Size(w, h), CornerRadius(r), style = stroke)
    }

    fun ring(x: Float, y: Float, r: Float, fill: Color = paper) {
        on.drawCircle(fill, r, Offset(x, y))
        on.drawCircle(ink, r, Offset(x, y), style = stroke)
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, dashed: Boolean = false, width: Float = 2.4f) = on.drawLine(
        ink, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round,
        if (dashed) PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) else null,
    )

    fun poly(vararg at: Float) = Path().apply {
        moveTo(at[0], at[1])
        for (i in 2 until at.size step 2) lineTo(at[i], at[i + 1])
        close()
    }

    /** The flat shadow everything stands on. */
    fun ground(x: Float, w: Float, y: Float = 108f) =
        on.drawPath(poly(x, y, x + w, y, x + w + 12, y + 9, x + 12, y + 9), floor)

    fun up(index: Int, by: Float, draw: () -> Unit) = on.translate(top = (1f - part(index)) * by) { draw() }

    fun pop(index: Int, x: Float, y: Float, draw: () -> Unit) {
        val size = part(index)
        if (size > 0.01f) on.scale(size, size, Offset(x, y)) { draw() }
    }

    fun rupee(x: Float, y: Float, s: Float) {
        val sign = Path().apply {
            moveTo(x - 5 * s, y - 7 * s); lineTo(x + 5 * s, y - 7 * s)
            moveTo(x - 5 * s, y - 3 * s); lineTo(x + 5 * s, y - 3 * s)
            moveTo(x - 5 * s, y - 7 * s)
            cubicTo(x + 4 * s, y - 7 * s, x + 4 * s, y + 1 * s, x - 5 * s, y + 1 * s)
            lineTo(x + 3 * s, y + 8 * s)
        }
        on.drawPath(sign, ink, style = stroke)
    }

    fun ticks(index: Int, x: Float, y: Float) = pop(index, x, y + 14) {
        line(x, y, x + 1, y + 9); line(x - 18, y + 5, x - 12, y + 12); line(x + 19, y + 4, x + 14, y + 12)
    }

    /** Notes come up out of an orange wallet. */
    fun wallet() {
        ground(52f, 104f)
        up(1, 50f) { on.rotate(-7f, Offset(90f, 80f)) { box(62f, 24f, 66f, 50f, 4f); ring(95f, 48f, 9f); line(70f, 32f, 78f, 32f) } }
        up(2, 50f) { on.rotate(6f, Offset(112f, 80f)) { box(78f, 32f, 66f, 50f, 4f); rupee(111f, 50f, 1f) } }
        box(46f, 54f, 108f, 54f, 9f, orange)
        line(54f, 63f, 146f, 63f, dashed = true)
        pop(3, 146f, 82f) { box(126f, 71f, 36f, 22f, 9f); ring(138f, 82f, 3.6f, orange) }
        ticks(4, 104f, 4f)
    }

    /** A till receipt with an orange total and a coin beside it. */
    fun receipt() {
        ground(66f, 74f)
        up(0, 40f) {
            shape(poly(64f, 12f, 130f, 12f, 130f, 104f, 121f, 97f, 111f, 104f, 102f, 97f, 92f, 104f, 83f, 97f, 73f, 104f, 64f, 97f))
            line(74f, 26f, 104f, 26f); line(74f, 38f, 96f, 38f); line(112f, 38f, 120f, 38f); line(74f, 50f, 100f, 50f); line(112f, 50f, 120f, 50f)
        }
        pop(2, 97f, 71f) { box(72f, 62f, 50f, 19f, 5f, orange); line(80f, 71.5f, 92f, 71.5f); line(104f, 71.5f, 114f, 71.5f) }
        pop(3, 144f, 90f) { ring(144f, 90f, 18f); rupee(145f, 90f, 1.1f) }
        ticks(5, 97f, -8f)
    }

    /** A month with salary day marked. */
    fun calendar() {
        ground(50f, 96f)
        up(0, 40f) {
            box(46f, 20f, 100f, 88f, 9f)
            shape(Path().apply { moveTo(46f, 44f); lineTo(46f, 29f); quadraticTo(46f, 20f, 55f, 20f); lineTo(137f, 20f); quadraticTo(146f, 20f, 146f, 29f); lineTo(146f, 44f); close() }, orange)
            listOf(70f, 122f).forEach { line(it, 12f, it, 27f, width = 4f) }
            for (row in 0..2) for (column in 0..4) {
                if (row != 1 || column != 3) line(60f + column * 18, 58f + row * 17, 64f + column * 18, 58f + row * 17, width = 4f)
            }
        }
        pop(2, 116f, 75f) { ring(116f, 75f, 10f, orange); on.drawPath(Path().apply { moveTo(111f, 75f); lineTo(115f, 79f); lineTo(121f, 71f) }, ink, style = stroke) }
        pop(4, 152f, 92f) { ring(152f, 92f, 17f); rupee(153f, 92f, 1f) }
    }

    /** Two people with a coin on its way between them. */
    fun people() {
        ground(20f, 60f); ground(122f, 60f)
        fun person(x: Float, fill: Color) {
            shape(Path().apply { moveTo(x - 29, 108f); cubicTo(x - 29, 62f, x + 29, 62f, x + 29, 108f); close() }, fill)
            ring(x, 50f, 17f)
            line(x - 5, 48f, x - 5, 50f, width = 3f); line(x + 6, 48f, x + 6, 50f, width = 3f)
            on.drawPath(Path().apply { moveTo(x - 4, 56f); quadraticTo(x + 1, 60f, x + 6, 56f) }, ink, style = stroke)
        }
        up(0, 40f) { person(48f, orange) }
        up(1, 40f) { person(150f, paper) }
        pop(2, 99f, 40f) {
            on.drawPath(
                Path().apply { moveTo(64f, 32f); quadraticTo(99f, 6f, 134f, 32f) }, ink,
                style = Stroke(2.4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))),
            )
        }
        pop(3, 99f, 20f) { ring(99f, 20f, 14f); rupee(100f, 20f, 0.85f) }
    }
}
