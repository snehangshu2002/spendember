package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// What was spent in a month or from one salary to the next. Every figure comes from Balances, so a
// report cannot disagree with Home. Plain Kotlin only, like the rest of this package.

enum class PeriodKind { MONTH, SALARY }

/** From [first] up to, not including, [until], both at local midnight. */
data class Period(val kind: PeriodKind, val first: LocalDate, val until: LocalDate) {
    /** The month it starts in, which names it among periods of its kind. */
    val start: YearMonth get() = YearMonth.from(first)
    val last: LocalDate get() = until.minusDays(1)

    fun from(zone: ZoneId): Instant = first.atStartOfDay(zone).toInstant()
    fun to(zone: ZoneId): Instant = until.atStartOfDay(zone).toInstant()
}

/** The period that starts in [month]. Without a salary day there are only calendar months. */
fun periodStarting(month: YearMonth, kind: PeriodKind, salaryDay: Int?): Period =
    if (kind == PeriodKind.SALARY && salaryDay != null) {
        Period(kind, salaryDate(salaryDay, month), salaryDate(salaryDay, month.plusMonths(1)))
    } else {
        Period(PeriodKind.MONTH, month.atDay(1), month.plusMonths(1).atDay(1))
    }

fun periodOf(date: LocalDate, kind: PeriodKind, salaryDay: Int?): Period {
    val month = YearMonth.from(date)
    val period = periodStarting(month, kind, salaryDay)
    // Before this month's salary, the period that began last month is still running.
    return if (date >= period.first) period else periodStarting(month.minusMonths(1), kind, salaryDay)
}

/** A category's spending. A null [categoryId] is what has no category. */
data class CategoryAmount(
    val categoryId: Long?,
    val name: String,
    val amount: Money,
    /** Percent of all categories that add to spending. Null when refunds are as large as the spending, or larger. */
    val share: Int?,
)

data class PeriodSpent(
    val period: Period,
    val spent: Money,
    /** False when the whole period is before the first entry: that is not a month without spending. */
    val recorded: Boolean,
    /** Not finished yet. */
    val current: Boolean,
)

/** A finished period against the one before it. [percent] is null when there is nothing to take it of. */
data class Change(val difference: Money, val percent: Long?)

data class Report(
    val chosen: PeriodSpent,
    val previous: PeriodSpent,
    /** Six periods, the oldest first. The chosen one is among them. */
    val six: List<PeriodSpent>,
    /** The largest first, then what has no category. */
    val categories: List<CategoryAmount>,
    /** Unclear money is never part of spending. */
    val unclearOut: Money,
    val unclearIn: Money,
    /** The day of the oldest entry. */
    val firstEntryOn: LocalDate?,
    /** How many periods the chosen one is before the current one. */
    val back: Int,
) {
    val period: Period get() = chosen.period
    val spent: Money get() = chosen.spent

    /** Null while the chosen period runs, because a part cannot fairly be measured against a whole. */
    val change: Change? = if (chosen.current || !chosen.recorded || !previous.recorded) {
        null
    } else {
        val difference = chosen.spent - previous.spent
        val percent = if (previous.spent.isPositive && chosen.spent >= Money.ZERO) {
            Math.multiplyExact(Math.abs(difference.paise), 100L) / previous.spent.paise
        } else {
            null
        }
        Change(difference, percent)
    }

    val hasEarlier: Boolean get() = firstEntryOn != null && firstEntryOn < period.first
    val hasLater: Boolean get() = back > 0
}

private const val PERIODS = 6

/** [start] chooses the period that begins in that month. Null, or a later month, means the current one. */
fun reportFor(
    data: LedgerSnapshot,
    balances: Balances,
    kind: PeriodKind,
    start: YearMonth?,
    today: LocalDate,
    zone: ZoneId,
): Report {
    val current = periodOf(today, kind, data.salaryDay)
    val back = if (start == null) 0 else ChronoUnit.MONTHS.between(start, current.start).toInt().coerceAtLeast(0)
    val firstEntry = balances.liveEntries.lastOrNull()?.occurredAt

    fun spentIn(periodsBack: Int): PeriodSpent {
        val period = periodStarting(current.start.minusMonths(periodsBack.toLong()), current.kind, data.salaryDay)
        return PeriodSpent(
            period = period,
            spent = balances.spent(period.from(zone), period.to(zone)),
            recorded = firstEntry != null && firstEntry < period.to(zone),
            current = periodsBack == 0,
        )
    }

    // In sixes counted from now, so that choosing a bar does not move the others.
    val newest = back / PERIODS * PERIODS
    val six = (newest + PERIODS - 1 downTo newest).map(::spentIn)
    val chosen = six[PERIODS - 1 - (back - newest)]
    val from = chosen.period.from(zone)
    val to = chosen.period.to(zone)
    val unclear = entriesIn(balances, from, to).flatMap { entry ->
        balances.splitsOf(entry.id).filter { it.type == SplitType.UNCLEAR }.map { entry.direction to it.amount }
    }

    return Report(
        chosen = chosen,
        previous = spentIn(back + 1),
        six = six,
        categories = categoriesIn(data, balances, from, to),
        unclearOut = unclear.filter { it.first == Direction.OUT }.map { it.second }.total(),
        unclearIn = unclear.filter { it.first == Direction.IN }.map { it.second }.total(),
        firstEntryOn = firstEntry?.atZone(zone)?.toLocalDate(),
        back = back,
    )
}

/** The entries of a period, the newest first. Deleted ones are left out. */
fun entriesIn(balances: Balances, from: Instant, to: Instant): List<Entry> =
    balances.liveEntries.filter { it.occurredAt >= from && it.occurredAt < to }

private fun categoriesIn(data: LedgerSnapshot, balances: Balances, from: Instant, to: Instant): List<CategoryAmount> {
    // A category with only loans or transfers has nothing to report. One that was refunded in full does.
    val used = entriesIn(balances, from, to).flatMap { entry ->
        balances.splitsOf(entry.id).filter { Balances.spending(entry, it) != Money.ZERO }.map { it.categoryId }
    }.toSet()
    val amounts = balances.spentByCategory(from, to).filterKeys { it in used }
    val whole = amounts.values.filter { it.isPositive }.total().paise
    return amounts.map { (id, amount) ->
        CategoryAmount(
            categoryId = id,
            name = if (id == null) "No category" else data.categories.firstOrNull { it.id == id }?.name ?: "Unknown category",
            amount = amount,
            // Rounded to the nearest percent.
            share = if (amount.isPositive) (Math.addExact(Math.multiplyExact(amount.paise, 200L), whole) / (whole * 2)).toInt() else null,
        )
    }.sortedWith(compareBy<CategoryAmount> { it.categoryId == null }.thenByDescending { it.amount }.thenBy { it.name })
}

/** An entry behind a figure, with how much of it is in that figure. */
data class ReportEntry(val entry: Entry, val amount: Money)

/** The entries that make up a category's spending. Their amounts add up to it. */
fun entriesBehind(balances: Balances, period: Period, zone: ZoneId, categoryId: Long?): List<ReportEntry> =
    entriesIn(balances, period.from(zone), period.to(zone)).mapNotNull { entry ->
        val parts = balances.splitsOf(entry.id)
            .filter { it.categoryId == categoryId }
            .map { Balances.spending(entry, it) }
            .filter { it != Money.ZERO }
        if (parts.isEmpty()) null else ReportEntry(entry, parts.total())
    }

/** The entries with unclear money, with that money only. */
fun unclearBehind(balances: Balances, period: Period, zone: ZoneId): List<ReportEntry> =
    entriesIn(balances, period.from(zone), period.to(zone)).mapNotNull { entry ->
        val parts = balances.splitsOf(entry.id).filter { it.type == SplitType.UNCLEAR }
        if (parts.isEmpty()) null else ReportEntry(entry, parts.map { it.amount }.total())
    }
