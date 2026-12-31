package com.spendember.app.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.spendember.app.core.Money
import com.spendember.app.ui.theme.Sans
import com.spendember.app.ui.theme.Tone
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// Everything that moves: short, and always an answer to something. All of it follows the phone's "remove animations"
// setting: Compose then jumps to the end by itself, and only the waits here have to be left out by hand.

/** True while the opening still covers the app, so that nothing plays unseen behind it. */
val LocalCovered = compositionLocalOf { false }

/** Quick at first, then settles. */
internal val EASE = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val EXPO = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Bars grow with this, in about 400 ms. */
internal val GROW = spring<Float>(dampingRatio = 0.82f, stiffness = 260f)

/** Goes from 0 to 1 the first time this is on screen, and stays at 1 when it is scrolled or opened again. */
@Composable
fun rememberEntrance(delayMs: Int = 0, spec: AnimationSpec<Float> = tween(ARRIVE_MS, easing = EASE)): State<Float> {
    var seen by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (seen) 1f else 0f) }
    val covered = LocalCovered.current
    LaunchedEffect(covered) {
        if (covered || seen) return@LaunchedEffect
        if (delayMs > 0 && ValueAnimator.areAnimatorsEnabled()) delay(delayMs.toLong())
        seen = true
        progress.animateTo(1f, spec)
    }
    return progress.asState()
}

private const val ARRIVE_MS = 240
private const val STAGGER_MS = 35
private const val STAGGERED = 5
private const val ALL_MS = ARRIVE_MS + STAGGER_MS * STAGGERED

/** The wait of the item at [index], when things come in one after another. */
fun stagger(index: Int): Int = STAGGER_MS * index.coerceIn(0, STAGGERED)

/** One clock for a screen whose parts come in one after another, see [arrive]. */
@Composable
fun rememberArrival(): State<Float> = rememberEntrance(spec = tween(ALL_MS, easing = LinearEasing))

/** Fades in and rises a little, after the items before it. From the sixth on, all come together. */
fun Modifier.arrive(clock: State<Float>, index: Int): Modifier = graphicsLayer {
    val part = EASE.transform(((clock.value * ALL_MS - stagger(index)) / ARRIVE_MS).coerceIn(0f, 1f))
    alpha = part
    translationY = (1f - part) * 8.dp.toPx()
}

/**
 * Counts from the old amount to [amount] whenever it changes. The first time it starts at the smallest number with as
 * many digits, so that nothing moves sideways while it runs.
 */
@Composable
fun rememberCounted(amount: Money): Money {
    var from by rememberSaveable { mutableLongStateOf(0L) }
    val part = remember { Animatable(if (from == amount.paise) 1f else 0f) }
    val covered = LocalCovered.current
    LaunchedEffect(amount, covered) {
        if (covered || from == amount.paise) return@LaunchedEffect
        part.snapTo(0f)
        part.animateTo(1f, tween(450, easing = EXPO))
        from = amount.paise
    }
    if (part.value >= 1f || from == amount.paise) return amount
    val start = if (from == 0L) sameLength(amount.paise) else from
    val now = (start + (amount.paise - start) * part.value.toDouble()).roundToLong()
    // Whole rupees run. The paise are the final ones, so that they do not appear at the end.
    return Money(now / 100 * 100 + amount.paise % 100)
}

/** The smallest amount with as many digits and the same sign, such as 1,00,000 for 1,56,827. */
internal fun sameLength(paise: Long): Long {
    var least = 100L
    while (least <= abs(paise) / 10) least *= 10
    return if (paise < 0) -least else least
}

/** A soft light around the microphone. [strength] is from 0 to 1. */
@Composable
fun Modifier.emberGlow(strength: () -> Float): Modifier {
    val glow = Tone.glow
    return drawBehind {
        val part = strength()
        // Without a size a gradient would be drawn as black.
        if (part <= 0f || size.isEmpty()) return@drawBehind
        val radius = size.width * (0.6f + 0.4f * part)
        drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = glow.alpha * part), glow.copy(alpha = 0f)), radius = radius), radius)
    }
}

/** The app's name. "ember" is the part that burns. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val textSize = with(LocalDensity.current) { (size * min(fontScale, 1.3f)).toSp() }
    val ember = Tone.accentText
    Text(
        buildAnnotatedString {
            append("spend")
            withStyle(SpanStyle(color = ember)) { append("ember") }
        },
        modifier.clearAndSetSemantics { contentDescription = "Spendember"; heading() },
        color = Tone.text,
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = textSize, letterSpacing = (-0.035).em),
        maxLines = 1,
        softWrap = false,
    )
}

/** The app's mark: a flat ember tile with the rupee sign. */
@Composable
fun EmberMark(size: Dp, modifier: Modifier = Modifier) {
    val sign = with(LocalDensity.current) { (size * 0.56f).toSp() }
    Box(
        modifier.size(size).background(Tone.accent, RoundedCornerShape(percent = 28)).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text("₹", color = Tone.onAccent, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = sign))
    }
}

/** Carries the app's name from the opening to its place on Home, which stays empty until it lands. */
class Handoff {
    var home by mutableStateOf<Rect?>(null)
    var flying by mutableStateOf(true)

    /** True once the ledger is read and Home is built from it. */
    var built by mutableStateOf(false)
}

val LocalHandoff = staticCompositionLocalOf<Handoff?> { null }

private const val COME_MS = 340
private const val LIFT_MS = 300

/** The longest that the opening waits for Home. */
private const val BUILD_MS = 1_000L

/**
 * The start of the app, about 700 ms: the mark and the name come in, then the name moves to its place on Home while the
 * rest fades. A touch skips the first part. The app is only built at [onLanded], so that its work cannot make this
 * stutter. [onLift] is when the parts of Home may come in.
 */
@Composable
fun OpeningScene(ready: Boolean, handoff: Handoff?, onLanded: () -> Unit, onLift: () -> Unit, onDone: () -> Unit) {
    val come = remember { Animatable(0f) }
    var lift by remember { mutableFloatStateOf(0f) }
    var played by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // From where to where the name flies. Null when Home is not what opens, for example behind the lock.
    var path by remember { mutableStateOf<Pair<Rect, Rect>?>(null) }
    LaunchedEffect(Unit) {
        // The first frames of a cold start are slow, and would swallow the beginning.
        repeat(2) { withFrameNanos {} }
        come.animateTo(1f, tween(COME_MS, easing = EASE))
        played = true
    }
    LaunchedEffect(Unit) { warmCards() }
    LaunchedEffect(played) { if (played) onLanded() }
    LaunchedEffect(played, ready) {
        if (!played || !ready) return@LaunchedEffect
        // The name can only fly to a Home that is there. This is the one wait, so a slow phone is not held up twice.
        if (handoff != null) withTimeoutOrNull(BUILD_MS) { snapshotFlow { handoff.built }.first { it } }
        val start = name?.takeIf { it.isAttached }?.boundsInRoot()
        val home = handoff?.home
        if (start != null && home != null && start.height > 0f) path = start to home
        var told = false
        steadily(LIFT_MS) { part ->
            lift = EASE.transform(part)
            // The first picture of a whole page is slow, so it waits until the name has all but landed.
            if (lift > 0.98f && !told) {
                told = true
                onLift()
            }
        }
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            .clickable(interactionSource = null, indication = null) { played = true }
            .clearAndSetSemantics { contentDescription = "Opening Spendember" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - lift }.background(Tone.surface))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            fun Modifier.coming() = graphicsLayer {
                scaleX = 0.94f + 0.06f * come.value
                scaleY = scaleX
                alpha = come.value
            }
            EmberMark(
                72.dp,
                Modifier.graphicsLayer {
                    alpha = 1f - (lift * 2f).coerceAtMost(1f)
                    scaleX = 1f - 0.06f * lift
                    scaleY = scaleX
                }.coming(),
            )
            Wordmark(
                Modifier.onGloballyPositioned { name = it }.graphicsLayer {
                    val way = path
                    if (way == null) {
                        alpha = 1f - lift
                        return@graphicsLayer
                    }
                    val (start, home) = way
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 1f + (home.height / start.height - 1f) * lift
                    scaleY = scaleX
                    translationX = (home.left - start.left) * lift
                    translationY = (home.top - start.top) * lift
                }.coming(),
                size = 36.dp,
            )
        }
        val slow by rememberSlow(played && !ready)
        if (slow) {
            Text(
                "Opening your ledger",
                Modifier.offset(y = 104.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Tone.muted,
            )
        }
    }
}

/**
 * Goes from 0 to 1 in [ms]. The first frames of the app are slow, and an animation that follows the clock would skip
 * over them. Here a slow frame counts as a short one, so that the movement only pauses and is still seen.
 */
private suspend fun steadily(ms: Int, step: (Float) -> Unit) {
    val whole = ms * 1_000_000f * (currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f)
    var spent = 0f
    var last = withFrameNanos { it }
    while (spent < whole) {
        val now = withFrameNanos { it }
        spent += (now - last).coerceAtMost(32_000_000L)
        last = now
        if (spent < whole) step(spent / whole)
    }
    step(1f)
}

/** True once [waiting] has lasted long enough to say so. */
@Composable
private fun rememberSlow(waiting: Boolean): State<Boolean> {
    val slow = remember { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        slow.value = false
        if (waiting) {
            delay(400)
            slow.value = true
        }
    }
    return slow
}
