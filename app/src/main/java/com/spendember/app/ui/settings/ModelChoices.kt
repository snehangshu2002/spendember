package com.spendember.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spendember.app.voice.Hearing
import com.spendember.app.voice.OnlineException
import com.spendember.app.voice.Provider
import com.spendember.app.voice.SmartReader
import com.spendember.app.voice.SpeechModel
import com.spendember.app.voice.Understanding
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Who hears the user and who understands: this phone alone, or a provider. Main thread only. */
class ModelChoices(
    private val scope: CoroutineScope,
    private val smart: SmartReader,
    val speechModel: SpeechModel,
    /** For the download, which goes on when Settings is closed. */
    private val appScope: CoroutineScope,
) {
    // ---------- The two choices ----------

    val hearing: Hearing get() = smart.hearing

    /** What can be chosen right now. A provider needs a key first. */
    val hearingOptions: List<Hearing>
        get() = listOf(Hearing.Android) + listOf(Hearing.Model).filter { speechModel.isReady || hearing == it } +
            Provider.entries.filter { it.hears && (hasKey(it) || hearing == Hearing.Online(it)) }.map { Hearing.Online(it) }

    fun choose(next: Hearing) = smart.chooseHearing(next)

    val understanding: Understanding get() = smart.understanding

    val understandingOptions: List<Understanding>
        get() = buildList {
            add(Understanding.Rules)
            // A model that answered before is offered again.
            Provider.entries.filter(::hasKey).forEach { of -> smart.onlineModel(of)?.let { add(Understanding.Online(of, it)) } }
        }

    fun choose(next: Understanding) = smart.chooseUnderstanding(next)

    // ---------- The model on the phone ----------

    /** Getting it means wanting to use it. */
    fun getSpeechModel() = speechModel.download(appScope) { choose(Hearing.Model) }

    fun removeSpeechModel() {
        if (hearing == Hearing.Model) choose(Hearing.Android)
        appScope.launch { speechModel.remove() }
    }

    // ---------- Providers ----------

    /** The provider whose settings are open. */
    var looking by mutableStateOf<Provider?>(null)
        private set

    /** What that provider offers right now. Null before it was asked. */
    var offered by mutableStateOf<List<String>?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var onlineError by mutableStateOf<String?>(null)
        private set

    fun hasKey(of: Provider) = smart.hasKey(of)

    fun look(at: Provider) {
        if (busy) return
        looking = if (looking == at) null else at
        offered = null
        onlineError = null
    }

    /** From here on every recording goes to this provider. [newKey] may be blank when a key is saved. */
    fun letHear(newKey: String) = online { of ->
        keepKey(of, newKey)
        choose(Hearing.Online(of))
    }

    /** Asks for the provider's list of models. [newKey] may be blank when a key is saved. */
    fun showModels(newKey: String) = online { of ->
        keepKey(of, newKey)
        offered = withContext(Dispatchers.IO) { smart.client(of).models() }
    }

    private suspend fun keepKey(of: Provider, newKey: String) {
        val key = newKey.trim()
        if (key.isEmpty() && !smart.hasKey(of)) throw OnlineException("Enter your key first.")
        if (key.isNotEmpty()) withContext(Dispatchers.IO) { smart.saveKey(of, key) }
        smart.changed()
    }

    /** Uses [model] once it has answered a first question. */
    fun letUnderstand(model: String) = online { of ->
        withContext(Dispatchers.IO) { smart.client(of).ask(model, "Answer with one word.", "Say yes.") }
        choose(Understanding.Online(of, model))
        offered = null
    }

    fun forgetKey() = online { of ->
        offered = null
        smart.forgetKey(of)
    }

    private fun online(block: suspend (Provider) -> Unit) {
        val of = looking ?: return
        if (busy) return
        busy = true
        onlineError = null
        scope.launch {
            try {
                block(of)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OnlineException) {
                onlineError = e.message
            } catch (e: Exception) {
                onlineError = "That did not work. Try again."
            } finally {
                busy = false
            }
        }
    }
}
