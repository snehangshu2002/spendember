package com.spendember.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.theme.asAmount
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// The accounts as cards that can be turned with a finger.

/** The colours of a card, from the lit corner to the far one. [CARD_INK] is always written on them. */
enum class CardColors(val colors: List<Color>) {
    BANK(listOf(Color(0xFFA5F58C), Color(0xFF54DDE6), Color(0xFF3FA9E8))),
    WALLET(listOf(Color(0xFFFFE0CC), Color(0xFFFFB896), Color(0xFFFF9A70))),
    CASH(listOf(Color(0xFFFFCE7A), Color(0xFFFFA354), Color(0xFFFF8636))),
    ORCHID(listOf(Color(0xFFF5B0FF), Color(0xFFCB8CFF), Color(0xFFA47BFF))),
    ROSE(listOf(Color(0xFFFFD0DB), Color(0xFFFFA0B6), Color(0xFFFF7F9E))),
    LIME(listOf(Color(0xFFF4F59A), Color(0xFFCDE570), Color(0xFFA9D65A))),
}

val CARD_INK = Color(0xFF14120E)

private val SPARE = listOf(CardColors.ORCHID, CardColors.ROSE, CardColors.LIME)

/** The first account of a kind has the colour of its kind, the others take the spare ones in turn. */
fun cardColors(accounts: List<Account>): Map<Long, CardColors> {
    var spare = 0
    val used = mutableSetOf<AccountKind>()
    return accounts.sortedBy { it.id }.associate { account ->
        account.id to when {
            !used.add(account.kind) -> SPARE[spare++ % SPARE.size]
            account.kind == AccountKind.BANK -> CardColors.BANK
            account.kind == AccountKind.WALLET -> CardColors.WALLET
            else -> CardColors.CASH
        }
    }
}

fun accountIcon(kind: AccountKind): ImageVector = when (kind) {
    AccountKind.BANK -> Icons.Bank
    AccountKind.CASH -> Icons.Cash
    AccountKind.WALLET -> Icons.Accounts
}

private val CARD = RoundedCornerShape(26.dp)

/** One account as a card. [shine] moves its shine, from -1 to 1. [words] fades what is written, from 1 to 0. */
@Composable
fun AccountFace(
    item: AccountItem,
    colors: CardColors,
    modifier: Modifier = Modifier,
    shine: () -> Float = { 0f },
    words: () -> Float = { 1f },
) {
    val account = item.account
    Column(
        modifier.clip(CARD).background(Brush.linearGradient(colors.colors))
            .drawWithContent {
                drawContent()
                val middle = size.width * (0.5f + 0.9f * shine())
                val band = size.width * 0.32f
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.28f), 1f to Color.Transparent,
                        start = Offset(middle - band, 0f), end = Offset(middle + band, band * 0.8f),
                    ),
                )
            }
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.05f))), CARD)
            .padding(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(CARD_INK, PillShape), contentAlignment = Alignment.Center) {
                Icon(accountIcon(account.kind), null, Modifier.size(20.dp), tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Chip()
        }
        val fade = Modifier.graphicsLayer { alpha = words() }
        Text(
            account.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = CARD_INK,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = fade.padding(top = 16.dp),
        )
        val kind = accountKindLabel(account.kind) + account.last4?.let { ", ends $it" }.orEmpty()
        // Nothing twice, for an account that is just called "Cash".
        if (kind != account.name) Text(
            kind,
            fade,
            style = MaterialTheme.typography.bodyMedium,
            color = CARD_INK,
            maxLines = 1,
        )
        BasicText(
            item.balance.format(),
            fade.fillMaxWidth().padding(top = 10.dp),
            style = MaterialTheme.typography.displaySmall.asAmount().copy(color = CARD_INK),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 28.sp),
        )
    }
}

/** The contacts of a bank card. */
@Composable
private fun Chip() = Canvas(Modifier.size(34.dp, 26.dp)) {
    val pen = Stroke(1.3.dp.toPx())
    val ink = CARD_INK.copy(alpha = 0.45f)
    drawRoundRect(Color.White.copy(alpha = 0.35f), cornerRadius = CornerRadius(6.dp.toPx()))
    drawRoundRect(ink, cornerRadius = CornerRadius(6.dp.toPx()), style = pen)
    listOf(0.33f, 0.67f).forEach { part ->
        drawLine(ink, Offset(size.width * part, 0f), Offset(size.width * part, size.height), pen.width)
    }
    drawLine(ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), pen.width)
}

private val TURN = spring<Float>(dampingRatio = 0.8f, stiffness = 260f)

/**
 * The accounts as a fan that rises from a tray. A finger turns it, and past its last card the page moves on.
 * A coin rolls along the tray to show which card is in front.
 */
@Composable
fun CardFan(cards: List<AccountItem>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = remember(cards) { cardColors(cards.map { it.account }) }
    val last = cards.lastIndex
    // With three or more there is a card on each side from the start.
    var at by rememberSaveable { mutableFloatStateOf(if (last >= 2) 1f else 0f) }
    LaunchedEffect(last) { at = at.coerceIn(0f, last.toFloat()) }
    val front by remember { derivedStateOf { at.roundToInt() } }
    val scope = rememberCoroutineScope()
    val tilt by rememberTilt()
    val rise = listOf(rememberEntrance(120), rememberEntrance(190), rememberEntrance(260))
    val glow by rememberEntrance(60, androidx.compose.animation.core.tween(1100, easing = SETTLE))

    BoxWithConstraints(
        modifier.fillMaxWidth().emberGlow(Offset(0.5f, 0.78f), reach = 0.72f) { glow },
        contentAlignment = Alignment.TopCenter,
    ) {
        val wide = min(maxWidth * 0.55f, 250.dp)
        val high = wide * 1.12f
        val step = with(LocalDensity.current) { (wide * 0.8f).toPx() }
        val scroll = rememberScrollableState { delta ->
            val before = at
            at = (at - delta / step).coerceIn(0f, last.toFloat())
            (before - at) * step
        }
        val snap = remember(last, step) { Snap(last, step, { at }, { at = it }) }
        Box(
            Modifier.fillMaxWidth().height(high * 0.94f + TOP)
                // Cut straight at the bottom, where the cards stand in the tray.
                .drawWithContent {
                    clipRect(left = -size.width, top = -size.height, right = size.width * 2) { this@drawWithContent.drawContent() }
                }
                .scrollable(scroll, Orientation.Horizontal, enabled = last > 0, flingBehavior = snap),
            contentAlignment = Alignment.TopCenter,
        ) {
            cards.forEachIndexed { index, item ->
                val away = abs(index - front)
                if (away > 3) return@forEachIndexed
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                val sink by animateFloatAsState(if (pressed) 1f else 0f, spring(0.55f, 1500f), label = "sink")
                val account = item.account
                val open = {
                    if (index == front) onOpen()
                    else scope.launch { Animatable(at).animateTo(index.toFloat(), TURN) { at = value } }
                    Unit
                }
                AccountFace(
                    item,
                    colors.getValue(account.id),
                    Modifier.offset(y = TOP).size(wide, high).zIndex(-away.toFloat())
                        .graphicsLayer {
                            val side = index - at
                            val far = abs(side)
                            val up = rise[far.roundToInt().coerceAtMost(2)].value
                            translationX = side.coerceIn(-2f, 2f) * size.width * 0.34f * up
                            translationY = far * size.height * 0.13f + (1f - up) * size.height
                            rotationZ = side.coerceIn(-2f, 2f) * 7f * up
                            rotationY = side.coerceIn(-2f, 2f) * 16f * up + tilt.x * 7f
                            rotationX = -tilt.y * 7f
                            val scale = (1f - 0.11f * far) * (1f - 0.03f * sink)
                            scaleX = scale
                            scaleY = scale
                            alpha = (2f - far).coerceIn(0f, 1f)
                            cameraDistance = 11f * density
                            transformOrigin = TransformOrigin(0.5f, 0.9f)
                        }
                        .clickable(source, indication = null, onClick = open)
                        .clearAndSetSemantics {
                            contentDescription = "${account.name}, ${accountKindLabel(account.kind)}" +
                                account.last4?.let { " ends $it" }.orEmpty() + ", ${item.balance.format()}"
                            role = Role.Button
                            onClick(if (index == front) "Open accounts" else "Bring to the front") { open(); true }
                        },
                    shine = { tilt.x * 0.8f + (index - at) * 0.7f },
                    // Behind the front card only the ends of the words would stick out.
                    words = { (1f - (index - at) * 1.8f).coerceIn(0f, 1f) },
                )
            }
        }
        Tray(cards.size, { at }, Modifier.align(Alignment.BottomCenter))
    }
}

private val TOP: Dp = 26.dp

/** Stops the fan at a card. A throw goes on to the next one. */
private class Snap(
    private val last: Int,
    private val step: Float,
    private val get: () -> Float,
    private val set: (Float) -> Unit,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val at = get()
        val outwards = at <= 0f && initialVelocity > 0f || at >= last && initialVelocity < 0f
        // The page behind takes over.
        if (outwards) return initialVelocity
        val aim = (at - initialVelocity / step * 0.15f).roundToInt()
            .coerceIn(floor(at).toInt() - 1, ceil(at).toInt() + 1).coerceIn(0, last)
        Animatable(at).animateTo(aim.toFloat(), TURN, initialVelocity = -initialVelocity / step) {
            set(value.coerceIn(0f, last.toFloat()))
        }
        return 0f
    }
}

/** The black foot of the fan. */
@Composable
private fun Tray(count: Int, at: () -> Float, modifier: Modifier) {
    val dot = Tone.muted.copy(alpha = 0.5f)
    val gap = if (count > 1) min(26.dp, 112.dp / (count - 1)) else 0.dp
    Box(
        modifier.size(184.dp, 52.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Tone.surface)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(gap * (count - 1), 8.dp)) {
            repeat(count) { drawCircle(dot, 3.dp.toPx(), Offset(gap.toPx() * it, size.height / 2)) }
        }
        Coin(
            28.dp,
            Modifier.graphicsLayer { translationX = (at() - (count - 1) / 2f) * gap.toPx() },
            // Once round for each card, so that it stands upright when it stops.
            turn = { at() * 360f },
        )
    }
}
