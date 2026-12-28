package com.spendember.app.lock

// Whether the app is locked. No Android here, so it can be unit tested. Every time given is from
// SystemClock.elapsedRealtime: the wall clock can be changed by hand.

/** How long the app may be left before it locks. */
enum class LockWait(val millis: Long, val label: String) {
    AT_ONCE(0, "At once"),
    ONE_MINUTE(60_000, "1 minute"),
    FIVE_MINUTES(5 * 60_000, "5 minutes"),
}

/** How long a file picker and the like may take before leaving for it counts like any other leaving. */
const val TRIP_MILLIS = 10 * 60_000L

/** One for the whole app. A new one is locked, so a new process always starts locked. */
class LockState {
    private var locked = true

    /** Since when no screen of the app has been in front. Null while one is. */
    private var leftAt: Long? = null

    /** Until when the trip the app itself started is allowed. Used up by the next return. */
    private var tripUntil: Long? = null

    /** [on] is the setting. When it is off, nothing is ever locked. */
    fun isLocked(on: Boolean): Boolean = on && locked

    /** Call right before opening something that the user has to come back from. */
    fun startTrip(now: Long) {
        tripUntil = now + TRIP_MILLIS
    }

    /** The app is in front and never left, as after a permission box: the allowance must not be kept. */
    fun tripDone() {
        if (leftAt == null) tripUntil = null
    }

    /** The trip came to nothing. If the app was left meanwhile, that now counts like any other leaving. */
    fun tripFailed(wait: LockWait) {
        tripUntil = null
        if (leftAt != null && wait == LockWait.AT_ONCE) locked = true
    }

    fun left(now: Long, wait: LockWait) {
        if (leftAt == null) leftAt = now
        if (wait == LockWait.AT_ONCE && !onTrip(now)) locked = true
    }

    /** Turning the screen off is leaving, and ends any trip. */
    fun screenOff(now: Long, wait: LockWait) {
        tripUntil = null
        left(now, wait)
    }

    /** A screen of the app is in front again. True when this was a new arrival, not the end of a trip. */
    fun cameBack(now: Long, wait: LockWait): Boolean {
        val since = leftAt ?: return false
        val trip = onTrip(now)
        tripUntil = null
        leftAt = null
        if (trip) return false
        if (now - since >= wait.millis) locked = true
        return true
    }

    fun unlock() {
        locked = false
    }

    private fun onTrip(now: Long): Boolean = tripUntil.let { it != null && now < it }
}
