package com.spendember.app.voice

import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Nothing here uses the network: a pretend connection keeps what would be sent. */
@RunWith(AndroidJUnit4::class)
class SarvamClientTest {
    private class Pretend(url: URL, private val status: Int, private val answer: String) : HttpURLConnection(url) {
        val sent = ByteArrayOutputStream()
        val headers = mutableMapOf<String, String>()

        override fun setRequestProperty(key: String, value: String) {
            headers[key] = value
        }

        override fun getOutputStream() = sent
        override fun getResponseCode() = status
        override fun getInputStream(): InputStream = answer.byteInputStream()
        override fun getErrorStream(): InputStream = answer.byteInputStream()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
    }

    private lateinit var last: Pretend

    private fun client(status: Int, answer: String) =
        SarvamClient { url -> Pretend(url, status, answer).also { last = it } }

    private fun problem(block: () -> Unit): String {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("$error", error is OnlineSpeechException)
        return error!!.message!!
    }

    @Test
    fun sendsTheRecordingAndNothingElse() {
        val words = client(200, """{"request_id":null,"transcript":" রাহুলকে 3000 টাকা দিলাম। ","language_code":"bn-IN"}""")
            .transcribe("SOUND".toByteArray(), SpokenLanguage.BENGALI, "sk_invented")

        assertEquals("রাহুলকে 3000 টাকা দিলাম।", words)
        assertEquals("https://api.sarvam.ai/speech-to-text", last.url.toString())
        assertEquals("POST", last.requestMethod)
        assertEquals(setOf("api-subscription-key", "Content-Type"), last.headers.keys)
        assertEquals("sk_invented", last.headers["api-subscription-key"])
        assertFalse("The key must not follow a redirect", last.instanceFollowRedirects)

        val body = last.sent.toString("UTF-8")
        val names = Regex("form-data; name=\"([^\"]*)\"").findAll(body).map { it.groupValues[1] }.toList()
        assertEquals(listOf("model", "language_code", "mode", "file"), names)
        assertTrue(body, body.contains("\r\n\r\nbn-IN\r\n") && body.contains("\r\n\r\ncodemix\r\n") && body.contains("\r\n\r\nSOUND\r\n"))
    }

    @Test
    fun saysWhyItFailed() {
        fun failing(status: Int, answer: String) =
            problem { client(status, answer).transcribe(ByteArray(2), SpokenLanguage.ENGLISH, "sk_invented") }

        assertEquals(SarvamClient.WRONG_KEY, failing(403, """{"error":{"message":"x","code":"invalid_api_key_error"}}"""))
        assertTrue(failing(429, """{"error":{"message":"x","code":"insufficient_quota_error"}}""").contains("credit"))
        assertTrue(failing(500, "not json").contains("not working"))
        assertTrue(failing(200, "not json").contains("does not understand"))
    }

    @Test
    fun aBrokenKeyIsNeverSent() {
        var opened = false
        val client = SarvamClient {
            opened = true
            throw IOException()
        }
        assertEquals(SarvamClient.WRONG_KEY, problem { client.transcribe(ByteArray(2), SpokenLanguage.ENGLISH, "a\nb") })
        assertFalse(opened)
    }

    @Test
    fun noInternetIsExplained() {
        val client = SarvamClient { url ->
            object : HttpURLConnection(url) {
                override fun getOutputStream() = throw UnknownHostException("api.sarvam.ai")
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
            }
        }
        val words = problem { client.transcribe(ByteArray(2), SpokenLanguage.ENGLISH, "sk_invented") }
        assertTrue(words, words.contains("internet"))
    }

    @Test
    fun unencryptedConnectionsAreNotAllowed() {
        val policy = NetworkSecurityPolicy.getInstance()
        assertFalse(policy.isCleartextTrafficPermitted)
        assertFalse(policy.isCleartextTrafficPermitted("api.sarvam.ai"))
    }
}
