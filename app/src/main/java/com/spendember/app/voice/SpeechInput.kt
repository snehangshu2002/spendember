package com.spendember.app.voice

enum class SpokenLanguage(val tag: String, val label: String) {
    BENGALI("bn-IN", "বাংলা"),
    ENGLISH("en-IN", "English"),
}

sealed interface SpeechState {
    data object Idle : SpeechState
    data object Listening : SpeechState
    data object Working : SpeechState

    /** [canDownload] when the phone could fetch this language itself. */
    data class Failed(val message: String, val canDownload: Boolean = false) : SpeechState
}

/** Something that turns speech into words. The properties are Compose state. Main thread only. */
interface SpeechInput {
    val state: SpeechState

    /** What was heard so far. Shown only, never stored or logged. */
    val partial: String

    /** How loud the voice is, from 0 to 1. */
    val level: Float

    val isBusy: Boolean get() = state == SpeechState.Listening || state == SpeechState.Working

    fun isAvailable(): Boolean
    fun listen(language: SpokenLanguage, onHeard: (String) -> Unit)

    /** Ends the sentence now and keeps what was said. */
    fun finish()

    /** Stops and forgets everything. */
    fun release()
}

internal const val NOT_HEARD = "Nothing was understood. Try again, or type the sentence."
