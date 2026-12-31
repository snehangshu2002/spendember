package com.spendember.app

import android.content.Context
import com.spendember.app.backup.BackupController
import com.spendember.app.backup.BackupService
import com.spendember.app.backup.restartApp
import com.spendember.app.data.DatabaseFactory
import com.spendember.app.data.RoomLedgerStore
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.DefaultLedgerWriter
import com.spendember.app.ledger.LedgerStore
import com.spendember.app.ledger.LedgerWriter
import com.spendember.app.report.ReportExporter
import com.spendember.app.update.Updater
import com.spendember.app.voice.SmartReader
import com.spendember.app.voice.SpeechModel
import com.spendember.app.widget.RefreshingLedgerWriter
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

    val store: LedgerStore by lazy { RoomLedgerStore(DatabaseFactory(appContext, onSwapped = onLedgerChanged).open()) }
    val writer: LedgerWriter by lazy {
        RefreshingLedgerWriter(DefaultLedgerWriter(store, clock), onLedgerChanged)
    }

    val smartReader: SmartReader by lazy { SmartReader(appContext) }
    val speechModel: SpeechModel by lazy { SpeechModel(appContext) }
    val updater: Updater by lazy { Updater(appContext) }
    val reportExporter: ReportExporter by lazy { ReportExporter(appContext) }

    /** Does not open the ledger, so it also works when the key is lost. */
    val backup: BackupController by lazy { BackupController(BackupService(appContext)) { restartApp(appContext) } }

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
