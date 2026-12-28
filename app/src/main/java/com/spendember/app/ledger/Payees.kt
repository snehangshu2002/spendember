package com.spendember.app.ledger

// Plain Kotlin only, like the rest of this package.

private val SPACES = Regex("\\s+")

/** Words of a UPI string that say how money moved, not to whom. */
private val UPI_MARKS = setOf("upi", "dr", "cr", "p2a", "p2m")

/**
 * The text a payee rule is kept and looked up under. Case, spacing and reference numbers change
 * from one payment to the next, the name does not. When unsure the text is kept, because a rule that
 * misses is harmless and one that fits another payee is not.
 */
fun normalisePayee(text: String?): String? {
    val clean = text.orEmpty().trim().replace(SPACES, " ").lowercase()
    if (clean.isEmpty()) return null

    // "UPI/123456789012/Name/bank": only with the reference number is this surely that layout.
    val parts = clean.split('/').map { it.trim() }
    if (parts.first() == "upi" && parts.any(::isReference)) {
        val name = parts.firstOrNull { it !in UPI_MARKS && it.isNotEmpty() && !isReference(it) }
        if (name != null && name.count(Char::isLetter) >= 3) return name
    }

    // Long numbers standing alone are references. Short ones can be part of a name.
    val words = clean.split(' ').filterNot(::isReference)
    return words.joinToString(" ").takeIf { rest -> rest.any(Char::isLetter) } ?: clean
}

private fun isReference(word: String) = word.length >= 8 && word.all(Char::isDigit)
