package com.spendember.app.voice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NO_KEY = "Enter your Sarvam key again in voice settings."

/**
 * Sends each recording to Sarvam. Used only after the user turned online voice on.
 * [readKey] is called off the main thread, and is null when there is no usable key.
 */
fun onlineSpeech(scope: CoroutineScope, client: SarvamClient = SarvamClient(), readKey: () -> String?): SpeechInput {
    suspend fun key() = withContext(Dispatchers.IO) { readKey() } ?: throw SpeechException(NO_KEY)
    return RecordedSpeech(scope, before = { key() }) { wav, language -> send(client, wav, language, key()) }
}

/** Closing the box also breaks off a recording that is on its way. */
private suspend fun send(client: SarvamClient, wav: ByteArray, language: SpokenLanguage, key: String): String = coroutineScope {
    val watcher = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            client.cancel()
        }
    }
    val text = withContext(Dispatchers.IO) { client.transcribe(wav, language, key) }
    watcher.cancel()
    text
}
