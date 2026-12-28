package com.moneytrail.app.core.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * A database exists but its key cannot be read. Nothing has been changed or deleted: the caller
 * must tell the user, and must not start over without being asked to.
 */
class DatabaseKeyLostException(cause: Throwable? = null) :
    Exception("The database exists but its key cannot be read", cause)

/**
 * A random database key, stored encrypted by a Keystore key that never leaves the phone's
 * Keystore. No user authentication is required, because SMS and widgets write while locked.
 */
class DatabaseKeyManager(
    context: Context,
    private val keyFileName: String = "database.key",
    private val keyAlias: String = "moneytrail_database_key",
) {
    private val directory = context.noBackupFilesDir

    /** Returns the 32-byte key. A new one is made only while [databaseFile] does not exist. */
    @Synchronized
    fun databaseKey(databaseFile: File): ByteArray {
        val keyFile = File(directory, keyFileName)
        if (keyFile.exists()) {
            try {
                return unwrap(keyFile.readBytes())
            } catch (e: Exception) {
                if (databaseFile.exists()) throw DatabaseKeyLostException(e)
            }
        } else if (databaseFile.exists()) {
            throw DatabaseKeyLostException()
        }
        return createKey(keyFile)
    }

    private fun unwrap(wrapped: ByteArray): ByteArray {
        require(wrapped.size == IV_BYTES + KEY_BYTES + TAG_BYTES) { "Wrapped key has the wrong size" }
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val wrappingKey = checkNotNull(keyStore.getKey(keyAlias, null)) { "Keystore key is missing" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(TAG_BYTES * 8, wrapped, 0, IV_BYTES))
        return cipher.doFinal(wrapped, IV_BYTES, wrapped.size - IV_BYTES)
    }

    private fun createKey(keyFile: File): ByteArray {
        val key = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, createWrappingKey())
        val wrapped = cipher.iv + cipher.doFinal(key)

        // Written fully, then renamed, so a crash never leaves a half-written key file.
        val temporary = File(directory, "$keyFileName.tmp")
        FileOutputStream(temporary).use {
            it.write(wrapped)
            it.fd.sync()
        }
        check(temporary.renameTo(keyFile)) { "Could not save the database key" }
        return key
    }

    private fun createWrappingKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BYTES = 32
        const val IV_BYTES = 12
        const val TAG_BYTES = 16
    }
}
