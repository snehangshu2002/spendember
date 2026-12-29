package com.spendember.app.update

import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdaterTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val address = "https://github.com/snehangshu2002/spendember/releases/download/v0.9.0/spendember-0.9.0.apk"
    private val answer = """{"tag_name":"v0.9.0","assets":[
        {"name":"spendember-0.9.0.apk","size":42,"browser_download_url":"$address","digest":"sha256:${"a".repeat(64)}"}]}"""

    @Before
    @After
    fun clean() {
        context.getSharedPreferences("updates", Context.MODE_PRIVATE).edit(commit = true) { clear() }
        File(context.filesDir, "updates").deleteRecursively()
    }

    private fun updater(installed: String) =
        Updater(context, ReleaseClient(listOf("arm64-v8a")) { Pretend(it, answer.byteInputStream()) }, installed)

    @Test
    fun aNewerVersionIsStillKnownAfterARestart() {
        runBlocking { updater("0.8.0").check() }
        val later = updater("0.8.0")
        assertEquals(address, later.newer?.address)
        assertEquals(address, downloadIntent(later.newer!!).dataString)
        // Until it is installed.
        assertNull(updater("0.9.0").newer)
    }

    @Test
    fun theNewestVersionFindsNothing() {
        val updater = updater("0.9.0")
        runBlocking { updater.check() }
        assertEquals(UpdateState.UpToDate, updater.state)
        assertNull(updater.newer)
    }

    @Test
    fun aVersionIsToldOnce() {
        val updater = updater("0.8.0")
        runBlocking { updater.check() }
        assertEquals("0.9.0", updater.untold())
        updater.told("0.9.0")
        assertNull(updater.untold())
    }

    /** The installed app itself: a real app file, but not a newer one. */
    private val app = File(context.packageCodePath)
    private val folder = File(context.filesDir, "updates")

    private fun assertRefused(sum: String, why: String) {
        val updater = Updater(context, ReleaseClient(listOf("arm64-v8a")) { Pretend(it, app.inputStream()) }, "0.8.0")
        assertFalse(runBlocking { updater.download(Release("99.0.0", address, app.length(), sum)) })
        val state = updater.state
        assertTrue("$state", state is UpdateState.Failed && why in state.message)
        assertNull(updater.ready)
        assertNull(updater.installIntent())
        assertEquals(emptyList<String>(), folder.list().orEmpty().toList())
    }

    @Test
    fun aChangedFileIsRefused() = assertRefused("0".repeat(64), "did not arrive complete")

    @Test
    fun aFileThatIsNotNewerIsRefused() {
        val hash = MessageDigest.getInstance("SHA-256")
        app.forEachBlock { bytes, count -> hash.update(bytes, 0, count) }
        assertRefused(hash.digest().joinToString("") { "%02x".format(it) }, "not an update")
    }

    @Test
    fun aDownloadIsKeptUntilItIsInstalled() {
        folder.mkdirs()
        File(folder, "0.9.0.apk").writeText("pretend")
        val updater = updater("0.8.0")
        assertEquals("0.9.0", updater.ready)
        assertEquals("content", updater.installIntent()?.data?.scheme)
        assertNull(updater("0.9.0").ready)
        assertFalse(File(folder, "0.9.0.apk").exists())
    }

    @Test
    fun theStartOfTheAppClearsWhatIsNoLongerNeeded() {
        folder.mkdirs()
        listOf("0.8.0.apk", "0.9.0.apk", "update.part").forEach { File(folder, it).writeText("pretend") }
        removeOldUpdates(context, installed = "0.8.0")
        assertEquals(listOf("0.9.0.apk"), folder.list().orEmpty().toList())
    }

    private class Pretend(url: URL, private val answer: InputStream) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = 200
        override fun getInputStream() = answer
    }
}
