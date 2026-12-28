package com.spendember.app.lock

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val ON = "on"
private const val WAIT = "wait"
private const val REMOVED = "removed"

/**
 * The app lock of this process: its settings and whether it is locked now. It protects the screens
 * only, because widgets must be able to add while it is locked. Main thread only.
 *
 * The settings are in plain preferences, because they are needed before the database opens.
 */
class AppLock(private val app: Application, private val onSettingChanged: () -> Unit) :
    Application.ActivityLifecycleCallbacks {

    private val prefs = app.getSharedPreferences("lock", Context.MODE_PRIVATE)
    private val keyguard = app.getSystemService(KeyguardManager::class.java)
    private val state = LockState()
    private val setting = MutableStateFlow(prefs.getBoolean(ON, false))

    /** For the widgets, which are not Compose UI that could watch [isOn]. */
    val onFlow: StateFlow<Boolean> get() = setting

    // Compose state, so the screens follow at once.
    var isOn by mutableStateOf(setting.value)
        private set
    var wait by mutableStateOf(LockWait.entries.firstOrNull { it.name == prefs.getString(WAIT, null) } ?: LockWait.ONE_MINUTE)
        private set
    var locked by mutableStateOf(state.isLocked(isOn))
        private set

    /** Changes each time the user arrives, so that the prompt opens by itself once for each arrival. */
    var arrival by mutableLongStateOf(SystemClock.elapsedRealtime())
        private set

    /** The lock turned itself off, and the user has not been told yet. */
    var removed by mutableStateOf(prefs.getBoolean(REMOVED, false))
        private set

    val hasScreenLock: Boolean get() = keyguard.isDeviceSecure

    /** True while Android's prompt is up. */
    var prompting = false
        private set
    private var signal: CancellationSignal? = null

    private var started = 0

    fun start() {
        app.registerActivityLifecycleCallbacks(this)
        val screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                state.screenOff(SystemClock.elapsedRealtime(), wait)
                publish()
            }
        }
        ContextCompat.registerReceiver(app, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        checkScreenLock()
    }

    /** Call right before a file picker, a permission box or the browser, so that coming back does not lock. */
    fun startTrip() = state.startTrip(SystemClock.elapsedRealtime())

    /** For a trip that could not start after all. */
    fun cancelTrip() = state.tripDone()

    /** Shows Android's prompt for a fingerprint, face or the screen lock. [onSuccess] runs only if it passes. */
    fun ask(context: Context, title: String, onSuccess: () -> Unit) {
        signal?.cancel()
        val own = CancellationSignal()
        signal = own
        prompting = true
        // On some phones the screen lock is a screen of its own, which stops ours.
        startTrip()
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                finished(own)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // Home, pressed while the prompt was up, must lock as usual.
                if (signal === own) state.tripFailed(wait)
                finished(own)
                publish()
                checkScreenLock()
            }
        }
        BiometricPrompt.Builder(context)
            .setTitle(title)
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
            .authenticate(own, context.mainExecutor, callback)
    }

    private fun finished(own: CancellationSignal) {
        // A cancelled prompt answers after its successor was opened.
        if (signal !== own) return
        signal = null
        prompting = false
        state.tripDone()
    }

    fun unlock(context: Context) = ask(context, "Unlock Spendember") {
        state.unlock()
        publish()
    }

    /** Only after [ask], except when the phone has no screen lock left to ask for. */
    fun turn(on: Boolean) {
        prefs.edit { putBoolean(ON, on).remove(REMOVED) }
        removed = false
        if (on) state.unlock()
        isOn = on
        setting.value = on
        publish()
        onSettingChanged()
    }

    fun chooseWait(next: LockWait) {
        wait = next
        prefs.edit { putString(WAIT, next.name) }
    }

    fun toldRemoved() {
        removed = false
        prefs.edit { remove(REMOVED) }
    }

    /** Without a screen lock on the phone the user could never get in, so the app lock goes. */
    private fun checkScreenLock() {
        if (!isOn || hasScreenLock) return
        turn(false)
        removed = true
        prefs.edit { putBoolean(REMOVED, true) }
    }

    private fun publish() {
        locked = state.isLocked(isOn)
    }

    private fun cameBack() {
        val now = SystemClock.elapsedRealtime()
        if (state.cameBack(now, wait)) arrival = now
        publish()
    }

    // Android starts the next screen before it stops the last one, so the count only reaches zero
    // when the whole app is left.
    override fun onActivityStarted(activity: Activity) {
        started++
        cameBack()
        checkScreenLock()
    }

    override fun onActivityResumed(activity: Activity) {
        // Also here, for a screen that went off and on without stopping the activity.
        cameBack()
        state.tripDone()
    }

    override fun onActivityStopped(activity: Activity) {
        started--
        // Rotation stops the only screen for a moment.
        if (started > 0 || activity.isChangingConfigurations) return
        state.left(SystemClock.elapsedRealtime(), wait)
        publish()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
