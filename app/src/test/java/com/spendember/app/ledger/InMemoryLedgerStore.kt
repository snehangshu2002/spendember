package com.spendember.app.ledger

import com.spendember.app.core.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** A [LedgerStore] for tests. A transaction that throws is rolled back. */
class InMemoryLedgerStore : LedgerStore {
    private val committed = MutableStateFlow(LedgerSnapshot())
    private var lastId = 0L

    var data = LedgerSnapshot()
        private set
    var balanceChecks = emptyList<BalanceCheck>()
        private set

    /** Makes the next due insert fail, to test rollback part way through a write. */
    var failOnInsertDue = false

    override val snapshot: Flow<LedgerSnapshot> = committed

    override suspend fun <T> transaction(block: suspend () -> T): T {
        val dataBefore = data
        val checksBefore = balanceChecks
        try {
            val result = block()
            committed.value = data
            return result
        } catch (e: Throwable) {
            data = dataBefore
            balanceChecks = checksBefore
            throw e
        }
    }

    override suspend fun account(id: Long) = data.accounts.find { it.id == id }
    override suspend fun entry(id: Long) = data.entries.find { it.id == id }
    override suspend fun entryByKey(idempotencyKey: String) =
        data.entries.find { it.idempotencyKey == idempotencyKey }

    override suspend fun entriesInGroup(transferGroupId: String) =
        data.entries.filter { it.transferGroupId == transferGroupId }

    override suspend fun entriesOfAccount(accountId: Long) = data.entries.filter { it.accountId == accountId }
    override suspend fun split(id: Long) = data.splits.find { it.id == id }
    override suspend fun splitsOf(entryId: Long) = data.splits.filter { it.entryId == entryId }
    override suspend fun people() = data.people
    override suspend fun due(id: Long) = data.dues.find { it.id == id }
    override suspend fun duesOf(personId: Long) = data.dues.filter { it.personId == personId }

    override suspend fun duesFromEntry(entryId: Long): List<Due> {
        val splitIds = splitIdsOf(entryId)
        return data.dues.filter { it.originSplitId in splitIds }
    }

    override suspend fun settlementsOfDue(dueId: Long) = data.settlements.filter { it.dueId == dueId }

    override suspend fun settlementsFromEntry(entryId: Long): List<Settlement> {
        val splitIds = splitIdsOf(entryId)
        return data.settlements.filter { it.repaymentSplitId in splitIds }
    }

    override suspend fun insertAccount(account: Account): Long {
        val id = ++lastId
        data = data.copy(accounts = data.accounts + account.copy(id = id))
        return id
    }

    override suspend fun updateAccount(account: Account) {
        data = data.copy(accounts = data.accounts.map { if (it.id == account.id) account else it })
    }

    override suspend fun insertEntry(entry: Entry): Long {
        val id = ++lastId
        checkKeyIsFree(entry.copy(id = id))
        data = data.copy(entries = data.entries + entry.copy(id = id))
        return id
    }

    override suspend fun updateEntry(entry: Entry) {
        checkKeyIsFree(entry)
        data = data.copy(entries = data.entries.map { if (it.id == entry.id) entry else it })
    }

    override suspend fun insertSplit(split: Split): Long {
        val id = ++lastId
        data = data.copy(splits = data.splits + split.copy(id = id))
        return id
    }

    override suspend fun insertPerson(person: Person): Long {
        val id = ++lastId
        data = data.copy(people = data.people + person.copy(id = id))
        return id
    }

    override suspend fun insertDue(due: Due): Long {
        check(!failOnInsertDue) { "Simulated storage failure" }
        val id = ++lastId
        data = data.copy(dues = data.dues + due.copy(id = id))
        return id
    }

    override suspend fun insertSettlement(settlement: Settlement): Long {
        check(data.dues.any { it.id == settlement.dueId }) { "No due ${settlement.dueId}" }
        val id = ++lastId
        data = data.copy(settlements = data.settlements + settlement.copy(id = id))
        return id
    }

    override suspend fun insertBalanceCheck(check: BalanceCheck): Long {
        val id = ++lastId
        balanceChecks = balanceChecks + check.copy(id = id)
        return id
    }

    override suspend fun putBudget(categoryId: Long, limit: Money?) {
        val others = data.budgets.filterNot { it.categoryId == categoryId }
        data = data.copy(budgets = if (limit == null) others else others + Budget(categoryId, limit))
    }

    override suspend fun putSalaryDay(day: Int?) {
        data = data.copy(salaryDay = day)
    }

    override suspend fun repeating(id: Long) = data.repeating.find { it.id == id }

    override suspend fun insertRepeating(repeating: Repeating): Long {
        val id = ++lastId
        data = data.copy(repeating = data.repeating + repeating.copy(id = id))
        return id
    }

    override suspend fun updateRepeating(repeating: Repeating) {
        data = data.copy(repeating = data.repeating.map { if (it.id == repeating.id) repeating else it })
    }

    override suspend fun deleteRepeating(id: Long) {
        data = data.copy(repeating = data.repeating.filterNot { it.id == id })
    }

    override suspend fun buttons() = data.buttons.sortedWith(compareBy({ it.position }, { it.id }))

    override suspend fun insertButton(button: QuickButton): Long {
        val id = ++lastId
        data = data.copy(buttons = data.buttons + button.copy(id = id))
        return id
    }

    override suspend fun updateButton(button: QuickButton) {
        data = data.copy(buttons = data.buttons.map { if (it.id == button.id) button else it })
        data = data.copy(buttons = buttons())
    }

    override suspend fun deleteButton(id: Long) {
        data = data.copy(buttons = data.buttons.filterNot { it.id == id })
    }

    override suspend fun hiddenSuggestions() = data.hiddenSuggestions
    override suspend fun putHiddenSuggestions(names: Set<String>) {
        data = data.copy(hiddenSuggestions = names)
    }

    override suspend fun summaries() = data.summaries
    override suspend fun putSummaries(state: SummaryState) {
        data = data.copy(summaries = state)
    }

    override suspend fun deleteSplitsOf(entryId: Long) {
        val splitIds = splitIdsOf(entryId)
        val dueIds = data.dues.filter { it.originSplitId in splitIds }.map { it.id }.toSet()
        data = data.copy(
            splits = data.splits.filterNot { it.id in splitIds },
            dues = data.dues.filterNot { it.id in dueIds },
            settlements = data.settlements.filterNot { it.repaymentSplitId in splitIds || it.dueId in dueIds },
        )
    }

    private fun splitIdsOf(entryId: Long): Set<Long> =
        data.splits.filter { it.entryId == entryId }.map { it.id }.toSet()

    private fun checkKeyIsFree(entry: Entry) {
        val key = entry.idempotencyKey ?: return
        check(data.entries.none { it.idempotencyKey == key && it.id != entry.id }) {
            "Idempotency key already used: $key"
        }
    }
}
