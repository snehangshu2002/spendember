package com.spendember.app.voice

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.spendember.app.core.crypto.SecretFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Who hears the user and who understands the sentence, chosen apart. Without a choice Android hears on the phone
 * and the fixed rules understand. Nothing goes to a provider unless the user entered a key and chose it.
 * Every failure means "no answer", and then the fixed rules read the sentence alone.
 */
class SmartReader(private val context: Context) {
    private val prefs = context.getSharedPreferences("smart", Context.MODE_PRIVATE)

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

    /** Who gets the sentences, or null when they stay on the phone. */
    private val provider: Provider? get() = Provider.entries.firstOrNull { it.name == prefs.getString(PROVIDER, null) }
    fun onlineModel(of: Provider): String? = prefs.getString("$ONLINE_MODEL${of.name}", null)
    private fun secretOf(of: Provider) = SecretFile(
        context,
        // Older than the other providers, so its key has another name.
        if (of == Provider.SARVAM) "sarvam" else "provider_${of.name.lowercase()}",
    )
    fun hasKey(of: Provider): Boolean { version; return secretOf(of).exists }

    /** Call off the main thread. */
    fun saveKey(of: Provider, key: String) = secretOf(of).write(key)

    /** A key changed, which nothing else says. Main thread only. */
    fun changed() { version++ }

    /** Call off the main thread. */
    fun client(of: Provider) = OnlineClient(of, secretOf(of).read().orEmpty())

    private fun change(edit: SharedPreferences.Editor.() -> Unit) {
        prefs.edit(action = edit)
        problem = null
        version++
    }

    /** Who hears. Compose state. */
    val hearing: Hearing get() { version; return hearingFrom(prefs.getString(HEARING, null)) }

    fun chooseHearing(next: Hearing) = change { putString(HEARING, next.saved) }

    /** Who understands. Compose state. */
    val understanding: Understanding
        get() {
            version
            val at = provider ?: return Understanding.Rules
            return onlineModel(at)?.let { Understanding.Online(at, it) } ?: Understanding.Rules
        }

    /** Leaves who hears as it is. A provider must have a key, and its model must have answered once. */
    fun chooseUnderstanding(next: Understanding) = change {
        when (next) {
            Understanding.Rules -> remove(PROVIDER)
            is Understanding.Online -> putString(PROVIDER, next.provider.name).putString("$ONLINE_MODEL${next.provider.name}", next.model)
        }
    }

    /** That provider neither hears nor understands any more, and its key is gone. */
    suspend fun forgetKey(of: Provider) {
        change {
            if (provider == of) remove(PROVIDER)
            if (hearing == Hearing.Online(of)) putString(HEARING, Hearing.Android.saved)
            remove("$ONLINE_MODEL${of.name}")
        }
        // Closing the screen right after the tap must not keep the key.
        withContext(NonCancellable + Dispatchers.IO) { secretOf(of).delete() }
        version++
    }

    /** What the provider said the last time it could not answer. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** True when there is more than the rules to understand a sentence. */
    val isOn: Boolean get() = understanding is Understanding.Online

    private val online = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** What the provider makes of the money events in the sentence, or null. */
    suspend fun read(sentence: String): String? = ask(EVENT_INSTRUCTIONS, noteOf(sentence))

    /** The answer of the provider that understands, or null. A failure is kept in [problem] for the screen. */
    suspend fun ask(instructions: String, text: String): String? {
        val (current, model) = understanding as? Understanding.Online ?: return null
        // Not cancelled half way: the request is out already, and its answer is simply not used.
        val answer = online.async { runCatching { client(current).ask(model, instructions, text) } }
        val result = withTimeoutOrNull(LONGEST_WAIT) { answer.await() }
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

    private companion object {
        const val LONGEST_WAIT = 25_000L
        const val HEARING = "hearing"

        /** Where "online voice" was kept, in the settings of the voice box. */
        const val OLD_ONLINE = "online"
        const val PROVIDER = "provider"
        const val ONLINE_MODEL = "onlineModel."
    }
}
