package com.moneytrail.app.checks

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

val LANGUAGES = listOf("bn-IN", "bn-BD", "hi-IN", "en-IN")

private val SENTENCES = listOf(
    "Rahul ke 3000 taka dilam",
    "Cash e cha 20 taka",
    "Biriyani 900, Amit er kache 300 pabo",
    "Amit er kach theke 500 taka pelam",
    "Aaj bazar e 450 taka khoroch holo",
)

fun onDeviceAvailable(context: Context): Boolean =
    runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

private fun recognizerIntent(tag: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

private fun errorName(error: Int): String = when (error) {
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network timeout"
    SpeechRecognizer.ERROR_NETWORK -> "network needed"
    SpeechRecognizer.ERROR_AUDIO -> "audio recording error"
    SpeechRecognizer.ERROR_SERVER -> "recogniser server error"
    SpeechRecognizer.ERROR_CLIENT -> "client error"
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no speech heard"
    SpeechRecognizer.ERROR_NO_MATCH -> "speech not understood"
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "recogniser busy"
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "microphone permission missing"
    SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "too many requests"
    SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "recogniser disconnected"
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "language not supported"
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "language not downloaded"
    SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT -> "cannot check support"
    SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS -> "cannot follow the download"
    else -> "error $error"
}

@RequiresApi(33)
private fun describeSupport(support: RecognitionSupport, tag: String): String {
    fun List<String>.has() = any { it.replace('_', '-').equals(tag, ignoreCase = true) }
    return when {
        support.installedOnDeviceLanguages.has() -> "installed"
        support.pendingOnDeviceLanguages.has() -> "download pending"
        support.supportedOnDeviceLanguages.has() -> "downloadable"
        else -> "not supported"
    }
}

/** Owns the one recogniser. Only the on-device recogniser is ever created. */
private class SpeechController(private val context: Context, private val store: CheckStore) {
    var status by mutableStateOf("")
        private set

    /** Shown on screen only. Never stored or logged. */
    var transcript by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set

    private var recognizer: SpeechRecognizer? = null

    fun release() {
        val old = recognizer
        recognizer = null
        busy = false
        if (old != null) runCatching { old.destroy() }
    }

    fun stop() {
        release()
        status = "Stopped."
    }

    private fun newRecognizer(): SpeechRecognizer? {
        release()
        transcript = ""
        if (!onDeviceAvailable(context)) {
            status = "On-device recognition is not available."
            return null
        }
        return try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { recognizer = it }
        } catch (e: Exception) {
            status = "Could not start the on-device recogniser: ${e.javaClass.simpleName}"
            null
        }
    }

    fun listen(tag: String) {
        val current = newRecognizer() ?: return
        val airplane = if (isAirplaneModeOn(context)) "on" else "off"
        val started = SystemClock.elapsedRealtime()
        var speechEnded = 0L

        fun finish(outcome: String) {
            if (recognizer !== current) return
            val now = SystemClock.elapsedRealtime()
            val afterSpeech = if (speechEnded > 0) ", ${now - speechEnded} ms after speech" else ""
            val result = "$outcome, ${now - started} ms total$afterSpeech, airplane mode $airplane"
            store.putText("speech.$tag", result)
            status = "$tag: $result"
            release()
        }

        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (recognizer === current) status = "Speak now."
            }

            override fun onBeginningOfSpeech() {
                if (recognizer === current) status = "Listening..."
            }

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                speechEnded = SystemClock.elapsedRealtime()
                if (recognizer === current) status = "Working..."
            }

            override fun onError(error: Int) {
                finish("failed: ${errorName(error)}")
            }

            override fun onResults(results: Bundle?) {
                if (recognizer !== current) return
                val text = firstResult(results)
                transcript = text
                finish(if (text.isEmpty()) "failed: empty result" else "got text")
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = firstResult(partialResults)
                if (recognizer === current && text.isNotEmpty()) transcript = text
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }

        try {
            busy = true
            status = "Starting..."
            current.setRecognitionListener(listener)
            current.startListening(recognizerIntent(tag))
        } catch (e: Exception) {
            finish("failed: ${e.javaClass.simpleName}")
        }
    }

    @RequiresApi(33)
    fun checkSupport() {
        val current = newRecognizer() ?: return
        busy = true
        status = "Checking languages..."
        checkNext(current, 0, emptyList())
    }

    @RequiresApi(33)
    private fun checkNext(current: SpeechRecognizer, index: Int, lines: List<String>) {
        if (recognizer !== current) return
        if (index == LANGUAGES.size) {
            store.putText("speech.support", lines.joinToString("\n"))
            status = "Language check finished."
            release()
            return
        }
        val tag = LANGUAGES[index]
        var answered = false

        fun next(answer: String) {
            if (answered) return
            answered = true
            context.mainExecutor.execute { checkNext(current, index + 1, lines + "$tag: $answer") }
        }

        try {
            current.checkRecognitionSupport(
                recognizerIntent(tag),
                context.mainExecutor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        next(describeSupport(recognitionSupport, tag))
                    }

                    override fun onError(error: Int) {
                        next("check failed (${errorName(error)})")
                    }
                },
            )
        } catch (e: Exception) {
            next("check failed (${e.javaClass.simpleName})")
        }
    }

    /** Called only from the user's tap. The system recogniser does the download. */
    @RequiresApi(33)
    fun download(tag: String) {
        val current = newRecognizer() ?: return
        try {
            status = "Asked to download $tag. Check the languages again later."
            if (Build.VERSION.SDK_INT >= 34) {
                downloadWithProgress(current, tag)
            } else {
                current.triggerModelDownload(recognizerIntent(tag))
            }
        } catch (e: Exception) {
            status = "Download failed: ${e.javaClass.simpleName}"
            release()
        }
    }

    @RequiresApi(34)
    private fun downloadWithProgress(current: SpeechRecognizer, tag: String) {
        current.triggerModelDownload(
            recognizerIntent(tag),
            context.mainExecutor,
            object : ModelDownloadListener {
                override fun onProgress(completedPercent: Int) {
                    if (recognizer === current) status = "Downloading $tag: $completedPercent%"
                }

                override fun onSuccess() {
                    if (recognizer === current) status = "$tag downloaded. Check the languages again."
                }

                override fun onScheduled() {
                    if (recognizer === current) status = "$tag download is scheduled. Check again later."
                }

                override fun onError(error: Int) {
                    if (recognizer === current) status = "Download of $tag failed: ${errorName(error)}"
                }
            },
        )
    }

    private fun firstResult(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
}

private fun isAirplaneModeOn(context: Context): Boolean =
    Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0

@Composable
fun SpeechCheck(store: CheckStore) {
    val context = LocalContext.current
    val controller = remember { SpeechController(context, store) }
    DisposableEffect(controller) { onDispose { controller.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { controller.release() }

    var language by rememberSaveable { mutableStateOf(LANGUAGES.first()) }
    val canRecord = store.isGranted(Manifest.permission.RECORD_AUDIO)
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        asked = true
        CheckStore.refresh()
    }

    CheckCard(
        store = store,
        id = "speech",
        title = "2. Offline speech",
        instructions = "1. Allow the microphone.\n" +
            "2. Check the languages.\n" +
            "3. Turn on airplane mode, with Wi-Fi off too.\n" +
            "4. Choose a language, tap Speak and read a test sentence.\n" +
            "5. Compare the words on screen with what you said.",
    ) {
        Text("On-device recognition: ${if (onDeviceAvailable(context)) "available" else "not available"}")
        Text("Airplane mode: ${if (isAirplaneModeOn(context)) "on" else "off (turn it on for the offline test)"}")
        ActionButton("Airplane mode settings") {
            runCatching { context.startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }
        }
        if (!canRecord) {
            ActionButton("Allow microphone") { launcher.launch(Manifest.permission.RECORD_AUDIO) }
            if (asked) {
                Text("Microphone is needed. Allow it under App info > Permissions.")
                ActionButton("Open App info") { openAppInfo(context) }
            }
        }

        val support = store.text("speech.support")
        if (Build.VERSION.SDK_INT >= 33) {
            ActionButton("Check languages", enabled = !controller.busy) { controller.checkSupport() }
            if (support.isNotEmpty()) Text(support)
        } else {
            Text("The language check needs Android 13 or newer.")
        }

        LANGUAGES.forEach { tag ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = tag == language, role = Role.RadioButton) { language = tag },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = tag == language, onClick = null)
                Text(tag)
            }
        }
        if (Build.VERSION.SDK_INT >= 33 && support.lines().contains("$language: downloadable")) {
            ActionButton("Download $language") { controller.download(language) }
        }

        Text("Test sentences", style = MaterialTheme.typography.titleMedium)
        SENTENCES.forEachIndexed { index, sentence -> Text("${index + 1}. $sentence") }

        ActionButton("Speak", enabled = canRecord && !controller.busy) { controller.listen(language) }
        if (controller.busy) ActionButton("Stop") { controller.stop() }
        if (controller.status.isNotEmpty()) Text(controller.status)
        if (controller.transcript.isNotEmpty()) {
            Text("Heard: ${controller.transcript}", style = MaterialTheme.typography.titleMedium)
        }
    }
}
