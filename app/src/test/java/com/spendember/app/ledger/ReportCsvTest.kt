package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportCsvTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer
    private val january = Period(PeriodKind.MONTH, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1))

    private fun csv() = reportCsv(ledger.store.data, ledger.balances(), january, ZoneOffset.UTC)

    /** Reads RFC 4180 text back, so that quoting is checked the way a spreadsheet sees it. */
    private fun rows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val body = text.removePrefix("\uFEFF")
        while (i < body.length) {
            val c = body[i]
            when {
                quoted && c == '"' && body.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> { row.add(cell.toString()); cell.clear() }
                !quoted && c == '\r' && body.getOrNull(i + 1) == '\n' -> {
                    row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf(); i++
                }
                else -> cell.append(c)
            }
            i++
        }
        return rows
    }

    private fun column(name: String): List<String> {
        val rows = rows(csv())
        return rows.drop(1).map { it[rows[0].indexOf(name)] }
    }

    @Test
    fun startsWithTheMarkAndTheColumns() {
        assertEquals(
            "\uFEFFDate,Time,Account,Direction,Entry amount,Type,Category,Person,Part amount," +
                "Counted as spending,Payee,Note,Reference\r\n",
            csv(),
        )
    }

    @Test
    fun oneRowForEachPart() = runTest {
        val bank = ledger.account(10_000)
        writer.post(candidate(bank, 1_000, Direction.OUT, expense(400), lent(600, "Amit"))).id()

        assertEquals(
            listOf(
                listOf("2026-01-02", "00:00", "Bank", "Out", "1000.00", "Expense", "", "", "400.00", "400.00", "", "", ""),
                listOf("2026-01-02", "00:00", "Bank", "Out", "1000.00", "Lent", "", "Amit", "600.00", "0.00", "", "", ""),
            ),
            rows(csv()).drop(1),
        )
    }

    @Test
    fun quotesCommasQuotesAndLinesAndKeepsBengali() = runTest {
        val bank = ledger.account(10_000)
        writer.post(
            candidate(bank, 10, Direction.OUT, expense(10))
                .copy(payee = "Sen, \"Sweets\"", note = "দুধ ও মিষ্টি\nsecond line"),
        ).id()

        assertTrue(csv().contains("\"Sen, \"\"Sweets\"\"\""))
        assertEquals(listOf("Sen, \"Sweets\""), column("Payee"))
        assertEquals(listOf("দুধ ও মিষ্টি\nsecond line"), column("Note"))
    }

    @Test
    fun textThatLooksLikeAFormulaIsNotRun() = runTest {
        val bank = ledger.account(10_000)
        listOf("=1+1", "+91", "-x", "@SUM", "\tx", "\rx", "a=b").forEachIndexed { index, payee ->
            writer.post(candidate(bank, 10, Direction.OUT, expense(10), onDay = index + 1).copy(payee = payee)).id()
        }
        writer.post(candidate(bank, 5, Direction.IN, expense(5), onDay = 9)).id()

        assertEquals(listOf("'=1+1", "'+91", "'-x", "'@SUM", "'\tx", "'\rx", "a=b", ""), column("Payee"))
        // Amounts stay numbers, also the negative one of a refund.
        assertEquals("-5.00", column("Counted as spending").last())
    }

    @Test
    fun countedAsSpendingAddsUpToTheTotal() = runTest {
        val bank = ledger.account(10_000)
        val cash = ledger.account(100, "Cash", AccountKind.CASH)
        writer.post(candidate(bank, 1_000, Direction.OUT, expense(400), lent(600, "Amit"))).id()
        writer.post(candidate(bank, 150, Direction.IN, expense(150))).id()
        writer.post(candidate(null, 300, Direction.OUT, borrowed(300, "Rahul"))).id()
        writer.post(candidate(cash, 50, Direction.OUT)).id()
        writer.postTransfer(TransferRequest(bank, cash, rs(500), day(3), Source.MANUAL)).id()
        writer.delete(writer.post(candidate(bank, 77, Direction.OUT, expense(77))).id())
        // Outside the period.
        writer.post(candidate(bank, 88, Direction.OUT, expense(88), onDay = 60)).id()

        val counted = column("Counted as spending").map { Money(BigDecimal(it).movePointRight(2).longValueExact()) }.total()

        assertEquals(rs(550), counted)
        assertEquals(ledger.balances().spent(january.from(ZoneOffset.UTC), january.to(ZoneOffset.UTC)), counted)
        assertEquals(reportFor(ledger.store.data, ledger.balances(), PeriodKind.MONTH, null, LocalDate.of(2026, 1, 20), ZoneOffset.UTC).spent, counted)
        assertFalse(csv().contains("77.00"))
        assertFalse(csv().contains("88.00"))
        assertTrue("Paid by someone else" in column("Account"))
    }
}
