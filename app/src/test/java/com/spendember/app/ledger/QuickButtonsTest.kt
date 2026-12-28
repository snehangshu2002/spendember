package com.spendember.app.ledger

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickButtonsTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer

    private suspend fun buy(account: Long, name: String, amount: Long, onDay: Int, category: Long? = 1) = writer.post(
        candidate(account, amount, Direction.OUT, CandidateSplit(rs(amount), SplitType.EXPENSE, categoryId = category), onDay = onDay)
            .copy(payee = name),
    )

    private fun suggestions() = buttonSuggestions(ledger.store.data, ledger.balances(), day(31))

    @Test
    fun whatIsBoughtOftenIsSuggestedOnce() = runTest {
        val cash = ledger.account(5_000, "Cash", AccountKind.CASH)
        listOf(20L, 20L, 25L).forEachIndexed { i, price -> buy(cash, if (i == 1) "tea" else "Tea", price, i + 1) }
        listOf(100L, 150L, 210L).forEachIndexed { i, price -> buy(cash, "Fruit", price, i + 4) }
        repeat(2) { buy(cash, "Shirt", 700, it + 7) }
        buy(cash, "Tea", 20, 10)

        // The price of fruit is never the same, so it is asked.
        assertEquals(listOf("tea" to rs(20), "fruit" to null), suggestions().map { it.name.lowercase() to it.price })
        assertEquals(1L, suggestions().first().categoryId)
        assertEquals(cash, suggestions().first().accountId)

        writer.saveButton(suggestions().first())
        writer.hideSuggestion("FRUIT ")
        assertTrue(suggestions().isEmpty())
    }

    @Test
    fun buttonsKeepTheirPlaceAndCanBeMoved() = runTest {
        val tea = writer.saveButton(QuickButton(name = " Tea ", price = rs(10)))
        val bus = writer.saveButton(QuickButton(name = "Bus"))
        fun names() = ledger.store.data.buttons.sortedBy { it.position }.map { it.name }
        assertEquals(listOf("Tea", "Bus"), names())

        writer.moveButton(bus, earlier = true)
        writer.moveButton(bus, earlier = true)
        assertEquals(listOf("Bus", "Tea"), names())

        writer.saveButton(QuickButton(id = tea, name = "Tea", price = rs(12)))
        assertEquals(listOf("Bus", "Tea"), names())
        writer.deleteButton(bus)
        assertEquals(listOf("Tea"), names())
    }

    @Test
    fun aPayeeKeepsItsCategoryAndOthersFollowByUse() = runTest {
        val bank = ledger.account(5_000)
        val data = { ledger.store.data.copy(categories = (1L..4L).map { Category(it, "C$it", "") }) }
        repeat(3) { buy(bank, "Shop", 10, it + 1, category = 2) }
        buy(bank, "Cafe", 10, 5, category = 4)
        writer.post(candidate(bank, 50, Direction.OUT, onDay = 6).copy(payee = "cafe"))
        val unclear = ledger.balances().unclear.single()

        assertEquals(listOf(4L, 2L), likelyCategories(data(), ledger.balances(), unclear, 2).map { it.id })
        assertNull(usualCategory(ledger.balances(), "Nothing"))
    }

    // ---------- Summary ----------

    private val zone = ZoneOffset.UTC
    private val monday = LocalDate.of(2026, 3, 16)

    @Test
    fun theSummaryCountsTheLastWholeWeek() = runTest {
        val start = java.time.Instant.parse("2026-01-01T00:00:00Z")
        val cash = writer.saveAccount(Account(name = "Cash", kind = AccountKind.CASH, opening = rs(9_000), openingAt = start))
        suspend fun on(date: LocalDate, amount: Long) = writer.post(
            candidate(cash, amount, Direction.OUT, CandidateSplit(rs(amount), SplitType.EXPENSE, categoryId = 1))
                .copy(payee = "Thali", occurredAt = date.atTime(12, 0).toInstant(zone)),
        )
        on(monday.minusDays(8), 100) // the week before
        on(monday.minusDays(7), 200)
        on(monday.minusDays(1), 150)
        on(monday, 999) // this week is not over
        val data = ledger.store.data.copy(categories = listOf(Category(1, "Food", "")))

        val summary = summaryFor(data, Balances(data), monday, zone)
        assertNotNull(summary)
        assertEquals(rs(350), summary!!.spent)
        assertEquals(rs(100), summary.spentBefore)
        assertEquals("You spent ₹350 last week.", summary.facts[0])
        assertEquals("That is ₹250 more than the week before.", summary.facts[1])

        writer.closeSummary(summary.id)
        assertNull(summaryFor(data.copy(summaries = ledger.store.data.summaries), Balances(data), monday, zone))
    }

    @Test
    fun aSummaryWithANumberThatIsNotAFactIsRefused() {
        val facts = listOf("You spent ₹2,350 last week.", "That is ₹250 more than the week before.")
        assertEquals("You spent ₹2,350, ₹250 more than before.", checkedSummary("You spent ₹2,350, ₹250 more than before.", facts))
        assertEquals("You spent ₹2350.", checkedSummary("**You spent ₹2350.**", facts))
        assertNull(checkedSummary("You spent ₹2,300 last week.", facts))
        assertNull(checkedSummary("আপনি ₹2,350 খরচ করেছেন।", facts))
        assertNull(checkedSummary("আপনি ৯০০ টাকা", facts))
        assertNull(checkedSummary(null, facts))
        assertNull(checkedSummary(" ", facts))
    }
}
