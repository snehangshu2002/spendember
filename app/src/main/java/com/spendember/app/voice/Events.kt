package com.spendember.app.voice

import com.spendember.app.core.Money

// One recording can hold several events. The fixed rules find every amount, and each amount becomes
// one event. A language model may help to say what each event was, but it can never add an amount, a
// name or an event, and it can never leave one out. Plain Kotlin only.

/** What a model said about one event: "words | kind | person". */
private class Hint(val words: String, val kind: SpokenKind, val person: String?)

private val KINDS = mapOf(
    "spent" to SpokenKind.SPENT,
    "gave" to SpokenKind.GIVEN,
    "got" to SpokenKind.GOT,
    "lent" to SpokenKind.LENT,
    "borrowed" to SpokenKind.BORROWED,
    "returned_to_me" to SpokenKind.THEY_PAID_BACK,
    "i_returned" to SpokenKind.I_PAID_BACK,
    "owes_me" to SpokenKind.LENT,
    "i_owe" to SpokenKind.PAID_FOR_ME,
    "income" to SpokenKind.RECEIVED,
    "transfer" to SpokenKind.TRANSFER,
)
private val MONEY_OUT = setOf(SpokenKind.SPENT, SpokenKind.GIVEN, SpokenKind.LENT, SpokenKind.I_PAID_BACK)
private val MONEY_IN = setOf(SpokenKind.GOT, SpokenKind.RECEIVED, SpokenKind.BORROWED, SpokenKind.THEY_PAID_BACK)
private val WITHOUT_PERSON = setOf(SpokenKind.SPENT, SpokenKind.RECEIVED, SpokenKind.TRANSFER)

private val STOP = Regex("""[।.?!\n]+(?=\s|$)|,""")
private val AND = Regex("""\s(?:ar|aar|and|then|tarpor|আর|এবং|তারপর)\s""", RegexOption.IGNORE_CASE)

/** One text from two hearings of a recording, and the amounts on which the two do not agree. */
class Agreed(val text: String, val unsure: Set<Money>)

fun VoiceParser.agreed(words: String, digits: String): Agreed {
    val inWords = amountsIn(words).map { it.money }
    val inDigits = amountsIn(digits).map { it.money }
    // An amount that only one of them heard must not get lost.
    val useDigits = inDigits.size > inWords.size
    val others = (if (useDigits) inWords else inDigits).toMutableList()
    val unsure = (if (useDigits) inDigits else inWords).filterNot { others.remove(it) }.toSet()
    return Agreed(if (useDigits) digits else words, unsure)
}

/** Leaves out every amount that was not heard clearly, so that the card asks for it. */
fun List<Spoken>.without(unsure: Set<Money>): List<Spoken> = map { spoken ->
    val said = listOfNotNull(spoken.amount) + spoken.shares.map { it.amount }
    if (said.none { it in unsure }) spoken else spoken.copy(amount = null, shares = emptyList(), unclearAmount = true)
}

/** True when the rules alone understand every event in [sentence]. */
fun VoiceParser.isClear(sentence: String): Boolean = events(sentence).all { it.certain && it.amount != null }

/** Every event in [sentence], in the order said. [answer] is what the model wrote, if there is one. */
fun VoiceParser.events(sentence: String, answer: String? = null): List<Spoken> {
    val hints = hintsIn(answer)
    val whole = parse(sentence)
    val amounts = amountsIn(sentence)
    if (amounts.size < 2) {
        val hint = hints.firstOrNull { amountsIn(it.words).isNotEmpty() } ?: hints.firstOrNull()
        val nothing = answer?.trim() == "none" && amounts.isEmpty() && whole.kind == SpokenKind.SPENT
        return listOf(if (nothing) whole.copy(kind = null) else checked(whole, hint, sentence))
    }
    // "Biriyani 900, Amit er kache 300 pabo" is one bill.
    if (whole.shares.size == amounts.size - 1) return listOf(whole)

    val pieces = mutableListOf<String>()
    for (piece in cut(sentence, amounts)) {
        val joined = pieces.lastOrNull()?.let { "$it, $piece" }
        if (joined != null && parse(joined).shares.size == amountsIn(joined).size - 1) {
            pieces[pieces.lastIndex] = joined
        } else {
            pieces += piece
        }
    }
    var from = 0
    val hintOf = arrayOfNulls<Hint>(pieces.size)
    for (hint in hints) {
        val money = amountsIn(hint.words).singleOrNull()?.money ?: continue
        val at = (from until pieces.size).firstOrNull { i -> amountsIn(pieces[i]).singleOrNull()?.money == money } ?: continue
        hintOf[at] = hint
        from = at + 1
    }
    return pieces.mapIndexed { i, piece -> checked(parse(piece), hintOf[i], piece) }
}

/** One piece for each amount. Cuts at the last stop between two amounts. */
private fun cut(sentence: String, amounts: List<SaidAmount>): List<String> {
    val cuts = amounts.zipWithNext { a, b ->
        val between = sentence.substring(a.end, b.start)
        val stop = STOP.findAll(between).lastOrNull() ?: AND.findAll(between).lastOrNull()
        a.end + (stop?.range?.last?.plus(1) ?: 0)
    }
    return (listOf(0) + cuts + sentence.length).zipWithNext { a, b -> sentence.substring(a, b).trim(' ', ',', '\n') }
}

private fun hintsIn(answer: String?): List<Hint> = answer.orEmpty().lines().mapNotNull { line ->
    val parts = line.split('|').map { it.trim() }
    val kind = parts.getOrNull(1)?.let { KINDS[it.lowercase()] }
    if (parts.size != 3 || kind == null) null
    else Hint(parts[0], kind, parts[2].takeIf { it.isNotEmpty() && it != "-" })
}

/** The rules decide. The model fills what they left open, and a clash about direction is asked. */
private fun VoiceParser.checked(spoken: Spoken, hint: Hint?, words: String): Spoken {
    if (hint == null || spoken.shares.isNotEmpty() || spoken.splitWith.isNotEmpty()) return spoken
    val person = spoken.person ?: hint.person?.let { personSaid(it, words) }
    val rule = spoken.kind
    return when {
        rule == null -> {
            val known = person != null || hint.kind in WITHOUT_PERSON
            // "500" alone says nothing, whatever a model makes of it.
            if (known && words.any { it.isLetter() }) spoken.copy(kind = hint.kind, person = person) else spoken
        }
        rule in MONEY_OUT && hint.kind in MONEY_IN || rule in MONEY_IN && hint.kind in MONEY_OUT ->
            spoken.copy(kind = null, person = person)
        // The rules saw no name, so they took it for spending.
        rule == SpokenKind.SPENT && spoken.person == null && person != null && hint.kind !in WITHOUT_PERSON ->
            spoken.copy(kind = hint.kind, person = person, categoryId = null)
        else -> spoken
    }
}
