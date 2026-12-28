package com.moneytrail.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun moneyParsesIndianFormats() {
        assertEquals(Money(10_000_050), Money.parse("1,00,000.50"))
        assertEquals(Money(10_000_000), Money.parse("100,000"))
        assertEquals(Money(2_000), Money.parse("₹20"))
        assertEquals(Money(123_400), Money.parse(" ₹ 1,234 "))
        assertEquals(Money(1_250), Money.parse("12.5"))

        assertEquals(Money(1_234_567_800), Money.parse("1,23,45,678"))

        // A comma is never a decimal point, so this must not become 1,250 rupees.
        assertNull(Money.parse("12,50"))
        assertNull(Money.parse("1,2345"))
        assertNull(Money.parse("1.234"))
        assertNull(Money.parse(""))
        assertNull(Money.parse("-5"))
        assertNull(Money.parse("12abc"))
    }

    @Test
    fun formatUsesIndianGrouping() {
        assertEquals("₹999", Money.rupees(999).format())
        assertEquals("₹1,00,000", Money.rupees(100_000).format())
        assertEquals("₹1,23,45,678", Money.rupees(12_345_678).format())
        assertEquals("₹1,23,456.50", Money(12_345_650).format())
        assertEquals("₹0.05", Money(5).format())
        assertEquals("-₹5,000", Money.rupees(-5_000).format())
    }

    @Test
    fun splitEvenlyKeepsEveryPaisa() {
        assertEquals(listOf(Money(3_334), Money(3_333), Money(3_333)), Money(10_000).splitEvenly(3))
        assertEquals(listOf(Money(-34), Money(-33), Money(-33)), Money(-100).splitEvenly(3))
        assertEquals(List(5) { Money.rupees(2_000) }, Money.rupees(10_000).splitEvenly(5))
    }
}
