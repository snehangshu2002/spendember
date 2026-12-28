package com.spendember.app.voice

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Needs the internet. Downloads a small text from the same place as the models, with the real download service. */
@RunWith(AndroidJUnit4::class)
class ModelStoreTest {
    private val store = ModelStore(InstrumentationRegistry.getInstrumentation().targetContext)
    private val small = PHONE_MODELS.first { it.id == TESTED_MODEL }.copy(
        id = "test-small", file = "README.md", bytes = 17519,
        sha256 = "742124bdcd3d0fe7a5efc1a04026e1a45624b9f95cf600c0de7afccfbe448d3b",
    )

    private suspend fun fetch(model: PhoneModel): String? {
        store.start(model, mobileData = true)
        assertTrue(store.isFetching(model))
        withTimeout(40_000) {
            while (store.progress(model) != Download.Checking) {
                assertFalse("${store.progress(model)}", store.progress(model) is Download.Failed)
                delay(200)
            }
        }
        return store.finish(model)
    }

    @Test
    fun aFileIsFetchedCheckedAndKept() = runBlocking {
        assertNull(fetch(small))
        assertTrue(store.has(small))
        assertFalse(store.isFetching(small))
        store.delete(small)
        assertFalse(store.has(small))
    }

    @Test
    fun anotherFileIsRefused() = runBlocking {
        val changed = small.copy(id = "test-changed", sha256 = "0".repeat(64))
        assertNotNull(fetch(changed))
        assertFalse(store.has(changed))
        assertEquals(Download.None, store.progress(changed))
    }
}
