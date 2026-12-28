package com.spendember.app.ui.voice

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.spendember.app.SpendemberApp
import com.spendember.app.core.crypto.SecretFile
import com.spendember.app.ledger.PostResult
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.add.AddForm
import com.spendember.app.ui.add.FormRequest
import com.spendember.app.ui.add.buildRequest
import com.spendember.app.ui.buildLedgerView
import com.spendember.app.voice.Agreed
import com.spendember.app.voice.OnDeviceSpeech
import com.spendember.app.voice.RecordedSpeech
import com.spendember.app.voice.SpeechException
import com.spendember.app.voice.SpeechInput
import com.spendember.app.voice.SpokenLanguage
import com.spendember.app.voice.Spoken
import com.spendember.app.voice.VoiceParser
import com.spendember.app.voice.agreed
import com.spendember.app.voice.events
import com.spendember.app.voice.onlineSpeech
import com.spendember.app.voice.without
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FORM = "form"
private const val WORDS = "words"
private const val SEVERAL = "several"
private const val UNCLEAR = "unclear"
private const val ASKED = "asked"
private const val EVENTS = "events"
private const val POSITION = "position"
private const val LANGUAGE = "language"
private const val ONLINE = "online"

class VoiceViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val graph = (app as SpendemberApp).graph
    private val prefs = app.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val onDevice = OnDeviceSpeech(app)
    private val sarvamKey = SecretFile(app, "sarvam")
    private val online = onlineSpeech(viewModelScope, readKey = sarvamKey::read)
    /** The last recording Gemma heard, with the amounts it was not sure about. */
    private var heard: Agreed? = null
    private val byModel = RecordedSpeech(viewModelScope) { wav, language ->
        val (words, digits) = smart.hear(wav, language)
            ?: throw SpeechException("Gemma could not hear that. Try again, or type the sentence.")
        val both = view?.let { parserFor(it).agreed(words, digits) } ?: Agreed(words, emptySet())
        heard = both
        both.text
    }

    /** Off until the user turns it on. While it is on, recordings go to Sarvam. */
    var isOnline by mutableStateOf(prefs.getBoolean(ONLINE, false))
        private set
    var hasKey by mutableStateOf(sarvamKey.exists)
        private set
    var settingsError by mutableStateOf<String?>(null)
        private set

    val speech: SpeechInput
        get() = when {
            isOnline -> online
            smartOn -> byModel
            else -> onDevice
        }

    var view by mutableStateOf<LedgerView?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    var language by mutableStateOf(
        SpokenLanguage.entries.firstOrNull { it.name == prefs.getString(LANGUAGE, null) } ?: SpokenLanguage.BENGALI,
    )
        private set

    /** Typed instead of spoken. */
    var typed by mutableStateOf("")

    /** The suggestion. Null while there is nothing to confirm. */
    var form by mutableStateOf(saved.get<AddForm>(FORM))
        private set
    var words by mutableStateOf(saved.get<String>(WORDS).orEmpty())
        private set
    var severalAmounts by mutableStateOf(saved.get<Boolean>(SEVERAL) == true)
        private set

    var unclearAmount by mutableStateOf(saved.get<Boolean>(UNCLEAR) == true)
        private set

    /** Everything asked so far. An answered question stays, so its field does not vanish while typing. */
    var asked by mutableStateOf(saved.get<ArrayList<Question>>(ASKED)?.toSet().orEmpty())
        private set

    /** Everything heard in one recording. Each event gets its own card, one after the other. */
    private var events: List<Spoken> = saved.get<ArrayList<Spoken>>(EVENTS).orEmpty()
    var position by mutableStateOf(saved.get<Int>(POSITION) ?: 0)
        private set
    var count by mutableStateOf(events.size)
        private set

    private val smart = graph.smartReader
    private var reading: Job? = null

    /** True while the sentence is being read. */
    var isReading by mutableStateOf(false)
        private set
    val smartFits: Boolean get() = smart.fits
    var smartOn by mutableStateOf(smart.isOn)
        private set
    val smartReady: Boolean get() = smart.isReady
    var hasModel by mutableStateOf(smart.hasModel)
        private set
    var smartStopped by mutableStateOf(smart.stoppedWhileStarting)
        private set

    /** From 0 to 1 while the model file is copied. */
    var copying by mutableStateOf<Float?>(null)
        private set
    var smartError by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    init {
        smart.open()
        showSmart()
        viewModelScope.launch {
            try {
                graph.ensureReady()
                graph.store.snapshot
                    .map { data -> ZoneId.systemDefault().let { buildLedgerView(data, LocalDate.now(it), it) } }
                    .flowOn(Dispatchers.Default)
                    // Saving changes what is due, which must not change the card while it closes.
                    .collect { if (!saving && !done) view = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
        }
    }

    /** The only way online voice starts. [newKey] may be blank when a key is already saved. */
    fun turnOnline(newKey: String, onDone: () -> Unit) {
        val key = newKey.trim()
        if (key.isEmpty() && !hasKey) {
            settingsError = "Enter your Sarvam key"
            return
        }
        viewModelScope.launch {
            try {
                if (key.isNotEmpty()) withContext(Dispatchers.IO) { sarvamKey.write(key) }
                hasKey = true
                switchOnline(true)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                settingsError = "Could not save the key. Try again."
            }
        }
    }

    fun turnOffline() = switchOnline(false)

    fun forgetKey() {
        switchOnline(false)
        hasKey = false
        // Closing the box right after the tap must not keep the key.
        viewModelScope.launch { withContext(NonCancellable + Dispatchers.IO) { sarvamKey.delete() } }
    }

    private fun switchOnline(on: Boolean) {
        speech.release()
        settingsError = null
        isOnline = on
        prefs.edit { putBoolean(ONLINE, on) }
    }

    fun download() = onDevice.download(language)

    fun choose(next: SpokenLanguage) {
        speech.release()
        language = next
        prefs.edit { putString(LANGUAGE, next.name) }
    }

    private fun showSmart() {
        smartOn = smart.isOn
        hasModel = smart.hasModel
        smartStopped = smart.stoppedWhileStarting
    }

    /** The model takes about 3 GB of memory, so it is not kept while the box is out of sight. */
    fun rest() {
        if (!isReading) smart.close()
    }

    fun wake() = smart.open()

    fun turnSmart(on: Boolean) {
        smartError = null
        speech.release()
        smart.turn(on)
        if (on) smart.open() else smart.close()
        showSmart()
    }

    fun importModel(from: Uri) {
        if (copying != null) return
        smartError = null
        copying = 0f
        viewModelScope.launch {
            try {
                smartError = smart.import(from) { copying = it }
                smart.open()
            } finally {
                copying = null
                showSmart()
            }
        }
    }

    fun deleteModel() {
        smart.delete()
        hasModel = false
        smartOn = false
    }

    fun understand(sentence: String) {
        val current = view ?: return
        if (sentence.isBlank() || isReading) return
        val parser = parserFor(current)
        val unsure = heard?.takeIf { it.text == sentence }?.unsure.orEmpty()
        heard = null
        isReading = true
        reading = viewModelScope.launch {
            try {
                val answer = smart.read(sentence)
                events = withContext(Dispatchers.Default) { parser.events(sentence, answer).without(unsure) }
                count = events.size
                saved[EVENTS] = ArrayList(events)
                show(0, current)
            } finally {
                isReading = false
            }
        }
    }

    private fun parserFor(current: LedgerView) = VoiceParser(
        people = current.data.people.map { it.name },
        accounts = current.accounts.map { it.account },
        categories = current.categories,
        today = current.today,
    )

    private fun show(index: Int, current: LedgerView) {
        val spoken = events[index]
        position = index
        saved[POSITION] = index
        words = spoken.words
        severalAmounts = spoken.severalAmounts
        saved[WORDS] = words
        saved[SEVERAL] = severalAmounts
        unclearAmount = spoken.unclearAmount
        saved[UNCLEAR] = unclearAmount
        asked = emptySet()
        put(voiceForm(spoken, current, "voice:${UUID.randomUUID()}", Instant.now()), current)
    }

    fun update(change: (AddForm) -> AddForm) {
        val current = form ?: return
        if (saving || done) return
        put(change(current), view ?: return)
    }

    private fun put(next: AddForm, current: LedgerView) {
        error = null
        form = next
        asked = asked + questionsFor(next, current)
        saved[FORM] = next
        saved[ASKED] = ArrayList(asked)
    }

    /** Leaves this event out and shows the next one. */
    fun skip() {
        if (saving || done) return
        viewModelScope.launch { next() }
    }

    private suspend fun next() {
        if (position + 1 >= events.size) {
            done = true
            return
        }
        // The entry just saved may have changed what is due, or added a person.
        val zone = ZoneId.systemDefault()
        val current = withContext(Dispatchers.Default) {
            buildLedgerView(graph.store.snapshot.first(), LocalDate.now(zone), zone)
        }
        view = current
        show(position + 1, current)
    }

    /** Throws the suggestion away and starts again. */
    fun again() {
        events = emptyList()
        count = 0
        saved.remove<ArrayList<Spoken>>(EVENTS)
        form = null
        error = null
        saved.remove<AddForm>(FORM)
    }

    /** The user's tap on the card is what confirms the entry. */
    fun confirm() {
        val current = form ?: return
        if (saving || done) return
        val request = buildRequest(current, view ?: return)
        if (request is FormRequest.Invalid) {
            error = request.message
            return
        }
        saving = true
        error = null
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    when (request) {
                        is FormRequest.Move -> graph.writer.postTransfer(request.transfer)
                        is FormRequest.Post -> graph.writer.post(request.candidate)
                        is FormRequest.Invalid -> throw IllegalStateException("Checked before saving")
                    }
                }
                when (result) {
                    is PostResult.Posted, is PostResult.Duplicate -> next()
                    is PostResult.Rejected -> error = result.error.message
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not save. Try again."
            } finally {
                saving = false
            }
        }
    }

    override fun onCleared() {
        online.release()
        byModel.release()
        onDevice.release()
        smart.close()
    }
}
