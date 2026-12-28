package com.spendember.app.ui.settings

import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spendember.app.voice.Download
import com.spendember.app.voice.Fit
import com.spendember.app.voice.Hearing
import com.spendember.app.voice.OnlineException
import com.spendember.app.voice.PHONE_MODELS
import com.spendember.app.voice.PhoneFacts
import com.spendember.app.voice.PhoneModel
import com.spendember.app.voice.Provider
import com.spendember.app.voice.SmartReader
import com.spendember.app.voice.Understanding
import com.spendember.app.voice.fitOf
import com.spendember.app.voice.suggestedModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Who hears the user and who understands: a model on this phone, or a provider. Main thread only. */
class ModelChoices(private val scope: CoroutineScope, private val smart: SmartReader) {
    init {
        smart.downloads.resume(PHONE_MODELS)
    }

    // ---------- The two choices ----------

    val hearing: Hearing get() = smart.hearingChoice

    /** Who hears now, also when the choice is automatic. */
    val hearsNow: Hearing get() = smart.hearing

    /** What can be chosen right now. A provider needs a key first, and the model must be here. */
    val hearingOptions: List<Hearing>
        get() = buildList {
            add(Hearing.Automatic)
            if (has(smart.model) && smart.model.hears || hearing == Hearing.PhoneModel) add(Hearing.PhoneModel)
            add(Hearing.Android)
            Provider.entries.filter { it.hears && (hasKey(it) || hearing == Hearing.Online(it)) }.forEach { add(Hearing.Online(it)) }
        }

    /** The name of the model on this phone. */
    val phoneModel: String get() = smart.model.name

    fun choose(next: Hearing) = smart.chooseHearing(next)

    val understanding: Understanding get() = smart.understanding

    val understandingOptions: List<Understanding>
        get() = buildList {
            add(Understanding.Rules)
            PHONE_MODELS.filter { has(it) && fit(it) != Fit.NO_MEMORY }.forEach { add(Understanding.OnPhone(it)) }
            // A model that answered before is offered again.
            Provider.entries.filter(::hasKey).forEach { of -> smart.onlineModel(of)?.let { add(Understanding.Online(of, it)) } }
        }

    fun choose(next: Understanding) = smart.chooseUnderstanding(next)

    // ---------- On this phone ----------

    /** Read again when a file came or went, because that changes the free storage. */
    val phone: PhoneFacts by derivedStateOf {
        smart.hearingChoice
        smart.store.phone()
    }
    val suggested: PhoneModel? get() = suggestedModel(phone)
    val stoppedWhileStarting: Boolean get() = smart.stoppedWhileStarting

    fun has(model: PhoneModel): Boolean {
        smart.hearingChoice // Compose looks again when anything is chosen, fetched or deleted.
        return smart.store.has(model)
    }

    fun isUsed(model: PhoneModel) =
        understanding == Understanding.OnPhone(model) || hearsNow == Hearing.PhoneModel && smart.model == model

    /** A file that is here already needs no more room. */
    fun fit(model: PhoneModel): Fit = fitOf(model, phone).let { if (it == Fit.NO_SPACE && has(model)) Fit.GOOD else it }

    val downloads: Map<String, Download> get() = smart.downloads.states
    var error by mutableStateOf<String?>(null)
        private set

    /** From 0 to 1 while a file of the user's own is copied. */
    var copying by mutableStateOf<Float?>(null)
        private set

    fun download(model: PhoneModel, mobileData: Boolean) {
        error = null
        smart.downloads.start(model, mobileData)
    }

    fun stopDownload(model: PhoneModel) = smart.downloads.stop(model)

    fun use(model: PhoneModel) = choose(Understanding.OnPhone(model))

    fun delete(model: PhoneModel) = smart.delete(model)

    fun import(from: Uri) {
        if (copying != null) return
        error = null
        copying = 0f
        scope.launch {
            try {
                smart.store.import(from) { copying = it }.fold({ use(it) }, { error = it.message })
            } finally {
                copying = null
            }
        }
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
