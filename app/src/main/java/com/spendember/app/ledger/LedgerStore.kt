package com.spendember.app.ledger

import com.spendember.app.core.Money
import kotlinx.coroutines.flow.Flow

/** Everything in the ledger, including soft-deleted entries. */
data class LedgerSnapshot(
    val accounts: List<Account> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val splits: List<Split> = emptyList(),
    val people: List<Person> = emptyList(),
    val dues: List<Due> = emptyList(),
    val settlements: List<Settlement> = emptyList(),
    val categories: List<Category> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val repeating: List<Repeating> = emptyList(),
    /** Day of the month, 1 to 31. Null until it is chosen. */
    val salaryDay: Int? = null,
    /** In the order they are shown. */
    val buttons: List<QuickButton> = emptyList(),
    /** Names the user does not want as a button. */
    val hiddenSuggestions: Set<String> = emptySet(),
    val summaries: SummaryState = SummaryState(),
)

/** What was written for the last finished week or month, and what the user closed. */
data class SummaryState(
    /** Which period [text] is about. */
    val writtenFor: String? = null,
    val text: String? = null,
    val closed: Set<String> = emptySet(),
)

/**
 * Raw storage. Screens may read [snapshot]; only [LedgerWriter] may call anything that writes.
 *
 * The snapshot loads the whole ledger, which is fine for one person's entries. If it gets slow
 * after years of data, replace it with queries per screen.
 */
interface LedgerStore {
    /** Emits now and after every committed change. */
    val snapshot: Flow<LedgerSnapshot>

    /** All or nothing: an exception inside [block] undoes every write made in it. */
    suspend fun <T> transaction(block: suspend () -> T): T

    suspend fun account(id: Long): Account?
    suspend fun entry(id: Long): Entry?
    suspend fun entryByKey(idempotencyKey: String): Entry?
    suspend fun entriesInGroup(transferGroupId: String): List<Entry>
    suspend fun entriesOfAccount(accountId: Long): List<Entry>
    suspend fun split(id: Long): Split?
    suspend fun splitsOf(entryId: Long): List<Split>
    suspend fun people(): List<Person>
    suspend fun due(id: Long): Due?
    suspend fun duesOf(personId: Long): List<Due>
    suspend fun duesFromEntry(entryId: Long): List<Due>
    suspend fun settlementsOfDue(dueId: Long): List<Settlement>
    suspend fun settlementsFromEntry(entryId: Long): List<Settlement>

    // Each insert returns the new id.
    suspend fun insertAccount(account: Account): Long
    suspend fun updateAccount(account: Account)
    suspend fun insertEntry(entry: Entry): Long
    suspend fun updateEntry(entry: Entry)
    suspend fun insertSplit(split: Split): Long
    suspend fun insertPerson(person: Person): Long
    suspend fun insertDue(due: Due): Long
    suspend fun insertSettlement(settlement: Settlement): Long
    suspend fun insertBalanceCheck(check: BalanceCheck): Long

    /** Null removes the budget. */
    suspend fun putBudget(categoryId: Long, limit: Money?)
    suspend fun putSalaryDay(day: Int?)
    suspend fun repeating(id: Long): Repeating?
    suspend fun insertRepeating(repeating: Repeating): Long
    suspend fun updateRepeating(repeating: Repeating)
    suspend fun deleteRepeating(id: Long)
    suspend fun buttons(): List<QuickButton>
    suspend fun insertButton(button: QuickButton): Long
    suspend fun updateButton(button: QuickButton)
    suspend fun deleteButton(id: Long)
    suspend fun putHiddenSuggestions(names: Set<String>)
    suspend fun hiddenSuggestions(): Set<String>
    suspend fun summaries(): SummaryState
    suspend fun putSummaries(state: SummaryState)

    /** Removes an entry's splits with the dues and settlements they created, for an edit. */
    suspend fun deleteSplitsOf(entryId: Long)
}
