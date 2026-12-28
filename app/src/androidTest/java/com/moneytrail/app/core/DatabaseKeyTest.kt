package com.moneytrail.app.core

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moneytrail.app.core.crypto.DatabaseKeyLostException
import com.moneytrail.app.core.crypto.DatabaseKeyManager
import java.io.File
import java.security.KeyStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val KEY_FILE = "key-test.key"
private const val ALIAS = "key_test_key"

@RunWith(AndroidJUnit4::class)
class DatabaseKeyTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val keyFile = File(context.noBackupFilesDir, KEY_FILE)

    // A plain file standing in for a database: the key manager only asks whether it exists.
    private val databaseFile = File(context.cacheDir, "key-test.db")

    private fun manager() = DatabaseKeyManager(context, KEY_FILE, ALIAS)

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Before
    @After
    fun clean() {
        keyFile.delete()
        databaseFile.delete()
        keyStore().deleteEntry(ALIAS)
    }

    @Test
    fun sameKeyEveryTimeAndNeverStoredInTheClear() {
        val key = manager().databaseKey(databaseFile)
        databaseFile.writeText("data")

        assertEquals(32, key.size)
        assertArrayEquals(key, manager().databaseKey(databaseFile))
        // 12-byte IV, 32-byte encrypted key, 16-byte tag.
        assertEquals(60, keyFile.length().toInt())
        assertFalse(keyFile.readBytes().copyOfRange(12, 44).contentEquals(key))
        assertFalse(File(context.noBackupFilesDir, "$KEY_FILE.tmp").exists())
    }

    @Test
    fun missingKeyFileWithADatabaseThrows() {
        databaseFile.writeText("data")

        assertThrows(DatabaseKeyLostException::class.java) { manager().databaseKey(databaseFile) }

        assertEquals("data", databaseFile.readText())
        assertFalse(keyFile.exists())
    }

    @Test
    fun damagedKeyFileWithADatabaseThrows() {
        manager().databaseKey(databaseFile)
        databaseFile.writeText("data")
        val damaged = keyFile.readBytes().also { it[it.lastIndex] = (it[it.lastIndex] + 1).toByte() }
        keyFile.writeBytes(damaged)

        assertThrows(DatabaseKeyLostException::class.java) { manager().databaseKey(databaseFile) }

        assertEquals("data", databaseFile.readText())
        assertArrayEquals(damaged, keyFile.readBytes())
    }

    @Test
    fun missingKeystoreKeyWithADatabaseThrows() {
        manager().databaseKey(databaseFile)
        databaseFile.writeText("data")
        keyStore().deleteEntry(ALIAS)

        assertThrows(DatabaseKeyLostException::class.java) { manager().databaseKey(databaseFile) }

        assertEquals("data", databaseFile.readText())
        assertFalse(keyStore().containsAlias(ALIAS))
    }
}
