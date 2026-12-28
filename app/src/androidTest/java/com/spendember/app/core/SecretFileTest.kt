package com.spendember.app.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spendember.app.core.crypto.SecretFile
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecretFileTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val secret = SecretFile(context, "test")
    private val file = File(context.noBackupFilesDir, "test.secret")

    @After
    fun tearDown() = secret.delete()

    @Test
    fun comesBackTheSameAndIsNotReadableOnDisk() {
        secret.write("sk_invented_key_1")

        assertEquals("sk_invented_key_1", SecretFile(context, "test").read())
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("invented"))
    }

    @Test
    fun aNewSecretReplacesTheOldOne() {
        secret.write("first")
        secret.write("second")
        assertEquals("second", secret.read())
    }

    @Test
    fun nothingIsLeftAfterDeleting() {
        secret.write("first")
        secret.delete()
        assertFalse(file.exists())
        assertNull(secret.read())
    }

    @Test
    fun aDamagedFileIsNoSecretAndNoCrash() {
        secret.write("first")
        file.writeBytes(byteArrayOf(1, 2, 3))
        assertNull(secret.read())
    }
}
