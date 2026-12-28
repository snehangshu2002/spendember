package com.spendember.app.report

import com.spendember.app.core.Money
import com.spendember.app.ledger.CategoryAmount
import com.spendember.app.ledger.Period
import com.spendember.app.ledger.PeriodKind
import com.spendember.app.ledger.PeriodSpent
import com.spendember.app.ledger.Report
import com.spendember.app.ui.formatDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The words of a report, the same on the screen and in the saved files. No Android code, so it can be tested.

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val SHORT_MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

enum class ReportFormat(val extension: String, val label: String, val mime: String) {
    CSV("csv", "CSV", "text/csv"),
    PDF("pdf", "PDF", "application/pdf"),
}

/** "December 2026", or "28 Nov to 27 Dec 2026" with the last day included. */
fun periodTitle(period: Period): String = when {
    period.kind == PeriodKind.MONTH -> MONTH.format(period.first)
    period.first.year == period.last.year -> "${DAY_MONTH.format(period.first)} to ${formatDate(period.last)}"
    else -> "${formatDate(period.first)} to ${formatDate(period.last)}"
}

/** Short enough to stand under a bar. */
fun barLabel(period: Period): String =
    if (period.kind == PeriodKind.MONTH) period.first.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH))
    else DAY_MONTH.format(period.first)

fun reportFileName(period: Period, format: ReportFormat): String {
    val days = if (period.kind == PeriodKind.MONTH) period.start.toString() else "${period.first}-to-${period.last}"
    return "spendember-$days.${format.extension}"
}

private fun shortTitle(period: Period) =
    if (period.kind == PeriodKind.MONTH) SHORT_MONTH.format(period.first) else periodTitle(period)

/** How the chosen period stands against the one before it. */
fun changeText(report: Report): String {
    val before = report.previous
    val name = periodTitle(before.period)
    val text = when {
        !report.chosen.recorded -> return "Nothing is recorded for this period."
        !before.recorded ->
            (if (report.chosen.current) "This period is not finished. " else "") +
                "Nothing is recorded for the period before, so there is nothing to compare."
        report.chosen.current -> "This period is not finished. So far ${report.spent.format()}. " +
            "The whole of $name was ${before.spent.format()}."
        else -> {
            val change = requireNotNull(report.change)
            val percent = change.percent?.let { " ($it%)" }.orEmpty()
            when {
                change.difference.isPositive -> "${change.difference.format()} more$percent than $name, which was ${before.spent.format()}."
                change.difference == Money.ZERO -> "The same as $name."
                else -> "${(-change.difference).format()} less$percent than $name, which was ${before.spent.format()}."
            }
        }
    }
    // A period that was only partly written down looks smaller than it was.
    val start = report.firstEntryOn
    val partly = before.recorded && start != null && start > before.period.first
    return if (partly) "$text Your records start on ${formatDate(start)}, so the period before is not complete." else text
}

/** The unclear money, always shown apart from spending: money out and money in when there are both. */
fun unclearLines(report: Report): List<Pair<String, Money>> {
    val out = report.unclearOut
    val into = report.unclearIn
    return when {
        out.isPositive && into.isPositive -> listOf("Unclear, money out" to out, "Unclear, money in" to into)
        out.isPositive -> listOf("Unclear, money out" to out)
        into.isPositive -> listOf("Unclear, money in" to into)
        else -> listOf("Unclear" to Money.ZERO)
    }
}

fun shareText(category: CategoryAmount): String = when (val share = category.share) {
    null -> "no share"
    0 -> "under 1%"
    else -> "$share%"
}

/** One period of the six, as text. */
fun periodAmount(item: PeriodSpent): String = if (item.recorded) item.spent.format() else "Nothing recorded"

/** A piece of the PDF. What it says is decided here; where it goes on the paper is ReportPdf's work. */
sealed interface PdfBlock {
    data class Title(val text: String) : PdfBlock
    data class Heading(val text: String) : PdfBlock
    data class Note(val text: String) : PdfBlock
    data class Line(val label: String, val amount: String, val strong: Boolean = false) : PdfBlock
}

fun pdfBlocks(report: Report, created: LocalDate): List<PdfBlock> = buildList {
    add(PdfBlock.Title("Spendember spending report"))
    add(PdfBlock.Note(periodTitle(report.period) + if (report.chosen.current) ", so far" else ""))
    add(PdfBlock.Note("Created ${formatDate(created)}"))
    add(PdfBlock.Line("Total spent", report.spent.format(), strong = true))
    add(PdfBlock.Note(changeText(report)))

    add(PdfBlock.Heading("Categories"))
    if (report.categories.isEmpty()) add(PdfBlock.Note("No spending in this period."))
    report.categories.forEach { add(PdfBlock.Line("${it.name} (${shareText(it)})", it.amount.format())) }

    add(PdfBlock.Heading("Unclear, not in the total"))
    unclearLines(report).forEach { (label, amount) -> add(PdfBlock.Line(label, amount.format())) }

    add(PdfBlock.Heading("Six periods"))
    report.six.forEach {
        add(PdfBlock.Line(shortTitle(it.period) + if (it.current) " (so far)" else "", periodAmount(it)))
    }
}
