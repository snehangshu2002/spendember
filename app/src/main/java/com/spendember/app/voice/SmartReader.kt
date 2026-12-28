package com.spendember.app.voice

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Smart reading: keeps the language model file and loads the model only while the voice box is open.
 * Every failure means "no answer", and then the fixed rules read the sentence alone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SmartReader(private val context: Context) {
    private val prefs = context.getSharedPreferences("smart", Context.MODE_PRIVATE)
    private val folder get() = context.getExternalFilesDir("model")
    private val file get() = File(folder, "gemma-4-E2B-it.litertlm")

    // The model may be used by one thread at a time, and closing it must wait for the last answer.
    private val one = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + one)
    private var loading: Deferred<EventModel?>? = null

    /** False while the model is starting. The first start on a phone takes much longer than later ones. */
    var isReady by mutableStateOf(false)
        private set

    /** The model needs about 3 GB, so it is not offered on small devices. */
    val fits: Boolean by lazy {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        memory.totalMem >= ENOUGH_MEMORY
    }
    val hasModel: Boolean get() = file.length() == MODEL_BYTES
    val isOn: Boolean get() = fits && hasModel && prefs.getBoolean(ON, true)

    /** True when the app was stopped while the model was starting, so it was switched off. */
    val stoppedWhileStarting: Boolean get() = prefs.getBoolean(STOPPED, false)

    fun turn(on: Boolean) = prefs.edit {
        putBoolean(ON, on)
        remove(STOPPED)
        remove(STARTING)
    }

    /** Main thread only, like [close]. */
    fun open() {
        if (loading != null || !isOn) return
        // Once can be the user closing the app. Twice in a row looks like a crash.
        if (prefs.getInt(STARTING, 0) >= 2) {
            prefs.edit { putBoolean(ON, false).putBoolean(STOPPED, true).remove(STARTING) }
            return
        }
        isReady = false
        loading = scope.async {
            // Written at once: a crash in the model takes the whole app with it.
            prefs.edit(commit = true) { putInt(STARTING, prefs.getInt(STARTING, 0) + 1) }
            val cache = File(context.cacheDir, "model").apply { mkdirs() }
            val model = try {
                EventModel(file, cache, graphics = true)
            } catch (e: Exception) {
                null
            }
            prefs.edit(commit = true) { remove(STARTING) }
            isReady = true
            model
        }
    }

    /** What the model makes of the sentence, or null. */
    suspend fun read(sentence: String): String? = ask(LONGEST_WAIT) { it.read(sentence) }

    /** The words in a recording, heard twice, or null. */
    suspend fun hear(wav: ByteArray, language: SpokenLanguage): Pair<String, String>? =
        ask(LONGEST_START) { it.hear(wav, language) }

    private suspend fun <T : Any> ask(longest: Long, question: (EventModel) -> T): T? {
        val current = loading ?: return null
        return withTimeoutOrNull(longest) {
            val model = current.await() ?: return@withTimeoutOrNull null
            scope.async { runCatching { question(model) }.getOrNull() }.await()
                .also { scope.launch { runCatching { model.prepare() } } }
        }
    }

    fun close() {
        val current = loading ?: return
        loading = null
        scope.launch { current.await()?.close() }
    }

    /** Copies the model file the user chose. Any other file is refused. Null when it worked. */
    suspend fun import(from: Uri, onProgress: (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        val part = File(folder ?: return@withContext "This phone's storage is not ready.", "copy.part")
        try {
            if (folder!!.usableSpace < MODEL_BYTES + SPARE_BYTES) return@withContext "Free 3 GB of storage first."
            val hash = MessageDigest.getInstance("SHA-256")
            var done = 0L
            (context.contentResolver.openInputStream(from) ?: throw IOException()).use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 20)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        done += count
                        if (done > MODEL_BYTES) break
                        hash.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        onProgress(done.toFloat() / MODEL_BYTES)
                    }
                }
            }
            if (hash.digest().joinToString("") { "%02x".format(it) } != MODEL_HASH) return@withContext WRONG_FILE
            if (!part.renameTo(file)) throw IOException()
            turn(on = true)
            null
        } catch (e: IOException) {
            "Could not copy the file. Try again."
        } catch (e: SecurityException) {
            "Could not open the file. Choose it again."
        } finally {
            part.delete()
        }
    }

    fun delete() {
        close()
        scope.launch {
            file.delete()
            File(context.cacheDir, "model").deleteRecursively()
        }
    }

    companion object {
        const val MODEL_NAME = "gemma-4-E2B-it.litertlm"
        private const val MODEL_BYTES = 2_481_831_936L
        private const val MODEL_HASH = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415"
        private const val SPARE_BYTES = 500_000_000L
        private const val ENOUGH_MEMORY = 7_000_000_000L
        private const val LONGEST_WAIT = 15_000L

        /** Nothing else can hear the recording, so it waits even for the first start. */
        private const val LONGEST_START = 150_000L
        private const val WRONG_FILE = "That is not the right file. Choose $MODEL_NAME."
        private const val ON = "on"
        private const val STARTING = "starts"
        private const val STOPPED = "stopped"
    }
}
