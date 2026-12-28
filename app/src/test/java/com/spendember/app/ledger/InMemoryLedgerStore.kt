package com.spendember.app.ledger

import com.spendember.app.core.Money
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** A [LedgerStore] for tests. A transaction that throws is rolled back, and keys are unique as in Room. */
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

    override suspend fun updateSplit(split: Split) {
        data = data.copy(splits = data.splits.map { if (it.id == split.id) split else it })
    }

    override suspend fun updateDue(due: Due) {
        data = data.copy(dues = data.dues.map { if (it.id == due.id) due else it })
    }

    override suspend fun deleteSplit(splitId: Long) {
        val dueIds = data.dues.filter { it.originSplitId == splitId }.map { it.id }.toSet()
        data = data.copy(
            splits = data.splits.filterNot { it.id == splitId },
            dues = data.dues.filterNot { it.id in dueIds },
            settlements = data.settlements.filterNot { it.repaymentSplitId == splitId || it.dueId in dueIds },
        )
    }

    override suspend fun deleteSettlementsFrom(entryId: Long) {
        val splitIds = splitIdsOf(entryId)
        data = data.copy(settlements = data.settlements.filterNot { it.repaymentSplitId in splitIds })
    }

    override suspend fun importBatch(id: Long) = data.importBatches.find { it.id == id }
    override suspend fun importBatchByHash(fileHash: String) = data.importBatches.find { it.fileHash == fileHash }

    override suspend fun insertImportBatch(batch: ImportBatch): Long {
        check(data.importBatches.none { it.fileHash == batch.fileHash }) { "File hash already used" }
        check(data.accounts.any { it.id == batch.accountId }) { "No account ${batch.accountId}" }
        val id = ++lastId
        data = data.copy(importBatches = data.importBatches + batch.copy(id = id))
        return id
    }

    override suspend fun importItem(id: Long) = data.importItems.find { it.id == id }
    override suspend fun importItemOfEntry(entryId: Long) = data.importItems.find { it.entryId == entryId }

    override suspend fun importedItem(accountId: Long, fingerprint: String): ImportItem? {
        val batches = data.importBatches.filter { it.accountId == accountId }.map { it.id }.toSet()
        return data.importItems.find {
            it.batchId in batches && it.fingerprint == fingerprint &&
                (it.state == ItemState.SAVED || it.state == ItemState.JOINED)
        }
    }

    override suspend fun insertImportItem(item: ImportItem): Long {
        val id = ++lastId
        checkItem(item.copy(id = id))
        data = data.copy(importItems = data.importItems + item.copy(id = id))
        return id
    }

    override suspend fun updateImportItem(item: ImportItem) {
        checkItem(item)
        data = data.copy(importItems = data.importItems.map { if (it.id == item.id) item else it })
    }

    private fun checkItem(item: ImportItem) {
        check(data.importBatches.any { it.id == item.batchId }) { "No batch ${item.batchId}" }
        check(item.entryId == null || data.entries.any { it.id == item.entryId }) { "No entry ${item.entryId}" }
        val others = data.importItems.filterNot { it.id == item.id }
        check(others.none { it.batchId == item.batchId && it.rowNo == item.rowNo }) { "Row saved twice" }
        check(item.entryId == null || others.none { it.entryId == item.entryId }) { "Entry linked twice" }
    }

    override suspend fun insertRefusedMatch(refused: RefusedMatch) {
        if (refused !in data.refusedMatches) data = data.copy(refusedMatches = data.refusedMatches + refused)
    }

    override suspend fun insertAccountKey(key: AccountKey) {
        if (key !in data.accountKeys) data = data.copy(accountKeys = data.accountKeys + key)
    }

    override suspend fun payeeRule(payee: String) = data.payeeRules.find { it.payee == payee }

    override suspend fun insertPayeeRule(rule: PayeeRule): Long {
        check(data.payeeRules.none { it.payee == rule.payee }) { "Payee already has a rule" }
        val id = ++lastId
        data = data.copy(payeeRules = data.payeeRules + rule.copy(id = id))
        return id
    }

    override suspend fun updatePayeeRule(rule: PayeeRule) {
        data = data.copy(payeeRules = data.payeeRules.map { if (it.id == rule.id) rule else it })
    }

    override suspend fun deletePayeeRule(id: Long) {
        data = data.copy(payeeRules = data.payeeRules.filterNot { it.id == id })
    }

    override suspend fun putStatementLayout(layout: StatementLayout) {
        val others = data.statementLayouts.filterNot { it.headerSignature == layout.headerSignature }
        data = data.copy(statementLayouts = others + layout)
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
