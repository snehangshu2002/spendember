package com.spendember.app.data

import androidx.room.withTransaction
import com.spendember.app.core.Money
import com.spendember.app.data.db.BudgetEntity
import com.spendember.app.data.db.MoneyDatabase
import com.spendember.app.data.db.SettingEntity
import com.spendember.app.data.db.toEntity
import com.spendember.app.data.db.toModel
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.BalanceCheck
import com.spendember.app.ledger.Due
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.LedgerStore
import com.spendember.app.ledger.Person
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.Settlement
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SummaryState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private const val SALARY_DAY = "salaryDay"
private const val HIDDEN_SUGGESTIONS = "hiddenSuggestions"
private const val SUMMARY_FOR = "summaryFor"
private const val SUMMARY_TEXT = "summaryText"
private const val SUMMARY_CLOSED = "summaryClosed"

class RoomLedgerStore(private val db: MoneyDatabase) : LedgerStore {
    private val dao = db.ledgerDao()

    // One signal for all tables, then one transaction to read them, so no half-written state is seen.
    override val snapshot: Flow<LedgerSnapshot> = db.invalidationTracker
        .createFlow("account", "entry", "split", "person", "due", "settlement", "category", "budget", "repeating", "setting", "quick_button")
        .conflate()
        .map { readSnapshot() }
        .flowOn(Dispatchers.IO)
        .conflate()

    private suspend fun readSnapshot(): LedgerSnapshot = db.withTransaction {
        LedgerSnapshot(
            accounts = dao.accounts().map { it.toModel() },
            entries = dao.entries().map { it.toModel() },
            splits = dao.splits().map { it.toModel() },
            people = dao.people().map { it.toModel() },
            dues = dao.dues().map { it.toModel() },
            settlements = dao.settlements().map { it.toModel() },
            categories = dao.categories().map { it.toModel() },
            budgets = dao.budgets().map { it.toModel() },
            repeating = dao.repeating().map { it.toModel() },
            salaryDay = dao.setting(SALARY_DAY)?.toIntOrNull(),
            buttons = buttons(),
            hiddenSuggestions = hiddenSuggestions(),
            summaries = summaries(),
        )
    }

    override suspend fun <T> transaction(block: suspend () -> T): T = db.withTransaction { block() }

    override suspend fun account(id: Long): Account? = dao.account(id)?.toModel()

    override suspend fun entry(id: Long): Entry? = dao.entry(id)?.toModel()

    override suspend fun entryByKey(idempotencyKey: String): Entry? =
        dao.entryByKey(idempotencyKey)?.toModel()

    override suspend fun entriesInGroup(transferGroupId: String): List<Entry> =
        dao.entriesInGroup(transferGroupId).map { it.toModel() }

    override suspend fun entriesOfAccount(accountId: Long): List<Entry> =
        dao.entriesOfAccount(accountId).map { it.toModel() }

    override suspend fun split(id: Long): Split? = dao.split(id)?.toModel()

    override suspend fun splitsOf(entryId: Long): List<Split> = dao.splitsOf(entryId).map { it.toModel() }

    override suspend fun people(): List<Person> = dao.people().map { it.toModel() }

    override suspend fun due(id: Long): Due? = dao.due(id)?.toModel()

    override suspend fun duesOf(personId: Long): List<Due> = dao.duesOf(personId).map { it.toModel() }

    override suspend fun duesFromEntry(entryId: Long): List<Due> =
        dao.duesFromEntry(entryId).map { it.toModel() }

    override suspend fun settlementsOfDue(dueId: Long): List<Settlement> =
        dao.settlementsOfDue(dueId).map { it.toModel() }

    override suspend fun settlementsFromEntry(entryId: Long): List<Settlement> =
        dao.settlementsFromEntry(entryId).map { it.toModel() }

    override suspend fun insertAccount(account: Account): Long = dao.insertAccount(account.toEntity())

    override suspend fun updateAccount(account: Account) = dao.updateAccount(account.toEntity())

    override suspend fun insertEntry(entry: Entry): Long = dao.insertEntry(entry.toEntity())

    override suspend fun updateEntry(entry: Entry) = dao.updateEntry(entry.toEntity())

    override suspend fun insertSplit(split: Split): Long = dao.insertSplit(split.toEntity())

    override suspend fun insertPerson(person: Person): Long = dao.insertPerson(person.toEntity())

    override suspend fun insertDue(due: Due): Long = dao.insertDue(due.toEntity())

    override suspend fun insertSettlement(settlement: Settlement): Long =
        dao.insertSettlement(settlement.toEntity())

    override suspend fun insertBalanceCheck(check: BalanceCheck): Long =
        dao.insertBalanceCheck(check.toEntity())

    override suspend fun putBudget(categoryId: Long, limit: Money?) =
        if (limit == null) dao.deleteBudget(categoryId) else dao.putBudget(BudgetEntity(categoryId, limit.paise))

    override suspend fun putSalaryDay(day: Int?) =
        if (day == null) dao.deleteSetting(SALARY_DAY) else dao.putSetting(SettingEntity(SALARY_DAY, day.toString()))

    override suspend fun repeating(id: Long): Repeating? = dao.repeating(id)?.toModel()

    override suspend fun insertRepeating(repeating: Repeating): Long = dao.insertRepeating(repeating.toEntity())

    override suspend fun updateRepeating(repeating: Repeating) = dao.updateRepeating(repeating.toEntity())

    override suspend fun deleteRepeating(id: Long) = dao.deleteRepeating(id)

    override suspend fun buttons(): List<QuickButton> = dao.buttons().map { it.toModel() }

    override suspend fun insertButton(button: QuickButton): Long = dao.insertButton(button.toEntity())

    override suspend fun updateButton(button: QuickButton) = dao.updateButton(button.toEntity())

    override suspend fun deleteButton(id: Long) = dao.deleteButton(id)

    override suspend fun hiddenSuggestions(): Set<String> = lines(HIDDEN_SUGGESTIONS)

    override suspend fun putHiddenSuggestions(names: Set<String>) = putLines(HIDDEN_SUGGESTIONS, names)

    override suspend fun summaries() =
        SummaryState(dao.setting(SUMMARY_FOR), dao.setting(SUMMARY_TEXT), lines(SUMMARY_CLOSED))

    override suspend fun putSummaries(state: SummaryState) {
        put(SUMMARY_FOR, state.writtenFor)
        put(SUMMARY_TEXT, state.text)
        putLines(SUMMARY_CLOSED, state.closed)
    }

    private suspend fun lines(name: String): Set<String> =
        dao.setting(name).orEmpty().lines().filter { it.isNotEmpty() }.toSet()

    private suspend fun putLines(name: String, values: Set<String>) =
        put(name, values.joinToString("\n") { it.replace('\n', ' ') }.ifEmpty { null })

    private suspend fun put(name: String, value: String?) =
        if (value == null) dao.deleteSetting(name) else dao.putSetting(SettingEntity(name, value))

    // Order matters: each step removes rows that point at the next one.
    override suspend fun deleteSplitsOf(entryId: Long) = db.withTransaction {
        dao.deleteSettlementsTouching(entryId)
        dao.deleteDuesFrom(entryId)
        dao.deleteSplits(entryId)
    }
}
