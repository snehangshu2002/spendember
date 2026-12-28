package com.spendember.app.voice

import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

private const val CHAT = """{"choices":[{"message":{"role":"assistant","content":" spent | food | today "}}]}"""

/** Nothing here uses the network: a pretend connection keeps what would be sent. */
@RunWith(AndroidJUnit4::class)
class OnlineClientTest {
    private class Pretend(url: URL, private val status: Int, private val answer: String) : HttpURLConnection(url) {
        val sent = ByteArrayOutputStream()
        val headers = mutableMapOf<String, String>()
        override fun setRequestProperty(key: String, value: String) { headers[key] = value }
        override fun getOutputStream() = sent
        override fun getResponseCode() = status
        override fun getInputStream(): InputStream = answer.byteInputStream()
        override fun getErrorStream(): InputStream = answer.byteInputStream()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
    }

    private val calls = mutableListOf<Pretend>()

    /** Answers one call after the other. */
    private fun client(provider: Provider, vararg answers: Pair<Int, String>, key: String = "invented") =
        OnlineClient(provider, key) { url -> answers[calls.size].let { (status, text) -> Pretend(url, status, text) }.also { calls += it } }

    private fun problem(block: () -> Unit) = (runCatching(block).exceptionOrNull() as OnlineException).message!!

    @Test
    fun asksInTheWayMostProvidersShare() {
        assertEquals("spent | food | today", client(Provider.OPENAI, 200 to CHAT).ask("m", "Sort it.", "khabar"))
        val call = calls.single()
        assertEquals("https://api.openai.com/v1/chat/completions", call.url.toString())
        assertEquals("Bearer invented", call.headers["Authorization"])
        assertFalse("The key must not follow a redirect", call.instanceFollowRedirects)
        val body = JSONObject(call.sent.toString("UTF-8"))
        assertEquals(setOf("model", "messages", "reasoning_effort"), body.keys().asSequence().toSet())
        assertEquals("Sort it.", body.getJSONArray("messages").getJSONObject(0).getString("content"))
        assertEquals("khabar", body.getJSONArray("messages").getJSONObject(1).getString("content"))
    }

    @Test
    fun asksClaudeInItsOwnWay() {
        val answer = """{"content":[{"type":"thinking","thinking":""},{"type":"text","text":"yes"}],"stop_reason":"end_turn"}"""
        assertEquals("yes", client(Provider.CLAUDE, 200 to answer).ask("m", "Sort it.", "khabar"))
        val call = calls.single()
        assertEquals("https://api.anthropic.com/v1/messages", call.url.toString())
        assertEquals("invented", call.headers["x-api-key"])
        assertFalse("Authorization" in call.headers)
        val body = JSONObject(call.sent.toString("UTF-8"))
        assertEquals("Sort it.", body.getString("system"))
        assertEquals("low", body.getJSONObject("output_config").getString("effort"))
    }

    @Test
    fun asksSarvamWithItsOwnHeaderAndRoomToThink() {
        assertEquals("spent | food | today", client(Provider.SARVAM, 200 to CHAT).ask("sarvam-105b", "Sort it.", "khabar"))
        val call = calls.single()
        assertEquals("https://api.sarvam.ai/v2/chat/completions", call.url.toString())
        assertEquals("invented", call.headers["api-subscription-key"])
        assertFalse("Authorization" in call.headers)
        assertEquals(4_000, JSONObject(call.sent.toString("UTF-8")).getInt("max_tokens"))
    }

    @Test
    fun anEmptyAnswerIsNoAnswer() {
        val empty = """{"choices":[{"message":{"role":"assistant","content":null},"finish_reason":"length"}]}"""
        assertTrue(problem { client(Provider.SARVAM, 200 to empty).ask("m", "i", "t") }.contains("no answer"))
    }

    @Test
    fun aModelThatCannotThinkLessIsAskedPlainly() {
        assertEquals("spent | food | today", client(Provider.GROQ, 400 to "{}", 200 to CHAT).ask("m", "i", "t"))
        assertFalse(JSONObject(calls[1].sent.toString("UTF-8")).has("reasoning_effort"))
    }

    @Test
    fun sendsARecordingOnlyWhereItIsHeard() {
        assertEquals("চা 20", client(Provider.GROQ, 200 to """{"text":" চা 20 "}""").transcribe("SOUND".toByteArray(), SpokenLanguage.BENGALI))
        assertEquals("https://api.groq.com/openai/v1/audio/transcriptions", calls.single().url.toString())
        val body = calls.single().sent.toString("UTF-8")
        assertTrue(body, "name=\"language\"\r\n\r\nbn\r\n" in body && "\r\n\r\nSOUND\r\n" in body && "whisper-large-v3" in body)
        assertTrue(problem { client(Provider.CLAUDE).transcribe(ByteArray(2), SpokenLanguage.ENGLISH) }.contains("cannot hear"))
    }

    @Test
    fun listsOnlyWhatCanChat() {
        val list = """{"data":[{"id":"gpt-6-luna"},{"id":"gpt-transcribe"},{"id":"a-chat"}]}"""
        assertEquals(listOf("a-chat", "gpt-6-luna"), client(Provider.OPENAI, 200 to list).models())
    }

    @Test
    fun saysWhyItFailed() {
        fun failing(status: Int, answer: String = "{}"): String {
            calls.clear()
            return problem { client(Provider.GEMINI, status to answer, status to answer).ask("m", "i", "t") }
        }
        assertTrue(failing(401).contains("key"))
        assertTrue(failing(404).contains("another"))
        assertTrue(failing(429).contains("credit"))
        assertTrue(failing(503).contains("not working"))
        assertTrue(failing(400).contains("refused"))
        assertTrue(failing(200, "no json").contains("does not understand"))
        assertTrue(problem { OnlineClient(Provider.GROQ, "k") { throw IOException() }.ask("m", "i", "t") }.contains("internet"))
        calls.clear()
        problem { client(Provider.GROQ, key = "a\nb").ask("m", "i", "t") }
        assertTrue("A broken key is never sent", calls.isEmpty())
    }

    @Test
    fun everyProviderIsReachedOnlyEncrypted() = Provider.entries.forEach {
        assertTrue(it.base, it.base.startsWith("https://"))
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(URL(it.base).host))
    }
}
