package com.spendember.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.spendember.app.R
import com.spendember.app.core.Money
import com.spendember.app.ui.theme.Sans
import com.spendember.app.ui.theme.Serif
import com.spendember.app.ui.theme.Tone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Everything that moves. All of it follows the phone's "remove animations" setting.

/** True while the opening scene still covers the app, so that nothing plays unseen behind it. */
val LocalCovered = compositionLocalOf { false }

private val POP = spring<Float>(dampingRatio = 0.5f, stiffness = 320f)
private val SETTLE = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Goes from 0 to 1 the first time this is on screen, and stays at 1 when it is scrolled or opened again. */
@Composable
fun rememberEntrance(delayMs: Long = 0, spec: AnimationSpec<Float> = POP): State<Float> {
    var seen by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (seen) 1f else 0f) }
    val covered = LocalCovered.current
    LaunchedEffect(covered) {
        if (covered || seen) return@LaunchedEffect
        if (delayMs > 0) delay(delayMs)
        seen = true
        progress.animateTo(1f, spec)
    }
    return progress.asState()
}

/** Overshoots a little before it rests at 1. */
internal fun backOut(t: Float): Float {
    val back = t.coerceIn(0f, 1f) - 1f
    return 1f + 2.7f * back * back * back + 1.7f * back * back
}

/** Counts up to [amount], then from the old amount to the new one whenever it changes. */
@Composable
fun rememberCounted(amount: Money): Money {
    var from by rememberSaveable { mutableLongStateOf(0L) }
    val part = remember { Animatable(if (from == amount.paise) 1f else 0f) }
    val covered = LocalCovered.current
    LaunchedEffect(amount, covered) {
        if (covered || from == amount.paise) return@LaunchedEffect
        part.snapTo(0f)
        part.animateTo(1f, tween(900, easing = SETTLE))
        from = amount.paise
    }
    if (part.value >= 1f || from == amount.paise) return amount
    // Whole rupees while it runs.
    return Money((from + (amount.paise - from) * part.value.toDouble()).roundToLong() / 100 * 100)
}

/**
 * A bold word and a leaning one, such as "spend" and "ember". The letters jump in one by one, and hop
 * again when touched. With [underline], a pen line is drawn under the leaning word.
 */
@Composable
fun Wordmark(
    bold: String,
    leaning: String,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    ink: Color = Tone.text,
    leaningInk: Color = Tone.accentText,
    penInk: Color = Tone.accent,
    underline: Boolean = false,
    delayMs: Long = 0,
) {
    val count = bold.length + leaning.length
    val length = LETTER_MS + STEP_MS * count
    val enter = rememberEntrance(delayMs, tween(length, easing = LinearEasing))
    val pen = rememberEntrance(delayMs + length, tween(420, easing = SETTLE))
    var touches by remember { mutableIntStateOf(0) }
    val wave = remember { Animatable(1f) }
    LaunchedEffect(touches) {
        if (touches == 0) return@LaunchedEffect
        wave.snapTo(0f)
        wave.animateTo(1f, tween(750, easing = LinearEasing))
    }
    val density = LocalDensity.current
    val textSize = with(density) { (size * min(fontScale, 1.3f)).toSp() }

    @Composable
    fun RowScope.Letter(index: Int, letter: Char, style: TextStyle, frame: Modifier = Modifier) {
        Text(
            letter.toString(),
            style = style,
            softWrap = false,
            modifier = frame.alignByBaseline().graphicsLayer {
                val t = ((enter.value * length - STEP_MS * index) / LETTER_MS).coerceIn(0f, 1f)
                val part = backOut(t)
                val hop = (wave.value * (count + 3) - index).coerceIn(0f, 3f) / 3f
                translationY = (1f - part) * size.toPx() - sin(hop * PI.toFloat()) * 7.dp.toPx()
                rotationZ = (1f - part) * -24f
                alpha = min(1f, t * 3f)
            },
        )
    }

    // Where the leaning word begins.
    var start by remember { mutableFloatStateOf(0f) }
    Row(
        modifier.clickable(interactionSource = null, indication = null) { touches++ }
            .clearAndSetSemantics { contentDescription = name; heading() }
            .drawBehind { if (underline) penLine(pen.value, start, penInk) },
    ) {
        val boldStyle = boldStyle(textSize, ink)
        val leaningStyle = leaningStyle(textSize * 1.14f, leaningInk)
        bold.forEachIndexed { index, letter -> Letter(index, letter, boldStyle) }
        leaning.forEachIndexed { index, letter ->
            val frame = if (index == 0) Modifier.onPlaced { start = it.positionInParent().x } else Modifier
            Letter(bold.length + index, letter, leaningStyle, frame)
        }
    }
}

private const val LETTER_MS = 300
private const val STEP_MS = 45

private fun boldStyle(size: TextUnit, ink: Color) =
    TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = size, color = ink, letterSpacing = (-0.045).em)

private fun leaningStyle(size: TextUnit, ink: Color) =
    TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontSize = size, color = ink, letterSpacing = (-0.01).em)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.penLine(part: Float, from: Float, ink: Color) {
    if (part <= 0f) return
    val y = size.height * 0.93f
    val h = size.height * 0.05f
    val w = size.width - from
    val whole = Path().apply {
        moveTo(0f, y + h)
        cubicTo(w * 0.2f, y - h, w * 0.36f, y + h * 1.4f, w * 0.54f, y)
        cubicTo(w * 0.7f, y - h * 1.3f, w * 0.86f, y - h * 0.4f, w, y + h * 0.4f)
    }
    val measure = PathMeasure().apply { setPath(whole, false) }
    val drawn = Path()
    measure.getSegment(0f, measure.length * part.coerceIn(0f, 1f), drawn, true)
    translate(left = from) { drawPath(drawn, ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) }
}

/** The coin from the app's icon with a cut-out edge and a hard shadow. */
@Composable
fun Coin(diameter: Dp, modifier: Modifier = Modifier, depth: Dp = 4.dp, turn: () -> Float = { 0f }, flip: () -> Float = { 0f }) {
    val coin = painterResource(R.drawable.coin)
    Box(modifier.size(diameter)) {
        listOf(ColorFilter.tint(COIN_EDGE), null).forEach { shade ->
            Image(
                coin,
                contentDescription = null,
                colorFilter = shade,
                modifier = Modifier.size(diameter).offset(if (shade != null) depth else 0.dp, if (shade != null) depth else 0.dp)
                    .graphicsLayer {
                        rotationZ = turn()
                        rotationY = flip()
                        cameraDistance = 14f * density
                    },
            )
        }
    }
}

private val COIN_EDGE = Color(0xFF0C0D0A)

/** Rolls in once, and flips when it is touched. */
@Composable
fun PlayfulCoin(diameter: Dp, modifier: Modifier = Modifier) {
    val enter = rememberEntrance(120, tween(900, easing = SETTLE))
    var flips by remember { mutableIntStateOf(0) }
    val flip by animateFloatAsState(flips * 360f, spring(dampingRatio = 0.6f, stiffness = 60f), label = "flip")
    Coin(
        diameter,
        modifier.graphicsLayer { translationX = (1f - enter.value) * diameter.toPx() * 1.6f }
            .clickable(interactionSource = null, indication = null) { flips++ }.clearAndSetSemantics {},
        turn = { (1f - enter.value) * 200f },
        flip = { flip },
    )
}

/**
 * The start of the app: the coin rolls in, lands and the name jumps up. It then lifts away like a sheet.
 * A touch skips it. The app is only built at [onLanded], so that its work
 * cannot make the coin stutter. [onLift] is when the app behind it becomes visible.
 */
@Composable
fun OpeningScene(ready: Boolean, onLanded: () -> Unit, onLift: () -> Unit, onDone: () -> Unit) {
    val roll = remember { Animatable(0f) }
    val land = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // The first frames of a cold start are slow, and would swallow the beginning.
        repeat(3) { withFrameNanos {} }
        roll.animateTo(1f, tween(760, easing = CubicBezierEasing(0.25f, 0.6f, 0.35f, 1f)))
        launch { land.animateTo(1f, tween(480, easing = LinearEasing)) }
        delay(LETTER_MS + STEP_MS * 10 + 250L)
        onLanded()
        repeat(3) { withFrameNanos {} }
        delay(150)
        played = true
    }
    LaunchedEffect(played, ready) {
        if (!played || !ready) return@LaunchedEffect
        onLanded()
        repeat(3) { withFrameNanos {} }
        onLift()
        lift.animateTo(1f, tween(460, easing = CubicBezierEasing(0.7f, 0f, 0.2f, 1f)))
        onDone()
    }
    // The letters follow the coin, however slow the phone is.
    val waiting by remember { derivedStateOf { roll.value < 0.7f } }
    val edge = COIN_EDGE
    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { translationY = -lift.value * size.height }
            .background(Tone.accent)
            .drawBehind { drawLine(edge, Offset(0f, size.height), Offset(size.width, size.height), 6.dp.toPx()) }
            .clickable(interactionSource = null, indication = null) { played = true }
            .clearAndSetSemantics { contentDescription = "Opening Spendember" },
        contentAlignment = Alignment.Center,
    ) {
        val size = 156.dp
        val start = maxWidth / 2 + size
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(
                Modifier.size(size).drawBehind {
                    val part = land.value
                    // The flat shadow on the floor, then the marks of the landing.
                    val floor = this.size.height * 0.985f
                    val wide = this.size.width * (0.5f + 0.5f * roll.value)
                    val left = -(1f - roll.value) * start.toPx() + this.size.width * 0.12f
                    drawPath(
                        Path().apply {
                            moveTo(left, floor)
                            lineTo(left + wide, floor)
                            lineTo(left + wide + 26.dp.toPx(), floor + 16.dp.toPx())
                            lineTo(left + 26.dp.toPx(), floor + 16.dp.toPx())
                            close()
                        },
                        edge.copy(alpha = 0.18f),
                    )
                    if (part > 0f) {
                        val middle = Offset(this.size.width / 2, this.size.height / 2)
                        listOf(-150, -125, -90, -55, -30).forEach { angle ->
                            val way = angle * PI.toFloat() / 180f
                            val direction = Offset(cos(way), sin(way))
                            val far = this.size.width * (0.56f + 0.16f * backOut(part))
                            val near = this.size.width * (0.56f + 0.05f * part)
                            drawLine(edge, middle + direction * near, middle + direction * far, 3.5.dp.toPx(), StrokeCap.Round)
                        }
                    }
                },
            ) {
                Coin(
                    size,
                    Modifier.graphicsLayer {
                        translationX = -(1f - roll.value) * start.toPx()
                        // Squashes as it stops.
                        val squash = sin(land.value * PI.toFloat()) * (1f - land.value)
                        scaleX = 1f + 0.12f * squash
                        scaleY = 1f - 0.16f * squash
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    },
                    depth = 6.dp,
                    // As far round as a coin this wide turns over that distance.
                    turn = { -(1f - roll.value) * (start / size) / PI.toFloat() * 360f },
                )
            }
            CompositionLocalProvider(LocalCovered provides waiting) {
                Wordmark(
                    "spend", "ember", "Spendember",
                    size = 50.dp, ink = Tone.onAccent, leaningInk = Tone.onAccent, penInk = Tone.onAccent,
                    underline = true,
                )
            }
            Text(
                if (played && !ready) "Opening your ledger" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = Tone.onAccent,
            )
        }
    }
}
