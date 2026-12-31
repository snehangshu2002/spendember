package com.spendember.app.widget

import com.spendember.app.core.Money
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.TestLedger
import com.spendember.app.ledger.candidate
import com.spendember.app.ledger.day
import com.spendember.app.ledger.expense
import com.spendember.app.ledger.lent
import com.spendember.app.ledger.rs
import java.time.LocalDate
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
            return writer.post(quickExpense(cash, rs(10), null, quickAddKey(7, "tea", next), day(1)))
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
    fun aLongNameIsCutButNeverItsPrice() {
        assertEquals("Tea ₹10", buttonLabel("Tea", rs(10), 12))
        assertEquals("Chick… ₹1,180", buttonLabel("Chicken biryani", rs(1_180), 13))
        assertEquals("Medicine…", buttonLabel("Medicine", null, 12))
    }

    @Test
    fun threeButtonsShareARowOnlyWhenTheyFit() {
        val short = listOf("Tea", "Bus", "Milk").map { QuickButton(name = it, price = rs(10)) }
        val room = { across: Int -> if (across == 3) 8 else 14 }
        assertEquals(3, buttonsAcross(short, room))
        assertEquals(2, buttonsAcross(short + QuickButton(name = "Chicken biryani", price = rs(180)), room))
        assertEquals(1, buttonsAcross(short.take(1), room))
    }

    @Test
    fun oneTapNeedsAPriceAndAnOpenAccount() = runTest {
        val cash = ledger.account(500, "Cash", AccountKind.CASH)
        val data = ledger.store.data
        assertTrue(savesAtOnce(QuickButton(name = "Tea", price = rs(10)), data))
        assertEquals(cash, accountOf(QuickButton(name = "Tea"), data)?.id)
        assertFalse(savesAtOnce(QuickButton(name = "Tea"), data))
        assertFalse(savesAtOnce(QuickButton(name = "Tea", price = rs(10), accountId = 99), data))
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
    fun aPersonIsLateOnceAnyOpenDueIsPastItsDate() = runTest {
        val bank = ledger.account(10_000)
        val expected = LocalDate.of(2026, 1, 10)
        writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul")))
        writer.post(candidate(bank, 700, Direction.OUT, lent(700, "Rahul").copy(expectedOn = expected)))
        writer.post(candidate(bank, 800, Direction.OUT, lent(800, "Amit")))

        fun late(today: LocalDate) = receivables(ledger.balances(), today).filter { it.late }.map { it.name }

        assertEquals(emptyList<String>(), late(expected))
        assertEquals(listOf("Rahul"), late(expected.plusDays(1)))
    }

    @Test
    fun textShrinksToItsWidthAndHeightButStaysReadable() {
        assertEquals(24f, fitSp("₹40,480", widthDp = 200f, maxSp = 24f, fontScale = 1f))
        val narrow = fitSp("₹3,07,454", widthDp = 100f, maxSp = 24f, fontScale = 1f)
        assertTrue(narrow in 10f..24f && narrow < 24f)
        val low = fitSp("₹40,480", widthDp = 200f, maxSp = 40f, fontScale = 1f, heightDp = 40f)
        assertEquals(40f, linesHeight(1f, low), 0.01f)
        assertEquals(10f, fitSp("₹40,480", widthDp = 200f, maxSp = 40f, fontScale = 1f, heightDp = 5f))
        // As large on the screen as 10 is without a large font setting.
        assertEquals(5f, fitSp("₹40,480", widthDp = 200f, maxSp = 40f, fontScale = 2f, heightDp = 5f))
    }

    @Test
    fun linesThatShareAHeightShrinkTogether() {
        assertEquals(1f, squeeze(48f, 1f, 15f, 13f))
        val shrink = squeeze(48f, 2f, 15f, 13f)
        assertEquals(48f, linesHeight(2f, 15f * shrink, 13f * shrink), 0.01f)
    }

    @Test
    fun aMicroLabelTakesItsShortWordsWhereThereIsLittleRoom() {
        val labels = listOf("Available now", "Balance")
        assertEquals("Available now", labelFor(labels, 126f, 1f))
        assertEquals("Balance", labelFor(labels, 58f, 1f))
        assertEquals("Balance", labelFor(labels, 126f, 2f))
        assertEquals("Balance", labelFor(labels, 10f, 1f))
        assertEquals(11f, labelSp("Balance", 126f, 1f))
        assertEquals(10f, labelSp("Balance", 10f, 1f))
        assertEquals(7.5f, labelSp("Balance", 126f, 2f))
    }

    @Test
    fun theLineOnMostSpentNamesOnlyWhatFits() {
        val top = listOf("Shopping" to rs(9_000), "Groceries" to rs(2_400))
        assertEquals("Most on Shopping ₹9,000, Groceries ₹2,400", mostLine(top, 300f, 1f))
        assertEquals("Most on Shopping ₹9,000", mostLine(top, 190f, 1f))
        assertNull(mostLine(top, 100f, 1f))
        assertNull(mostLine(emptyList(), 300f, 1f))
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

    @Test
    fun withTheLockOnAPrivateWidgetReadsNothing() {
        var read = false

        val content = widgetContent(lockOn = true, hiddenByLock = true) { read = true }

        assertEquals(WidgetContent.Locked, content)
        assertFalse(read)
    }

    @Test
    fun widgetsShowTheirFiguresWithTheLockOffAndQuickAddAlways() {
        assertEquals(WidgetContent.Shown(1), widgetContent(lockOn = false, hiddenByLock = true) { 1 })
        assertEquals(WidgetContent.Shown(2), widgetContent(lockOn = true, hiddenByLock = false) { 2 })
    }

    @Test
    fun withTheLockOnQuickAddKeepsButtonsAndUndoButSuggestsNoName() = runTest {
        val cash = ledger.account(500, "Cash", AccountKind.CASH)
        ledger.writer.saveButton(QuickButton(name = "Tea", price = rs(10)))
        repeat(5) {
            writer.post(candidate(cash, 20, Direction.OUT, expense(20), onDay = it + 1).copy(payee = "Rahul"))
        }
        val added = writer.post(quickExpense(cash, rs(10), null, "tap", day(6), "Tea")) as PostResult.Posted
        val data = ledger.store.data
        val open = quickAddModel(data, Balances(data), day(7), lockOn = false)
        val locked = quickAddModel(data, Balances(data), day(7), lockOn = true)

        assertEquals("Rahul", open.suggestion?.name)
        assertNull(locked.suggestion)
        assertEquals(open.buttons, locked.buttons)
        assertEquals(open.atOnce, locked.atOnce)
        assertEquals("Tea", locked.added[added.entryId])
    }
}
