package com.spendember.app.voice

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What was set before hearing had a choice of its own. Everything is kept in places of the test, so the
 * user's settings and keys are not touched. Never forget or save a key here: the Keystore is shared.
 */
@RunWith(AndroidJUnit4::class)
class SmartReaderTest {
    private val real = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(real.cacheDir, "smart-test").apply { mkdirs() }
    private val apart = object : ContextWrapper(real) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = real.getSharedPreferences("test_$name", mode)
        override fun getNoBackupFilesDir() = folder
    }
    private val voice = apart.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val smart = apart.getSharedPreferences("smart", Context.MODE_PRIVATE)

    @After
    fun clean() {
        folder.deleteRecursively()
        listOf("voice", "smart").forEach { real.deleteSharedPreferences("test_$it") }
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test
    fun onlineVoiceGoesOnWithTheOldKey() = onMain {
        File(folder, "sarvam.secret").writeText("x")
        voice.edit().putBoolean("online", true).commit()
        val reader = SmartReader(apart)
        assertTrue(reader.hasKey(Provider.SARVAM))
        assertEquals(Hearing.Online(Provider.SARVAM), reader.hearing)
        assertEquals(Understanding.Rules, reader.understanding)
        assertFalse(voice.contains("online"))

        // Asked only once: a later choice stays.
        reader.chooseHearing(Hearing.Android)
        assertEquals(Hearing.Android, SmartReader(apart).hearing)
    }

    @Test
    fun hearingAndUnderstandingAreApart() = onMain {
        smart.edit().putString("provider", "OPENAI").putString("onlineModel.OPENAI", "m").commit()
        val reader = SmartReader(apart)
        assertEquals("OpenAI heard before, so it goes on", Hearing.Online(Provider.OPENAI), reader.hearing)
        assertEquals(Understanding.Online(Provider.OPENAI, "m"), reader.understanding)

        reader.chooseHearing(Hearing.Online(Provider.SARVAM))
        reader.chooseUnderstanding(Understanding.Online(Provider.CLAUDE, "c"))
        assertEquals(Hearing.Online(Provider.SARVAM), reader.hearing)
        assertEquals(Understanding.Online(Provider.CLAUDE, "c"), reader.understanding)

        reader.chooseUnderstanding(Understanding.Rules)
        assertEquals(Hearing.Online(Provider.SARVAM), reader.hearing)
        assertFalse(reader.isOn)
    }

    @Test
    fun anUntouchedPhoneSendsNothing() = onMain {
        val reader = SmartReader(apart)
        assertEquals(Hearing.Android, reader.hearing)
        assertEquals(Understanding.Rules, reader.understanding)
    }

    @Test
    fun whoUsedAPhoneModelGoesBackToThePhoneAlone() = onMain {
        smart.edit().putString("hearing", "phone").putString("model", "gemma-4-e2b").putBoolean("on", true).commit()
        val reader = SmartReader(apart)
        assertEquals(Hearing.Android, reader.hearing)
        assertEquals(Understanding.Rules, reader.understanding)
        assertFalse(reader.isOn)
    }
}
