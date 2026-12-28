package com.spendember.app.voice

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import javax.net.ssl.SSLException
import org.json.JSONException
import org.json.JSONObject

/** Why online speech failed, in words for the user. */
class OnlineSpeechException(message: String) : Exception(message)

/**
 * Sends one recording to Sarvam and returns the words. This is the only code in the app that uses
 * the internet, and res/xml/network_security_config.xml allows no other address. Nothing but the
 * sound and its language is sent, and nothing is logged.
 */
class SarvamClient(private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) {
    @Volatile
    private var current: HttpURLConnection? = null

    /** Breaks off a [transcribe] that is still running. Call off the main thread. */
    fun cancel() {
        current?.disconnect()
    }

    /** Blocks. Call off the main thread. */
    fun transcribe(wav: ByteArray, language: SpokenLanguage, key: String): String {
        // Anything else cannot be sent in a header, and is not a key.
        if (key.isEmpty() || key.any { it !in '!'..'~' }) throw OnlineSpeechException(WRONG_KEY)
        val boundary = "spendember-${UUID.randomUUID()}"
        val connection = open(URL(ADDRESS))
        current = connection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            // The key must never follow a redirect to another address.
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("api-subscription-key", key)
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val body = body(boundary, wav, language)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }

            val status = connection.responseCode
            if (status != 200) {
                val answer = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                val code = runCatching { JSONObject(answer).getJSONObject("error").getString("code") }.getOrNull()
                throw OnlineSpeechException(problem(status, code))
            }
            return JSONObject(connection.inputStream.use { it.readBytes().decodeToString() }).getString("transcript").trim()
        } catch (e: SSLException) {
            throw OnlineSpeechException("Could not connect safely to Sarvam. Type the sentence instead.")
        } catch (e: IOException) {
            throw OnlineSpeechException("Could not reach Sarvam. Check your internet, or type the sentence.")
        } catch (e: JSONException) {
            throw OnlineSpeechException(UNKNOWN_ANSWER)
        } finally {
            if (current === connection) current = null
            connection.disconnect()
        }
    }

    private fun body(boundary: String, wav: ByteArray, language: SpokenLanguage): ByteArray {
        val fields = mapOf(
            "model" to "saaras:v4",
            "language_code" to language.tag,
            // Bengali in its own letters, English words in English, and amounts as digits.
            "mode" to if (language == SpokenLanguage.BENGALI) "codemix" else "transcribe",
        )
        val head = fields.map { (name, value) ->
            "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n"
        }.joinToString("") + "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"speech.wav\"\r\n" +
            "Content-Type: audio/wav\r\n\r\n"
        return head.toByteArray() + wav + "\r\n--$boundary--\r\n".toByteArray()
    }

    companion object {
        const val ADDRESS = "https://api.sarvam.ai/speech-to-text"
        const val WRONG_KEY = "Sarvam did not accept your key. Check it in voice settings."
        private const val UNKNOWN_ANSWER = "Sarvam sent an answer the app does not understand. Type the sentence instead."
        private val NO_CREDIT = setOf("insufficient_quota_error", "TIER_LIMIT_REACHED")

        internal fun problem(status: Int, code: String?): String = when {
            status == 402 || code in NO_CREDIT -> "Your Sarvam credit is used up. Add credit there, or type the sentence."
            status == 401 || status == 403 -> WRONG_KEY
            status == 429 -> "Too many tries in a short time. Wait a moment and try again."
            status >= 500 -> "Sarvam is not working right now. Try again later, or type the sentence."
            status == 400 || status == 413 || status == 422 ->
                "Sarvam could not read that recording. Try again, or type the sentence."
            else -> UNKNOWN_ANSWER
        }
    }
}
