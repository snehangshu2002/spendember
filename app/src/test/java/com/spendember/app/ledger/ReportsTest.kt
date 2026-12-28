package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FOOD = 901L
private const val TRAVEL = 902L

class ReportsTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 28)

    private val categories = listOf(Category(FOOD, "Food", "food"), Category(TRAVEL, "Travel", "travel"))

    private suspend fun post(
        account: Long?,
        amount: Long,
        at: String,
        vararg splits: CandidateSplit,
        direction: Direction = Direction.OUT,
    ): Long = writer.post(
        candidate(account, amount, direction, *splits).copy(occurredAt = LocalDateTime.parse(at).atZone(zone).toInstant()),
    ).id()

    private fun spend(amount: Long, category: Long? = null) = CandidateSplit(rs(amount), SplitType.EXPENSE, category)

    private fun report(kind: PeriodKind = PeriodKind.MONTH, start: String? = null, on: LocalDate = today) =
        reportFor(ledger.store.data.copy(categories = categories), ledger.balances(), kind, start?.let(YearMonth::parse), on, zone)

    private fun period(first: String, until: String, kind: PeriodKind = PeriodKind.SALARY) =
        Period(kind, LocalDate.parse(first), LocalDate.parse(until))

    @Test
    fun calendarMonth() {
        assertEquals(period("2026-12-01", "2027-01-01", PeriodKind.MONTH), periodOf(today, PeriodKind.MONTH, 28))
        // Without a salary day there are only months.
        assertEquals(period("2026-12-01", "2027-01-01", PeriodKind.MONTH), periodOf(today, PeriodKind.SALARY, null))
    }

    @Test
    fun salaryToSalaryStartsOnSalaryDay() {
        assertEquals(period("2026-12-28", "2027-01-28"), periodOf(today, PeriodKind.SALARY, 28))
        assertEquals(period("2026-11-28", "2026-12-28"), periodOf(today.minusDays(1), PeriodKind.SALARY, 28))
    }

    @Test
    fun salaryDay31ThroughFebruary() {
        fun of(date: String) = periodOf(LocalDate.parse(date), PeriodKind.SALARY, 31)
        assertEquals(period("2027-01-31", "2027-02-28"), of("2027-02-27"))
        assertEquals(period("2027-02-28", "2027-03-31"), of("2027-02-28"))
        // A leap year.
        assertEquals(period("2028-01-31", "2028-02-29"), of("2028-02-28"))
        assertEquals(period("2028-02-29", "2028-03-31"), of("2028-02-29"))
        assertEquals(period("2027-03-31", "2027-04-30"), of("2027-04-29"))
        // The same day the next salary is expected on.
        assertEquals(nextPayday(31, LocalDate.parse("2027-02-10")), of("2027-02-10").until)
    }

    @Test
    fun periodBeginsAtExactLocalMidnight() = runTest {
        val bank = ledger.account(10_000)
        post(bank, 1, "2026-11-30T23:59:59", spend(1))
        post(bank, 2, "2026-12-01T00:00", spend(2))
        post(bank, 4, "2026-12-31T23:59:59", spend(4))
        post(bank, 8, "2027-01-01T00:00", spend(8))

        assertEquals(rs(6), report().spent)
        assertEquals(rs(1), report().previous.spent)
    }

    @Test
    fun whatCountsAndWhatDoesNot() = runTest {
        val bank = ledger.account(100_000)
        val cash = ledger.account(100, "Cash", AccountKind.CASH)
        // A split over two categories, with a share lent to a friend.
        post(bank, 1_000, "2026-12-02T10:00", spend(300, FOOD), spend(200, TRAVEL), lent(500, "Amit"))
        // Refund.
        post(bank, 50, "2026-12-03T10:00", spend(50, FOOD), direction = Direction.IN)
        // A friend paid for me.
        post(null, 120, "2026-12-04T10:00", borrowed(120, "Rahul"))
        // Not spending: a transfer, a cash loan, a repayment either way.
        writer.postTransfer(
            TransferRequest(bank, cash, rs(400), LocalDateTime.parse("2026-12-05T10:00").atZone(zone).toInstant(), Source.MANUAL),
        ).id()
        post(cash, 700, "2026-12-05T11:00", borrowed(700, "Sima"), direction = Direction.IN)
        post(bank, 100, "2026-12-06T10:00", repayment(100, "Amit"), direction = Direction.IN)
        post(bank, 20, "2026-12-06T11:00", repayment(20, "Rahul"))
        // Unclear, both ways.
        post(bank, 75, "2026-12-07T10:00", CandidateSplit(rs(75), SplitType.UNCLEAR))
        post(bank, 30, "2026-12-07T11:00", CandidateSplit(rs(30), SplitType.UNCLEAR), direction = Direction.IN)
        // Deleted.
        writer.delete(post(bank, 999, "2026-12-08T10:00", spend(999, FOOD)))

        val report = report()

        assertEquals(rs(570), report.spent)
        assertEquals(ledger.balances().spent(report.period.from(zone), report.period.to(zone)), report.spent)
        assertEquals(listOf("Food" to rs(250), "Travel" to rs(200), "No category" to rs(120)), report.categories.map { it.name to it.amount })
        assertEquals(listOf(44, 35, 21), report.categories.map { it.share })
        assertEquals(report.spent, report.categories.map { it.amount }.total())
        assertEquals(rs(75), report.unclearOut)
        assertEquals(rs(30), report.unclearIn)

        report.categories.forEach { category ->
            val behind = entriesBehind(ledger.balances(), report.period, zone, category.categoryId)
            assertEquals(category.amount, behind.map { it.amount }.total())
        }
        assertEquals(listOf(rs(30), rs(75)), unclearBehind(ledger.balances(), report.period, zone).map { it.amount })
    }

    @Test
    fun aCategoryRefundedMoreThanSpentHasNoShare() = runTest {
        val bank = ledger.account(10_000)
        post(bank, 100, "2026-12-02T10:00", spend(100, FOOD))
        post(bank, 500, "2026-12-03T10:00", spend(500, TRAVEL), direction = Direction.IN)

        val report = report()

        assertEquals(rs(-400), report.spent)
        assertEquals(listOf(100, null), report.categories.map { it.share })
        assertEquals(rs(-500), report.categories.last().amount)
    }

    @Test
    fun noEntries() {
        val report = report()

        assertEquals(Money.ZERO, report.spent)
        assertTrue(report.categories.isEmpty())
        assertTrue(report.six.none { it.recorded })
        assertFalse(report.hasEarlier)
        assertFalse(report.hasLater)
        assertNull(report.change)
    }

    @Test
    fun periodsBeforeTheFirstEntryAreNotZeroMonths() = runTest {
        val bank = ledger.account(10_000)
        post(bank, 10, "2026-10-15T10:00", spend(10))

        val report = report()

        assertEquals(listOf(false, false, false, true, true, true), report.six.map { it.recorded })
        assertEquals("2026-07", report.six.first().period.start.toString())
        assertEquals(LocalDate.of(2026, 10, 15), report.firstEntryOn)
        assertTrue(report.hasEarlier)
        assertFalse(report(start = "2026-10").hasEarlier)
        assertFalse(report(start = "2026-10").previous.recorded)
        assertNull(report(start = "2026-10").change)
    }

    @Test
    fun changeAgainstThePeriodBefore() = runTest {
        val bank = ledger.account(10_000)
        post(bank, 200, "2026-10-15T10:00", spend(200))
        post(bank, 150, "2026-11-15T10:00", spend(150))
        post(bank, 40, "2026-12-15T10:00", spend(40))

        // The current month is not finished, so it is not measured.
        assertNull(report().change)
        assertEquals(rs(150), report().previous.spent)

        val november = report(start = "2026-11")
        assertEquals(Change(rs(-50), 25), november.change)
        assertEquals(1, november.back)
        assertTrue(november.hasLater)
    }

    @Test
    fun choosingDoesNotMoveTheSixAndTheFutureIsNotOffered() = runTest {
        val bank = ledger.account(10_000)
        post(bank, 10, "2025-01-15T10:00", spend(10))

        assertEquals(report().six.map { it.period }, report(start = "2026-07").six.map { it.period })
        assertEquals("2026-06", report(start = "2026-06").six.last().period.start.toString())
        assertEquals(0, report(start = "2027-03").back)
    }

    @Test
    fun salaryReportUsesItsOwnBoundaries() = runTest {
        writer.setSalaryDay(28)
        val bank = ledger.account(10_000)
        post(bank, 5, "2026-11-27T23:00", spend(5))
        post(bank, 7, "2026-11-28T00:00", spend(7))
        post(bank, 9, "2026-12-27T23:59", spend(9))

        val report = report(PeriodKind.SALARY, start = "2026-11")

        assertEquals(rs(16), report.spent)
        assertEquals(rs(5), report.previous.spent)
    }
}
