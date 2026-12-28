package com.spendember.app.voice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sends each recording to the provider the user chose to be heard by. Without its key nothing is recorded. */
fun onlineSpeech(scope: CoroutineScope, smart: SmartReader): SpeechInput =
    RecordedSpeech(scope, before = { smart.listenerKey() }) { wav, language, _ -> smart.hearOnline(wav, language) }

/** Closing the box also breaks off a recording that is on its way. */
internal suspend fun SarvamClient.hear(wav: ByteArray, language: SpokenLanguage, key: String): String = coroutineScope {
    val watcher = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            cancel()
        }
    }
    val text = withContext(Dispatchers.IO) { transcribe(wav, language, key) }
    watcher.cancel()
    text
}
