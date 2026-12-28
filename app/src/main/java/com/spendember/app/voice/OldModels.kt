package com.spendember.app.voice

import android.app.DownloadManager
import android.content.Context
import java.io.File

/**
 * Up to version 0.3.2 the app could keep language models of several gigabytes on the phone. This gives that
 * storage back and stops a download that still runs. Does nothing after the first time. Call off the main thread.
 */
fun removeOldModels(context: Context) {
    val prefs = context.getSharedPreferences("models", Context.MODE_PRIVATE)
    val downloads = prefs.all.values.filterIsInstance<Long>()
    if (downloads.isNotEmpty()) {
        context.getSystemService(DownloadManager::class.java).remove(*downloads.toLongArray())
    }
    context.deleteSharedPreferences("models")
    // Only a folder that is there: asking Android for it would make it again.
    context.getExternalFilesDir(null)?.let { File(it, "model").deleteRecursively() }
    File(context.cacheDir, "model").deleteRecursively()
}
