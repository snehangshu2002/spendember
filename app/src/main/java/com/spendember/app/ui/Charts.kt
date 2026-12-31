package com.spendember.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spendember.app.ledger.SafeToSpend
import com.spendember.app.ui.theme.AMBER
import com.spendember.app.ui.theme.CHART_COLORS
import com.spendember.app.ui.theme.Tone
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Charts of figures that the ledger already works out. The words beside a chart always say the same.

/** The colour of the category at [index]. After the sixth they come again in a paler tint, so that no two look the same. */
@Composable
fun chartColor(index: Int): Color {
    val color = CHART_COLORS[index % CHART_COLORS.size]
    return if (index < CHART_COLORS.size) color else lerp(color, Tone.text, 0.5f)
}

/** Half a circle that fills to [part], from 0 to 1, with [content] inside. */
@Composable
fun Gauge(part: Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val grown by rememberEntrance(80, tween(700, easing = EASE))
    val filled by animateFloatAsState(part.coerceIn(0f, 1f), label = "gauge")
    val rest = Tone.track
    val ember = Tone.accent
    val hole = Tone.panel
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(horizontal = 8.dp).aspectRatio(1.86f)) {
            val pen = 11.dp.toPx()
            // Room for the light around the tip.
            val inset = 12.dp.toPx()
            val radius = size.width / 2 - inset
            val round = Size(radius * 2, radius * 2)
            val corner = Offset(inset, inset)
            val stroke = Stroke(pen, cap = StrokeCap.Round)
            drawArc(rest, 180f, 180f, false, corner, round, style = stroke)
            val now = filled * grown
            if (now <= 0f) return@Canvas
            drawArc(Brush.horizontalGradient(listOf(ember, AMBER)), 180f, 180f * now, false, corner, round, style = stroke)
            val angle = PI.toFloat() * (1f + now)
            val tip = corner + Offset(radius + cos(angle) * radius, radius + sin(angle) * radius)
            val ink = lerp(ember, AMBER, now)
            drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = 0.45f), ink.copy(alpha = 0f)), tip, inset), inset, tip)
            drawCircle(ink, pen / 2, tip)
            drawCircle(hole, pen * 0.22f, tip)
        }
        Column(
            Modifier.fillMaxWidth(0.62f).padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

/** What can be spent each day, over how much of the money is left after dues and coming payments. */
@Composable
fun SafeGauge(safe: SafeToSpend) {
    val part = if (safe.available.isPositive) safe.left.paise.coerceAtLeast(0).toFloat() / safe.available.paise.toFloat() else 0f
    Gauge(part) {
        BigAmount(safe.perDay.format(), color = if (safe.left.isPositive) Tone.text else Tone.danger, textAlign = TextAlign.Center)
        Text("a day", style = MaterialTheme.typography.bodyMedium, color = Tone.muted)
    }
}

/** A ring of [parts] in the colours of [chartColor]. The [chosen] one stands out, and a touch chooses another. */
@Composable
fun Ring(
    parts: List<Float>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val grown by rememberEntrance(80, tween(700, easing = EASE))
    val out = parts.indices.map { index ->
        animateFloatAsState(if (index == chosen) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 400f), label = "slice")
    }
    val colors = parts.indices.map { chartColor(it) }
    val whole = parts.sum()
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.widthIn(max = 240.dp).fillMaxWidth(0.72f).aspectRatio(1f)
                .pointerInput(parts) {
                    detectTapGestures { at ->
                        val angle = atan2(at.y - size.height / 2f, at.x - size.width / 2f) * 180f / PI.toFloat()
                        val turned = (angle + 90f + 360f) % 360f / 360f * whole
                        var sum = 0f
                        val hit = parts.indexOfFirst { sum += it; turned < sum }
                        if (hit >= 0) onChoose(hit)
                    }
                }
                .clearAndSetSemantics {},
        ) {
            val pen = 18.dp.toPx()
            val more = 8.dp.toPx()
            val inset = (pen + more) / 2
            val round = Size(size.width - inset * 2, size.height - inset * 2)
            // 3 dp between two slices, as an angle. A slice of the whole ring needs none.
            val gap = if (parts.size > 1) 3.dp.toPx() / (round.width / 2) * 180f / PI.toFloat() else 0f
            // One sweep around the ring uncovers all slices.
            val end = -90f + 360f * grown
            var from = -90f
            parts.forEachIndexed { index, value ->
                val sweep = value / whole * 360f
                val drawn = minOf((sweep - gap).coerceAtLeast(0.6f), end - from)
                val pull = out[index].value
                if (drawn > 0f) {
                    drawArc(
                        colors[index], from + gap / 2, drawn, false, Offset(inset, inset), round,
                        style = Stroke(pen + more * pull),
                    )
                }
                from += sweep
            }
        }
        Column(Modifier.fillMaxWidth(0.42f), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}
