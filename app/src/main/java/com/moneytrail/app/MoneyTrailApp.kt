package com.moneytrail.app

import android.app.Application

class MoneyTrailApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}
