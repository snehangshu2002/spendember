package com.spendember.app.voice

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.SUMMARY_INSTRUCTIONS
import com.spendember.app.ledger.checkedSummary
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

private const val TAG = "GemmaTest"

/**
 * Asks the real model invented sentences, on a phone that has it. Skipped where it is missing.
 * Start it with `adb shell am instrument`: Gradle's connected tests remove the app, and the model with it.
 */
@RunWith(AndroidJUnit4::class)
class GemmaTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val accounts = listOf(
        Account(id = 1, name = "Cash", kind = AccountKind.CASH, openingAt = Instant.EPOCH),
        Account(id = 2, name = "SBI Savings", kind = AccountKind.BANK, openingAt = Instant.EPOCH),
    )
    private val categories = listOf(
        "Food", "Groceries", "Transport", "Rent", "Shopping", "Bills", "Health", "Phone instalment", "Entertainment", "Other",
    ).mapIndexed { index, name -> Category(index + 1L, name, "") }
    private val people = listOf("Rahul", "Amit")
    private val reader = CommandReader(
        VoiceParser(people, accounts, categories, today), people, accounts, categories, listOf("Lunch"), listOf("Gym"), today,
    )

    private fun withModel(block: suspend (SmartReader) -> Unit) = runBlocking {
        val smart = SmartReader(InstrumentationRegistry.getInstrumentation().targetContext)
        assumeTrue("No model on this phone", smart.isOn)
        withContext(Dispatchers.Main) { smart.open() }
        try {
            // The first question waits for the model to load.
            smart.askOnce("Answer with one word.", "Say yes")
            block(smart)
        } finally {
            withContext(Dispatchers.Main) { smart.close() }
        }
    }

    @Test
    fun sortsWhatTheRulesCannot() = withModel { smart ->
        val yesterday = today.minusDays(1)
        val cases = listOf<Pair<String, (Command?) -> Boolean>>(
            "get rid of that pizza from yesterday" to { it == RemoveEntry(Which("pizza", on = yesterday)) },
            "the taxi was actually 250" to { it == EditEntry(Which("taxi"), amount = Money.rupees(250)) },
            "did I go overboard last week" to { it is Ask && it.period == "last_week" },
            "Rahul ke taka dilam" to { it == null },
            "am I broke" to { it is Ask && it.topic in setOf(Topic.BALANCE, Topic.SAFE) },
            "eto taka kothay uriye dilam ei mase" to { it is Ask && it.period == "this_month" },
            "গত মাসে খাবারে অনেক টাকা উড়িয়েছি নাকি" to { it is Ask && it.period == "last_month" },
            "Amit er sathe hisab ta bolo" to { it is Ask && it.topic == Topic.DUES && it.person == "Amit" },
            "what is the weather today" to { it == NotKnown },
            "tell me a joke" to { it == NotKnown },
        )
        var right = 0
        cases.forEach { (sentence, wanted) ->
            val rules = reader.read(sentence)
            val from = System.currentTimeMillis()
            val answer = if (rules.certain) null else smart.ask(ROUTE_INSTRUCTIONS, routeQuestion(sentence))
            val took = System.currentTimeMillis() - from
            val command = if (answer == null) rules.command else reader.read(sentence, answer)
            val good = wanted(command)
            if (good) right++
            Log.i(TAG, "${if (good) "ok   " else "WRONG"} ${took}ms | $sentence | $answer | $command")
        }
        assertTrue("$right of ${cases.size} right, see the log", right >= cases.size - 1)
    }

    @Test
    fun findsCategories() = withModel { smart ->
        val wanted = mapOf(
            "charger 500" to "Shopping", "phuchka 40" to "Food", "Crocin 35" to "Health", "haircut 150" to "Other",
            "Netflix recharge" to "Entertainment", "jhalmuri 20 taka" to "Food", "ferry 10 taka" to "Transport",
        )
        val got = wanted.mapValues { (words, _) ->
            val answer = smart.ask(categoryInstructions(categories), words).orEmpty()
            Log.i(TAG, "category | $words | $answer")
            categoryFrom(answer, categories)?.name
        }
        val wrong = wanted.filter { (words, name) -> got[words] != name }
        assertTrue("Wrong: ${wrong.keys.map { "$it is ${got[it]}" }}", wrong.size <= 2)
    }

    @Test
    fun writesASummaryFromTheFacts() = withModel { smart ->
        val facts = listOf(
            "You spent ₹2,350 last week.", "That is ₹250 more than the week before.",
            "Most went to Food ₹1,200, Transport ₹640, Shopping ₹300.", "Food rose the most, by ₹400.",
            "The largest payment was Biryani, ₹380.",
        )
        val from = System.currentTimeMillis()
        val text = smart.ask(SUMMARY_INSTRUCTIONS, facts.joinToString("\n"))
        Log.i(TAG, "summary ${System.currentTimeMillis() - from}ms | $text")
        assertEquals(text?.trim(), checkedSummary(text, facts))
    }
}
