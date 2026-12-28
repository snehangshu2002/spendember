package com.spendember.app.update

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseClientTest {
    private val arm64 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")
    private val sum = "a".repeat(64)
    private val address = "https://github.com/snehangshu2002/spendember/releases/download/v0.3.0/spendember-0.3.0.apk"

    private fun answer(name: String = "spendember-0.3.0.apk", url: String = address, digest: String = "\"sha256:$sum\"") =
        """{"tag_name":"v0.3.0","assets":[{"name":"$name","size":42,"browser_download_url":"$url","digest":$digest}]}"""

    @Test
    fun readsTheNewestRelease() =
        assertEquals(Release("0.3.0", address, 42, sum), ReleaseClient.read(answer(), arm64))

    @Test
    fun picksTheFileForThePhone() {
        val old = address.replace(".apk", "-armeabi-v7a.apk")
        val both = """{"tag_name":"v0.3.0","assets":[
            {"name":"spendember-0.3.0-armeabi-v7a.apk","size":7,"browser_download_url":"$old","digest":"sha256:$sum"},
            {"name":"spendember-0.3.0.apk","size":42,"browser_download_url":"$address","digest":"sha256:$sum"}]}"""
        assertEquals(address, ReleaseClient.read(both, arm64).address)
        assertEquals(old, ReleaseClient.read(both, listOf("armeabi-v7a", "armeabi")).address)
        assertThrows(UpdateException::class.java) { ReleaseClient.read(both, listOf("x86_64")) }
    }

    @Test
    fun refusesWhatItCannotCheck() {
        listOf(
            answer(name = "other.apk"),
            answer(url = "https://example.com/spendember-0.3.0.apk"),
            answer(digest = "null"),
        ).forEach { assertThrows(UpdateException::class.java) { ReleaseClient.read(it, arm64) } }
    }
}
