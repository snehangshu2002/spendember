package com.spendember.app.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Why speech could not become words, said for the user. */
class SpeechException(message: String) : Exception(message)

/**
 * Records one sentence and gives it to [toWords]. The recording stays in memory and is dropped as
 * soon as the words are back.
 */
class RecordedSpeech(
    private val scope: CoroutineScope,
    /** Throws a [SpeechException] when there is no point in recording. */
    private val before: suspend () -> Unit = {},
    /** Takes a WAV file. Throws a [SpeechException] when it fails. */
    private val toWords: suspend (wav: ByteArray, language: SpokenLanguage) -> String,
) : SpeechInput {
    override var state by mutableStateOf<SpeechState>(SpeechState.Idle)
        private set
    /** The words come all at once, when the recording is over. */
    override val partial = ""
    override var level by mutableFloatStateOf(0f)
        private set

    private var job: Job? = null

    @Volatile
    private var finishing = false

    override fun isAvailable(): Boolean = true

    override fun listen(language: SpokenLanguage, onHeard: (String) -> Unit) {
        release()
        finishing = false
        state = SpeechState.Listening
        job = scope.launch {
            try {
                before()
                val sound = withContext(Dispatchers.IO) {
                    try {
                        record()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        throw SpeechException(NO_MICROPHONE)
                    }
                }
                level = 0f
                if (sound == null) {
                    state = SpeechState.Failed(NOT_HEARD)
                    return@launch
                }
                state = SpeechState.Working
                val text = toWords(wavOf(sound), language)
                state = if (text.isEmpty()) SpeechState.Failed(NOT_HEARD) else SpeechState.Idle
                if (text.isNotEmpty()) onHeard(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpeechException) {
                state = SpeechState.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                state = SpeechState.Failed("That did not work. Try again, or type the sentence.")
            }
        }
    }

    override fun finish() {
        finishing = true
    }

    override fun release() {
        job?.cancel()
        job = null
        level = 0f
        state = SpeechState.Idle
    }

    /** Null when nobody spoke, so that silence is never sent. The caller checked the permission. */
    @SuppressLint("MissingPermission")
    private suspend fun record(): ByteArray? {
        val smallest = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(smallest, SAMPLE_RATE * 2),
        )
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "No microphone" }
            recorder.startRecording()
            val sound = ByteArrayOutputStream()
            val end = EndOfSpeech()
            val samples = ShortArray(SAMPLE_RATE * STEP / 1000)
            while (true) {
                coroutineContext.ensureActive()
                val count = recorder.read(samples, 0, samples.size)
                check(count > 0) { "The microphone stopped" }
                val bytes = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
                bytes.asShortBuffer().put(samples, 0, count)
                sound.write(bytes.array())

                val loud = loudness(samples, count)
                level = (loud / 6_000f).coerceIn(0f, 1f)
                val over = end.add(loud, count * 1000 / SAMPLE_RATE)
                // A tap means there was something to hear, even if it was quiet.
                if (finishing) return sound.toByteArray()
                if (over) return if (end.heard) sound.toByteArray() else null
            }
        } finally {
            recorder.release()
        }
    }

    private companion object {
        const val STEP = 100
        const val NO_MICROPHONE = "Could not use the microphone. Try again, or type the sentence."
    }
}
