package com.spendember.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendember.app.ui.TaskScreen
import com.spendember.app.voice.SmartReader

class SettingsViewModel(smart: SmartReader) : ViewModel() {
    val models = ModelChoices(viewModelScope, smart)
}

@Composable
fun SettingsScreen(model: SettingsViewModel, onClose: () -> Unit) {
    TaskScreen("Settings", onClose) { ModelSettings(model.models) }
}
