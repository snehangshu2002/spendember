package com.spendember.app.voice

import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpeechModelTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "speech-test")

    private class Pretend(url: URL, private val status: Int, private val body: ByteArray) : HttpURLConnection(url) {
        override fun getResponseCode() = status
        override fun getInputStream() = body.inputStream()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
    }

    private val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write("a model".toByteArray()) } }.toByteArray()
    private val sum = MessageDigest.getInstance("SHA-256").digest(packed).joinToString("") { "%02x".format(it) }

    private fun model(sha: String = sum, bytes: Long = packed.size.toLong(), status: Int = 200) =
        SpeechModel(folder, listOf(ModelFile("bn.tzf", "https://huggingface.co/x", bytes, sha))) { Pretend(it, status, packed) }

    private fun problem(model: SpeechModel) = runBlocking { runCatching { model.getAll() }.exceptionOrNull() as SpeechException }.message!!

    @After
    fun clean() {
        folder.deleteRecursively()
    }

    @Test
    fun theFileIsUnpackedAndKept() {
        runBlocking { model().getAll() }
        assertEquals("a model", File(folder, "bn.tzf").readText())
        assertEquals(ModelState.Ready, model().state)
    }

    @Test
    fun aWrongFileIsNotKept() {
        assertTrue(problem(model(sha = "0".repeat(64))).contains("damaged"))
        problem(model(bytes = 3))
        assertTrue(problem(model(status = 404)).contains("404"))
        assertEquals(emptyList<String>(), folder.list()!!.toList())
        assertEquals(ModelState.Missing, model().state)
    }

    @Test
    fun theLibraryLoadsAndRefusesADamagedModel() {
        assertTrue(NativeSpeech.works)
        folder.mkdirs()
        val bad = File(folder, "bad").apply { writeText("not a model") }.path.encodeToByteArray()
        assertEquals(0L, NativeSpeech.load(bad, bad, 2))
        assertEquals(null, NativeSpeech.hear(0, FloatArray(16_000), "bn".encodeToByteArray(), ByteArray(0)))
        NativeSpeech.free(0)
    }

    @Test
    fun onlyTheNeededAddressesAreTrusted() {
        MODEL_FILES.forEach { assertEquals("huggingface.co", URL(it.address).host) }
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("huggingface.co"))
    }

    /**
     * Downloads the real model and hears real files, so it runs only when asked: push WAV files named bn_*.wav or
     * en_*.wav to files/speech-check of the app, and pass -e realModel true.
     */
    @Test
    fun theRealModelHears() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("realModel") == "true")
        val model = SpeechModel(folder)
        val began = System.currentTimeMillis()
        model.getAll()
        println("REAL download ${System.currentTimeMillis() - began} ms")
        val ready = SpeechModel(folder)
        assertTrue(ready.isReady)
        val clips = File(context.filesDir, "speech-check").listFiles()!!.sorted()
        assertTrue(clips.isNotEmpty())
        for (clip in clips) {
            val language = if (clip.name.startsWith("bn")) SpokenLanguage.BENGALI else SpokenLanguage.ENGLISH
            val start = System.currentTimeMillis()
            val heard = ready.hear(wavOf(clip.readBytes().drop(44).toByteArray()), language, listOf("Rahul", "Amit", "Riya"))
            println("REAL ${clip.name} ${System.currentTimeMillis() - start} ms $heard")
            assertTrue(heard.isNotEmpty())
        }
        assertEquals("", ready.hear(wavOf(ByteArray(64_000)), SpokenLanguage.BENGALI, emptyList()))
        ready.forget()
    }
}
