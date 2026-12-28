package com.spendember.app.voice

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Turns speech into words at a provider. */
class Listener(val model: String, val languageField: String)

/**
 * A company whose models can be used with the user's own key. Each address must also be in
 * res/xml/network_security_config.xml, and the build checks that.
 */
enum class Provider(
    val label: String,
    val base: String,
    val keyPage: String,
    /** How it takes recordings, if it does that in the way most share. */
    val listener: Listener? = null,
    val note: String,
    /** What the provider may do with what it gets, where that needs saying. */
    val caution: String? = null,
) {
    SARVAM(
        "Sarvam", "https://api.sarvam.ai/v2", "dashboard.sarvam.ai",
        note = "Made in India for Indian languages. Hears Bengali with English words in it, and has models that understand.",
        caution = "Sarvam may use what you send to improve its models. You can turn that off in your account there.",
    ),
    OPENAI(
        "OpenAI", "https://api.openai.com/v1", "platform.openai.com/api-keys", Listener("gpt-transcribe", "languages[]"),
        "GPT models. Also hears your voice.",
    ),
    GEMINI(
        "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "aistudio.google.com/apikey",
        note = "Gemini models. Understands words only.",
    ),
    CLAUDE("Anthropic Claude", "https://api.anthropic.com/v1", "platform.claude.com", note = "Claude models. Understands words only."),
    GROQ(
        "Groq", "https://api.groq.com/openai/v1", "console.groq.com/keys", Listener("whisper-large-v3", "language"),
        "Open models that answer fast. Also hears your voice.",
    ),
    OPENROUTER(
        "OpenRouter", "https://openrouter.ai/api/v1", "openrouter.ai/keys",
        note = "One key for the models of many companies. Understands words only.",
    );

    /** Takes recordings. Sarvam has a way of its own for that, see [SarvamClient]. */
    val hears: Boolean get() = listener != null || this == SARVAM
}

/** Said for the user. */
class OnlineException(message: String) : Exception(message)

/** Parts of names of models that cannot hold a written conversation. */
private val NO_CHAT = listOf(
    "embed", "whisper", "tts", "transcribe", "image", "audio", "realtime", "moderation", "guard", "dall-e", "sora", "veo",
    "imagen", "speech", "lyria", "rerank", "safeguard", "robotics", "computer-use", "live",
)

fun canChat(model: String): Boolean = NO_CHAT.none { it in model.lowercase() }

/**
 * Talks to one provider. Sends only what it is given: the instructions, a sentence, the facts of a
 * summary or a recording. Blocks, so call it off the main thread. Never logs anything.
 */
class OnlineClient(
    private val provider: Provider,
    private val key: String,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    /** The provider's models that can chat, as it names them now. */
    fun models(): List<String> {
        val path = if (provider == Provider.CLAUDE) "/models?limit=1000" else "/models"
        val list = parse(send(path, null, null)) { getJSONArray("data") }
        return (0 until list.length()).map { list.getJSONObject(it).getString("id") }.filter(::canChat).distinct().sorted()
    }

    /** What [model] answers. */
    fun ask(model: String, instructions: String, text: String): String =
        try {
            answer(request(model, instructions, text, brief = true))
        } catch (e: Refused) {
            // Not every model can be told to think less.
            try {
                answer(request(model, instructions, text, brief = false))
            } catch (e: Refused) {
                throw OnlineException("${provider.label} refused the request. Choose another model in Settings.")
            }
        }

    private fun request(model: String, instructions: String, text: String, brief: Boolean): JSONObject {
        fun message(role: String, content: String) = JSONObject().put("role", role).put("content", content)
        val body = JSONObject().put("model", model)
        if (provider == Provider.CLAUDE) {
            // Thinking counts towards the limit, so there is room for it.
            body.put("max_tokens", 4_000).put("system", instructions).put("messages", JSONArray().put(message("user", text)))
            if (brief) body.put("output_config", JSONObject().put("effort", "low"))
        } else {
            body.put("messages", JSONArray().put(message("system", instructions)).put(message("user", text)))
            // Sarvam counts thinking towards its limit, which is low unless it is told.
            if (provider == Provider.SARVAM) body.put("max_tokens", 4_000)
            if (brief) body.put("reasoning_effort", "low")
        }
        return body
    }

    private fun answer(body: JSONObject): String {
        val path = if (provider == Provider.CLAUDE) "/messages" else "/chat/completions"
        return parse(send(path, "application/json", body.toString().toByteArray())) {
            if (provider == Provider.CLAUDE) {
                val parts = getJSONArray("content")
                (0 until parts.length()).map { parts.getJSONObject(it) }.filter { it.optString("type") == "text" }
                    .joinToString("") { it.getString("text") }
            } else {
                getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                    .let { if (it.isNull("content")) "" else it.getString("content") }
            }
        }.trim().ifEmpty { throw OnlineException("${provider.label} gave no answer.") }
    }

    /** The words in a WAV file. */
    fun transcribe(wav: ByteArray, language: SpokenLanguage): String {
        val listener = provider.listener ?: throw OnlineException("${provider.label} cannot hear.")
        val boundary = "spendember-${UUID.randomUUID()}"
        val fields = mapOf("model" to listener.model, listener.languageField to language.tag.substringBefore('-'))
        val head = fields.map { (name, value) ->
            "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n"
        }.joinToString("") + "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"speech.wav\"\r\n" +
            "Content-Type: audio/wav\r\n\r\n"
        val body = head.toByteArray() + wav + "\r\n--$boundary--\r\n".toByteArray()
        val answer = try {
            send("/audio/transcriptions", "multipart/form-data; boundary=$boundary", body)
        } catch (e: Refused) {
            throw OnlineException("${provider.label} could not read that recording. Try again, or type the sentence.")
        }
        return parse(answer) { getString("text") }.trim()
    }

    /** The provider did not like the request itself. */
    private class Refused : Exception()

    private fun send(path: String, type: String?, body: ByteArray?): String {
        // Anything else cannot be sent in a header, and is not a key.
        if (key.isEmpty() || key.any { it !in '!'..'~' }) throw OnlineException(wrongKey())
        var connection: HttpURLConnection? = null
        try {
            connection = open(URL(provider.base + path))
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            // The key must never follow a redirect to another address.
            connection.instanceFollowRedirects = false
            if (provider == Provider.CLAUDE) {
                connection.setRequestProperty("x-api-key", key)
                connection.setRequestProperty("anthropic-version", "2026-10-21")
            } else if (provider == Provider.SARVAM) {
                connection.setRequestProperty("api-subscription-key", key)
            } else {
                connection.setRequestProperty("Authorization", "Bearer $key")
            }
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", type)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            if (status == 200) return connection.inputStream.use { it.readBytes().decodeToString() }
            throw when (status) {
                401, 403 -> OnlineException(wrongKey())
                402 -> OnlineException("Your ${provider.label} credit is used up.")
                404 -> OnlineException("${provider.label} does not have this model for you. Choose another in Settings.")
                429 -> OnlineException("${provider.label} says there were too many requests, or your credit is used up.")
                in 500..599 -> OnlineException("${provider.label} is not working right now. Try again later.")
                else -> Refused()
            }
        } catch (e: IOException) {
            throw OnlineException("Could not reach ${provider.label}. Check your internet.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun wrongKey() = "${provider.label} did not accept your key. Check it in Settings."

    private fun <T> parse(answer: String, read: JSONObject.() -> T): T = try {
        JSONObject(answer).read()
    } catch (e: JSONException) {
        throw OnlineException("${provider.label} sent an answer the app does not understand.")
    }
}
