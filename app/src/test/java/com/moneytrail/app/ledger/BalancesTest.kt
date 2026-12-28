package com.moneytrail.app.ledger

import com.moneytrail.app.core.Money
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BalancesTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer

    @Test
    fun fiveWayRentSplit() = runTest {
        val bank = ledger.account(50_000)

        writer.post(
            candidate(
                bank, 10_000, Direction.OUT,
                expense(2_000),
                lent(2_000, "Amit"),
                lent(2_000, "Rahul"),
                lent(2_000, "Sima"),
                lent(2_000, "Tanu"),
            ),
        ).id()

        assertEquals(rs(40_000), ledger.balanceOf(bank))
        assertEquals(rs(2_000), ledger.spent())
        assertEquals(rs(8_000), ledger.balances().toReceive)
        assertEquals(rs(40_000), ledger.balances().availableNow)
        assertEquals(rs(48_000), ledger.balances().afterDues)
    }

    @Test
    fun dayOfCashGivesCorrectBalance() = runTest {
        val cash = ledger.account(2_000, "Cash", AccountKind.CASH)

        writer.post(candidate(cash, 50, Direction.OUT, expense(50))).id()
        writer.post(candidate(cash, 120, Direction.OUT, expense(120))).id()
        writer.post(candidate(cash, 300, Direction.OUT, expense(300))).id()
        writer.post(candidate(cash, 500, Direction.IN, CandidateSplit(rs(500), SplitType.INCOME))).id()

        assertEquals(rs(2_030), ledger.balanceOf(cash))
        assertEquals(rs(470), ledger.spent())
    }

    @Test
    fun friendPaidForMeCountsSpendWithoutBalanceChange() = runTest {
        val bank = ledger.account(1_000)

        writer.post(candidate(null, 300, Direction.OUT, borrowed(300, "Rahul"))).id()

        assertEquals(rs(1_000), ledger.balanceOf(bank))
        assertEquals(rs(300), ledger.spent())
        assertEquals(rs(300), ledger.balances().toPay)
        assertEquals(rs(700), ledger.balances().afterDues)
    }

    @Test
    fun cashLoanIsNotSpending() = runTest {
        val cash = ledger.account(100, "Cash", AccountKind.CASH)

        writer.post(candidate(cash, 500, Direction.IN, borrowed(500, "Rahul"))).id()

        assertEquals(rs(600), ledger.balanceOf(cash))
        assertEquals(Money.ZERO, ledger.spent())
        assertEquals(rs(500), ledger.balances().toPay)
        assertEquals(rs(100), ledger.balances().afterDues)
    }

    @Test
    fun refundReducesSpending() = runTest {
        val bank = ledger.account(1_000)

        writer.post(candidate(bank, 400, Direction.OUT, expense(400))).id()
        writer.post(candidate(bank, 150, Direction.IN, expense(150))).id()

        assertEquals(rs(250), ledger.spent())
        assertEquals(rs(750), ledger.balanceOf(bank))
    }

    @Test
    fun transferIsNotSpendingAndKeepsTotal() = runTest {
        val bank = ledger.account(5_000)
        val cash = ledger.account(100, "Cash", AccountKind.CASH)

        val out = writer.postTransfer(
            TransferRequest(bank, cash, rs(2_000), day(1), Source.MANUAL, idempotencyKey = "atm-1"),
        ).id()

        assertEquals(rs(3_000), ledger.balanceOf(bank))
        assertEquals(rs(2_100), ledger.balanceOf(cash))
        assertEquals(rs(5_100), ledger.balances().availableNow)
        assertEquals(Money.ZERO, ledger.spent())

        val sides = ledger.store.data.entries
        assertEquals(2, sides.size)
        assertEquals(1, sides.map { it.transferGroupId }.toSet().size)
        assertEquals("atm-1", sides.single { it.id == out }.idempotencyKey)
        assertNull(sides.single { it.id != out }.idempotencyKey)

        assertNull(writer.delete(out))
        assertEquals(rs(5_000), ledger.balanceOf(bank))
        assertEquals(rs(100), ledger.balanceOf(cash))
    }

    @Test
    fun deleteAndUndoRestoresTotals() = runTest {
        val bank = ledger.account(1_000)
        val id = writer.post(candidate(bank, 200, Direction.OUT, expense(200))).id()

        assertNull(writer.delete(id))
        assertEquals(rs(1_000), ledger.balanceOf(bank))
        assertEquals(Money.ZERO, ledger.spent())

        assertNull(writer.restore(id))
        assertEquals(rs(800), ledger.balanceOf(bank))
        assertEquals(rs(200), ledger.spent())
    }

    @Test
    fun entryBeforeOpeningIsHistoryOnly() = runTest {
        val bank = ledger.account(1_000)

        val id = writer.post(candidate(bank, 100, Direction.OUT, expense(100), onDay = -5)).id()

        assertEquals(rs(1_000), ledger.balanceOf(bank))
        assertEquals(listOf(id), ledger.balances().liveEntries.map { it.id })
        assertEquals(rs(100), ledger.spent())
    }
}
