package com.spendember.app.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Turns speech into text on the phone. Only the on-device recogniser is ever created: if it is
 * missing, the user types or chooses someone else in Settings. Nothing is sent anywhere without that choice.
 */
class OnDeviceSpeech(private val context: Context) : SpeechInput {
    override var state by mutableStateOf<SpeechState>(SpeechState.Idle)
        private set

    override var partial by mutableStateOf("")
        private set

    override var level by mutableFloatStateOf(0f)
        private set

    private var recognizer: SpeechRecognizer? = null

    override fun isAvailable(): Boolean =
        runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    override fun listen(language: SpokenLanguage, onHeard: (String) -> Unit) {
        release()
        partial = ""
        if (!isAvailable()) {
            state = SpeechState.Failed("This phone cannot turn speech into text offline. Type it below, or speak with your keyboard's microphone.")
            return
        }
        try {
            val current = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer = current
            current.setRecognitionListener(Listener(current, onHeard))
            state = SpeechState.Listening
            current.startListening(request(language))
        } catch (e: Exception) {
            release()
            state = SpeechState.Failed("Could not start listening. Type the sentence instead.")
        }
    }

    override fun finish() {
        if (state != SpeechState.Listening) return
        state = SpeechState.Working
        runCatching { recognizer?.stopListening() }
    }

    override fun release() {
        val old = recognizer
        recognizer = null
        level = 0f
        state = SpeechState.Idle
        if (old != null) runCatching { old.destroy() }
    }

    /** The phone's speech service downloads the language, not this app. */
    fun download(language: SpokenLanguage) {
        if (Build.VERSION.SDK_INT < 33) return
        release()
        state = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { recognizer = it }
                .triggerModelDownload(request(language))
            SpeechState.Failed("Your phone is getting ${language.label}. Try again when it has finished.")
        } catch (e: Exception) {
            SpeechState.Failed("Your phone could not get ${language.label}. Type the sentence instead.")
        }
    }

    private fun request(language: SpokenLanguage) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

    /** Ignores everything that arrives after its recogniser was replaced. */
    private inner class Listener(
        private val own: SpeechRecognizer,
        private val onHeard: (String) -> Unit,
    ) : RecognitionListener {
        private val isCurrent get() = recognizer === own

        override fun onResults(results: Bundle?) {
            if (!isCurrent) return
            val text = textIn(results)
            release()
            if (text.isEmpty()) state = SpeechState.Failed(NOT_HEARD) else onHeard(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = textIn(partialResults)
            if (isCurrent && text.isNotEmpty()) partial = text
        }

        override fun onError(error: Int) {
            if (!isCurrent) return
            release()
            state = failure(error)
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (isCurrent) level = (rmsdB / 10f).coerceIn(0f, 1f)
        }

        override fun onEndOfSpeech() {
            if (isCurrent) state = SpeechState.Working
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun textIn(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()

    private fun failure(error: Int): SpeechState.Failed = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechState.Failed(NOT_HEARD)
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> SpeechState.Failed(
            "This language is not on your phone yet.", canDownload = Build.VERSION.SDK_INT >= 33,
        )
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
            SpeechState.Failed("Your phone does not know this language offline. Type it below, or speak with your keyboard's microphone.")
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechState.Failed("The microphone is not allowed.")
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SpeechState.Failed("The microphone is busy. Try again.")
        else -> SpeechState.Failed("Could not listen. Try again, or type the sentence.")
    }
}
