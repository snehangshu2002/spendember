package com.spendember.app.voice

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The library in native/speech. Text goes in and out as UTF-8. */
internal object NativeSpeech {
    /** False on a processor the app has no library for. */
    val works: Boolean = runCatching { System.loadLibrary("speech") }.isSuccess

    @JvmStatic external fun load(asr: ByteArray, vad: ByteArray, threads: Int): Long
    @JvmStatic external fun hear(model: Long, sound: FloatArray, language: ByteArray, hints: ByteArray): ByteArray?
    @JvmStatic external fun free(model: Long)
}

/** One file of the model. [sha256] is of the packed file, as it is downloaded. */
internal data class ModelFile(val name: String, val address: String, val bytes: Long, val sha256: String)

// One fixed version, so that a file that was changed later is refused.
private const val PLACE = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models/"

private val BENGALI_FILE = ModelFile(
    "bn.tzf", PLACE + "bn.tzf.gz", 35_834_382, "acf676cdf33b97072f83224a5af7af105f1a4d86d7e448b6a4afc5d387cba791",
)
private val ENGLISH_FILE = ModelFile(
    "en.tzf", PLACE + "en-ru-uk.tzf.gz", 33_400_935, "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53",
)

/** Finds where someone speaks. */
private val VOICE_FILE = ModelFile(
    "vad.onnx", PLACE + "silero_vad.onnx.gz", 1_936_861, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13",
)
internal val MODEL_FILES = listOf(BENGALI_FILE, ENGLISH_FILE, VOICE_FILE)

sealed interface ModelState {
    data object Missing : ModelState

    /** [done] is from 0 to 1. */
    data class Getting(val done: Float) : ModelState
    data object Ready : ModelState
    data class Failed(val message: String) : ModelState
}

/**
 * TinyASR, a small model that hears Bengali and English on the phone. Its files are downloaded when the user asks for
 * them. After that nothing goes online, and no recording leaves the phone.
 */
class SpeechModel internal constructor(
    private val folder: File,
    private val files: List<ModelFile> = MODEL_FILES,
    val works: Boolean = NativeSpeech.works,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    constructor(context: Context) : this(File(context.filesDir, "speech"))

    private val lock = Mutex()
    private var job: Job? = null

    /** Compose state. */
    var state by mutableStateOf(if (isComplete()) ModelState.Ready else ModelState.Missing)
        private set
    val isReady: Boolean get() = works && state == ModelState.Ready

    val downloadBytes: Long = files.sumOf { it.bytes }

    private fun isComplete() = files.all { File(folder, it.name).isFile }

    /** Gets what is missing. [scope] must outlive the screen. Main thread only. */
    fun download(scope: CoroutineScope, onReady: () -> Unit) {
        if (!works || job?.isActive == true) return
        state = ModelState.Getting(0f)
        job = scope.launch(Dispatchers.Main) {
            state = try {
                withContext(Dispatchers.IO) { lock.withLock { getAll() } }
                onReady()
                ModelState.Ready
            } catch (e: CancellationException) {
                state = ModelState.Missing
                throw e
            } catch (e: SpeechException) {
                ModelState.Failed(e.message.orEmpty())
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Deletes the files and gives the storage back. */
    suspend fun remove() {
        cancel()
        withContext(Dispatchers.IO) { lock.withLock { folder.deleteRecursively() } }
        withContext(Dispatchers.Main) { state = ModelState.Missing }
    }

    internal suspend fun getAll() {
        var before = 0L
        try {
            folder.mkdirs()
            for (file in files) {
                if (!File(folder, file.name).isFile) get(file, before)
                before += file.bytes
            }
        } catch (e: SSLException) {
            throw SpeechException("Could not connect safely to Hugging Face.")
        } catch (e: IOException) {
            coroutineContext.ensureActive()
            throw SpeechException(
                if (folder.usableSpace < ROOM) "There is not enough free storage." else "The download stopped. Check your internet and try again.",
            )
        }
    }

    private suspend fun get(file: ModelFile, before: Long) {
        val part = File(folder, file.name + ".part")
        val connection = open(URL(file.address))
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            // Android's own name for itself would tell the model of the phone.
            connection.setRequestProperty("User-Agent", "Spendember")
            if (connection.responseCode != 200) throw SpeechException("Hugging Face did not give the file (answer ${connection.responseCode}). Try again later.")
            val sum = MessageDigest.getInstance("SHA-256")
            val counted = Counted(DigestInputStream(connection.inputStream, sum), file.bytes)
            counted.use { packed ->
                part.outputStream().use { out ->
                    val unpacked = GZIPInputStream(packed, PIECE)
                    val piece = ByteArray(PIECE)
                    var shown = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = unpacked.read(piece)
                        if (count < 0) break
                        out.write(piece, 0, count)
                        if (packed.count - shown >= STEP) {
                            shown = packed.count
                            withContext(Dispatchers.Main) { state = ModelState.Getting((before + shown).toFloat() / downloadBytes) }
                        }
                    }
                }
                // Whatever follows the packed data belongs to the checksum too.
                while (packed.read() >= 0) Unit
            }
            if (sum.digest().joinToString("") { "%02x".format(it) } != file.sha256) {
                throw SpeechException("The file was damaged on the way, so it is not used. Try again.")
            }
            if (!part.renameTo(File(folder, file.name))) throw IOException("Could not keep the file")
        } finally {
            part.delete()
            connection.disconnect()
        }
    }

    /** Refuses more than was promised, so that nothing can fill the phone. */
    private class Counted(private val from: InputStream, private val most: Long) : InputStream() {
        var count = 0L
            private set

        override fun read(): Int = from.read().also { if (it >= 0) add(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = from.read(b, off, len).also { if (it > 0) add(it) }
        override fun close() = from.close()
        private fun add(more: Int) {
            count += more
            if (count > most) throw IOException("Too long")
        }
    }

    // ---------- Hearing ----------

    private var loaded = 0L
    private var loadedFor: SpokenLanguage? = null

    /** Reads the model into memory, about 100 MB. Doing it while the user speaks saves them the wait. */
    suspend fun load(language: SpokenLanguage) = withContext(Dispatchers.Default) { lock.withLock { ready(language) } }

    private fun ready(language: SpokenLanguage): Long {
        if (loadedFor == language && loaded != 0L) return loaded
        unload()
        fun path(file: ModelFile) = File(folder, file.name).path.encodeToByteArray()
        val asr = if (language == SpokenLanguage.BENGALI) BENGALI_FILE else ENGLISH_FILE
        loaded = NativeSpeech.load(path(asr), path(VOICE_FILE), THREADS)
        if (loaded == 0L) throw SpeechException("The speech model could not be opened. Remove it in Settings and get it again.")
        loadedFor = language
        return loaded
    }

    /** The words in a WAV file from [wavOf]. [names] may be said, which helps the model to spell them. */
    suspend fun hear(wav: ByteArray, language: SpokenLanguage, names: List<String>): String = withContext(Dispatchers.Default) {
        lock.withLock {
            val model = ready(language)
            val heard = NativeSpeech.hear(
                model, samplesOf(wav), language.tag.substringBefore('-').encodeToByteArray(),
                hintsFor(names, language).joinToString("\n").encodeToByteArray(),
            ) ?: throw SpeechException("That did not work. Try again, or type the sentence.")
            heard.decodeToString().trim()
        }
    }

    /** Gives the memory back. */
    suspend fun forget() = withContext(Dispatchers.Default) { lock.withLock { unload() } }

    private fun unload() {
        if (loaded != 0L) NativeSpeech.free(loaded)
        loaded = 0L
        loadedFor = null
    }

    private companion object {
        const val PIECE = 64 * 1024
        const val STEP = 700_000L
        const val ROOM = 100_000_000L

        /** More would also use the slow cores of a phone, and then every step waits for them. */
        const val THREADS = 2
    }
}

/** Records on the phone and hears on the phone. */
fun phoneSpeech(
    scope: CoroutineScope,
    model: SpeechModel,
    language: () -> SpokenLanguage,
    names: () -> List<String>,
): SpeechInput = RecordedSpeech(
    scope,
    before = {
        if (!model.isReady) throw SpeechException("The speech model is not on this phone. Get it in Settings.")
        // A failure shows when the recording is over.
        scope.launch { runCatching { model.load(language()) } }
    },
) { wav, spoken -> model.hear(wav, spoken, names()) }
