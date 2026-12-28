package com.spendember.app.backup

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SaveState {
    data object Idle : SaveState
    data object Saving : SaveState
    data object Saved : SaveState
    data class Failed(val message: String) : SaveState
}

sealed interface RestoreState {
    data object Pick : RestoreState
    data class Working(val text: String) : RestoreState
    data class Locked(val backup: PickedBackup, val error: String? = null) : RestoreState
    data class Preview(val backup: Restorable, val error: String? = null) : RestoreState
    data class Failed(val message: String) : RestoreState
}

/**
 * What the screens show about backups. One for the whole app, so that work goes on when a screen is left.
 * Everything here is Compose state and is called on the main thread.
 */
class BackupController(private val service: BackupService, private val restart: () -> Unit) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var restoreJob: Job? = null
    private var deciding = false

    /** True while files are being staged, when the restore can no longer be called off. */
    var replacing by mutableStateOf(false)
        private set

    var lastBackup by mutableStateOf(service.lastBackup)
        private set

    /** The restore that still waits for "Keep it" or "Go back". */
    var restored by mutableStateOf(service.swap.restored())
        private set
    val canGoBack: Boolean get() = service.swap.canGoBack

    var save by mutableStateOf<SaveState>(SaveState.Idle)
        private set

    var restore by mutableStateOf<RestoreState>(RestoreState.Pick)
        private set

    /** Null while it is being read. */
    var isSetUp by mutableStateOf<Boolean?>(null)
        private set

    var settingUp by mutableStateOf(false)
        private set

    var setUpError by mutableStateOf<String?>(null)
        private set

    fun checkSetUp() {
        scope.launch { isSetUp = withContext(Dispatchers.IO) { service.isSetUp } }
    }

    fun setUp(passphrase: String, code: ByteArray, done: () -> Unit) {
        if (settingUp) return
        settingUp = true
        setUpError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { service.setUp(passphrase, code) }
                isSetUp = true
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setUpError = "Could not set up backups. Try again."
            } finally {
                settingUp = false
            }
        }
    }

    fun save(target: Uri) {
        if (save == SaveState.Saving) return
        save = SaveState.Saving
        scope.launch {
            save = try {
                withContext(Dispatchers.IO) { service.backUp(target) }
                lastBackup = service.lastBackup
                SaveState.Saved
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                if (e.problem == BackupException.Problem.NO_KEYS) isSetUp = false
                SaveState.Failed("Not backed up. ${e.problem.message}")
            } catch (e: Exception) {
                SaveState.Failed(
                    if (e.isOutOfSpace()) "Not backed up. There is not enough free space. Make room and try again."
                    else "Not backed up. The file could not be written and checked. Try again, or save it somewhere else.",
                )
            }
        }
    }

    fun clearSaved() {
        if (save != SaveState.Saving) save = SaveState.Idle
    }

    fun pick(source: Uri) = work("Reading the file") { RestoreState.Locked(service.open(source)) }

    fun unlock(picked: PickedBackup, typed: String, isCode: Boolean) = work("Opening the backup") {
        try {
            RestoreState.Preview(service.unlock(picked, typed, isCode))
        } catch (e: BackupException) {
            if (e.problem != BackupException.Problem.WRONG_SECRET) throw e
            RestoreState.Locked(picked, e.problem.message)
        }
    }

    private fun work(text: String, block: suspend () -> RestoreState) {
        if (restore is RestoreState.Working) return
        restore = RestoreState.Working(text)
        restoreJob = scope.launch {
            restore = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RestoreState.Failed(restoreProblem(e))
            }
        }
    }

    private fun restoreProblem(e: Exception) = when {
        e is BackupException -> e.problem.message
        e.isOutOfSpace() -> "There is not enough free space. Make room and try again. Nothing was changed."
        else -> "The file could not be restored. Nothing was changed."
    }

    /** Puts the backup in place of what is on this phone, and restarts the app. */
    fun replace(backup: Restorable, lostKey: Boolean) {
        if (replacing) return
        replacing = true
        restore = RestoreState.Working("Restoring. The app will start again.")
        // Not cancelled from here on: the files are either staged whole or not at all.
        scope.launch {
            try {
                withContext(Dispatchers.IO) { service.replace(backup, lostKey) }
                restart()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                restore = RestoreState.Preview(backup, restoreProblem(e))
                replacing = false
            }
        }
    }

    fun cancelRestore() {
        if (replacing) return
        restoreJob?.cancel()
        restoreJob = null
        restore = RestoreState.Pick
        scope.launch(Dispatchers.IO) { service.discard() }
    }

    fun keep() = decide {
        withContext(Dispatchers.IO) { service.swap.keep() }
        restored = null
    }

    fun goBack() = decide {
        withContext(Dispatchers.IO) { service.swap.requestGoBack() }
        restart()
    }

    private fun decide(block: suspend () -> Unit) {
        if (deciding || restored == null) return
        deciding = true
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The card stays, so it can be tapped again.
            } finally {
                deciding = false
            }
        }
    }
}
