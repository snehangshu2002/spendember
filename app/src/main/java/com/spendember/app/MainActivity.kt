package com.spendember.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spendember.app.backup.BackupController
import com.spendember.app.core.crypto.DatabaseKeyLostException
import com.spendember.app.lock.HoldBackUntilLocked
import com.spendember.app.lock.LockScreen
import com.spendember.app.lock.appLock
import com.spendember.app.ui.BUTTONS_ROUTE
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.Handoff
import com.spendember.app.ui.Loading
import com.spendember.app.ui.LocalCovered
import com.spendember.app.ui.LocalHandoff
import com.spendember.app.ui.OpeningScene
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.SETTINGS_ROUTE
import com.spendember.app.ui.SpendemberRoot
import com.spendember.app.ui.addRoute
import com.spendember.app.ui.backup.BackupViewModel
import com.spendember.app.ui.backup.RestoreScreen
import com.spendember.app.ui.entryRoute
import com.spendember.app.ui.hideFromRecents
import com.spendember.app.ui.theme.SpendemberTheme
import com.spendember.app.ui.voice.VoiceActivity
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val startup by viewModels<StartupViewModel>()
    private var opens by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        // After rotation the entry is already open.
        if (savedInstanceState == null) readIntent(intent) else opens = savedInstanceState.getString(OPENS)
        val lock = appLock
        hideFromRecents(lock.isOn)
        val app = application as SpendemberApp
        startup.open { app.graph.ensureReady() }
        setContent {
            SpendemberTheme {
                Surface(Modifier.fillMaxSize()) {
                    // Not when a widget opened the app to edit something.
                    var opening by rememberSaveable { mutableStateOf(opens == null) }
                    var covered by rememberSaveable { mutableStateOf(opening) }
                    var landed by remember { mutableStateOf(!opening) }
                    val handoff = remember { if (opening) Handoff() else null }
                    DisposableEffect(lock.isOn) {
                        hideFromRecents(lock.isOn)
                        onDispose {}
                    }
                    HoldBackUntilLocked()
                    // While locked the ledger's screens are not built at all, dialogs included. Their state,
                    // such as the place and a half typed form, waits here.
                    val screens = rememberSaveableStateHolder()
                    CompositionLocalProvider(LocalCovered provides covered, LocalHandoff provides handoff) {
                        if (lock.locked) LockScreen(ready = !covered)
                        else if (landed) screens.SaveableStateProvider("ledger") {
                            when (startup.status) {
                                Startup.OPENING -> if (!opening) Loading()
                                Startup.READY -> SpendemberRoot(
                                    app.graph.store,
                                    app.graph.writer,
                                    onVoice = { startActivity(VoiceActivity.intent(this)) },
                                    smartReader = app.graph.smartReader,
                                    backup = app.graph.backup,
                                    exporter = app.graph.reportExporter,
                                    opens = opens,
                                    onOpened = { opens = null },
                                )
                                Startup.KEY_LOST -> KeyLost(app.graph.backup)
                                Startup.FAILED -> CannotOpen(
                                    "Spendember could not start",
                                    "Nothing was deleted. Close the app and open it again.",
                                )
                            }
                        }
                    }
                    if (lock.removed && !covered) LockRemoved(lock::toldRemoved)
                    if (opening) {
                        OpeningScene(
                            ready = startup.status != Startup.OPENING,
                            // Behind the lock there is no Home to go to.
                            handoff = handoff.takeIf { startup.status == Startup.READY && !lock.locked },
                            onLanded = { landed = true },
                            onLift = { covered = false },
                            onDone = {
                                handoff?.flying = false
                                opening = false
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // A screen a widget asked for may still be waiting behind the lock.
        outState.putString(OPENS, opens)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent) {
        val edit = intent.getLongExtra(EDIT_ENTRY, 0)
        val show = intent.getLongExtra(SHOW_ENTRY, 0)
        opens = when {
            edit != 0L -> addRoute(entryId = edit)
            show != 0L -> entryRoute(show)
            intent.getBooleanExtra(BUTTONS, false) -> BUTTONS_ROUTE
            intent.getBooleanExtra(SETTINGS, false) -> SETTINGS_ROUTE
            // The widget's own settings, from a long press on the home screen.
            intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                BUTTONS_ROUTE
            }
            else -> null
        }
    }

    companion object {
        private const val OPENS = "opens"
        private const val EDIT_ENTRY = "editEntryId"
        private const val SHOW_ENTRY = "showEntryId"
        private const val BUTTONS = "buttons"
        private const val SETTINGS = "settings"

        private fun opening(context: Context) = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Opens the app at the user's own widget buttons. */
        fun buttonsIntent(context: Context): Intent = opening(context).setAction("buttons").putExtra(BUTTONS, true)

        /** Opens the app at its settings. */
        fun settingsIntent(context: Context): Intent = opening(context).setAction("settings").putExtra(SETTINGS, true)

        fun showEntryIntent(context: Context, entryId: Long): Intent = opening(context).putExtra(SHOW_ENTRY, entryId)

        /** Opens the app with this entry ready to edit. Used by widgets. */
        fun editEntryIntent(context: Context, entryId: Long): Intent =
            opening(context).putExtra(EDIT_ENTRY, entryId)
    }
}

@Composable
private fun LockRemoved(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("App lock is off") },
        text = {
            Text("Your phone no longer has a screen lock. Set one in Android's settings, then turn the app lock on again.")
        },
        confirmButton = { PillButton("OK", onClose, kind = ButtonKind.PRIMARY) },
    )
}

enum class Startup { OPENING, READY, KEY_LOST, FAILED }

/** Opens the database once and remembers the result across rotation. */
class StartupViewModel : ViewModel() {
    var status by mutableStateOf(Startup.OPENING)
        private set
    private var started = false

    fun open(ensureReady: suspend () -> Unit) {
        if (started) return
        started = true
        viewModelScope.launch {
            status = try {
                withContext(Dispatchers.IO) { ensureReady() }
                Startup.READY
            } catch (e: DatabaseKeyLostException) {
                Startup.KEY_LOST
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Startup.FAILED
            }
        }
    }
}

/** The saved ledger cannot be unlocked. A backup is the one way on, and the old files are left alone. */
@Composable
private fun KeyLost(backup: BackupController) {
    var restoring by rememberSaveable { mutableStateOf(false) }
    if (restoring) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            RestoreScreen(backup, viewModel { BackupViewModel() }, phone = null, lostKey = true) { restoring = false }
        }
        return
    }
    CannotOpen(
        "Your data cannot be opened",
        "The key that unlocks the saved ledger is no longer on this phone. Nothing was deleted. " +
            "If you have a backup file, you can restore it. Keep the app installed and do not clear its storage.",
    ) {
        PillButton("Restore a backup", { restoring = true }, Modifier.fillMaxWidth().padding(top = 24.dp), ButtonKind.PRIMARY)
    }
}

@Composable
private fun CannotOpen(title: String, message: String, action: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text(message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp))
        action()
    }
}
