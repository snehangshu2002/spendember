package com.spendember.app.update

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.edit
import com.spendember.app.BuildConfig
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState

    /** [part] is from 0 to 1. */
    data class Downloading(val release: Release, val part: Float) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Finds, downloads and checks a newer version. Android installs it, after asking the user, and only if it is
 * signed with the same key as this app. There is one for the whole app.
 */
class Updater(private val context: Context, private val client: ReleaseClient = ReleaseClient()) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val folder = File(context.filesDir, "updates")
    val installed: String = BuildConfig.VERSION_NAME

    /** Compose state. */
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    /** The version that is downloaded and checked, waiting to be installed. */
    var ready by mutableStateOf(keepNewest())
        private set

    private var auto by mutableStateOf(prefs.getBoolean(AUTOMATIC, false))

    /** Look once a day and download on Wi-Fi. Off until the user turns it on. */
    var automatic: Boolean
        get() = auto
        set(on) {
            auto = on
            prefs.edit { putBoolean(AUTOMATIC, on) }
            if (on) scheduleUpdates(context) else cancelUpdates(context)
        }

    private val busy get() = state == UpdateState.Checking || state is UpdateState.Downloading

    suspend fun check() = withContext(Dispatchers.Main.immediate) {
        if (busy) return@withContext
        state = UpdateState.Checking
        attempt {
            val release = withContext(Dispatchers.IO) { client.latest() }
            state = when {
                !isNewer(release.version, than = installed) -> UpdateState.UpToDate
                release.version == ready -> UpdateState.Idle
                else -> UpdateState.Available(release)
            }
        }
    }

    suspend fun download(release: Release) = withContext(Dispatchers.Main.immediate) {
        if (busy) return@withContext
        state = UpdateState.Downloading(release, 0f)
        attempt {
            withContext(Dispatchers.IO) { fetch(release) }
            ready = release.version
            state = UpdateState.Idle
        }
    }

    /** For the daily look. Gives the version to tell the user about, once for each version. */
    suspend fun checkAndDownload(): String? {
        check()
        (state as? UpdateState.Available)?.let { download(it.release) }
        return ready?.takeIf { it != prefs.getString(TOLD, null) }
    }

    fun told(version: String) = prefs.edit { putString(TOLD, version) }

    /** Android's own installer, which asks first. Null when there is nothing to install. */
    fun installIntent(): Intent? {
        val file = ready?.let(::fileOf)?.takeIf { it.exists() }
        if (file == null) {
            ready = null
            return null
        }
        val address = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(address, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun failed(message: String) {
        state = UpdateState.Failed(message)
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            state = UpdateState.Idle
            throw e
        } catch (e: UpdateException) {
            failed(e.message!!)
        }
    }

    private suspend fun fetch(release: Release) = withContext(Dispatchers.IO) {
        val job = coroutineContext
        folder.mkdirs()
        val part = File(folder, "update.part")
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            var done = 0L
            client.file(release) { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var shown = 0L
                    while (true) {
                        job.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        done += count
                        if (done > release.bytes) break
                        hash.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        if (done - shown > release.bytes / 100) {
                            shown = done
                            state = UpdateState.Downloading(release, done.toFloat() / release.bytes)
                        }
                    }
                }
            }
            val sum = hash.digest().joinToString("") { "%02x".format(it) }
            if (done != release.bytes || sum != release.sha256) {
                throw UpdateException("The file did not arrive complete. Download it again.")
            }
            if (!updatesThisApp(part)) throw UpdateException("The file on GitHub is not an update for this app.")
            // Only the newest is kept.
            folder.listFiles { file -> file.extension == "apk" }?.forEach { it.delete() }
            if (!part.renameTo(fileOf(release.version))) throw UpdateException("Could not save the update. Try again.")
        } catch (e: IOException) {
            throw UpdateException("Could not save the update. Try again.")
        } finally {
            part.delete()
        }
    }

    private fun updatesThisApp(file: File): Boolean {
        val manager = context.packageManager
        val new = manager.getPackageArchiveInfo(file.path, 0) ?: return false
        return new.packageName == context.packageName &&
            new.longVersionCode > manager.getPackageInfo(context.packageName, 0).longVersionCode
    }

    private fun fileOf(version: String) = File(folder, "$version.apk")

    /** Clears away what is installed by now. */
    private fun keepNewest(): String? {
        val (new, old) = folder.listFiles { file -> file.extension == "apk" }.orEmpty()
            .partition { isNewer(it.nameWithoutExtension, than = installed) }
        old.forEach { it.delete() }
        return new.firstOrNull()?.nameWithoutExtension
    }

    private companion object {
        const val AUTOMATIC = "automatic"
        const val TOLD = "told"
    }
}
