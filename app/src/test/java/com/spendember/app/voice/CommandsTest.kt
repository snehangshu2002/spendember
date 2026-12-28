package com.spendember.app.voice

import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Every
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandsTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val people = listOf("Rahul", "Amit")
    private val accounts = listOf(
        Account(id = 1, name = "Cash", kind = AccountKind.CASH, openingAt = Instant.EPOCH),
        Account(id = 2, name = "SBI Savings", kind = AccountKind.BANK, openingAt = Instant.EPOCH),
    )
    private val categories = listOf(Category(1, "Food", ""), Category(2, "Transport", ""), Category(3, "Shopping", ""))
    private val reader = CommandReader(
        VoiceParser(people, accounts, categories, today), people, accounts, categories,
        buttons = listOf("Lunch", "Metro"), repeating = listOf("Gym"), today = today,
    )

    private fun rs(value: Long) = Money.rupees(value)
    private fun sure(sentence: String): Command? = reader.read(sentence).also { assertTrue(sentence, it.certain) }.command

    @Test
    fun somethingToAddIsNoCommand() {
        listOf(
            "cha 20 taka", "Biryani 180 from bank", "Rahul ke 3000 taka dilam, January te debe", "Biriyani 900, Amit er kache 300 pabo",
            "salary pelam 30000", "canteenএ আজ 50 টাকা খরচ হলো", "রাহুলকে 3000 টাকা দিলাম", "ATM theke 2000 tullam",
            "last month er rent 5000 dilam", "ticket cancel refund 500 pelam", "bought a new shirt 700",
        ).forEach { assertNull(it, sure(it)) }
    }

    @Test
    fun questionsAboutSpending() {
        assertEquals(Ask(Topic.SPENT, about = "food", period = "this_month"), sure("How much did I spend on food this month?"))
        assertEquals(Ask(Topic.SPENT, period = "today"), sure("ajke koto khoroch holo"))
        assertEquals(Ask(Topic.SPENT, about = "cha", period = "last_week"), sure("goto soptahe cha te koto khoroch korechi"))
        assertEquals(Ask(Topic.SPENT, period = "month_10"), sure("How much did I spend in October"))
        assertEquals(Ask(Topic.SPENT, period = "days_7"), sure("how much did I spend in the last 7 days"))
        assertEquals(Ask(Topic.SPENT, period = "this_month"), sure("এই মাসে কত খরচ হয়েছে"))
        assertEquals(Ask(Topic.WHERE, period = "last_month"), sure("where did my money go last month"))
        assertEquals(Ask(Topic.BIGGEST, period = "this_week"), sure("what was my biggest expense this week"))
        assertEquals(Ask(Topic.LAST, about = "haircut"), sure("when did I last pay for a haircut"))
    }

    @Test
    fun questionsAboutDuesAndBalance() {
        assertEquals(Ask(Topic.DUES, person = "Rahul"), sure("How much does Rahul owe me?"))
        assertEquals(Ask(Topic.DUES, person = "Rahul"), sure("Rahul er kache koto pabo"))
        assertEquals(Ask(Topic.DUES, person = "Rahul"), sure("রাহুলের কাছে কত পাবো"))
        assertEquals(Ask(Topic.DUES), sure("who owes me money"))
        assertEquals(Ask(Topic.BALANCE), sure("amar kache koto taka ache"))
        assertEquals(Ask(Topic.BALANCE, accountId = 2), sure("how much is left in SBI"))
        assertEquals(Ask(Topic.BUDGET, about = "food"), sure("how much food budget is left"))
        assertEquals(Ask(Topic.SAFE, amount = rs(5000), about = "phone"), sure("can I afford a phone for 5000"))
    }

    @Test
    fun ordersAboutEntries() {
        assertEquals(RemoveEntry(Which("tea")), sure("Delete the last tea"))
        assertEquals(RemoveEntry(Which()), sure("delete the last entry"))
        assertEquals(RemoveEntry(Which("cha", on = today.minusDays(1))), sure("kalker cha ta delete koro"))
        assertEquals(RemoveEntry(Which("চা")), sure("শেষ চা টা মুছে দাও"))
        assertEquals(EditEntry(Which("tea"), amount = rs(15)), sure("change the last tea to 15"))
        assertEquals(EditEntry(Which("tea", amount = rs(10)), amount = rs(15)), sure("change tea from 10 to 15"))
        assertEquals(EditEntry(Which("lunch", on = today), amount = rs(90)), sure("make today's lunch 90"))
        assertEquals(EditEntry(Which("tea"), categoryId = 3), sure("move the last tea to shopping"))
        assertEquals(EditEntry(Which("tea"), accountId = 2), sure("change the last tea to SBI"))
        assertEquals(EditEntry(Which("tea"), name = "Green coffee"), sure("rename the last tea to green coffee"))
    }

    @Test
    fun ordersAboutButtonsAndPlans() {
        assertEquals(PutButton("Coffee", rs(30), categoryId = 1), sure("Add a button coffee 30"))
        assertEquals(PutButton("Lunch", rs(90)), sure("make lunch 90"))
        assertEquals(RemoveButton("Metro"), sure("remove metro"))
        assertEquals(PutBudget(1, rs(3000)), sure("Set food budget to 3000"))
        assertEquals(PutBudget(1, null), sure("remove the food budget"))
        assertEquals(PutSalaryDay(5), sure("my salary comes on the 5th"))
        assertEquals(PutSalaryDay(5), sure("salary day 5"))
        assertEquals(
            PutRepeating("Netflix", rs(199), Every.MONTH, LocalDate.of(2027, 1, 12)),
            sure("Netflix 199 every month on the 12th"),
        )
        assertEquals(StopRepeating("Gym"), sure("stop the gym"))
    }

    @Test
    fun theModelOnlySortsAndNeverAddsAnything() {
        val sentence = "the taxi was actually 250"
        assertEquals(EditEntry(Which("taxi"), amount = rs(250)), reader.read(sentence, "change | taxi | -"))
        // Neither a word nor an amount that was not said gets in.
        assertEquals(EditEntry(Which("taxi"), amount = rs(250)), reader.read(sentence, "change | uber 900 | -"))
        assertEquals(RemoveEntry(Which("pizza", on = today.minusDays(1))), reader.read("get rid of that pizza from yesterday", "delete | pizza | yesterday"))
        assertEquals(Ask(Topic.WHERE, period = "last_week"), reader.read("did I go overboard last week", "where | - | last_week"))
        // Written in other letters, it is still the word that was said.
        assertEquals(
            Ask(Topic.SPENT, about = "খাবারে", period = "last_month"),
            reader.read("গত মাসে খাবারে অনেক টাকা উড়িয়েছি নাকি", "spent | khabare | last_month"),
        )
        assertFalse(reader.read("the taxi was actually 250").certain)
        assertEquals(NotKnown, reader.read("what is the weather", "none | - | -"))
        assertNull(reader.read("Rahul ke taka dilam", "add | Rahul | -"))
        // An order without what it needs is not guessed.
        assertEquals(NotKnown, reader.read("fix that thing", "set_budget | - | -"))
        assertNull(reader.read("biryani 200", "rubbish"))
    }

    @Test
    fun unsureSentencesAreLeftToTheModel() {
        listOf("the taxi was wrong", "did I go overboard last week", "budget for food 3").forEach { sentence ->
            val read = reader.read(sentence)
            assertTrue(sentence, !read.certain || read.command != null)
        }
        assertFalse(reader.read("get rid of that pizza").certain)
    }

    @Test
    fun aRunningMonthIsComparedWithTheSameDays() {
        val period = periodNamed("this_month", LocalDate.of(2026, 3, 31))!!
        assertEquals(LocalDate.of(2026, 2, 1), period.beforeFrom)
        assertEquals(LocalDate.of(2026, 3, 1), period.beforeUntil)
        assertEquals("in October", periodNamed("month_10", today)!!.label)
        assertEquals("in October 2025", periodNamed("month_10", LocalDate.of(2026, 3, 1))!!.label)
        assertNull(periodNamed("someday", today))
    }

    @Test
    fun spendingIsNamedAfterWhatWasBought() {
        val parser = VoiceParser(people, accounts, categories, today)
        fun name(sentence: String) = parser.parse(sentence).name
        assertEquals("Biryani", name("biryani 180 from bank"))
        assertEquals("Cha", name("aj cha khelam 20 taka cash e"))
        assertEquals("Cha ar biscuit", name("cha ar biscuit 30"))
        assertEquals("বাস", name("বাসে 40 টাকা লাগলো"))
        assertEquals("Canteen", name("canteenএ আজ 50 টাকা খরচ হলো"))
        assertEquals("Biriyani", name("Biriyani 900, Amit er kache 300 pabo"))
        assertNull(name("Rahul ke 300 taka dilam"))
        assertNull(name("500 taka khoroch"))
    }

    @Test
    fun aCategoryMustBeOnTheList() {
        assertEquals(1L, categoryFrom(" food.", categories)?.id)
        assertNull(categoryFrom("Travel", categories))
        assertNull(categoryFrom("none", categories))
        assertEquals(2L, categoryOf("Bus vara", categories)?.id)
        assertNull(categoryOf("Charger", categories))
    }
}
