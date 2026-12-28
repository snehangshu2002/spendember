package com.spendember.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKey
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.BalanceCheck
import com.spendember.app.ledger.BeforeJoin
import com.spendember.app.ledger.Budget
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Due
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.Every
import com.spendember.app.ledger.ImportBatch
import com.spendember.app.ledger.ImportItem
import com.spendember.app.ledger.ItemState
import com.spendember.app.ledger.MatchedBy
import com.spendember.app.ledger.PayeeRule
import com.spendember.app.ledger.Person
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.RefusedMatch
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.SavedPart
import com.spendember.app.ledger.Settlement
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.StatementLayout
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

/** Account digits that mean one account. */
@Entity(
    tableName = "account_key",
    primaryKeys = ["accountId", "digits"],
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ],
)
data class AccountKeyEntity(
    val accountId: Long,
    val digits: String,
)

@Entity(
    tableName = "import_batch",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ],
    indices = [Index(value = ["fileHash"], unique = true), Index("accountId")],
)
data class ImportBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val fileHash: String,
    val accountId: Long,
    val firstOn: String,
    val lastOn: String,
    val openingPaise: Long?,
    val closingPaise: Long?,
    val createdAt: Long,
)

@Entity(
    tableName = "import_item",
    foreignKeys = [
        ForeignKey(entity = ImportBatchEntity::class, parentColumns = ["id"], childColumns = ["batchId"]),
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"]),
    ],
    indices = [
        Index(value = ["batchId", "rowNo"], unique = true),
        // One row for each entry. Rows without one are NULL, which SQLite never counts as equal.
        Index(value = ["entryId"], unique = true),
        Index("fingerprint"),
    ],
)
data class ImportItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val batchId: Long,
    val rowNo: Int,
    val fingerprint: String,
    val onDate: String,
    val amountPaise: Long,
    val direction: Direction,
    val payee: String?,
    val referenceNo: String?,
    val state: ItemState,
    val entryId: Long?,
    val matchedBy: MatchedBy?,
    // What a joined entry held before. All null for any other row.
    val beforeAt: Long?,
    val beforeAmountPaise: Long?,
    val beforePayee: String?,
    val beforeReferenceNo: String?,
    val beforeParts: String?,
    val appliedAt: Long?,
    val appliedParts: String?,
    val beforeOtherAt: Long?,
)

@Entity(
    tableName = "payee_rule",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
        ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["personId"]),
    ],
    indices = [Index(value = ["payee"], unique = true), Index("categoryId"), Index("personId")],
)
data class PayeeRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val payee: String,
    val type: SplitType,
    val categoryId: Long?,
    val personId: Long?,
)

@Entity(tableName = "statement_layout")
data class StatementLayoutEntity(
    @PrimaryKey val headerSignature: String,
    val mapping: String,
)

/** Pairs the user took apart, which the app must not join again. */
@Entity(
    tableName = "refused_match",
    primaryKeys = ["entryId", "fingerprint"],
    foreignKeys = [
        ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"]),
    ],
)
data class RefusedMatchEntity(
    val entryId: Long,
    val fingerprint: String,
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

fun AccountKeyEntity.toModel() = AccountKey(accountId, digits)

fun AccountKey.toEntity() = AccountKeyEntity(accountId, digits)

fun ImportBatchEntity.toModel() = ImportBatch(
    id, fileHash, accountId, LocalDate.parse(firstOn), LocalDate.parse(lastOn),
    openingPaise?.let { Money(it) }, closingPaise?.let { Money(it) }, instant(createdAt),
)

fun ImportBatch.toEntity() = ImportBatchEntity(
    id, fileHash, accountId, firstOn.toString(), lastOn.toString(), opening?.paise, closing?.paise,
    createdAt.toEpochMilli(),
)

fun ImportItemEntity.toModel() = ImportItem(
    id = id,
    batchId = batchId,
    rowNo = rowNo,
    fingerprint = fingerprint,
    date = LocalDate.parse(onDate),
    amount = Money(amountPaise),
    direction = direction,
    payee = payee,
    referenceNo = referenceNo,
    state = state,
    entryId = entryId,
    matchedBy = matchedBy,
    before = beforeAt?.let {
        BeforeJoin(
            occurredAt = instant(it),
            amount = Money(checkNotNull(beforeAmountPaise)),
            payee = beforePayee,
            referenceNo = beforeReferenceNo,
            appliedAt = instant(checkNotNull(appliedAt)),
            parts = readParts(beforeParts),
            appliedParts = readParts(appliedParts),
            otherAt = beforeOtherAt?.let(::instant),
        )
    },
)

fun ImportItem.toEntity() = ImportItemEntity(
    id = id,
    batchId = batchId,
    rowNo = rowNo,
    fingerprint = fingerprint,
    onDate = date.toString(),
    amountPaise = amount.paise,
    direction = direction,
    payee = payee,
    referenceNo = referenceNo,
    state = state,
    entryId = entryId,
    matchedBy = matchedBy,
    beforeAt = before?.occurredAt?.toEpochMilli(),
    beforeAmountPaise = before?.amount?.paise,
    beforePayee = before?.payee,
    beforeReferenceNo = before?.referenceNo,
    beforeParts = before?.parts?.let(::writeParts),
    appliedAt = before?.appliedAt?.toEpochMilli(),
    appliedParts = before?.appliedParts?.let(::writeParts),
    beforeOtherAt = before?.otherAt?.toEpochMilli(),
)

// One part on each line, with tabs between the fields. The note is last and escaped, as it may hold either.
private fun writeParts(parts: List<SavedPart>): String = parts.joinToString("\n") { part ->
    listOf(
        part.amount.paise,
        part.type.name,
        part.categoryId ?: "",
        part.personId ?: "",
        part.expectedOn ?: "",
        // The "=" tells an empty note from none.
        part.note?.let { "=" + it.replace("\\", "\\\\").replace("\n", "\\n") } ?: "",
    ).joinToString("\t")
}

private val ESCAPED = Regex("""\\(.)""")

private fun readParts(text: String?): List<SavedPart> =
    text.orEmpty().split('\n').filter { it.isNotEmpty() }.map { line ->
        val field = line.split('\t', limit = 6)
        SavedPart(
            amount = Money(field[0].toLong()),
            type = SplitType.valueOf(field[1]),
            categoryId = field[2].toLongOrNull(),
            personId = field[3].toLongOrNull(),
            expectedOn = field[4].ifEmpty { null }?.let { LocalDate.parse(it) },
            note = field[5].ifEmpty { null }?.drop(1)
                ?.replace(ESCAPED) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] },
        )
    }

fun PayeeRuleEntity.toModel() = PayeeRule(id, payee, type, categoryId, personId)

fun PayeeRule.toEntity() = PayeeRuleEntity(id, payee, type, categoryId, personId)

fun StatementLayoutEntity.toModel() = StatementLayout(headerSignature, mapping)

fun StatementLayout.toEntity() = StatementLayoutEntity(headerSignature, mapping)

fun RefusedMatchEntity.toModel() = RefusedMatch(entryId, fingerprint)

fun RefusedMatch.toEntity() = RefusedMatchEntity(entryId, fingerprint)
