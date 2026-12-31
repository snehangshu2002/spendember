package com.spendember.app.ui

import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardsTest {
    private fun account(id: Long, name: String, kind: AccountKind) = Account(id = id, name = name, kind = kind, openingAt = Instant.EPOCH)

    @Test
    fun everyKindHasItsOwnFinishes() {
        val finishes = cardFinishes(
            listOf(
                account(4, "Paytm Wallet", AccountKind.WALLET), account(3, "Axis Ace", AccountKind.BANK),
                account(2, "SBI Savings", AccountKind.BANK), account(1, "Cash", AccountKind.CASH),
                account(5, "HDFC credit card", AccountKind.BANK),
            ),
        )
        assertEquals(
            mapOf(1L to CardFinish.BRONZE, 2L to CardFinish.TEAL, 3L to CardFinish.PLUM, 4L to CardFinish.SAPPHIRE, 5L to CardFinish.PLUM),
            finishes,
        )
    }

    @Test
    fun onlyABankAccountCalledSoIsACreditCard() {
        assertTrue(isCredit(account(1, "HDFC Credit", AccountKind.BANK)))
        assertFalse(isCredit(account(1, "Axis Ace", AccountKind.BANK)))
        assertFalse(isCredit(account(1, "Store credit", AccountKind.WALLET)))
    }

    @Test
    fun monogramsAreShort() {
        assertEquals("SBI", monogram("SBI Savings"))
        assertEquals("AA", monogram("Axis Ace"))
        assertEquals("K", monogram("kotak"))
        assertEquals("", monogram(" "))
    }

    /** While the balance counts, it keeps its number of digits, so nothing moves sideways. */
    @Test
    fun countingStartsWithAsManyDigits() {
        listOf(100L, 99_900L, 100_000L, 7_347_150L, 15_682_700L, -4_250_000L).forEach {
            assertEquals((it / 100).toString().length, (sameLength(it) / 100).toString().length)
        }
    }

    /** From the second of four cards. */
    private fun stop(moved: Float, speed: Float, from: Int = 1) = stopAt(from, last = 3, moved, speed)

    @Test
    fun aShortSlowPullReturns() {
        assertEquals(1, stop(0.17f, 0.3f))
        assertEquals(1, stop(-0.17f, -0.3f))
        assertEquals(1, stop(0f, 0f))
    }

    @Test
    fun aLongPullMovesHoweverSlow() {
        assertEquals(2, stop(0.6f, 0.2f))
        assertEquals(0, stop(-0.6f, -0.2f))
        // A phone that is late with its touches reports no speed.
        assertEquals(2, stop(0.4f, 0f))
    }

    @Test
    fun aFlickMovesOneCard() {
        assertEquals(2, stop(0.1f, 3f))
        assertEquals(0, stop(-0.1f, -3f))
    }

    @Test
    fun neverMoreThanOneCard() {
        assertEquals(1, stop(1.4f, 20f, from = 0))
        assertEquals(2, stop(-1.4f, -20f, from = 3))
    }

    @Test
    fun theCardsEndAtBothSides() {
        assertEquals(0, stop(-0.8f, -5f, from = 0))
        assertEquals(3, stop(0.8f, 5f, from = 3))
        assertEquals(0, stopAt(from = 0, last = 0, moved = 0.8f, speed = 5f))
    }

    /** A speed that says the opposite cannot undo a clear pull, and does not turn a short one around. */
    @Test
    fun aWrongSpeedChangesNothing() {
        assertEquals(2, stop(0.6f, -5f))
        assertEquals(0, stop(-0.6f, 5f))
        assertEquals(1, stop(0.17f, -5f))
    }
}
