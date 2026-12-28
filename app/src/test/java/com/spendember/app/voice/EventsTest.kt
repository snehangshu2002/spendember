package com.spendember.app.voice

import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Category
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The answers are what Gemma 4 E2B really wrote on a phone, mistakes included. */
class EventsTest {
    private val parser = VoiceParser(
        people = listOf("Rahul", "Amit", "Sourav Das", "Riya"),
        accounts = listOf(
            Account(id = 1, name = "Cash", kind = AccountKind.CASH, openingAt = Instant.EPOCH),
            Account(id = 2, name = "SBI Savings", kind = AccountKind.BANK, openingAt = Instant.EPOCH),
        ),
        categories = listOf(Category(1, "Food", ""), Category(2, "Transport", ""), Category(3, "Bills", "")),
        today = LocalDate.of(2026, 12, 28),
    )

    private class Case(val sentence: String, val answer: String, val wanted: String)

    private val cases = listOf(
        Case(
            "canteenএ আজ 50 টাকা খরচ হলো। অয়নকে 50 টাকা দিয়েছে।",
            "canteenএ আজ 50 টাকা খরচ হলো | spent | -\nঅয়নকে 50 টাকা দিয়েছে | gave | অয়ন",
            "50 SPENT;50 GIVEN Ayan",
        ),
        Case(
            "canteenএ আজ 50 টাকা খরচ হলো। অয়নকে 50 টাকা দিয়েছি।",
            "canteenএ আজ 50 টাকা খরচ হলো | spent | -\nঅয়নকে 50 টাকা দিয়েছি | gave | অয়ন",
            "50 SPENT;50 GIVEN Ayan",
        ),
        Case(
            "Rahul ke 3000 taka dilam, January te debe",
            "Rahul ke 3000 taka dilam | gave | Rahul",
            "3000 LENT Rahul",
        ),
        Case(
            "রাহুলকে 3000 টাকা দিলাম, January তে দেবে।",
            "rahulke 3000 taka dilam | gave | রাহুল",
            "3000 LENT Rahul",
        ),
        Case(
            "Biriyani 900, Amit er kache 300 pabo",
            "Biriyani 900 | spent | -\nAmit er kache 300 pabo | owes_me | Amit",
            "900 SPENT +Amit 300",
        ),
        Case(
            "বিরিয়ানি 900, অমিতের কাছে 300 পাবো।",
            "বিরিয়ানি 900 | spent | -\nঅমিতের কাছে 300 পাবো | owes_me | অমিত",
            "900 SPENT +Amit 300",
        ),
        Case(
            "Cash এ চা 20 টাকা।",
            "চা 20 টাকা | spent | -",
            "20 SPENT",
        ),
        Case(
            "বাজারে 450 টাকা খরচ হলো আর auto তে 30 টাকা।",
            "বাজারে 450 টাকা খরচ হলো | spent | -\nauto তে 30 টাকা | spent | -",
            "450 SPENT;30 SPENT",
        ),
        Case(
            "অমিত আমাকে 700 টাকা দিল।",
            "Amit ke 700 taka dilo | got | Amit",
            "700 GOT Amit",
        ),
        Case(
            "অমিত 500 টাকা ফেরত দিয়েছে।",
            "অমিত 500 টাকা ফেরত দিয়েছে | returned_to_me | অমিত",
            "500 THEY_PAID_BACK Amit",
        ),
        Case(
            "রাহুলকে 200 টাকা ফেরত দিলাম।",
            "রাহুলকে 200 টাকা ফেরত দিলাম | i_returned | রাহুল",
            "200 I_PAID_BACK Rahul",
        ),
        Case(
            "সৌরভের কাছ থেকে 2500 টাকা ধার নিলাম।",
            "সৌরভের কাছ থেকে 2500 টাকা ধার নিলাম | borrowed | সৌরভ",
            "2500 BORROWED Sourav Das",
        ),
        Case(
            "salary ঢুকেছে 25000 টাকা।",
            "salary ঢুকেছে 25000 টাকা | income | -",
            "25000 RECEIVED",
        ),
        Case(
            "ATM থেকে 2000 টাকা তুললাম।",
            "ATM থেকে 2000 টাকা তুললাম | transfer | -",
            "2000 TRANSFER",
        ),
        Case(
            "রাহুল 400 টাকা পাবে, lunch ও দিয়েছিল।",
            "rahul 400 টাকা পাবে | owes_me | রাহুল",
            "400 PAID_FOR_ME Rahul",
        ),
        Case(
            "Lunch 120, chai 10, metro 25",
            "Lunch 120 | spent | -\nchai 10 | spent | -\nmetro 25 | spent | -",
            "120 SPENT;10 SPENT;25 SPENT",
        ),
        Case(
            "সকালে চা 10 টাকা, দুপুরে thali 80 টাকা, রিয়াকে 100 টাকা ধার দিলাম।",
            "চা 10 টাকা | spent | -\nরিয়াকে 100 টাকা ধার দিলাম | lent | রিয়া",
            "10 SPENT;80 SPENT;100 LENT Riya",
        ),
        Case(
            "ওষুধ কিনলাম 340 টাকার।",
            "ওষুধ কিনলাম 340 টাকার | spent | -",
            "340 SPENT",
        ),
        Case(
            "কাল recharge করেছি 299 টাকা।",
            "recharge 299 টাকা | spent | -",
            "299 SPENT",
        ),
        Case(
            "Amit gave me 500 and I paid 200 for petrol",
            "Amit gave me 500 | got | Amit\nI paid 200 for petrol | spent | -",
            "500 GOT Amit;200 SPENT",
        ),
        Case(
            "রাহুলকে কিছু টাকা দিলাম।",
            "rahulke kichu taka dilam | gave | রাহুল",
            "null GIVEN Rahul",
        ),
        Case(
            "আজ খুব গরম ছিল।",
            "none",
            "null null",
        ),
        Case(
            "দোকানে 60 টাকা দিলাম, আর সুমনকে 60 টাকা ধার দিয়েছি।",
            "দোকানে 60 টাকা দিলাম | gave | -\nসুমনকে 60 টাকা ধার দিয়েছি | lent | সুমন",
            "60 SPENT;60 LENT Suman",
        ),
        Case(
            "petrol ভরলাম 500 টাকার, পরে মায়ের কাছ থেকে 1000 টাকা পেলাম।",
            "petrol ভরলাম 500 টাকার | spent | -\nmayer কাছ থেকে 1000 টাকা পেলাম | got | -",
            "500 SPENT;1000 GOT Ma",
        ),
        Case(
            "Zomato তে 350 টাকা গেল।",
            "Zomato তে 350 টাকা গেল | spent | -",
            "350 SPENT",
        ),
        Case(
            "বাবাকে 2000 টাকা পাঠালাম SBI থেকে।",
            "বাবাকে 2000 টাকা পাঠালাম SBI থেকে | transfer | -",
            "2000 GIVEN Baba",
        ),
        Case(
            "সুমন আমার কাছে 150 টাকা পাবে।",
            "সুমন আমার কাছে 150 টাকা পাবে | owes_me | সুমন",
            "150 PAID_FOR_ME Suman",
        ),
        Case(
            "বাড়ি ভাড়া 6000 টাকা দিয়ে দিলাম আর electric bill 850।",
            "বাড়ি ভাড়া 6000 টাকা দিয়ে দিলাম | spent | -\nelectric bill 850 | spent | -",
            "6000 SPENT;850 SPENT",
        ),
        Case(
            "Riya ke 250 dilam, o kal ferot debe",
            "Riya ke 250 dilam | gave | Riya\no kal ferot debe | returned_to_me | Riya",
            "250 LENT Riya",
        ),
        Case(
            "দুধ 30, ডিম 42, bread 45 টাকা, cash দিয়ে।",
            "দুধ 30 টাকা | spent | -\nডিম 42 টাকা | spent | -\nbread 45 টাকা | spent | -\ncash দিয়ে | spent | -",
            "30 SPENT;42 SPENT;45 SPENT",
        ),
        Case(
            "আজ তিন হাজার টাকা ব্যাংকে জমা দিলাম।",
            "আজ তিন হাজার টাকা ব্যাংকে জমা দিলাম | transfer | -",
            "3000 TRANSFER",
        ),
        Case(
            "friend এর birthday তে 700 টাকার gift কিনেছি।",
            "friend এর birthday তে 700 টাকার gift কিনেছি | spent | -",
            "700 SPENT",
        ),
    )

    @Test
    fun theModelCannotAddOrLeaveOutMoney() {
        val note = "বাজারে 450 টাকা খরচ হলো আর auto তে 30 টাকা।"
        val wanted = "450 SPENT;30 SPENT"
        for (answer in listOf("$note | spent | -", "480 taka | spent | -", "auto 30 | spent | -\nauto 99 | spent | -", "", "???")) {
            assertEquals(answer, wanted, parser.events(note, answer).asText())
        }
    }

    /** Two hearings of the same recording by Gemma on a phone, and the amounts that may be used. */
    @Test
    fun aMisheardAmountIsAsked() {
        val heard = listOf(
            Triple("বাজারে চারশো টাকা খরচ হলো।", "বাজারে 4500 টাকা খরচ হলো", "null SPENT"),
            Triple("ভিয়ার কাছে থেকে আড়াই হাজার টাকা ধার নিলাম।", "ভিয়ার কাচ থেকে 5000 টাকা ধার নিলাম", "null BORROWED Bhiya"),
            Triple("অশুদ কিনলাম তিনশো চুরাশি টাকার।", "ও সুধ কিনলাম ৩৪০ টাকার", "null SPENT"),
            Triple("মুদি দোকানে দুইশো ছত্রিশ টাকা।", "মুদি দোকানে 265 টাকা", "null SPENT"),
            Triple("চাকুরী টাকা বাস পনেরো টাকা", "চা 20 টাকা বাস 15 টাকা", "null SPENT;15 SPENT"),
            Triple("বেতন পিলমাটা হাজার টাকা", "বেতন পিলমা $10000 টাকা", "null RECEIVED"),
            Triple("মেট্রোতে পঁচিশ টাকা লাগল।", "মেট্রোতে ২৫ টাকা লাগলো", "25 SPENT"),
            Triple("দেড়শো টাকা রিচার্জ করলাম।", "150 টাকা রিচার্জ করলাম", "150 SPENT"),
            Triple("আড়াইশো টাকা দিয়ে মাছ কিনলাম।", "250 টাকা দিয়ে মাছ কিনলাম।", "250 SPENT"),
            Triple("বাবাকে দুই হাজার টাকা পাঠালাম।", "বাবাকে 2000 টাকা পাঠালাম।", "2000 GIVEN Baba"),
            Triple("তিন হাজার পাঁচশত টাকা ভরা দিলাম।", "3500 টাকা ভরা দিলাম", "3500 SPENT"),
            Triple("বিরিয়ানি নশো টাকা, অমিতের কাছে তিনশো টাকা পাবো।", "বিরিয়ানি নশ টাকা অমিতের কাছে 300 টাকা পাবো", "900 SPENT +Amit 300"),
        )
        val wrong = heard.mapNotNull { (words, digits, wanted) ->
            val both = parser.agreed(words, digits)
            val got = parser.events(both.text).without(both.unsure).asText()
            if (got == wanted) null else "$words\n  wanted $wanted\n  got    $got"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun hindiLettersAreReadAsBengali() {
        assertEquals("খরচ 50 টাকা। বাস", inBengaliLetters("खरच 50 टाका। वास"))
    }

    @Test
    fun aNameThatWasNotSaidIsDropped() {
        assertEquals("500 null", parser.events("500", "500 | gave | Rahul").asText())
        assertEquals("80 SPENT", parser.events("book 80 taka", "book 80 taka | gave | Rahul").asText())
    }

    @Test
    fun aClashAboutTheDirectionIsAsked() {
        assertNull(parser.events("Rahul ke 300 taka dilam", "Rahul ke 300 taka dilam | got | Rahul").single().kind)
    }

    private fun List<Spoken>.asText() = joinToString(";") { spoken ->
        listOfNotNull(
            spoken.amount?.let { (it.paise / 100).toString() } ?: "null",
            spoken.kind.toString(),
            spoken.person?.name,
        ).joinToString(" ") + spoken.shares.joinToString("") { " +${it.person.name} ${it.amount.paise / 100}" }
    }

    @Test
    fun everyEventIsReadWithTheModel() {
        val wrong = cases.filter { parser.events(it.sentence, it.answer).asText() != it.wanted }
        assertEquals("", wrong.joinToString("\n") { "${it.sentence}\n  wanted ${it.wanted}\n  got    ${parser.events(it.sentence, it.answer).asText()}" })
    }

    /** Asking the model takes a second, so it is left out when the rules understand everything. */
    @Test
    fun theModelIsNotNeededWhenTheRulesAreSure() {
        val clear = cases.filter { parser.isClear(it.sentence) }
        val wrong = clear.filter { parser.events(it.sentence).asText() != it.wanted }
        assertEquals("", wrong.joinToString("\n") { it.sentence })
        assertTrue("${clear.size}", clear.size >= 20)
    }

    @Test
    fun theModelIsAskedWhenTheRulesAreNotSure() {
        for (sentence in listOf("jhalmuri 30 taka", "রাহুলকে কিছু টাকা দিলাম।", "Rahul 500", "আজ খুব গরম ছিল।", "cha 20, jhalmuri 30")) {
            assertFalse(sentence, parser.isClear(sentence))
        }
    }

    @Test
    fun everyAmountIsFoundWithoutTheModel() {
        val wrong = cases.filter { case ->
            fun amounts(text: String) = text.split(";").map { it.substringBefore(' ') }
            amounts(parser.events(case.sentence).asText()) != amounts(case.wanted)
        }
        assertEquals("", wrong.joinToString("\n") { "${it.sentence}\n  got ${parser.events(it.sentence).asText()}" })
    }
}
