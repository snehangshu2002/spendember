package com.spendember.app.ui

import com.spendember.app.core.Money
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Category
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun formatDate(date: LocalDate): String = DATE.format(date)

fun formatTime(at: Instant, zone: ZoneId): String = TIME.format(at.atZone(zone))

fun formatDateTime(at: Instant, zone: ZoneId): String =
    "${formatDate(at.atZone(zone).toLocalDate())}, ${formatTime(at, zone)}"

fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> DAY.format(date)
}

fun dayCount(days: Int): String = if (days == 1) "1 day" else "$days days"

/** The amount as it would be typed, so it can be put back into a text field. */
fun Money.asInput(): String =
    if (paise % 100 == 0L) (paise / 100).toString() else BigDecimal.valueOf(paise, 2).toPlainString()

fun accountKindLabel(kind: AccountKind): String = when (kind) {
    AccountKind.BANK -> "Bank"
    AccountKind.CASH -> "Cash"
    AccountKind.WALLET -> "Wallet"
}

