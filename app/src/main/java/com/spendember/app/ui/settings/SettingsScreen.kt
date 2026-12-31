package com.spendember.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendember.app.SpendemberApp
import com.spendember.app.backup.BackupController
import com.spendember.app.ui.TaskScreen
import com.spendember.app.voice.SmartReader
import com.spendember.app.voice.SpeechModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class SettingsViewModel(smart: SmartReader, speech: SpeechModel, appScope: CoroutineScope) : ViewModel() {
    val models = ModelChoices(viewModelScope, smart, speech, appScope)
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
        // One updater for the whole app, so its work is not tied to this screen.
        UpdateSettings(updater, onCheck = { app.scope.launch { updater.check() } })
        ModelSettings(model.models)
    }
}
