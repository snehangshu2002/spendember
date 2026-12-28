package com.moneytrail.app.widget

import com.moneytrail.app.core.Money
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.Direction
import com.moneytrail.app.ledger.PostResult
import com.moneytrail.app.ledger.SplitType
import com.moneytrail.app.ledger.TestLedger
import com.moneytrail.app.ledger.candidate
import com.moneytrail.app.ledger.day
import com.moneytrail.app.ledger.expense
import com.moneytrail.app.ledger.lent
import com.moneytrail.app.ledger.rs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLogicTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer

    private fun type(vararg keys: String) = keys.fold("") { text, key -> padPress(text, key) }

    @Test
    fun numberPadAllowsOneDotAndTwoDecimals() {
        assertEquals("12.34", type("1", "2", ".", "3", "4", "5"))
        assertEquals("1.5", type("1", ".", ".", "5"))
        assertEquals("0.5", type(".", "5"))
    }

    @Test
    fun numberPadDropsLeadingZerosAndStopsAtNineDigits() {
        assertEquals("5", type("0", "0", "5"))
        assertEquals("123456789", type("1", "2", "3", "4", "5", "6", "7", "8", "9", "1"))
        assertEquals("123456789.5", padPress(padPress("123456789", "."), "5"))
    }

    @Test
    fun numberPadBackspaceAndTypingOverAFilledInAmount() {
        assertEquals("150", padPress("1500", BACKSPACE))
        assertEquals("", padPress("", BACKSPACE))
        assertEquals("150", padPress("1500", BACKSPACE, replace = true))
        assertEquals("7", padPress("1500", "7", replace = true))
    }

    @Test
    fun typedAmountNeedsANumber() {
        assertEquals(rs(5), typedAmount("5."))
        assertEquals(Money(550), typedAmount("5.5"))
        assertNull(typedAmount(""))
    }

    @Test
    fun doubleTapSavesOnceAndLaterTapsSaveAgain() = runTest {
        val cash = ledger.account(500, "Cash", AccountKind.CASH)
        var generation: Long? = null
        suspend fun tap(at: Long): PostResult {
            val next = tapGeneration(generation, at)
            generation = next
            return writer.post(cashExpense(cash, rs(10), null, quickAddKey(7, "tea", next), day(1)))
        }

        assertTrue(tap(10_000) is PostResult.Posted)
        assertTrue(tap(10_400) is PostResult.Duplicate)
        assertTrue(tap(11_499) is PostResult.Duplicate)
        assertTrue(tap(11_500) is PostResult.Posted)
        assertEquals(rs(480), ledger.balanceOf(cash))
    }

    @Test
    fun keysDifferByWidgetAndButton() {
        assertFalse(quickAddKey(1, "tea", 5) == quickAddKey(2, "tea", 5))
        assertFalse(quickAddKey(1, "tea", 5) == quickAddKey(1, "metro", 5))
        assertEquals(20_000L, tapGeneration(90_000, 20_000)) // the clock was moved back
    }

    @Test
    fun hiddenBalanceHasNoDigits() {
        val text = balanceText(rs(40_480), shown = false)

        assertFalse(text.any { it.isDigit() })
        assertEquals(rs(40_480).format(), balanceText(rs(40_480), shown = true))
    }

    @Test
    fun balanceShowsOnlyForAShortTime() {
        assertTrue(isShown(shownUntil = 1_000 + SHOW_MILLIS, now = 1_000))
        assertFalse(isShown(shownUntil = 1_000, now = 1_000))
        assertFalse(isShown(shownUntil = 0, now = 1_000))
        assertFalse(isShown(shownUntil = 1_000 + SHOW_MILLIS, now = 0))
    }

    @Test
    fun newestUnclearEntryIsChosen() = runTest {
        val bank = ledger.account(1_000)
        writer.post(candidate(bank, 10, Direction.OUT, onDay = 3))
        writer.post(candidate(bank, 20, Direction.OUT, onDay = 5))
        writer.post(candidate(bank, 30, Direction.OUT, onDay = 4))
        writer.post(candidate(bank, 40, Direction.OUT, expense(40), onDay = 6))

        assertEquals(rs(20), newestUnclear(ledger.balances())?.amount)
    }

    @Test
    fun categorisingKeepsTheEntryAndMakesItSpending() = runTest {
        val bank = ledger.account(1_000)
        writer.post(candidate(bank, 120, Direction.OUT).copy(payee = "Cafe", referenceNo = "R1", note = "n"))
        val entry = requireNotNull(newestUnclear(ledger.balances()))
        val splits = ledger.balances().splitsOf(entry.id)
        assertTrue(canCategorise(entry, splits))

        writer.edit(entry.id, asExpense(entry, splits.single(), categoryId = 1))

        val after = ledger.store.data.entries.single()
        assertEquals(entry.copy(updatedAt = after.updatedAt), after)
        assertEquals(SplitType.EXPENSE, ledger.store.data.splits.single().type)
        assertNull(newestUnclear(ledger.balances()))
    }

    @Test
    fun moneyInCannotBeCategorised() = runTest {
        val bank = ledger.account(1_000)
        writer.post(candidate(bank, 120, Direction.IN))
        val entry = requireNotNull(newestUnclear(ledger.balances()))

        assertFalse(canCategorise(entry, ledger.balances().splitsOf(entry.id)))
    }

    @Test
    fun duesAreLargestFirstAndAddedUpPerPerson() = runTest {
        val bank = ledger.account(10_000)
        writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul")))
        writer.post(candidate(bank, 800, Direction.OUT, lent(800, "Amit")))
        writer.post(candidate(bank, 700, Direction.OUT, lent(700, "Rahul")))

        val due = receivables(Balances(ledger.store.data))

        assertEquals(listOf("Rahul" to rs(1_200), "Amit" to rs(800)), due.map { it.name to it.amount })
    }

    @Test
    fun widgetsRefreshOnlyAfterARealChangeAndNeverFailTheWrite() = runTest {
        val bank = ledger.account(1_000)
        var refreshes = 0
        val refreshing = RefreshingLedgerWriter(writer) {
            refreshes++
            throw IllegalStateException("refresh failed")
        }
        val entry = candidate(bank, 10, Direction.OUT, expense(10), key = "k")

        assertTrue(refreshing.post(entry) is PostResult.Posted)
        assertTrue(refreshing.post(entry) is PostResult.Duplicate)
        assertTrue(refreshing.post(candidate(bank, 0, Direction.OUT)) is PostResult.Rejected)
        assertEquals(1, refreshes)
    }
}
