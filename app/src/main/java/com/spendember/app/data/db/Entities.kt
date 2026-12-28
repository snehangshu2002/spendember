package com.spendember.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.BalanceCheck
import com.spendember.app.ledger.Budget
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Due
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.Every
import com.spendember.app.ledger.Person
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.Settlement
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import java.time.Instant
import java.time.LocalDate

// Money is whole paise, instants are epoch milliseconds, dates are ISO text, enums are their names.
// Foreign keys use the default NO ACTION, so a row that is still referenced cannot be deleted.

@Entity(tableName = "account")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val kind: AccountKind,
    val last4: String?,
    val openingPaise: Long,
    val openingAt: Long,
    val archivedAt: Long?,
)

@Entity(
    tableName = "entry",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ],
    indices = [
        Index("accountId"),
        Index("occurredAt"),
        Index("transferGroupId"),
        Index(value = ["idempotencyKey"], unique = true),
    ],
)
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val accountId: Long?,
    val occurredAt: Long,
    val amountPaise: Long,
    val direction: Direction,
    val payee: String?,
    val referenceNo: String?,
    val source: Source,
    val transferGroupId: String?,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val idempotencyKey: String?,
)

@Entity(
    tableName = "split",
    foreignKeys = [
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"]),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
        ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["personId"]),
    ],
    indices = [Index("entryId"), Index("categoryId"), Index("personId")],
)
data class SplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val entryId: Long,
    val amountPaise: Long,
    val type: SplitType,
    val categoryId: Long?,
    val personId: Long?,
    val note: String?,
)

@Entity(tableName = "person")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
)

@Entity(
    tableName = "due",
    foreignKeys = [
        ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["personId"]),
        ForeignKey(entity = SplitEntity::class, parentColumns = ["id"], childColumns = ["originSplitId"]),
    ],
    indices = [Index("personId"), Index("originSplitId")],
)
data class DueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val personId: Long,
    val direction: DueDirection,
    val originalPaise: Long,
    val expectedOn: String?,
    val originSplitId: Long,
)

@Entity(
    tableName = "settlement",
    foreignKeys = [
        ForeignKey(entity = DueEntity::class, parentColumns = ["id"], childColumns = ["dueId"]),
        ForeignKey(entity = SplitEntity::class, parentColumns = ["id"], childColumns = ["repaymentSplitId"]),
    ],
    indices = [Index("dueId"), Index("repaymentSplitId")],
)
data class SettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val dueId: Long,
    val repaymentSplitId: Long,
    val amountPaise: Long,
)

@Entity(
    tableName = "category",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["parentId"]),
    ],
    indices = [Index("parentId")],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val icon: String,
    val parentId: Long?,
)

@Entity(
    tableName = "balance_check",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ],
    indices = [Index("accountId")],
)
data class BalanceCheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val accountId: Long,
    val checkedAt: Long,
    val reportedPaise: Long,
    val source: Source,
)

@Entity(
    tableName = "budget",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
    ],
)
data class BudgetEntity(
    @PrimaryKey val categoryId: Long,
    val limitPaise: Long,
)

@Entity(
    tableName = "repeating",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ],
    indices = [Index("categoryId"), Index("accountId")],
)
data class RepeatingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val amountPaise: Long,
    val categoryId: Long?,
    val accountId: Long?,
    val every: Every,
    val startOn: String,
    val nextOn: String,
)

/** The user's own buttons on the Quick add widget. */
@Entity(
    tableName = "quick_button",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ],
    indices = [Index("categoryId"), Index("accountId")],
)
data class QuickButtonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val pricePaise: Long?,
    val categoryId: Long?,
    val accountId: Long?,
    val position: Int,
)

/** Choices that belong to the ledger, such as the salary day. */
@Entity(tableName = "setting")
data class SettingEntity(
    @PrimaryKey val name: String,
    val value: String,
)

private fun instant(millis: Long): Instant = Instant.ofEpochMilli(millis)

fun AccountEntity.toModel() = Account(
    id, name, kind, last4, Money(openingPaise), instant(openingAt), archivedAt?.let(::instant),
)

fun Account.toEntity() = AccountEntity(
    id, name, kind, last4, opening.paise, openingAt.toEpochMilli(), archivedAt?.toEpochMilli(),
)

fun EntryEntity.toModel() = Entry(
    id = id,
    accountId = accountId,
    occurredAt = instant(occurredAt),
    amount = Money(amountPaise),
    direction = direction,
    payee = payee,
    referenceNo = referenceNo,
    source = source,
    transferGroupId = transferGroupId,
    note = note,
    createdAt = instant(createdAt),
    updatedAt = instant(updatedAt),
    deletedAt = deletedAt?.let(::instant),
    idempotencyKey = idempotencyKey,
)

fun Entry.toEntity() = EntryEntity(
    id = id,
    accountId = accountId,
    occurredAt = occurredAt.toEpochMilli(),
    amountPaise = amount.paise,
    direction = direction,
    payee = payee,
    referenceNo = referenceNo,
    source = source,
    transferGroupId = transferGroupId,
    note = note,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    deletedAt = deletedAt?.toEpochMilli(),
    idempotencyKey = idempotencyKey,
)

fun SplitEntity.toModel() = Split(id, entryId, Money(amountPaise), type, categoryId, personId, note)

fun Split.toEntity() = SplitEntity(id, entryId, amount.paise, type, categoryId, personId, note)

fun PersonEntity.toModel() = Person(id, name)

fun Person.toEntity() = PersonEntity(id, name)

fun DueEntity.toModel() = Due(
    id, personId, direction, Money(originalPaise), expectedOn?.let { LocalDate.parse(it) }, originSplitId,
)

fun Due.toEntity() = DueEntity(
    id, personId, direction, original.paise, expectedOn?.toString(), originSplitId,
)

fun SettlementEntity.toModel() = Settlement(id, dueId, repaymentSplitId, Money(amountPaise))

fun Settlement.toEntity() = SettlementEntity(id, dueId, repaymentSplitId, amount.paise)

fun CategoryEntity.toModel() = Category(id, name, icon, parentId)

fun BudgetEntity.toModel() = Budget(categoryId, Money(limitPaise))

fun RepeatingEntity.toModel() = Repeating(
    id, name, Money(amountPaise), categoryId, accountId, every, LocalDate.parse(startOn), LocalDate.parse(nextOn),
)

fun Repeating.toEntity() = RepeatingEntity(
    id, name, amount.paise, categoryId, accountId, every, startOn.toString(), nextOn.toString(),
)

fun QuickButtonEntity.toModel() = QuickButton(id, name, pricePaise?.let { Money(it) }, categoryId, accountId, position)

fun QuickButton.toEntity() = QuickButtonEntity(id, name, price?.paise, categoryId, accountId, position)

fun BalanceCheck.toEntity() = BalanceCheckEntity(id, accountId, at.toEpochMilli(), reported.paise, source)
