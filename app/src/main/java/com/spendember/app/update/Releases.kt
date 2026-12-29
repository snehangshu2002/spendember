package com.spendember.app.update

import android.os.Build
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.SSLException
import org.json.JSONException
import org.json.JSONObject

private const val REPOSITORY = "snehangshu2002/spendember"
private const val FILES = "https://github.com/$REPOSITORY/releases/download/"

/** One release on GitHub, with the app file in it. */
data class Release(val version: String, val address: String, val bytes: Long, val sha256: String)

/** The message can be shown as it is. */
class UpdateException(message: String) : Exception(message)

/** "v0.3.0" or "0.3.0" as numbers. Null for anything else. */
internal fun versionOf(name: String): List<Int>? =
    Regex("v?(\\d+)\\.(\\d+)\\.(\\d+)").matchEntire(name)?.groupValues?.drop(1)?.map { it.toIntOrNull() ?: return null }

internal fun isNewer(version: String, than: String): Boolean {
    val new = versionOf(version) ?: return false
    val old = versionOf(than) ?: return false
    return new.zip(old).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
}

/**
 * The file for this phone, as the release workflow names it. Nearly every phone is arm64, which keeps the plain name
 * because version 0.3.0 looks for that one. Null when no file runs here.
 */
internal fun fileName(version: String, abis: List<String>): String? = when {
    "arm64-v8a" in abis -> "spendember-$version.apk"
    "armeabi-v7a" in abis -> "spendember-$version-armeabi-v7a.apk"
    else -> null
}

/** Reads the public releases on GitHub. It sends nothing about the user or the phone. */
class ReleaseClient(
    private val abis: List<String> = Build.SUPPORTED_ABIS.toList(),
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {

    /** Blocks. Call off the main thread. */
    fun latest(): Release {
        val answer = get(LATEST) { it.readBytes().decodeToString() }
        return try {
            read(answer, abis)
        } catch (e: JSONException) {
            throw UpdateException("GitHub sent an answer the app does not understand.")
        }
    }

    /** Blocks while [use] reads the file. Call off the main thread. */
    fun <T> file(release: Release, use: (InputStream) -> T): T = get(release.address, use)

    private fun <T> get(address: String, use: (InputStream) -> T): T {
        val connection = open(URL(address))
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            // Android's own name for itself would tell the model of the phone.
            connection.setRequestProperty("User-Agent", "Spendember")
            val status = connection.responseCode
            if (status != 200) throw UpdateException(problem(status))
            return connection.inputStream.use(use)
        } catch (e: SSLException) {
            throw UpdateException("Could not connect safely to GitHub.")
        } catch (e: IOException) {
            throw UpdateException("Could not get an answer from GitHub. Check your internet and free storage, then try again.")
        } finally {
            connection.disconnect()
        }
    }

    internal companion object {
        const val LATEST = "https://api.github.com/repos/$REPOSITORY/releases/latest"

        fun problem(status: Int): String = when {
            status == 404 -> "No public release was found on GitHub. The project may still be private."
            status == 403 || status == 429 -> "GitHub got too many requests from this network. Try again in an hour."
            status >= 500 -> "GitHub is not working right now. Try again later."
            else -> "GitHub did not give the update (answer $status)."
        }

        /** The release workflow names the file. A file from anywhere else, or without a checksum, is refused. */
        fun read(answer: String, abis: List<String>): Release {
            val release = JSONObject(answer)
            val version = release.getString("tag_name").removePrefix("v")
            if (versionOf(version) == null) throw UpdateException("The newest release has no usable version number.")
            val name = fileName(version, abis) ?: throw UpdateException("There is no app file for this kind of phone.")
            val files = release.getJSONArray("assets")
            val file = (0 until files.length()).map { files.getJSONObject(it) }
                .firstOrNull { it.getString("name") == name }
                ?: throw UpdateException("The newest release has no app file for this phone.")
            val address = file.getString("browser_download_url")
            if (!address.startsWith(FILES)) throw UpdateException("The newest release is not from this project, so it is not used.")
            val digest = file.optString("digest")
            if (!digest.matches(Regex("sha256:[0-9a-f]{64}"))) throw UpdateException("The newest release cannot be checked, so it is not used.")
            return Release(version, address, file.getLong("size"), digest.removePrefix("sha256:"))
        }
    }
}
