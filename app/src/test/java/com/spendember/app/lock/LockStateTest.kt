package com.spendember.app.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockStateTest {
    private val start = 1_000_000L

    /** An app that was unlocked and is in front. */
    private fun open() = LockState().apply { unlock() }

    private fun LockState.locked() = isLocked(on = true)

    @Test
    fun aNewProcessIsLocked() {
        assertTrue(LockState().locked())
        // Coming to the front changes nothing about that.
        val state = LockState()
        state.cameBack(start, LockWait.FIVE_MINUTES)
        assertTrue(state.locked())
    }

    @Test
    fun nothingIsLockedWhileTheSettingIsOff() {
        val state = LockState()
        assertFalse(state.isLocked(on = false))
        state.left(start, LockWait.AT_ONCE)
        state.screenOff(start, LockWait.AT_ONCE)
        state.cameBack(start + TRIP_MILLIS, LockWait.AT_ONCE)
        assertFalse(state.isLocked(on = false))
    }

    @Test
    fun atOnceLocksAsSoonAsTheAppIsLeft() {
        val state = open()

        state.left(start, LockWait.AT_ONCE)

        assertTrue(state.locked())
    }

    @Test
    fun eachWaitLocksExactlyWhenItIsOver() {
        for (wait in listOf(LockWait.ONE_MINUTE, LockWait.FIVE_MINUTES)) {
            val before = open()
            before.left(start, wait)
            assertFalse(before.locked())
            assertTrue(before.cameBack(start + wait.millis - 1, wait))
            assertFalse(wait.name, before.locked())

            val after = open()
            after.left(start, wait)
            after.cameBack(start + wait.millis, wait)
            assertTrue(wait.name, after.locked())
        }
    }

    @Test
    fun theWaitsAreNoneOneAndFiveMinutes() {
        assertEquals(listOf(0L, 60_000L, 300_000L), LockWait.entries.map { it.millis })
    }

    @Test
    fun eachTimeAwayIsCountedOnItsOwn() {
        val state = open()
        state.left(start, LockWait.ONE_MINUTE)
        state.cameBack(start + 50_000, LockWait.ONE_MINUTE)
        state.left(start + 60_000, LockWait.ONE_MINUTE)
        state.cameBack(start + 100_000, LockWait.ONE_MINUTE)

        assertFalse(state.locked())
    }

    @Test
    fun aTripOfTheAppsOwnDoesNotLockOnReturn() {
        for (wait in LockWait.entries) {
            val state = open()
            state.startTrip(start)
            state.left(start + 1, wait)

            assertFalse(state.cameBack(start + TRIP_MILLIS - 1, wait))

            assertFalse(wait.name, state.locked())
        }
    }

    @Test
    fun theAllowanceIsUsedUpByOneReturn() {
        val state = open()
        state.startTrip(start)
        state.left(start, LockWait.AT_ONCE)
        state.cameBack(start + 1_000, LockWait.AT_ONCE)

        state.left(start + 2_000, LockWait.AT_ONCE)

        assertTrue(state.locked())
    }

    @Test
    fun theAllowanceExpires() {
        for (wait in LockWait.entries) {
            val state = open()
            state.startTrip(start)
            state.left(start, wait)

            assertTrue(state.cameBack(start + TRIP_MILLIS, wait))

            assertTrue(wait.name, state.locked())
        }
    }

    @Test
    fun screenOffEndsTheTrip() {
        val atOnce = open()
        atOnce.startTrip(start)
        atOnce.left(start, LockWait.AT_ONCE)
        atOnce.screenOff(start + 1_000, LockWait.AT_ONCE)
        assertTrue(atOnce.locked())

        val timed = open()
        timed.startTrip(start)
        timed.left(start, LockWait.ONE_MINUTE)
        timed.screenOff(start + 1_000, LockWait.ONE_MINUTE)
        // The minute counts from when the app was left, not from when the screen went off.
        timed.cameBack(start + 60_000, LockWait.ONE_MINUTE)
        assertTrue(timed.locked())
    }

    @Test
    fun screenOffCountsAsLeaving() {
        val atOnce = open()
        atOnce.screenOff(start, LockWait.AT_ONCE)
        assertTrue(atOnce.locked())

        val timed = open()
        timed.screenOff(start, LockWait.ONE_MINUTE)
        // The screen's own stop comes after and must not restart the minute.
        timed.left(start + 30_000, LockWait.ONE_MINUTE)
        timed.cameBack(start + 60_000, LockWait.ONE_MINUTE)
        assertTrue(timed.locked())
    }

    @Test
    fun anAllowanceNotNeededIsNotKept() {
        val state = open()
        // A permission box that never stopped the app.
        state.startTrip(start)
        state.tripDone()

        state.left(start + 1_000, LockWait.AT_ONCE)

        assertTrue(state.locked())
    }

    @Test
    fun aPromptThatSucceedsWhileTheAppIsStillAwayKeepsItsAllowance() {
        val state = open()
        state.startTrip(start)
        state.left(start, LockWait.AT_ONCE)
        state.tripDone()

        state.cameBack(start + 5_000, LockWait.AT_ONCE)

        assertFalse(state.locked())
    }

    @Test
    fun aTripNeverUnlocks() {
        val state = LockState()
        state.startTrip(start)
        state.left(start, LockWait.ONE_MINUTE)
        state.cameBack(start + 1, LockWait.ONE_MINUTE)

        assertTrue(state.locked())
    }

    @Test
    fun aPromptThatIsLeftDoesNotKeepTheAppOpen() {
        val atOnce = open()
        atOnce.startTrip(start)
        atOnce.left(start + 1, LockWait.AT_ONCE)
        atOnce.tripFailed(LockWait.AT_ONCE)
        assertTrue(atOnce.locked())

        val later = open()
        later.startTrip(start)
        later.left(start + 1, LockWait.ONE_MINUTE)
        later.tripFailed(LockWait.ONE_MINUTE)
        assertFalse(later.locked())
        later.cameBack(start + 60_001, LockWait.ONE_MINUTE)
        assertTrue(later.locked())
    }
}
