package com.spendember.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.spendember.app.BuildConfig
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Finds a newer version. The browser downloads it and Android installs it, so this app needs no permission to install
 * apps, which Play Protect distrusts. Android refuses a file that is not signed with the same key as this app.
 */
class Updater(
    private val context: Context,
    private val client: ReleaseClient = ReleaseClient(),
    val installed: String = BuildConfig.VERSION_NAME,
) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** Compose state. */
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    /** A newer version that was found, also by a look while the app was closed. */
    var newer by mutableStateOf(found())
        private set

    private var auto by mutableStateOf(prefs.getBoolean(AUTOMATIC, false))

    /** Look once a day and tell. Off until the user turns it on. */
    var automatic: Boolean
        get() = auto
        set(on) {
            auto = on
            prefs.edit { putBoolean(AUTOMATIC, on) }
            if (on) scheduleUpdates(context) else cancelUpdates(context)
        }

    init {
        // Versions 0.3.0 and 0.3.1 kept downloaded updates here.
        File(context.filesDir, "updates").deleteRecursively()
    }

    suspend fun check() = withContext(Dispatchers.Main.immediate) {
        if (state == UpdateState.Checking) return@withContext
        state = UpdateState.Checking
        try {
            val release = withContext(Dispatchers.IO) { client.latest() }
            prefs.edit { putString(VERSION, release.version).putString(ADDRESS, release.address).putLong(BYTES, release.bytes) }
            newer = found()
            state = if (newer == null) UpdateState.UpToDate else UpdateState.Idle
        } catch (e: CancellationException) {
            state = UpdateState.Idle
            throw e
        } catch (e: UpdateException) {
            failed(e.message!!)
        }
    }

    /** The version to tell the user about, once for each version. */
    fun untold(): String? = newer?.version?.takeIf { it != prefs.getString(TOLD, null) }

    fun told(version: String) = prefs.edit { putString(TOLD, version) }

    fun failed(message: String) {
        state = UpdateState.Failed(message)
    }

    /** Null when nothing was found, or when it is installed by now. */
    private fun found(): Release? {
        val version = prefs.getString(VERSION, null) ?: return null
        val address = prefs.getString(ADDRESS, null) ?: return null
        return Release(version, address, prefs.getLong(BYTES, 0)).takeIf { isNewer(version, than = installed) }
    }

    private companion object {
        const val AUTOMATIC = "automatic"
        const val TOLD = "told"
        const val VERSION = "version"
        const val ADDRESS = "address"
        const val BYTES = "bytes"
    }
}

/** Opens the file in the browser, which downloads it. */
internal fun downloadIntent(release: Release): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(release.address)).addCategory(Intent.CATEGORY_BROWSABLE)
