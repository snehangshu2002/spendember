package com.moneytrail.app.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.moneytrail.app.core.Money
import com.moneytrail.app.core.total
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.Direction
import com.moneytrail.app.ledger.DueDirection
import com.moneytrail.app.ui.AmountField
import com.moneytrail.app.ui.AmountLine
import com.moneytrail.app.ui.ButtonKind
import com.moneytrail.app.ui.ChoiceRow
import com.moneytrail.app.ui.DateButton
import com.moneytrail.app.ui.EntryKind
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.FieldLabel
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Loading
import com.moneytrail.app.ui.Panel
import com.moneytrail.app.ui.TaskScreen
import com.moneytrail.app.ui.TermButton
import com.moneytrail.app.ui.TermDivider
import com.moneytrail.app.ui.TermField
import com.moneytrail.app.ui.TimeButton
import com.moneytrail.app.ui.ToggleChoice
import com.moneytrail.app.ui.asInput
import com.moneytrail.app.ui.formatDateTime
import com.moneytrail.app.ui.theme.Term
import java.time.Instant
import java.time.LocalDateTime

/** Changes one thing in the form. */
private typealias Change = ((AddForm) -> AddForm) -> Unit

private val GAP = Arrangement.spacedBy(8.dp)

@Composable
fun AddScreen(
    model: AddViewModel,
    view: LedgerView,
    entryId: Long,
    personId: Long,
    way: String,
    onClose: () -> Unit,
    onAddAccount: () -> Unit,
) {
    LaunchedEffect(Unit) { model.start { initialForm(view, entryId, personId, way) } }
    LaunchedEffect(model.done) { if (model.done) onClose() }
    val form = model.form
    if (form == null) {
        Loading()
        return
    }
    val change: Change = model::update

    val title = when {
        form.entryId != 0L -> "edit entry"
        personId != 0L -> "mark paid back"
        else -> "new entry"
    }
    val footer: (@Composable ColumnScope.() -> Unit)? = if (form.blocked != null) {
        null
    } else {
        {
            ErrorText(model.error)
            TermButton(
                label = if (model.saving) "saving" else "save",
                onClick = { model.save(view) },
                modifier = Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                enabled = !model.saving && !model.done,
            )
        }
    }

    TaskScreen(title, onBack = onClose, footer = footer) {
        if (form.blocked != null) {
            ErrorText(form.blocked)
            return@TaskScreen
        }

        AmountField(form.amount, { text -> change { it.copy(amount = text) } }, "amount", large = true)
        KindChoice(form, change)

        when (form.kind) {
            EntryKind.SPENT -> SpentFields(form, view, change, onAddAccount)
            EntryKind.RECEIVED -> {
                AccountChoice("into which account", form.accountId, view, onAddAccount) { id ->
                    change { it.copy(accountId = id) }
                }
                CategoryChoice(view, form.categoryId) { id -> change { it.copy(categoryId = id) } }
                PersonField("from whom (optional)", form.personName, view) { name ->
                    change { it.copy(personName = name) }
                }
            }
            EntryKind.LENT -> {
                AccountChoice("from which account", form.accountId, view, onAddAccount) { id ->
                    change { it.copy(accountId = id) }
                }
                PersonField("who did you lend to", form.personName, view) { name ->
                    change { it.copy(personName = name) }
                }
            }
            EntryKind.BORROWED -> {
                AccountChoice("into which account", form.accountId, view, onAddAccount) { id ->
                    change { it.copy(accountId = id) }
                }
                PersonField("who did you borrow from", form.personName, view) { name ->
                    change { it.copy(personName = name) }
                }
            }
            EntryKind.PAID_BACK -> PaidBackFields(form, view, change, onAddAccount)
            EntryKind.TRANSFER -> {
                AccountChoice("from", form.accountId, view, onAddAccount) { id -> change { it.copy(accountId = id) } }
                AccountChoice("to", form.toAccountId, view, onAddAccount) { id -> change { it.copy(toAccountId = id) } }
                Hint("moving your own money, such as an ATM withdrawal, is not spending.")
            }
            EntryKind.UNCLEAR, null -> Hint("this entry is unclear. choose what it was, or leave it unclear.")
        }

        WhenFields(form, view, change)
        BeforeOpeningHint(form, view)

        TermField(
            value = form.note,
            onValueChange = { text -> change { it.copy(note = text) } },
            label = "note (optional)",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
    }
}

/** A label with its control, kept close together. */
@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column {
        FieldLabel(label)
        content()
    }
}

/** Dues and warnings. */
@Composable
private fun Warning(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Term.amber)
}

@Composable
private fun TotalOk(total: Money) {
    TermDivider()
    Text("total ${total.format()} ok", style = MaterialTheme.typography.labelMedium, color = Term.green)
}

@Composable
private fun KindChoice(form: AddForm, change: Change) {
    // An unclear entry records money that really moved, so only kinds going the same way fit.
    val kinds = when {
        form.startedUnclear && form.direction == Direction.OUT ->
            listOf(EntryKind.SPENT, EntryKind.LENT, EntryKind.PAID_BACK)
        form.startedUnclear -> listOf(EntryKind.RECEIVED, EntryKind.BORROWED, EntryKind.PAID_BACK)
        else -> listOfNotNull(
            EntryKind.SPENT,
            EntryKind.RECEIVED,
            EntryKind.LENT,
            EntryKind.BORROWED,
            EntryKind.PAID_BACK,
            EntryKind.TRANSFER.takeIf { form.entryId == 0L },
        )
    }
    Field("what happened") {
        ChoiceRow(
            options = kinds,
            selected = form.kind,
            label = { it.label },
            onSelect = { kind ->
                change {
                    val next = if (it.startedUnclear && it.kind == kind) null else kind
                    // For an unclear entry the direction is fixed, and so is who paid whom back.
                    if (it.startedUnclear) {
                        it.copy(kind = next, theyPaidMe = it.direction == Direction.IN, paidByOther = false)
                    } else {
                        it.copy(kind = next)
                    }
                }
            },
            columns = 2,
        )
    }
}

@Composable
private fun SpentFields(form: AddForm, view: LedgerView, change: Change, onAddAccount: () -> Unit) {
    if (!form.startedUnclear) {
        Field("who paid") {
            ChoiceRow(
                options = listOf(false, true),
                selected = form.paidByOther,
                label = { if (it) "someone else paid" else "I paid" },
                onSelect = { other -> change { it.copy(paidByOther = other) } },
                columns = 2,
            )
        }
    }
    if (form.paidByOther) {
        PersonField("who paid for you", form.personName, view) { name -> change { it.copy(personName = name) } }
        Hint("enter your share as the amount. it counts as spending, and you owe it to them.")
        CategoryChoice(view, form.categoryId) { id -> change { it.copy(categoryId = id) } }
        return
    }
    AccountChoice("account", form.accountId, view, onAddAccount) { id -> change { it.copy(accountId = id) } }

    Field("sharing") {
        ChoiceRow(
            options = SplitMode.entries,
            selected = form.splitMode,
            label = { it.label },
            onSelect = { mode -> change { switchSplit(it, mode) } },
            columns = 1,
        )
    }
    when (form.splitMode) {
        SplitMode.NONE -> {
            CategoryChoice(view, form.categoryId) { id -> change { it.copy(categoryId = id) } }
            PersonField("person (optional)", form.personName, view) { name -> change { it.copy(personName = name) } }
        }
        SplitMode.EQUAL -> {
            EqualSplit(form, view, change)
            CategoryChoice(view, form.categoryId) { id -> change { it.copy(categoryId = id) } }
        }
        SplitMode.PARTS -> PartsSplit(form, view, change)
    }
}

private fun switchSplit(form: AddForm, mode: SplitMode): AddForm {
    if (mode != SplitMode.PARTS || form.parts.isNotEmpty()) return form.copy(splitMode = mode)
    return form.copy(
        splitMode = mode,
        parts = listOf(
            Part(id = 0, mine = true, categoryId = form.categoryId),
            Part(id = 1, mine = false, name = form.personName),
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EqualSplit(form: AddForm, view: LedgerView, change: Change) {
    val known = view.people.map { it.person.name }
    // Names typed here that are not saved yet are listed too, so they can be removed.
    val options = known + form.shareNames.filter { chosen -> known.none { it.equals(chosen, ignoreCase = true) } }
    Column(verticalArrangement = GAP) {
        Field("people") {
            Hint("enter the full amount above. your own share is included.")
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = GAP, verticalArrangement = GAP) {
            options.forEach { name ->
                val chosen = form.shareNames.any { it.equals(name, ignoreCase = true) }
                ToggleChoice(name, chosen, onToggle = {
                    change { current ->
                        val rest = current.shareNames.filterNot { it.equals(name, ignoreCase = true) }
                        current.copy(shareNames = if (chosen) rest else rest + name)
                    }
                })
            }
        }
        TermField(
            value = form.shareDraft,
            onValueChange = { text -> change { it.copy(shareDraft = text) } },
            label = "new person's name",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        TermButton(
            label = "+ person",
            description = "add person",
            enabled = form.shareDraft.isNotBlank(),
            onClick = {
                change { current ->
                    val name = current.shareDraft.trim()
                    val already = current.shareNames.any { it.equals(name, ignoreCase = true) }
                    val saved = view.personNamed(name)?.name ?: name
                    current.copy(
                        shareDraft = "",
                        shareNames = if (already) current.shareNames else current.shareNames + saved,
                    )
                }
            },
        )
    }

    val total = Money.parse(form.amount)
    if (total != null && total.isPositive && form.shareNames.isNotEmpty()) {
        val shares = total.splitEvenly(form.shareNames.size + 1)
        Panel("split result") {
            AmountLine("your share", shares.first().format())
            form.shareNames.forEachIndexed { index, name ->
                AmountLine("$name owes you", shares[index + 1].format(), labelColor = Term.amber, amountColor = Term.amber)
            }
            TotalOk(total)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartsSplit(form: AddForm, view: LedgerView, change: Change) {
    fun editPart(id: Int, edit: (Part) -> Part) =
        change { current -> current.copy(parts = current.parts.map { if (it.id == id) edit(it) else it }) }

    val total = Money.parse(form.amount) ?: Money.ZERO
    val used = form.parts.mapNotNull { Money.parse(it.amount) }.total()
    val left = total - used

    form.parts.forEachIndexed { index, part ->
        key(part.id) {
            Panel("part ${index + 1}") {
                ChoiceRow(
                    options = listOf(true, false),
                    selected = part.mine,
                    label = { if (it) "my spending" else "someone owes me" },
                    onSelect = { mine -> editPart(part.id) { if (it.mine == mine) it else it.copy(mine = mine, name = "") } },
                    columns = 1,
                )
                if (!part.mine) {
                    PersonField("who owes this part", part.name, view) { name -> editPart(part.id) { it.copy(name = name) } }
                }
                AmountField(part.amount, { text -> editPart(part.id) { it.copy(amount = text) } }, "part amount")
                if (part.mine) {
                    CategoryChoice(view, part.categoryId) { id -> editPart(part.id) { it.copy(categoryId = id) } }
                }
                FlowRow(horizontalArrangement = GAP, verticalArrangement = GAP) {
                    if (left.isPositive) {
                        TermButton(
                            label = "use remaining",
                            description = "add the remaining amount to part ${index + 1}",
                            onClick = {
                                val now = Money.parse(part.amount) ?: Money.ZERO
                                editPart(part.id) { it.copy(amount = (now + left).asInput()) }
                            },
                        )
                    }
                    TermButton(
                        label = "remove part",
                        description = "remove part ${index + 1}",
                        onClick = { change { current -> current.copy(parts = current.parts.filterNot { it.id == part.id }) } },
                    )
                }
            }
        }
    }
    TermButton(
        label = "+ another part",
        description = "add another part",
        onClick = {
            change { current ->
                val id = (current.parts.maxOfOrNull { it.id } ?: -1) + 1
                current.copy(parts = current.parts + Part(id = id, mine = false))
            }
        },
    )
    Panel("split result") {
        AmountLine("total", total.format())
        AmountLine("used", used.format())
        val over = left.paise < 0
        val color = if (left.paise == 0L) Term.text else Term.amber
        AmountLine(
            if (over) "over by" else "left",
            (if (over) -left else left).format(),
            labelColor = color,
            amountColor = color,
        )
        if (left.paise == 0L && total.isPositive) TotalOk(total)
    }
}

@Composable
private fun PaidBackFields(form: AddForm, view: LedgerView, change: Change, onAddAccount: () -> Unit) {
    if (!form.startedUnclear) {
        Field("which way") {
            ChoiceRow(
                options = listOf(true, false),
                selected = form.theyPaidMe,
                label = { if (it) "they paid me back" else "I paid them back" },
                onSelect = { theyPaid -> change { it.copy(theyPaidMe = theyPaid) } },
                columns = 1,
            )
        }
    }
    val direction = if (form.theyPaidMe) DueDirection.TO_RECEIVE else DueDirection.TO_PAY
    val dues = view.people
        .map { it.person to view.dueAmount(it.person.id, direction, form.entryId) }
        .filter { it.second.isPositive }
    val selected = dues.firstOrNull { it.first.name.trim().equals(form.personName.trim(), ignoreCase = true) }

    Column(verticalArrangement = GAP) {
        Field("who") {
            if (dues.isEmpty()) {
                Hint(if (form.theyPaidMe) "nobody owes you anything right now." else "you do not owe anyone right now.")
            } else {
                ChoiceRow(
                    options = dues,
                    selected = selected,
                    label = { "${it.first.name}, ${it.second.format()}" },
                    onSelect = { choice -> change { it.copy(personName = choice.first.name) } },
                    columns = 1,
                )
            }
        }
        if (selected != null) {
            Warning("${selected.second.format()} is due. enter less to pay back part of it.")
            TermButton(
                label = "use the full amount",
                onClick = { change { it.copy(amount = selected.second.asInput()) } },
            )
        }
    }
    AccountChoice(
        if (form.theyPaidMe) "into which account" else "from which account",
        form.accountId,
        view,
        onAddAccount,
    ) { id -> change { it.copy(accountId = id) } }
}

@Composable
private fun AccountChoice(
    label: String,
    selectedId: Long?,
    view: LedgerView,
    onAddAccount: () -> Unit,
    onSelect: (Long) -> Unit,
) {
    // An entry being edited may belong to an account that has since been archived.
    val accounts: List<Account> = view.data.accounts.filter { it.archivedAt == null || it.id == selectedId }
    Field(label) {
        if (accounts.isEmpty()) {
            Column(verticalArrangement = GAP) {
                Hint("you have no account yet. add one for your bank or your cash.")
                TermButton("add account", onAddAccount, kind = ButtonKind.ACCENT)
            }
        } else {
            ChoiceRow(
                options = accounts,
                selected = accounts.firstOrNull { it.id == selectedId },
                label = { it.name },
                onSelect = { onSelect(it.id) },
                columns = 2,
            )
        }
    }
}

@Composable
private fun CategoryChoice(view: LedgerView, selectedId: Long?, onSelect: (Long?) -> Unit) {
    if (view.categories.isEmpty()) return
    Field("category (optional)") {
        ChoiceRow(
            options = view.categories,
            selected = view.categories.firstOrNull { it.id == selectedId },
            label = { it.name },
            // A second tap clears the choice.
            onSelect = { onSelect(if (it.id == selectedId) null else it.id) },
        )
    }
}

/** Type a new name, or tap a saved one. */
@Composable
private fun PersonField(label: String, name: String, view: LedgerView, onName: (String) -> Unit) {
    val typed = name.trim()
    val matches = view.people.map { it.person.name }
        .filter { it.contains(typed, ignoreCase = true) }
        .take(8)
    Column(verticalArrangement = GAP) {
        TermField(
            value = name,
            onValueChange = onName,
            label = label,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        if (matches.isNotEmpty()) {
            ChoiceRow(
                options = matches,
                selected = matches.firstOrNull { it.trim().equals(typed, ignoreCase = true) },
                label = { it },
                onSelect = onName,
            )
        }
    }
}

/** Warns when the chosen time is too early to change an account's balance. */
@Composable
private fun BeforeOpeningHint(form: AddForm, view: LedgerView) {
    val used = when {
        form.kind == EntryKind.TRANSFER -> listOf(form.accountId, form.toAccountId)
        form.kind == EntryKind.SPENT && form.paidByOther -> emptyList()
        else -> listOf(form.accountId)
    }
    val at = Instant.ofEpochMilli(form.occurredAt)
    view.data.accounts.filter { it.id in used && at < it.openingAt }.forEach {
        Warning("this is before ${it.name} was opened here (${formatDateTime(it.openingAt, view.zone)}), so it will not change that balance.")
    }
}

@Composable
private fun WhenFields(form: AddForm, view: LedgerView, change: Change) {
    val moment = Instant.ofEpochMilli(form.occurredAt).atZone(view.zone)
    fun set(value: LocalDateTime) {
        val millis = value.atZone(view.zone).toInstant().toEpochMilli()
        change { it.copy(occurredAt = millis) }
    }

    @Composable
    fun DatePart(modifier: Modifier) {
        DateButton("date", moment.toLocalDate(), { date -> set(LocalDateTime.of(date, moment.toLocalTime())) }, modifier)
    }

    @Composable
    fun TimePart(modifier: Modifier) {
        TimeButton(moment.toLocalTime(), { time -> set(LocalDateTime.of(moment.toLocalDate(), time)) }, modifier)
    }

    if (LocalDensity.current.fontScale > 1.3f) {
        Column(verticalArrangement = GAP) {
            DatePart(Modifier.fillMaxWidth())
            TimePart(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DatePart(Modifier.weight(1f))
            TimePart(Modifier.weight(1f))
        }
    }
}
