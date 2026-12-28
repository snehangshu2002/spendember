package com.spendember.app.voice

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * A stretch of days. [until] is not part of it. A period that is still running is compared with the
 * same number of days of the one before, so that the 5th is not compared with a whole month.
 */
data class Period(
    val from: LocalDate,
    val until: LocalDate,
    /** Ends a sentence: "Spent on food [label]". */
    val label: String,
    val beforeFrom: LocalDate? = null,
    val beforeUntil: LocalDate? = null,
    val beforeLabel: String = "",
)

/** "this_month", "last_week", "days_7" or "month_10", as said on [today]. Null for anything else. */
fun periodNamed(key: String, today: LocalDate): Period? {
    val tomorrow = today.plusDays(1)
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val month = YearMonth.from(today)
    return when (key) {
        "today" -> Period(today, tomorrow, "today", today.minusDays(1), today, "Yesterday")
        "yesterday" -> Period(today.minusDays(1), today, "yesterday", today.minusDays(2), today.minusDays(1), "The day before")
        "this_week" -> Period(
            monday, monday.plusWeeks(1), "this week",
            monday.minusWeeks(1), tomorrow.minusWeeks(1), "Last week by the same day",
        )
        "last_week" -> Period(
            monday.minusWeeks(1), monday, "last week", monday.minusWeeks(2), monday.minusWeeks(1), "The week before",
        )
        "this_month" -> month.minusMonths(1).let { last ->
            // The 31st is compared with the whole of a shorter month.
            val sameDay = last.atDay(minOf(today.dayOfMonth, last.lengthOfMonth()))
            Period(month.atDay(1), month.plusMonths(1).atDay(1), "this month", last.atDay(1), sameDay.plusDays(1), "Last month by the same day")
        }
        "last_month" -> wholeMonth(month.minusMonths(1), "last month")
        "this_year" -> Period(LocalDate.of(today.year, 1, 1), LocalDate.of(today.year + 1, 1, 1), "this year")
        "last_year" -> Period(LocalDate.of(today.year - 1, 1, 1), LocalDate.of(today.year, 1, 1), "last year")
        "all" -> Period(LocalDate.of(2000, 1, 1), LocalDate.of(2200, 1, 1), "in all")
        else -> {
            val number = key.substringAfter('_', "").toIntOrNull() ?: return null
            when {
                key.startsWith("days_") && number in 1..3660 -> {
                    val from = tomorrow.minusDays(number.toLong())
                    Period(from, tomorrow, "in the last $number days", from.minusDays(number.toLong()), from, "The $number days before")
                }
                key.startsWith("month_") && number in 1..12 -> {
                    val year = if (number <= today.monthValue) today.year else today.year - 1
                    val name = Month.of(number).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                    wholeMonth(YearMonth.of(year, number), if (year == today.year) "in $name" else "in $name $year")
                }
                else -> null
            }
        }
    }
}

private fun wholeMonth(month: YearMonth, label: String) = Period(
    month.atDay(1), month.plusMonths(1).atDay(1), label,
    month.minusMonths(1).atDay(1), month.atDay(1), "The month before",
)
