package com.spendember.app.voice

import androidx.compose.runtime.mutableStateMapOf
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fetches model files. See [ModelStore]. */
interface ModelFetcher {
    fun start(model: PhoneModel, mobileData: Boolean)
    fun stop(model: PhoneModel)

    /** True while there is a download to look after, finished or not. */
    fun isFetching(model: PhoneModel): Boolean

    /** How the download goes. [Download.Checking] means that [finish] is next. */
    fun progress(model: PhoneModel): Download

    /** Checks a finished download and puts it in its place. Null when it worked. */
    suspend fun finish(model: PhoneModel): String?
}

/**
 * Looks after the running downloads. There is one for the whole app, and it follows each model once, so a file
 * is never checked and moved twice, and closing a screen does not stop it. Main thread only.
 */
class ModelDownloads(
    private val fetcher: ModelFetcher,
    private val scope: CoroutineScope,
    private val background: CoroutineContext = Dispatchers.IO,
    /** Called when the file is in its place. */
    private val onReady: (PhoneModel) -> Unit,
) {
    private val following = mutableMapOf<String, Job>()

    /** Compose state, by the id of the model. */
    val states = mutableStateMapOf<String, Download>()

    /** Goes on with downloads that ran while the app was closed. */
    fun resume(models: List<PhoneModel>) = models.filter { fetcher.isFetching(it) }.forEach(::follow)

    fun start(model: PhoneModel, mobileData: Boolean) {
        following.remove(model.id)?.cancel()
        fetcher.start(model, mobileData)
        follow(model)
    }

    fun stop(model: PhoneModel) {
        following.remove(model.id)?.cancel()
        fetcher.stop(model)
        states.remove(model.id)
    }

    private fun follow(model: PhoneModel) {
        if (following[model.id]?.isActive == true) return
        states[model.id] = Download.Running(0f, null)
        following[model.id] = scope.launch {
            while (true) {
                val state = withContext(background) { fetcher.progress(model) }
                if (state == Download.None) {
                    states.remove(model.id)
                    return@launch
                }
                states[model.id] = state
                if (state is Download.Failed) return@launch
                if (state == Download.Checking) break
                delay(700)
            }
            val problem = fetcher.finish(model)
            if (problem == null) states.remove(model.id) else states[model.id] = Download.Failed(problem)
            if (problem == null) onReady(model)
        }
    }
}
