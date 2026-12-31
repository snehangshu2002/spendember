package com.spendember.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.spendember.app.core.Money
import com.spendember.app.ui.theme.Sans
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

private val POP = spring<Float>(dampingRatio = 0.68f, stiffness = 220f)
internal val SETTLE = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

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

/** How far the phone leans from the way it is usually held: x to the right, y towards the user, from -1 to 1. */
@Composable
fun rememberTilt(): State<Offset> {
    val tilt = remember { mutableStateOf(Offset.Zero) }
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = object : SensorEventListener {
            private var usual: Offset? = null

            override fun onSensorChanged(event: SensorEvent) {
                val now = Offset(-event.values[0], event.values[1]) / SensorManager.GRAVITY_EARTH
                // However the phone is held becomes the middle after a few seconds.
                val middle = usual?.let { it + (now - it) * 0.01f } ?: now
                usual = middle
                val lean = (now - middle) * 2.5f
                val aim = Offset(lean.x.coerceIn(-1f, 1f), lean.y.coerceIn(-1f, 1f))
                tilt.value += (aim - tilt.value) * 0.15f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (gravity != null && ValueAnimator.areAnimatorsEnabled()) {
            sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
        }
        onPauseOrDispose { sensors.unregisterListener(listener) }
    }
    return tilt
}

/** The ember's light. [middle] is where it burns, as a part of the size; [reach] is its radius as a part of the width. */
@Composable
fun Modifier.emberGlow(middle: Offset = Offset(0.5f, 0.5f), reach: Float = 0.7f, strength: () -> Float = { 1f }): Modifier {
    val glow = Tone.glow
    return drawBehind {
        val part = strength()
        val radius = size.width * reach * (0.6f + 0.4f * part)
        // Without a size, such as a bar that has not grown yet, a gradient would be drawn as black.
        if (part <= 0f || size.isEmpty()) return@drawBehind
        val at = Offset(size.width * middle.x, size.height * middle.y)
        val light = Brush.radialGradient(
            0f to glow.copy(alpha = glow.alpha * part),
            0.45f to glow.copy(alpha = glow.alpha * part * 0.38f),
            1f to glow.copy(alpha = 0f),
            center = at,
            radius = radius,
        )
        drawCircle(light, radius, at)
    }
}

/** The app's name. The letters rise one after another, and hop when touched. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, size: Dp = 28.dp, delayMs: Long = 0) {
    val name = "spendember"
    val length = LETTER_MS + STEP_MS * name.length
    val enter = rememberEntrance(delayMs, tween(length, easing = LinearEasing))
    var touches by remember { mutableIntStateOf(0) }
    val wave = remember { Animatable(1f) }
    LaunchedEffect(touches) {
        if (touches == 0) return@LaunchedEffect
        wave.snapTo(0f)
        wave.animateTo(1f, tween(750, easing = LinearEasing))
    }
    val textSize = with(LocalDensity.current) { (size * min(fontScale, 1.3f)).toSp() }
    Row(
        modifier.clickable(interactionSource = null, indication = null) { touches++ }
            .clearAndSetSemantics { contentDescription = "Spendember"; heading() },
    ) {
        name.forEachIndexed { index, letter ->
            Text(
                letter.toString(),
                style = TextStyle(
                    fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = textSize, letterSpacing = (-0.045).em,
                    // "ember" is the part that burns.
                    color = if (index < 5) Tone.text else Tone.accentText,
                ),
                softWrap = false,
                modifier = Modifier.alignByBaseline().graphicsLayer {
                    val t = ((enter.value * length - STEP_MS * index) / LETTER_MS).coerceIn(0f, 1f)
                    val part = SETTLE.transform(t)
                    val hop = (wave.value * (name.length + 3) - index).coerceIn(0f, 3f) / 3f
                    translationY = (1f - part) * size.toPx() * 0.5f - sin(hop * PI.toFloat()) * 5.dp.toPx()
                    alpha = part
                },
            )
        }
    }
}

private const val LETTER_MS = 360
private const val STEP_MS = 35

private const val EDGE_LAYERS = 12
private val METAL = listOf(Color(0xFFFFC08A), Color(0xFFFF7A2B), Color(0xFFD9480A), Color(0xFFFF8F45))
private val METAL_SIDE = listOf(Color(0xFF7A2600), Color(0xFFE0621F), Color(0xFF7A2600))
private val STAMP = Color(0xFF3A1200)

/**
 * A coin of polished ember metal, as thick as a real one. [flip] turns it around its upright axis and [turn] rolls it,
 * in degrees. [shine] moves the light on it, from -1 to 1.
 */
@Composable
fun Coin(
    diameter: Dp,
    modifier: Modifier = Modifier,
    turn: () -> Float = { 0f },
    flip: () -> Float = { 0f },
    shine: () -> Float = { 0f },
) {
    val measurer = rememberTextMeasurer()
    val fontSize = with(LocalDensity.current) { (diameter * 0.56f).toSp() }
    val sign = remember(fontSize) {
        measurer.measure("₹", TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = fontSize))
    }
    Box(modifier.size(diameter)) {
        // From the far side to the near side: the edge in slices, then the face.
        for (layer in 0..EDGE_LAYERS) {
            val top = layer == EDGE_LAYERS
            Canvas(
                Modifier.size(diameter).graphicsLayer {
                    val angle = flip() * PI.toFloat() / 180f
                    val front = cos(angle) >= 0f
                    // The back shows the same face, so the sign is never mirrored.
                    rotationY = if (front) flip() else flip() + 180f
                    cameraDistance = 14f * density
                    val depth = (layer.toFloat() / EDGE_LAYERS - 0.5f) * diameter.toPx() * 0.12f
                    translationX = sin(angle) * depth * if (front) 1f else -1f
                    // Nothing of the edge shows from straight ahead.
                    alpha = if (top || sin(angle) != 0f) 1f else 0f
                },
            ) {
                if (top) coinFace(sign, turn(), shine()) else drawCircle(Brush.verticalGradient(METAL_SIDE))
            }
        }
    }
}

private fun DrawScope.coinFace(sign: TextLayoutResult, turn: Float, shine: Float) {
    val radius = size.minDimension / 2
    val light = Offset(size.width * (0.5f + shine * 0.6f), 0f)
    drawCircle(Brush.linearGradient(METAL, start = light, end = Offset(size.width - light.x, size.height)))
    // The raised rim catches the light on one side, the sunken middle on the other.
    val rim = listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.35f))
    drawCircle(Brush.linearGradient(rim, light, Offset(size.width, size.height)), radius * 0.97f, style = Stroke(radius * 0.05f))
    drawCircle(Brush.linearGradient(METAL.reversed(), light, Offset(size.width, size.height)), radius * 0.8f)
    drawCircle(STAMP.copy(alpha = 0.35f), radius * 0.8f, style = Stroke(radius * 0.025f))
    rotate(turn) {
        val corner = Offset((size.width - sign.size.width) / 2f, (size.height - sign.size.height) / 2f)
        // A bright lower edge makes the sign look pressed in.
        drawText(sign, Color.White.copy(alpha = 0.45f), corner + Offset(0f, radius * 0.03f))
        drawText(sign, STAMP, corner)
    }
}

/** Turns in once, and turns around when it is touched. */
@Composable
fun PlayfulCoin(diameter: Dp, modifier: Modifier = Modifier) {
    val enter = rememberEntrance(120, tween(1100, easing = SETTLE))
    var flips by remember { mutableIntStateOf(0) }
    val flip by animateFloatAsState(flips * 360f, spring(dampingRatio = 0.6f, stiffness = 60f), label = "flip")
    val tilt by rememberTilt()
    Coin(
        diameter,
        modifier.graphicsLayer { alpha = enter.value }
            .clickable(interactionSource = null, indication = null) { flips++ }.clearAndSetSemantics {},
        flip = { flip - (1f - enter.value) * 360f + tilt.x * 25f },
        shine = { tilt.x },
    )
}

/**
 * The start of the app: the coin turns towards the user and its light spreads, then the light opens into Home.
 * A touch skips it. The app is only built at [onLanded], so that its work cannot make the coin stutter.
 * [onLift] is when the app behind it becomes visible.
 */
@Composable
fun OpeningScene(ready: Boolean, onLanded: () -> Unit, onLift: () -> Unit, onDone: () -> Unit) {
    val turn = remember { Animatable(0f) }
    val light = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    var played by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // The first frames of a cold start are slow, and would swallow the beginning.
        repeat(3) { withFrameNanos {} }
        launch { light.animateTo(1f, tween(1300, easing = SETTLE)) }
        turn.animateTo(1f, tween(1250, easing = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f)))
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
        lift.animateTo(1f, tween(420, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
        onDone()
    }
    // The name follows the coin, however slow the phone is.
    val waiting by remember { derivedStateOf { turn.value < 0.6f } }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - lift.value }
            .background(Tone.surface)
            .emberGlow(Offset(0.5f, 0.44f), reach = 0.95f) { light.value * (1f + 0.4f * lift.value) }
            .clickable(interactionSource = null, indication = null) { played = true }
            .clearAndSetSemantics { contentDescription = "Opening Spendember" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Coin(
                156.dp,
                Modifier.graphicsLayer {
                    val size = 0.55f + 0.45f * turn.value + 0.25f * lift.value
                    scaleX = size
                    scaleY = size
                    alpha = (turn.value * 5f).coerceAtMost(1f)
                },
                flip = { -(1f - turn.value) * 720f },
            )
            CompositionLocalProvider(LocalCovered provides waiting) { Wordmark(size = 42.dp) }
            Text(
                if (played && !ready) "Opening your ledger" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = Tone.muted,
            )
        }
    }
}
