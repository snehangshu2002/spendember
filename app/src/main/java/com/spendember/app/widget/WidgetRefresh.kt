package com.spendember.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

/** Redraws every widget that shows the ledger. Never throws, except to cancel. */
suspend fun refreshWidgets(context: Context) {
    quietly { hideExpiredBalances(context) }
    listOf(BalanceWidget(), QuickAddWidget(), DuesWidget(), TodayWidget(), NeedsReviewWidget())
        .forEach { widget -> quietly { widget.updateAll(context) } }
}
