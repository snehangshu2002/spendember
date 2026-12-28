package com.spendember.app.voice

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.spendember.app.core.crypto.SecretFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the model on this phone is doing, to show on the screen. */
enum class SmartState { OFF, LOADING, ON_GPU, ON_PROCESSOR, FAILED }

/**
 * Smart reading: who hears the user and who understands the sentence, chosen apart. Either can be the model on
 * this phone or a provider with the user's own key. The model on the phone loads when the voice box opens, and
 * stays ready for a few minutes after that. Nothing goes to a provider unless the user chose it.
 * Every failure means "no answer", and then the fixed rules read the sentence alone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SmartReader(private val context: Context) {
    private val prefs = context.getSharedPreferences("smart", Context.MODE_PRIVATE)
    val store = ModelStore(context)

    // Saved values are not Compose state, so their changes are counted, and reading one asks for the count.
    private var version by mutableIntStateOf(0)

    init {
        // Once, for those who set this up before hearing was a choice of its own. The Sarvam key stays where it is.
        if (!prefs.contains(HEARING)) {
            val voice = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
            val first = hearingBefore(voice.getBoolean(OLD_ONLINE, false), hasKey(Provider.SARVAM), provider)
            prefs.edit(commit = true) { putString(HEARING, first.saved) }
            voice.edit { remove(OLD_ONLINE) }
        }
    }

    /** The model on this phone that was chosen, downloaded or not. It is the one that hears, whoever understands. */
    val model: PhoneModel
        get() = PHONE_MODELS.firstOrNull { it.id == prefs.getString(MODEL, TESTED_MODEL) } ?: PHONE_MODELS.first()

    /** Who gets the sentences, or null when they stay on the phone. */
    val provider: Provider? get() = Provider.entries.firstOrNull { it.name == prefs.getString(PROVIDER, null) }
    fun onlineModel(of: Provider): String? = prefs.getString("$ONLINE_MODEL${of.name}", null)
    private fun secretOf(of: Provider) = SecretFile(
        context,
        // Older than the other providers, so its key has another name.
        if (of == Provider.SARVAM) "sarvam" else "provider_${of.name.lowercase()}",
    )
    fun hasKey(of: Provider): Boolean { version; return secretOf(of).exists }

    /** Call off the main thread. */
    fun saveKey(of: Provider, key: String) = secretOf(of).write(key)

    /** A key or a file changed, which nothing else says. Main thread only. */
    fun changed() { version++ }

    /** Call off the main thread. */
    fun client(of: Provider) = OnlineClient(of, secretOf(of).read().orEmpty())

    private fun change(edit: SharedPreferences.Editor.() -> Unit) {
        prefs.edit(action = edit)
        problem = null
        version++
        close()
        // The voice box is on the screen, so the model is needed again.
        if (inUse) open()
    }

    /** What the user chose, and who hears because of that. Compose state. */
    val hearingChoice: Hearing get() { version; return hearingFrom(prefs.getString(HEARING, null)) }
    val hearing: Hearing get() = hearingNow(hearingChoice, modelHears = ready && model.hears, modelOn = prefs.getBoolean(ON, true))

    fun chooseHearing(next: Hearing) = change {
        putString(HEARING, next.saved)
        // Chosen again after it was switched off for failing.
        if (next == Hearing.PhoneModel) remove(STOPPED).remove(STARTING)
    }

    /** Who understands. Compose state. */
    val understanding: Understanding
        get() {
            version
            val at = provider
            val online = at?.let(::onlineModel)
            return when {
                at != null && online != null -> Understanding.Online(at, online)
                onPhone -> Understanding.OnPhone(model)
                else -> Understanding.Rules
            }
        }

    /** Leaves who hears as it is. A provider must have a key, and its model must have answered once. */
    fun chooseUnderstanding(next: Understanding) = change {
        when (next) {
            Understanding.Rules -> {
                remove(PROVIDER).putBoolean(ON, false)
                // While the model still hears, its warning is still needed.
                if (hearingChoice != Hearing.PhoneModel) remove(STOPPED).remove(STARTING)
            }
            is Understanding.OnPhone -> remove(PROVIDER).putString(MODEL, next.model.id).putBoolean(ON, true).remove(STOPPED).remove(STARTING)
            is Understanding.Online -> putString(PROVIDER, next.provider.name).putString("$ONLINE_MODEL${next.provider.name}", next.model)
        }
    }

    /** That provider neither hears nor understands any more, and its key is gone. */
    suspend fun forgetKey(of: Provider) {
        change {
            if (provider == of) remove(PROVIDER)
            if (hearingChoice == Hearing.Online(of)) putString(HEARING, Hearing.Automatic.saved)
            remove("$ONLINE_MODEL${of.name}")
        }
        // Closing the screen right after the tap must not keep the key.
        withContext(NonCancellable + Dispatchers.IO) { secretOf(of).delete() }
        version++
    }

    /** What the provider said the last time it could not answer. */
    var problem by mutableStateOf<String?>(null)
        private set

    // The model may be used by one thread at a time, and closing it must wait for the last answer.
    private val one = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + one)
    private var loading: Deferred<EventModel?>? = null

    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var resting: Job? = null
    private var openings = 0

    /** True while something on the screen needs the model, and whether that is for hearing too. */
    private var inUse = false
    private var toHear = false

    /** The first start on a phone takes much longer than later ones. */
    var state by mutableStateOf(SmartState.OFF)
        private set

    private val phone by lazy { store.phone() }
    val fits: Boolean get() = fitOf(model, phone) != Fit.NO_MEMORY
    private val ready: Boolean get() = fits && store.has(model) && !stoppedWhileStarting

    /** True when the model on this phone understands. It may also only hear. */
    private val onPhone: Boolean get() = provider == null && ready && prefs.getBoolean(ON, true)

    /** True when there is more than the rules to understand a sentence. */
    val isOn: Boolean get() = provider != null || onPhone

    /** True when the app was stopped while the model was starting, so it was switched off. */
    val stoppedWhileStarting: Boolean get() { version; return prefs.getBoolean(STOPPED, false) }

    /** [toHear] when the user may speak, and not only type. Main thread only, like [close]. */
    fun open(toHear: Boolean = false) {
        this.toHear = toHear || inUse && this.toHear
        inUse = true
        openings++
        resting?.cancel()
        resting = null
        // A start that failed is tried again.
        if (state == SmartState.FAILED) close()
        if (loading != null || !onPhone && !(this.toHear && hearing == Hearing.PhoneModel)) return
        // Once can be the user closing the app. Twice in a row looks like a crash.
        if (prefs.getInt(STARTING, 0) >= 2) {
            prefs.edit { putBoolean(ON, false).putBoolean(STOPPED, true).remove(STARTING) }
            version++
            return
        }
        state = SmartState.LOADING
        val chosen = model
        val file = store.fileOf(chosen)
        loading = scope.async {
            // Written at once: a crash in the model takes the whole app with it.
            prefs.edit(commit = true) { putInt(STARTING, prefs.getInt(STARTING, 0) + 1) }
            val cache = File(context.cacheDir, "model").apply { mkdirs() }
            fun start(graphics: Boolean) = runCatching { EventModel(file, cache, graphics, chosen.hears) }.getOrNull()
            val onGpu = if (chosen.graphics) start(graphics = true) else null
            val model = onGpu ?: start(graphics = false)
            prefs.edit(commit = true) { remove(STARTING) }
            model.also {
                val now = when (it) {
                    null -> SmartState.FAILED
                    onGpu -> SmartState.ON_GPU
                    else -> SmartState.ON_PROCESSOR
                }
                // Not if it was closed in the meantime.
                main.launch { if (state == SmartState.LOADING) state = now }
            }
        }
    }

    /** What the model makes of the sentence, or null. */
    suspend fun read(sentence: String): String? =
        if (provider != null) askOnline(EVENT_INSTRUCTIONS, noteOf(sentence)) else if (!onPhone) null
        else ask(LONGEST_WAIT) { it.read(sentence) }.also { getReady() }

    /**
     * The words in a recording, heard twice, or null. [onWords] gets them after the first time, to
     * show. Can be cancelled between the two.
     */
    suspend fun hear(wav: ByteArray, language: SpokenLanguage, onWords: (String) -> Unit): Pair<String, String>? {
        val words = ask(LONGEST_START) { it.hear(wav, language, digits = false) } ?: return null
        onWords(words)
        val digits = ask(LONGEST_WAIT) { it.hear(wav, language, digits = true) } ?: return null
        return words to digits
    }

    /** What the model answers to one question with [instructions] of its own, or null. */
    suspend fun ask(instructions: String, text: String): String? =
        if (provider != null) askOnline(instructions, text) else if (!onPhone) null
        else ask(LONGEST_WAIT) { it.ask(instructions, text) }.also { getReady() }

    /** The same while the voice box is closed: loads the model for this, and lets it go afterwards. */
    suspend fun askOnce(instructions: String, text: String): String? = withContext(Dispatchers.Main.immediate) {
        if (provider != null) return@withContext askOnline(instructions, text)
        if (!onPhone) return@withContext null
        val borrowed = loading == null || resting != null
        open()
        val mine = openings
        val answer = ask(LONGEST_START) { it.ask(instructions, text) }
        // Not if the voice box was opened in the meantime.
        if (borrowed && openings == mine) rest()
        answer
    }

    private val online = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The answer from the provider in use. A failure is kept in [problem] for the screen. */
    private suspend fun askOnline(instructions: String, text: String): String? {
        val current = provider ?: return null
        val model = onlineModel(current) ?: return null
        // Not cancelled half way: the request is out already, and its answer is simply not used.
        val answer = online.async { runCatching { client(current).ask(model, instructions, text) } }
        val result = withTimeoutOrNull(LONGEST_ONLINE) { answer.await() }
        withContext(Dispatchers.Main) {
            problem = when {
                result == null -> "${current.label} took too long."
                else -> result.exceptionOrNull()?.let { (it as? OnlineException)?.message ?: "${current.label} could not answer." }
            }
        }
        return result?.getOrNull()
    }

    /** The provider that hears, and its key. */
    suspend fun listenerKey(): Pair<Provider, String> {
        val current = (hearing as? Hearing.Online)?.provider ?: throw SpeechException("Choose who hears you in Settings.")
        val key = withContext(Dispatchers.IO) { secretOf(current).read() }
        return current to (key ?: throw SpeechException("Enter your ${current.label} key again in Settings."))
    }

    /** The words in a recording, from the provider the user chose to be heard by. */
    suspend fun hearOnline(wav: ByteArray, language: SpokenLanguage): String {
        val (current, key) = listenerKey()
        if (current == Provider.SARVAM) return SarvamClient().hear(wav, language, key)
        return try {
            online.async { OnlineClient(current, key).transcribe(wav, language) }.await()
        } catch (e: OnlineException) {
            throw SpeechException(e.message.orEmpty())
        }
    }

    private fun getReady() {
        val current = loading ?: return
        scope.launch { runCatching { current.await()?.prepare() } }
    }

    private suspend fun <T : Any> ask(longest: Long, question: (EventModel) -> T): T? {
        val current = loading ?: return null
        return withTimeoutOrNull(longest) {
            val model = current.await() ?: return@withTimeoutOrNull null
            scope.async { runCatching { question(model) }.getOrNull() }.await()
        }
    }

    /** The voice box is closed. The model stays for a while, so that the next opening does not wait. */
    fun rest() {
        inUse = false
        if (loading == null || resting != null) return
        resting = main.launch {
            delay(KEPT_FOR)
            close()
        }
    }

    /** The phone needs memory. */
    fun giveBackMemory() {
        if (resting != null) close()
    }

    fun close() {
        resting?.cancel()
        resting = null
        state = SmartState.OFF
        val current = loading ?: return
        loading = null
        scope.launch { current.await()?.close() }
    }

    /** One for the whole app, so that two screens never look after the same download. Main thread only. */
    val downloads = ModelDownloads(store, main) { fetched ->
        // The user asked for it, so it is used at once, unless a provider was chosen meanwhile.
        if (provider == null) chooseUnderstanding(Understanding.OnPhone(fetched)) else version++
    }

    /** Main thread only. */
    fun delete(old: PhoneModel) {
        if (old.id != model.id) {
            store.delete(old)
            version++
            return
        }
        close()
        // After the model is closed, which happens on the same thread.
        scope.launch {
            store.delete(old)
            File(context.cacheDir, "model").deleteRecursively()
            main.launch { version++ }
        }
    }

    private companion object {
        const val KEPT_FOR = 5 * 60_000L
        const val LONGEST_WAIT = 15_000L
        const val LONGEST_ONLINE = 25_000L

        /** Nothing else can hear the recording, so it waits even for the first start. */
        const val LONGEST_START = 150_000L
        const val ON = "on"
        const val STARTING = "starts"
        const val STOPPED = "stopped"
        const val MODEL = "model"
        const val HEARING = "hearing"

        /** Where "online voice" was kept, in the settings of the voice box. */
        const val OLD_ONLINE = "online"
        const val PROVIDER = "provider"
        const val ONLINE_MODEL = "onlineModel."
    }
}
