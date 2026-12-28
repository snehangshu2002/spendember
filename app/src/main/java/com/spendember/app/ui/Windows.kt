package com.spendember.app.ui

import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import com.spendember.app.BuildConfig

/**
 * For the boxes that open over the home screen: amounts never reach a screenshot. Call it before
 * any content. Test builds allow screenshots, so that the look can be checked, unless the app lock is on.
 */
fun hideFromScreenshots(window: Window, lockOn: Boolean) {
    if (lockOn || !BuildConfig.DEBUG) window.setFlags(FLAG_SECURE, FLAG_SECURE)
}
