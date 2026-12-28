package com.moneytrail.app.widget

import com.moneytrail.app.core.Money
import com.moneytrail.app.core.total
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ledger.AccountRef
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.CandidateEntry
import com.moneytrail.app.ledger.CandidateSplit
import com.moneytrail.app.ledger.Direction
import com.moneytrail.app.ledger.DueDirection
import com.moneytrail.app.ledger.Entry
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ledger.PersonRef
import com.moneytrail.app.ledger.Source
import com.moneytrail.app.ledger.Split
import com.moneytrail.app.ledger.SplitType
import java.time.Instant
import java.time.ZoneId

// The parts of the widgets and the pop-up that need no Android, so they can be unit tested.

// ---------- Quick add ----------

data class Favourite(val id: String, val name: String, val price: Money, val category: String)

/** The one-tap buttons. Keep them here, so that settings can change them later. */
val FAVOURITES = listOf(
    Favourite("tea", "Tea", Money.rupees(10), "Food"),
    Favourite("metro", "Metro", Money.rupees(20), "Transport"),
    Favourite("lunch", "Lunch", Money.rupees(80), "Food"),
)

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

fun categoryId(data: LedgerSnapshot, name: String): Long? =
    data.categories.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id

/** Money spent from cash, as typed into a widget or its pop-up. */
fun cashExpense(
    cashId: Long,
    amount: Money,
    categoryId: Long?,
    key: String,
    at: Instant,
    payee: String? = null,
) = CandidateEntry(
    account = AccountRef.ById(cashId),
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

data class Receivable(val personId: Long, val name: String, val amount: Money)

/** People who still owe me money, the largest amount first. */
fun receivables(balances: Balances): List<Receivable> = balances.dues
    .filter { it.due.direction == DueDirection.TO_RECEIVE && it.remaining.isPositive }
    .groupBy { it.person.id }
    .map { (id, dues) -> Receivable(id, dues.first().person.name, dues.map { it.remaining }.total()) }
    .sortedWith(compareByDescending<Receivable> { it.amount }.thenBy { it.name.lowercase() })

// ---------- Today ----------

data class Spending(val today: Money, val month: Money)

fun spending(balances: Balances, now: Instant, zone: ZoneId): Spending {
    val today = now.atZone(zone).toLocalDate()
    val monthStart = today.withDayOfMonth(1)
    return Spending(
        today = balances.spent(
            today.atStartOfDay(zone).toInstant(),
            today.plusDays(1).atStartOfDay(zone).toInstant(),
        ),
        month = balances.spent(
            monthStart.atStartOfDay(zone).toInstant(),
            monthStart.plusMonths(1).atStartOfDay(zone).toInstant(),
        ),
    )
}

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
 * The font size at which [text] fits on one line of [widthDp] in a monospace font, at most [maxSp].
 * Widgets cannot shrink text by themselves.
 */
fun fitSp(text: String, widthDp: Float, maxSp: Float, fontScale: Float): Float =
    (widthDp / (text.length.coerceAtLeast(1) * 0.62f * fontScale)).coerceIn(10f, maxSp)
