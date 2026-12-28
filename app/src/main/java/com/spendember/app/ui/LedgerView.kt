package com.spendember.app.ui

import com.spendember.app.core.Money
import com.spendember.app.core.total
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.BudgetStatus
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.DueStatus
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.Person
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.SafeToSpend
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.Summary
import com.spendember.app.ledger.budgetsOf
import com.spendember.app.ledger.lateDues
import com.spendember.app.ledger.repeatsDue
import com.spendember.app.ledger.safeToSpend
import com.spendember.app.ledger.summaryFor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// What the screens read. Built off the main thread; all totals come from Balances.

enum class EntryKind(val label: String) {
    SPENT("Spent"),
    RECEIVED("Received"),
    LENT("Lent"),
    BORROWED("Borrowed"),
    PAID_BACK("Paid back"),
    TRANSFER("Transfer"),
    UNCLEAR("Unclear"),
}

data class EntryItem(
    val entry: Entry,
    val splits: List<Split>,
    val kind: EntryKind,
    /** Every kind among the parts, for filtering. */
    val kinds: Set<EntryKind>,
    val title: String,
    val detail: String,
    val date: LocalDate,
    val accountName: String,
    /** The other side of a transfer. */
    val partnerId: Long?,
    val searchText: String,
)

data class AccountItem(val account: Account, val balance: Money)

data class PersonEvent(
    val splitId: Long,
    val entryId: Long,
    val at: Instant,
    val text: String,
    val amount: Money,
    /** "+" when they paid me back, "−" when I paid them back, otherwise empty. */
    val sign: String,
    /** Set for a loan that still has something left to pay. */
    val stillDue: Money?,
)

data class PersonItem(
    val person: Person,
    val toReceive: Money,
    val toPay: Money,
    val history: List<PersonEvent>,
)

class LedgerView(
    val data: LedgerSnapshot,
    val balances: Balances,
    val today: LocalDate,
    val zone: ZoneId,
    val spentToday: Money,
    val spentThisMonth: Money,
    val entries: List<EntryItem>,
    val accounts: List<AccountItem>,
    val people: List<PersonItem>,
) {
    val categories: List<Category> get() = data.categories

    /** Null until a salary day is chosen. */
    val safe: SafeToSpend? = safeToSpend(data, balances, today)

    /** Budgets for this calendar month, the most used first. */
    val budgets: List<BudgetStatus> = budgetsOf(data, balances, today, zone)
    val repeatsDue: List<Repeating> = repeatsDue(data, today)
    val lateDues: List<DueStatus> = lateDues(balances, today)

    /** The last finished week or month, until it is closed. */
    val summary: Summary? = summaryFor(data, balances, today, zone)

    /** Finds an entry by its id, or by the id of the other side of a transfer. */
    fun entry(id: Long): EntryItem? = entries.firstOrNull { it.entry.id == id || it.partnerId == id }

    fun person(id: Long): PersonItem? = people.firstOrNull { it.person.id == id }

    fun personNamed(name: String): Person? =
        data.people.firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }

    /**
     * What this person still owes, or is owed. When editing a repayment, [editingEntryId]
     * adds back what that entry already paid off.
     */
    fun dueAmount(personId: Long, direction: DueDirection, editingEntryId: Long = 0): Money {
        val theirs = balances.dues.filter { it.due.personId == personId && it.due.direction == direction }
        val remaining = theirs.map { it.remaining }.total()
        if (editingEntryId == 0L) return remaining
        val dueIds = theirs.map { it.due.id }.toSet()
        val splitIds = balances.splitsOf(editingEntryId).map { it.id }.toSet()
        return remaining + data.settlements
            .filter { it.dueId in dueIds && it.repaymentSplitId in splitIds }
            .map { it.amount }.total()
    }
}

fun buildLedgerView(data: LedgerSnapshot, today: LocalDate, zone: ZoneId): LedgerView {
    val balances = Balances(data)
    fun start(date: LocalDate) = date.atStartOfDay(zone).toInstant()
    val monthStart = today.withDayOfMonth(1)

    val accountById = data.accounts.associateBy { it.id }
    val personById = data.people.associateBy { it.id }
    val categoryById = data.categories.associateBy { it.id }
    val dueById = data.dues.associateBy { it.id }

    // A repayment split may name its person only through the dues it settled.
    val settledPeople = data.settlements.groupBy { it.repaymentSplitId }
        .mapValues { (_, list) -> list.mapNotNull { dueById[it.dueId]?.personId } }

    fun peopleOf(split: Split): List<Long> =
        (listOfNotNull(split.personId) + settledPeople[split.id].orEmpty()).distinct()

    val transfers = balances.liveEntries.filter { it.transferGroupId != null }.groupBy { it.transferGroupId }

    val entries = balances.liveEntries.mapNotNull { entry ->
        val partner = entry.transferGroupId?.let { group -> transfers[group]?.firstOrNull { it.id != entry.id } }
        // A transfer is one row, shown from the side the money left.
        if (partner != null && entry.direction == Direction.IN && partner.direction == Direction.OUT) {
            return@mapNotNull null
        }
        val splits = balances.splitsOf(entry.id)
        val kinds = kindsOf(entry, splits)
        val kind = when {
            EntryKind.UNCLEAR in kinds -> EntryKind.UNCLEAR
            EntryKind.SPENT in kinds -> EntryKind.SPENT
            else -> kinds.first()
        }
        val names = splits.flatMap { peopleOf(it) }.distinct().mapNotNull { personById[it]?.name }
        val categories = splits.mapNotNull { split -> split.categoryId?.let { categoryById[it]?.name } }.distinct()
        val account = entry.accountId?.let { accountById[it]?.name ?: "Unknown account" }
        val accountName = account ?: "paid by ${names.joinToString().ifEmpty { "someone else" }}"
        val payee = entry.payee?.takeIf { it.isNotBlank() }
        val note = entry.note?.takeIf { it.isNotBlank() }

        val title = when {
            kind == EntryKind.TRANSFER && partner != null -> {
                val other = partner.accountId?.let { accountById[it]?.name } ?: "Unknown account"
                if (entry.direction == Direction.OUT) "$accountName to $other" else "$other to $accountName"
            }
            payee != null -> payee
            (kind == EntryKind.LENT || kind == EntryKind.BORROWED || kind == EntryKind.PAID_BACK) &&
                names.isNotEmpty() -> names.joinToString()
            categories.isNotEmpty() -> categories.joinToString()
            note != null -> note
            else -> kind.label.replaceFirstChar { it.uppercase() }
        }
        val kindText = when {
            kind == EntryKind.PAID_BACK && entry.direction == Direction.IN -> "Paid back to you"
            kind == EntryKind.PAID_BACK -> "You paid back"
            kind == EntryKind.SPENT && EntryKind.LENT in kinds -> "Spent and shared"
            else -> kind.label
        }
        val detail = if (kind == EntryKind.TRANSFER) {
            "$kindText, ${formatTime(entry.occurredAt, zone)}"
        } else {
            "$kindText, $accountName, ${formatTime(entry.occurredAt, zone)}"
        }
        val words = listOfNotNull(entry.payee, entry.note) + splits.mapNotNull { it.note } + names + categories

        EntryItem(
            entry = entry,
            splits = splits,
            kind = kind,
            kinds = if (splits.any { it.type == SplitType.BORROWED }) kinds.toSet() + EntryKind.BORROWED else kinds.toSet(),
            title = title,
            detail = detail,
            date = entry.occurredAt.atZone(zone).toLocalDate(),
            accountName = accountName,
            partnerId = partner?.id,
            searchText = words.joinToString("\n"),
        )
    }

    val accounts = data.accounts.filter { it.archivedAt == null }
        .map { AccountItem(it, balances.ofAccount(it)) }

    val openBySplit = balances.dues.associateBy { it.due.originSplitId }
    val events = mutableMapOf<Long, MutableList<PersonEvent>>()
    for (entry in balances.liveEntries) {
        for (split in balances.splitsOf(entry.id)) {
            val text = when (split.type) {
                SplitType.LENT -> "You lent"
                SplitType.BORROWED -> if (entry.accountId == null) "Paid for you" else "You borrowed"
                SplitType.REPAYMENT -> if (entry.direction == Direction.IN) "Paid you back" else "You paid back"
                SplitType.EXPENSE -> "Spent"
                SplitType.INCOME -> "Received"
                SplitType.TRANSFER -> "Transfer"
                SplitType.UNCLEAR -> "Unclear"
            }
            val event = PersonEvent(
                splitId = split.id,
                entryId = entry.id,
                at = entry.occurredAt,
                text = text,
                amount = split.amount,
                sign = if (split.type == SplitType.REPAYMENT) (if (entry.direction == Direction.IN) "+" else "−") else "",
                stillDue = openBySplit[split.id]?.remaining?.takeIf { it.isPositive },
            )
            peopleOf(split).forEach { events.getOrPut(it) { mutableListOf() }.add(event) }
        }
    }

    val duesByPerson = balances.dues.groupBy { it.due.personId }
    val people = data.people.map { person ->
        val dues = duesByPerson[person.id].orEmpty()
        PersonItem(
            person = person,
            toReceive = dues.filter { it.due.direction == DueDirection.TO_RECEIVE }.map { it.remaining }.total(),
            toPay = dues.filter { it.due.direction == DueDirection.TO_PAY }.map { it.remaining }.total(),
            history = events[person.id].orEmpty(),
        )
    }.sortedWith(
        compareBy<PersonItem> { !(it.toReceive.isPositive || it.toPay.isPositive) }
            .thenBy { it.person.name.lowercase() },
    )

    return LedgerView(
        data = data,
        balances = balances,
        today = today,
        zone = zone,
        spentToday = balances.spent(start(today), start(today.plusDays(1))),
        spentThisMonth = balances.spent(start(monthStart), start(monthStart.plusMonths(1))),
        entries = entries,
        accounts = accounts,
        people = people,
    )
}

private fun kindsOf(entry: Entry, splits: List<Split>): List<EntryKind> {
    if (entry.transferGroupId != null) return listOf(EntryKind.TRANSFER)
    return splits.map { split ->
        when (split.type) {
            SplitType.EXPENSE -> EntryKind.SPENT
            SplitType.TRANSFER -> EntryKind.TRANSFER
            SplitType.LENT -> EntryKind.LENT
            // A friend paid for me: to me that is something I spent.
            SplitType.BORROWED -> if (entry.accountId == null) EntryKind.SPENT else EntryKind.BORROWED
            SplitType.REPAYMENT -> EntryKind.PAID_BACK
            SplitType.INCOME -> EntryKind.RECEIVED
            SplitType.UNCLEAR -> EntryKind.UNCLEAR
        }
    }.distinct().ifEmpty { listOf(EntryKind.UNCLEAR) }
}
