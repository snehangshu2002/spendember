package com.spendember.app.core.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One short secret, such as an API key, encrypted by a key that never leaves the phone's Keystore.
 * It is kept apart from the ledger and is never part of a backup. Call off the main thread.
 */
class SecretFile(context: Context, name: String) {
    private val file = File(context.noBackupFilesDir, "$name.secret")
    private val alias = "spendember_secret_$name"

    val exists: Boolean get() = file.exists()

    /** Null when nothing is saved, or when it can no longer be unlocked. */
    @Synchronized
    fun read(): String? {
        if (!file.exists()) return null
        return try {
            val saved = file.readBytes()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val key = keyStore().getKey(alias, null) ?: return null
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, saved, 0, IV_BYTES))
            String(cipher.doFinal(saved, IV_BYTES, saved.size - IV_BYTES), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    fun write(secret: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, newKey())
        // The key was replaced, so an old file is useless from here on.
        file.writeBytes(cipher.iv + cipher.doFinal(secret.toByteArray(Charsets.UTF_8)))
    }

    @Synchronized
    fun delete() {
        file.delete()
        runCatching { keyStore().deleteEntry(alias) }
    }

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun newKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
