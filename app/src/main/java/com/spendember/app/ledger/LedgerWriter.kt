package com.spendember.app.ledger

import com.spendember.app.core.Money
import java.time.Instant
import java.time.LocalDate

sealed interface AccountRef {
    data class ById(val id: Long) : AccountRef

    /** A friend paid for me: none of my money moved. */
    data object PaidByPerson : AccountRef
}

sealed interface PersonRef {
    data class Existing(val id: Long) : PersonRef

    /** Reuses a person whose name matches, ignoring case and outer spaces. */
    data class New(val name: String) : PersonRef
}

data class CandidateSplit(
    val amount: Money,
    val type: SplitType,
    val categoryId: Long? = null,
    val person: PersonRef? = null,
    val note: String? = null,
    /** For LENT and BORROWED: when the money is expected back. */
    val expectedOn: LocalDate? = null,
    /** For REPAYMENT: the due to settle. Null settles this person's oldest dues first. */
    val settlesDueId: Long? = null,
)

/** What every source (typing, widget, statement, voice) produces before anything is saved. */
data class CandidateEntry(
    val account: AccountRef,
    val occurredAt: Instant,
    val amount: Money,
    val direction: Direction,
    val source: Source,
    val payee: String? = null,
    val referenceNo: String? = null,
    /** Empty means one UNCLEAR split for the full amount. */
    val splits: List<CandidateSplit> = emptyList(),
    val note: String? = null,
    val idempotencyKey: String? = null,
    /** Voice entries are rejected unless the user confirmed them. */
    val userConfirmed: Boolean = false,
)

data class TransferRequest(
    val fromAccountId: Long,
    val toAccountId: Long,
    val amount: Money,
    val occurredAt: Instant,
    val source: Source,
    val note: String? = null,
    val idempotencyKey: String? = null,
    /** Voice transfers are rejected unless the user confirmed them. */
    val userConfirmed: Boolean = false,
    val referenceNo: String? = null,
)

/** One statement file, ready to be saved. */
data class BatchRequest(
    /** Of the whole file, so that it is imported only once. */
    val fileHash: String,
    val accountId: Long,
    val rows: List<StatementRow>,
    val opening: Money? = null,
    val closing: Money? = null,
)

/** What the user agreed to for one row. */
sealed interface RowDecision {
    /** A new entry, filled in by a payee rule, otherwise unclear. */
    data object SaveNew : RowDecision

    /** A new transfer with [otherAccountId], such as cash taken from an ATM. */
    data class SaveAsTransfer(val otherAccountId: Long) : RowDecision

    /** The row is the payment of this entry. */
    data class Join(val entryId: Long, val matchedBy: MatchedBy) : RowDecision

    /** Join, and take the statement's amount. [parts] is needed when it cannot be divided by itself. */
    data class Correct(val entryId: Long, val parts: List<CandidateSplit>? = null) : RowDecision

    data object Ignore : RowDecision

    /** Decide later, with [LedgerWriter.resolveRow]. */
    data object Wait : RowDecision
}

sealed interface BatchResult {
    data class Saved(val batchId: Long) : BatchResult

    /** Nothing was written. [rowNo] is the row that could not be saved, if it was one row. */
    data class Rejected(val error: LedgerError, val rowNo: Int? = null) : BatchResult
}

enum class LedgerError(val message: String) {
    AMOUNT_NOT_POSITIVE("Enter an amount above zero"),
    SPLITS_DO_NOT_ADD_UP("The parts must add up to the full amount"),
    PERSON_REQUIRED("Choose a person"),
    WRONG_DIRECTION("This type does not fit money moving this way"),
    ACCOUNT_NOT_FOUND("Choose an account"),
    SAME_ACCOUNT("Choose two different accounts"),
    REPAYMENT_TOO_LARGE("This is more than what is still due"),
    DUE_NOT_FOUND("That due was not found"),
    DUE_ALREADY_SETTLED("Part of this has been paid back. Remove the repayment first"),
    ENTRY_NOT_FOUND("That entry was not found"),
    TRANSFER_NOT_EDITABLE("Delete the transfer and add it again"),
    NOT_CONFIRMED("Confirm this entry before saving"),
    REPEAT_NOT_DUE("This was already confirmed or skipped"),
    FILE_ALREADY_IMPORTED("This file was already imported"),
    NOTHING_TO_IMPORT("This file has no rows"),
    ROWS_INCOMPLETE("Choose what to do with each row"),
    ROW_NOT_FOUND("That statement row was not found"),
    ROW_ALREADY_SAVED("That statement row is already saved"),
    ENTRY_ALREADY_LINKED("That entry already has a statement row"),
    NOT_THE_SAME_PAYMENT("This row is not the payment of that entry"),
    NOT_JOINED("This entry was not joined to a statement row"),
    CHOOSE_PARTS("Choose how to divide the new amount"),
    PAID_MORE_THAN_THAT("More than this has already been paid back"),
    PAYEE_REQUIRED("Enter a payee"),
    DIGITS_REQUIRED("Enter the digits of the account"),
}

sealed interface PostResult {
    data class Posted(val entryId: Long) : PostResult

    /** The idempotency key was already used. Nothing was written. */
    data class Duplicate(val entryId: Long) : PostResult

    /** Nothing was written. */
    data class Rejected(val error: LedgerError) : PostResult
}

/** The only code allowed to change ledger tables. Each call is one transaction. */
interface LedgerWriter {
    suspend fun post(candidate: CandidateEntry): PostResult

    /** Writes both linked sides. Returns the id of the outgoing side. */
    suspend fun postTransfer(request: TransferRequest): PostResult

    /** Replaces an entry's details and splits, keeping its id, source and creation time. */
    suspend fun edit(entryId: Long, replacement: CandidateEntry): PostResult

    /** Soft delete. Both sides of a transfer go together. Null means it worked. */
    suspend fun delete(entryId: Long): LedgerError?

    /** Undoes [delete], after checking dues still allow it. Null means it worked. */
    suspend fun restore(entryId: Long): LedgerError?

    /** Creates or updates an account and returns its id. */
    suspend fun saveAccount(account: Account): Long

    /**
     * Records what is really in the wallet. Any difference becomes one UNCLEAR entry with payee
     * "Unexplained cash", so the balance then equals [actual]. Returns the difference (actual - expected).
     */
    suspend fun countCash(accountId: Long, actual: Money, at: Instant): Money

    /** Sets a category's monthly limit. Null removes it. */
    suspend fun setBudget(categoryId: Long, limit: Money?)

    /** Day of the month, 1 to 31. Null forgets it. */
    suspend fun setSalaryDay(day: Int?)

    /** Creates or updates a repeating entry and returns its id. */
    suspend fun saveRepeating(repeating: Repeating): Long

    /** Stops the suggestions. Entries already confirmed stay. */
    suspend fun deleteRepeating(id: Long)

    /** Saves the spending suggested for [dueOn] and moves on to the next date. */
    suspend fun confirmRepeating(id: Long, dueOn: LocalDate, accountId: Long, at: Instant): PostResult

    /** Moves on to the next date without saving anything. Null means it worked. */
    suspend fun skipRepeating(id: Long, dueOn: LocalDate): LedgerError?

    /** Creates or updates a widget button and returns its id. A new one goes last, whatever its position says. */
    suspend fun saveButton(button: QuickButton): Long
    suspend fun deleteButton(id: Long)

    /** Swaps a button with the one before it, or after it. Does nothing at the end of the row. */
    suspend fun moveButton(id: Long, earlier: Boolean)

    /** Never suggests a button of this name again. */
    suspend fun hideSuggestion(name: String)

    /** Keeps what was written about [period], so that it is written only once. */
    suspend fun saveSummary(period: String, text: String)

    /** Does not show the summary of [period] again. */
    suspend fun closeSummary(period: String)

    /**
     * Saves a statement file, all of it or nothing. [decisions] has one for each row number. A row that
     * an earlier file already brought in is left alone, whatever was decided.
     */
    suspend fun saveBatch(batch: BatchRequest, decisions: Map<Int, RowDecision>): BatchResult

    /** Decides a row that was left waiting or ignored. Null means it worked. */
    suspend fun resolveRow(itemId: Long, decision: RowDecision): LedgerError?

    /**
     * Takes a join back: the entry gets back what the statement changed, unless that was edited since,
     * and the row becomes an entry of its own. Returns the id of that new entry.
     */
    suspend fun undoJoin(entryId: Long): PostResult

    /**
     * Changes the amount, the time or both. A single part follows the amount; otherwise give [parts].
     * Both sides of a transfer change together. Null means it worked.
     */
    suspend fun correct(
        entryId: Long,
        amount: Money? = null,
        occurredAt: Instant? = null,
        parts: List<CandidateSplit>? = null,
    ): LedgerError?

    /** Creates the rule for this payee, or replaces it. Null means it worked. */
    suspend fun savePayeeRule(rule: PayeeRule): LedgerError?
    suspend fun deletePayeeRule(id: Long)

    /** Remembers that these digits mean this account. Null means it worked. */
    suspend fun saveAccountKey(accountId: Long, digits: String): LedgerError?

    /** Remembers the columns of files with this header row. */
    suspend fun saveStatementLayout(headerSignature: String, mapping: String)
}
