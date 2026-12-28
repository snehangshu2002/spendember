package com.spendember.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HearingTest {
    private val sarvam = Hearing.Online(Provider.SARVAM)

    @Test
    fun automaticStaysOnThePhone() {
        assertEquals(Hearing.PhoneModel, hearingNow(Hearing.Automatic, modelHears = true, modelOn = true))
        assertEquals("Switched off by the user", Hearing.Android, hearingNow(Hearing.Automatic, modelHears = true, modelOn = false))
        assertEquals(Hearing.Android, hearingNow(Hearing.Automatic, modelHears = false, modelOn = true))
    }

    @Test
    fun aMissingModelIsNeverReplacedByAProvider() {
        assertEquals(Hearing.PhoneModel, hearingNow(Hearing.PhoneModel, modelHears = true, modelOn = false))
        assertEquals(Hearing.Android, hearingNow(Hearing.PhoneModel, modelHears = false, modelOn = true))
    }

    @Test
    fun aProviderHearsWhateverThePhoneCanDo() {
        for (hears in listOf(true, false)) assertEquals(sarvam, hearingNow(sarvam, modelHears = hears, modelOn = true))
        assertEquals(Hearing.Android, hearingNow(Hearing.Android, modelHears = true, modelOn = true))
    }

    @Test
    fun everyChoiceIsKept() {
        val all = listOf(Hearing.Automatic, Hearing.PhoneModel, Hearing.Android) +
            Provider.entries.filter { it.hears }.map { Hearing.Online(it) }
        all.forEach { assertEquals(it, hearingFrom(it.saved)) }
        assertEquals(all.size, all.map { it.saved }.toSet().size)
    }

    @Test
    fun anythingUnknownStaysOnThePhone() {
        listOf(null, "", "online.CLAUDE", "online.NOBODY").forEach { assertEquals(Hearing.Automatic, hearingFrom(it)) }
    }

    @Test
    fun onlineVoiceBecomesSarvam() {
        assertEquals(sarvam, hearingBefore(onlineVoice = true, sarvamKey = true, provider = null))
        // It came before the provider then as well.
        assertEquals(sarvam, hearingBefore(onlineVoice = true, sarvamKey = true, provider = Provider.OPENAI))
    }

    @Test
    fun aKeyAloneTurnsNothingOn() {
        assertEquals(Hearing.Automatic, hearingBefore(onlineVoice = false, sarvamKey = true, provider = null))
        assertEquals(Hearing.Automatic, hearingBefore(onlineVoice = true, sarvamKey = false, provider = null))
    }

    @Test
    fun aProviderThatHeardGoesOnHearing() {
        assertEquals(Hearing.Online(Provider.GROQ), hearingBefore(onlineVoice = false, sarvamKey = true, provider = Provider.GROQ))
        assertEquals(Hearing.Automatic, hearingBefore(onlineVoice = false, sarvamKey = false, provider = Provider.CLAUDE))
    }

    @Test
    fun sarvamIsOneOfTheProviders() {
        assertEquals(1, Provider.entries.count { "sarvam" in it.base })
        assertEquals(setOf(Provider.SARVAM, Provider.OPENAI, Provider.GROQ), Provider.entries.filter { it.hears }.toSet())
        assertTrue(Provider.SARVAM.caution.orEmpty().contains("improve its models"))
        assertFalse(Provider.CLAUDE.hears)
    }
}
