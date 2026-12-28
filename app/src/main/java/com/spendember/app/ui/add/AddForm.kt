package com.spendember.app.ui.add

import com.spendember.app.core.Money
import com.spendember.app.core.total
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.AccountRef
import com.spendember.app.ledger.CandidateEntry
import com.spendember.app.ledger.CandidateSplit
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.LedgerError
import com.spendember.app.ledger.lastUsedAccount
import com.spendember.app.ledger.PersonRef
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.TransferRequest
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.asInput
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class SplitMode(val label: String) {
    NONE("Don't split"),
    EQUAL("Split equally"),
    PARTS("Split into parts"),
}

/** One manual part: my own share, or what a person owes me. */
data class Part(
    val id: Int,
    val mine: Boolean,
    val name: String = "",
    val amount: String = "",
    val categoryId: Long? = null,
    val note: String? = null,
    val expectedOn: String? = null,
) : Serializable

/** Everything typed into the form. Saved with the screen, so rotation loses nothing. */
data class AddForm(
    /** One per opened form, so saving twice cannot add two entries. */
    val idempotencyKey: String,
    val occurredAt: Long,
    val entryId: Long = 0,
    /** Null only while an unclear entry is left unclear. */
    val kind: EntryKind? = EntryKind.SPENT,
    val amount: String = "",
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val paidByOther: Boolean = false,
    val theyPaidMe: Boolean = true,
    val categoryId: Long? = null,
    val personName: String = "",
    val note: String = "",
    val splitMode: SplitMode = SplitMode.NONE,
    val shareNames: List<String> = emptyList(),
    val shareDraft: String = "",
    val parts: List<Part> = emptyList(),
    // Carried over from the entry being edited.
    val direction: Direction = Direction.OUT,
    val startedUnclear: Boolean = false,
    val payee: String? = null,
    val referenceNo: String? = null,
    val source: Source = Source.MANUAL,
    val originalKey: String? = null,
    val splitNote: String? = null,
    val expectedOn: String? = null,
    /** What the money was that is left over after a repayment. Null while not chosen. */
    val restKind: EntryKind? = null,
    /** Why this entry cannot be edited here. */
    val blocked: String? = null,
) : Serializable

/** What can be left over when more was paid back than was due. */
fun restKinds(theyPaidMe: Boolean): List<EntryKind> =
    if (theyPaidMe) listOf(EntryKind.BORROWED, EntryKind.RECEIVED) else listOf(EntryKind.LENT, EntryKind.SPENT)

/** How much of a repayment is more than what was due. Zero when it fits, or for any other entry. */
fun restOf(form: AddForm, view: LedgerView): Money {
    if (form.kind != EntryKind.PAID_BACK) return Money.ZERO
    val amount = Money.parse(form.amount) ?: return Money.ZERO
    val person = view.personNamed(form.personName) ?: return Money.ZERO
    val direction = if (form.theyPaidMe) DueDirection.TO_RECEIVE else DueDirection.TO_PAY
    val due = view.dueAmount(person.id, direction, form.entryId)
    return if (due.isPositive && amount > due) amount - due else Money.ZERO
}

fun initialForm(view: LedgerView, entryId: Long, personId: Long, way: String): AddForm {
    val accounts = view.accounts.map { it.account }
    val first = (lastUsedAccount(view.data) ?: accounts.firstOrNull { it.kind == AccountKind.CASH } ?: accounts.firstOrNull())?.id
    val blank = AddForm(
        idempotencyKey = UUID.randomUUID().toString(),
        occurredAt = Instant.now().toEpochMilli(),
        accountId = first,
        toAccountId = accounts.firstOrNull { it.id != first }?.id,
    )
    if (entryId != 0L) return editForm(view, entryId, blank)
    val person = view.person(personId) ?: return blank
    val due = view.dueAmount(personId, if (way == "out") DueDirection.TO_PAY else DueDirection.TO_RECEIVE)
    return blank.copy(
        kind = EntryKind.PAID_BACK,
        theyPaidMe = way != "out",
        personName = person.person.name,
        amount = if (due.isPositive) due.asInput() else "",
    )
}

private fun editForm(view: LedgerView, entryId: Long, blank: AddForm): AddForm {
    val item = view.entry(entryId)
        ?: return blank.copy(entryId = entryId, blocked = LedgerError.ENTRY_NOT_FOUND.message)
    val entry = item.entry
    val base = blank.copy(
        entryId = entry.id,
        amount = entry.amount.asInput(),
        accountId = entry.accountId ?: blank.accountId,
        occurredAt = entry.occurredAt.toEpochMilli(),
        note = entry.note.orEmpty(),
        direction = entry.direction,
        payee = entry.payee,
        referenceNo = entry.referenceNo,
        source = entry.source,
        originalKey = entry.idempotencyKey,
    )
    if (entry.transferGroupId != null) return base.copy(blocked = LedgerError.TRANSFER_NOT_EDITABLE.message)

    fun nameOf(split: Split): String {
        val id = split.personId ?: view.data.settlements
            .firstOrNull { it.repaymentSplitId == split.id }
            ?.let { settlement -> view.data.dues.firstOrNull { it.id == settlement.dueId }?.personId }
        return id?.let { view.person(it)?.person?.name }.orEmpty()
    }
    fun expectedOn(split: Split): String? =
        view.balances.dues.firstOrNull { it.due.originSplitId == split.id }?.due?.expectedOn?.toString()

    // Same order as the writer compares them, so an unchanged split keeps its repayments.
    val splits = item.splits.sortedBy { it.id }
    val out = entry.direction == Direction.OUT
    val unsupported = base.copy(blocked = "These parts cannot be edited here. Delete the entry and add it again.")

    val rest = splits.getOrNull(1)
    if (splits.size == 2 && rest != null && splits[0].type == SplitType.REPAYMENT && entry.accountId != null) {
        val kind = restKinds(theyPaidMe = !out).firstOrNull { REST_TYPES[it] == rest.type } ?: return unsupported
        return base.copy(
            kind = EntryKind.PAID_BACK,
            theyPaidMe = !out,
            personName = nameOf(splits[0]),
            restKind = kind,
            expectedOn = expectedOn(rest),
        )
    }
    if (splits.size > 1) {
        val shared = out && entry.accountId != null &&
            splits.all { it.type == SplitType.EXPENSE || it.type == SplitType.LENT }
        if (!shared) return unsupported
        return base.copy(
            kind = EntryKind.SPENT,
            splitMode = SplitMode.PARTS,
            parts = splits.mapIndexed { index, split ->
                Part(
                    id = index,
                    mine = split.type == SplitType.EXPENSE,
                    name = nameOf(split),
                    amount = split.amount.asInput(),
                    categoryId = split.categoryId,
                    note = split.note,
                    expectedOn = expectedOn(split),
                )
            },
        )
    }

    val split = splits.firstOrNull() ?: return base.copy(kind = null, startedUnclear = true)
    val one = base.copy(
        personName = nameOf(split),
        categoryId = split.categoryId,
        splitNote = split.note,
        expectedOn = expectedOn(split),
    )
    return when (split.type) {
        SplitType.EXPENSE -> if (out) one.copy(kind = EntryKind.SPENT) else unsupported
        SplitType.LENT -> if (out) one.copy(kind = EntryKind.LENT) else unsupported
        SplitType.BORROWED -> when {
            out && entry.accountId == null -> one.copy(kind = EntryKind.SPENT, paidByOther = true)
            !out && entry.accountId != null -> one.copy(kind = EntryKind.BORROWED)
            else -> unsupported
        }
        SplitType.INCOME -> if (!out) one.copy(kind = EntryKind.RECEIVED) else unsupported
        SplitType.REPAYMENT -> one.copy(kind = EntryKind.PAID_BACK, theyPaidMe = !out)
        SplitType.UNCLEAR -> one.copy(kind = null, startedUnclear = true)
        SplitType.TRANSFER -> unsupported
    }
}

private val REST_TYPES = mapOf(
    EntryKind.BORROWED to SplitType.BORROWED,
    EntryKind.RECEIVED to SplitType.INCOME,
    EntryKind.LENT to SplitType.LENT,
    EntryKind.SPENT to SplitType.EXPENSE,
)

sealed interface FormRequest {
    data class Invalid(val message: String) : FormRequest
    data class Post(val candidate: CandidateEntry) : FormRequest
    data class Move(val transfer: TransferRequest) : FormRequest
}

private class FormProblem(message: String) : Exception(message)

private fun fail(message: String): Nothing = throw FormProblem(message)

/** Turns what was typed into what the ledger writer accepts, or says what is missing. */
fun buildRequest(form: AddForm, view: LedgerView): FormRequest = try {
    request(form, view)
} catch (e: FormProblem) {
    FormRequest.Invalid(e.message.orEmpty())
}

private fun request(form: AddForm, view: LedgerView): FormRequest {
    val amount = Money.parse(form.amount) ?: fail(
        if (form.amount.isBlank()) LedgerError.AMOUNT_NOT_POSITIVE.message
        else "Enter the amount in numbers, for example 250 or 99.50",
    )
    if (!amount.isPositive) fail(LedgerError.AMOUNT_NOT_POSITIVE.message)
    val at = Instant.ofEpochMilli(form.occurredAt)
    val note = form.note.trim().ifEmpty { null }

    if (form.kind == EntryKind.TRANSFER) {
        val from = form.accountId ?: fail(LedgerError.ACCOUNT_NOT_FOUND.message)
        val to = form.toAccountId ?: fail(LedgerError.ACCOUNT_NOT_FOUND.message)
        if (from == to) fail(LedgerError.SAME_ACCOUNT.message)
        return FormRequest.Move(
            TransferRequest(from, to, amount, at, form.source, note, form.idempotencyKey, userConfirmed = true),
        )
    }

    fun ref(name: String): PersonRef {
        val clean = name.trim()
        if (clean.isEmpty()) fail(LedgerError.PERSON_REQUIRED.message)
        return view.personNamed(clean)?.let { PersonRef.Existing(it.id) } ?: PersonRef.New(clean)
    }
    fun optionalRef(name: String): PersonRef? = if (name.isBlank()) null else ref(name)
    fun date(text: String?): LocalDate? = text?.let { LocalDate.parse(it) }

    val paidByOther = form.kind == EntryKind.SPENT && form.paidByOther
    val account = if (paidByOther) {
        AccountRef.PaidByPerson
    } else {
        AccountRef.ById(form.accountId ?: fail(LedgerError.ACCOUNT_NOT_FOUND.message))
    }

    var direction = Direction.OUT
    val splits: List<CandidateSplit> = when (form.kind) {
        null -> {
            if (!form.startedUnclear) fail("Choose what kind of entry this is")
            direction = form.direction
            emptyList()
        }
        EntryKind.SPENT -> when {
            paidByOther -> listOf(
                CandidateSplit(
                    amount, SplitType.BORROWED, form.categoryId, ref(form.personName),
                    form.splitNote, date(form.expectedOn),
                ),
            )
            form.splitMode == SplitMode.EQUAL -> equalSplits(form, amount, ::ref)
            form.splitMode == SplitMode.PARTS -> {
                val parts = form.parts.mapNotNull { part ->
                    // My own share may be left empty when I only paid for others.
                    if (part.mine && part.amount.isBlank()) return@mapNotNull null
                    val share = Money.parse(part.amount) ?: fail("Enter an amount for each part")
                    if (!share.isPositive) {
                        if (part.mine) return@mapNotNull null
                        fail("Enter an amount for each part")
                    }
                    CandidateSplit(
                        amount = share,
                        type = if (part.mine) SplitType.EXPENSE else SplitType.LENT,
                        categoryId = if (part.mine) part.categoryId else null,
                        person = if (part.mine) optionalRef(part.name) else ref(part.name),
                        note = part.note,
                        expectedOn = date(part.expectedOn),
                    )
                }
                if (parts.map { it.amount }.total() != amount) fail(LedgerError.SPLITS_DO_NOT_ADD_UP.message)
                parts
            }
            else -> listOf(
                CandidateSplit(amount, SplitType.EXPENSE, form.categoryId, optionalRef(form.personName), form.splitNote),
            )
        }
        EntryKind.RECEIVED -> {
            direction = Direction.IN
            listOf(CandidateSplit(amount, SplitType.INCOME, form.categoryId, optionalRef(form.personName), form.splitNote))
        }
        EntryKind.LENT -> listOf(
            CandidateSplit(
                amount, SplitType.LENT, person = ref(form.personName),
                note = form.splitNote, expectedOn = date(form.expectedOn),
            ),
        )
        EntryKind.BORROWED -> {
            direction = Direction.IN
            listOf(
                CandidateSplit(
                    amount, SplitType.BORROWED, person = ref(form.personName),
                    note = form.splitNote, expectedOn = date(form.expectedOn),
                ),
            )
        }
        EntryKind.PAID_BACK -> {
            direction = if (form.theyPaidMe) Direction.IN else Direction.OUT
            val person = view.personNamed(form.personName) ?: fail(LedgerError.PERSON_REQUIRED.message)
            val ref = PersonRef.Existing(person.id)
            val rest = restOf(form, view)
            val paid = CandidateSplit(amount - rest, SplitType.REPAYMENT, person = ref, note = form.splitNote)
            if (!rest.isPositive) {
                listOf(paid)
            } else {
                val kind = form.restKind?.takeIf { it in restKinds(form.theyPaidMe) }
                    ?: fail("Choose what the other ${rest.format()} was")
                val type = REST_TYPES.getValue(kind)
                val dated = type == SplitType.LENT || type == SplitType.BORROWED
                listOf(
                    paid,
                    CandidateSplit(rest, type, person = ref, expectedOn = if (dated) date(form.expectedOn) else null),
                )
            }
        }
        EntryKind.TRANSFER, EntryKind.UNCLEAR -> fail("Choose what kind of entry this is")
    }

    return FormRequest.Post(
        CandidateEntry(
            account = account,
            occurredAt = at,
            amount = amount,
            direction = direction,
            source = form.source,
            payee = form.payee?.trim()?.ifEmpty { null },
            referenceNo = form.referenceNo,
            splits = splits,
            note = note,
            idempotencyKey = if (form.entryId == 0L) form.idempotencyKey else form.originalKey,
            userConfirmed = true,
        ),
    )
}

private fun equalSplits(form: AddForm, amount: Money, ref: (String) -> PersonRef): List<CandidateSplit> {
    val draft = form.shareDraft.trim()
    if (draft.isNotEmpty()) fail("Tap Add person to include $draft, or clear the name")
    if (form.shareNames.isEmpty()) fail("Choose who to split with")
    val shares = amount.splitEvenly(form.shareNames.size + 1)
    if (shares.any { !it.isPositive }) fail("This amount is too small to split that many ways")
    val mine = CandidateSplit(shares.first(), SplitType.EXPENSE, form.categoryId, note = form.splitNote)
    return listOf(mine) + form.shareNames.mapIndexed { index, name ->
        CandidateSplit(
            shares[index + 1], SplitType.LENT, person = ref(name),
            expectedOn = form.expectedOn?.let { LocalDate.parse(it) },
        )
    }
}
