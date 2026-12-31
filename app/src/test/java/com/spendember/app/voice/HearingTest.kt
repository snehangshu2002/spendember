package com.spendember.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HearingTest {
    private val sarvam = Hearing.Online(Provider.SARVAM)

    @Test
    fun everyChoiceIsKept() {
        val all = listOf(Hearing.Android, Hearing.Model) + Provider.entries.filter { it.hears }.map { Hearing.Online(it) }
        all.forEach { assertEquals(it, hearingFrom(it.saved)) }
        assertEquals(all.size, all.map { it.saved }.toSet().size)
    }

    @Test
    fun anythingUnknownStaysOnThePhone() {
        // The first two were choices up to version 0.3.2.
        listOf("automatic", "phone", null, "", "online.CLAUDE", "online.NOBODY").forEach { assertEquals(Hearing.Android, hearingFrom(it)) }
    }

    @Test
    fun onlineVoiceBecomesSarvam() {
        assertEquals(sarvam, hearingBefore(onlineVoice = true, sarvamKey = true, provider = null))
        // It came before the provider then as well.
        assertEquals(sarvam, hearingBefore(onlineVoice = true, sarvamKey = true, provider = Provider.OPENAI))
    }

    @Test
    fun aKeyAloneTurnsNothingOn() {
        assertEquals(Hearing.Android, hearingBefore(onlineVoice = false, sarvamKey = true, provider = null))
        assertEquals(Hearing.Android, hearingBefore(onlineVoice = true, sarvamKey = false, provider = null))
    }

    @Test
    fun aProviderThatHeardGoesOnHearing() {
        assertEquals(Hearing.Online(Provider.GROQ), hearingBefore(onlineVoice = false, sarvamKey = true, provider = Provider.GROQ))
        assertEquals(Hearing.Android, hearingBefore(onlineVoice = false, sarvamKey = false, provider = Provider.CLAUDE))
    }

    @Test
    fun sarvamIsOneOfTheProviders() {
        assertEquals(1, Provider.entries.count { "sarvam" in it.base })
        assertEquals(setOf(Provider.SARVAM, Provider.OPENAI, Provider.GROQ), Provider.entries.filter { it.hears }.toSet())
        assertTrue(Provider.SARVAM.caution.orEmpty().contains("improve its models"))
        assertFalse(Provider.CLAUDE.hears)
    }
}
