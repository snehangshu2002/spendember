package com.spendember.app.voice

import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.Category
import com.spendember.app.ledger.Every
import java.time.LocalDate
import java.time.YearMonth

// Tells a question or a change apart from something to add. The fixed rules read every amount, name
// and date. A language model may only say what kind of sentence it is and which of its words matter,
// so it can never bring in a number of its own. Plain Kotlin only. Nothing here changes anything.

enum class Topic { SPENT, RECEIVED, DUES, BALANCE, BUDGET, SAFE, BIGGEST, WHERE, LAST }

/** What a sentence wants. A sentence that adds something is no command. */
sealed interface Command

data class Ask(
    val topic: Topic,
    /** What it is about, such as "food" or "haircut", in the words that were said. */
    val about: String? = null,
    val person: String? = null,
    val accountId: Long? = null,
    /** A name for [periodNamed]. */
    val period: String? = null,
    /** "Can I afford 5000?" */
    val amount: Money? = null,
) : Command

/** A question or an order that this app cannot help with. */
data object NotKnown : Command

/** Always shown for the user to confirm. */
sealed interface Change : Command

/** Which entry is meant. Everything empty means the newest one. */
data class Which(val words: String? = null, val on: LocalDate? = null, val amount: Money? = null)

data class RemoveEntry(val which: Which) : Change

/** Only what is set here changes. */
data class EditEntry(
    val which: Which,
    val amount: Money? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val on: LocalDate? = null,
    val name: String? = null,
) : Change

/** Makes a widget button, or changes the one of that name. */
data class PutButton(
    val name: String,
    val price: Money? = null,
    val categoryId: Long? = null,
    val accountId: Long? = null,
) : Change

data class RemoveButton(val name: String) : Change

/** A null [limit] removes the budget. */
data class PutBudget(val categoryId: Long?, val limit: Money?) : Change

data class PutSalaryDay(val day: Int) : Change

data class PutRepeating(
    val name: String,
    val amount: Money,
    val every: Every,
    val on: LocalDate?,
    val categoryId: Long? = null,
    val accountId: Long? = null,
) : Change

data class StopRepeating(val name: String) : Change

private fun set(vararg lists: String): Set<String> =
    lists.flatMap { it.split(' ') }.map { normal(it) }.toSet()

/** The words of questions and orders. The words of money itself are in [Words]. */
private object Orders {
    val HOW_MUCH = set("how koto kato kotota kotokhani", "কত কতো কতটা কতটুকু")
    val ASK_FIRST = set("what whats which who whom when where show tell list did do does is am are have", "দেখাও dekhao bolo বলো")
    val WHERE = set("where kothay kothai breakdown summary categories", "কোথায় সামারি")
    val WHEN = set("when kobe", "কবে")
    val WHOM = set("kar", "কার")
    val MOST = set("most sobcheye shobcheye", "সবচেয়ে")
    val BIGGEST = set("biggest highest largest expensive boro", "বড় বড়ো")
    val BALANCE = set("balance available left have ache achhe", "আছে ব্যালেন্স ব্যালান্স")
    val DUE = set("due dues baki dena paona", "বাকি দেনা পাওনা")
    val INCOME = set("income earn earned aay", "আয়")
    val SAFE = set("safe afford")

    val DELETE = set("delete remove erase discard")
    val DELETE_LAST = set("delete remove cancel muche bad", "মুছে বাদ ডিলিট ক্যান্সেল")
    val STOP = set("stop bondho", "বন্ধ")
    val EDIT = set("change edit update correct fix rename set make move")
    val CREATE = set("add create new make banao notun", "নতুন বানাও")

    /** "The taxi was actually 250" may correct an entry. */
    val CORRECTS = set("actually wrong mistake instead should bhul asole ashole", "ভুল আসলে")

    /** At the end of a Bengali order. */
    val DO = set("koro kor kore dao daw felo bodlao bodle banao", "করো কর করে দাও ফেলো বদলাও বদলে বানাও")
    val BUTTON = set("button buttons", "বাটন বোতাম")
    val BUDGET = set("budget budgets", "বাজেট")
    val EVERY = set("every each prottek protyek proti", "প্রতি প্রত্যেক")
    val MONTHLY = set("monthly protimase", "প্রতিমাসে")
    val WEEKLY = set("weekly", "প্রতিসপ্তাহে")
    val YEARLY = set("yearly annually", "প্রতিবছর")
    val COMES = set("day comes come ase ashe asbe", "আসে আসবে দিন")

    val TODAY = Words.TODAY + set("todays ajke ajker", "আজকের")
    val YESTERDAY = Words.YESTERDAY + Words.KAL + set("yesterdays kalker gotokaler", "কালকের গতকালের")
    val LAST = set("last latest previous past goto gato ager shesh", "গত আগের শেষ লাস্ট")
    val WEEK = Words.WEEK + set("weeks soptaho shoptaho soptaher", "সপ্তাহের")
    val MONTH = Words.MONTH + set("months maser masher", "মাসের")
    val YEAR = set("year years bochor bochhor bochore", "বছর বছরে বছরের")
    val EVER = set("ever total mot", "মোট")

    /** Points at one entry rather than at a button. */
    val ENTRY = set("entry entries expense payment last latest shesh", "এন্ট্রি শেষ লাস্ট") + TODAY + YESTERDAY

    private val FILLER = set(
        "please can could would you much many time times did do does has am are were been there total ei all any " +
            "category amount price name date account called named as per more less than khub ki ta ke hello gemma ok hey " +
            "spending expenses payments money by go goes went going really actually s right wrong should gelo giyeche hoyechhe",
        "এই সব কি কী টা গেল গেছে গিয়েছে",
    )
    private val CATEGORY_WORDS = Words.CATEGORIES.flatMap { it.second }.toSet()

    /** Never what a question or an order is about. "Food" and "tea" may be. */
    val GRAMMAR = Words.ALL - CATEGORY_WORDS + HOW_MUCH + ASK_FIRST + WHERE + WHEN + WHOM + MOST + BIGGEST + BALANCE + DUE +
        INCOME + SAFE + DELETE + DELETE_LAST + STOP + EDIT + CREATE + DO + BUTTON + BUDGET + EVERY + MONTHLY + WEEKLY +
        YEARLY + COMES + CORRECTS + TODAY + YESTERDAY + LAST + WEEK + MONTH + YEAR + EVER + ENTRY + FILLER
}

private val WORD = Regex("""[0-9০-৯]+(?:[.,][0-9০-৯]+)*|[\p{L}\p{M}\u200c\u200d]+""")
private val ORDINAL = set("th st nd rd")

/** The category that a name such as "Bus bhara" belongs to, as far as the rules know. */
fun categoryOf(text: String, categories: List<Category>): Category? {
    val said = WORD.findAll(text).map { normal(it.value) }.toSet()
    return categories.firstOrNull { category -> WORD.findAll(category.name).all { normal(it.value) in said } }
        ?: Words.CATEGORIES.firstOrNull { (_, words) -> said.any { it in words } }
            ?.let { (name, _) -> categories.firstOrNull { it.name.equals(name, ignoreCase = true) } }
}

/** [certain] is false when a language model could still know better. */
class Read(val command: Command?, val certain: Boolean)

class CommandReader(
    private val parser: VoiceParser,
    private val people: List<String>,
    private val accounts: List<Account>,
    private val categories: List<Category>,
    private val buttons: List<String>,
    private val repeating: List<String>,
    private val today: LocalDate,
) {
    /** What the rules make of [sentence]. A null command means it adds something. */
    fun read(sentence: String): Read = Sentence(sentence).read()

    /** The same with a model's [answer], "action | about | when". */
    fun read(sentence: String, answer: String): Command? {
        val parts = answer.trim().lines().first().split('|').map { it.trim() }
        // Only what was said counts. The model may write a Bengali word in English letters, so the word
        // is taken from the sentence itself.
        val said = WORD.findAll(sentence).map { it.value }.toList()
        val about = parts.getOrNull(1)?.takeIf { it.isNotEmpty() && it != "-" }?.let { words ->
            val found = WORD.findAll(words).map { word ->
                said.firstOrNull { normal(it) == normal(word.value) }
                    ?: said.firstOrNull { nameKey(it).isNotEmpty() && nameKey(it) == nameKey(word.value) }
            }.toList()
            if (null in found) null else found.joinToString(" ")
        }
        val whenKey = parts.getOrNull(2)?.lowercase()?.takeIf { periodNamed(it, today) != null }
        return Sentence(sentence, about, whenKey, aboutNothing = parts.getOrNull(1) == "-").forAction(parts[0].lowercase())
    }

    private inner class Sentence(
        private val sentence: String,
        /** From a model, if there is one. */
        private val hintAbout: String? = null,
        private val hintWhen: String? = null,
        /** The model said that a question is about nothing in particular. */
        private val aboutNothing: Boolean = false,
    ) {
        private val found = WORD.findAll(sentence).toList()
        private val words = found.map { normal(it.value) }
        private val start = words.indexOfFirst { it !in SKIPPED }.coerceAtLeast(0)
        private val first = words.getOrNull(start).orEmpty()

        private fun has(set: Set<String>) = words.any { it in set }

        /** An order in Bengali ends with its verb: "muche dao", "15 koro". */
        private val endsWithDo = words.size > 1 && words.last() in Orders.DO

        private val person: String? by lazy {
            people.firstNotNullOfOrNull { name -> parser.personSaid(name, sentence)?.takeIf { it.known }?.name }
        }

        // ---------- Amounts and days ----------

        /** The place of a day of the month, such as "5th", "the 5" or "5 tarikh". */
        private val dayAt: Int? = words.indices.firstOrNull { i ->
            words[i].toIntOrNull() in 1..31 && (words.getOrNull(i + 1) in ORDINAL || words.getOrNull(i + 1) in Words.DAY_OF_MONTH ||
                words.getOrNull(i - 1) == "the" && words.getOrNull(i + 1) !in Words.CURRENCY)
        }
        private val day: Int? get() = dayAt?.let { words[it].toInt() }

        private val amounts: List<SaidAmount> = parser.amountsIn(sentence).filter { amount ->
            dayAt == null || amount.start != found[dayAt].range.first
        }

        // ---------- What it is about ----------

        private fun rest(from: Int = 0, until: Int = words.size): String? {
            val personKey = person?.let { nameKey(it.substringBefore(' ')) }
            val numbers = amounts.map { it.start until it.end }
            return (from until until).filter { i ->
                val place = found[i].range.first
                words[i] !in Orders.GRAMMAR && !words[i][0].isDigit() && numbers.none { place in it } &&
                    words[i] !in ORDINAL && accountIn(words[i]) == null &&
                    (personKey == null || !nameKey(words[i]).startsWith(personKey))
            }.joinToString(" ") { found[it].value }.ifEmpty { null }
        }

        private val about: String? get() = hintAbout?.let { trimmed(it) } ?: rest()

        /** Without the small words a model may have copied along. */
        private fun trimmed(text: String): String? =
            WORD.findAll(text).map { it.value }.filter { normal(it) !in Orders.GRAMMAR }.joinToString(" ").ifEmpty { null }

        private fun accountIn(word: String): Account? = accounts.firstOrNull { account ->
            WORD.findAll(account.name).any { normal(it.value) == (Words.BANK_NAMES[word] ?: word) }
        }

        private val account: Long? get() = parser.parse(sentence).accountId

        private fun categoryIn(text: String?): Category? = text?.let { categoryOf(it, categories) }

        private val period: String? = hintWhen ?: readPeriod()

        private fun readPeriod(): String? {
            val last = has(Orders.LAST)
            val days = words.indexOfFirst { it in Words.DAYS }
            val count = words.getOrNull(days - 1)?.toIntOrNull()
            val month = words.indices.firstNotNullOfOrNull { i ->
                // "may" is also another word.
                val clear = words[i] !in MAY || words.getOrNull(i - 1) in setOf("in", "of", "last") || words.getOrNull(i + 1) in Orders.MONTH
                Words.MONTHS[words[i]]?.takeIf { clear }
            }
            return when {
                last && count != null -> "days_$count"
                month != null -> "month_$month"
                has(Orders.TODAY) -> "today"
                has(Orders.YESTERDAY) -> "yesterday"
                has(Orders.WEEK) -> if (last) "last_week" else "this_week"
                has(Orders.MONTH) -> if (last) "last_month" else "this_month"
                has(Orders.YEAR) -> if (last) "last_year" else "this_year"
                has(Orders.EVER) -> "all"
                else -> null
            }?.takeIf { periodNamed(it, today) != null }
        }

        // ---------- Which way ----------

        fun read(): Read {
            if (words.isEmpty()) return Read(null, certain = true)
            val asks = has(Orders.HOW_MUCH) || first in Orders.ASK_FIRST || has(Orders.WHERE) || has(Orders.WHEN) ||
                has(Orders.WHOM) || sentence.trimEnd().endsWith('?') || first == "can" && words.getOrNull(start + 1) == "i"
            if (asks) {
                val topic = topic()
                return Read(ask(topic ?: Topic.SPENT), certain = topic != null)
            }
            val order = order()
            if (order != null) return Read(order, certain = true)
            // Something to add always names an amount.
            val hints = amounts.isEmpty() || first in Orders.EDIT || endsWithDo || has(Orders.BUTTON) || has(Orders.BUDGET) ||
                has(Orders.CORRECTS)
            return Read(null, certain = !hints)
        }

        private fun topic(): Topic? = when {
            has(Orders.BUDGET) -> Topic.BUDGET
            has(Orders.SAFE) || first == "can" && has(Words.SPENT) -> Topic.SAFE
            has(Orders.DUE + Words.OWE + Words.OWES + Words.WILL_GET + Words.THEY_WILL_GET + Words.THEY_WILL_GIVE + Words.LENT +
                Words.BORROWED + Words.LOAN) -> Topic.DUES
            has(Orders.WHEN) -> Topic.LAST
            has(Orders.WHERE) || has(Orders.MOST) && words.last() == "on" -> Topic.WHERE
            has(Orders.BIGGEST) || has(Orders.MOST) -> Topic.BIGGEST
            has(Words.SPENT) -> Topic.SPENT
            has(Words.SALARY + Orders.INCOME + Words.GOT) -> Topic.RECEIVED
            has(Orders.BALANCE) -> Topic.BALANCE
            person != null -> Topic.DUES
            else -> null
        }

        private fun ask(topic: Topic) = Ask(
            topic,
            about = if (aboutNothing) null else about,
            person = person,
            accountId = account,
            period = period,
            amount = amounts.firstOrNull()?.money.takeIf { topic == Topic.SAFE },
        )

        private fun order(): Command? {
            val tail = words.takeLast(3)
            val deletes = first in Orders.DELETE || endsWithDo && tail.any { it in Orders.DELETE_LAST }
            val stops = first in Orders.STOP || endsWithDo && tail.any { it in Orders.STOP }
            val edits = first in Orders.EDIT || endsWithDo
            val amount = amounts.lastOrNull()?.money
            return when {
                deletes || stops -> removal(stops)
                has(Orders.BUTTON) && (edits || first in Orders.CREATE) -> button()
                has(Orders.BUDGET) && amount != null -> budget()
                every() != null && amount != null && !has(Words.PAST) -> repeat()
                has(Words.SALARY) && amounts.isEmpty() && day != null || has(Words.SALARY) && salaryNumber() != null -> salaryDay()
                edits -> edit()
                else -> null
            }
        }

        fun forAction(action: String): Command? = when (action) {
            "add" -> null
            "spent" -> ask(Topic.SPENT)
            "received" -> ask(Topic.RECEIVED)
            "dues" -> ask(Topic.DUES)
            "balance" -> ask(Topic.BALANCE)
            "budget" -> ask(Topic.BUDGET)
            "safe" -> ask(Topic.SAFE)
            "biggest" -> ask(Topic.BIGGEST)
            "where" -> ask(Topic.WHERE)
            "last" -> ask(Topic.LAST)
            "delete" -> removal(stops = false)
            "change" -> edit()
            "button" -> button()
            "remove_button" -> about?.let { RemoveButton(it) }
            "set_budget" -> budget()
            "salary_day" -> salaryDay()
            "repeat" -> repeat()
            "stop_repeat" -> about?.let { StopRepeating(it) }
            // Without an amount there is nothing to add either.
            else -> if (amounts.isEmpty()) NotKnown else null
        } ?: if (action in ORDERS) NotKnown else null

        // ---------- Changes ----------

        private fun known(names: List<String>, name: String?): String? =
            names.firstOrNull { name != null && normal(it.trim()) == normal(name.trim()) }

        private fun which(words: String?): Which {
            val on = when {
                has(Orders.TODAY) -> today
                has(Orders.YESTERDAY) -> today.minusDays(1)
                else -> null
            }
            return Which(words, on)
        }

        private fun removal(stops: Boolean): Change {
            val name = about
            val aboutEntry = has(Orders.ENTRY) || amounts.isNotEmpty()
            return when {
                has(Orders.BUTTON) -> RemoveButton(name.orEmpty())
                has(Orders.BUDGET) -> PutBudget(categoryIn(name)?.id, null)
                stops -> StopRepeating(known(repeating, name) ?: name.orEmpty())
                !aboutEntry && known(buttons, name) != null -> RemoveButton(known(buttons, name)!!)
                !aboutEntry && known(repeating, name) != null -> StopRepeating(known(repeating, name)!!)
                else -> RemoveEntry(which(name).copy(amount = amounts.firstOrNull()?.money))
            }
        }

        private fun button(): Change? {
            val name = about ?: return null
            return PutButton(known(buttons, name) ?: titled(name), amounts.lastOrNull()?.money, categoryIn(name)?.id, account)
        }

        private fun budget(): Change? = amounts.lastOrNull()?.let { PutBudget(categoryIn(about)?.id, it.money) }

        private fun every(): Every? = when {
            has(Orders.MONTHLY) || has(Orders.EVERY) && has(Orders.MONTH) -> Every.MONTH
            has(Orders.WEEKLY) || has(Orders.EVERY) && has(Orders.WEEK) -> Every.WEEK
            has(Orders.YEARLY) || has(Orders.EVERY) && has(Orders.YEAR) -> Every.YEAR
            else -> null
        }

        private fun repeat(): Change? {
            val name = about ?: return null
            val on = day?.let { day ->
                fun inMonth(month: YearMonth) = month.atDay(minOf(day, month.lengthOfMonth()))
                val month = YearMonth.from(today)
                inMonth(month).takeIf { it >= today } ?: inMonth(month.plusMonths(1))
            }
            return PutRepeating(
                known(repeating, name) ?: titled(name), amounts.lastOrNull()?.money ?: return null, every() ?: return null,
                on, categoryIn(name)?.id, account,
            )
        }

        /** "salary day 5": a plain number, which would otherwise look like money. */
        private fun salaryNumber(): Int? = words.singleOrNull { it[0].isDigit() }?.toIntOrNull()
            ?.takeIf { it in 1..31 && has(Orders.COMES) && !has(Words.CURRENCY) }

        private fun salaryDay(): Change? = (day ?: salaryNumber())?.let { PutSalaryDay(it) }

        private fun edit(): Change? {
            val to = words.indices.lastOrNull { words[it] in TO && it > start }
            val name = hintAbout?.let { trimmed(it) } ?: rest(until = to ?: words.size)
            val newAmount = amounts.lastOrNull()?.takeIf { to == null || it.start > found[to].range.first }?.money
            val button = known(buttons, name)
            if (newAmount != null && button != null && !has(Orders.ENTRY)) return PutButton(button, newAmount)

            val which = which(name).copy(amount = amounts.firstOrNull()?.money.takeIf { amounts.size > 1 || newAmount == null })
            if (newAmount != null) return EditEntry(which, amount = newAmount)
            if (to == null) return null
            val after = sentence.substring(found[to].range.last + 1).trim(' ', '.', '।', '!')
            val afterWords = WORD.findAll(after).map { normal(it.value) }.toList()
            val category = categories.firstOrNull { normal(it.name) == normal(after.removeSuffix("category").trim()) }
            return when {
                afterWords.isEmpty() -> null
                category != null -> EditEntry(which, categoryId = category.id)
                afterWords.any { accountIn(it) != null } -> EditEntry(which.copy(on = null), accountId = parser.parse(after).accountId ?: return null)
                afterWords.any { it in Orders.TODAY } -> EditEntry(which.copy(on = null), on = today)
                afterWords.any { it in Orders.YESTERDAY } -> EditEntry(which.copy(on = null), on = today.minusDays(1))
                parser.parse(after).on != today -> EditEntry(which, on = parser.parse(after).on)
                else -> EditEntry(which, name = titled(after))
            }
        }
    }

    private companion object {
        val SKIPPED = set("please ok hey hello gemma now and")
        val TO = set("to as into")
        val MAY = set("may মে")
        val ORDERS = setOf(
            "delete", "change", "button", "remove_button", "set_budget", "salary_day", "repeat", "stop_repeat",
        )

        fun titled(name: String) = name.trim().replaceFirstChar(Char::uppercase)
    }
}

/** Asked only when the rules are not sure what a sentence wants. */
val ROUTE_INSTRUCTIONS = """
    You sort one sentence said to a money app, in mixed Bengali and English. Do not answer it. Write one line only:
    action | about | when

    action = one of:
    add: tells that money was spent, given, got, lent or borrowed
    spent: asks how much was spent
    received: asks how much came in
    dues: asks who owes whom
    balance: asks how much money there is
    budget: asks about a budget
    safe: asks if something can be afforded
    biggest: asks for the largest payments
    where: asks what the money went to, or how a week or month was
    last: asks when something was last bought or paid
    delete: remove a saved entry
    change: correct a saved entry
    button: make or change a button
    remove_button: remove a button
    set_budget: set a limit for a category
    salary_day: say on which day the salary comes
    repeat: something paid every week, month or year
    stop_repeat: stop such a payment
    none: anything else

    about = the thing, shop, category or person, copied from the sentence. Write - if there is none.
    when = today, yesterday, this_week, last_week, this_month, last_month, this_year or -

    Sentence: ei mase khabare koto gelo
    spent | khabare | this_month
    Sentence: Sumit ke taka dilam
    add | Sumit | -
    Sentence: আমার কাছে এখন কত টাকা আছে
    balance | - | -
    Sentence: get rid of that pizza from yesterday
    delete | pizza | yesterday
    Sentence: the taxi was actually 250
    change | taxi | -
    Sentence: did I go overboard last week
    where | - | last_week
    Sentence: শেষ কবে চুল কেটেছি
    last | চুল | -
    Sentence: what is the weather
    none | - | -
""".trimIndent()

fun routeQuestion(sentence: String) = "Sentence: ${sentence.trim().take(300)}"

/** Asked only for spending whose category neither the rules nor older entries know. */
fun categoryInstructions(categories: List<Category>) =
    "You file one payment under a category. Answer with exactly one name from this list, or none if you cannot tell: " +
        categories.joinToString(", ") { it.name } + ". The payment is said in mixed Bengali and English. Write only the name."

fun categoryFrom(answer: String, categories: List<Category>): Category? =
    categories.firstOrNull { it.name.equals(answer.trim().trim('.', '*', '"'), ignoreCase = true) }
