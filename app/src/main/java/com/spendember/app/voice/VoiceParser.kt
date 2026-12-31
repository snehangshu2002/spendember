package com.spendember.app.voice

import com.spendember.app.core.Money
import com.spendember.app.core.total
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Category
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

// Turns one spoken sentence into a suggestion, with fixed rules and no AI. What was not said
// stays empty, and nothing here saves anything. Plain Kotlin only.

enum class SpokenKind {
    SPENT,

    /** A friend paid, and I owe them. */
    PAID_FOR_ME,
    RECEIVED,
    LENT,
    BORROWED,
    THEY_PAID_BACK,
    I_PAID_BACK,

    /** Money given to a person. Whether it repays them depends on what is due. */
    GIVEN,

    /** Money that came from a person. Whether it is a repayment depends on what is due. */
    GOT,
    TRANSFER,
}

/** [known] is false for a name that is not saved yet. */
data class SpokenPerson(val name: String, val known: Boolean) : Serializable

data class SpokenShare(val person: SpokenPerson, val amount: Money) : Serializable

data class Spoken(
    val words: String,
    val amount: Money? = null,
    /** More than one amount was heard and the rules cannot tell which one is meant. */
    val severalAmounts: Boolean = false,
    /** Null when the sentence does not say what happened. */
    val kind: SpokenKind? = null,
    val person: SpokenPerson? = null,
    /** What each person owes out of [amount]. */
    val shares: List<SpokenShare> = emptyList(),
    /** People to split [amount] with equally. */
    val splitWith: List<SpokenPerson> = emptyList(),
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    /** When it happened. */
    val on: LocalDate,
    /** When the money is expected back. */
    val expectedOn: LocalDate? = null,
    /** False when [kind] is only the likeliest guess, because no word said it. */
    val certain: Boolean = true,
    /** What was bought, in the words that were said. */
    val name: String? = null,
) : Serializable

/** Nothing but money spent by the user, which the small Quick add box can show. */
val Spoken.isPlainSpending: Boolean
    get() = kind == SpokenKind.SPENT && person == null && shares.isEmpty() && splitWith.isEmpty()

/** An amount, and where its first word begins and its last word ends. */
internal class SaidAmount(val money: Money, val start: Int, val end: Int)

class VoiceParser(
    private val people: List<String>,
    private val accounts: List<Account>,
    private val categories: List<Category>,
    private val today: LocalDate,
) {
    fun parse(sentence: String): Spoken = Sentence(sentence).read()

    internal fun amountsIn(sentence: String): List<SaidAmount> = Sentence(sentence).amounts()

    /** The person a model named, if that name was really said. */
    internal fun personSaid(name: String, sentence: String): SpokenPerson? = Sentence(sentence).said(name)

    private class Token(val raw: String, val start: Int) {
        // "canteenএ" is the word "canteen" with a Bengali ending.
        val text = normal(raw).let { word -> MIXED.matchEntire(word)?.groupValues?.get(1) ?: word }
        val isNumber = text[0] in '0'..'9'
    }

    private class Amount(val money: Money, val start: Int, val end: Int)

    private enum class Role { TO, FROM, NEAR, WITH, OBJECT, SUBJECT }

    private class Mention(val at: Int, val person: SpokenPerson, val role: Role)

    private class Dates(val on: LocalDate, val expected: LocalDate?, val used: Set<Int>)

    private inner class Sentence(private val sentence: String) {
        private val tokens = TOKEN.findAll(sentence).map { Token(it.value, it.range.first) }.toList()

        private fun text(i: Int): String = tokens.getOrNull(i)?.text.orEmpty()
        private fun at(i: Int, set: Set<String>) = text(i) in set
        private fun has(set: Set<String>) = tokens.any { it.text in set }
        private fun indices(set: Set<String>) = tokens.indices.filter { tokens[it].text in set }

        // ---------- Accounts ----------

        /** Where each account is named. */
        private val namedAccounts: List<Pair<Int, Account>> = tokens.indices.mapNotNull { i ->
            accountAt(i)?.let { i to it }
        }
        private val accountWords = namedAccounts.map { it.first }.toSet()

        private fun accountAt(i: Int): Account? {
            val word = Words.BANK_NAMES[text(i)] ?: text(i)
            if (word in Words.CASH) return accounts.filter { it.kind == AccountKind.CASH }.minByOrNull { it.id }
            if (word in Words.BANK) return accounts.singleOrNull { it.kind == AccountKind.BANK }
            // "SBI Savings" is found by "sbi" or "savings", but not by "bank" or by a shared word.
            return accounts.filter { account ->
                TOKEN.findAll(account.name).any { val part = normal(it.value); part == word && part !in Words.ALL }
            }.singleOrNull()
        }

        // ---------- Dates ----------

        private fun saysFuture(i: Int): Boolean {
            if (at(i - 1, Words.BY)) return true
            val verbs = tokens.indices.filter { at(it, Words.PAST) || at(it, FUTURE) }
            // The verb after the date belongs to it; at the end of a sentence, the one before does.
            val verb = verbs.firstOrNull { it > i } ?: verbs.lastOrNull() ?: return false
            return at(verb, FUTURE) || at(verb - 1, FUTURE)
        }

        private fun monthAt(i: Int): Int? {
            val word = text(i)
            val month = Words.MONTHS[word]
                ?: Words.MONTHS.entries.firstOrNull { (name, _) ->
                    name.length > 3 && word.startsWith(name) && word.removePrefix(name) in ENDINGS
                }?.value
                ?: return null
            // "may" and "মে" are also other words, so they need something beside them.
            if (month == 5 && !(at(i - 1, setOf("in", "by", "on", "next")) || at(i + 1, AFTER_MONTH) ||
                    tokens.getOrNull(i - 1)?.isNumber == true || tokens.getOrNull(i + 1)?.isNumber == true)
            ) {
                return null
            }
            return month
        }

        /** A day number beside a month, and not an amount. */
        private fun dayAt(i: Int): Int? {
            if (tokens.getOrNull(i)?.isNumber != true) return null
            if (at(i + 1, Words.CURRENCY) || text(i + 1) in Words.TIMES || at(i - 1, Words.CURRENCY)) return null
            return text(i).toIntOrNull()?.takeIf { it in 1..31 }
        }

        private fun readDates(): Dates {
            var on = today
            var expected: LocalDate? = null
            val used = mutableSetOf<Int>()

            fun place(i: Int, future: LocalDate, past: LocalDate) {
                if (saysFuture(i)) expected = future else on = past
            }

            for (i in tokens.indices) {
                if (i in used) continue
                val month = monthAt(i)
                when {
                    month != null -> {
                        // "5 january", "january 5", "5th january"
                        val dayIndex = listOf(i - 1, i + 1, i - 2).firstOrNull { index ->
                            dayAt(index) != null && (index != i - 2 || at(i - 1, ORDINALS))
                        }
                        val day = dayIndex?.let { dayAt(it) }
                        if (dayIndex != null) used += dayIndex
                        used += i
                        fun inYear(year: Int) = YearMonth.of(year, month).let {
                            it.atDay(minOf(day ?: it.lengthOfMonth(), it.lengthOfMonth()))
                        }
                        val thisYear = inYear(today.year)
                        if (saysFuture(i)) {
                            expected = if (thisYear >= today) thisYear else inYear(today.year + 1)
                        } else if (day != null) {
                            on = if (thisYear <= today) thisYear else inYear(today.year - 1)
                        }
                    }
                    at(i, Words.DAY_OF_MONTH) && dayAt(i - 1) != null -> {
                        val day = dayAt(i - 1)!!
                        used += i - 1
                        fun inMonth(month: YearMonth) = month.atDay(minOf(day, month.lengthOfMonth()))
                        val now = YearMonth.from(today)
                        place(
                            i,
                            future = inMonth(now).takeIf { it >= today } ?: inMonth(now.plusMonths(1)),
                            past = inMonth(now).takeIf { it <= today } ?: inMonth(now.minusMonths(1)),
                        )
                    }
                    at(i, Words.NEXT) && at(i + 1, Words.MONTH) -> {
                        val next = YearMonth.from(today).plusMonths(1)
                        expected = next.atEndOfMonth()
                    }
                    at(i, Words.NEXT) && at(i + 1, Words.WEEK) -> expected = today.plusWeeks(1)
                    // "5 din pore", "in 5 days"
                    at(i, Words.DAYS) && dayAt(i - 1) != null -> {
                        used += i - 1
                        val days = dayAt(i - 1)!!.toLong()
                        if (at(i + 1, Words.LATER) || text(i - 2) == "in") expected = today.plusDays(days)
                    }
                    at(i, Words.TOMORROW) -> expected = today.plusDays(1)
                    at(i, Words.YESTERDAY) -> on = today.minusDays(1)
                    at(i, Words.KAL) -> place(i, today.plusDays(1), today.minusDays(1))
                    at(i, Words.PORSHU) -> place(i, today.plusDays(2), today.minusDays(2))
                }
            }
            return Dates(on, expected, used)
        }

        // ---------- Amounts ----------

        private fun readAmounts(used: Set<Int>): List<Amount> {
            val found = mutableListOf<Amount>()
            var i = 0
            while (i < tokens.size) {
                val amount = if (i in used) null else amountAt(i)
                if (amount == null) {
                    i++
                } else {
                    found += amount
                    i = amount.end
                }
            }
            return found
        }

        private fun amountAt(start: Int): Amount? {
            var paise = 0L
            var i = start
            var lastTimes = Long.MAX_VALUE
            // A bare word such as "char" needs "taka" or "hajar" beside it to be an amount.
            var certain = false
            while (true) {
                var j = i
                val half = at(j, Words.AND_HALF)
                if (half) j++
                val token = tokens.getOrNull(j)
                var number: Long? = when {
                    token == null -> null
                    token.isNumber -> Money.parse(token.text)?.paise?.takeIf { it <= LARGEST }
                    token.text in Words.ONE_AND_HALF -> 150L
                    token.text in Words.TWO_AND_HALF -> 250L
                    else -> Words.NUMBERS[token.text]?.times(100)
                }
                val digits = token?.isNumber == true && number != null
                // "সাড়ে চারশো" is 450, but "সাড়ে চার" still needs its "hajar" or "sho".
                val halfHundred = half && !digits && number != null && number >= 10_000 && number % 10_000 == 0L
                val needsTimes = half && !halfHundred || number == 150L && !digits || number == 250L && !digits
                if (number != null) {
                    j++
                    // "twenty five"
                    val ones = Words.NUMBERS[text(j)]
                    if (!digits && number in 2_000L..9_000L && number % 1_000 == 0L && ones != null && ones < 10 &&
                        text(j + 1) !in Words.TIMES
                    ) {
                        number += ones * 100
                        j++
                    }
                    if (half) number += if (halfHundred) 5_000 else 50
                    // "one point five"
                    val tenths = Words.NUMBERS[text(j + 1)] ?: text(j + 1).toLongOrNull()
                    if (!half && at(j, Words.POINT) && tenths != null && tenths in 1..9) {
                        number += tenths * 10
                        j += 2
                    }
                }
                val times = Words.TIMES[text(j)] ?: if (digits && text(j) == "k") 1_000L else null
                if (times != null && times < lastTimes &&
                    // "hajar taka" alone is one thousand.
                    (number != null || i == start && times >= 1_000 && at(j + 1, Words.CURRENCY))
                ) {
                    paise += (number ?: 100L) * times
                    if (paise > LARGEST) return null
                    lastTimes = times
                    certain = true
                    i = j + 1
                    continue
                }
                if (number != null && !needsTimes && number < lastTimes.coerceAtMost(LARGEST) * 100) {
                    val hundreds = !digits && number >= 10_000
                    if (i == start || lastTimes != Long.MAX_VALUE) {
                        if (digits && i == start && at(j, Words.COUNTS)) return null
                        // After "3 hajar" only a number of the same sentence part belongs to it.
                        paise += number
                        certain = certain || digits || hundreds
                        i = j
                        // "তিনশো চল্লিশ": the word for 300 can be followed by the rest.
                        if (hundreds && number % 10_000 == 0L) {
                            lastTimes = 100
                            continue
                        }
                    }
                }
                break
            }
            if (i == start || paise <= 0) return null
            val currency = at(i, Words.CURRENCY)
            if (!certain && !currency) return null
            return Amount(Money(paise), start, if (currency) i + 1 else i)
        }

        fun amounts(): List<SaidAmount> = readAmounts(readDates().used).map {
            val last = tokens[it.end - 1]
            SaidAmount(it.money, tokens[it.start].start, last.start + last.raw.length)
        }

        // ---------- People ----------

        fun said(name: String): SpokenPerson? {
            val key = nameKey(name.substringBefore(' '))
            if (key.length < 2 || normal(name) in Words.ALL) return null
            val spoken = tokens.indices.any { nameish(it) && nameKey(tokens[it].raw).startsWith(key) }
            return if (spoken) person(name.trim()) else null
        }

        private fun known(name: String): String? {
            val exact = people.filter { normal(it.trim()) == normal(name) }
            if (exact.size == 1) return exact.first()
            val key = nameKey(name)
            if (key.isEmpty()) return null
            val same = people.filter { nameKey(it) == key }
            if (same.isNotEmpty()) return same.singleOrNull()
            return people.filter { nameKey(it.trim().substringBefore(' ')) == key }.singleOrNull()
        }

        private fun person(name: String): SpokenPerson {
            known(name)?.let { return SpokenPerson(it, known = true) }
            return SpokenPerson(
                inEnglishLetters(name).split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) },
                known = false,
            )
        }

        private fun nameish(i: Int): Boolean {
            val token = tokens.getOrNull(i) ?: return false
            return !token.isNumber && token.raw != "," && i !in accountWords &&
                (token.text !in Words.ALL && monthAt(i) == null || known(token.raw) != null && token.text !in Words.PLAIN)
        }

        /** The name ending at [i], with [ending] letters cut off its end. */
        private fun nameEndingAt(i: Int, ending: Int = 0): SpokenPerson? {
            val last = tokens.getOrNull(i)?.raw?.dropLast(ending)?.ifEmpty { null } ?: return null
            val before = tokens.getOrNull(i - 1)?.raw
            if (before != null && nameish(i - 1)) {
                val both = "$before $last"
                if (normal(last) in Words.TITLES || known(both) != null) return person(both)
            }
            return if (ending > 0 || nameish(i)) person(last) else null
        }

        /** "Amiter", "অমিতের", "Riyar": how much of the end means "of". */
        private fun ofEnding(i: Int): Int {
            val word = tokens.getOrNull(i)?.raw ?: return 0
            if (i in accountWords || normal(word) in Words.ALL || word.length < 4) return 0
            return when {
                // "মায়ের", with either way of writing the letter.
                word.endsWith("\u09af\u09bc\u09c7\u09b0") -> 4
                word.endsWith("\u09df\u09c7\u09b0") -> 3
                word.endsWith("ের") || word.endsWith("er", ignoreCase = true) -> 2
                word.endsWith("র") -> 1
                word.endsWith("r", ignoreCase = true) && word[word.length - 2].lowercaseChar() in "aiou" -> 1
                else -> 0
            }
        }

        /** The person before "er kache" and the like, whose first word is at [i]. */
        private fun ownerBefore(i: Int): Pair<Int, SpokenPerson>? {
            if (at(i - 1, Words.OF)) return nameEndingAt(i - 2)?.let { i - 2 to it }
            val ending = ofEnding(i - 1)
            // "Amit kache" is also heard, when the "er" is lost. A saved "Tuhin" beats cutting letters.
            val whole = tokens.getOrNull(i - 1)?.raw
            if (ending > 0 && (whole == null || known(whole) == null)) {
                return nameEndingAt(i - 1, ending)?.let { i - 1 to it }
            }
            return nameEndingAt(i - 1)?.let { i - 1 to it }
        }

        /** The name after [i], skipping "to", "my" and the like. */
        private fun nameAfter(i: Int, needsCapital: Boolean = false): Pair<Int, SpokenPerson>? {
            var j = i + 1
            while (text(j) in SKIPPED) j++
            if (!nameish(j)) return null
            val raw = tokens[j].raw
            if (needsCapital && known(raw) == null && !raw[0].isUpperCase()) return null
            val next = tokens.getOrNull(j + 1)?.raw
            val both = if (next == null) null else "$raw $next"
            if (both != null && (known(both) != null || normal(next!!) in Words.TITLES)) return j to person(both)
            return j to person(raw)
        }

        private fun nameBefore(i: Int): Pair<Int, SpokenPerson>? =
            (i - 1 downTo 0).firstOrNull { nameish(it) }?.let { j -> nameEndingAt(j)?.let { j to it } }

        private fun readPeople(): List<Mention> {
            val found = mutableListOf<Mention>()
            fun add(name: Pair<Int, SpokenPerson>?, role: Role) {
                if (name != null && found.none { it.at == name.first }) found += Mention(name.first, name.second, role)
            }
            for (i in tokens.indices) {
                val word = tokens[i].raw
                when {
                    at(i, Words.TO) -> add(nameEndingAt(i - 1)?.let { i - 1 to it }, Role.TO)
                    at(i, Words.NEAR) ->
                        add(ownerBefore(i), if (at(i + 1, Words.FROM)) Role.FROM else Role.NEAR)
                    at(i, Words.FROM) && !at(i - 1, Words.NEAR) -> add(ownerBefore(i), Role.FROM)
                    at(i, Words.TOGETHER) -> add(ownerBefore(i), Role.WITH)
                    // "রাহুলকে", "Rahulke"
                    i !in accountWords && normal(word) !in Words.ALL && word.length > 3 && known(word) == null &&
                        (word.endsWith("কে") || word.endsWith("ke", ignoreCase = true) && known(word.dropLast(2)) != null) ->
                        add(nameEndingAt(i, 2)?.let { i to it }, Role.TO)
                    text(i) == "from" -> add(nameAfter(i), Role.FROM)
                    text(i) == "with" -> add(nameAfter(i), Role.WITH)
                    at(i, Words.GAVE + Words.LENT + Words.OWE) && !at(i + 1, Words.ME) ->
                        add(nameAfter(i), Role.OBJECT)
                    at(i, Words.PAID) && !at(i + 1, Words.ME) ->
                        add(nameAfter(i, needsCapital = true), Role.OBJECT)
                    text(i) == "to" -> add(nameAfter(i, needsCapital = true), Role.OBJECT)
                }
            }
            // "Amit dilo", "Rahul gave me", "Amit owes me", "Amit returned 500"
            for (i in tokens.indices) {
                val theyAct = at(i, Words.THEY_GAVE + Words.OWES + Words.THEY_WILL_GET + Words.THEY_WILL_GIVE) ||
                    at(i, Words.GAVE + Words.PAID) && at(i + 1, Words.ME) ||
                    at(i, ENGLISH_BACK) && found.isEmpty()
                if (theyAct && found.none { it.at < i }) add(nameBefore(i), Role.SUBJECT)
            }
            if (found.isEmpty()) {
                val saved = tokens.indices.filter { nameish(it) && known(tokens[it].raw) != null }
                if (saved.size == 1) add(saved.first() to person(tokens[saved.first()].raw), Role.SUBJECT)
            }
            // "Rahul ar Amit er sathe", "with Rahul and Amit"
            for (mention in found.filter { it.role == Role.WITH }) {
                var i = mention.at
                while ((at(i - 1, Words.AND) || text(i - 1) == ",") && nameish(i - 2)) {
                    i -= 2
                    add(nameEndingAt(i)?.let { i to it }, Role.WITH)
                }
                i = mention.at
                while ((at(i + 1, Words.AND) || text(i + 1) == ",") && nameish(i + 2)) {
                    i += 2
                    add(nameEndingAt(i)?.let { i to it }, Role.WITH)
                }
            }
            return found.sortedBy { it.at }
        }

        // ---------- All together ----------

        /** "Amit er kache 300 pabo", "Amit owes me 300": who owes which of the amounts. */
        private fun readShares(amounts: List<Amount>, mentions: List<Mention>): Map<Amount, SpokenPerson> {
            val shares = linkedMapOf<Amount, SpokenPerson>()
            for (verb in indices(Words.WILL_GET)) {
                val amount = amounts.lastOrNull { it.end <= verb && it !in shares } ?: continue
                val from = amounts.lastOrNull { it.end <= amount.start }?.end ?: 0
                val mention = mentions.lastOrNull { it.at in from until verb } ?: continue
                shares[amount] = mention.person
            }
            for (verb in indices(Words.OWES)) {
                val amount = amounts.firstOrNull { it.start > verb && it !in shares } ?: continue
                val mention = mentions.lastOrNull { it.at < verb } ?: nameBefore(verb)?.let { Mention(it.first, it.second, Role.SUBJECT) }
                shares[amount] = mention?.person ?: continue
            }
            return shares
        }

        fun read(): Spoken {
            val dates = readDates()
            val amounts = readAmounts(dates.used)
            val mentions = readPeople()
            val owed = readShares(amounts, mentions)
            val category = Words.CATEGORIES.firstOrNull { (_, words) -> has(words) }?.first
                ?.let { name -> categories.firstOrNull { it.name.equals(name, ignoreCase = true) } }

            val total = amounts.filter { it !in owed }.singleOrNull()
            val shared = owed.isNotEmpty() && total != null && owed.keys.map { it.money }.total() <= total.money
            val single = amounts.map { it.money }.distinct().singleOrNull()
            val base = Spoken(
                words = sentence.trim(),
                amount = if (shared) total.money else single,
                severalAmounts = !shared && single == null && amounts.isNotEmpty(),
                on = dates.on,
                expectedOn = dates.expected,
                categoryId = category?.id,
                accountId = namedAccounts.map { it.second }.distinct().singleOrNull()?.id,
            )
            if (shared) {
                val shares = owed.map { (amount, person) -> SpokenShare(person, amount.money) }
                return base.copy(kind = SpokenKind.SPENT, shares = shares, name = thing())
            }
            if (has(Words.SPLIT)) {
                val names = mentions.map { it.person }.distinct()
                if (names.isNotEmpty()) return base.copy(kind = SpokenKind.SPENT, splitWith = names, name = thing())
            }
            transfer(base)?.let { return it }

            val main = mentions.firstOrNull { it.role != Role.SUBJECT && it.role != Role.WITH }
                ?: mentions.firstOrNull { it.role == Role.SUBJECT } ?: mentions.firstOrNull()
            val kind = kindOf(main, dates.expected, category != null)
            return base.copy(
                kind = kind,
                person = main?.person,
                certain = kind != null &&
                    (kind != SpokenKind.SPENT || category != null || has(Words.SPENT + Words.GAVE + Words.PAID)),
                // "Rahul ke lunch er jonno 300 dilam" is still money given, but a category says little there.
                categoryId = base.categoryId.takeIf { kind in WITH_CATEGORY },
                name = if (kind == SpokenKind.SPENT && main == null) thing() else null,
            )
        }

        /** The first words that are no grammar, amount, date, account or person: "Biryani", "Cha ar biscuit". */
        private fun thing(): String? {
            val people = readPeople().map { it.at }
            fun fits(i: Int) = i in tokens.indices && !tokens[i].isNumber && tokens[i].raw != "," && i !in accountWords &&
                i !in people && monthAt(i) == null && tokens[i].text !in NOT_A_THING
            val from = tokens.indices.firstOrNull { fits(it) } ?: return null
            var last = from
            while (last - from < 3) {
                if (fits(last + 1)) last++ else if (at(last + 1, Words.AND) && fits(last + 2)) last += 2 else break
            }
            return (from..last).joinToString(" ") { i ->
                val word = if (MIXED.matches(normal(tokens[i].raw))) tokens[i].text else tokens[i].raw
                // "বাসে" is "বাস", which the rules know as well.
                word.dropLast(1).takeIf { word.endsWith('\u09c7') && normal(it) in THINGS } ?: word
            }.replaceFirstChar(Char::uppercase)
        }

        private fun transfer(base: Spoken): Spoken? {
            val cash = accounts.filter { it.kind == AccountKind.CASH }.minByOrNull { it.id }
            val bank = namedAccounts.map { it.second }.firstOrNull { it.kind != AccountKind.CASH }
            if (has(Words.WITHDRAW)) {
                return base.copy(
                    kind = SpokenKind.TRANSFER, accountId = bank?.id, toAccountId = cash?.id, categoryId = null,
                )
            }
            if (has(Words.DEPOSIT) && (bank != null || has(Words.CASH))) {
                return base.copy(
                    kind = SpokenKind.TRANSFER, accountId = cash?.id, toAccountId = bank?.id, categoryId = null,
                )
            }
            val named = namedAccounts.distinctBy { it.second.id }
            if (has(Words.TRANSFER) && named.size == 2) {
                val from = named.firstOrNull { (i, _) -> at(i + 1, Words.FROM) || text(i - 1) == "from" } ?: named.first()
                val to = named.first { it != from }
                return base.copy(
                    kind = SpokenKind.TRANSFER, accountId = from.second.id, toAccountId = to.second.id, categoryId = null,
                )
            }
            return null
        }

        private fun kindOf(main: Mention?, expected: LocalDate?, hasCategory: Boolean): SpokenKind? {
            // "Ayan ke 50 diyeche" with nobody else named: Ayan got it, so it is the speaker's money.
            val toThem = has(Words.THEY_GAVE) && main?.role == Role.TO && !has(Words.ME) && nameBefore(main.at) == null
            val theyGave = has(Words.THEY_GAVE) && !toThem ||
                indices(Words.GAVE + Words.PAID).any { at(it + 1, Words.ME) }
            val gave = !theyGave && (toThem || has(Words.GAVE))
            val got = has(Words.GOT) || theyGave
            // "ferot debe" and "will return" are about later, not about this payment.
            val back = indices(Words.BACK).any { i ->
                !at(i + 1, Words.THEY_WILL_GIVE) && !at(i - 1, Words.WILL) && !(at(i - 1, setOf("be", "pay")) && has(Words.WILL))
            }
            if (back) {
                val theyPaid = got || main?.role == Role.FROM ||
                    main?.role == Role.SUBJECT && !gave
                return if (theyPaid) SpokenKind.THEY_PAID_BACK else SpokenKind.I_PAID_BACK
            }
            if (has(Words.SALARY)) return SpokenKind.RECEIVED
            if (has(Words.BORROWED) || has(Words.LOAN) && (has(Words.TOOK) || got)) return SpokenKind.BORROWED
            if (has(Words.LENT) || has(Words.LOAN)) return SpokenKind.LENT
            if (main == null) {
                if (got) return SpokenKind.RECEIVED
                val said = has(Words.SPENT + Words.GAVE + Words.PAID) || hasCategory ||
                    tokens.any { !it.isNumber && it.raw != "," && it.text !in Words.ALL }
                return if (said) SpokenKind.SPENT else null
            }
            return when {
                has(Words.WILL_GET) || has(Words.OWES) -> SpokenKind.LENT
                has(Words.THEY_WILL_GET) || has(Words.OWE) -> SpokenKind.PAID_FOR_ME
                has(Words.SPENT) -> SpokenKind.SPENT
                has(Words.TOOK) -> SpokenKind.BORROWED
                got -> SpokenKind.GOT
                // Money that is expected back was lent.
                gave -> if (expected != null) SpokenKind.LENT else SpokenKind.GIVEN
                has(Words.PAID) -> if (hasCategory) SpokenKind.SPENT else null
                has(Words.THEY_WILL_GIVE) -> SpokenKind.LENT
                else -> null
            }
        }
    }

    private companion object {
        val TOKEN = Regex("""[0-9০-৯]+(?:,[0-9০-৯]+)*(?:\.[0-9০-৯]+)?|[\p{L}\p{M}\u200c\u200d]+|,""")

        val MIXED = Regex("""([a-z]{2,})[\u0980-\u09ff]+""")

        /** One hundred crore rupees, in paise. Anything larger was misheard. */
        const val LARGEST = 1_000_000_000_00L

        val FUTURE = Words.THEY_WILL_GIVE + Words.WILL
        val ENDINGS = setOf("te", "e", "er", "r", "তে", "ে", "ের", "র", "এ").map { normal(it) }.toSet()
        val AFTER_MONTH = ENDINGS + Words.MONTH
        val ORDINALS = setOf("th", "st", "nd", "rd", "of")
        val SKIPPED = setOf("to", "my", "the", "back", ",")
        val ENGLISH_BACK = setOf("returned", "repaid")
        val THINGS = Words.CATEGORIES.flatMap { it.second }.toSet()
        val NOT_A_THING = Words.ALL - THINGS + setOf(
            "morning", "evening", "night", "noon", "sokal", "sokale", "dupure", "bikele", "rate", "raate", "new",
            "সকালে", "দুপুরে", "বিকেলে", "রাতে", "সকাল", "আজকের",
        ).map { normal(it) }
        val WITH_CATEGORY = setOf(SpokenKind.SPENT, SpokenKind.PAID_FOR_ME, SpokenKind.RECEIVED)
    }
}
