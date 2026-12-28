package com.moneytrail.app.ledger

import com.moneytrail.app.core.Money
import java.time.Instant
import java.time.LocalDate

// Plain Kotlin only: nothing in this package may import Android classes.
// An id of 0 means "not saved yet".

enum class AccountKind { BANK, CASH, WALLET }
enum class Direction { IN, OUT }
enum class SplitType { EXPENSE, TRANSFER, LENT, BORROWED, REPAYMENT, INCOME, UNCLEAR }
enum class Source { MANUAL, WIDGET, SMS, STATEMENT, VOICE }
enum class DueDirection { TO_RECEIVE, TO_PAY }

/** Entries before [openingAt] are history: they appear in lists but never change the balance. */
data class Account(
    val id: Long = 0,
    val name: String,
    val kind: AccountKind,
    val last4: String? = null,
    val opening: Money = Money.ZERO,
    val openingAt: Instant,
    val archivedAt: Instant? = null,
)

/** One movement of money. [accountId] is null when a friend paid, so none of my money moved. */
data class Entry(
    val id: Long = 0,
    val accountId: Long?,
    val occurredAt: Instant,
    val amount: Money,
    val direction: Direction,
    val payee: String? = null,
    val referenceNo: String? = null,
    val source: Source,
    val transferGroupId: String? = null,
    val note: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
    /** Unique. Stops a double tap or a repeated message from saving twice. */
    val idempotencyKey: String? = null,
)

data class Split(
    val id: Long = 0,
    val entryId: Long,
    val amount: Money,
    val type: SplitType,
    val categoryId: Long? = null,
    val personId: Long? = null,
    val note: String? = null,
)

data class Person(val id: Long = 0, val name: String)

/** Live only while the entry owning [originSplitId] is live. The remainder is always calculated. */
data class Due(
    val id: Long = 0,
    val personId: Long,
    val direction: DueDirection,
    val original: Money,
    val expectedOn: LocalDate? = null,
    val originSplitId: Long,
)

/** Live only while the entry owning [repaymentSplitId] is live. */
data class Settlement(
    val id: Long = 0,
    val dueId: Long,
    val repaymentSplitId: Long,
    val amount: Money,
)

data class Category(val id: Long = 0, val name: String, val icon: String, val parentId: Long? = null)

data class BalanceCheck(
    val id: Long = 0,
    val accountId: Long,
    val at: Instant,
    val reported: Money,
    val source: Source,
)
