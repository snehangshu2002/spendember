package com.spendember.app.ui

import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.CandidateSplit
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.TestLedger
import com.spendember.app.ledger.candidate
import com.spendember.app.ledger.day
import com.spendember.app.ledger.id
import com.spendember.app.ledger.lent
import com.spendember.app.ledger.repayment
import com.spendember.app.ledger.rs
import com.spendember.app.ui.voice.Proposal
import com.spendember.app.ui.voice.answerTo
import com.spendember.app.ui.voice.proposalFor
import com.spendember.app.voice.Ask
import com.spendember.app.voice.Change
import com.spendember.app.voice.EditEntry
import com.spendember.app.voice.PutBudget
import com.spendember.app.voice.PutButton
import com.spendember.app.voice.RemoveEntry
import com.spendember.app.voice.Topic
import com.spendember.app.voice.Which
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswersTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer
    private var cash = 0L
    private var bank = 0L

    /** The day after everything below was bought. */
    private val today: LocalDate = day(10).atZone(ZoneOffset.UTC).toLocalDate()

    private fun view() = buildLedgerView(
        ledger.store.data.copy(categories = listOf(Category(1, "Food", ""), Category(2, "Transport", ""))), today, ZoneOffset.UTC,
    )

    private suspend fun buy(name: String, amount: Long, category: Long?, onDay: Int): Long = writer.post(
        candidate(cash, amount, Direction.OUT, CandidateSplit(rs(amount), SplitType.EXPENSE, categoryId = category), onDay = onDay)
            .copy(payee = name),
    ).id()

    private suspend fun start() {
        cash = ledger.account(5_000, "Cash", AccountKind.CASH)
        bank = ledger.account(9_000, "SBI")
        buy("Tea", 20, 1, onDay = 8)
        buy("Biryani", 180, 1, onDay = 9)
        buy("Bus", 40, 2, onDay = 9)
        buy("Tea", 25, 1, onDay = 10)
        writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul"), onDay = 9))
        writer.post(candidate(cash, 200, Direction.IN, repayment(200, "Rahul"), onDay = 10))
    }

    private fun ask(ask: Ask) = answerTo(ask, view())
    private suspend fun run(proposal: Proposal) = assertNull(requireNotNull(proposal.run)(writer))
    private fun propose(change: Change, chosen: Long? = null) = proposalFor(change, view(), chosen)

    @Test
    fun spendingByCategoryAndByThing() = runTest {
        start()
        val food = ask(Ask(Topic.SPENT, about = "khabare", period = "all"))
        assertEquals("Spent on Food in all", food.title)
        assertEquals("₹225", food.main)
        assertEquals(listOf("Tea", "Biryani", "Tea"), food.entries.map { it.title })
        assertEquals("₹45", ask(Ask(Topic.SPENT, about = "tea", period = "all")).main)
        assertEquals("Spent on Food in all", ask(Ask(Topic.SPENT, about = "খাবারে অনেক উড়িয়েছি", period = "all")).title)
        // Lent money is not spending.
        assertEquals("₹265", ask(Ask(Topic.SPENT, period = "all")).main)
        assertEquals("₹25", ask(Ask(Topic.SPENT, period = "today")).main)
        assertEquals("₹0", ask(Ask(Topic.SPENT, about = "shoes", period = "all")).main)
    }

    @Test
    fun duesBalanceAndTheLastTime() = runTest {
        start()
        val rahul = ask(Ask(Topic.DUES, person = "Rahul"))
        assertEquals("Rahul owes you", rahul.title)
        assertEquals("₹300", rahul.main)
        assertEquals("₹8,500", ask(Ask(Topic.BALANCE, accountId = bank)).main)
        assertEquals("Yesterday", ask(Ask(Topic.LAST, about = "biriyani")).main)
        assertEquals("Today", ask(Ask(Topic.LAST, about = "cha")).main)
        assertEquals("Not found", ask(Ask(Topic.LAST, about = "haircut")).main)
        assertEquals("Biryani, ₹180", ask(Ask(Topic.BIGGEST, period = "all")).main)
        assertEquals(listOf("Food" to "₹225", "Transport" to "₹40"), ask(Ask(Topic.WHERE, period = "all")).lines)
    }

    @Test
    fun theNewestMatchIsOfferedAndAnotherCanBePicked() = runTest {
        start()
        val change = RemoveEntry(Which("tea"))
        val first = propose(change)
        assertEquals(2, first.options.size)
        assertEquals("₹25", first.before.toMap()["Amount"])

        val older = first.options.last().entry.id
        run(propose(change, chosen = older))
        assertEquals(listOf(rs(25)), view().entries.filter { it.title == "Tea" }.map { it.entry.amount })
    }

    @Test
    fun anEditChangesOnlyWhatWasSaid() = runTest {
        start()
        run(propose(EditEntry(Which("biryani"), amount = rs(190))))
        run(propose(EditEntry(Which("biryani"), accountId = bank)))
        val entry = view().entries.single { it.title == "Biryani" }
        assertEquals(rs(190), entry.entry.amount)
        assertEquals("SBI", entry.accountName)
        assertEquals(1L, entry.splits.single().categoryId)
        assertEquals(today.minusDays(1), entry.date)
    }

    @Test
    fun whatCannotBeDoneIsSaidAndNeverRun() = runTest {
        start()
        listOf(
            RemoveEntry(Which("shoes")),
            EditEntry(Which("biryani"), amount = rs(180)),
            EditEntry(Which("Rahul", amount = rs(500)), categoryId = 1),
            PutBudget(null, rs(100)),
            PutBudget(1, null),
        ).forEach {
            val proposal = propose(it)
            assertNotNull(it.toString(), proposal.problem)
            assertNull(it.toString(), proposal.run)
        }
        // Part of this loan is paid back, so the ledger refuses.
        val loan = propose(RemoveEntry(Which("Rahul", amount = rs(500))))
        assertNotNull(requireNotNull(loan.run)(writer))
    }

    @Test
    fun aSpokenButtonKeepsWhatItAlreadyHad() = runTest {
        start()
        writer.saveButton(QuickButton(name = "Lunch", price = rs(80), categoryId = 1, accountId = bank))
        run(propose(PutButton("Lunch", rs(90))))
        val button = ledger.store.data.buttons.single()
        assertEquals(rs(90), button.price)
        assertEquals(bank, button.accountId)
        assertTrue(writer.post(candidate(cash, 1, Direction.OUT)) is PostResult.Posted)
    }
}
