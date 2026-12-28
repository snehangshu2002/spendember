package com.spendember.app.voice

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val FOLDER = "model"

sealed interface Download {
    data object None : Download

    /** [part] is from 0 to 1. [waiting] says what for, such as Wi-Fi. */
    data class Running(val part: Float, val waiting: String?) : Download
    data object Checking : Download
    data class Failed(val message: String) : Download
}

/**
 * The model files on this phone. Android's own download service fetches them, so a download goes on
 * when the app is closed and continues after a lost connection. Nothing about the user is sent. A file
 * is used only after its SHA-256 was checked.
 */
class ModelStore(private val context: Context) : ModelFetcher {
    private val prefs = context.getSharedPreferences("models", Context.MODE_PRIVATE)
    private val service get() = context.getSystemService(DownloadManager::class.java)
    private val folder: File? get() = context.getExternalFilesDir(FOLDER)

    fun fileOf(model: PhoneModel) = File(folder, model.file)
    private fun partOf(model: PhoneModel) = File(folder, "${model.id}.part")
    fun has(model: PhoneModel) = fileOf(model).length() == model.bytes

    fun phone(): PhoneFacts {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        return PhoneFacts(
            name = "${Build.MANUFACTURER} ${Build.MODEL}".replaceFirstChar(Char::uppercase),
            chip = "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}".takeIf { Build.UNKNOWN !in it } ?: "Not known",
            memory = memory.totalMem,
            freeStorage = folder?.usableSpace ?: 0,
            is64Bit = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty(),
        )
    }

    /** Mobile data is used only when the user allowed it. */
    override fun start(model: PhoneModel, mobileData: Boolean) {
        stop(model)
        val request = DownloadManager.Request(Uri.parse(model.address))
            .setTitle(model.name)
            .setDescription("Model for Spendember")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedOverMetered(mobileData)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(context, FOLDER, partOf(model).name)
        val number = service.enqueue(request)
        prefs.edit { putLong(model.id, number) }
    }

    override fun stop(model: PhoneModel) {
        val number = prefs.getLong(model.id, 0)
        if (number != 0L) service.remove(number)
        prefs.edit { remove(model.id) }
        partOf(model).delete()
    }

    override fun isFetching(model: PhoneModel) = prefs.contains(model.id)

    override fun progress(model: PhoneModel): Download {
        val number = prefs.getLong(model.id, 0)
        if (number == 0L) return Download.None
        service.query(DownloadManager.Query().setFilterById(number)).use { row ->
            if (!row.moveToFirst()) return failed(model, "The download was stopped.")
            fun number(column: String) = row.getLong(row.getColumnIndexOrThrow(column))
            val reason = number(DownloadManager.COLUMN_REASON).toInt()
            val part = (number(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR).toFloat() / model.bytes).coerceIn(0f, 1f)
            return when (number(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> Download.Checking
                DownloadManager.STATUS_FAILED -> failed(
                    model,
                    if (reason == DownloadManager.ERROR_INSUFFICIENT_SPACE) "There is not enough free storage."
                    else "The download failed. Check your internet and try again.",
                )
                DownloadManager.STATUS_PAUSED -> Download.Running(
                    part,
                    if (reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI) "Waiting for Wi-Fi" else "Waiting for the internet",
                )
                else -> Download.Running(part, null)
            }
        }
    }

    private fun failed(model: PhoneModel, message: String): Download {
        stop(model)
        return Download.Failed(message)
    }

    override suspend fun finish(model: PhoneModel): String? = withContext(Dispatchers.IO) {
        val part = partOf(model)
        try {
            val good = part.length() == model.bytes && part.inputStream().use { hashOf(it) {} } == model.sha256
            when {
                !good -> "The file did not arrive complete. Download it again."
                !part.renameTo(fileOf(model)) -> "Could not save the file. Try again."
                else -> null
            }
        } catch (e: IOException) {
            "Could not read the file. Download it again."
        }.also {
            // The list of downloads forgets it. Removing it there would delete the file too, if it were still there.
            stop(model)
        }
    }

    /** Copies a model file the user already has. Gives the model, or says why it cannot be used. */
    suspend fun import(from: Uri, onProgress: (Float) -> Unit): Result<PhoneModel> = withContext(Dispatchers.IO) {
        val copy = File(folder ?: return@withContext problem("This phone's storage is not ready."), "copy.part")
        try {
            val size = context.contentResolver.openAssetFileDescriptor(from, "r")?.use { it.length } ?: -1
            val model = PHONE_MODELS.firstOrNull { it.bytes == size } ?: return@withContext problem(WRONG_FILE)
            if (folder!!.usableSpace < size + SPARE_BYTES) return@withContext problem("Free ${gigabytes(size + SPARE_BYTES)} of storage first.")
            val hash = (context.contentResolver.openInputStream(from) ?: throw IOException()).use { input ->
                copy.outputStream().use { output ->
                    var done = 0L
                    hashOf(input) { bytes ->
                        output.write(bytes)
                        done += bytes.size
                        onProgress(done.toFloat() / size)
                    }
                }
            }
            if (hash != model.sha256) return@withContext problem(WRONG_FILE)
            if (!copy.renameTo(fileOf(model))) throw IOException()
            Result.success(model)
        } catch (e: IOException) {
            problem("Could not copy the file. Try again.")
        } catch (e: SecurityException) {
            problem("Could not open the file. Choose it again.")
        } finally {
            copy.delete()
        }
    }

    private suspend fun hashOf(input: java.io.InputStream, onBytes: (ByteArray) -> Unit): String {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1 shl 20)
        while (true) {
            coroutineContext.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            hash.update(buffer, 0, count)
            onBytes(buffer.copyOf(count))
        }
        return hash.digest().joinToString("") { "%02x".format(it) }
    }

    fun delete(model: PhoneModel) {
        stop(model)
        fileOf(model).delete()
    }

    private fun problem(message: String) = Result.failure<PhoneModel>(IOException(message))

    private companion object {
        const val WRONG_FILE = "That is not one of the files in this list, or it is another version of it."
    }
}
