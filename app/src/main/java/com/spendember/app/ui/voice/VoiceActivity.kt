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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spendember.app.MainActivity
import com.spendember.app.core.Money
import com.spendember.app.lock.HoldBackUntilLocked
import com.spendember.app.lock.LockedPart
import com.spendember.app.lock.appLock
import com.spendember.app.lock.rememberAppLock
import com.spendember.app.ui.AmountField
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FieldLabel
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.IconButton
import com.spendember.app.ui.Icons
import com.spendember.app.ui.InputField
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.ListRow
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.RowsCard
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.Stamped
import com.spendember.app.ui.Warning
import com.spendember.app.ui.add.AccountChoice
import com.spendember.app.ui.add.AddFields
import com.spendember.app.ui.add.AddForm
import com.spendember.app.ui.add.KindChoice
import com.spendember.app.ui.add.LocalSavedHidden
import com.spendember.app.ui.add.PersonField
import com.spendember.app.ui.add.RestChoice
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.hideFromScreenshots
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.Leaning
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.SpendemberTheme
import com.spendember.app.ui.theme.Tone
import com.spendember.app.voice.Hearing
import com.spendember.app.voice.SpeechState
import com.spendember.app.voice.Spoken
import com.spendember.app.voice.SpokenLanguage
import com.spendember.app.voice.Understanding

/** The box that listens. It adds, answers and changes, and asks before it saves. Opened from the app and the widgets. */
class VoiceActivity : ComponentActivity() {
    private val model by viewModels<VoiceViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideFromScreenshots(window, appLock.isOn)
        setContent {
            SpendemberTheme {
                HoldBackUntilLocked()
                VoiceBox(model, onClose = ::close, onOpenApp = ::openApp, onSettings = ::openSettings, onEntry = ::openEntry)
            }
        }
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM)
    }

    override fun onStart() {
        super.onStart()
        // The lock may have been turned on while this box waited behind other screens.
        hideFromScreenshots(window, appLock.isOn)
    }

    /** Tells the Quick add box what was bought, or that everything is saved already. */
    private fun close() {
        val filled = model.filled
        when {
            filled != null -> setResult(RESULT_OK, Intent().putExtra(SPOKEN, filled))
            model.done -> setResult(SAVED)
        }
        finish()
    }

    private fun openEntry(id: Long) {
        startActivity(MainActivity.showEntryIntent(this, id))
        finish()
    }

    private fun openSettings() {
        startActivity(MainActivity.settingsIntent(this))
        finish()
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, VoiceActivity::class.java)

        internal const val EXTRA_FILL = "fill"
        internal const val EXTRA_WORDS = "words"
        internal const val EXTRA_TYPING = "typing"
        private const val SPOKEN = "spoken"

        /** The result when the box saved everything itself. */
        const val SAVED = RESULT_FIRST_USER

        /** From a widget each tap starts a fresh box. With [typing] it does not listen first. */
        fun widgetIntent(context: Context, typing: Boolean = false): Intent =
            intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                // Keeps the pending intents of the widget buttons apart.
                .setData(Uri.parse("spendember://voice/${if (typing) "type" else "speak"}"))
                .putExtra(EXTRA_TYPING, typing)

        /**
         * For the Quick add box. A plain expense comes back through [spokenIn]; anything else is
         * confirmed and saved here. [words] were typed already, so nothing is recorded.
         */
        fun fillIntent(context: Context, words: String? = null): Intent =
            intent(context).putExtra(EXTRA_FILL, true).putExtra(EXTRA_TYPING, words != null).putExtra(EXTRA_WORDS, words)

        fun spokenIn(result: Intent?): Spoken? = result?.let { IntentCompat.getSerializableExtra(it, SPOKEN, Spoken::class.java) }
    }
}

@Composable
private fun VoiceBox(model: VoiceViewModel, onClose: () -> Unit, onOpenApp: () -> Unit, onSettings: () -> Unit, onEntry: (Long) -> Unit) {
    LaunchedEffect(model.done, model.filled) { if (model.done || model.filled != null) onClose() }
    // Never listens while the box is not on the screen.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.speech.release() }
    val view = model.view
    val form = model.form
    val answer = model.answer
    val proposal = model.proposal
    val finished = model.finished
    val waiting = form == null && answer == null && proposal == null
    val locked = rememberAppLock().locked
    // Adding goes on while locked. Whatever would show saved things waits for the unlock.
    val hidden = locked && finished.let { done ->
        done != null || proposal != null || answer != null && answer !== HELP ||
            form != null && cardNeedsUnlock(model.spoken, form)
    }
    // Kept here, so that an unlock in between does not fold the card up again.
    var details by rememberSaveable(model.position) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        shape = CardShape,
        color = Tone.surface,
        contentColor = Tone.text,
        border = BorderStroke(2.dp, Tone.outline),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        hidden -> "Unlock to go on"
                        finished != null -> finished.text
                        proposal != null -> "Is this right?"
                        answer != null -> "Your answer"
                        form == null -> "Say it or ask"
                        model.count > 1 -> "Is this right? ${model.position + 1} of ${model.count}"
                        else -> "Is this right?"
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(Icons.Close, "Close", onClose)
            }
            when {
                model.failed -> {
                    Hint("Your ledger could not be opened here.")
                    PillButton("Open Spendember", onOpenApp, Modifier.fillMaxWidth())
                }
                view == null -> Hint("Opening your ledger")
                waiting && model.isReading -> Hint("Reading what you said")
                hidden -> {
                    Said(model.words)
                    LockedPart("This shows what you have saved, so it needs your fingerprint or PIN.", "${model.position}:${model.words}")
                    PillButton("Say something else", { model.again() }, Modifier.fillMaxWidth())
                }
                finished != null -> Done(model, finished, onClose)
                proposal != null -> Proposed(model, proposal)
                answer != null -> Answered(model, answer, onEntry, onClose)
                form == null -> Listening(model, listenAtOnce = !model.typing, onSettings)
                else -> CompositionLocalProvider(LocalSavedHidden provides locked) {
                    // The column's spacing does not reach through the provider.
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Confirm(model, form, view, details, { details = it }, onOpenApp)
                    }
                }
            }
        }
    }
}

// ---------- Listening ----------

@Composable
private fun Listening(model: VoiceViewModel, listenAtOnce: Boolean, onSettings: () -> Unit) {
    val context = LocalContext.current
    val lock = rememberAppLock()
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
                    else -> {
                        lock.startTrip()
                        permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            },
        )
        val said = speech.partial
        Text(
            when {
                speech.isBusy && said.isNotEmpty() -> said
                state == SpeechState.Listening -> "Listening. Tap when you are done."
                state == SpeechState.Working -> "Working out what you said"
                else -> "Tap and speak"
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (!speech.isBusy) Hint("Add “Cha 20 taka”, ask “Food e koto gelo ei mase?”, or change “Delete the last tea”.")
    HelperStatus(model)
    if (state is SpeechState.Failed) {
        Warning(state.message)
        if (state.canDownload) {
            PillButton("Get ${model.language.label} for offline use", { model.download() }, kind = ButtonKind.ACCENT)
        }
    }
    if (refused) {
        Warning("The microphone is not allowed. You can allow it in the app's settings, or type below.")
        PillButton("Open app settings", {
            lock.startTrip()
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        })
    }
    InputField(
        value = model.typed,
        onValueChange = { model.typed = it },
        label = "Or type it",
        placeholder = "Biryani 180, or how much did I spend?",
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
    PillButton("Settings for voice and AI", onSettings, Modifier.fillMaxWidth())
}

/** Where the recording and the sentence go, if they leave the phone. */
@Composable
private fun HelperStatus(model: VoiceViewModel) {
    val hears = (model.hearing as? Hearing.Online)?.provider?.label
    val understands = (model.understanding as? Understanding.Online)?.provider?.label
    when {
        hears != null && hears == understands -> Hint("Your recordings, and sentences the app is not sure about, go to $hears.")
        else -> {
            if (hears != null) Hint("Your recordings go to $hears.")
            if (understands != null) Hint("Sentences the app is not sure about go to $understands.")
        }
    }
    if (understands != null) model.problem?.let { Warning("$it The app used its own rules instead.") }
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
            Modifier.size(88.dp).clip(PillShape).background(Tone.accent).border(2.5.dp, Tone.outline, PillShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = if (listening) "Stop listening" else "Start listening" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (listening) Icons.Check else Icons.Mic, null, Modifier.size(36.dp), tint = Tone.onAccent)
        }
    }
}

// ---------- Answering ----------

private const val MOST_ROWS = 5

@Composable
private fun Said(words: String) = Text(
    // Its size is relative, so it must be a span and not the style of the whole text.
    buildAnnotatedString { withStyle(Leaning) { append("“$words”") } },
    style = MaterialTheme.typography.titleLarge,
    color = Tone.muted,
)

@Composable
private fun Answered(model: VoiceViewModel, answer: Answer, onEntry: (Long) -> Unit, onClose: () -> Unit) {
    Said(model.words)
    Stamped(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(answer.title, style = MaterialTheme.typography.headlineMedium)
        answer.main?.let { BigAmount(it) }
        answer.lines.forEach { (label, value) ->
            AmountLine(label, value, labelColor = Tone.muted, amountStyle = MaterialTheme.typography.titleMedium)
        }
        answer.note?.let { Hint(it) }
    }
    if (answer.entries.isNotEmpty()) {
        RowsCard {
            answer.entries.take(MOST_ROWS).forEachIndexed { index, item ->
                ListRow(
                    title = item.title,
                    detail = "${item.kind.label}, ${formatDate(item.date)}",
                    amount = item.entry.amount.format(),
                    first = index == 0,
                    onClick = { onEntry(item.entry.id) },
                )
            }
        }
        val more = answer.entries.size - MOST_ROWS
        if (more > 0) Hint(if (more == 1) "and 1 more entry" else "and $more more entries")
    }
    PillButton("Say something else", { model.again() }, Modifier.fillMaxWidth(), kind = ButtonKind.ACCENT)
    PillButton("Close", onClose, Modifier.fillMaxWidth())
}

// ---------- Changing ----------

@Composable
private fun Proposed(model: VoiceViewModel, proposal: Proposal) {
    Said(model.words)
    Stamped {
        Text(proposal.title, style = MaterialTheme.typography.headlineMedium)
        @Composable
        fun Lines(lines: List<Pair<String, String>>) = lines.forEach { (label, value) ->
            AmountLine(label, value, labelColor = Tone.muted, amountStyle = MaterialTheme.typography.titleMedium)
        }
        Lines(proposal.before)
        if (proposal.after.isNotEmpty()) {
            if (proposal.before.isNotEmpty()) SectionTitle("Will", leaning = "become")
            Lines(proposal.after)
        }
    }
    if (proposal.options.size > 1) {
        Column {
            FieldLabel("Another one?")
            ChoiceRow(
                options = proposal.options,
                selected = proposal.options.firstOrNull { it.entry.id == proposal.chosen },
                label = { "${it.title} ${it.entry.amount.format()}, ${formatDate(it.date)}" },
                onSelect = { model.chooseEntry(it.entry.id) },
                columns = 1,
            )
        }
    }
    ErrorText(proposal.problem ?: model.error)
    if (proposal.problem == null) {
        PillButton(
            if (model.saving) "Saving" else proposal.confirm,
            { model.apply() },
            Modifier.fillMaxWidth(),
            kind = if (proposal.removes) ButtonKind.DANGER else ButtonKind.PRIMARY,
            enabled = !model.saving,
        )
    }
    PillButton("No, say it again", { model.again() }, Modifier.fillMaxWidth(), enabled = !model.saving)
}

@Composable
private fun Done(model: VoiceViewModel, finished: VoiceViewModel.Finished, onClose: () -> Unit) {
    ErrorText(model.error)
    if (finished.undoEntryId != null) PillButton("Undo", { model.undo() }, Modifier.fillMaxWidth(), enabled = !model.saving)
    PillButton("Say something else", { model.again() }, Modifier.fillMaxWidth())
    PillButton("Done", onClose, Modifier.fillMaxWidth(), kind = ButtonKind.PRIMARY)
}

// ---------- Confirming ----------

@Composable
private fun Confirm(
    model: VoiceViewModel,
    form: AddForm,
    view: LedgerView,
    details: Boolean,
    onDetails: (Boolean) -> Unit,
    onAddAccount: () -> Unit,
) {
    val summary = summaryOf(form, view)
    // Which names are new would tell which ones are saved.
    val added = if (LocalSavedHidden.current) emptyList() else newPeople(form, view)

    Said(model.words)
    Stamped {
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
        PillButton("Change details", { onDetails(true) }, Modifier.fillMaxWidth())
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
        onDetails(false)
        model.again()
    }, Modifier.fillMaxWidth())
}

/** Only what the sentence left open. */
@Composable
private fun Questions(model: VoiceViewModel, form: AddForm, view: LedgerView, onAddAccount: () -> Unit) {
    val asked = model.asked
    if (Question.AMOUNT in asked) {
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
