package com.spendember.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneModelsTest {
    private fun phone(memory: Double, free: Double = 60.0, is64Bit: Boolean = true) =
        PhoneFacts("Phone", "Chip", (memory * 1e9).toLong(), (free * 1e9).toLong(), is64Bit)

    private fun suggested(memory: Double, free: Double = 60.0) = suggestedModel(phone(memory, free))?.id

    @Test
    fun theListGoesFromSmallToLargeAndIsComplete() {
        assertEquals(PHONE_MODELS.sortedBy { it.bytes }, PHONE_MODELS)
        assertEquals(PHONE_MODELS.size, PHONE_MODELS.map { it.id }.toSet().size)
        assertTrue(PHONE_MODELS.any { it.id == TESTED_MODEL })
        PHONE_MODELS.forEach {
            assertTrue(it.id, Regex("[0-9a-f]{64}").matches(it.sha256) && Regex("[0-9a-f]{40}").matches(it.version))
        }
    }

    /** What phones sold with 3, 4, 6, 8 and 12 GB report. */
    @Test
    fun eachPhoneGetsWhatItCanRun() {
        assertNull(suggested(2.8))
        assertEquals("qwen-0.8b", suggested(3.8))
        assertEquals("qwen-2b", suggested(5.7))
        assertEquals(TESTED_MODEL, suggested(7.5))
        assertEquals(TESTED_MODEL, suggested(11.5))
        assertEquals(Fit.NO_MEMORY, fitOf(PHONE_MODELS.last(), phone(7.5)))
        assertEquals(Fit.GOOD, fitOf(PHONE_MODELS.last(), phone(11.5)))
    }

    @Test
    fun littleStorageMeansASmallerModelOrNone() {
        assertEquals("qwen-0.8b", suggested(11.5, free = 2.0))
        assertNull(suggested(11.5, free = 1.0))
        assertEquals(Fit.NO_SPACE, fitOf(PHONE_MODELS.first(), phone(11.5, free = 1.0)))
        assertNull(suggestedModel(phone(11.5, is64Bit = false)))
    }

    @Test
    fun onlyModelsThatChatAreOffered() {
        listOf("gpt-6-luna", "openai/gpt-oss-20b", "claude-haiku-5-5", "models/gemini-helium").forEach { assertTrue(it, canChat(it)) }
        listOf("gpt-transcribe", "whisper-large-v3", "text-embedding-3-small", "gpt-image-1").forEach { assertFalse(it, canChat(it)) }
    }
}
