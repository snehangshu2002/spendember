package com.spendember.app.ui.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spendember.app.MainActivity
import com.spendember.app.core.Money
import com.spendember.app.ui.AmountField
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.IconButton
import com.spendember.app.ui.Icons
import com.spendember.app.ui.InputField
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Warning
import com.spendember.app.ui.add.AccountChoice
import com.spendember.app.ui.add.AddFields
import com.spendember.app.ui.add.AddForm
import com.spendember.app.ui.add.KindChoice
import com.spendember.app.ui.add.PersonField
import com.spendember.app.ui.add.RestChoice
import com.spendember.app.ui.hideFromScreenshots
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.SpendemberTheme
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.voice.SmartReader
import com.spendember.app.voice.SpeechState
import com.spendember.app.voice.SpokenLanguage

/** The box that listens, and then asks to confirm. Opened from the app and from the Quick add widget. */
class VoiceActivity : ComponentActivity() {
    private val model by viewModels<VoiceViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideFromScreenshots(window)
        setContent {
            SpendemberTheme { VoiceBox(model, onClose = ::finish, onOpenApp = ::openApp) }
        }
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM)
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, VoiceActivity::class.java)

        /** From a widget each tap starts a fresh box. */
        fun widgetIntent(context: Context): Intent =
            intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

@Composable
private fun VoiceBox(model: VoiceViewModel, onClose: () -> Unit, onOpenApp: () -> Unit) {
    LaunchedEffect(model.done) { if (model.done) onClose() }
    // Never listens while the box is not on the screen.
    val activity = LocalActivity.current
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.wake() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        model.speech.release()
        if (activity?.isChangingConfigurations != true) model.rest()
    }
    val view = model.view
    val form = model.form
    var settings by rememberSaveable { mutableStateOf(false) }
    // Coming back from settings must not start a recording that nobody asked for.
    var fromSettings by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(form != null) { if (form != null) fromSettings = false }
    BackHandler(enabled = settings) { settings = false }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        shape = CardShape,
        color = Tone.surface,
        contentColor = Tone.text,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        settings -> "Voice settings"
                        form == null -> "Say what happened"
                        model.count > 1 -> "Is this right? ${model.position + 1} of ${model.count}"
                        else -> "Is this right?"
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (settings) IconButton(Icons.Back, "Back", { settings = false })
                else IconButton(Icons.Close, "Close", onClose)
            }
            when {
                model.failed -> {
                    Hint("Your ledger could not be opened here.")
                    PillButton("Open Spendember", onOpenApp, Modifier.fillMaxWidth())
                }
                view == null -> Hint("Opening your ledger...")
                settings -> {
                    SmartSettings(model)
                    OnlineSettings(model, onDone = { settings = false })
                }
                form == null && model.isReading -> Hint("Reading what you said")
                form == null -> Listening(model, listenAtOnce = !fromSettings, onSettings = {
                    model.speech.release()
                    settings = true
                    fromSettings = true
                })
                else -> Confirm(model, form, view, onOpenApp)
            }
        }
    }
}

// ---------- Listening ----------

@Composable
private fun Listening(model: VoiceViewModel, listenAtOnce: Boolean, onSettings: () -> Unit) {
    val context = LocalContext.current
    val speech = model.speech
    val state = speech.state
    fun allowed() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var refused by rememberSaveable { mutableStateOf(false) }
    val start = { speech.listen(model.language, model::understand) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        if (granted) start()
    }
    // One tap on the microphone is enough: the box opens listening. Not again after rotation.
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (listenAtOnce && !opened && allowed() && speech.isAvailable()) start()
        opened = true
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SpokenLanguage.entries.forEach { language ->
            FilterChoice(language.label, language == model.language, { model.choose(language) }, Tone.text)
        }
    }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BigMic(
            listening = state == SpeechState.Listening,
            level = speech.level,
            onClick = {
                when {
                    state == SpeechState.Listening -> speech.finish()
                    state == SpeechState.Working -> Unit
                    allowed() -> start()
                    else -> permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
        )
        val said = speech.partial
        Text(
            when {
                speech.isBusy && said.isNotEmpty() -> said
                state == SpeechState.Listening -> "Listening. Tap when you are done."
                state == SpeechState.Working -> "One moment"
                else -> "Tap and speak"
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (model.isOnline) Hint("Online voice is on. Your recording goes to Sarvam.")
    else if (model.smartOn) Hint("Gemma listens on this phone. Nothing is sent.")
    if (model.smartOn && !model.smartReady) Hint("Gemma is starting. The first time takes a minute or two. You can already speak.")
    if (state is SpeechState.Failed) {
        Warning(state.message)
        if (!model.isOnline) PillButton("Use online voice", onSettings, kind = ButtonKind.ACCENT)
        if (state.canDownload) {
            PillButton("Get ${model.language.label} for offline use", { model.download() }, kind = ButtonKind.ACCENT)
        }
    }
    if (refused) {
        Warning("The microphone is not allowed. You can allow it in the app's settings, or type below.")
        PillButton("Open app settings", {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        })
    }
    InputField(
        value = model.typed,
        onValueChange = { model.typed = it },
        label = "Or type it",
        placeholder = "Rahul ke 300 taka dilam",
    )
    PillButton(
        "Read it",
        {
            speech.release()
            model.understand(model.typed)
        },
        Modifier.fillMaxWidth(),
        kind = ButtonKind.ACCENT,
        enabled = model.typed.isNotBlank(),
    )
    PillButton("Voice settings", onSettings, Modifier.fillMaxWidth())
}

/** The language model on the phone. The user brings the file, so the app never downloads anything. */
@Composable
private fun SmartSettings(model: VoiceViewModel) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) model.importModel(file)
    }
    val copying = model.copying
    Text("Smart reading", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    if (!model.smartFits) {
        Hint("This device does not have enough memory for smart reading. Everything else works.")
        return
    }
    Hint(
        "Google's Gemma model hears and understands what you say. It runs on this phone and sends nothing. " +
            "You still check every entry before it is saved.",
    )
    if (model.smartStopped) {
        Warning("Smart reading was turned off because the app stopped while it was starting. You can turn it on again.")
    }
    ErrorText(model.smartError)
    when {
        copying != null -> Hint("Copying the model: ${(copying * 100).toInt()}%. Keep this open.")
        !model.hasModel -> {
            Hint("Get ${SmartReader.MODEL_NAME} (2.5 GB) from huggingface.co/litert-community, then choose it here.")
            PillButton("Choose the model file", { pick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), kind = ButtonKind.ACCENT)
        }
        else -> {
            PillButton(
                if (model.smartOn) "Turn off smart reading" else "Turn on smart reading",
                { model.turnSmart(!model.smartOn) },
                Modifier.fillMaxWidth(),
                kind = if (model.smartOn) ButtonKind.SECONDARY else ButtonKind.ACCENT,
            )
            PillButton("Delete the model (2.5 GB)", { model.deleteModel() }, Modifier.fillMaxWidth(), kind = ButtonKind.DANGER)
        }
    }
}

/** What online voice does, said before it can be turned on. */
@Composable
private fun OnlineSettings(model: VoiceViewModel, onDone: () -> Unit) {
    var key by remember { mutableStateOf("") }
    Text("Online voice", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    Text(
        "Your phone may not understand Bengali by itself. Online voice sends each recording to Sarvam AI, " +
            "which sends back the words.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Hint(
        "Only the recording is sent, but it holds what you say, such as names and amounts. Your saved entries, " +
            "people and balances stay on this phone. Everything except online voice works without internet.",
    )
    Warning("Sarvam may use recordings to improve its models. You can turn that off in your account there.")
    Hint("Make a key at dashboard.sarvam.ai. Sarvam charges your account when its free credit is used up.")
    InputField(
        value = key,
        onValueChange = { key = it },
        label = if (model.hasKey) "New key (a key is already saved)" else "Sarvam API key",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation(),
    )
    ErrorText(model.settingsError)
    if (!model.isOnline || key.isNotBlank()) {
        PillButton(
            if (model.isOnline) "Save the new key" else "Turn on online voice",
            { model.turnOnline(key, onDone) },
            Modifier.fillMaxWidth(),
            kind = ButtonKind.PRIMARY,
        )
    }
    if (model.isOnline) {
        PillButton("Turn off online voice", {
            model.turnOffline()
            onDone()
        }, Modifier.fillMaxWidth())
    }
    if (model.hasKey) {
        PillButton("Remove the key from this phone", { model.forgetKey() }, Modifier.fillMaxWidth(), kind = ButtonKind.DANGER)
    }
}

/** Grows a soft ring with the voice, so it is clear that something is heard. */
@Composable
private fun BigMic(listening: Boolean, level: Float, onClick: () -> Unit) {
    val ring = Tone.accentFill
    Box(
        Modifier.size(128.dp).drawBehind {
            if (listening) drawCircle(ring, radius = size.minDimension / 2 * (0.78f + 0.22f * level))
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(88.dp).clip(PillShape).background(Tone.accent)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = if (listening) "Stop listening" else "Start listening" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (listening) Icons.Check else Icons.Mic, null, Modifier.size(36.dp), tint = Tone.onAccent)
        }
    }
}

// ---------- Confirming ----------

@Composable
private fun Confirm(model: VoiceViewModel, form: AddForm, view: LedgerView, onAddAccount: () -> Unit) {
    var details by rememberSaveable(model.position) { mutableStateOf(false) }
    val summary = summaryOf(form, view)
    val added = newPeople(form, view)

    Text(
        "“${model.words}”",
        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic),
        color = Tone.muted,
    )
    Column(
        Modifier.fillMaxWidth().background(Tone.panel, CardShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(summary.title, style = MaterialTheme.typography.headlineMedium)
        Money.parse(form.amount)?.let { BigAmount(it.format()) }
        summary.lines.forEach { (label, value) ->
            AmountLine(label, value, labelColor = Tone.muted, amountStyle = MaterialTheme.typography.titleMedium)
        }
    }
    if (added.isNotEmpty()) {
        Warning("${added.joinToString(" and ")} is new here. Check the spelling: saving adds them to People.")
    }

    if (details) {
        AddFields(form, view, model::update, onAddAccount)
    } else {
        Questions(model, form, view, onAddAccount)
        PillButton("Change details", { details = true }, Modifier.fillMaxWidth())
    }
    ErrorText(model.error)
    PillButton(
        when {
            model.saving -> "Saving"
            added.isEmpty() -> "Yes, save it"
            else -> "Save and add ${added.joinToString(" and ")}"
        },
        { model.confirm() },
        Modifier.fillMaxWidth(),
        kind = ButtonKind.PRIMARY,
        enabled = !model.saving && !model.done,
    )
    if (model.count > 1) PillButton("Skip this one", { model.skip() }, Modifier.fillMaxWidth(), enabled = !model.saving)
    PillButton("Say it again", {
        details = false
        model.again()
    }, Modifier.fillMaxWidth())
}

/** Only what the sentence left open. */
@Composable
private fun Questions(model: VoiceViewModel, form: AddForm, view: LedgerView, onAddAccount: () -> Unit) {
    val asked = model.asked
    if (Question.AMOUNT in asked) {
        if (model.unclearAmount) Hint("The amount was not clear. Enter it.")
        if (model.severalAmounts) Hint("More than one amount was heard. Enter the right one.")
        AmountField(form.amount, { text -> model.update { it.copy(amount = text) } }, "How much")
    }
    if (Question.KIND in asked) KindChoice(form, model::update)
    if (Question.PERSON in asked) {
        PersonField("Who", form.personName, view) { name -> model.update { it.copy(personName = name) } }
    }
    if (Question.REST in asked) RestChoice(form, view, model::update)
    if (Question.ACCOUNT in asked && !(form.kind == EntryKind.SPENT && form.paidByOther)) {
        val label = when {
            form.kind == EntryKind.TRANSFER -> "From which account"
            form.kind == EntryKind.RECEIVED || form.kind == EntryKind.BORROWED ||
                form.kind == EntryKind.PAID_BACK && form.theyPaidMe -> "Into which account"
            form.kind == null -> "Which account"
            else -> "From which account"
        }
        AccountChoice(label, form.accountId, view, onAddAccount) { id -> model.update { it.copy(accountId = id) } }
    }
    if (Question.TO_ACCOUNT in asked) {
        AccountChoice("To which account", form.toAccountId, view, onAddAccount) { id ->
            model.update { it.copy(toAccountId = id) }
        }
    }
}
