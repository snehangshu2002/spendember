package com.spendember.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.AmountLine
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.InputField
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.Progress
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.Stamped
import com.spendember.app.ui.ToggleChoice
import com.spendember.app.ui.Warning
import com.spendember.app.ui.theme.Tone
import com.spendember.app.voice.Download
import com.spendember.app.voice.Fit
import com.spendember.app.voice.Hearing
import com.spendember.app.voice.PHONE_MODELS
import com.spendember.app.voice.PhoneModel
import com.spendember.app.voice.Provider
import com.spendember.app.voice.Understanding
import com.spendember.app.voice.gigabytes

private val GAP = Arrangement.spacedBy(8.dp)

/** Everything about hearing and understanding: the two choices, the models on this phone, and the providers. */
@Composable
internal fun ModelSettings(models: ModelChoices) {
    Section("Who hears", "you") {
        ChoiceRow(
            options = models.hearingOptions,
            selected = models.hearing,
            label = { nameOf(it, models) },
            onSelect = models::choose,
            columns = 1,
        )
        Hint(
            when (val now = models.hearsNow) {
                is Hearing.Online -> "Every recording goes to ${now.provider.label}."
                Hearing.PhoneModel -> "${models.phoneModel} hears you. Recordings stay on this phone."
                else -> "Android hears you. Recordings stay on this phone, but many phones do not know Bengali offline. " +
                    "Then download a model that hears, or add ${listOfHearing()} below."
            },
        )
    }
    Section("Who understands", "you") {
        ChoiceRow(
            options = models.understandingOptions,
            selected = models.understanding,
            label = ::nameOf,
            onSelect = models::choose,
            columns = 1,
        )
        Hint(
            when (val now = models.understanding) {
                is Understanding.Online -> "What the rules are not sure about goes to ${now.provider.label}."
                is Understanding.OnPhone -> "It works on this phone and sends nothing."
                Understanding.Rules -> "The rules read the usual sentences. A model also reads unusual ones, finds categories " +
                    "and writes your summary."
            } + " You still check everything before it is saved.",
        )
    }
    PhoneModels(models)
    Providers(models)
}

private fun nameOf(who: Hearing, models: ModelChoices): String = when (who) {
    Hearing.Automatic -> "Automatic, always on this phone"
    Hearing.PhoneModel -> "${models.phoneModel}, on this phone"
    Hearing.Android -> "Android, on this phone"
    is Hearing.Online -> "${who.provider.label}, online"
}

private fun nameOf(who: Understanding): String = when (who) {
    Understanding.Rules -> "Only the rules, no model"
    is Understanding.OnPhone -> "${who.model.name}, on this phone"
    is Understanding.Online -> "${shortName(who.model)} at ${who.provider.label}, online"
}

private fun shortName(model: String) = model.removePrefix("models/")

/** "Sarvam, OpenAI or Groq" */
private fun listOfHearing(): String =
    Provider.entries.filter { it.hears }.map { it.label }.let { "${it.dropLast(1).joinToString(", ")} or ${it.last()}" }

@Composable
private fun Section(title: String, leaning: String, content: @Composable ColumnScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(title, leaning = leaning)
        content()
    }

@Composable
private fun PhoneModels(models: ModelChoices) = Section("Models on", "this phone") {
    val phone = models.phone
    val suggested = models.suggested
    Stamped {
        AmountLine("Phone", phone.name)
        AmountLine("Chip", phone.chip)
        AmountLine("Memory", gigabytes(phone.memory))
        AmountLine("Free storage", gigabytes(phone.freeStorage))
        Text(
            if (suggested != null) "Suggested: ${suggested.name}"
            else "No model fits on this phone right now. Use an online one below.",
            style = MaterialTheme.typography.titleMedium,
            color = Tone.accentText,
        )
    }
    if (models.stoppedWhileStarting) {
        Warning("The model was turned off because the app stopped while it was starting. Use it again, or choose a smaller one.")
    }
    ErrorText(models.error)
    Hint("Free, works without internet once downloaded, and sends nothing. From small to large:")
    var mobileData by rememberSaveable { mutableStateOf(false) }
    PHONE_MODELS.forEach { ModelCard(it, models, suggested = it == suggested, mobileData) }
    ToggleChoice("Allow mobile data for downloads", mobileData, { mobileData = !mobileData }, Modifier.fillMaxWidth())
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) models.import(file)
    }
    val copying = models.copying
    if (copying != null) Hint("Copying the model: ${(copying * 100).toInt()}%. Keep this page open.")
    else PillButton("I already have the file", { pick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(model: PhoneModel, models: ModelChoices, suggested: Boolean, mobileData: Boolean) {
    val fit = models.fit(model)
    val used = models.isUsed(model)
    Stamped {
        Text(
            model.name + when {
                used -> " (in use)"
                suggested -> " (suggested)"
                else -> ""
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (used || suggested) Tone.accentText else Tone.text,
        )
        Text(model.about, style = MaterialTheme.typography.bodyMedium)
        AmountLine("Made by", model.maker)
        AmountLine("Download", gigabytes(model.bytes))
        AmountLine("Hears your voice", if (model.hears) "Yes" else "No, words only")
        when (val download = models.downloads[model.id]) {
            is Download.Running -> {
                Progress((download.part * 100).toInt())
                Hint(
                    "${download.waiting ?: "Downloading"}: ${gigabytes((download.part * model.bytes).toLong())} of " +
                        "${gigabytes(model.bytes)}. It goes on when you close the app.",
                )
                PillButton("Stop", { models.stopDownload(model) }, description = "Stop downloading ${model.name}")
                return@Stamped
            }
            Download.Checking -> {
                Hint("Checking the file")
                return@Stamped
            }
            is Download.Failed -> ErrorText(download.message)
            Download.None, null -> Unit
        }
        when {
            fit == Fit.NO_MEMORY -> Hint("Needs more memory than this phone has.")
            models.has(model) -> Unit
            fit == Fit.NO_SPACE -> Hint("Free some storage first: it needs ${gigabytes(model.bytes)} and a little room.")
            else -> PillButton(
                "Download", { models.download(model, mobileData) }, kind = ButtonKind.ACCENT, description = "Download ${model.name}",
            )
        }
        if (models.has(model)) {
            FlowRow(horizontalArrangement = GAP, verticalArrangement = GAP) {
                if (!used && fit != Fit.NO_MEMORY) {
                    PillButton("Use this", { models.use(model) }, kind = ButtonKind.ACCENT, description = "Use ${model.name}")
                }
                PillButton("Delete", { models.delete(model) }, kind = ButtonKind.DANGER, description = "Delete ${model.name}")
            }
        }
    }
}

private const val MOST_SHOWN = 12

/** One list and one key for each provider, whether it hears, understands or both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Providers(models: ModelChoices) = Section("Online, with", "your own key") {
    Hint("Works on any phone, and off until you choose one. The provider charges your own account there. Tap one to set it up.")
    FlowRow(horizontalArrangement = GAP, verticalArrangement = GAP) {
        Provider.entries.forEach { FilterChoice(it.label, it == models.looking, { models.look(it) }, Tone.text) }
    }
    val provider = models.looking ?: return@Section
    var key by remember(provider) { mutableStateOf("") }
    var search by remember(provider) { mutableStateOf("") }
    val hasKey = models.hasKey(provider)
    val hearsNow = models.hearing == Hearing.Online(provider)
    Hint(provider.note)
    if (provider.hears) {
        Warning("If ${provider.label} hears you, every voice recording and its language go there. It holds whatever names and amounts you say.")
    }
    Warning(
        "If ${provider.label} understands you, it gets the sentences the app is not sure about, spending without a category, and " +
            "for your summary last week's or month's totals, categories and largest payment.",
    )
    provider.caution?.let { Warning(it) }
    Hint("Your list of entries, people and balances is never sent. Make a key at ${provider.keyPage}. It is stored encrypted on this phone.")
    InputField(
        value = key,
        onValueChange = { key = it },
        label = if (hasKey) "New key (a key is already saved)" else "${provider.label} API key",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation(),
    )
    ErrorText(models.onlineError)
    val ready = !models.busy && (key.isNotBlank() || hasKey)
    if (provider.hears) {
        if (hearsNow) Hint("${provider.label} hears you now. Your key is tried with the next recording.")
        if (!hearsNow || key.isNotBlank()) {
            PillButton(
                if (hearsNow) "Save the new key" else "Let ${provider.label} hear me",
                {
                    models.letHear(key)
                    key = ""
                },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.ACCENT,
                enabled = ready,
            )
        }
    }
    PillButton(
        if (models.busy) "One moment" else "Choose a model to understand me",
        { models.showModels(key) },
        Modifier.fillMaxWidth(),
        kind = ButtonKind.ACCENT,
        enabled = ready,
    )
    models.offered?.let { all ->
        if (all.size > MOST_SHOWN) InputField(search, { search = it }, label = "Search ${all.size} models")
        val found = all.filter { it.contains(search.trim(), ignoreCase = true) }
        Hint("Tap one to use it. Small ones, often called mini, flash, haiku or lite, are cheap and quick enough here.")
        ChoiceRow(
            options = found.take(MOST_SHOWN),
            selected = null,
            label = ::shortName,
            onSelect = models::letUnderstand,
            columns = 1,
        )
        if (found.size > MOST_SHOWN) Hint("and ${found.size - MOST_SHOWN} more. Search to find them.")
        if (found.isEmpty()) Hint("No model has that name.")
    }
    if (hasKey) {
        PillButton(
            "Remove the key from this phone", { models.forgetKey() }, Modifier.fillMaxWidth(), kind = ButtonKind.DANGER, enabled = !models.busy,
        )
    }
}
