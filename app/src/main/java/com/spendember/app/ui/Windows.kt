package com.spendember.app.ui

import android.app.Activity
import android.os.Build

/**
 * Keeps the last picture of a screen out of the recent apps view, which can be opened without passing the
 * app lock. The user can still take screenshots and record the screen. Android 12 cannot do one without
 * the other, so there the picture stays.
 */
fun Activity.hideFromRecents(hide: Boolean) {
    if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide)
}
