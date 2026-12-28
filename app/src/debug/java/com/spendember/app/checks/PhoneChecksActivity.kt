package com.spendember.app.checks

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Phase 0 "Phone checks". Exists in debug builds only. */
class PhoneChecksActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                ChecksScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val store = CheckStore(this)
        // Messages are compared with the inbox from the first moment the receiver could see them.
        if (store.isGranted(Manifest.permission.RECEIVE_SMS) && store.number("sms.since") == 0L) {
            store.putNumber("sms.since", System.currentTimeMillis())
        }
        // Permissions and settings may have changed while we were away.
        CheckStore.refresh()
    }
}

@Composable
private fun ChecksScreen() {
    val context = LocalContext.current
    val store = remember { CheckStore(context) }
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }

    Scaffold { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Phone checks", style = MaterialTheme.typography.headlineMedium)
            Text("Do each check, then tap Pass or Fail. At the end, copy the results.")
            SmsCheck(store)
            SpeechCheck(store)
            WidgetCheck(store)
            ActionButton("Copy results") {
                scope.launch {
                    val summary = buildSummary(context, store)
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Spendember checks", summary))
                    copied = true
                }
            }
            if (copied) Text("Copied. It has no message text, phone numbers or spoken words.")
        }
    }
}
