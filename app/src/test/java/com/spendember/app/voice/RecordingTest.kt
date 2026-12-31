package com.spendember.app.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingTest {
    @Test
    fun soundComesBackOutOfTheFile() {
        // 0, 16384 and -32768 as 16-bit samples
        val sound = byteArrayOf(0, 0, 0, 0x40, 0, 0x80.toByte())
        assertArrayEquals(floatArrayOf(0f, 0.5f, -1f), samplesOf(wavOf(sound)), 0f)
    }

    @Test
    fun onlyNamesInTheLettersOfTheLanguageAreHints() {
        val names = listOf("Rahul", "রিয়া", "SBI Savings", " Rahul ", "", "123", "Amit দা")
        assertEquals(listOf("Rahul", "SBI Savings"), hintsFor(names, SpokenLanguage.ENGLISH))
        assertEquals(listOf("রিয়া"), hintsFor(names, SpokenLanguage.BENGALI))
    }
}
