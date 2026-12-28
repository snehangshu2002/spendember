package com.moneytrail.app.ui.add

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.moneytrail.app.core.Money
import com.moneytrail.app.core.total
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.Direction
import com.moneytrail.app.ledger.DueDirection
import com.moneytrail.app.ui.AmountField
import com.moneytrail.app.ui.ChoiceRow
import com.moneytrail.app.ui.DateButton
import com.moneytrail.app.ui.EntryKind
import com.moneytrail.app.ui.ErrorText
import com.moneytrail.app.ui.Hint
import com.moneytrail.app.ui.LedgerView
import com.moneytrail.app.ui.Loading
import com.moneytrail.app.ui.ScreenTitle
import com.moneytrail.app.ui.TimeButton
import com.moneytrail.app.ui.asInput
import com.moneytrail.app.ui.categoryLabel
import com.moneytrail.app.ui.formatDateTime
import java.time.Instant
import java.time.LocalDateTime

/** Changes one thing in the form. */
private typealias Change = ((AddForm) -> AddForm) -> Unit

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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        val title = when {
            form.entryId != 0L -> "Edit entry"
            personId != 0L -> "Mark paid back"
            else -> "New entry"
        }
        ScreenTitle(title, onBack = onClose)

        if (form.blocked != null) {
            ErrorText(form.blocked)
            return@Column
        }

        AmountField(form.amount, { text -> change { it.copy(amount = text) } }, "Amount")
        KindChoice(form, change)

        when (form.kind) {
            EntryKind.SPENT -> SpentFields(form, view, change, onAddAccount)
            EntryKind.RECEIVED -> {
                AccountChoice("Into which account", form.accountId, view, onAddAccount) { id ->
                    change { it.copy(accountId = id) }
                }
                CategoryChoice(view, form.categoryId) { id -> change { it.copy(categoryId = id) } }
                PersonField("From whom (optional)", form.personName, view) { name ->
                    change { it.copy(personName = name) }
                }
            }
            EntryKind.LENT -> {
                AccountChoice("From which account", form.accountId, view, onAddAccount) { id ->
                    change { it.copy(accountId = id) }
                }
                PersonField("Who did you lend to", form.personName, view) { name ->
                    change { it.copy(personName = name) }
                }
            }
            EntryKind.BORROWED -> {
                AccountChoice("Into which account", form.accountId, view, onAddAccount) { id ->
                    change { it.copy(accountId = id) }
                }
                PersonField("Who did you borrow from", form.personName, view) { name ->
                    change { it.copy(personName = name) }
                }
            }
            EntryKind.PAID_BACK -> PaidBackFields(form, view, change, onAddAccount)
            EntryKind.TRANSFER -> {
                AccountChoice("From", form.accountId, view, onAddAccount) { id -> change { it.copy(accountId = id) } }
                AccountChoice("To", form.toAccountId, view, onAddAccount) { id -> change { it.copy(toAccountId = id) } }
                Hint("Moving your own money, such as an ATM withdrawal, is not spending.")
            }
            EntryKind.UNCLEAR, null -> Hint("This entry is unclear. Choose what it was, or leave it unclear.")
        }

        WhenFields(form, view, change)
        BeforeOpeningHint(form, view)

        OutlinedTextField(
            value = form.note,
            onValueChange = { text -> change { it.copy(note = text) } },
            label = { Text("Note (optional)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        ErrorText(model.error)
        Button(
            onClick = { model.save(view) },
            enabled = !model.saving && !model.done,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp).heightIn(min = 56.dp),
        ) { Text(if (model.saving) "Saving" else "Save") }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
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
    FieldLabel("What happened")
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
    )
}

@Composable
private fun SpentFields(form: AddForm, view: LedgerView, change: Change, onAddAccount: () -> Unit) {
    if (!form.startedUnclear) {
        FieldLabel("Who paid")
        ChoiceRow(
            options = listOf(false, true),
            selected = form.paidByOther,
            label = { if (it) "Someone else paid" else "I paid" },
            onSelect = { other -> change { it.copy(paidByOther = other) } },
        )
    }
    if (form.paidByOther) {
        PersonField("Who paid for you", form.personName, view) { name -> change { it.copy(personName = name) } }
        Hint("Enter your share as the amount. It counts as spending, and you owe it to them.")
        CategoryChoice(view, form.categoryId) { id -> change { it.copy(categoryId = id) } }
        return
    }
    AccountChoice("From which account", form.accountId, view, onAddAccount) { id -> change { it.copy(accountId = id) } }

    FieldLabel("Sharing")
    ChoiceRow(
        options = SplitMode.entries,
        selected = form.splitMode,
        label = { it.label },
        onSelect = { mode -> change { switchSplit(it, mode) } },
    )
    when (form.splitMode) {
        SplitMode.NONE -> {
            CategoryChoice(view, form.categoryId) { id -> change { it.copy(categoryId = id) } }
            PersonField("Person (optional)", form.personName, view) { name -> change { it.copy(personName = name) } }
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun EqualSplit(form: AddForm, view: LedgerView, change: Change) {
    FieldLabel("Split with")
    Hint("Enter the full amount above. Your own share is included.")
    val known = view.people.map { it.person.name }
    // Names typed here that are not saved yet are listed too, so they can be removed.
    val options = known + form.shareNames.filter { chosen -> known.none { it.equals(chosen, ignoreCase = true) } }
    FlowRow {
        options.forEach { name ->
            val chosen = form.shareNames.any { it.equals(name, ignoreCase = true) }
            FilterChip(
                selected = chosen,
                onClick = {
                    change { current ->
                        val rest = current.shareNames.filterNot { it.equals(name, ignoreCase = true) }
                        current.copy(shareNames = if (chosen) rest else rest + name)
                    }
                },
                label = { Text(name) },
                leadingIcon = if (chosen) {
                    { Text("✓") }
                } else {
                    null
                },
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
    OutlinedTextField(
        value = form.shareDraft,
        onValueChange = { text -> change { it.copy(shareDraft = text) } },
        label = { Text("New person's name") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(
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
        enabled = form.shareDraft.isNotBlank(),
        modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
    ) { Text("Add person") }

    val total = Money.parse(form.amount)
    if (total != null && total.isPositive && form.shareNames.isNotEmpty()) {
        val shares = total.splitEvenly(form.shareNames.size + 1)
        Text("Your share: ${shares.first().format()}", modifier = Modifier.padding(top = 8.dp))
        form.shareNames.forEachIndexed { index, name ->
            Text("$name owes you ${shares[index + 1].format()}")
        }
    }
}

@Composable
private fun PartsSplit(form: AddForm, view: LedgerView, change: Change) {
    fun editPart(id: Int, edit: (Part) -> Part) =
        change { current -> current.copy(parts = current.parts.map { if (it.id == id) edit(it) else it }) }

    val total = Money.parse(form.amount) ?: Money.ZERO
    val used = form.parts.mapNotNull { Money.parse(it.amount) }.total()
    val left = total - used

    form.parts.forEachIndexed { index, part ->
        key(part.id) {
            HorizontalDivider(Modifier.padding(top = 12.dp))
            FieldLabel("Part ${index + 1}")
            ChoiceRow(
                options = listOf(true, false),
                selected = part.mine,
                label = { if (it) "My spending" else "Someone owes me" },
                onSelect = { mine -> editPart(part.id) { if (it.mine == mine) it else it.copy(mine = mine, name = "") } },
            )
            if (!part.mine) {
                PersonField("Who owes this part", part.name, view) { name -> editPart(part.id) { it.copy(name = name) } }
            }
            AmountField(part.amount, { text -> editPart(part.id) { it.copy(amount = text) } }, "Part amount")
            if (part.mine) {
                CategoryChoice(view, part.categoryId) { id -> editPart(part.id) { it.copy(categoryId = id) } }
            }
            FlowButtons(
                useRemaining = if (left.isPositive) {
                    {
                        val now = Money.parse(part.amount) ?: Money.ZERO
                        editPart(part.id) { it.copy(amount = (now + left).asInput()) }
                    }
                } else {
                    null
                },
                remove = { change { current -> current.copy(parts = current.parts.filterNot { it.id == part.id }) } },
            )
        }
    }
    OutlinedButton(
        onClick = {
            change { current ->
                val id = (current.parts.maxOfOrNull { it.id } ?: -1) + 1
                current.copy(parts = current.parts + Part(id = id, mine = false))
            }
        },
        modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
    ) { Text("Add another part") }
    Text(
        when {
            left.isPositive -> "Remaining: ${left.format()}"
            left.paise < 0 -> "Over by ${(-left).format()}"
            else -> "Nothing remaining"
        },
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowButtons(useRemaining: (() -> Unit)?, remove: () -> Unit) {
    FlowRow {
        if (useRemaining != null) {
            TextButton(onClick = useRemaining, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add remaining here") }
        }
        TextButton(onClick = remove, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove part") }
    }
}

@Composable
private fun PaidBackFields(form: AddForm, view: LedgerView, change: Change, onAddAccount: () -> Unit) {
    if (!form.startedUnclear) {
        FieldLabel("Which way")
        ChoiceRow(
            options = listOf(true, false),
            selected = form.theyPaidMe,
            label = { if (it) "They paid me back" else "I paid them back" },
            onSelect = { theyPaid -> change { it.copy(theyPaidMe = theyPaid) } },
        )
    }
    val direction = if (form.theyPaidMe) DueDirection.TO_RECEIVE else DueDirection.TO_PAY
    val dues = view.people
        .map { it.person to view.dueAmount(it.person.id, direction, form.entryId) }
        .filter { it.second.isPositive }
    val selected = dues.firstOrNull { it.first.name.trim().equals(form.personName.trim(), ignoreCase = true) }

    FieldLabel("Who")
    if (dues.isEmpty()) {
        Hint(if (form.theyPaidMe) "Nobody owes you anything right now." else "You do not owe anyone right now.")
    } else {
        ChoiceRow(
            options = dues,
            selected = selected,
            label = { "${it.first.name}, ${it.second.format()}" },
            onSelect = { choice -> change { it.copy(personName = choice.first.name) } },
        )
    }
    if (selected != null) {
        Hint("${selected.second.format()} is due. Enter less to pay back part of it.")
        TextButton(
            onClick = { change { it.copy(amount = selected.second.asInput()) } },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Use the full amount") }
    }
    AccountChoice(
        if (form.theyPaidMe) "Into which account" else "From which account",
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
    FieldLabel(label)
    // An entry being edited may belong to an account that has since been archived.
    val accounts: List<Account> = view.data.accounts.filter { it.archivedAt == null || it.id == selectedId }
    if (accounts.isEmpty()) {
        Hint("You have no account yet. Add one for your bank or your cash.")
        OutlinedButton(onClick = onAddAccount, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add account") }
        return
    }
    ChoiceRow(
        options = accounts,
        selected = accounts.firstOrNull { it.id == selectedId },
        label = { it.name },
        onSelect = { onSelect(it.id) },
    )
}

@Composable
private fun CategoryChoice(view: LedgerView, selectedId: Long?, onSelect: (Long?) -> Unit) {
    if (view.categories.isEmpty()) return
    FieldLabel("Category (optional)")
    ChoiceRow(
        options = view.categories,
        selected = view.categories.firstOrNull { it.id == selectedId },
        label = { categoryLabel(it) },
        // A second tap clears the choice.
        onSelect = { onSelect(if (it.id == selectedId) null else it.id) },
    )
}

/** Type a new name, or tap a saved one. */
@Composable
private fun PersonField(label: String, name: String, view: LedgerView, onName: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    val typed = name.trim()
    val matches = view.people.map { it.person.name }
        .filter { it.contains(typed, ignoreCase = true) }
        .take(8)
    ChoiceRow(
        options = matches,
        selected = matches.firstOrNull { it.trim().equals(typed, ignoreCase = true) },
        label = { it },
        onSelect = onName,
    )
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
        Hint("This is before ${it.name} was opened here (${formatDateTime(it.openingAt, view.zone)}), so it will not change that balance.")
    }
}

@Composable
private fun WhenFields(form: AddForm, view: LedgerView, change: Change) {
    val moment = Instant.ofEpochMilli(form.occurredAt).atZone(view.zone)
    fun set(value: LocalDateTime) {
        val millis = value.atZone(view.zone).toInstant().toEpochMilli()
        change { it.copy(occurredAt = millis) }
    }
    FieldLabel("When")
    DateButton("Date", moment.toLocalDate(), { date -> set(LocalDateTime.of(date, moment.toLocalTime())) })
    TimeButton(moment.toLocalTime(), { time -> set(LocalDateTime.of(moment.toLocalDate(), time)) })
}
