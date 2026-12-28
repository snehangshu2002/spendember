package com.spendember.app.ledger

import com.spendember.app.core.Money
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlansTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer
    private val today = LocalDate.of(2026, 1, 20)

    private fun rent(start: LocalDate, every: Every = Every.MONTH) =
        Repeating(name = "Rent", amount = rs(5000), every = every, startOn = start)

    @Test
    fun the31stComesBackAfterAShortMonth() {
        val item = rent(LocalDate.of(2026, 1, 31))

        assertEquals(LocalDate.of(2026, 2, 28), item.after(LocalDate.of(2026, 1, 31)))
        assertEquals(LocalDate.of(2026, 3, 31), item.after(LocalDate.of(2026, 2, 28)))
    }

    @Test
    fun paydayIsAlwaysAfterToday() {
        assertEquals(LocalDate.of(2026, 1, 25), nextPayday(25, today))
        assertEquals(LocalDate.of(2026, 2, 20), nextPayday(20, today))
        assertEquals(LocalDate.of(2026, 2, 28), nextPayday(31, LocalDate.of(2026, 1, 31)))
    }

    @Test
    fun safeToSpendLeavesRoomForDebtsAndBills() = runTest {
        val bank = ledger.account(10_000)
        writer.post(candidate(bank, 1000, Direction.IN, borrowed(1000, "Amit")))
        writer.saveRepeating(rent(LocalDate.of(2026, 1, 28)))
        // After the salary, so it does not count.
        writer.saveRepeating(rent(LocalDate.of(2026, 2, 5)))
        writer.setSalaryDay(30)

        val safe = safeToSpend(ledger.store.data, ledger.balances(), today)!!

        assertEquals(10, safe.days)
        assertEquals(rs(5000), safe.left)
        assertEquals(rs(500), safe.perDay)
    }

    @Test
    fun nothingLeftIsZeroPerDayNotNegative() = runTest {
        ledger.account(100)
        writer.saveRepeating(rent(LocalDate.of(2026, 1, 21)))
        writer.setSalaryDay(30)

        val safe = safeToSpend(ledger.store.data, ledger.balances(), today)!!

        assertEquals(rs(-4900), safe.left)
        assertEquals(Money.ZERO, safe.perDay)
    }

    @Test
    fun noSalaryDayMeansNoFigure() = runTest {
        ledger.account(100)
        assertNull(safeToSpend(ledger.store.data, ledger.balances(), today))
    }

    @Test
    fun confirmingSavesOnceAndMovesOn() = runTest {
        val bank = ledger.account(10_000)
        val first = LocalDate.of(2026, 1, 5)
        val id = writer.saveRepeating(rent(first))

        val saved = writer.confirmRepeating(id, first, bank, day(19))
        val again = writer.confirmRepeating(id, first, bank, day(19))

        assertEquals(PostResult.Duplicate(saved.id()), again)
        assertEquals(rs(5000), ledger.balanceOf(bank))
        assertEquals(LocalDate.of(2026, 2, 5), ledger.store.data.repeating.single().nextOn)
        assertTrue(repeatsDue(ledger.store.data, today).isEmpty())
    }

    @Test
    fun aFailedConfirmKeepsTheSuggestion() = runTest {
        val first = LocalDate.of(2026, 1, 5)
        val id = writer.saveRepeating(rent(first))

        val result = writer.confirmRepeating(id, first, accountId = 999, at = day(19))

        assertEquals(PostResult.Rejected(LedgerError.ACCOUNT_NOT_FOUND), result)
        assertEquals(first, ledger.store.data.repeating.single().nextOn)
    }

    @Test
    fun missedMonthsAreSuggestedOneByOne() = runTest {
        val id = writer.saveRepeating(rent(LocalDate.of(2025, 12, 5)))

        assertNull(writer.skipRepeating(id, LocalDate.of(2025, 12, 5)))

        assertEquals(LocalDate.of(2026, 1, 5), repeatsDue(ledger.store.data, today).single().nextOn)
        assertEquals(LedgerError.REPEAT_NOT_DUE, writer.skipRepeating(id, LocalDate.of(2025, 12, 5)))
    }

    @Test
    fun budgetWarnsBeforeItIsUsedUp() {
        val food = Category(1, "Food", "")
        fun status(spent: Long) = BudgetStatus(food, rs(1000), rs(spent))

        assertEquals(false, status(799).isClose)
        assertEquals(true, status(800).isClose)
        assertEquals(false, status(1000).isOver)
        assertEquals(true, status(1001).isOver)
        // A refund larger than the spending.
        assertEquals(0, status(-50).percent)
    }

    @Test
    fun eachLateDueIsMentionedOnce() = runTest {
        val bank = ledger.account(10_000)
        val loan = lent(300, "Rahul").copy(expectedOn = LocalDate.of(2026, 1, 10))
        writer.post(candidate(bank, 300, Direction.OUT, loan))
        val data = ledger.store.data

        assertTrue(reminderFor(data, null, LocalDate.of(2026, 1, 10)).isEmpty)
        assertEquals(listOf("Rahul"), reminderFor(data, LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 11)).latePeople)
        assertTrue(reminderFor(data, LocalDate.of(2026, 1, 11), LocalDate.of(2026, 1, 12)).isEmpty)

        writer.post(candidate(bank, 300, Direction.IN, repayment(300, "Rahul"), onDay = 12))
        assertTrue(reminderFor(ledger.store.data, null, LocalDate.of(2026, 1, 20)).isEmpty)
    }

    @Test
    fun confirmedVoiceTransferIsAccepted() = runTest {
        val bank = ledger.account(1000)
        val cash = ledger.account(0, "Cash", AccountKind.CASH)
        val spoken = TransferRequest(bank, cash, rs(500), day(1), Source.VOICE)

        assertEquals(PostResult.Rejected(LedgerError.NOT_CONFIRMED), writer.postTransfer(spoken))
        assertTrue(writer.postTransfer(spoken.copy(userConfirmed = true)) is PostResult.Posted)
        assertEquals(rs(500), ledger.balanceOf(cash))
    }

    @Test
    fun withTheLockOnAReminderNamesNobody() {
        val reminder = Reminder(latePeople = listOf("Rahul", "Amit"), repeats = listOf("Rent"))

        assertEquals(
            listOf("Rahul is late paying you back", "Amit is late paying you back", "Rent is due"),
            reminderLines(reminder, hideNames = false),
        )
        assertEquals(
            listOf("2 people are late paying you back", "A repeating entry is due"),
            reminderLines(reminder, hideNames = true),
        )
        assertEquals(listOf("Someone is late paying you back"), reminderLines(Reminder(listOf("Rahul"), emptyList()), true))
    }
}
