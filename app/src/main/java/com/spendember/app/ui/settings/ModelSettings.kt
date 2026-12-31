package com.spendember.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.ChoiceRow
import com.spendember.app.ui.ErrorText
import com.spendember.app.ui.FilterChoice
import com.spendember.app.ui.Hint
import com.spendember.app.ui.InputField
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.Warning
import com.spendember.app.ui.theme.Tone
import com.spendember.app.voice.Hearing
import com.spendember.app.voice.ModelState
import com.spendember.app.voice.Provider
import com.spendember.app.voice.Understanding

private val GAP = Arrangement.spacedBy(8.dp)

/** Everything about hearing and understanding: the two choices, and the providers. */
@Composable
internal fun ModelSettings(models: ModelChoices) {
    // Without a key there is nothing to choose.
    if (models.hearingOptions.size == 1 && models.understandingOptions.size == 1) {
        Section("Voice", "entry") {
            Hint("Android hears you, and fixed rules read the sentence. This is free, works on this phone and sends nothing.")
            Hint(
                "Many phones do not know Bengali offline. Then get the speech model below, type the sentence, or tap the microphone on your keyboard: " +
                    "it writes what you say, but the maker of the keyboard may get your voice.",
            )
        }
    } else {
        Section("Who hears", "you") {
            ChoiceRow(models.hearingOptions, models.hearing, ::nameOf, models::choose, columns = 1)
            Hint(
                when (val now = models.hearing) {
                    is Hearing.Online -> "Every recording goes to ${now.provider.label}."
                    Hearing.Model -> "Recordings stay on this phone. Nothing is sent."
                    Hearing.Android -> "Recordings stay on this phone, but many phones do not know Bengali offline."
                },
            )
        }
        Section("Who understands", "you") {
            ChoiceRow(models.understandingOptions, models.understanding, ::nameOf, models::choose, columns = 1)
            Hint(
                when (val now = models.understanding) {
                    is Understanding.Online -> "What the rules are not sure about goes to ${now.provider.label}."
                    Understanding.Rules -> "The rules read the usual sentences."
                } + " You still check everything before it is saved.",
            )
        }
    }
    if (models.speechModel.works) SpeechModelSettings(models)
    Providers(models)
}

/** Gets or removes the model that hears on the phone. */
@Composable
private fun SpeechModelSettings(models: ModelChoices) = Section("Speech model,", "on this phone") {
    val model = models.speechModel
    val size = "${model.downloadBytes / 1_000_000} MB"
    when (val state = model.state) {
        ModelState.Ready -> {
            Hint("TinyASR is on this phone and hears Bengali and English without internet. Check the amount: it can mishear, like any other.")
            PillButton("Remove the speech model", { models.removeSpeechModel() }, Modifier.fillMaxWidth(), kind = ButtonKind.DANGER)
        }
        is ModelState.Getting -> {
            Hint("Getting it: ${(state.done * 100).toInt()} of 100. You can leave this page, but keep the app open.")
            PillButton("Stop", { model.cancel() }, Modifier.fillMaxWidth())
        }
        ModelState.Missing, is ModelState.Failed -> {
            Hint(
                "TinyASR hears Bengali and English without internet, and no recording leaves this phone. It is free. " +
                    "The download is $size and comes from Hugging Face, which sees your internet address but nothing from your entries.",
            )
            if (state is ModelState.Failed) ErrorText(state.message)
            PillButton("Get the speech model ($size)", { models.getSpeechModel() }, Modifier.fillMaxWidth(), kind = ButtonKind.ACCENT)
        }
    }
}

private fun nameOf(who: Hearing): String = when (who) {
    Hearing.Android -> "Android, on this phone"
    Hearing.Model -> "TinyASR, on this phone"
    is Hearing.Online -> "${who.provider.label}, online"
}

private fun nameOf(who: Understanding): String = when (who) {
    Understanding.Rules -> "Only the rules"
    is Understanding.Online -> "${shortName(who.model)} at ${who.provider.label}, online"
}

private fun shortName(model: String) = model.removePrefix("models/")

@Composable
private fun Section(title: String, leaning: String, content: @Composable ColumnScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(title, leaning = leaning)
        content()
    }

private const val MOST_SHOWN = 12

/** One list and one key for each provider, whether it hears, understands or both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Providers(models: ModelChoices) = Section("Online AI,", "if you want it") {
    Hint("You do not need this. It hears Bengali and reads unusual sentences, and is off until you enter your own key. The provider charges your own account there. Tap one to set it up.")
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
