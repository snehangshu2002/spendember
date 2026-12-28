package com.spendember.app.voice

import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelDownloadsTest {
    private val model = PHONE_MODELS.first()

    private class Pretend : ModelFetcher {
        var state: Download = Download.None
        var finished = 0
        var problem: String? = null
        override fun start(model: PhoneModel, mobileData: Boolean) { state = Download.Running(0f, null) }
        override fun stop(model: PhoneModel) { state = Download.None }
        override fun isFetching(model: PhoneModel) = state != Download.None
        override fun progress(model: PhoneModel) = state
        override suspend fun finish(model: PhoneModel): String? {
            finished++
            delay(5_000)
            state = Download.None
            return problem
        }
    }

    private val fetcher = Pretend()
    private val ready = mutableListOf<PhoneModel>()
    private fun TestScope.downloads() = ModelDownloads(fetcher, this, EmptyCoroutineContext) { ready += it }

    @Test
    fun twoScreensFinishADownloadOnce() = runTest {
        val downloads = downloads()
        downloads.start(model, mobileData = false)
        // Settings, then the voice box, then Settings again.
        repeat(3) { downloads.resume(PHONE_MODELS.take(1)) }
        advanceTimeBy(2_000)
        fetcher.state = Download.Checking
        advanceTimeBy(1_000)
        assertEquals(Download.Checking, downloads.states[model.id])
        downloads.resume(PHONE_MODELS.take(1))
        advanceUntilIdle()
        assertEquals(1, fetcher.finished)
        assertEquals(listOf(model), ready)
        assertTrue(downloads.states.isEmpty())
    }

    @Test
    fun aDownloadThatEndedWhileTheAppWasClosedIsFinished() = runTest {
        fetcher.state = Download.Checking
        downloads().resume(PHONE_MODELS.take(1))
        advanceUntilIdle()
        assertEquals(1, fetcher.finished)
        assertEquals(listOf(model), ready)
    }

    @Test
    fun aBrokenFileIsNotUsed() = runTest {
        fetcher.problem = "The file did not arrive complete."
        fetcher.state = Download.Checking
        val downloads = downloads()
        downloads.resume(PHONE_MODELS.take(1))
        advanceUntilIdle()
        assertEquals(Download.Failed("The file did not arrive complete."), downloads.states[model.id])
        assertTrue(ready.isEmpty())
    }

    @Test
    fun aStoppedDownloadCanStartAgain() = runTest {
        val downloads = downloads()
        downloads.start(model, mobileData = false)
        runCurrent()
        downloads.stop(model)
        assertTrue(downloads.states.isEmpty())
        downloads.start(model, mobileData = true)
        fetcher.state = Download.Checking
        advanceUntilIdle()
        assertEquals(1, fetcher.finished)
    }
}
