package com.moneytrail.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytrail.app.core.crypto.DatabaseKeyLostException
import com.moneytrail.app.ui.Loading
import com.moneytrail.app.ui.MoneyTrailRoot
import com.moneytrail.app.ui.theme.MoneyTrailTheme
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val startup by viewModels<StartupViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MoneyTrailApp
        startup.open { app.graph.ensureReady() }
        setContent {
            MoneyTrailTheme {
                Surface(Modifier.fillMaxSize()) {
                    when (startup.status) {
                        Startup.OPENING -> Loading()
                        Startup.READY -> MoneyTrailRoot(app.graph.store, app.graph.writer)
                        Startup.KEY_LOST -> CannotOpen(
                            "Your data cannot be opened",
                            "The key that unlocks the saved ledger is no longer on this phone. " +
                                "Nothing was deleted. Keep the app installed and do not clear its storage.",
                        )
                        Startup.FAILED -> CannotOpen(
                            "MoneyTrail could not start",
                            "Nothing was deleted. Close the app and open it again.",
                        )
                    }
                }
            }
        }
    }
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

@Composable
private fun CannotOpen(title: String, message: String) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text(message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp))
    }
}
