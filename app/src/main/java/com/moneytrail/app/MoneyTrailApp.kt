package com.moneytrail.app

import android.app.Application
import com.moneytrail.app.widget.refreshWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MoneyTrailApp : Application() {
    /** For short work that must outlive the screen or widget tap that started it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val graph: AppGraph by lazy {
        // The widgets redraw after every ledger change, without holding up the write.
        AppGraph(this) { scope.launch { refreshWidgets(this@MoneyTrailApp) } }
    }
}
