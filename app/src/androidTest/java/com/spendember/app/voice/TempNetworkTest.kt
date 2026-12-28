package com.spendember.app.voice

import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Test

class TempNetworkTest {
    private fun reach(address: String) = runCatching {
        (URL(address).openConnection() as HttpURLConnection).run { connectTimeout = 8000; readTimeout = 8000; responseCode }
    }.fold({ "HTTP $it" }, { it.javaClass.simpleName })

    @Test
    fun only() {
        val got = listOf("https://api.sarvam.ai/", "https://www.google.com/", "https://sarvam.ai/", "http://api.sarvam.ai/").map { it to reach(it) }
        assertEquals("shown on purpose", got.joinToString())
    }

    @Test
    fun inventedKeyOnTheRealService() {
        val got = listOf(1, 28).map { seconds ->
            runCatching {
                SarvamClient().transcribe(wavOf(ByteArray(32_000 * seconds)), SpokenLanguage.BENGALI, "sk_invented")
            }.exceptionOrNull()?.message
        }
        assertEquals("shown on purpose", got.joinToString())
    }
}
