package com.spendember.app.ledger

import com.spendember.app.core.Money
import java.time.Instant
import java.time.LocalDate

// What importing statements keeps. Plain Kotlin only, like the rest of this package.

/** One line of a statement, as read from the file. A statement gives a day, not a time. */
data class StatementRow(
    /** Its place in the file, unique within it. */
    val rowNo: Int,
    val date: LocalDate,
    val amount: Money,
    val direction: Direction,
    val payee: String? = null,
    val referenceNo: String? = null,
    /** The running balance after this line, when the file has one. */
    val balance: Money? = null,
)

/** Account digits, such as those of a debit card, that mean this account. */
data class AccountKey(val accountId: Long, val digits: String)

/** One imported file. */
data class ImportBatch(
    val id: Long = 0,
    val fileHash: String,
    val accountId: Long,
    val firstOn: LocalDate,
    val lastOn: LocalDate,
    val opening: Money? = null,
    val closing: Money? = null,
    val createdAt: Instant,
)

enum class ItemState { SAVED, JOINED, WAITING, IGNORED }

/** How a row was joined to an entry. [USER] means the app did not find the pair by itself. */
enum class MatchedBy { REFERENCE, AMOUNT, USER }

/** One part of an entry as it was, so that a correction can be taken back. */
data class SavedPart(
    val amount: Money,
    val type: SplitType,
    val categoryId: Long? = null,
    val personId: Long? = null,
    val note: String? = null,
    val expectedOn: LocalDate? = null,
)

/** What a joined entry held before the statement changed it, for undo. */
data class BeforeJoin(
    val occurredAt: Instant,
    val amount: Money,
    val payee: String?,
    val referenceNo: String?,
    /** The time the join wrote, to tell it from a later edit. */
    val appliedAt: Instant,
    /** The parts before and after a corrected amount. Empty when the amount did not change. */
    val parts: List<SavedPart> = emptyList(),
    val appliedParts: List<SavedPart> = emptyList(),
    /** The time of the other side, when a transfer was corrected. */
    val otherAt: Instant? = null,
)

/** One row of an imported file and what became of it. */
data class ImportItem(
    val id: Long = 0,
    val batchId: Long,
    val rowNo: Int,
    val fingerprint: String,
    val date: LocalDate,
    val amount: Money,
    val direction: Direction,
    val payee: String? = null,
    val referenceNo: String? = null,
    val state: ItemState,
    /** An entry has at most one row. A deleted entry keeps it, so the row is not added again. */
    val entryId: Long? = null,
    val matchedBy: MatchedBy? = null,
    val before: BeforeJoin? = null,
)

/** "Payments to [payee] are this." [payee] is stored as [normalisePayee] gives it. */
data class PayeeRule(
    val id: Long = 0,
    val payee: String,
    val type: SplitType,
    val categoryId: Long? = null,
    val personId: Long? = null,
)

/** Which column is which, for files with this header row. The reader decides what the text means. */
data class StatementLayout(val headerSignature: String, val mapping: String)

/** The user took this join back, so the row and the entry are never paired by the app again. */
data class RefusedMatch(val entryId: Long, val fingerprint: String)
