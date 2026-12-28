package com.spendember.app.update

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdaterTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    /** The installed app itself: a real app file, but not a newer one. */
    private val file = File(context.packageCodePath)

    private fun downloaded(release: Release): Updater {
        val client = ReleaseClient { url -> Pretend(url, file) }
        return Updater(context, client).also { runBlocking { it.download(release) } }
    }

    private fun release(sum: String) = Release("99.0.0", "https://github.com/x.apk", file.length(), sum)

    private fun assertRefused(updater: Updater, why: String) {
        val state = updater.state
        assertTrue("$state", state is UpdateState.Failed && why in state.message)
        assertNull(updater.ready)
        assertEquals(emptyList<String>(), File(context.filesDir, "updates").list().orEmpty().toList())
    }

    @Test
    fun aChangedFileIsRefused() = assertRefused(downloaded(release("0".repeat(64))), "did not arrive complete")

    @Test
    fun aFileThatIsNotNewerIsRefused() {
        val hash = MessageDigest.getInstance("SHA-256")
        file.forEachBlock { bytes, count -> hash.update(bytes, 0, count) }
        assertRefused(downloaded(release(hash.digest().joinToString("") { "%02x".format(it) })), "not an update")
    }

    private class Pretend(url: URL, private val file: File) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = 200
        override fun getInputStream(): InputStream = file.inputStream()
    }
}
