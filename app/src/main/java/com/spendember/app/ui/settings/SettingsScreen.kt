package com.spendember.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendember.app.SpendemberApp
import com.spendember.app.backup.BackupController
import com.spendember.app.ui.TaskScreen
import com.spendember.app.voice.SmartReader
import kotlinx.coroutines.launch

class SettingsViewModel(smart: SmartReader) : ViewModel() {
    val models = ModelChoices(viewModelScope, smart)
}

@Composable
fun SettingsScreen(
    model: SettingsViewModel,
    backup: BackupController,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onChangeLock: () -> Unit,
    onClose: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as SpendemberApp
    val updater = app.graph.updater
    TaskScreen("Settings", onClose) {
        LockSettings()
        BackupSettings(backup, onBackUp, onRestore, onChangeLock)
        // In the app's scope, so a download goes on when this screen is closed.
        UpdateSettings(
            updater,
            onCheck = { app.scope.launch { updater.check() } },
            onDownload = { app.scope.launch { updater.download(it) } },
        )
        ModelSettings(model.models)
    }
}
