package com.spendember.app.voice

import java.text.Normalizer

// The words the voice rules know, in English, Bengali written in English letters, and Bengali.
// Plain Kotlin only. To teach the app a word, add it here and add a sentence to VoiceParserTest.

/** One spelling for comparing: lower case, one way of writing each Bengali letter, plain digits. */
internal fun normal(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFC).lowercase()
        .replace("\u200c", "").replace("\u200d", "")
        .map { if (it in '০'..'৯') '0' + (it - '০') else it }.joinToString("")

private fun words(vararg lists: String): Set<String> =
    lists.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.map { normal(it) }.toSet()

internal object Words {
    val CURRENCY = words("taka tk takar rupee rupees rs inr bucks", "টাকা টাকার টাকাটা রুপি")

    // ---------- Verbs ----------
    val GAVE = words(
        "gave give given sent send dilam dilm diyechi diyechhi diechi diyechilam pathalam pathiyechi",
        "দিলাম দিয়েছি দিয়েছিলাম দিলুম পাঠালাম পাঠিয়েছি",
    )
    val PAID = words("paid pay payed")
    val GOT = words(
        "got get received receive credited pelam peyechi peyechhi peyechilam elo dhuklo dhukeche",
        "পেলাম পেয়েছি পেয়েছিলাম এলো এসেছে ঢুকলো ঢুকেছে",
    )
    val TOOK = words("took nilam niyechi niyechhi", "নিলাম নিয়েছি")
    val THEY_GAVE = words("dilo diyeche diyechhe dieche", "দিল দিলো দিয়েছে")
    val LENT = words("lent lend loaned")
    val BORROWED = words("borrowed borrow")
    val LOAN = words("loan dhar dhaar udhar", "ধার")
    val BACK = words(
        "back returned return repaid repay ferot ferat pherot phirot shodh sodh",
        "ফেরত ফেরৎ শোধ",
    )
    val WILL_GET = words("pabo paabo", "পাব পাবো")
    val THEY_WILL_GET = words("pabe paabe", "পাবে")
    val THEY_WILL_GIVE = words("debe debey dibe", "দেবে দিবে")
    val OWE = words("owe")
    val OWES = words("owes")
    val WILL = words("will")
    val SPENT = words(
        "spent spend bought buy purchased cost kinlam kinechi kinechhi khoroch khorocha kharoch khelam kheyechi laglo legeche",
        "কিনলাম কিনেছি খরচ খেলাম খেয়েছি লাগলো লাগল লেগেছে",
    )
    val SALARY = words("salary beton maine mayna bonus stipend cashback", "বেতন মাইনে মায়না বোনাস স্যালারি")
    val WITHDRAW = words("atm withdrew withdraw withdrawn tullam tulechi tulechhi", "এটিএম তুললাম তুলেছি")
    val DEPOSIT = words("deposited deposit joma", "জমা")
    val TRANSFER = words("transfer transferred", "ট্রান্সফার")
    val SPLIT = words("split shared share bhag", "ভাগ")

    /** The user did or received something already. */
    val PAST = GAVE + PAID + GOT + TOOK + THEY_GAVE + LENT + BORROWED + SPENT + WITHDRAW + DEPOSIT + TRANSFER

    // ---------- Small words around a name ----------
    val TO = words("ke", "কে")
    val OF = words("er r", "এর র")
    val NEAR = words("kache kachhe kach kachh", "কাছে কাছ")
    val FROM = words("theke thekey", "থেকে")
    val TOGETHER = words("sathe shathe songe shonge", "সাথে সঙ্গে")
    val AND = words("and ar aar o", "আর ও এবং")
    val TITLES = words("da di dada didi bhai kaku kaka mama mashi pishi", "দা দি দাদা দিদি ভাই কাকু কাকা মামা মাসি পিসি")

    // ---------- Accounts ----------
    val CASH = words("cash nogod nagad", "ক্যাশ নগদ ক্যাশে নগদে")
    val BANK = words("bank", "ব্যাংক ব্যাঙ্ক ব্যাংকে ব্যাঙ্কে")

    /** How speech recognition writes bank names in Bengali. */
    val BANK_NAMES = mapOf(
        "এসবিআই" to "sbi", "পিএনবি" to "pnb", "এইচডিএফসি" to "hdfc", "আইসিআইসিআই" to "icici",
        "এক্সিস" to "axis", "কোটাক" to "kotak", "বন্ধন" to "bandhan", "কানাড়া" to "canara", "পেটিএম" to "paytm",
    ).mapKeys { normal(it.key) }

    // ---------- Dates ----------
    val MONTHS: Map<String, Int> = listOf(
        "january jan januari জানুয়ারি জানুয়ারী",
        "february feb ফেব্রুয়ারি ফেব্রুয়ারী",
        "march মার্চ",
        "april apr এপ্রিল",
        "may মে",
        "june jun জুন",
        "july jul জুলাই",
        "august aug আগস্ট অগাস্ট আগষ্ট",
        "september sept sep সেপ্টেম্বর",
        "october oct অক্টোবর",
        "november nov নভেম্বর",
        "december dec ডিসেম্বর",
    ).flatMapIndexed { index, names -> words(names).map { it to index + 1 } }.toMap()
    val DAY_OF_MONTH = words("tarikh tarikhe tarik", "তারিখ তারিখে")
    val NEXT = words("next porer samner agami", "পরের সামনের আগামী")
    val MONTH = words("month mase mash maash mashe", "মাসে মাস")
    val WEEK = words("week soptahe shoptahe", "সপ্তাহে সপ্তাহ")
    val DAYS = words("day days din diner", "দিন দিনের")
    val LATER = words("por pore", "পর পরে")
    val TODAY = words("today aaj aj", "আজ আজকে")
    val YESTERDAY = words("yesterday gotokal gatokal", "গতকাল")
    val TOMORROW = words("tomorrow agamikal", "আগামীকাল")

    /** "kal" is both yesterday and tomorrow; the verb decides. */
    val KAL = words("kal kalke", "কাল কালকে")
    val PORSHU = words("porshu parshu", "পরশু")
    val BY = words("by before", "আগে")

    // ---------- Numbers ----------
    private val ONES = listOf(
        "one ek এক",
        "two dui du দুই দু",
        "three tin teen তিন",
        "four char চার",
        "five panch paanch পাঁচ",
        "six chhoy choy ছয় ছ",
        "seven shat saat সাত",
        "eight aat আট",
        "nine noy নয় ন",
    )
    val NUMBERS: Map<String, Long> = buildMap {
        ONES.forEachIndexed { index, names -> words(names).forEach { put(it, index + 1L) } }
        listOf(
            10L to "ten dosh দশ", 11L to "eleven egaro এগারো", 12L to "twelve baro বারো",
            13L to "thirteen tero তেরো", 14L to "fourteen choddo চোদ্দ চৌদ্দ", 15L to "fifteen ponero পনেরো",
            16L to "sixteen sholo ষোলো ষোল", 17L to "seventeen shotero সতেরো", 18L to "eighteen atharo আঠারো",
            19L to "nineteen unish উনিশ", 20L to "twenty kuri bish কুড়ি বিশ", 25L to "pochish পঁচিশ",
            30L to "thirty tirish trish তিরিশ ত্রিশ", 35L to "poytrish পঁয়ত্রিশ", 40L to "forty chollish চল্লিশ",
            45L to "poytallish পঁয়তাল্লিশ", 50L to "fifty ponchash পঞ্চাশ", 55L to "ponchanno পঞ্চান্ন",
            60L to "sixty shat ষাট", 65L to "poyshotti পঁয়ষট্টি", 70L to "seventy shottor সত্তর",
            75L to "pochattor পঁচাত্তর", 80L to "eighty ashi আশি", 85L to "pochashi পঁচাশি",
            90L to "ninety nobboi নব্বই", 95L to "pochanobboi পঁচানব্বই",
            21L to "একুশ", 22L to "বাইশ", 23L to "তেইশ", 24L to "চব্বিশ", 26L to "ছাব্বিশ",
            27L to "সাতাশ", 28L to "আটাশ আঠাশ", 29L to "উনত্রিশ ঊনত্রিশ", 31L to "একত্রিশ", 32L to "বত্রিশ",
            33L to "তেত্রিশ", 34L to "চৌত্রিশ", 36L to "ছত্রিশ", 37L to "সাঁইত্রিশ", 38L to "আটত্রিশ",
            39L to "উনচল্লিশ ঊনচল্লিশ", 41L to "একচল্লিশ", 42L to "বিয়াল্লিশ", 43L to "তেতাল্লিশ", 44L to "চুয়াল্লিশ",
            46L to "ছেচল্লিশ", 47L to "সাতচল্লিশ", 48L to "আটচল্লিশ", 49L to "উনপঞ্চাশ ঊনপঞ্চাশ", 51L to "একান্ন",
            52L to "বাহান্ন", 53L to "তিপ্পান্ন", 54L to "চুয়ান্ন", 56L to "ছাপ্পান্ন", 57L to "সাতান্ন",
            58L to "আটান্ন", 59L to "উনষাট ঊনষাট", 61L to "একষট্টি", 62L to "বাষট্টি", 63L to "তেষট্টি",
            64L to "চৌষট্টি", 66L to "ছেষট্টি", 67L to "সাতষট্টি", 68L to "আটষট্টি", 69L to "উনসত্তর ঊনসত্তর",
            71L to "একাত্তর", 72L to "বাহাত্তর", 73L to "তিয়াত্তর", 74L to "চুয়াত্তর", 76L to "ছিয়াত্তর",
            77L to "সাতাত্তর", 78L to "আটাত্তর", 79L to "উনআশি ঊনআশি", 81L to "একাশি", 82L to "বিরাশি",
            83L to "তিরাশি", 84L to "চুরাশি", 86L to "ছিয়াশি", 87L to "সাতাশি", 88L to "অষ্টআশি অষ্টাশি",
            89L to "উননব্বই ঊননব্বই", 91L to "একানব্বই", 92L to "বিরানব্বই", 93L to "তিরানব্বই", 94L to "চুরানব্বই",
            96L to "ছিয়ানব্বই", 97L to "সাতানব্বই", 98L to "আটানব্বই", 99L to "নিরানব্বই",
            // Before "hundred" or "thousand" only 7 is meant, so "shat" stays 7.
        ).forEach { (value, names) -> words(names).forEach { putIfAbsent(it, value) } }
        words("dersho dershoo দেড়শো দেড়শ").forEach { put(it, 150L) }
        words("araisho araishoo আড়াইশো আড়াইশ").forEach { put(it, 250L) }
        // "panchsho", "পাঁচশো"
        ONES.forEachIndexed { index, names ->
            words(names).forEach { one ->
                val bengali = one.any { it in '\u0980'..'\u09ff' }
                (if (bengali) listOf("শো", "শ", "শত") else listOf("sho", "shoo", "so")).forEach {
                    put(normal(one + it), (index + 1) * 100L)
                }
            }
        }
    }
    val TIMES: Map<String, Long> = buildMap {
        words("hundred hundreds sho shoo", "শো শ শত").forEach { put(it, 100L) }
        words("thousand thousands hajar hazar hajaar hazaar", "হাজার").forEach { put(it, 1_000L) }
        words("lakh lakhs lac", "লাখ লক্ষ").forEach { put(it, 100_000L) }
    }
    val ONE_AND_HALF = words("der der", "দেড়")
    val TWO_AND_HALF = words("arai aarai", "আড়াই")
    val AND_HALF = words("sare share saare", "সাড়ে")

    /** After a number these mean it is not money: "2 ta", "5 jon", "3 kg". */
    val COUNTS = words(
        "ta te ti jon kg kilo litre plate piece pieces th st nd rd people persons times bar am pm",
        "টা টি জন কেজি লিটার প্লেট পিস বার",
    ) + DAYS + DAY_OF_MONTH + WEEK + MONTH

    // ---------- What the money was for ----------

    /** In the order they are tried, so "bus bhara" is transport and not rent. */
    val CATEGORIES: List<Pair<String, Set<String>>> = listOf(
        "Phone instalment" to words("emi kisti instalment installment", "কিস্তি ইএমআই"),
        "Transport" to words(
            "metro bus auto toto uber ola rapido taxi cab train petrol diesel rickshaw ticket",
            "মেট্রো বাস অটো টোটো উবার ট্যাক্সি ট্রেন পেট্রোল রিকশা রিক্সা টিকিট বাসে অটোতে ট্রেনে",
        ),
        "Groceries" to words(
            "groceries grocery bazar bajar sobji shobji vegetables vegetable milk dudh dim eggs mudi",
            "বাজার বাজারে বাজারের সবজি দুধ ডিম মুদি",
        ),
        "Food" to words(
            "food cha tea chai coffee biriyani biryani lunch dinner breakfast tiffin khabar snacks swiggy zomato restaurant mishti canteen thali pizza",
            "খাবার চা কফি বিরিয়ানি লাঞ্চ ডিনার টিফিন মিষ্টি জলখাবার ক্যান্টিন ক্যান্টিনে থালি পিৎজা",
        ),
        "Rent" to words("rent bhara vara", "ভাড়া"),
        "Health" to words("medicine medicines doctor hospital oshudh osudh", "ওষুধ ডাক্তার হাসপাতাল"),
        "Bills" to words(
            "bill bills recharge electricity electric wifi internet current gas",
            "বিল রিচার্জ ইলেকট্রিক কারেন্ট গ্যাস ইন্টারনেট",
        ),
        "Entertainment" to words("movie cinema netflix hotstar concert", "সিনেমা মুভি"),
        "Shopping" to words("shopping amazon flipkart myntra shoes clothes jama juto", "শপিং জামা জুতো"),
    )

    /** Words that are never a name. */
    val PLAIN = words(
        "i me my mine we us our you your he she him her them they it its this that the a an for to from of in on at " +
            "with is was be some money amount only just also when then so upi gpay phonepe online",
        "ami amar amake amra tumi e te ta jonno jonne holo hoyeche korlam korechi din ektu moddhe",
        "আমি আমার আমাকে আমরা তুমি এ তে টা জন্য জন্যে হলো হল হয়েছে করলাম করেছি একটু মধ্যে",
    )
    val ME = words("me amake", "আমাকে আমায়")

    val ALL: Set<String> = PLAIN + ME + CURRENCY + PAST + LOAN + BACK + WILL_GET + THEY_WILL_GET +
        THEY_WILL_GIVE + OWE + OWES + WILL + SALARY + SPLIT + TO + OF + NEAR + FROM + TOGETHER + AND + CASH + BANK +
        BANK_NAMES.keys + MONTHS.keys + NEXT + LATER + TODAY + YESTERDAY + TOMORROW + KAL + PORSHU + BY +
        NUMBERS.keys + TIMES.keys + ONE_AND_HALF + TWO_AND_HALF + AND_HALF + COUNTS +
        CATEGORIES.flatMap { it.second }
}

// ---------- Names ----------

private val LETTERS: Map<Char, String> = mapOf(
    'অ' to "a", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u", 'ঋ' to "ri", 'এ' to "e", 'ঐ' to "oi",
    'ও' to "o", 'ঔ' to "ou", 'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng", 'চ' to "ch",
    'ছ' to "chh", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n", 'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh",
    'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n", 'প' to "p", 'ফ' to "ph",
    'ব' to "b", 'ভ' to "bh", 'ম' to "m", 'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
    'স' to "s", 'হ' to "h", 'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u", 'ূ' to "u", 'ৃ' to "ri",
    'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou", 'ং' to "ng", 'ৎ' to "t",
)
private const val HASANT = '\u09cd'
private const val NUKTA = '\u09bc'

/** The model sometimes writes Bengali in Hindi letters. The two alphabets have the same order. */
internal fun inBengaliLetters(text: String): String = text.map { char ->
    when (char) {
        'व' -> 'ব'
        '।' -> char
        in '\u0901'..'\u096f' -> (char + 0x80).takeIf { it.isDefined() } ?: char
        else -> char
    }
}.joinToString("")

internal fun isBengali(text: String) = text.any { it in '\u0980'..'\u09ff' }

/** "রাহুল" as "rahul". Text already in English letters is returned as it is. */
internal fun inEnglishLetters(text: String): String {
    if (!isBengali(text)) return text
    val source = Normalizer.normalize(text, Normalizer.Form.NFC)
    val out = StringBuilder()
    source.forEachIndexed { i, char ->
        val letters = LETTERS[char] ?: return@forEachIndexed
        val dotted = source.getOrNull(i + 1) == NUKTA
        out.append(if (dotted) (if (char == 'য') "y" else "r") else letters)
        // A consonant followed by another consonant carries an unwritten "a".
        val next = source.getOrNull(if (dotted) i + 2 else i + 1)
        if (char in 'ক'..'হ' && next != null && next != HASANT && next in 'ক'..'হ') out.append('a')
    }
    return out.toString()
}

/** Two spellings of one name give the same key: "Sourav", "Saurabh" and "সৌরভ". */
internal fun nameKey(name: String): String {
    var key = inEnglishLetters(normal(name)).filter { it in 'a'..'z' }
    listOf(
        "ee" to "i", "oo" to "u", "chh" to "c", "ch" to "c", "sh" to "s", "kh" to "k", "gh" to "g", "jh" to "j",
        "th" to "t", "dh" to "d", "ph" to "f", "bh" to "b", "v" to "b", "w" to "b", "z" to "j", "o" to "a", "y" to "",
    ).forEach { (from, to) -> key = key.replace(from, to) }
    return key.fold("") { done, char -> if (done.lastOrNull() == char) done else done + char }
}
