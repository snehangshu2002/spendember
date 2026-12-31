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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spendember.app.ledger.SafeToSpend
import com.spendember.app.ui.theme.EMBER_COLORS
import com.spendember.app.ui.theme.Tone
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Charts of figures that the ledger already works out. The words beside a chart always say the same.

/** Half a circle that fills to [part], from 0 to 1, with [content] inside. */
@Composable
fun Gauge(part: Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val grown by rememberEntrance(200, tween(900, easing = SETTLE))
    val filled by animateFloatAsState(part.coerceIn(0f, 1f), label = "gauge")
    val rest = Tone.field
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1.86f).emberGlow(Offset(0.5f, 0.9f), 0.5f) { grown * 0.55f }) {
            val pen = 18.dp.toPx()
            val round = Size(size.width - pen, size.width - pen)
            val corner = Offset(pen / 2, pen / 2)
            val stroke = Stroke(pen, cap = StrokeCap.Round)
            drawArc(rest, 180f, 180f, false, corner, round, style = stroke)
            if (filled > 0f) {
                drawArc(Brush.horizontalGradient(EMBER_COLORS.reversed()), 180f, 180f * filled * grown, false, corner, round, style = stroke)
            }
        }
        Column(
            Modifier.fillMaxWidth(0.72f).padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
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
        Text("a day", style = MaterialTheme.typography.titleMedium, color = Tone.muted)
    }
}

/** A ring of [parts]. The [chosen] one is orange and pulled out, and a touch chooses another. */
@Composable
fun Ring(
    parts: List<Float>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val grown by rememberEntrance(150, tween(900, easing = SETTLE))
    val out = parts.indices.map { index ->
        animateFloatAsState(if (index == chosen) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "slice")
    }
    val whole = parts.sum()
    val ember = EMBER_COLORS
    val dim = Tone.accentFill
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.widthIn(max = 280.dp).fillMaxWidth(0.82f).aspectRatio(1f)
                .emberGlow(reach = 0.62f) { grown * 0.6f }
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
            val room = 12.dp.toPx()
            val pen = 40.dp.toPx()
            val inset = room + pen / 2
            val round = Size(size.width - inset * 2, size.height - inset * 2)
            // A slice of the whole ring needs no gap.
            val gap = if (parts.size > 1) 2.5f else 0f
            var from = -90f
            parts.forEachIndexed { index, value ->
                val sweep = value / whole * 360f
                val pull = out[index].value
                val way = (from + sweep / 2) * PI.toFloat() / 180f
                val shift = if (parts.size > 1) Offset(cos(way), sin(way)) * (pull * 8.dp.toPx()) else Offset.Zero
                val corner = Offset(inset, inset) + shift
                val drawn = (sweep - gap).coerceAtLeast(0.6f) * grown
                drawArc(dim, from, drawn, false, corner, round, style = Stroke(pen))
                if (pull > 0f) {
                    drawArc(
                        Brush.verticalGradient(ember), from, drawn, false, corner, round,
                        alpha = pull.coerceIn(0f, 1f), style = Stroke(pen + 6.dp.toPx() * pull),
                    )
                }
                from += sweep
            }
        }
        Column(Modifier.fillMaxWidth(0.4f), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}
