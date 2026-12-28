package com.spendember.app.report

import com.spendember.app.core.Money
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.Period
import com.spendember.app.ledger.PeriodKind
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.reportFor
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportTextTest {
    private val today = LocalDate.of(2026, 12, 20)

    private fun at(date: String) = LocalDate.parse(date).atTime(LocalTime.NOON).toInstant(ZoneOffset.UTC)

    private fun data(vararg spent: Pair<String, Long>, type: SplitType = SplitType.EXPENSE) = LedgerSnapshot(
        entries = spent.mapIndexed { index, (date, rupees) ->
            Entry(
                id = index + 1L, accountId = 1, occurredAt = at(date), amount = Money.rupees(rupees), direction = Direction.OUT,
                source = Source.MANUAL, createdAt = at(date), updatedAt = at(date),
            )
        },
        splits = spent.mapIndexed { index, (_, rupees) ->
            Split(id = index + 1L, entryId = index + 1L, amount = Money.rupees(rupees), type = type, categoryId = 5)
        },
        categories = listOf(Category(5, "Food", "food")),
    )

    private fun report(data: LedgerSnapshot, start: String? = null) = reportFor(
        data, Balances(data), PeriodKind.MONTH, start?.let(YearMonth::parse), today, ZoneOffset.UTC,
    )

    @Test
    fun fileNames() {
        val month = Period(PeriodKind.MONTH, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1))
        val salary = Period(PeriodKind.SALARY, LocalDate.of(2026, 11, 28), LocalDate.of(2026, 12, 28))

        assertEquals("spendember-2026-12.csv", reportFileName(month, ReportFormat.CSV))
        assertEquals("spendember-2026-11-28-to-2026-12-27.pdf", reportFileName(salary, ReportFormat.PDF))
        assertEquals("December 2026", periodTitle(month))
        assertEquals("28 Nov to 27 Dec 2026", periodTitle(salary))
    }

    @Test
    fun anUnfinishedPeriodGetsNoPercentage() {
        val report = report(data("2026-11-05" to 1_000, "2026-12-05" to 100))

        assertEquals(
            "This period is not finished. So far ₹100. The whole of November 2026 was ₹1,000. " +
                "Your records start on 5 Nov 2026, so the period before is not complete.",
            changeText(report),
        )
    }

    @Test
    fun aFinishedPeriodSaysHowItChanged() {
        val data = data("2026-09-01" to 10, "2026-10-05" to 200, "2026-11-05" to 150)

        assertEquals("₹50 less (25%) than October 2026, which was ₹200.", changeText(report(data, "2026-11")))
        assertEquals("₹190 more (1900%) than September 2026, which was ₹10.", changeText(report(data, "2026-10")))
        assertEquals(
            "Nothing is recorded for the period before, so there is nothing to compare.",
            changeText(report(data, "2026-09")),
        )
        assertEquals("Nothing is recorded for this period.", changeText(report(data, "2026-08")))
    }

    @Test
    fun thePdfSaysWhatTheReportSays() {
        val report = report(data("2026-11-05" to 1_000, "2026-12-05" to 250))

        val blocks = pdfBlocks(report, today)
        val lines = blocks.filterIsInstance<PdfBlock.Line>().map { it.label to it.amount }

        assertEquals("Total spent" to report.spent.format(), lines.first())
        assertTrue("Food (100%)" to "₹250" in lines)
        assertTrue("Unclear" to "₹0" in lines)
        assertTrue("Dec 2026 (so far)" to "₹250" in lines)
        assertTrue("Nov 2026" to "₹1,000" in lines)
        assertTrue("Jul 2026" to "Nothing recorded" in lines)
        assertTrue(PdfBlock.Note("December 2026, so far") in blocks)
        assertTrue(PdfBlock.Note(changeText(report)) in blocks)
    }

    @Test
    fun unclearMoneyHasItsOwnLine() {
        val report = report(data("2026-12-05" to 80, type = SplitType.UNCLEAR))

        assertEquals(listOf("Unclear, money out" to Money.rupees(80)), unclearLines(report))
        assertEquals(Money.ZERO, report.spent)
    }
}
