package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Budgets, repeating entries, the salary day and late dues. Plain Kotlin only, like the rest of
// this package.

/** The most to spend on one category in a calendar month. */
data class Budget(val categoryId: Long, val limit: Money)

enum class Every { WEEK, MONTH, YEAR }

/** Spending that comes back, such as rent. It is only suggested: nothing is saved until confirmed. */
data class Repeating(
    val id: Long = 0,
    val name: String,
    val amount: Money,
    val categoryId: Long? = null,
    /** Null asks for the account each time. */
    val accountId: Long? = null,
    val every: Every,
    /** Every date is counted from this one, so "the 31st" comes back after a short month. */
    val startOn: LocalDate,
    /** The oldest date that is not confirmed or skipped yet. */
    val nextOn: LocalDate = startOn,
) {
    /** The first date after [date]. */
    fun after(date: LocalDate): LocalDate {
        var step = 0L
        while (true) {
            val on = when (every) {
                Every.WEEK -> startOn.plusWeeks(step)
                Every.MONTH -> startOn.plusMonths(step)
                Every.YEAR -> startOn.plusYears(step)
            }
            if (on > date) return on
            step++
        }
    }

    /** What is still to pay before [date], counting every date that was missed. */
    fun dueBefore(date: LocalDate): Money {
        var on = nextOn
        var sum = Money.ZERO
        while (on < date) {
            sum += amount
            on = after(on)
        }
        return sum
    }
}

data class BudgetStatus(val category: Category, val limit: Money, val spent: Money) {
    val left: Money get() = limit - spent
    val percent: Int get() = (spent.paise.coerceAtLeast(0) * 100 / limit.paise).coerceAtMost(999).toInt()
    val isOver: Boolean get() = spent > limit
    val isClose: Boolean get() = !isOver && percent >= CLOSE_PERCENT

    companion object {
        const val CLOSE_PERCENT = 80
    }
}

/** This calendar month's budgets, the most used first. */
fun budgetsOf(data: LedgerSnapshot, balances: Balances, today: LocalDate, zone: ZoneId): List<BudgetStatus> {
    if (data.budgets.isEmpty()) return emptyList()
    val month = today.withDayOfMonth(1)
    val spent = balances.spentByCategory(
        month.atStartOfDay(zone).toInstant(),
        month.plusMonths(1).atStartOfDay(zone).toInstant(),
    )
    return data.budgets.mapNotNull { budget ->
        val category = data.categories.firstOrNull { it.id == budget.categoryId } ?: return@mapNotNull null
        BudgetStatus(category, budget.limit, spent[category.id] ?: Money.ZERO)
    }.sortedByDescending { it.percent }
}

/** What can be spent each day so that the money lasts until the next salary. */
data class SafeToSpend(
    val available: Money,
    val toPay: Money,
    /** Repeating entries that fall before the next salary. */
    val upcoming: Money,
    val payday: LocalDate,
    /** Days to get through, today included. */
    val days: Int,
) {
    val left: Money get() = available - toPay - upcoming

    /** Whole rupees, rounded down. Zero when there is nothing left. */
    val perDay: Money get() = if (left.isPositive) Money(left.paise / days / 100 * 100) else Money.ZERO
}

/** The salary date in [month]. A day the month does not have means its last day. */
fun salaryDate(salaryDay: Int, month: YearMonth): LocalDate = month.atDay(minOf(salaryDay, month.lengthOfMonth()))

/** The next salary date after [today]. */
fun nextPayday(salaryDay: Int, today: LocalDate): LocalDate {
    val month = YearMonth.from(today)
    return salaryDate(salaryDay, month).takeIf { it > today } ?: salaryDate(salaryDay, month.plusMonths(1))
}

/** Null until a salary day is chosen. */
fun safeToSpend(data: LedgerSnapshot, balances: Balances, today: LocalDate): SafeToSpend? {
    val payday = nextPayday(data.salaryDay ?: return null, today)
    return SafeToSpend(
        available = balances.availableNow,
        toPay = balances.toPay,
        upcoming = data.repeating.map { it.dueBefore(payday) }.total(),
        payday = payday,
        days = ChronoUnit.DAYS.between(today, payday).toInt(),
    )
}

/** Repeating entries waiting to be confirmed, oldest first. */
fun repeatsDue(data: LedgerSnapshot, today: LocalDate): List<Repeating> =
    data.repeating.filter { it.nextOn <= today }.sortedWith(compareBy({ it.nextOn }, { it.id }))

fun DueStatus.isLate(today: LocalDate): Boolean =
    remaining.isPositive && due.expectedOn != null && due.expectedOn < today

/** Dues past their expected date, oldest first. */
fun lateDues(balances: Balances, today: LocalDate): List<DueStatus> =
    balances.dues.filter { it.isLate(today) }.sortedWith(compareBy({ it.due.expectedOn }, { it.due.id }))

/** What a daily reminder should mention. */
data class Reminder(val latePeople: List<String>, val repeats: List<String>) {
    val isEmpty: Boolean get() = latePeople.isEmpty() && repeats.isEmpty()
}

/** What a notification says, one line each. With [hideNames] it only counts. */
fun reminderLines(reminder: Reminder, hideNames: Boolean): List<String> {
    if (!hideNames) {
        return reminder.latePeople.map { "$it is late paying you back" } + reminder.repeats.map { "$it is due" }
    }
    val late = reminder.latePeople.size
    val repeats = reminder.repeats.size
    return listOfNotNull(
        when (late) {
            0 -> null
            1 -> "Someone is late paying you back"
            else -> "$late people are late paying you back"
        },
        when (repeats) {
            0 -> null
            1 -> "A repeating entry is due"
            else -> "$repeats repeating entries are due"
        },
    )
}

/**
 * What became late or due since [lastChecked], so that each thing is mentioned once.
 * Null means nothing was checked before.
 */
fun reminderFor(data: LedgerSnapshot, lastChecked: LocalDate?, today: LocalDate): Reminder = Reminder(
    latePeople = lateDues(Balances(data), today)
        .filter { it.due.direction == DueDirection.TO_RECEIVE }
        // A due expected on the day of the last check was not late yet.
        .filter { lastChecked == null || it.due.expectedOn!! >= lastChecked }
        .map { it.person.name }.distinct(),
    repeats = repeatsDue(data, today)
        .filter { lastChecked == null || it.nextOn > lastChecked }
        .map { it.name },
)
