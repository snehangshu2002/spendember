package com.spendember.app.widget

import com.spendember.app.core.Money
import com.spendember.app.core.total
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.AccountRef
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.CandidateEntry
import com.spendember.app.ledger.CandidateSplit
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.PersonRef
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.buttonSuggestions
import com.spendember.app.ledger.isLate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// The parts of the widgets and the pop-up that need no Android, so they can be unit tested.

// ---------- The app lock ----------

/** What a widget has to draw. */
sealed interface WidgetContent<out T> {
    /** Nothing from the ledger: only that the app is locked. */
    data object Locked : WidgetContent<Nothing>

    data class Shown<T>(val model: T) : WidgetContent<T>
}

/**
 * A widget cannot follow whether the app is unlocked right now, so one that would show amounts or names
 * hides them for as long as the lock is on. Its [read] then does not even run.
 */
fun <T> widgetContent(lockOn: Boolean, hiddenByLock: Boolean, read: () -> T): WidgetContent<T> =
    if (lockOn && hiddenByLock) WidgetContent.Locked else WidgetContent.Shown(read())

// ---------- Quick add ----------

data class QuickAddModel(
    val hasCash: Boolean,
    val buttons: List<QuickButton>,
    /** Buttons that need no question first. */
    val atOnce: Set<Long>,
    val suggestion: QuickButton?,
    /** Payee of each live entry made by a widget, to name the one that can be undone. */
    val added: Map<Long, String>,
)

/**
 * The user's own buttons and the undo stay with the lock on. A suggestion does not: its name comes from
 * old entries and may be a person's.
 */
fun quickAddModel(data: LedgerSnapshot, balances: Balances, now: Instant, lockOn: Boolean) = QuickAddModel(
    hasCash = cashAccount(data) != null,
    buttons = data.buttons,
    atOnce = data.buttons.filter { savesAtOnce(it, data) }.map { it.id }.toSet(),
    suggestion = if (lockOn) null else buttonSuggestions(data, balances, now, most = 1).firstOrNull(),
    added = balances.liveEntries.filter { it.source == Source.WIDGET }.associate { it.id to it.payee.orEmpty() },
)

/** The most letters a button of [widthDp] can show at a size that is still easy to read. */
fun lettersIn(widthDp: Float, fontScale: Float): Int = (widthDp / (SMALLEST_LABEL * LETTER_WIDTH * fontScale)).toInt()

/** "Biryani ₹180" in at most [letters] letters. The name is cut, never the price. */
fun buttonLabel(name: String, price: Money?, letters: Int): String {
    val end = price?.let { " " + it.format() } ?: "…"
    return shorten(name, (letters - end.length).coerceAtLeast(2)) + end
}

fun shorten(text: String, letters: Int): String =
    if (text.length <= letters) text else text.take((letters - 1).coerceAtLeast(1)).trimEnd() + "…"

/**
 * How many buttons go side by side: three when every label fits, otherwise two. [lettersFor] says
 * how many letters fit when a row has that many buttons.
 */
fun buttonsAcross(buttons: List<QuickButton>, lettersFor: (Int) -> Int): Int {
    val longest = buttons.maxOfOrNull { it.name.length + (it.price?.let { price -> price.format().length + 1 } ?: 1) } ?: 0
    return if (buttons.size >= 3 && longest <= lettersFor(3)) 3 else buttons.size.coerceIn(1, 2)
}

/** The account a button pays from, or null when it was archived. */
fun accountOf(button: QuickButton, data: LedgerSnapshot): Account? =
    if (button.accountId == null) cashAccount(data)
    else data.accounts.firstOrNull { it.id == button.accountId && it.archivedAt == null }

/** True when one tap has everything it needs to save. */
fun savesAtOnce(button: QuickButton, data: LedgerSnapshot): Boolean =
    button.price != null && accountOf(button, data) != null

const val DOUBLE_TAP_MILLIS = 1_500L

/**
 * Taps on one button share a generation for [DOUBLE_TAP_MILLIS] after the first of them.
 * A later tap starts a new one. [previous] is that button's last generation, if any.
 */
fun tapGeneration(previous: Long?, now: Long): Long =
    if (previous != null && now - previous in 0 until DOUBLE_TAP_MILLIS) previous else now

fun quickAddKey(widgetId: Int, itemId: String, generation: Long) = "widget:$widgetId:$itemId:$generation"

fun cashAccount(data: LedgerSnapshot): Account? =
    data.accounts.filter { it.kind == AccountKind.CASH && it.archivedAt == null }.minByOrNull { it.id }

/** Accounts that money can be spent from, cash first. */
fun spendingAccounts(data: LedgerSnapshot): List<Account> =
    data.accounts.filter { it.archivedAt == null }.sortedBy { it.kind != AccountKind.CASH }

/** Money spent, as typed into a widget or its pop-up. */
fun quickExpense(
    accountId: Long,
    amount: Money,
    categoryId: Long?,
    key: String,
    at: Instant,
    payee: String? = null,
) = CandidateEntry(
    account = AccountRef.ById(accountId),
    occurredAt = at,
    amount = amount,
    direction = Direction.OUT,
    source = Source.WIDGET,
    payee = payee,
    splits = listOf(CandidateSplit(amount, SplitType.EXPENSE, categoryId = categoryId)),
    idempotencyKey = key,
)

fun repayment(accountId: Long, personId: Long, name: String, amount: Money, key: String, at: Instant) =
    CandidateEntry(
        account = AccountRef.ById(accountId),
        occurredAt = at,
        amount = amount,
        direction = Direction.IN,
        source = Source.WIDGET,
        payee = name,
        splits = listOf(CandidateSplit(amount, SplitType.REPAYMENT, person = PersonRef.Existing(personId))),
        idempotencyKey = key,
    )

// ---------- Balance ----------

const val SHOW_MILLIS = 30_000L

/** What stands in for the balance while it is hidden. */
const val HIDDEN_AMOUNT = "₹••••••"

/** Also false when the phone's clock was moved back after the balance was shown. */
fun isShown(shownUntil: Long, now: Long): Boolean = shownUntil - now in 1..SHOW_MILLIS

fun balanceText(available: Money, shown: Boolean): String = if (shown) available.format() else HIDDEN_AMOUNT

// ---------- Dues ----------

/** [late] when any part of it is past its expected date. */
data class Receivable(val personId: Long, val name: String, val amount: Money, val late: Boolean = false)

/** People who still owe me money, the largest amount first. */
fun receivables(balances: Balances, today: LocalDate = LocalDate.now()): List<Receivable> = balances.dues
    .filter { it.due.direction == DueDirection.TO_RECEIVE && it.remaining.isPositive }
    .groupBy { it.person.id }
    .map { (id, dues) ->
        Receivable(id, dues.first().person.name, dues.map { it.remaining }.total(), late = dues.any { it.isLate(today) })
    }
    .sortedWith(compareByDescending<Receivable> { it.amount }.thenBy { it.name.lowercase() })

// ---------- Today ----------

/** [top] is what most of this month went to. */
data class Spending(val today: Money, val month: Money, val top: List<Pair<String, Money>> = emptyList())

fun spending(data: LedgerSnapshot, balances: Balances, now: Instant, zone: ZoneId): Spending {
    val today = now.atZone(zone).toLocalDate()
    val monthStart = today.withDayOfMonth(1)
    val from = monthStart.atStartOfDay(zone).toInstant()
    val until = monthStart.plusMonths(1).atStartOfDay(zone).toInstant()
    return Spending(
        today = balances.spent(
            today.atStartOfDay(zone).toInstant(),
            today.plusDays(1).atStartOfDay(zone).toInstant(),
        ),
        month = balances.spent(from, until),
        top = balances.spentByCategory(from, until).entries
            .filter { it.key != null && it.value.isPositive }.sortedByDescending { it.value }
            .mapNotNull { (id, amount) -> data.categories.firstOrNull { it.id == id }?.let { it.name to amount } }
            .take(2),
    )
}

/** What most was spent on, with as many of [top] as fit on one line of [widthDp]. Null when none does. */
fun mostLine(top: List<Pair<String, Money>>, widthDp: Float, fontScale: Float): String? =
    top.indices.reversed()
        .map { last -> "Most on " + top.take(last + 1).joinToString(", ") { (name, amount) -> "$name ${amount.format()}" } }
        .firstOrNull { it.length <= lettersIn(widthDp, fontScale) }

// ---------- Needs review ----------

fun newestUnclear(balances: Balances): Entry? = balances.unclear.firstOrNull()

/**
 * Whether one tap may turn [entry] into spending: money went out and the whole entry is still
 * unclear. An entry with several parts is left for the app, so that no part is lost.
 */
fun canCategorise(entry: Entry, splits: List<Split>): Boolean =
    entry.deletedAt == null && entry.transferGroupId == null && entry.accountId != null &&
        entry.direction == Direction.OUT && splits.singleOrNull()?.type == SplitType.UNCLEAR

/** The same entry as spending. Only call this when [canCategorise] is true. */
fun asExpense(entry: Entry, split: Split, categoryId: Long?) = CandidateEntry(
    account = AccountRef.ById(requireNotNull(entry.accountId)),
    occurredAt = entry.occurredAt,
    amount = entry.amount,
    direction = entry.direction,
    source = entry.source,
    payee = entry.payee,
    referenceNo = entry.referenceNo,
    splits = listOf(CandidateSplit(entry.amount, SplitType.EXPENSE, categoryId = categoryId, note = split.note)),
    note = entry.note,
    // The user chose the category, so a voice entry counts as confirmed.
    userConfirmed = true,
)

// ---------- Number pad ----------

const val BACKSPACE = "<-"
private const val MAX_RUPEE_DIGITS = 9
private const val MAX_DECIMALS = 2

/**
 * The amount after pressing [key]: a digit, "." or [BACKSPACE]. With [replace], a digit or "."
 * starts again, so that a filled-in amount can simply be typed over.
 */
fun padPress(text: String, key: String, replace: Boolean = false): String {
    if (key == BACKSPACE) return text.dropLast(1)
    val base = if (replace) "" else text
    if (key == ".") return if ('.' in base) base else base.ifEmpty { "0" } + "."
    if (key.length != 1 || key[0] !in '0'..'9') return base
    return when {
        '.' in base -> if (base.substringAfter('.').length < MAX_DECIMALS) base + key else base
        base == "0" -> key
        base.length < MAX_RUPEE_DIGITS -> base + key
        else -> base
    }
}

/** What was typed, as money. Null when it is not a full amount. */
fun typedAmount(text: String): Money? = Money.parse(text.removeSuffix("."))

// ---------- Widget text ----------

/**
 * The font size at which [text] fits on one line of [widthDp] in a monospace font and in [heightDp], at most [maxSp].
 * Widgets cannot shrink text by themselves. With a large font setting it goes below [SMALLEST_TEXT], down to the same
 * size on the screen.
 */
fun fitSp(text: String, widthDp: Float, maxSp: Float, fontScale: Float, heightDp: Float = Float.MAX_VALUE): Float =
    minOf(
        widthDp / (text.length.coerceAtLeast(1) * LETTER_WIDTH * fontScale),
        heightDp / (LINE_HEIGHT * fontScale),
    ).coerceIn(smallest(fontScale), maxSp)

private fun smallest(fontScale: Float) = SMALLEST_TEXT / fontScale.coerceAtLeast(1f)

/** How high lines of these font sizes are together. */
fun linesHeight(fontScale: Float, vararg sizes: Float): Float = sizes.sum() * LINE_HEIGHT * fontScale

/**
 * What to multiply [sizes] by, so that these lines fit in [heightDp] together. From 0.4, so that a home screen that
 * gives less than a widget asked for still gets letters.
 */
fun squeeze(heightDp: Float, fontScale: Float, vararg sizes: Float): Float =
    (heightDp / linesHeight(fontScale, *sizes)).coerceIn(0.4f, 1f)

/** The first of [labels] that fits on one line of [widthDp] in capitals, or else the last, which is the shortest. */
fun labelFor(labels: List<String>, widthDp: Float, fontScale: Float): String =
    labels.firstOrNull { it.length * CAPITAL_WIDTH * SMALLEST_TEXT * fontScale <= widthDp } ?: labels.last()

/** The size of [label], as [labelFor] chose it. */
fun labelSp(label: String, widthDp: Float, fontScale: Float): Float =
    (widthDp / (label.length * CAPITAL_WIDTH * fontScale)).coerceIn(smallest(fontScale), largestLabel(fontScale))

fun labelHeight(fontScale: Float): Float = linesHeight(fontScale, largestLabel(fontScale))

/** A large font setting enlarges micro labels only a little, so that the room goes to the amounts. */
private fun largestLabel(fontScale: Float) = minOf(LABEL, 15f / fontScale)

/** Micro labels in capitals. */
private const val LABEL = 11f

/** The width of a letter compared to its height, at most. */
private const val LETTER_WIDTH = 0.62f
private const val CAPITAL_WIDTH = 0.73f

/** The height of a line compared to its letters, in the phone's own font. */
private const val LINE_HEIGHT = 1.33f
private const val SMALLEST_TEXT = 10f
private const val SMALLEST_LABEL = 10.5f
