package com.spendember.app

import android.app.Application
import com.spendember.app.backup.BackupService
import com.spendember.app.reminder.scheduleReminders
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
        // Before anything can start a backup or a restore.
        BackupService.cleanUp(this)
        scheduleReminders(this)
        scope.launch(Dispatchers.IO) { runCatching { removeOldModels(this@SpendemberApp) } }
    }

    /** For short work that must outlive the screen or widget tap that started it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val graph: AppGraph by lazy {
        // The widgets redraw after every ledger change, without holding up the write.
        AppGraph(this) { scope.launch { refreshWidgets(this@SpendemberApp) } }
    }
}
