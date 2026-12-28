package com.moneytrail.app

import android.content.Context
import com.moneytrail.app.data.DatabaseFactory
import com.moneytrail.app.data.RoomLedgerStore
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ledger.DefaultLedgerWriter
import com.moneytrail.app.ledger.LedgerStore
import com.moneytrail.app.ledger.LedgerWriter
import com.moneytrail.app.widget.RefreshingLedgerWriter
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The app's shared objects. Create only one per process. */
class AppGraph(context: Context, private val onLedgerChanged: () -> Unit = {}) {
    private val appContext = context.applicationContext
    private val clock = Clock.systemUTC()
    private val readyLock = Mutex()

    val store: LedgerStore by lazy { RoomLedgerStore(DatabaseFactory(appContext).open()) }
    val writer: LedgerWriter by lazy {
        RefreshingLedgerWriter(DefaultLedgerWriter(store, clock), onLedgerChanged)
    }

    /**
     * Opens the database and makes the cash account on first run. Safe to call more than once.
     * Throws DatabaseKeyLostException if the saved data cannot be unlocked.
     */
    suspend fun ensureReady() {
        withContext(Dispatchers.IO) {
            readyLock.withLock {
                val accounts = store.snapshot.first().accounts
                if (accounts.none { it.kind == AccountKind.CASH }) {
                    // Start of today, so cash spent earlier today still changes the balance.
                    val zone = ZoneId.systemDefault()
                    val today = clock.instant().atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
                    writer.saveAccount(Account(name = "Cash", kind = AccountKind.CASH, openingAt = today))
                }
            }
        }
    }
}
