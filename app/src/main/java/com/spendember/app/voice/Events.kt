package com.spendember.app.voice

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

/** What a sentence is asked with, whichever model reads it. */
val EVENT_INSTRUCTIONS = """
    You split a spoken note about the speaker's money, in mixed Bengali and English, into its money events. Write one line for each event, in the order said:
    words | kind | person

    words = the part of the note about this event, copied exactly, with its amount.
    person = only the name, without the endings ke, er, r, কে, ের, র. Write - if there is none.
    kind = one of:
    spent: the speaker bought or paid for something, also "khoroch", "recharge"
    gave: the speaker gave money to a person. The person has ke or কে
    got: a person gave money to the speaker: "amake dilo", "gave me", "kach theke pelam"
    lent: the speaker gave a loan: "dhar dilam"
    borrowed: the speaker took a loan: "dhar nilam"
    returned_to_me: a person returned money: "ferot dilo"
    i_returned: the speaker returned money to a person who has ke or কে: "ferot dilam"
    owes_me: the speaker will get money from a person: "pabo"
    i_owe: a person will get money from the speaker: "pabe"
    income: salary
    transfer: cash from an ATM or bank, or a deposit

    Every amount in the note belongs to exactly one line. Never leave one out and never add amounts together. The same amount can come twice. When money will come back belongs to the same line. If there is no money event, write only: none

    Note: cha 20 taka, Sumit ke 300 taka dilam porer mashe debe
    cha 20 taka | spent | -
    Sumit ke 300 taka dilam porer mashe debe | gave | Sumit
    Note: বাসে 40 টাকা লাগলো আর ফল কিনলাম 150 টাকার। তনুকে 40 টাকা দিয়েছে।
    বাসে 40 টাকা লাগলো | spent | -
    ফল কিনলাম 150 টাকার | spent | -
    তনুকে 40 টাকা দিয়েছে | gave | তনু
    Note: pizza 800, মিতার কাছে 200 পাবো
    pizza 800 | spent | -
    মিতার কাছে 200 পাবো | owes_me | মিতা
    Note: Sumit gave me 60. bonus পেলাম 5000
    Sumit gave me 60 | got | Sumit
    bonus পেলাম 5000 | income | -
""".trimIndent()

fun noteOf(sentence: String) = "Note: ${sentence.take(400)}"
