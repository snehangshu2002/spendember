package com.spendember.app.ui

import com.spendember.app.core.Money
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.TestLedger
import com.spendember.app.ledger.borrowed
import com.spendember.app.ledger.candidate
import com.spendember.app.ledger.lent
import com.spendember.app.ledger.rs
import com.spendember.app.ui.add.AddForm
import com.spendember.app.ui.add.FormRequest
import com.spendember.app.ui.add.buildRequest
import com.spendember.app.ui.add.initialForm
import com.spendember.app.ui.voice.Question
import com.spendember.app.ui.voice.cardNeedsUnlock
import com.spendember.app.ui.voice.newPeople
import com.spendember.app.ui.voice.questionsFor
import com.spendember.app.ui.voice.summaryOf
import com.spendember.app.ui.voice.voiceForm
import com.spendember.app.ui.voice.withLastAccount
import com.spendember.app.voice.VoiceParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** From a sentence to what is saved, with the real form and ledger rules. */
class VoiceFormTest {
    private val ledger = TestLedger()
    private val today = LocalDate.of(2026, 3, 10)
    private val now = Instant.parse("2026-03-10T09:30:00Z")
    private var bank = 0L
    private var cash = 0L

    private suspend fun accounts() {
        bank = ledger.account(10_000, "SBI")
        cash = ledger.account(1_000, "Cash", AccountKind.CASH)
    }

    private fun view() = buildLedgerView(
        ledger.store.data.copy(categories = listOf(Category(1, "Food", ""))), today, ZoneOffset.UTC,
    )

    private fun say(sentence: String): AddForm {
        val view = view()
        val parser = VoiceParser(view.data.people.map { it.name }, view.data.accounts, view.categories, today)
        return voiceForm(parser.parse(sentence), view, "voice:$sentence", now)
    }

    private suspend fun save(form: AddForm): PostResult = when (val request = buildRequest(form, view())) {
        is FormRequest.Post -> ledger.writer.post(request.candidate)
        is FormRequest.Move -> ledger.writer.postTransfer(request.transfer)
        is FormRequest.Invalid -> throw AssertionError(request.message)
    }

    private fun problem(form: AddForm) = (buildRequest(form, view()) as FormRequest.Invalid).message

    @Test
    fun theLastAccountIsFilledInButStillAsked() = runTest {
        accounts()
        assertNull("Nothing was saved yet", say("cha 20 taka").withLastAccount(view()).accountId)

        save(say("cha 20 taka").copy(accountId = bank))
        val said = say("Rahul ke 300 taka dilam")
        assertEquals(setOf(Question.ACCOUNT), questionsFor(said, view()))
        assertEquals(bank, said.withLastAccount(view()).accountId)
        assertEquals(bank, initialForm(view(), 0, 0, "in").accountId)
        // An account that was said stays, and a move is never guessed.
        assertEquals(cash, say("cash e cha 20 taka").withLastAccount(view()).accountId)
        assertNull(said.copy(kind = EntryKind.TRANSFER).withLastAccount(view()).accountId)
    }

    @Test
    fun anAccountThatWasNotSaidIsAsked() = runTest {
        accounts()
        val form = say("Rahul ke 3000 taka dilam")

        assertEquals(EntryKind.LENT, form.kind)
        assertEquals(setOf(Question.ACCOUNT), questionsFor(form, view()))
        assertEquals("Choose an account", problem(form))
        assertEquals(listOf("Rahul"), newPeople(form, view()))

        save(form.copy(accountId = bank))
        assertEquals(rs(7_000), ledger.balanceOf(bank))
        assertEquals(rs(3_000), ledger.balances().toReceive)
        assertEquals(Source.VOICE, ledger.store.data.entries.single().source)
    }

    @Test
    fun aSpokenAccountNeedsNoQuestion() = runTest {
        accounts()
        val form = say("Cash e cha 20 taka")

        assertTrue(questionsFor(form, view()).isEmpty())
        save(form)
        assertEquals(rs(980), ledger.balanceOf(cash))
    }

    @Test
    fun moneyReceivedClearsTheDueFirst() = runTest {
        accounts()
        ledger.writer.post(candidate(bank, 300, Direction.OUT, lent(300, "Amit")))
        val form = say("Amit er kach theke 300 pelam cash e")

        assertEquals(EntryKind.PAID_BACK, form.kind)
        assertTrue(questionsFor(form, view()).isEmpty())
        save(form)
        assertEquals(Money.ZERO, ledger.balances().toReceive)
    }

    @Test
    fun theLeftOverIsAskedAndThenSaved() = runTest {
        accounts()
        ledger.writer.post(candidate(bank, 300, Direction.OUT, lent(300, "Amit")))
        val form = say("Amit er kach theke 500 pelam cash e")

        assertEquals(setOf(Question.REST), questionsFor(form, view()))
        assertEquals("Choose what the other ₹200 was", problem(form))
        assertTrue(summaryOf(form, view()).lines.contains("Left over" to "₹200"))

        save(form.copy(restKind = EntryKind.BORROWED))
        assertEquals(Money.ZERO, ledger.balances().toReceive)
        assertEquals(rs(200), ledger.balances().toPay)
        assertEquals(rs(1_500), ledger.balanceOf(cash))
    }

    @Test
    fun aLeftOverThatWasReceivedOwesNothing() = runTest {
        accounts()
        ledger.writer.post(candidate(bank, 300, Direction.OUT, lent(300, "Amit")))

        save(say("Amit er kach theke 500 pelam cash e").copy(restKind = EntryKind.RECEIVED))

        assertEquals(Money.ZERO, ledger.balances().toPay)
        assertEquals(rs(1_500), ledger.balanceOf(cash))
    }

    @Test
    fun anEntryWithALeftOverOpensForEditing() = runTest {
        accounts()
        ledger.writer.post(candidate(bank, 300, Direction.OUT, lent(300, "Amit")))
        val saved = save(say("Amit er kach theke 500 pelam cash e").copy(restKind = EntryKind.BORROWED))
        val id = (saved as PostResult.Posted).entryId

        val form = initialForm(view(), id, 0, "in")

        assertNull(form.blocked)
        assertEquals(EntryKind.PAID_BACK to EntryKind.BORROWED, form.kind to form.restKind)
        val request = buildRequest(form.copy(amount = "400"), view()) as FormRequest.Post
        assertTrue(ledger.writer.edit(id, request.candidate) is PostResult.Posted)
        assertEquals(rs(100), ledger.balances().toPay)
        assertEquals(Money.ZERO, ledger.balances().toReceive)
    }

    @Test
    fun moneyFromSomeoneWhoOwesNothingIsAsked() = runTest {
        accounts()
        val form = say("Amit er kach theke 500 pelam cash e")

        assertNull(form.kind)
        assertEquals(setOf(Question.KIND), questionsFor(form, view()))
        assertEquals("Choose what kind of entry this is", problem(form))
    }

    @Test
    fun givingToSomeoneIOweRepaysThem() = runTest {
        accounts()
        ledger.writer.post(candidate(bank, 1_000, Direction.IN, borrowed(1_000, "Riya")))

        save(say("SBI theke Riya ke 400 dilam"))

        assertEquals(rs(600), ledger.balances().toPay)
        assertEquals(Money.ZERO, ledger.balances().toReceive)
    }

    @Test
    fun aSharedBillKeepsMyShareAsSpending() = runTest {
        accounts()
        val form = say("Biriyani 900, Amit er kache 300 pabo").copy(accountId = bank)

        // The view's category is not in the test store, and is not needed here.
        assertEquals(1L, form.parts.first().categoryId)
        save(form.copy(parts = form.parts.map { it.copy(categoryId = null) }))

        assertEquals(rs(600), ledger.spent())
        assertEquals(rs(300), ledger.balances().toReceive)
        assertEquals(rs(9_100), ledger.balanceOf(bank))
    }

    @Test
    fun aSpokenWithdrawalIsNotSpending() = runTest {
        accounts()
        save(say("SBI ATM theke 2000 tullam"))

        assertEquals(rs(8_000), ledger.balanceOf(bank))
        assertEquals(rs(3_000), ledger.balanceOf(cash))
        assertEquals(Money.ZERO, ledger.spent())
    }

    @Test
    fun theExpectedDateReachesTheDue() = runTest {
        accounts()
        save(say("SBI theke Rahul ke 500 dilam, 20 March e debe"))

        assertEquals(LocalDate.of(2026, 3, 20), ledger.store.data.dues.single().expectedOn)
    }

    @Test
    fun severalAmountsLeaveTheAmountOpen() = runTest {
        accounts()
        val form = say("cash e cha 20 biscuit 30")

        assertEquals("", form.amount)
        assertEquals(setOf(Question.AMOUNT), questionsFor(form, view()))
    }

    private fun needsUnlock(sentence: String): Boolean {
        val view = view()
        val parser = VoiceParser(view.data.people.map { it.name }, view.data.accounts, view.categories, today)
        return cardNeedsUnlock(parser.parse(sentence), say(sentence))
    }

    @Test
    fun aLockedAppAddsWithoutAskingWhenNothingSavedIsShown() = runTest {
        accounts()

        assertFalse(needsUnlock("cha 20 taka"))
        assertFalse(needsUnlock("I lent Rahul 500"))
    }

    @Test
    fun aLockedAppAsksBeforeACardThatDependsOnDues() = runTest {
        accounts()
        // The same answer with and without a due, so that asking tells nothing either.
        val before = needsUnlock("Rahul gave me 500")
        ledger.writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul")))

        assertTrue(before)
        assertTrue(needsUnlock("Rahul gave me 500"))
        assertTrue(cardNeedsUnlock(null, say("cha 20 taka").copy(kind = EntryKind.PAID_BACK)))
    }
}
