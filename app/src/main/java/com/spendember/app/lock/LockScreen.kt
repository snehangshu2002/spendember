package com.spendember.app.lock

import android.content.Context
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.spendember.app.SpendemberApp
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.EmberMark
import com.spendember.app.ui.Hint
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Wordmark

val Context.appLock: AppLock get() = (applicationContext as SpendemberApp).lock

@Composable
fun rememberAppLock(): AppLock {
    val context = LocalContext.current
    return remember(context) { context.appLock }
}

/** All that the app shows while it is locked. [ready] is false while the opening still covers it. */
@Composable
fun LockScreen(ready: Boolean) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmberMark(72.dp)
        Wordmark(size = 36.dp)
        UnlockButton(ready = ready)
    }
}

/** For a box over the home screen that has to show saved things: what stands there until the unlock. */
@Composable
fun LockedPart(message: String, about: String = "") {
    Hint(message)
    UnlockButton(about = about)
}

/**
 * Opens the prompt by itself once, and again only after the user has left and come back, or when what it is
 * [about] changes. After a cancel the button is the way on.
 */
@Composable
private fun UnlockButton(ready: Boolean = true, about: String = "") {
    val context = LocalContext.current
    val lock = rememberAppLock()
    var asked by rememberSaveable { mutableStateOf<String?>(null) }
    val now = "${lock.arrival}:$about"
    LifecycleResumeEffect(now, ready) {
        if (ready && asked != now && !lock.prompting) {
            asked = now
            lock.unlock(context)
        }
        onPauseOrDispose {}
    }
    PillButton("Unlock", { lock.unlock(context) }, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY)
}

/**
 * When the app comes back locked, its last picture is still in the window. This draws nothing new until the
 * screen has been built as locked, so that no old frame with balances can show first.
 */
@Composable
fun HoldBackUntilLocked() {
    val lock = rememberAppLock()
    val view = LocalView.current
    val locked = lock.locked
    val built = remember { booleanArrayOf(locked) }
    SideEffect { built[0] = locked }
    DisposableEffect(view) {
        val hold = ViewTreeObserver.OnPreDrawListener { !lock.locked || built[0] }
        view.viewTreeObserver.addOnPreDrawListener(hold)
        onDispose { view.viewTreeObserver.removeOnPreDrawListener(hold) }
    }
}
