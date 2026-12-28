package com.spendember.app.voice

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OldModelsTest {
    private val real = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(real.cacheDir, "old-models-test").apply { mkdirs() }
    private val apart = object : ContextWrapper(real) {
        override fun getSharedPreferences(name: String, mode: Int) = real.getSharedPreferences("test_$name", mode)
        override fun deleteSharedPreferences(name: String) = real.deleteSharedPreferences("test_$name")
        override fun getExternalFilesDir(type: String?) = folder
        override fun getCacheDir() = File(folder, "cache")
    }

    @After
    fun clean() {
        folder.deleteRecursively()
        real.deleteSharedPreferences("test_models")
    }

    @Test
    fun theStorageComesBackAndNothingElseGoes() {
        val model = File(folder, "model/gemma.litertlm").apply { parentFile!!.mkdirs(); writeText("x") }
        val cache = File(folder, "cache/model/x").apply { parentFile!!.mkdirs(); writeText("x") }
        val other = File(folder, "other.txt").apply { writeText("x") }
        apart.getSharedPreferences("models", Context.MODE_PRIVATE).edit().putLong("gemma", 987_654_321L).commit()

        repeat(2) { removeOldModels(apart) }

        assertFalse(model.parentFile!!.exists())
        assertFalse(cache.parentFile!!.exists())
        assertTrue(other.exists())
        assertTrue(apart.getSharedPreferences("models", Context.MODE_PRIVATE).all.isEmpty())
    }
}
