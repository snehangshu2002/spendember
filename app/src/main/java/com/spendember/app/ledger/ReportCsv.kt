package com.spendember.app.ledger

import com.spendember.app.core.Money
import java.math.BigDecimal
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// The entries of a period for a spreadsheet, one row for each part. Plain Kotlin only.

private val COLUMNS = listOf(
    "Date", "Time", "Account", "Direction", "Entry amount", "Type", "Category", "Person", "Part amount",
    "Counted as spending", "Payee", "Note", "Reference",
)

private val CSV_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
private val CSV_TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** Tells spreadsheets that the file is UTF-8, so that Bengali and other letters come out right. */
private const val BOM = "\uFEFF"

/** "Counted as spending" adds up to [Balances.spent] of the same period. */
fun reportCsv(data: LedgerSnapshot, balances: Balances, period: Period, zone: ZoneId): String {
    val accounts = data.accounts.associateBy { it.id }
    val categories = data.categories.associateBy { it.id }
    val people = data.people.associateBy { it.id }
    val dues = data.dues.associateBy { it.id }
    // A repayment may name its person only through the dues it paid off.
    val settled = data.settlements.groupBy { it.repaymentSplitId }

    val rows = entriesIn(balances, period.from(zone), period.to(zone)).asReversed().flatMap { entry ->
        val at = entry.occurredAt.atZone(zone)
        balances.splitsOf(entry.id).map { split ->
            val who = (listOfNotNull(split.personId) + settled[split.id].orEmpty().mapNotNull { dues[it.dueId]?.personId })
                .distinct().mapNotNull { people[it]?.name }
            listOf(
                CSV_DATE.format(at),
                CSV_TIME.format(at),
                text(if (entry.accountId == null) "Paid by someone else" else accounts[entry.accountId]?.name.orEmpty()),
                if (entry.direction == Direction.IN) "In" else "Out",
                plain(entry.amount),
                split.type.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() },
                text(split.categoryId?.let { categories[it]?.name }.orEmpty()),
                text(who.joinToString(", ")),
                plain(split.amount),
                plain(Balances.spending(entry, split)),
                text(entry.payee.orEmpty()),
                text(listOfNotNull(entry.note, split.note).filter { it.isNotBlank() }.distinct().joinToString("; ")),
                text(entry.referenceNo.orEmpty()),
            )
        }
    }
    return (listOf(COLUMNS) + rows).joinToString("", prefix = BOM) { row -> row.joinToString(",", transform = ::quoted) + "\r\n" }
}

/** Plain digits with two decimals and a dot, which every spreadsheet reads as a number. */
private fun plain(amount: Money): String = BigDecimal.valueOf(amount.paise, 2).toPlainString()

/** Words someone typed or a bank sent. A spreadsheet would run one that starts like this as a formula. */
private fun text(value: String): String =
    if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value

private fun quoted(cell: String): String =
    if (cell.none { it == ',' || it == '"' || it == '\r' || it == '\n' }) cell else "\"" + cell.replace("\"", "\"\"") + "\""
