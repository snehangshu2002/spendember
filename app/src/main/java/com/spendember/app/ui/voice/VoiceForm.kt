package com.spendember.app.ui.voice

import com.spendember.app.core.Money
import com.spendember.app.core.total
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.lastUsedAccount
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.add.AddForm
import com.spendember.app.ui.add.Part
import com.spendember.app.ui.add.SplitMode
import com.spendember.app.ui.add.restOf
import com.spendember.app.ui.asInput
import com.spendember.app.ui.formatDate
import com.spendember.app.voice.Spoken
import com.spendember.app.voice.SpokenKind
import java.time.Instant
import java.time.LocalDate

// From what was said to the same form that typing fills in. What was not said stays empty.

/** What the card still has to ask. */
enum class Question { AMOUNT, KIND, PERSON, ACCOUNT, TO_ACCOUNT, REST }

/** [now] is when it was said; a sentence about another day keeps the same time of day. */
fun voiceForm(spoken: Spoken, view: LedgerView, key: String, now: Instant): AddForm {
    val at = now.atZone(view.zone)
    val base = AddForm(
        idempotencyKey = key,
        occurredAt = spoken.on.atTime(at.toLocalTime()).atZone(view.zone).toInstant().toEpochMilli(),
        kind = null,
        amount = spoken.amount?.asInput().orEmpty(),
        accountId = spoken.accountId,
        toAccountId = spoken.toAccountId,
        categoryId = spoken.categoryId,
        personName = spoken.person?.name.orEmpty(),
        note = spoken.words,
        source = Source.VOICE,
        payee = spoken.name,
        expectedOn = spoken.expectedOn?.toString(),
    )
    if (spoken.shares.isNotEmpty()) {
        val total = spoken.amount ?: Money.ZERO
        val mine = total - spoken.shares.map { it.amount }.total()
        val parts = spoken.shares.mapIndexed { index, share ->
            Part(index + 1, mine = false, name = share.person.name, amount = share.amount.asInput(), expectedOn = base.expectedOn)
        }
        return base.copy(
            kind = EntryKind.SPENT,
            personName = "",
            splitMode = SplitMode.PARTS,
            parts = listOf(Part(0, mine = true, amount = mine.asInput(), categoryId = spoken.categoryId)) + parts,
        )
    }
    if (spoken.splitWith.isNotEmpty()) {
        return base.copy(
            kind = EntryKind.SPENT,
            personName = "",
            splitMode = SplitMode.EQUAL,
            shareNames = spoken.splitWith.map { it.name },
        )
    }

    fun isDue(direction: DueDirection): Boolean {
        val person = view.personNamed(base.personName) ?: return false
        return view.dueAmount(person.id, direction).isPositive
    }
    val theyRepay = base.copy(kind = EntryKind.PAID_BACK, theyPaidMe = true)
    val iRepay = base.copy(kind = EntryKind.PAID_BACK, theyPaidMe = false)
    return when (spoken.kind) {
        null -> base
        SpokenKind.SPENT -> base.copy(kind = EntryKind.SPENT)
        SpokenKind.PAID_FOR_ME -> base.copy(kind = EntryKind.SPENT, paidByOther = true)
        SpokenKind.RECEIVED -> base.copy(kind = EntryKind.RECEIVED)
        SpokenKind.LENT -> base.copy(kind = EntryKind.LENT)
        SpokenKind.BORROWED -> base.copy(kind = EntryKind.BORROWED)
        SpokenKind.TRANSFER -> base.copy(kind = EntryKind.TRANSFER)
        // Money between two people clears what is due first. Without a due, the card asks what
        // money that came in was; money given is a loan, as "Rahul ke dilam" usually means.
        SpokenKind.GOT, SpokenKind.THEY_PAID_BACK -> if (isDue(DueDirection.TO_RECEIVE)) theyRepay else base
        SpokenKind.GIVEN -> if (isDue(DueDirection.TO_PAY)) iRepay else base.copy(kind = EntryKind.LENT)
        SpokenKind.I_PAID_BACK -> if (isDue(DueDirection.TO_PAY)) iRepay else base
    }
}

/** Kinds of sentence that only the dues can tell apart, so even the card's title gives a due away. */
private val READ_BY_DUES = setOf(SpokenKind.GOT, SpokenKind.GIVEN, SpokenKind.THEY_PAID_BACK, SpokenKind.I_PAID_BACK)

/**
 * True when the card would show, or was worked out from, what is owed. A locked app then asks for the
 * unlock before showing it. Other cards show only what was just said.
 */
fun cardNeedsUnlock(spoken: Spoken?, form: AddForm): Boolean =
    form.kind == EntryKind.PAID_BACK || spoken?.person != null && spoken.kind in READ_BY_DUES

/**
 * Starts with the account used last when the sentence named none, so that usually nothing has to be chosen. The card
 * still shows the accounts. A move between two accounts is never guessed.
 */
fun AddForm.withLastAccount(view: LedgerView): AddForm =
    if (accountId != null || paidByOther || kind == EntryKind.TRANSFER) this
    else copy(accountId = lastUsedAccount(view.data)?.id)

fun questionsFor(form: AddForm, view: LedgerView): Set<Question> = buildSet {
    if (Money.parse(form.amount)?.isPositive != true) add(Question.AMOUNT)
    val kind = form.kind
    if (kind == null) add(Question.KIND)
    val paidByOther = kind == EntryKind.SPENT && form.paidByOther
    val needsPerson = paidByOther || kind == EntryKind.LENT || kind == EntryKind.BORROWED || kind == EntryKind.PAID_BACK
    if (needsPerson && form.personName.isBlank()) add(Question.PERSON)
    if (!paidByOther && form.accountId == null) add(Question.ACCOUNT)
    if (kind == EntryKind.TRANSFER && form.toAccountId == null) add(Question.TO_ACCOUNT)
    if (restOf(form, view).isPositive && form.restKind == null) add(Question.REST)
}

/** People named in the form who are not saved yet. Saving adds them. */
fun newPeople(form: AddForm, view: LedgerView): List<String> {
    val named = when {
        form.kind == EntryKind.SPENT && !form.paidByOther && form.splitMode == SplitMode.EQUAL -> form.shareNames
        form.kind == EntryKind.SPENT && !form.paidByOther && form.splitMode == SplitMode.PARTS ->
            form.parts.filter { !it.mine }.map { it.name }
        form.kind == EntryKind.TRANSFER || form.kind == null -> emptyList()
        else -> listOf(form.personName)
    }
    return named.map { it.trim() }.filter { it.isNotEmpty() && view.personNamed(it) == null }.distinct()
}

/** What the card says will be saved: a title, then label and value pairs. */
data class VoiceSummary(val title: String, val lines: List<Pair<String, String>>)

fun summaryOf(form: AddForm, view: LedgerView): VoiceSummary {
    val person = form.personName.trim()
    val withPerson = { word: String -> if (person.isEmpty()) "" else " $word $person" }
    fun account(id: Long?) = view.data.accounts.firstOrNull { it.id == id }?.name
    val category = view.categories.firstOrNull { it.id == form.categoryId }?.name
    val split = form.kind == EntryKind.SPENT && !form.paidByOther && form.splitMode != SplitMode.NONE
    val title = when (form.kind) {
        null -> if (person.isEmpty()) "What was this?" else "With $person"
        EntryKind.SPENT -> when {
            form.paidByOther -> if (person.isEmpty()) "Someone paid for you" else "$person paid for you"
            split -> "Shared bill"
            category != null -> "Spent on $category"
            else -> "Spent"
        }
        EntryKind.RECEIVED -> "Received" + withPerson("from")
        EntryKind.LENT -> "Lent" + withPerson("to")
        EntryKind.BORROWED -> "Borrowed" + withPerson("from")
        EntryKind.PAID_BACK -> when {
            person.isEmpty() -> "Paid back"
            form.theyPaidMe -> "$person paid you back"
            else -> "You paid $person back"
        }
        EntryKind.TRANSFER -> "Moved between your accounts"
        EntryKind.UNCLEAR -> "Unclear"
    }
    val lines = buildList {
        if (form.kind == EntryKind.SPENT) form.payee?.takeIf { it.isNotBlank() }?.let { add("Name" to it) }
        if (split && category != null) add("For" to category)
        if (split && form.splitMode == SplitMode.PARTS) {
            form.parts.forEach { part ->
                val amount = Money.parse(part.amount)?.format() ?: "?"
                add((if (part.mine) "Your share" else "${part.name} owes you") to amount)
            }
        }
        if (split && form.splitMode == SplitMode.EQUAL) {
            Money.parse(form.amount)?.takeIf { it.isPositive }?.splitEvenly(form.shareNames.size + 1)?.let { shares ->
                add("Your share" to shares.first().format())
                form.shareNames.forEachIndexed { index, name -> add("$name owes you" to shares[index + 1].format()) }
            }
        }
        val rest = restOf(form, view)
        if (rest.isPositive) {
            add("Clears what was due" to (Money.parse(form.amount)!! - rest).format())
            add((form.restKind?.label ?: "Left over") to rest.format())
        }
        if (!(form.kind == EntryKind.SPENT && form.paidByOther)) {
            val from = account(form.accountId)
            if (from != null) add((if (form.kind == EntryKind.TRANSFER) "From" else "Account") to from)
        }
        if (form.kind == EntryKind.TRANSFER) account(form.toAccountId)?.let { add("To" to it) }
        val on = Instant.ofEpochMilli(form.occurredAt).atZone(view.zone).toLocalDate()
        if (on != view.today) add("Date" to formatDate(on))
        val dated = split || form.kind == EntryKind.LENT || form.kind == EntryKind.BORROWED ||
            form.kind == EntryKind.SPENT && form.paidByOther
        if (dated) form.expectedOn?.let { add("Expected back by" to formatDate(LocalDate.parse(it))) }
    }
    return VoiceSummary(title, lines)
}
