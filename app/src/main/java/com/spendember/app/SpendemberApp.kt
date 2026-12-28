package com.spendember.app

import android.app.Application
import com.spendember.app.reminder.scheduleReminders
import com.spendember.app.widget.refreshWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpendemberApp : Application() {
    override fun onCreate() {
        super.onCreate()
        scheduleReminders(this)
    }

    /** For short work that must outlive the screen or widget tap that started it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val lazyGraph = lazy {
        // The widgets redraw after every ledger change, without holding up the write.
        AppGraph(this) { scope.launch { refreshWidgets(this@SpendemberApp) } }
    }
    val graph: AppGraph by lazyGraph

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND && lazyGraph.isInitialized()) graph.smartReader.giveBackMemory()
    }
}
