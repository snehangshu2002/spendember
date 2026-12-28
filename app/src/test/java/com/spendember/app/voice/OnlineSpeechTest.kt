package com.spendember.app.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineSpeechTest {
    /** Feeds steps of 100 ms and returns after how many of them recording stopped. */
    private fun EndOfSpeech.stepsUntilStop(vararg parts: Pair<Int, Int>): Int? {
        var steps = 0
        for ((loudness, count) in parts) {
            repeat(count) {
                steps++
                if (add(loudness, 100)) return steps
            }
        }
        return null
    }

    @Test
    fun stopsAfterAPauseButNotBetweenWords() {
        val end = EndOfSpeech()
        // Quiet room, words, a one second gap, more words, then silence.
        assertEquals(5 + 10 + 10 + 10 + 18, end.stepsUntilStop(80 to 5, 3000 to 10, 80 to 10, 3000 to 10, 80 to 50))
        assertTrue(end.heard)
    }

    @Test
    fun aShortPauseIsNoticedAndEndsWhenSpeechGoesOn() {
        val end = EndOfSpeech()
        end.stepsUntilStop(80 to 5)
        assertEquals("Silence before any speech is no pause", 0, end.quietFor)
        end.stepsUntilStop(3000 to 10, 80 to 5)
        assertEquals(EndOfSpeech.SHORT_PAUSE, end.quietFor)
        end.stepsUntilStop(3000 to 1)
        assertEquals(0, end.quietFor)
    }

    @Test
    fun silenceIsGivenUpAndNotHeard() {
        val end = EndOfSpeech()
        assertEquals(80, end.stepsUntilStop(80 to 200))
        assertFalse(end.heard)
    }

    @Test
    fun aNoisyRoomIsNotSpeech() {
        val end = EndOfSpeech()
        end.stepsUntilStop(900 to 60, 1500 to 10)
        assertFalse(end.heard)
        end.add(4000, 100)
        assertTrue(end.heard)
    }

    @Test
    fun neverLongerThanTheServiceAccepts() {
        assertTrue(EndOfSpeech().stepsUntilStop(80 to 1, 3000 to 1000)!! * 100 < 30_000)
    }

    @Test
    fun wavHeaderDescribesTheSound() {
        val sound = byteArrayOf(1, 2, 3, 4)
        val wav = wavOf(sound)
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)

        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals(wav.size - 8, header.getInt(4))
        assertEquals("WAVEfmt ", String(wav, 8, 8))
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(16_000, header.getInt(24))
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(sound.size, header.getInt(40))
        assertArrayEquals(sound, wav.copyOfRange(44, wav.size))
    }

    @Test
    fun everyFailureSaysWhatToDo() {
        assertEquals(SarvamClient.WRONG_KEY, SarvamClient.problem(403, "invalid_api_key_error"))
        assertTrue(SarvamClient.problem(402, null).contains("credit"))
        // The same status means "slow down" or "no credit", and only the code tells which.
        assertTrue(SarvamClient.problem(429, "insufficient_quota_error").contains("credit"))
        assertTrue(SarvamClient.problem(429, "rate_limit_exceeded_error").contains("Wait"))
        assertTrue(SarvamClient.problem(503, null).contains("later"))
    }
}
