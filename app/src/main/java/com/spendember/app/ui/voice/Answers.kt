package com.spendember.app.ui.voice

import com.spendember.app.core.Money
import com.spendember.app.core.total
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ui.EntryItem
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.dayCount
import com.spendember.app.ui.dayLabel
import com.spendember.app.ui.formatDate
import com.spendember.app.voice.Ask
import com.spendember.app.voice.Period
import com.spendember.app.voice.Topic
import com.spendember.app.voice.Words
import com.spendember.app.voice.nameKey
import com.spendember.app.voice.normal
import com.spendember.app.voice.periodNamed
import java.time.temporal.ChronoUnit

// Answers to questions about the ledger. Every figure comes from Balances, never from a model.

data class Answer(
    val title: String,
    /** The figure, or a short answer. */
    val main: String? = null,
    val lines: List<Pair<String, String>> = emptyList(),
    val note: String? = null,
    /** What the figure is made of, so that it can be checked. */
    val entries: List<EntryItem> = emptyList(),
)

val HELP = Answer(
    "I cannot answer that",
    note = "Ask about your spending, dues, balance or budgets, for example “How much did I spend on food last month?” " +
        "or “Rahul koto pabe?”. To change something, say “Delete the last tea” or “Set food budget to 3000”.",
)

fun answerTo(ask: Ask, view: LedgerView): Answer = when (ask.topic) {
    Topic.SPENT -> spent(ask, view)
    Topic.RECEIVED -> received(ask, view)
    Topic.DUES -> dues(ask, view)
    Topic.BALANCE -> balance(ask, view)
    Topic.BUDGET -> budget(ask, view)
    Topic.SAFE -> safe(ask, view)
    Topic.BIGGEST -> biggest(ask, view)
    Topic.WHERE -> where(ask, view)
    Topic.LAST -> last(ask, view)
}

private fun LedgerView.start(day: java.time.LocalDate) = day.atStartOfDay(zone).toInstant()

private fun period(ask: Ask, view: LedgerView): Period =
    ask.period?.let { periodNamed(it, view.today) } ?: periodNamed("this_month", view.today)!!

private fun count(entries: Int) = if (entries == 1) "1 entry" else "$entries entries"

// ---------- Which spending ----------

/** Words for a whole category. Others, such as "tea", mean only that thing. */
private val WHOLE = mapOf(
    "Food" to "khabar khabare khawa khaoa khawar খাবার খাবারে খাওয়া খাওয়ার eating",
    "Groceries" to "bazar bajar grocery বাজার বাজারে",
    "Rent" to "bhara vara ভাড়া",
    "Transport" to "travel yatayat jatayat যাতায়াত যাতায়াতে",
    "Health" to "medicine oshudh ওষুধ",
    "Bills" to "bill বিল",
).mapValues { (_, words) -> words.split(' ').map { normal(it) }.toSet() }

fun categoryNamed(words: String, categories: List<Category>): Category? {
    val said = normal(words.trim())
    return categories.firstOrNull { normal(it.name) == said || normal(it.name) == "${said}s" }
        ?: WHOLE.entries.firstOrNull { said in it.value }?.let { (name, _) -> categories.firstOrNull { it.name == name } }
}

private val LETTERS = Regex("""[\p{L}\p{M}]+""")

/** Different words for one thing. */
private val SAME_THING = listOf(
    "tea cha chai চা", "egg eggs dim ডিম", "milk dudh দুধ", "medicine medicines oshudh osudh ওষুধ", "rent bhara vara ভাড়া",
    "vegetables vegetable sobji shobji সবজি", "sweets mishti মিষ্টি", "fish mach maach মাছ",
).map { words -> words.split(' ').map { normal(it) }.toSet() }

/** One letter more, less or different, as in "biryani" and "biriyani". Only for longer words. */
private fun nearly(one: String, other: String): Boolean {
    if (minOf(one.length, other.length) < 5 || kotlin.math.abs(one.length - other.length) > 1) return false
    val start = one.zip(other).takeWhile { (a, b) -> a == b }.size
    val a = one.drop(start)
    val b = other.drop(start)
    return a.drop(1) == b.drop(1) || a.drop(1) == b || a == b.drop(1)
}

/** True when every word of [words] is in the entry, whichever alphabet, spelling or ending it has. */
fun mentions(item: EntryItem, words: String): Boolean {
    val there = LETTERS.findAll(item.title + "\n" + item.searchText).map { it.value }.toList()
    return LETTERS.findAll(words).all { word ->
        val said = normal(word.value)
        val key = nameKey(said)
        val same = SAME_THING.firstOrNull { said in it }.orEmpty()
        there.any { other ->
            val otherKey = nameKey(other)
            normal(other) == said || normal(other) in same || key.isNotEmpty() && key == otherKey || nearly(key, otherKey) ||
                key.length >= 3 && otherKey.length >= 3 && (key.startsWith(otherKey) || otherKey.startsWith(key))
        }
    }
}

private class Scope(val name: String?, val category: Category?, val fits: (EntryItem, Split) -> Boolean)

private fun scope(ask: Ask, view: LedgerView): Scope {
    val all = ask.about?.split(' ').orEmpty()
    fun known(words: String) = categoryNamed(words, view.categories) != null || view.entries.any { mentions(it, words) }
    // Other words may be left over from the question. Those that mean something here decide.
    val words = ask.about?.takeIf { all.size == 1 || known(it) }
        ?: all.filter { known(it) }.joinToString(" ").ifEmpty { ask.about }
        ?: return Scope(ask.person, null) { item, _ -> ask.person == null || mentions(item, ask.person) }
    fun of(category: Category) = Scope(category.name, category) { _, split -> split.categoryId == category.id }
    categoryNamed(words, view.categories)?.let { return of(it) }
    if (view.entries.none { mentions(it, words) }) {
        val said = normal(words)
        Words.CATEGORIES.firstOrNull { said in it.second }
            ?.let { (name, _) -> view.categories.firstOrNull { it.name == name } }?.let { return of(it) }
    }
    return Scope(words, null) { item, _ -> mentions(item, words) }
}

private fun spending(item: EntryItem, scope: Scope): Money =
    item.splits.filter { scope.fits(item, it) }.map { Balances.spending(item.entry, it) }.total()

/** Each entry in the period with what it counts for, the newest first. */
private fun spendingIn(view: LedgerView, scope: Scope, from: java.time.LocalDate, until: java.time.LocalDate) =
    view.entries.filter { it.date >= from && it.date < until }
        .map { it to spending(it, scope) }.filter { it.second != Money.ZERO }

// ---------- The answers ----------

private fun spent(ask: Ask, view: LedgerView): Answer {
    val scope = scope(ask, view)
    val period = period(ask, view)
    val found = spendingIn(view, scope, period.from, period.until)
    val sum = found.map { it.second }.total()
    val on = scope.name?.let { " on $it" }.orEmpty()
    return Answer(
        title = "Spent$on ${period.label}",
        main = sum.format(),
        lines = buildList {
            if (period.beforeFrom != null && period.beforeUntil != null) {
                val before = spendingIn(view, scope, period.beforeFrom, period.beforeUntil).map { it.second }.total()
                add(period.beforeLabel to before.format())
            }
            view.budgets.firstOrNull { it.category.id == scope.category?.id && ask.period in setOf(null, "this_month") }?.let {
                add((if (it.isOver) "Over budget by" else "Left in budget") to (if (it.isOver) -it.left else it.left).format())
            }
        },
        note = if (found.isEmpty()) "Nothing was found$on ${period.label}." else "From ${count(found.size)}.",
        entries = found.map { it.first },
    )
}

private fun received(ask: Ask, view: LedgerView): Answer {
    val period = period(ask, view)
    val found = view.entries.filter { item ->
        item.date >= period.from && item.date < period.until && item.entry.direction == Direction.IN &&
            item.splits.any { it.type == SplitType.INCOME } && (ask.person == null || mentions(item, ask.person))
    }
    val sum = found.flatMap { it.splits }.filter { it.type == SplitType.INCOME }.map { it.amount }.total()
    return Answer(
        "Received ${period.label}", sum.format(),
        note = "Salary and other income. Loans and money paid back are not counted.", entries = found,
    )
}

private fun dues(ask: Ask, view: LedgerView): Answer {
    val person = ask.person?.let { view.personNamed(it) }?.let { view.person(it.id) }
    if (person != null) {
        val name = person.person.name
        val clear = !person.toReceive.isPositive && !person.toPay.isPositive
        val entries = person.history.map { it.entryId }.distinct().mapNotNull { view.entry(it) }
        return when {
            clear -> Answer("$name and you", "Nothing is due", entries = entries)
            !person.toPay.isPositive -> Answer("$name owes you", person.toReceive.format(), entries = entries)
            !person.toReceive.isPositive -> Answer("You owe $name", person.toPay.format(), entries = entries)
            else -> Answer(
                "$name and you",
                lines = listOf("$name owes you" to person.toReceive.format(), "You owe $name" to person.toPay.format()),
                entries = entries,
            )
        }
    }
    val lines = view.people.flatMap {
        listOfNotNull(
            if (it.toReceive.isPositive) "${it.person.name} owes you" to it.toReceive else null,
            if (it.toPay.isPositive) "You owe ${it.person.name}" to it.toPay else null,
        )
    }.sortedByDescending { it.second }.map { it.first to it.second.format() }
    return Answer(
        "Your dues",
        lines = listOf("To receive" to view.balances.toReceive.format(), "To pay" to view.balances.toPay.format()) + lines,
        note = if (lines.isEmpty()) "Nobody owes you, and you owe nobody." else null,
    )
}

private fun balance(ask: Ask, view: LedgerView): Answer {
    val one = view.accounts.firstOrNull { it.account.id == ask.accountId }
    if (one != null) return Answer("In ${one.account.name}", one.balance.format())
    return Answer(
        "Available now", view.balances.availableNow.format(),
        lines = view.accounts.map { it.account.name to it.balance.format() } +
            ("After dues" to view.balances.afterDues.format()),
    )
}

private fun budget(ask: Ask, view: LedgerView): Answer {
    val category = ask.about?.let { categoryNamed(it, view.categories) }
    if (category != null) {
        val status = view.budgets.firstOrNull { it.category.id == category.id }
            ?: return Answer("${category.name} budget", "Not set", note = "Say “Set ${category.name} budget to 3000” to set one.")
        return Answer(
            if (status.isOver) "${category.name} is over budget by" else "Left for ${category.name} this month",
            (if (status.isOver) -status.left else status.left).format(),
            lines = listOf("Spent" to status.spent.format(), "Budget" to status.limit.format()),
        )
    }
    return Answer(
        "Budgets this month",
        lines = view.budgets.map {
            it.category.name to if (it.isOver) "${(-it.left).format()} over" else "${it.left.format()} left"
        },
        note = if (view.budgets.isEmpty()) "You have no budgets yet. Say “Set food budget to 3000” to set one." else null,
    )
}

private fun safe(ask: Ask, view: LedgerView): Answer {
    val safe = view.safe ?: return Answer(
        "Safe to spend", "Not known yet", note = "Set your salary day first. Say “My salary comes on the 5th”.",
    )
    val cost = ask.amount ?: return Answer(
        "Safe to spend", "${safe.perDay.format()} a day",
        lines = listOf("Left for ${dayCount(safe.days)}" to safe.left.format(), "Until" to formatDate(safe.payday)),
        note = "After what you owe and your repeating payments.",
    )
    val after = safe.copy(available = safe.available - cost)
    return Answer(
        if (after.left.isPositive) "${cost.format()} fits" else "${cost.format()} is more than you can spare",
        if (after.left.isPositive) "${after.perDay.format()} a day left" else "${(-after.left).format()} short",
        lines = listOf("Now" to "${safe.perDay.format()} a day", "Until" to formatDate(safe.payday)),
        note = "After what you owe and your repeating payments.",
    )
}

private fun biggest(ask: Ask, view: LedgerView): Answer {
    val scope = scope(ask, view)
    val period = period(ask, view)
    val found = spendingIn(view, scope, period.from, period.until).sortedByDescending { it.second }.take(5)
    val on = scope.name?.let { " on $it" }.orEmpty()
    return Answer(
        "Largest payments$on ${period.label}",
        found.firstOrNull()?.let { (item, amount) -> "${item.title}, ${amount.format()}" },
        note = if (found.isEmpty()) "Nothing was found$on ${period.label}." else null,
        entries = found.map { it.first },
    )
}

private fun where(ask: Ask, view: LedgerView): Answer {
    val period = period(ask, view)
    val by = view.balances.spentByCategory(view.start(period.from), view.start(period.until))
        .filterValues { it.isPositive }.entries.sortedByDescending { it.value }
    return Answer(
        "Where your money went ${period.label}",
        view.balances.spent(view.start(period.from), view.start(period.until)).format(),
        lines = by.map { (id, amount) ->
            (view.categories.firstOrNull { it.id == id }?.name ?: "No category") to amount.format()
        },
        note = if (by.isEmpty()) "Nothing was spent ${period.label}." else null,
    )
}

private fun last(ask: Ask, view: LedgerView): Answer {
    // "Haircut" must not be answered with something else from the same category.
    val thing = ask.about?.takeIf { categoryNamed(it, view.categories) == null }
    val scope = if (thing == null) scope(ask, view) else Scope(thing, null) { item, _ -> mentions(item, thing) }
    val name = scope.name ?: "Your last payment"
    val item = view.entries.firstOrNull { item ->
        item.kind != EntryKind.TRANSFER && item.splits.any { scope.fits(item, it) }
    } ?: return Answer(name, "Not found", note = "No saved entry mentions it.")
    val days = ChronoUnit.DAYS.between(item.date, view.today).toInt()
    return Answer(
        "Last time: ${item.title}",
        dayLabel(item.date, view.today),
        lines = listOf("Amount" to item.entry.amount.format()) + if (days > 1) listOf("That was" to "$days days ago") else emptyList(),
        entries = listOf(item),
    )
}
