package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.time.Instant

data class DueStatus(val due: Due, val person: Person, val remaining: Money)

/** Every total the app shows, calculated from one snapshot. Deleted entries never count. */
class Balances(private val data: LedgerSnapshot) {
    val liveEntries: List<Entry> = data.entries.filter { it.deletedAt == null }
        .sortedWith(compareByDescending<Entry> { it.occurredAt }.thenByDescending { it.id })

    private val liveById = liveEntries.associateBy { it.id }
    private val splitById = data.splits.associateBy { it.id }
    private val splitsByEntry = data.splits.groupBy { it.entryId }
    private val personById = data.people.associateBy { it.id }

    fun splitsOf(entryId: Long): List<Split> = splitsByEntry[entryId].orEmpty()

    private fun isLive(splitId: Long) = splitById[splitId]?.entryId in liveById

    /** Dues from live entries, including fully settled ones. */
    val dues: List<DueStatus> = run {
        val paid = data.settlements.filter { isLive(it.repaymentSplitId) }.groupBy { it.dueId }
        data.dues.filter { isLive(it.originSplitId) }.mapNotNull { due ->
            val person = personById[due.personId] ?: return@mapNotNull null
            DueStatus(due, person, due.original - paid[due.id].orEmpty().map { it.amount }.total())
        }
    }

    fun ofAccount(account: Account): Money = account.opening + liveEntries
        .filter { it.accountId == account.id && it.occurredAt >= account.openingAt }
        .map { signed(it) }.total()

    /** Money in hand: banks, wallets and cash. Never includes money still to be received. */
    val availableNow: Money = data.accounts.filter { it.archivedAt == null }.map { ofAccount(it) }.total()

    val toReceive: Money = remaining(DueDirection.TO_RECEIVE)
    val toPay: Money = remaining(DueDirection.TO_PAY)
    val afterDues: Money = availableNow + toReceive - toPay

    /** Spending from [from] up to but not including [until]. Refunds reduce it. */
    fun spent(from: Instant, until: Instant): Money = liveEntries
        .filter { it.occurredAt >= from && it.occurredAt < until }
        .flatMap { entry -> splitsOf(entry.id).map { spending(entry, it) } }.total()

    /** The same spending as [spent], by category id. Null holds what has no category. */
    fun spentByCategory(from: Instant, until: Instant): Map<Long?, Money> = liveEntries
        .filter { it.occurredAt >= from && it.occurredAt < until }
        .flatMap { entry -> splitsOf(entry.id).map { it.categoryId to spending(entry, it) } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, amounts) -> amounts.total() }

    /** Unclear payments are always shown separately from spending. */
    val unclear: List<Entry> = liveEntries.filter { e -> splitsOf(e.id).any { it.type == SplitType.UNCLEAR } }

    private fun remaining(direction: DueDirection) =
        dues.filter { it.due.direction == direction }.map { it.remaining }.total()

    companion object {
        fun signed(entry: Entry): Money =
            if (entry.direction == Direction.IN) entry.amount else -entry.amount

        /** How much one split counts as spending. */
        fun spending(entry: Entry, split: Split): Money = when {
            split.type == SplitType.EXPENSE && entry.direction == Direction.OUT -> split.amount
            split.type == SplitType.EXPENSE -> -split.amount // refund
            // A friend paid for me: my share is spending. A cash loan has an account, so it is not.
            split.type == SplitType.BORROWED && entry.accountId == null -> split.amount
            else -> Money.ZERO
        }
    }
}

/** The account of the entry saved last, whenever that entry happened. Null when it was archived or nothing was saved. */
fun lastUsedAccount(data: LedgerSnapshot): Account? {
    val last = data.entries.filter { it.accountId != null && it.deletedAt == null && it.transferGroupId == null }
        .maxWithOrNull(compareBy({ it.createdAt }, { it.id }))
    return data.accounts.firstOrNull { it.id == last?.accountId && it.archivedAt == null }
}
