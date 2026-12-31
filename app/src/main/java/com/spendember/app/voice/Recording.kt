package com.spendember.app.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

// The parts of recording that need no Android, so they can be unit tested. Sound is 16-bit mono.

internal const val SAMPLE_RATE = 16_000

/** Adds the header that makes raw sound a WAV file. */
internal fun wavOf(sound: ByteArray): ByteArray =
    ByteBuffer.allocate(44 + sound.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + sound.size).put("WAVE".toByteArray())
        put("fmt ".toByteArray()).putInt(16)
        putShort(1).putShort(1) // plain samples, one channel
        putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2)
        putShort(2).putShort(16) // bytes and bits per sample
        put("data".toByteArray()).putInt(sound.size).put(sound)
    }.array()

/** The average loudness of some samples, from 0 to 32767. */
internal fun loudness(samples: ShortArray, count: Int): Int {
    if (count <= 0) return 0
    var sum = 0.0
    for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
    return sqrt(sum / count).toInt()
}

/** Notices when someone has finished speaking, against whatever noise the room has. */
internal class EndOfSpeech {
    private var quietest = Int.MAX_VALUE
    private var elapsed = 0
    private var silence = 0

    /** Whether any speech was noticed. */
    var heard = false
        private set

    /** Takes the loudness of the next [millis]. True when recording should stop. */
    fun add(loudness: Int, millis: Int): Boolean {
        elapsed += millis
        quietest = minOf(quietest, loudness)
        val speaking = loudness > maxOf(MIN_SPEECH, quietest * 3)
        if (speaking) heard = true
        silence = if (speaking) 0 else silence + millis
        return elapsed >= LONGEST || if (heard) silence >= PAUSE else elapsed >= GIVE_UP
    }

    companion object {
        const val MIN_SPEECH = 350
        const val PAUSE = 1_800
        const val GIVE_UP = 8_000

        /** Sarvam accepts 30 seconds. */
        const val LONGEST = 28_000
    }
}

/** The sound in a file from [wavOf], from -1 to 1. */
internal fun samplesOf(wav: ByteArray): FloatArray {
    val sound = ByteBuffer.wrap(wav, 44, wav.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    return FloatArray(sound.remaining()) { sound.get(it) / 32_768f }
}

/** The names a model for [language] can write. Names in other letters would only pull it away from what was said. */
internal fun hintsFor(names: List<String>, language: SpokenLanguage): List<String> =
    names.map { it.trim().replace('\n', ' ') }.distinct().filter { name ->
        val letters = name.filter { it.isLetter() }
        letters.isNotEmpty() && letters.all { (it in '\u0980'..'\u09ff') == (language == SpokenLanguage.BENGALI) }
    }
