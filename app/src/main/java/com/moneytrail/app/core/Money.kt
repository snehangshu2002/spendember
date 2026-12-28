package com.moneytrail.app.core

import java.math.BigDecimal

/** An amount in whole paise. Never use Double or Float for money. */
@JvmInline
value class Money(val paise: Long) : Comparable<Money> {
    operator fun plus(other: Money) = Money(Math.addExact(paise, other.paise))
    operator fun minus(other: Money) = Money(Math.subtractExact(paise, other.paise))
    operator fun unaryMinus() = Money(Math.negateExact(paise))
    override fun compareTo(other: Money) = paise.compareTo(other.paise)

    val isPositive get() = paise > 0

    /** Shares the amount equally. Leftover paise go to the first parts, so nothing is lost. */
    fun splitEvenly(parts: Int): List<Money> {
        require(parts > 0) { "parts must be positive" }
        val base = paise / parts
        val extra = paise % parts
        return List(parts) { i ->
            Money(base + if (i < Math.abs(extra)) java.lang.Long.signum(extra).toLong() else 0L)
        }
    }

    /** Indian grouping, for example ₹1,23,456.50. Whole rupees show no decimals. */
    fun format(): String {
        val abs = BigDecimal.valueOf(paise, 2).abs()
        val rupees = abs.toBigInteger().toString()
        val fraction = abs.remainder(BigDecimal.ONE).movePointRight(2).toInt()
        val grouped = if (rupees.length <= 3) rupees else {
            val head = rupees.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
            head + "," + rupees.takeLast(3)
        }
        val decimals = if (fraction == 0) "" else "." + fraction.toString().padStart(2, '0')
        return (if (paise < 0) "−" else "") + "₹" + grouped + decimals
    }

    override fun toString() = format()

    companion object {
        val ZERO = Money(0)
        // Plain digits, Indian grouping (1,00,000) or western grouping (100,000). "12,50" is refused.
        private val AMOUNT =
            Regex("""(\d{1,13}|\d{1,2}(?:,\d{2})*,\d{3}|\d{1,3}(?:,\d{3})+)(?:\.(\d{1,2}))?""")

        fun rupees(value: Long) = Money(Math.multiplyExact(value, 100L))

        /** Reads text such as "1,00,000.50" or "₹20". Returns null for anything unclear. */
        fun parse(text: String): Money? {
            val clean = text.trim().removePrefix("₹").trim()
            val match = AMOUNT.matchEntire(clean) ?: return null
            val digits = match.groupValues[1].replace(",", "")
            if (digits.length > 13) return null
            val fraction = match.groupValues[2].padEnd(2, '0')
            return Money(digits.toLong() * 100 + fraction.toLong())
        }
    }
}

fun Iterable<Money>.total(): Money = fold(Money.ZERO) { sum, m -> sum + m }
