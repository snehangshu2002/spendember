package com.spendember.app.core.crypto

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
 * Keystore. No user authentication is required, because widgets write while locked.
 *
 * Restoring a backup after a key was lost makes the next numbered key file and alias, and the newest
 * one is used. The older ones are never deleted or overwritten.
 */
class DatabaseKeyManager(
    context: Context,
    private val keyFileName: String = "database.key",
    private val keyAlias: String = "spendember_database_key",
) {
    private val directory = context.noBackupFilesDir

    /** Returns the 32-byte key. A new one is made only while [databaseFile] does not exist. */
    @Synchronized
    fun databaseKey(databaseFile: File): ByteArray {
        val number = newest()
        val keyFile = keyFile(number)
        if (keyFile.exists()) {
            try {
                return unwrap(keyFile.readBytes(), alias(number))
            } catch (e: Exception) {
                if (databaseFile.exists()) throw DatabaseKeyLostException(e)
            }
        } else if (databaseFile.exists()) {
            throw DatabaseKeyLostException()
        }
        return createKey(keyFile, alias(number))
    }

    /**
     * Makes a new key beside the old one, for when the old one is lost. It counts only once its pending file
     * is renamed, which the restore does together with the database. Returns its number with the key.
     */
    @Synchronized
    fun newKey(): Pair<Int, ByteArray> {
        discardNewKeys()
        val number = newest() + 1
        return number to createKey(pendingFile(number), alias(number))
    }

    /** Pending key files, each with the name it takes. */
    fun pendingKeys(): List<Pair<File, File>> =
        listOf(pendingFile(newest() + 1)).filter { it.exists() }.map { it to keyFile(newest() + 1) }

    fun discardNewKeys() {
        pendingKeys().forEach { it.first.delete() }
    }

    private fun newest(): Int {
        val numbered = Regex(Regex.escape(keyFileName) + "\\.(\\d+)")
        return directory.list().orEmpty()
            .mapNotNull { numbered.matchEntire(it)?.groupValues?.get(1)?.toInt() }
            .maxOrNull() ?: 1
    }

    private fun keyFile(number: Int) = File(directory, if (number == 1) keyFileName else "$keyFileName.$number")

    private fun pendingFile(number: Int) = File(directory, "$keyFileName.$number.pending")

    private fun alias(number: Int) = if (number == 1) keyAlias else "${keyAlias}_$number"

    private fun unwrap(wrapped: ByteArray, keyAlias: String): ByteArray {
        require(wrapped.size == IV_BYTES + KEY_BYTES + TAG_BYTES) { "Wrapped key has the wrong size" }
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val wrappingKey = checkNotNull(keyStore.getKey(keyAlias, null)) { "Keystore key is missing" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(TAG_BYTES * 8, wrapped, 0, IV_BYTES))
        return cipher.doFinal(wrapped, IV_BYTES, wrapped.size - IV_BYTES)
    }

    private fun createKey(keyFile: File, keyAlias: String): ByteArray {
        val key = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, createWrappingKey(keyAlias))
        val wrapped = cipher.iv + cipher.doFinal(key)

        // Written fully, then renamed, so a crash never leaves a half-written key file.
        val temporary = File(directory, "${keyFile.name}.tmp")
        FileOutputStream(temporary).use {
            it.write(wrapped)
            it.fd.sync()
        }
        check(temporary.renameTo(keyFile)) { "Could not save the database key" }
        return key
    }

    private fun createWrappingKey(keyAlias: String): SecretKey {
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
