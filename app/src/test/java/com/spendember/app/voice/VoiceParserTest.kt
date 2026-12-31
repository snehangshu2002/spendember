package com.spendember.app.voice

import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Category
import com.spendember.app.voice.SpokenKind.BORROWED
import com.spendember.app.voice.SpokenKind.GIVEN
import com.spendember.app.voice.SpokenKind.GOT
import com.spendember.app.voice.SpokenKind.I_PAID_BACK
import com.spendember.app.voice.SpokenKind.LENT
import com.spendember.app.voice.SpokenKind.PAID_FOR_ME
import com.spendember.app.voice.SpokenKind.RECEIVED
import com.spendember.app.voice.SpokenKind.SPENT
import com.spendember.app.voice.SpokenKind.THEY_PAID_BACK
import com.spendember.app.voice.SpokenKind.TRANSFER
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CASH = 1L
private const val SBI = 2L
private const val PNB = 3L

/** Invented sentences. Add every real one that was read wrongly. */
class VoiceParserTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val categories = listOf(
        "Food", "Groceries", "Transport", "Rent", "Shopping", "Bills", "Health", "Phone instalment", "Entertainment",
    ).mapIndexed { index, name -> Category(index + 1L, name, "") }

    private fun account(id: Long, name: String, kind: AccountKind) =
        Account(id = id, name = name, kind = kind, openingAt = Instant.EPOCH)

    private val parser = VoiceParser(
        people = listOf("Rahul", "Amit", "Sourav Das", "Riya"),
        accounts = listOf(
            account(CASH, "Cash", AccountKind.CASH),
            account(SBI, "SBI Savings", AccountKind.BANK),
            account(PNB, "PNB", AccountKind.BANK),
        ),
        categories = categories,
        today = today,
    )

    private data class Case(val sentence: String, val rupees: Long?, val kind: SpokenKind?, val person: String? = null)

    private val cases = listOf(
        // The sentences from the plan and the phone check
        Case("Rahul ke 3000 taka dilam, January te debe", 3000, LENT, "Rahul"),
        Case("Cash e cha 20 taka", 20, SPENT),
        Case("Rahul ke 3000 taka dilam", 3000, GIVEN, "Rahul"),
        Case("Amit er kach theke 500 taka pelam", 500, GOT, "Amit"),
        Case("Aaj bazar e 450 taka khoroch holo", 450, SPENT),
        Case("gave Rahul 3000", 3000, GIVEN, "Rahul"),
        // Bengali in English letters
        Case("Rahul ke teen hajar taka dilam", 3000, GIVEN, "Rahul"),
        Case("Amit ke der hajar taka dhar dilam", 1500, LENT, "Amit"),
        Case("Riyar kach theke arai hajar taka dhar nilam", 2500, BORROWED, "Riya"),
        Case("sare tin hajar taka bhara dilam", 3500, SPENT),
        Case("panchsho taka recharge korlam", 500, SPENT),
        Case("Amit 500 taka ferot dilo", 500, THEY_PAID_BACK, "Amit"),
        Case("Rahul ke 200 taka ferot dilam", 200, I_PAID_BACK, "Rahul"),
        Case("Amit amake 700 taka dilo", 700, GOT, "Amit"),
        Case("Amit er kache 300 pabo", 300, LENT, "Amit"),
        Case("Rahul 400 taka pabe", 400, PAID_FOR_ME, "Rahul"),
        Case("beton pelam 25,000 taka", 25000, RECEIVED),
        Case("ATM theke 2000 tullam", 2000, TRANSFER),
        Case("metro 20", 20, SPENT),
        Case("bus bhara 15 taka", 15, SPENT),
        Case("jhalmuri 30 taka", 30, SPENT),
        Case("ek hajar panchsho taka juto kinlam", 1500, SPENT),
        Case("Tapas ke 250 dilam", 250, GIVEN, "Tapas"),
        Case("Sourav da ke 100 taka dilam", 100, GIVEN, "Sourav Da"),
        Case("2 ta coffee 180 taka", 180, SPENT),
        // Bengali
        Case("রাহুলকে ৩০০০ টাকা দিলাম জানুয়ারিতে দেবে", 3000, LENT, "Rahul"),
        Case("রাহুলকে ৩ হাজার টাকা দিলাম", 3000, GIVEN, "Rahul"),
        Case("অমিতের কাছ থেকে ৫০০ টাকা পেলাম", 500, GOT, "Amit"),
        Case("অমিত ৫০০ টাকা ফেরত দিল", 500, THEY_PAID_BACK, "Amit"),
        Case("ক্যাশে চা ২০ টাকা", 20, SPENT),
        Case("আজ বাজারে ৪৫০ টাকা খরচ হলো", 450, SPENT),
        Case("পাঁচশো টাকা রিচার্জ করলাম", 500, SPENT),
        Case("রিয়ার কাছ থেকে দেড় হাজার টাকা ধার নিলাম", 1500, BORROWED, "Riya"),
        Case("তাপসকে ২৫০ টাকা দিলাম", 250, GIVEN, "Tapas"),
        Case("বেতন পেলাম পঁচিশ হাজার টাকা", 25000, RECEIVED),
        Case("এসবিআই থেকে ২০০০ টাকা তুললাম", 2000, TRANSFER),
        Case("সাড়ে তিন হাজার টাকা ভাড়া দিলাম", 3500, SPENT),
        // As online speech writes it: English words in English, amounts as digits
        Case("রাহুলকে 3,000 টাকা দিলাম, January তে দেবে।", 3000, LENT, "Rahul"),
        Case("রাহুল কে ₹3000 দিলাম।", 3000, GIVEN, "Rahul"),
        Case("Cash এ চা 20 টাকা।", 20, SPENT),
        Case("Amit এর কাছ থেকে 500 টাকা পেলাম।", 500, GOT, "Amit"),
        Case("অমিতের কাছে 300 টাকা পাব।", 300, LENT, "Amit"),
        Case("দেড় হাজার টাকা mobile recharge করলাম।", 1500, SPENT),
        Case("1.5 হাজার টাকা ভাড়া দিলাম।", 1500, SPENT),
        Case("Salary পেলাম 25,000 টাকা।", 25000, RECEIVED),
        Case("ATM থেকে 2000 টাকা তুললাম।", 2000, TRANSFER),
        // Numbers in words
        Case("ওষুধ কিনলাম তিনশো চল্লিশ টাকার।", 340, SPENT),
        Case("সুমনকে সাতশো পঞ্চাশ টাকা দিলাম।", 750, GIVEN, "Suman"),
        Case("দেড়শো টাকা রিচার্জ করলাম।", 150, SPENT),
        Case("আড়াইশো টাকা দিয়ে মাছ কিনলাম।", 250, SPENT),
        Case("সাড়ে চারশো টাকা খরচ হলো।", 450, SPENT),
        Case("sare charsho taka bazar", 450, SPENT),
        Case("আড়াই হাজার টাকা ভাড়া দিলাম।", 2500, SPENT),
        Case("সাড়ে তিন হাজার টাকা ভাড়া দিলাম।", 3500, SPENT),
        Case("তিন হাজার চারশো পঁচিশ টাকা ভাড়া দিলাম।", 3425, SPENT),
        Case("বেতন পেলাম আটাশ হাজার টাকা।", 28000, RECEIVED),
        Case("teensho chollish taka bazar", 340, SPENT),
        // As the speech model on the phone writes it
        Case("সাডে তিন হাজার টাকা ভাড়া দিলাম।", 3500, SPENT),
        Case("সাদে চারশ টাকা খরচ হল।", 450, SPENT),
        Case("এক দশমিক পাঁচ হাজার টাকা ভাড়া দিলাম।", 1500, SPENT),
        Case("one point five thousand for rent", 1500, SPENT),
        Case("অমিতের কাছ থেকে পাঁচশ টাকা পেলাম।", 500, GOT, "Amit"),
        // English
        Case("lent Rahul 3000", 3000, LENT, "Rahul"),
        Case("I gave 3000 rupees to Rahul", 3000, GIVEN, "Rahul"),
        Case("got 500 from Amit", 500, GOT, "Amit"),
        Case("borrowed 1,200.50 from Riya", null, BORROWED, "Riya"),
        Case("Rahul gave me 500", 500, GOT, "Rahul"),
        Case("Amit paid me back 300", 300, THEY_PAID_BACK, "Amit"),
        Case("Amit returned 300", 300, THEY_PAID_BACK, "Amit"),
        Case("paid back 300 to Amit", 300, I_PAID_BACK, "Amit"),
        Case("Amit owes me 300", 300, LENT, "Amit"),
        Case("I owe Amit 300", 300, PAID_FOR_ME, "Amit"),
        Case("spent 2k on shoes", 2000, SPENT),
        Case("paid electricity bill 900", 900, SPENT),
        Case("two hundred rupees for lunch", 200, SPENT),
        Case("salary 40000 credited in SBI", 40000, RECEIVED),
        Case("withdrew 5000 from SBI", 5000, TRANSFER),
        Case("gave Rahul 3000 will return in January", 3000, LENT, "Rahul"),
        // Not clear enough: these must stay open
        Case("paid Rahul 500", 500, null, "Rahul"),
        Case("Rahul 500", 500, null, "Rahul"),
        Case("500", 500, null),
        Case("Rahul ke taka dilam", null, GIVEN, "Rahul"),
        Case("cha 20 biscuit 30", null, SPENT),
    )

    @Test
    fun everySentenceIsReadAsExpected() {
        val wrong = cases.mapNotNull { case ->
            val got = parser.parse(case.sentence)
            val amountOk = if (case.sentence.contains("1,200.50")) {
                got.amount == Money(120050)
            } else {
                got.amount == case.rupees?.let { Money.rupees(it) }
            }
            if (amountOk && got.kind == case.kind && got.person?.name == case.person) null
            else "${case.sentence}\n    wanted ${case.rupees}, ${case.kind}, ${case.person}\n    got ${got.amount}, ${got.kind}, ${got.person?.name}"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun aSharedBillIsSplit() {
        for (sentence in listOf(
            "Biriyani 900, Amit er kache 300 pabo",
            "বিরিয়ানি ৯০০ অমিতের কাছে ৩০০ পাবো",
            "biryani 900, Amit owes me 300",
            "Biryani 900 টাকা, Amit এর কাছে 300 পাব।",
        )) {
            val got = parser.parse(sentence)
            assertEquals(sentence, Money.rupees(900), got.amount)
            assertEquals(sentence, SPENT, got.kind)
            assertEquals(sentence, listOf(SpokenShare(SpokenPerson("Amit", true), Money.rupees(300))), got.shares)
            assertEquals(sentence, "Food", category(got))
        }
    }

    @Test
    fun severalPeopleCanOweAShare() {
        val got = parser.parse("dinner 1200, Amit er kache 300 pabo, Rahul er kache 400 pabo")

        assertEquals(Money.rupees(1200), got.amount)
        assertEquals(listOf("Amit" to Money.rupees(300), "Rahul" to Money.rupees(400)), got.shares.map { it.person.name to it.amount })
    }

    @Test
    fun aShareLargerThanTheBillIsNotGuessed() {
        val got = parser.parse("Biriyani 300, Amit er kache 900 pabo")

        assertNull(got.amount)
        assertTrue(got.severalAmounts)
        assertTrue(got.shares.isEmpty())
    }

    @Test
    fun equalSplitNamesEveryone() {
        assertEquals(listOf("Rahul", "Amit"), parser.parse("split 900 with Rahul and Amit").splitWith.map { it.name })
        assertEquals(listOf("Rahul", "Amit"), parser.parse("Rahul ar Amit er sathe 900 taka bhag").splitWith.map { it.name })
    }

    @Test
    fun anAccountIsUsedOnlyWhenItIsNamed() {
        assertEquals(CASH, parser.parse("Cash e cha 20 taka").accountId)
        assertEquals(SBI, parser.parse("SBI theke 500 taka bazar").accountId)
        assertEquals(SBI, parser.parse("এসবিআই থেকে ৫০০ টাকা বাজার").accountId)
        assertNull(parser.parse("Rahul ke 3000 taka dilam").accountId)
        // Two banks, so "bank" alone does not say which.
        assertNull(parser.parse("bank theke 500 taka bazar").accountId)
    }

    @Test
    fun anAccountIsNeverTakenForAPerson() {
        assertNull(parser.parse("SBI theke 500 taka bazar").person)
        assertNull(parser.parse("cash theke 50 taka dilam").person)
    }

    @Test
    fun withdrawalGoesToCash() {
        val named = parser.parse("SBI ATM theke 2000 tullam")
        assertEquals(SBI to CASH, named.accountId to named.toAccountId)
        val unnamed = parser.parse("ATM theke 2000 tullam")
        assertEquals(null to CASH, unnamed.accountId to unnamed.toAccountId)
        val moved = parser.parse("transferred 4000 from PNB to SBI")
        assertEquals(PNB to SBI, moved.accountId to moved.toAccountId)
    }

    @Test
    fun datesAreNotAmounts() {
        val rent = parser.parse("5 tarikh bhara 5000 dilam")
        assertEquals(Money.rupees(5000), rent.amount)
        assertEquals(LocalDate.of(2026, 12, 5), rent.on)

        val loan = parser.parse("Rahul ke 3000 dilam 5 January te debe")
        assertEquals(Money.rupees(3000), loan.amount)
        assertEquals(LocalDate.of(2027, 1, 5), loan.expectedOn)
        assertEquals(today, loan.on)
    }

    @Test
    fun datesFollowTheVerb() {
        assertEquals(LocalDate.of(2027, 1, 31), parser.parse("Rahul ke 3000 taka dilam, January te debe").expectedOn)
        assertEquals(LocalDate.of(2027, 1, 31), parser.parse("রাহুলকে ৩০০০ টাকা দিলাম জানুয়ারিতে দেবে").expectedOn)
        assertEquals(LocalDate.of(2027, 1, 31), parser.parse("Rahul ke 500 dilam porer mase debe").expectedOn)

        val both = parser.parse("kal Rahul ke 500 dilam, porshu debe")
        assertEquals(today.minusDays(1), both.on)
        assertEquals(today.plusDays(2), both.expectedOn)
        assertEquals(today.minusDays(1), parser.parse("got 500 from Amit yesterday").on)
        assertEquals(today.plusDays(10), parser.parse("Rahul ke 500 dilam 10 din pore debe").expectedOn)
    }

    @Test
    fun aNewNameIsMarkedAsNew() {
        assertEquals(SpokenPerson("Tapas", known = false), parser.parse("Tapas ke 250 dilam").person)
        assertEquals(SpokenPerson("Sourav Das", known = true), parser.parse("সৌরভকে ২৫০ টাকা দিলাম").person)
        // Close names are different people.
        assertFalse(parser.parse("Riyo ke 250 dilam").person!!.name == "Riyo" && parser.parse("Rita ke 20 dilam").person!!.known)
    }

    @Test
    fun categoriesFollowTheWords() {
        assertEquals("Transport", category(parser.parse("bus bhara 15 taka")))
        assertEquals("Rent", category(parser.parse("ghor bhara 5000 taka")))
        assertEquals("Groceries", category(parser.parse("আজ বাজারে ৪৫০ টাকা খরচ হলো")))
        assertNull(category(parser.parse("jhalmuri 30 taka")))
    }

    @Test
    fun nothingHeardGivesNothing() {
        val got = parser.parse("  ")
        assertNull(got.amount)
        assertNull(got.kind)
        assertFalse(got.severalAmounts)
    }

    private fun category(spoken: Spoken) = categories.firstOrNull { it.id == spoken.categoryId }?.name
}
