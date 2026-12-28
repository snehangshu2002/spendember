package com.spendember.app.ui.voice

import com.spendember.app.ledger.Every
import com.spendember.app.ledger.LedgerWriter
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.Repeating
import com.spendember.app.ui.EntryItem
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.add.FormRequest
import com.spendember.app.ui.add.SplitMode
import com.spendember.app.ui.add.buildRequest
import com.spendember.app.ui.add.initialForm
import com.spendember.app.ui.asInput
import com.spendember.app.ui.formatDate
import com.spendember.app.voice.Change
import com.spendember.app.voice.EditEntry
import com.spendember.app.voice.PutBudget
import com.spendember.app.voice.PutButton
import com.spendember.app.voice.PutRepeating
import com.spendember.app.voice.PutSalaryDay
import com.spendember.app.voice.RemoveButton
import com.spendember.app.voice.RemoveEntry
import com.spendember.app.voice.StopRepeating
import com.spendember.app.voice.Which
import java.time.Instant

// What a spoken order would do, laid out to be checked first. Nothing happens until [Proposal.run].

/** Why it did not work, or null. */
typealias Run = suspend (LedgerWriter) -> String?

data class Proposal(
    val title: String,
    val before: List<Pair<String, String>> = emptyList(),
    val after: List<Pair<String, String>> = emptyList(),
    val confirm: String = "Yes, change it",
    val removes: Boolean = false,
    /** Entries that fit what was said, the likeliest first. */
    val options: List<EntryItem> = emptyList(),
    val chosen: Long? = null,
    /** Why this cannot be done. Then [run] is null. */
    val problem: String? = null,
    val done: String = "Changed",
    val run: Run? = null,
)

private const val MOST_OPTIONS = 5

/** [chosen] is the entry the user picked instead of the likeliest one. */
fun proposalFor(change: Change, view: LedgerView, chosen: Long? = null): Proposal = when (change) {
    is RemoveEntry -> remove(change, view, chosen)
    is EditEntry -> edit(change, view, chosen)
    is PutButton -> button(change, view)
    is RemoveButton -> removeButton(change, view)
    is PutBudget -> budget(change, view)
    is PutSalaryDay -> Proposal(
        "Salary day",
        before = view.data.salaryDay?.let { listOf("Now" to "Day $it") }.orEmpty(),
        after = listOf("New" to "Day ${change.day} of each month"),
        run = { it.setSalaryDay(change.day); null },
    )
    is PutRepeating -> repeating(change, view)
    is StopRepeating -> stop(change, view)
}

// ---------- Entries ----------

/** Entries that [which] could mean, the newest first. */
fun entriesFor(which: Which, view: LedgerView): List<EntryItem> {
    val base = view.entries.filter { item ->
        (which.on == null || item.date == which.on) && (which.amount == null || item.entry.amount == which.amount)
    }
    val words = which.words ?: return base.take(MOST_OPTIONS)
    val category = categoryNamed(words, view.categories)
    return base.filter { item -> mentions(item, words) || category != null && item.splits.any { it.categoryId == category.id } }
        .take(MOST_OPTIONS)
}

private fun notFound(which: Which): Proposal {
    val what = listOfNotNull(which.words, which.amount?.format(), which.on?.let { formatDate(it) }).joinToString(", ")
    return Proposal("Which entry?", problem = if (what.isEmpty()) "You have no entries yet." else "No saved entry matches “$what”.")
}

private fun lines(item: EntryItem, view: LedgerView): List<Pair<String, String>> = buildList {
    add("Entry" to item.title)
    add("Amount" to item.entry.amount.format())
    item.splits.singleOrNull()?.categoryId?.let { id -> view.categories.firstOrNull { it.id == id } }?.let { add("Category" to it.name) }
    add("Account" to item.accountName)
    add("Date" to formatDate(item.date))
}

private fun remove(change: RemoveEntry, view: LedgerView, chosen: Long?): Proposal {
    val options = entriesFor(change.which, view)
    val item = options.firstOrNull { it.entry.id == chosen } ?: options.firstOrNull() ?: return notFound(change.which)
    return Proposal(
        "Delete this entry?",
        before = lines(item, view),
        confirm = "Delete it",
        removes = true,
        options = options,
        chosen = item.entry.id,
        done = "Deleted",
        run = { it.delete(item.entry.id)?.message },
    )
}

private fun edit(change: EditEntry, view: LedgerView, chosen: Long?): Proposal {
    val options = entriesFor(change.which, view)
    val item = options.firstOrNull { it.entry.id == chosen } ?: options.firstOrNull() ?: return notFound(change.which)
    val old = initialForm(view, item.entry.id, 0, "in")
    val base = Proposal("Change this entry?", lines(item, view), options = options, chosen = item.entry.id)
    old.blocked?.let { return base.copy(problem = it) }
    val single = old.kind == EntryKind.SPENT && old.splitMode == SplitMode.NONE
    if (change.categoryId != null && !single) {
        return base.copy(problem = "Only an expense that is not shared can get a category here. Open the entry to change it.")
    }
    if (change.accountId != null && old.paidByOther) return base.copy(problem = "Someone else paid this, so it has no account.")

    val at = Instant.ofEpochMilli(old.occurredAt).atZone(view.zone)
    val new = old.copy(
        amount = change.amount?.asInput() ?: old.amount,
        categoryId = change.categoryId ?: old.categoryId,
        accountId = change.accountId ?: old.accountId,
        payee = change.name ?: old.payee,
        occurredAt = (change.on?.let { it.atTime(at.toLocalTime()).atZone(view.zone) } ?: at).toInstant().toEpochMilli(),
    )
    if (new == old) return base.copy(problem = "It is already like that.")
    val request = when (val request = buildRequest(new, view)) {
        is FormRequest.Post -> request.candidate
        is FormRequest.Invalid -> return base.copy(problem = request.message)
        is FormRequest.Move -> return base.copy(problem = "Delete the transfer and add it again.")
    }
    return base.copy(
        after = buildList {
            change.name?.let { add("Entry" to it) }
            change.amount?.let { add("Amount" to it.format()) }
            change.categoryId?.let { id -> add("Category" to view.categories.first { it.id == id }.name) }
            change.accountId?.let { id -> add("Account" to view.data.accounts.first { it.id == id }.name) }
            change.on?.let { add("Date" to formatDate(it)) }
        },
        run = { (it.edit(item.entry.id, request) as? PostResult.Rejected)?.error?.message },
    )
}

// ---------- Buttons, budgets and repeating payments ----------

private fun same(one: String, other: String) = one.trim().equals(other.trim(), ignoreCase = true)

private fun buttonLines(button: QuickButton, view: LedgerView): List<Pair<String, String>> = buildList {
    add("Button" to button.name)
    add("Price" to (button.price?.format() ?: "Asks each time"))
    button.categoryId?.let { id -> view.categories.firstOrNull { it.id == id } }?.let { add("Category" to it.name) }
    add("Account" to (view.data.accounts.firstOrNull { it.id == button.accountId }?.name ?: "Cash"))
}

private fun button(change: PutButton, view: LedgerView): Proposal {
    val old = view.data.buttons.firstOrNull { same(it.name, change.name) }
    val new = (old ?: QuickButton(name = change.name)).let {
        it.copy(
            price = change.price ?: it.price,
            categoryId = change.categoryId ?: it.categoryId,
            accountId = change.accountId ?: it.accountId,
        )
    }
    return Proposal(
        if (old == null) "Add this widget button?" else "Change this widget button?",
        before = old?.let { buttonLines(it, view) }.orEmpty(),
        after = buttonLines(new, view),
        confirm = if (old == null) "Add the button" else "Yes, change it",
        problem = if (new == old) "It is already like that." else null,
        done = if (old == null) "Button added" else "Button changed",
        run = if (new == old) null else { writer -> writer.saveButton(new); null },
    )
}

private fun removeButton(change: RemoveButton, view: LedgerView): Proposal {
    val old = view.data.buttons.firstOrNull { same(it.name, change.name) }
        ?: return Proposal("Which button?", problem = "There is no button called “${change.name}”.")
    return Proposal(
        "Remove this widget button?", buttonLines(old, view), confirm = "Remove it", removes = true, done = "Button removed",
        run = { it.deleteButton(old.id); null },
    )
}

private fun budget(change: PutBudget, view: LedgerView): Proposal {
    val category = view.categories.firstOrNull { it.id == change.categoryId }
        ?: return Proposal("Which budget?", problem = "Say the category too, for example “Set food budget to 3000”.")
    val old = view.data.budgets.firstOrNull { it.categoryId == category.id }?.limit
    val problem = when {
        change.limit == null && old == null -> "${category.name} has no budget."
        change.limit == old -> "It is already like that."
        else -> null
    }
    return Proposal(
        if (change.limit == null) "Remove the ${category.name} budget?" else "${category.name} budget",
        before = listOf("Now" to (old?.let { "${it.format()} a month" } ?: "Not set")),
        after = change.limit?.let { listOf("New" to "${it.format()} a month") }.orEmpty(),
        confirm = if (change.limit == null) "Remove it" else "Yes, set it",
        removes = change.limit == null,
        problem = problem,
        run = if (problem != null) null else { writer -> writer.setBudget(category.id, change.limit); null },
    )
}

private fun every(every: Every) = when (every) {
    Every.WEEK -> "Every week"
    Every.MONTH -> "Every month"
    Every.YEAR -> "Every year"
}

private fun repeatLines(item: Repeating, view: LedgerView): List<Pair<String, String>> = buildList {
    add("Payment" to item.name)
    add("Amount" to item.amount.format())
    add("How often" to every(item.every))
    add("Next" to formatDate(item.nextOn))
    item.categoryId?.let { id -> view.categories.firstOrNull { it.id == id } }?.let { add("Category" to it.name) }
}

private fun repeating(change: PutRepeating, view: LedgerView): Proposal {
    val old = view.data.repeating.firstOrNull { same(it.name, change.name) }
    val moved = change.on != null || old == null || old.every != change.every
    val start = change.on ?: view.today
    val new = Repeating(
        id = old?.id ?: 0,
        name = old?.name ?: change.name,
        amount = change.amount,
        categoryId = change.categoryId ?: old?.categoryId,
        accountId = change.accountId ?: old?.accountId,
        every = change.every,
        startOn = if (moved) start else old!!.startOn,
        nextOn = if (moved) start else old!!.nextOn,
    )
    return Proposal(
        if (old == null) "Add this repeating payment?" else "Change this repeating payment?",
        before = old?.let { repeatLines(it, view) }.orEmpty(),
        after = repeatLines(new, view),
        confirm = if (old == null) "Yes, add it" else "Yes, change it",
        problem = if (new == old) "It is already like that." else null,
        done = if (old == null) "Added" else "Changed",
        run = if (new == old) null else { writer -> writer.saveRepeating(new); null },
    )
}

private fun stop(change: StopRepeating, view: LedgerView): Proposal {
    val old = view.data.repeating.firstOrNull { same(it.name, change.name) }
        ?: return Proposal("Which payment?", problem = "There is no repeating payment called “${change.name}”.")
    return Proposal(
        "Stop this repeating payment?", repeatLines(old, view), confirm = "Stop it", removes = true, done = "Stopped",
        run = { it.deleteRepeating(old.id); null },
    )
}
