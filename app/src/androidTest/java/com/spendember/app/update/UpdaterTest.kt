package com.spendember.app.update

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdaterTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val address = "https://github.com/snehangshu2002/spendember/releases/download/v0.9.0/spendember-0.9.0.apk"
    private val answer = """{"tag_name":"v0.9.0","assets":[
        {"name":"spendember-0.9.0.apk","size":42,"browser_download_url":"$address"}]}"""

    @Before
    @After
    fun clean() = context.getSharedPreferences("updates", Context.MODE_PRIVATE).edit(commit = true) { clear() }

    private fun updater(installed: String) =
        Updater(context, ReleaseClient(listOf("arm64-v8a")) { Pretend(it, answer) }, installed)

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

    @Test
    fun theAppCannotInstallApps() {
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
        assertFalse(android.Manifest.permission.REQUEST_INSTALL_PACKAGES in asked)
    }

    private class Pretend(url: URL, private val answer: String) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = 200
        override fun getInputStream() = answer.byteInputStream()
    }
}
