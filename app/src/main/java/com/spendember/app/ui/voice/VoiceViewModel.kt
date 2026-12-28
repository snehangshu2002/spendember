package com.spendember.app.ui.voice

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.spendember.app.SpendemberApp
import com.spendember.app.ledger.LedgerWriter
import com.spendember.app.ledger.PostResult
import com.spendember.app.ui.EntryKind
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.add.AddForm
import com.spendember.app.ui.add.FormRequest
import com.spendember.app.ui.add.buildRequest
import com.spendember.app.ui.buildLedgerView
import com.spendember.app.voice.Agreed
import com.spendember.app.voice.Ask
import com.spendember.app.voice.Change
import com.spendember.app.voice.Command
import com.spendember.app.voice.CommandReader
import com.spendember.app.voice.Hearing
import com.spendember.app.voice.NotKnown
import com.spendember.app.voice.PHONE_MODELS
import com.spendember.app.voice.ROUTE_INSTRUCTIONS
import com.spendember.app.voice.RemoveEntry
import com.spendember.app.voice.OnDeviceSpeech
import com.spendember.app.voice.RecordedSpeech
import com.spendember.app.voice.SmartState
import com.spendember.app.voice.SpeechException
import com.spendember.app.voice.SpeechInput
import com.spendember.app.voice.SpokenLanguage
import com.spendember.app.voice.Spoken
import com.spendember.app.voice.Understanding
import com.spendember.app.voice.VoiceParser
import com.spendember.app.voice.agreed
import com.spendember.app.voice.events
import com.spendember.app.voice.isClear
import com.spendember.app.voice.isPlainSpending
import com.spendember.app.voice.onlineSpeech
import com.spendember.app.voice.routeQuestion
import com.spendember.app.voice.without
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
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

class VoiceViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val graph = (app as SpendemberApp).graph
    private val prefs = app.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val onDevice = OnDeviceSpeech(app)
    private val smart = graph.smartReader
    private val online = onlineSpeech(viewModelScope, smart)

    /** Opened by the Quick add box, which only wants to know what was bought. */
    private val fills: Boolean = saved.get<Boolean>(VoiceActivity.EXTRA_FILL) == true

    /** True when the box was opened to type. Then it does not start listening by itself. */
    val typing: Boolean = saved.get<Boolean>(VoiceActivity.EXTRA_TYPING) == true

    /** A question or an order, or else what the model said about the events in the sentence. */
    private class Decision(val command: Command?, val answer: String?)

    /** The last recording Gemma heard, and what it made of it. */
    private class Heard(val agreed: Agreed, val decision: Decision)
    private var heard: Heard? = null
    private val byModel = RecordedSpeech(viewModelScope, early = true) { wav, language, show ->
        val (words, digits) = smart.hear(wav, language, show)
            ?: throw SpeechException("That could not be heard. Try again, or type the sentence.")
        val parser = view?.let { parserFor(it) }
        val both = parser?.agreed(words, digits) ?: Agreed(words, emptySet())
        heard = view?.let { Heard(both, decide(both.text, it)) }
        both.text
    }

    /** Follows the choice in Settings, but a recording that runs is never left to itself. */
    val speech: SpeechInput
        get() = listOf(online, byModel, onDevice).firstOrNull { it.isBusy } ?: when (smart.hearing) {
            is Hearing.Online -> online
            Hearing.PhoneModel -> if (smartState != SmartState.FAILED) byModel else onDevice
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

    /** The answer to a question. */
    var answer by mutableStateOf<Answer?>(null)
        private set

    /** What an order would change, to be confirmed. */
    var proposal by mutableStateOf<Proposal?>(null)
        private set
    private var change: Change? = null

    /** What was just changed, and the entry that can be brought back. */
    class Finished(val text: String, val undoEntryId: Long?)
    var finished by mutableStateOf<Finished?>(null)
        private set

    /** For the Quick add box: a plain expense, which it shows itself. */
    var filled by mutableStateOf<Spoken?>(null)
        private set

    /** Everything heard in one recording. Each event gets its own card, one after the other. */
    private var events: List<Spoken> = saved.get<ArrayList<Spoken>>(EVENTS).orEmpty()
    var position by mutableStateOf(saved.get<Int>(POSITION) ?: 0)
        private set
    var count by mutableStateOf(events.size)
        private set

    private var reading: Job? = null

    /** True while the sentence is being read. */
    var isReading by mutableStateOf(false)
        private set
    val smartState: SmartState get() = smart.state

    // Chosen in Settings. Compose state, so a change shows here at once.
    val hearing: Hearing get() = smart.hearing
    val understanding: Understanding get() = smart.understanding
    val phoneModel: String get() = smart.model.name

    /** Why the provider did not understand the last sentence. */
    val problem: String? get() = smart.problem

    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    init {
        smart.open(toHear = true)
        smart.downloads.resume(PHONE_MODELS)
        viewModelScope.launch {
            try {
                graph.ensureReady()
                graph.store.snapshot
                    .map { data -> ZoneId.systemDefault().let { buildLedgerView(data, LocalDate.now(it), it) } }
                    .flowOn(Dispatchers.Default)
                    // Saving changes what is due, which must not change the card while it closes.
                    .collect {
                        if (!saving && !done) view = it
                        // Typed in the Quick add box, but more than it can show.
                        saved.remove<String>(VoiceActivity.EXTRA_WORDS)?.let { words -> understand(words) }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
        }
    }

    fun download() = onDevice.download(language)

    fun choose(next: SpokenLanguage) {
        speech.release()
        language = next
        prefs.edit { putString(LANGUAGE, next.name) }
    }

    fun rest() = smart.rest()

    fun wake() = smart.open(toHear = true)

    fun understand(sentence: String) {
        val current = view ?: return
        if (sentence.isBlank() || isReading) return
        val parser = parserFor(current)
        words = sentence
        val before = heard?.takeIf { it.agreed.text == sentence }
        val unsure = before?.agreed?.unsure.orEmpty()
        heard = null
        isReading = true
        reading = viewModelScope.launch {
            try {
                val decision = before?.decision ?: decide(sentence, current)
                when (val command = decision.command) {
                    is Ask -> {
                        answer = withContext(Dispatchers.Default) { answerTo(command, current) }
                        return@launch
                    }
                    is Change -> {
                        change = command
                        proposal = withContext(Dispatchers.Default) { proposalFor(command, current) }
                        // An amount that was not heard clearly is not used for a change either.
                        if (unsure.isNotEmpty()) {
                            proposal = proposal?.copy(problem = "The amount was not clear. Say it again, or type it.", run = null)
                        }
                        return@launch
                    }
                    NotKnown -> {
                        answer = HELP
                        return@launch
                    }
                    null -> Unit
                }
                events = withContext(Dispatchers.Default) { parser.events(sentence, decision.answer).without(unsure) }
                    .map { smart.sorted(it, current) }
                val only = events.singleOrNull()
                if (fills && only != null && only.isPlainSpending) {
                    filled = only
                    return@launch
                }
                count = events.size
                saved[EVENTS] = ArrayList(events)
                show(0, current)
            } finally {
                isReading = false
            }
        }
    }

    /**
     * What the sentence wants. The rules decide where they are sure, and the model is asked about
     * the rest. The Quick add box only ever adds.
     */
    private suspend fun decide(sentence: String, current: LedgerView): Decision {
        val parser = parserFor(current)
        if (!fills) {
            val reader = CommandReader(
                parser, current.data.people.map { it.name }, current.accounts.map { it.account }, current.categories,
                current.data.buttons.map { it.name }, current.data.repeating.map { it.name }, current.today,
            )
            val read = withContext(Dispatchers.Default) { reader.read(sentence) }
            if (read.certain && read.command != null) return Decision(read.command, null)
            val routed = if (read.certain) null else smart.ask(ROUTE_INSTRUCTIONS, routeQuestion(sentence))
            val command = if (routed == null) read.command else reader.read(sentence, routed)
            if (command != null) return Decision(command, null)
        }
        return Decision(null, answerFor(sentence, parser))
    }

    /** The user meant another entry than the likeliest one. */
    fun chooseEntry(id: Long) {
        val current = view ?: return
        if (saving) return
        proposal = proposalFor(change ?: return, current, id)
        error = null
    }

    /** The user's tap on the card is what changes something. */
    fun apply() {
        val current = proposal ?: return
        val run = current.run ?: return
        val undo = current.chosen.takeIf { change is RemoveEntry }
        act { writer ->
            run(writer).also { problem -> if (problem == null) finished = Finished(current.done, undo) }
        }
    }

    fun undo() {
        val id = finished?.undoEntryId ?: return
        act { writer -> writer.restore(id)?.message.also { if (it == null) finished = Finished("Brought back", null) } }
    }

    private fun act(block: suspend (LedgerWriter) -> String?) {
        if (saving) return
        saving = true
        error = null
        viewModelScope.launch {
            try {
                error = block(graph.writer)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not save. Try again."
            } finally {
                saving = false
            }
        }
    }

    /** The model is asked only when the rules are not sure. */
    private suspend fun answerFor(sentence: String, parser: VoiceParser?): String? =
        if (parser?.isClear(sentence) == true) null else smart.read(sentence)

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
        answer = null
        proposal = null
        change = null
        finished = null
        typed = ""
        saved.remove<AddForm>(FORM)
    }

    /** The user's tap on the card is what confirms the entry. */
    fun confirm() {
        val current = form ?: return
        if (saving || done) return
        // The name says what was bought, so it goes when the entry turned out to be something else.
        val request = buildRequest(if (current.kind == EntryKind.SPENT) current else current.copy(payee = null), view ?: return)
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
        smart.rest()
    }
}
