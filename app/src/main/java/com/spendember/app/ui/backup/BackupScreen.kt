package com.spendember.app.ui.backup

import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.spendember.app.backup.BackupController
import com.spendember.app.backup.SaveState
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.Hint
import com.spendember.app.ui.InputField
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.TaskScreen
import com.spendember.app.ui.Warning
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.theme.asAmount
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal fun dateOf(millis: Long): String =
    formatDate(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate())

/** A passphrase or a code: the keyboard neither suggests nor learns it. */
internal val SECRET_KEYBOARD = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

/** Makes a backup, after setting it up the first time. [saveNow] opens the file picker at once. */
@Composable
fun BackupScreen(
    controller: BackupController,
    model: BackupViewModel,
    saveNow: Boolean,
    change: Boolean,
    onClose: () -> Unit,
) {
    var changing by rememberSaveable { mutableStateOf(change) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        if (it != null) controller.save(it)
    }
    val lock = rememberAppLock()
    fun choosePlace() {
        controller.clearSaved()
        lock.startTrip()
        picker.launch("spendember-${LocalDate.now()}.mtbak")
    }
    LaunchedEffect(Unit) { controller.checkSetUp() }
    LaunchedEffect(model.finished) {
        if (model.finished) {
            changing = false
            model.finished = false
        }
    }
    fun close() {
        controller.clearSaved()
        onClose()
    }

    val setUp = controller.isSetUp
    if (setUp == null) {
        TaskScreen("Back up", ::close) { Hint("One moment") }
        return
    }
    if (!setUp || changing) {
        SetUp(controller, model, changing = setUp, onClose = ::close)
        return
    }
    LaunchedEffect(Unit) {
        if (saveNow && !asked) {
            asked = true
            choosePlace()
        }
    }
    val saving = controller.save == SaveState.Saving
    TaskScreen(
        "Back up",
        ::close,
        footer = {
            PillButton(
                if (saving) "Saving and checking" else "Back up now",
                ::choosePlace,
                Modifier.fillMaxWidth(),
                kind = ButtonKind.PRIMARY,
                enabled = !saving,
            )
        },
    ) {
        AmountLine("Last backup", controller.lastBackup?.let(::dateOf) ?: "Never")
        when (val state = controller.save) {
            SaveState.Saved -> Text("Backed up. The file was read back and checked.", style = MaterialTheme.typography.titleMedium)
            is SaveState.Failed -> ErrorText(state.message)
            SaveState.Saving -> Hint("Saving your ledger. You can leave this screen.")
            SaveState.Idle -> Unit
        }
        Hint("Choose a place outside this phone, such as your computer or cloud storage, or copy the file there.")
        Hint("It opens with your passphrase or your spare code. API keys and app settings are not in it.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetUp(
    controller: BackupController,
    model: BackupViewModel,
    changing: Boolean,
    onClose: () -> Unit,
) {
    val title = if (changing) "New passphrase" else "Set up backup"
    fun close() {
        model.forget()
        onClose()
    }
    when (model.step) {
        SetUpStep.PASSPHRASE -> TaskScreen(
            title,
            ::close,
            footer = {
                PillButton("Continue", model::choosePassphrase, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY)
            },
        ) {
            Hint(
                "A backup is locked. It opens with your passphrase, or with a spare code you write down next. " +
                    "If you lose both, nobody can open the file.",
            )
            if (changing) Warning("Files you saved before still open with the old passphrase and code.")
            InputField(
                model.passphrase, { model.passphrase = it }, "Passphrase, 10 characters or more",
                keyboardOptions = SECRET_KEYBOARD, visualTransformation = PasswordVisualTransformation(),
            )
            InputField(
                model.again, { model.again = it }, "The same passphrase again",
                keyboardOptions = SECRET_KEYBOARD, visualTransformation = PasswordVisualTransformation(),
            )
            ErrorText(model.error)
            Hint("A backup has your whole ledger. API keys and app settings are not in it.")
        }
        SetUpStep.CODE -> {
            KeepOffScreenshots()
            TaskScreen(
                title,
                ::close,
                footer = {
                    PillButton("I wrote it down", model::codeWritten, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY)
                },
            ) {
                Text("Write this spare code on paper", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    model.codeText.split("-").forEach {
                        Text(it, style = MaterialTheme.typography.headlineMedium.asAmount())
                    }
                }
                Hint("Keep the paper somewhere safe, apart from this phone. The code is not shown again later.")
            }
        }
        SetUpStep.CONFIRM -> TaskScreen(
            title,
            ::close,
            footer = {
                PillButton(
                    if (controller.settingUp) "Setting up" else "Finish",
                    {
                        if (model.groupIsRight()) {
                            controller.setUp(model.passphrase, model.code) {
                                model.forget()
                                model.finished = true
                            }
                        }
                    },
                    Modifier.fillMaxWidth(),
                    kind = ButtonKind.PRIMARY,
                    enabled = !controller.settingUp,
                )
                PillButton("Show the code again", model::showCodeAgain, Modifier.fillMaxWidth(), enabled = !controller.settingUp)
            },
        ) {
            InputField(
                model.typedGroup, { model.typedGroup = it }, "Last 4 characters of the code, from your paper",
                keyboardOptions = SECRET_KEYBOARD,
            )
            ErrorText(model.error ?: controller.setUpError)
        }
    }
}

/** Keeps the code out of screenshots and the list of recent apps while it is shown. */
@Composable
private fun KeepOffScreenshots() {
    val window = LocalActivity.current?.window
    val lock = rememberAppLock()
    DisposableEffect(window, lock.isOn) {
        window?.addFlags(FLAG_SECURE)
        // With the app lock on, the whole app stays hidden.
        onDispose { if (!lock.isOn) window?.clearFlags(FLAG_SECURE) }
    }
}
