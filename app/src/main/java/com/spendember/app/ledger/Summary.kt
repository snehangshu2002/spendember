package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// The summary of the last finished week or month. Every figure is counted here. A language model may
// put them into words, and what it writes is refused when it holds a number that is not here.

data class Summary(
    /** Names the period, such as "week:2026-12-21". */
    val id: String,
    val title: String,
    val spent: Money,
    val spentBefore: Money,
    /** The categories most was spent on. */
    val top: List<Pair<String, Money>>,
    /** Plain sentences. The first says how much was spent. */
    val facts: List<String>,
    val tip: String?,
)

private const val MONTH_SHOWN_DAYS = 7

/** What to show today: last month in the first week of a month, otherwise last week. */
fun summaryFor(data: LedgerSnapshot, balances: Balances, today: LocalDate, zone: ZoneId): Summary? {
    val month = YearMonth.from(today)
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val candidates = buildList {
        if (today.dayOfMonth <= MONTH_SHOWN_DAYS) {
            val last = month.minusMonths(1)
            val name = last.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            add(Span("month:$last", name, "the month before", last.minusMonths(1).atDay(1), last.atDay(1), month.atDay(1)))
        }
        add(Span("week:${monday.minusWeeks(1)}", "Last week", "the week before", monday.minusWeeks(2), monday.minusWeeks(1), monday))
    }
    return candidates.filter { it.id !in data.summaries.closed }.firstNotNullOfOrNull { summary(data, balances, it, zone) }
}

private class Span(
    val id: String, val title: String, val beforeLabel: String,
    val before: LocalDate, val from: LocalDate, val until: LocalDate,
)

private fun summary(data: LedgerSnapshot, balances: Balances, span: Span, zone: ZoneId): Summary? {
    fun at(day: LocalDate) = day.atStartOfDay(zone).toInstant()
    val spent = balances.spent(at(span.from), at(span.until))
    if (!spent.isPositive) return null
    val before = balances.spent(at(span.before), at(span.from))
    val now = balances.spentByCategory(at(span.from), at(span.until))
    val earlier = balances.spentByCategory(at(span.before), at(span.from))
    fun name(id: Long?) = data.categories.firstOrNull { it.id == id }?.name
    val top = now.entries.filter { it.value.isPositive }.sortedByDescending { it.value }
        .mapNotNull { (id, amount) -> name(id)?.let { it to amount } }.take(3)
    val largest = balances.liveEntries.filter { it.occurredAt >= at(span.from) && it.occurredAt < at(span.until) }
        .map { entry -> entry to balances.splitsOf(entry.id).map { Balances.spending(entry, it) }.total() }
        .maxByOrNull { it.second }
    val rise = now.mapNotNull { (id, amount) -> name(id)?.let { it to amount - (earlier[id] ?: Money.ZERO) } }
        .maxByOrNull { it.second }?.takeIf { before.isPositive && it.second.isPositive }
    val inPeriod = if (span.id.startsWith("month")) "in ${span.title}" else "last week"

    val facts = buildList {
        add("You spent ${spent.format()} $inPeriod.")
        if (before.isPositive) {
            val more = spent - before
            add(
                when {
                    more.isPositive -> "That is ${more.format()} more than ${span.beforeLabel}."
                    more == Money.ZERO -> "That is the same as ${span.beforeLabel}."
                    else -> "That is ${(-more).format()} less than ${span.beforeLabel}."
                },
            )
        }
        if (top.isNotEmpty()) add("Most went to " + top.joinToString(", ") { (name, amount) -> "$name ${amount.format()}" } + ".")
        if (rise != null) add("${rise.first} rose the most, by ${rise.second.format()}.")
        val name = largest?.first?.let { nameOf(it) }
        if (name != null && largest.second.isPositive) add("The largest payment was $name, ${largest.second.format()}.")
    }
    val unsorted = now[null] ?: Money.ZERO
    val tip = when {
        balances.unclear.isNotEmpty() -> "Sort the entries that need review, so that the next summary is complete."
        unsorted.paise * 5 > spent.paise -> "${unsorted.format()} has no category. Adding one shows where it goes."
        rise != null && data.budgets.none { name(it.categoryId) == rise.first } ->
            "A budget for ${rise.first} would warn you before it rises again."
        data.salaryDay == null -> "Set your salary day to see what is safe to spend each day."
        else -> null
    }
    return Summary(span.id, span.title, spent, before, top, facts, tip)
}

const val SUMMARY_INSTRUCTIONS =
    "You write a short, friendly note to a person about their own spending. Use only the facts given. Copy every amount " +
        "exactly, and do not work out new ones. Write two or three plain English sentences, without a greeting, list, " +
        "heading or emoji. Do not blame."

private val NUMBER = Regex("""\p{Nd}[\p{Nd},.]*""")
private const val LONGEST_NOTE = 500

/** What a model wrote, or null when it cannot be trusted: another number, another language or too long. */
fun checkedSummary(written: String?, facts: List<String>): String? {
    val text = written?.replace(Regex("""[*_#`]"""), "")?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
    fun numbers(from: String) = NUMBER.findAll(from).map { it.value.trimEnd('.', ',').replace(",", "") }.toSet()
    val known = facts.flatMap { numbers(it) }.toSet()
    val foreign = text.any { it.isLetter() && it.code > 0x24F }
    return text.takeIf { it.isNotEmpty() && it.length <= LONGEST_NOTE && !foreign && known.containsAll(numbers(it)) }
}
