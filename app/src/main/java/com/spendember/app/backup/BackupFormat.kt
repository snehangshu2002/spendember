package com.spendember.app.backup

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Why a file cannot be used. The message is what the user reads. */
class BackupException(val problem: Problem, cause: Throwable? = null) : Exception(problem.message, cause) {
    enum class Problem(val message: String) {
        NOT_A_BACKUP("This is not a Spendember backup."),
        NEWER("This backup was made by a newer version. Update the app first."),
        CUT_OFF("The file is not complete. It was cut off while being saved or copied."),
        DAMAGED("The file is damaged or was changed. Use another copy."),
        WRONG_SECRET("That does not open this file. Check it and try again."),
        NO_KEYS("Choose a passphrase again first."),
        UNDECIDED("First say on Home whether to keep what you restored last."),
    }
}

/** What the start of a .mtbak file says, before anything is unlocked. */
class BackupHeader(
    val schemaVersion: Int,
    val createdAt: Long,
    val payloadLength: Long,
    private val rounds: Int,
    private val passphraseSalt: ByteArray,
    private val codeSalt: ByteArray,
    private val passphraseWrap: ByteArray,
    private val codeWrap: ByteArray,
    /** The fixed fields, which both wrappings are bound to. */
    private val fields: ByteArray,
    /** The whole header as it is in the file, with its own hash. */
    internal val bytes: ByteArray,
) {
    fun unlockWithPassphrase(passphrase: String): ByteArray =
        unwrap(passphraseKey(passphrase, passphraseSalt, rounds), passphraseWrap)

    fun unlockWithCode(typed: String): ByteArray {
        val code = SpareCode.parse(typed) ?: throw BackupException(BackupException.Problem.WRONG_SECRET)
        return unwrap(codeKey(code, codeSalt), codeWrap)
    }

    private fun unwrap(key: ByteArray, wrap: ByteArray): ByteArray = try {
        BackupFormat.cipher(Cipher.DECRYPT_MODE, key, wrap.copyOf(BackupFormat.NONCE), fields)
            .doFinal(wrap, BackupFormat.NONCE, wrap.size - BackupFormat.NONCE)
    } catch (e: GeneralSecurityException) {
        throw BackupException(BackupException.Problem.WRONG_SECRET, e)
    }
}

/**
 * The .mtbak file: a header, its SHA-256, the ledger as an SQLCipher database, and an HMAC over all of that.
 *
 * The header's own hash tells a damaged header apart from a wrong passphrase. It proves nothing about who
 * wrote the file; the HMAC at the end does that.
 */
object BackupFormat {
    const val VERSION = 1
    private val MAGIC = "MTBACKUP".toByteArray()
    internal const val NONCE = 12
    private const val WRAP = NONCE + KEY_BYTES + 16
    private const val FIELDS = 8 + 4 + 4 + 8 + 8 + 4 + SALT_BYTES * 2
    private const val HASH = 32
    const val HEADER = FIELDS + WRAP * 2 + HASH
    private const val MAX_PAYLOAD = 2L shl 30

    internal fun cipher(mode: Int, key: ByteArray, nonce: ByteArray, aad: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(aad)
        }

    /** Writes the whole file, reading [payload] a piece at a time. */
    fun write(out: OutputStream, payload: File, schemaVersion: Int, createdAt: Long, keys: LockKeys, dataKey: ByteArray) {
        val length = payload.length()
        val fields = ByteArrayOutputStream().also {
            DataOutputStream(it).run {
                write(MAGIC)
                writeInt(VERSION)
                writeInt(schemaVersion)
                writeLong(createdAt)
                writeLong(length)
                writeInt(keys.rounds)
                write(keys.passphraseSalt)
                write(keys.codeSalt)
            }
        }.toByteArray()

        fun wrap(key: ByteArray): ByteArray {
            val nonce = randomBytes(NONCE)
            return nonce + cipher(Cipher.ENCRYPT_MODE, key, nonce, fields).doFinal(dataKey)
        }

        val body = fields + wrap(keys.passphraseKey) + wrap(keys.codeKey)
        val header = body + MessageDigest.getInstance("SHA-256").digest(body)
        val mac = hmac(checksumKey(dataKey))
        mac.update(header)
        out.write(header)
        var written = 0L
        payload.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                mac.update(buffer, 0, count)
                out.write(buffer, 0, count)
                written += count
            }
        }
        check(written == length) { "The copy changed while it was read" }
        out.write(mac.doFinal())
        out.flush()
    }

    /** Reads and checks the header. Every number is checked before anything uses it. */
    fun readHeader(input: InputStream): BackupHeader {
        val bytes = ByteArray(HEADER)
        var read = 0
        while (read < HEADER) {
            val count = input.read(bytes, read, HEADER - read)
            if (count < 0) break
            read += count
        }
        if (read < MAGIC.size || !bytes.copyOf(MAGIC.size).contentEquals(MAGIC)) {
            throw BackupException(BackupException.Problem.NOT_A_BACKUP)
        }
        val data = DataInputStream(bytes.inputStream(MAGIC.size, HEADER - MAGIC.size))
        // A newer format may be laid out differently, so this comes before the other checks.
        val version = data.readInt()
        if (read >= MAGIC.size + 4 && version > VERSION) throw BackupException(BackupException.Problem.NEWER)
        if (read < HEADER) throw BackupException(BackupException.Problem.CUT_OFF)

        val hash = MessageDigest.getInstance("SHA-256").digest(bytes.copyOf(HEADER - HASH))
        if (!MessageDigest.isEqual(hash, bytes.copyOfRange(HEADER - HASH, HEADER))) damaged()
        val schemaVersion = data.readInt()
        val createdAt = data.readLong()
        val length = data.readLong()
        val rounds = data.readInt()
        if (version != VERSION || schemaVersion < 1 || createdAt < 0 || length !in 1..MAX_PAYLOAD || rounds !in ROUNDS_ALLOWED) {
            damaged()
        }
        fun next(count: Int) = ByteArray(count).also { data.readFully(it) }
        val passphraseSalt = next(SALT_BYTES)
        val codeSalt = next(SALT_BYTES)
        return BackupHeader(
            schemaVersion, createdAt, length, rounds, passphraseSalt, codeSalt, next(WRAP), next(WRAP),
            bytes.copyOf(FIELDS), bytes,
        )
    }

    private fun damaged(): Nothing = throw BackupException(BackupException.Problem.DAMAGED)

    /**
     * Checks the whole file and, with [payload], copies the database out of it. What was copied must not be
     * used unless this returns, because the checksum is only known at the end.
     */
    fun verify(input: InputStream, dataKey: ByteArray, payload: OutputStream? = null): BackupHeader {
        val header = readHeader(input)
        val mac = hmac(checksumKey(dataKey))
        mac.update(header.bytes)
        val buffer = ByteArray(65536)
        var left = header.payloadLength
        while (left > 0) {
            val count = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (count < 0) throw BackupException(BackupException.Problem.CUT_OFF)
            mac.update(buffer, 0, count)
            payload?.write(buffer, 0, count)
            left -= count
        }
        val saved = ByteArray(HASH)
        var read = 0
        while (read < HASH) {
            val count = input.read(saved, read, HASH - read)
            if (count < 0) throw BackupException(BackupException.Problem.CUT_OFF)
            read += count
        }
        if (input.read() != -1) damaged()
        // isEqual takes the same time wherever the first difference is.
        if (!MessageDigest.isEqual(mac.doFinal(), saved)) damaged()
        return header
    }
}
