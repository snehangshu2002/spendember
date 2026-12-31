package com.spendember.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ui.theme.CardNumber
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// An account as the thing it stands for: a bank card with a chip, a glass pass for a wallet, leather for cash.

private val GOLD = listOf(Color(0xFFF1E0B4), Color(0xFFC9A968), Color(0xFFE6CE96), Color(0xFF9A7A42))
private val SILVER = listOf(Color(0xFFF1F1F4), Color(0xFFA9ABB5), Color(0xFFDCDDE3), Color(0xFF7E808B))

/** What a card is made of: [colors] from the lit corner to the far one, the [sheen] on it and the [chip] in it. */
enum class CardFinish(val colors: List<Color>, val sheen: Color, val chip: List<Color> = GOLD) {
    TEAL(listOf(Color(0xFF0F2933), Color(0xFF09161D)), Color(0xFF67E8F9)),
    PLUM(listOf(Color(0xFF1D162B), Color(0xFF0E0B16)), Color(0xFFC4B5FD), SILVER),
    GRAPHITE(listOf(Color(0xFF23252B), Color(0xFF101114)), Color(0xFFE4E4E7), SILVER),
    GARNET(listOf(Color(0xFF2B141B), Color(0xFF14090D)), Color(0xFFFDA4AF)),
    SAPPHIRE(listOf(Color(0xFF101D32), Color(0xFF0A111F)), Color(0xFF93C5FD)),
    INDIGO(listOf(Color(0xFF1A1B3A), Color(0xFF0C0D1D)), Color(0xFFA5B4FC)),
    BRONZE(listOf(Color(0xFF231B15), Color(0xFF14100D)), Color(0xFFFCD9A8)),
    UMBER(listOf(Color(0xFF231817), Color(0xFF130D0C)), Color(0xFFF5C6B0)),
}

/** Written on every card, by day too. */
val CARD_INK = Color(0xFFFAFAFA)
val CARD_QUIET = Color(0xFFC9C9D1)

// Not a value of this file: CardFinish needs the metals above, and the two would wait for each other.
private fun finishesOf(kind: AccountKind): List<CardFinish> = when (kind) {
    AccountKind.BANK -> listOf(CardFinish.TEAL, CardFinish.PLUM, CardFinish.GRAPHITE, CardFinish.GARNET)
    AccountKind.WALLET -> listOf(CardFinish.SAPPHIRE, CardFinish.INDIGO)
    AccountKind.CASH -> listOf(CardFinish.BRONZE, CardFinish.UMBER)
}

/** The app only knows "bank", so a credit card is one that the user calls so. */
internal fun isCredit(account: Account): Boolean =
    account.kind == AccountKind.BANK && Regex("\\bcredit\\b", RegexOption.IGNORE_CASE).containsMatchIn(account.name)

/** The accounts of a kind take its finishes in turn, oldest first, so that the same account always looks the same. */
fun cardFinishes(accounts: List<Account>): Map<Long, CardFinish> {
    val used = mutableMapOf<AccountKind, Int>()
    return accounts.sortedBy { it.id }.associate { account ->
        val finishes = finishesOf(account.kind)
        val turn = used.getOrDefault(account.kind, 0)
        used[account.kind] = turn + 1
        account.id to if (isCredit(account)) CardFinish.PLUM else finishes[turn % finishes.size]
    }
}

fun accountIcon(kind: AccountKind): ImageVector = when (kind) {
    AccountKind.BANK -> Icons.Bank
    AccountKind.CASH -> Icons.Cash
    AccountKind.WALLET -> Icons.Accounts
}

/** "SBI" for SBI Savings, "AA" for Axis Ace. */
internal fun monogram(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val first = words.firstOrNull() ?: return ""
    if (first.length in 2..4 && first.all { it.isUpperCase() }) return first
    return words.take(2).joinToString("") { it.take(1) }.uppercase()
}

/** Width to height of a bank card, ISO/IEC 7810 ID-1. */
const val CARD_RATIO = 1.586f

internal val CARD = RoundedCornerShape(20.dp)

/** One account as a card. [shine] moves the light on it: 0 at rest, -1 and 1 to the sides. */
@Composable
fun AccountFace(item: AccountItem, finish: CardFinish, modifier: Modifier = Modifier, shine: () -> Float = { 0f }) {
    val account = item.account
    val bank = account.kind == AccountKind.BANK
    Column(
        modifier.shadow(18.dp, CARD, clip = false, ambientColor = Color.Black, spotColor = Color.Black).clip(CARD)
            .material(finish, account.kind, shine)
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.02f))),
                CARD,
            )
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Badge(account)
            Text(
                account.name,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = CARD_INK,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val kind = if (isCredit(account)) "Credit" else accountKindLabel(account.kind)
            // Nothing twice, for an account that is just called "Cash".
            if (!kind.equals(account.name, ignoreCase = true)) Overline(kind, color = CARD_QUIET)
        }
        if (bank) {
            Row(
                Modifier.padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Chip(finish.chip)
                Contactless()
            }
        }
        Spacer(Modifier.weight(1f))
        account.last4?.let {
            // Large text has no room for all of it beside the mark in the corner.
            val hidden = if (LocalDensity.current.fontScale > 1.3f) "••••" else "•••• •••• ••••"
            Text("$hidden $it", Modifier.padding(top = 8.dp), style = CardNumber, color = CARD_QUIET, maxLines = 1, softWrap = false)
        }
        BasicText(
            rupees(item.balance.format(), CARD_INK),
            // The mark in the corner keeps its place.
            Modifier.fillMaxWidth(0.76f).padding(top = 2.dp),
            style = MaterialTheme.typography.displaySmall.copy(color = CARD_INK, fontWeight = FontWeight.Bold),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 26.sp),
        )
    }
}

@Composable
private fun Badge(account: Account) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.height(32.dp).widthIn(min = 32.dp).background(Color.White.copy(alpha = 0.08f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val letters = if (account.kind == AccountKind.BANK) monogram(account.name) else ""
        if (letters.isEmpty()) Icon(accountIcon(account.kind), null, Modifier.size(17.dp), tint = CARD_INK)
        else Text(letters, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = CARD_INK, maxLines = 1)
    }
}

/** The contact pads of a bank card, in worn metal with fine cuts between them. */
@Composable
private fun Chip(metal: List<Color>) = Canvas(Modifier.size(36.dp, 27.dp)) {
    val round = CornerRadius(6.dp.toPx())
    val cut = Color.Black.copy(alpha = 0.5f)
    val pen = 0.9.dp.toPx()
    drawRoundRect(Brush.linearGradient(metal), cornerRadius = round)
    // The middle pad, and three pads on each side of it.
    val pad = Size(size.width * 0.32f, size.height * 0.46f)
    val corner = Offset((size.width - pad.width) / 2, (size.height - pad.height) / 2)
    drawRoundRect(cut, corner, pad, CornerRadius(3.dp.toPx()), style = Stroke(pen))
    val right = corner.x + pad.width
    listOf(corner.y + pad.height * 0.18f, corner.y + pad.height * 0.82f).forEach { y ->
        drawLine(cut, Offset(0f, y), Offset(corner.x, y), pen)
        drawLine(cut, Offset(right, y), Offset(size.width, y), pen)
    }
    drawLine(cut, Offset(size.width / 2, 0f), Offset(size.width / 2, corner.y), pen)
    drawLine(cut, Offset(size.width / 2, corner.y + pad.height), Offset(size.width / 2, size.height), pen)
    // Light on the upper edge.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.Transparent)),
        cornerRadius = round,
        style = Stroke(1.dp.toPx()),
    )
}

/** Four waves, for paying without contact. */
@Composable
private fun Contactless() = Canvas(Modifier.size(16.dp, 20.dp)) {
    repeat(4) { wave ->
        val radius = (4.5f + wave * 4f).dp.toPx()
        drawArc(
            CARD_INK.copy(alpha = 0.7f), -38f, 76f, false,
            Offset(-radius - 2.dp.toPx() + 3.dp.toPx(), size.height / 2 - radius), Size(radius * 2, radius * 2),
            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

// ---------- The material ----------

/** Fine noise, made once. With [brushed] it lies in streaks, as on brushed metal. */
private fun noise(brushed: Boolean): ShaderBrush {
    val random = Random(7)
    val side = 160
    var streak = 0
    val dots = IntArray(side * side) { at ->
        if (at % side == 0) streak = random.nextInt(200)
        val alpha = if (brushed) streak + random.nextInt(56) else random.nextInt(256)
        (alpha shl 24) or 0xFFFFFF
    }
    val picture = Bitmap.createBitmap(dots, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    return ShaderBrush(ImageShader(picture, TileMode.Repeated, TileMode.Repeated))
}

private val BRUSHED by lazy { noise(brushed = true) }
private val GRAIN by lazy { noise(brushed = false) }

/** Makes the noise while the app opens, on another thread, so that the first card does not wait for it. */
suspend fun warmCards() = withContext(Dispatchers.Default) {
    BRUSHED
    GRAIN
}

private fun Modifier.material(finish: CardFinish, kind: AccountKind, shine: () -> Float): Modifier = drawWithCache {
    val base = Brush.linearGradient(finish.colors, Offset.Zero, Offset(size.width, size.height))
    val lamp = Brush.radialGradient(
        listOf(finish.sheen.copy(alpha = 0.13f), finish.sheen.copy(alpha = 0.04f), Color.Transparent),
        center = Offset(size.width * 0.08f, -size.height * 0.1f),
        radius = size.width * 0.8f,
    )
    val texture = if (kind == AccountKind.BANK) BRUSHED else GRAIN
    onDrawBehind {
        drawRect(base)
        // The noise itself is half see-through, so this shows as 3 to 4%.
        drawRect(texture, alpha = if (kind == AccountKind.CASH) 0.07f else 0.06f)
        when (kind) {
            AccountKind.BANK -> rings()
            AccountKind.WALLET -> code()
            AccountKind.CASH -> stitches(finish.sheen)
        }
        drawRect(lamp)
        // A band of light that crosses the card while it is swiped.
        val middle = size.width * (0.3f + 0.9f * shine())
        val band = size.width * 0.26f
        drawRect(
            Brush.linearGradient(
                0f to Color.Transparent, 0.5f to finish.sheen.copy(alpha = 0.07f), 1f to Color.Transparent,
                start = Offset(middle - band, 0f), end = Offset(middle + band, band * 0.8f),
            ),
        )
    }
}

/** Two linked rings of fine lines in the corner, where a bank card has the mark of its network. */
private fun DrawScope.rings() {
    val line = Stroke(1.dp.toPx())
    val radius = size.height * 0.15f
    val middle = Offset(size.width - radius * 2.5f - 12.dp.toPx(), size.height - radius - 16.dp.toPx())
    listOf(0f, radius * 1.25f).forEach { shift ->
        repeat(4) { ring ->
            drawCircle(Color.White.copy(alpha = 0.16f), radius * (1f - ring * 0.2f), middle + Offset(shift, 0f), style = line)
        }
    }
}

/** A few squares of a payment code. It means nothing and cannot be scanned. */
private fun DrawScope.code() {
    val cell = size.height * 0.042f
    val ink = Color.White.copy(alpha = 0.15f)
    val round = CornerRadius(cell * 0.3f)
    fun square(x: Int, y: Int) = drawRoundRect(ink, Offset(x * cell, y * cell), Size(cell * 0.8f, cell * 0.8f), round)
    translate(size.width - cell * 9 - 18.dp.toPx(), size.height - cell * 9 - 18.dp.toPx()) {
        listOf(0 to 0, 6 to 0, 0 to 6).forEach { (x, y) ->
            drawRoundRect(
                ink, Offset((x + 0.1f) * cell, (y + 0.1f) * cell), Size(cell * 2.6f, cell * 2.6f), CornerRadius(cell * 0.7f),
                style = Stroke(cell * 0.45f),
            )
            square(x + 1, y + 1)
        }
        listOf(4 to 0, 4 to 2, 0 to 4, 2 to 4, 4 to 4, 6 to 4, 8 to 4, 5 to 5, 7 to 6, 4 to 7, 6 to 7, 8 to 8, 5 to 8, 8 to 6)
            .forEach { (x, y) -> square(x, y) }
    }
}

/** A stitched edge and a banknote pressed into the leather. */
private fun DrawScope.stitches(thread: Color) {
    val inset = 7.dp.toPx()
    drawRoundRect(
        thread.copy(alpha = 0.2f), Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), CornerRadius(14.dp.toPx()),
        style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
    val note = Size(size.height * 0.42f, size.height * 0.25f)
    val corner = Offset(size.width - note.width - 22.dp.toPx(), size.height - note.height - 22.dp.toPx())
    // A dark line under a light one looks pressed in.
    listOf(1.dp.toPx() to Color.Black.copy(alpha = 0.5f), 0f to thread.copy(alpha = 0.28f)).forEach { (shift, ink) ->
        val line = Stroke(1.2.dp.toPx())
        val at = corner + Offset(0f, shift)
        drawRoundRect(ink, at, note, CornerRadius(4.dp.toPx()), style = line)
        drawCircle(ink, note.height * 0.26f, at + Offset(note.width / 2, note.height / 2), style = line)
        listOf(0.16f, 0.84f).forEach { drawCircle(ink, 1.4.dp.toPx(), at + Offset(note.width * it, note.height / 2)) }
    }
}
