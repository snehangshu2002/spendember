package com.spendember.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import com.spendember.app.ui.theme.Tone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Stiffness 280 and damping 28 for a mass of 1: 28 / (2 * sqrt(280)) = 0.84. */
private val SNAP = spring<Float>(dampingRatio = 0.84f, stiffness = 280f)

private const val SMALLER = 0.92f

/** The accounts side by side, the next ones looking in from the sides. Past the last card the page moves on. */
@Composable
fun CardFan(cards: List<AccountItem>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val finishes = remember(cards) { cardFinishes(cards.map { it.account }) }
    val last = cards.lastIndex
    // With three or more there is a card on each side from the start.
    var at by rememberSaveable { mutableFloatStateOf(if (last >= 2) 1f else 0f) }
    LaunchedEffect(last) { at = at.coerceIn(0f, last.toFloat()) }
    val front by remember { derivedStateOf { at.roundToInt() } }
    val scope = rememberCoroutineScope()
    val touch = LocalHapticFeedback.current
    val page = Tone.surface
    LaunchedEffect(Unit) {
        snapshotFlow { front }.drop(1).collect { touch.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = min(maxWidth - 72.dp, 340.dp)
        val high = wide / CARD_RATIO
        val step = with(LocalDensity.current) { (wide * (1f + SMALLER) / 2 + 12.dp).toPx() }
        val scroll = rememberScrollableState { delta ->
            val before = at
            at = (at - delta / step).coerceIn(0f, last.toFloat())
            (before - at) * step
        }
        val snap = remember(last, step) { Snap(front.coerceAtMost(last), last, step, { at }, { at = it }) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                // Room for the shadow, and for the corners of a turned card.
                Modifier.fillMaxWidth().height(high + 28.dp)
                    .pointerInput(snap) { awaitEachGesture { with(snap) { follow() } } }
                    .scrollable(scroll, Orientation.Horizontal, enabled = last > 0, flingBehavior = snap),
                contentAlignment = Alignment.Center,
            ) {
                cards.forEachIndexed { index, item ->
                    if (abs(index - front) > 2) return@forEachIndexed
                    val account = item.account
                    val source = remember { MutableInteractionSource() }
                    val open = {
                        if (index == front) onOpen()
                        // Through the scroll, so that a finger can take over.
                        else scope.launch { scroll.scroll { snap.goTo(index) } }
                        Unit
                    }
                    AccountFace(
                        item,
                        finishes.getValue(account.id),
                        Modifier.size(wide, high).zIndex(-abs(index - front).toFloat())
                            .graphicsLayer {
                                val side = index - at
                                val far = abs(side).coerceAtMost(1f)
                                translationX = side * step
                                translationY = far * 8.dp.toPx()
                                rotationZ = side.coerceIn(-1f, 1f) * 3f
                                scaleX = 1f - (1f - SMALLER) * far
                                scaleY = scaleX
                            }
                            // The page over it, not a see-through card: that would be drawn twice, even before Home is seen.
                            .drawWithContent {
                                drawContent()
                                val far = abs(index - at).coerceAtMost(1f)
                                if (far > 0f) drawOutline(CARD.createOutline(size, layoutDirection, this), page.copy(alpha = 0.28f * far))
                            }
                            .sink(source)
                            .clickable(source, indication = null, onClick = open)
                            .clearAndSetSemantics {
                                contentDescription = "${account.name}, ${accountKindLabel(account.kind)}" +
                                    account.last4?.let { " ends $it" }.orEmpty() + ", ${item.balance.format()}"
                                role = Role.Button
                                onClick(if (index == front) "Open accounts" else "Bring to the front") { open(); true }
                            },
                        shine = { index - at },
                    )
                }
            }
            if (last > 0) Dots(cards.size, front)
        }
    }
}

/** How far a finger has to pull, as a part of a card, and how fast, in cards a second, to move on. */
private const val CLEAR = 0.33f
private const val FAST = 1.2f

/**
 * The card to stop at after a finger went [moved] cards from the card [from]: one further, or the same again. A clear
 * pull is enough, whatever the [speed] says. A short one has to be fast.
 */
internal fun stopAt(from: Int, last: Int, moved: Float, speed: Float): Int {
    val on = abs(moved) >= CLEAR || moved * speed > 0f && abs(speed) >= FAST
    return (if (on) from + sign(moved).toInt() else from).coerceIn(0, last)
}

/** Stops at a card. A pull or a throw goes on to the next one, never further. */
private class Snap(
    /** The card that lies in front, or is on its way there. */
    private var rest: Int,
    private val last: Int,
    private val step: Float,
    private val get: () -> Float,
    private val set: (Float) -> Unit,
) : FlingBehavior {
    // The way of the finger, in cards towards the next one, and how long it took. The cards themselves miss the end of
    // it: where the finger lifts is not part of a drag.
    private var moved = 0f
    private var seconds = 0f

    /** Only watches. The scroll itself still gets every touch. */
    suspend fun AwaitPointerEventScope.follow() {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        moved = 0f
        do {
            val finger = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            moved = (down.position.x - finger.position.x) / step
            seconds = (finger.uptimeMillis - down.uptimeMillis) / 1000f
        } while (finger.pressed)
    }

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val at = get()
        val outwards = rest == 0 && at <= 0f && initialVelocity > 0f || rest == last && at >= last && initialVelocity < 0f
        // The page behind takes over.
        if (outwards) return initialVelocity
        // Without a finger, for example from a mouse wheel, only the cards know.
        val way = if (moved != 0f) moved else at - rest
        moved = 0f
        // A phone that is late with its touches reports no speed at all. The whole way then says how fast it was.
        val given = -initialVelocity / step
        val speed = if (given == 0f && seconds > 0f) way / seconds else given
        goTo(stopAt(rest, last, way, speed), if (speed * way > 0f) speed else 0f)
        return 0f
    }

    suspend fun goTo(card: Int, speed: Float = 0f) {
        rest = card
        Animatable(get()).animateTo(card.toFloat(), SNAP, initialVelocity = speed) {
            set(value.coerceIn(0f, last.toFloat()))
        }
    }
}

/** Which card is in front. */
@Composable
private fun Dots(count: Int, front: Int) {
    val rest = Tone.faint.copy(alpha = 0.4f)
    val lit = Tone.text
    val shown by animateFloatAsState(front.toFloat(), SNAP, label = "dot")
    val gap = min(14.dp, 180.dp / count)
    Canvas(Modifier.size(gap * (count - 1) + 16.dp, 6.dp).clearAndSetSemantics {}) {
        val high = size.height
        repeat(count) { drawCircle(rest, high / 2, Offset(8.dp.toPx() + gap.toPx() * it, high / 2)) }
        drawRoundRect(lit, Offset(gap.toPx() * shown, 0f), Size(16.dp.toPx(), high), CornerRadius(high / 2))
    }
}
