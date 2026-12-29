package com.spendember.app

import android.app.Application
import com.spendember.app.backup.BackupService
import com.spendember.app.lock.AppLock
import com.spendember.app.reminder.clearReminder
import com.spendember.app.reminder.scheduleReminders
import com.spendember.app.ui.theme.startLight
import com.spendember.app.update.removeOldUpdates
import com.spendember.app.voice.removeOldModels
import com.spendember.app.widget.refreshWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpendemberApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // The small process that restarts the app after a restore needs none of this.
        if (getProcessName() != packageName) return
        startLight(this)
        // Before any screen or widget asks whether the app is locked.
        lock = AppLock(this) {
            // A reminder that is still up may name people.
            if (lock.isOn) clearReminder(this)
            scope.launch { refreshWidgets(this@SpendemberApp) }
        }
        lock.start()
        // Before anything can start a backup or a restore.
        BackupService.cleanUp(this)
        scheduleReminders(this)
        scope.launch(Dispatchers.IO) { runCatching { removeOldModels(this@SpendemberApp) } }
        scope.launch(Dispatchers.IO) { runCatching { removeOldUpdates(this@SpendemberApp) } }
    }

    /** For short work that must outlive the screen or widget tap that started it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var lock: AppLock
        private set

    val graph: AppGraph by lazy {
        // The widgets redraw after every ledger change, without holding up the write.
        AppGraph(this) { scope.launch { refreshWidgets(this@SpendemberApp) } }
    }
}
