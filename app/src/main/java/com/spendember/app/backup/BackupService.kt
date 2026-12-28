package com.spendember.app.backup

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.room.Room
import androidx.room.RoomDatabase
import com.spendember.app.core.crypto.DatabaseKeyManager
import com.spendember.app.core.crypto.SecretFile
import com.spendember.app.data.RoomLedgerStore
import com.spendember.app.data.db.MIGRATIONS
import com.spendember.app.data.db.MoneyDatabase
import com.spendember.app.data.db.SCHEMA_VERSION
import com.spendember.app.data.sqlCipherRawKey
import com.spendember.app.ledger.LedgerSnapshot
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** A picked file, copied to private storage, with only its header read. */
class PickedBackup(val header: BackupHeader, internal val file: File)

/** A backup that was opened, checked and brought up to this version, but has not replaced anything. */
class Restorable(val createdAt: Long, val data: LedgerSnapshot, internal val file: File, internal val key: ByteArray)

/**
 * Makes backups and restores them. Every method blocks or suspends: call off the main thread.
 * Nothing here touches the live ledger except [replace], which only prepares files for the next start.
 */
class BackupService(
    context: Context,
    private val databaseName: String = "spendember.db",
    private val keyManager: DatabaseKeyManager = DatabaseKeyManager(context),
    private val name: String = "backup",
) {
    private val context = context.applicationContext
    private val databaseFile = context.getDatabasePath(databaseName)
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val secret = SecretFile(context, "${name}_keys")
    private val temporary = temporaryFolder(context, name)
    private val lock = Mutex()

    val swap = DatabaseSwap(databaseFile)

    /** When the last backup was saved and read back. Null when there never was one. */
    val lastBackup: Long? get() = lastBackupAt(context, name)

    /** False also when the saved keys can no longer be unlocked. */
    val isSetUp: Boolean get() = keys() != null

    private fun keys() = secret.read()?.let { LockKeys.parse(it) }

    /** Keeps the locking keys made from these, not the passphrase or the code. */
    fun setUp(passphrase: String, code: ByteArray) = secret.write(LockKeys.create(passphrase, code).serialize())

    /** Saves a backup to [target] and reads it back. On a failure the broken file is removed. */
    suspend fun backUp(target: Uri, now: Long = System.currentTimeMillis()) = lock.withLock {
        val payload = fresh("save.db")
        val file = fresh("save.mtbak")
        var saved = false
        try {
            val keys = keys() ?: throw BackupException(BackupException.Problem.NO_KEYS)
            val dataKey = randomBytes(KEY_BYTES)
            val phoneKey = keyManager.databaseKey(databaseFile)
            openSqlCipher(databaseFile, phoneKey, wal = usesWriteAheadLog()).use { it.copyInto(payload, payloadKey(dataKey)) }
            val version = openSqlCipher(payload, payloadKey(dataKey)).use { it.version }
            file.outputStream().use { BackupFormat.write(it, payload, version, now, keys, dataKey) }

            val resolver = context.contentResolver
            (resolver.openOutputStream(target, "wt") ?: throw IOException("Cannot write there")).use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            (resolver.openInputStream(target) ?: throw IOException("Cannot read it back")).use {
                check(BackupFormat.verify(it.buffered(), dataKey).createdAt == now) { "Another file was read back" }
            }
            prefs.edit(commit = true) { putLong(LAST_BACKUP, now) }
            saved = true
        } finally {
            if (!saved) remove(target)
            delete(payload)
            file.delete()
        }
    }

    private fun remove(target: Uri) {
        runCatching {
            if (target.scheme == "file") File(target.path!!).delete()
            else DocumentsContract.deleteDocument(context.contentResolver, target)
        }
    }

    /** Copies the file here and reads its header. */
    suspend fun open(source: Uri): PickedBackup = lock.withLock {
        val file = fresh("pick.mtbak")
        (context.contentResolver.openInputStream(source) ?: throw IOException("Cannot read that file")).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        val header = file.inputStream().use { BackupFormat.readHeader(it) }
        if (header.schemaVersion > SCHEMA_VERSION) throw BackupException(BackupException.Problem.NEWER)
        PickedBackup(header, file)
    }

    /** Unlocks, checks the whole file and reads what is in it, upgrading an older one. */
    suspend fun unlock(picked: PickedBackup, typed: String, isCode: Boolean): Restorable = lock.withLock {
        val dataKey = if (isCode) picked.header.unlockWithCode(typed) else picked.header.unlockWithPassphrase(typed)
        val payload = fresh("restore.db")
        var opened = false
        try {
            picked.file.inputStream().use { input ->
                payload.outputStream().use { BackupFormat.verify(input.buffered(), dataKey, it) }
            }
            val key = payloadKey(dataKey)
            val data = try {
                readAndCheck(payload, key, picked.header.schemaVersion)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is BackupException || e.isOutOfSpace()) throw e
                throw BackupException(BackupException.Problem.DAMAGED, e)
            }
            opened = true
            Restorable(picked.header.createdAt, data, payload, key)
        } finally {
            if (!opened) delete(payload)
        }
    }

    private suspend fun readAndCheck(payload: File, key: ByteArray, expected: Int): LedgerSnapshot {
        // Checked first: Room would fill a database of version 0 with empty tables.
        val version = openSqlCipher(payload, key).use { it.version }
        check(version == expected) { "The database is not of the version the file says" }
        val db = Room.databaseBuilder(context, MoneyDatabase::class.java, payload.absolutePath)
            .openHelperFactory(SupportOpenHelperFactory(sqlCipherRawKey(key)))
            .addMigrations(*MIGRATIONS)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        try {
            val sql = db.openHelper.writableDatabase
            sql.query("PRAGMA integrity_check").use {
                check(it.moveToFirst() && it.getString(0) == "ok") { "Integrity check failed" }
            }
            listOf("PRAGMA cipher_integrity_check", "PRAGMA foreign_key_check").forEach { pragma ->
                sql.query(pragma).use { check(!it.moveToFirst()) { "$pragma failed" } }
            }
            return RoomLedgerStore(db).snapshot.first()
        } finally {
            db.close()
        }
    }

    /**
     * Writes [backup] under this phone's key, ready to take the live database's place at the next start.
     * With [lostKey] the old key and database are kept, and a new key is made beside them.
     * The app must be restarted right after.
     */
    suspend fun replace(backup: Restorable, lostKey: Boolean = false) = lock.withLock {
        if (!lostKey && swap.canGoBack) throw BackupException(BackupException.Problem.UNDECIDED)
        keyManager.discardNewKeys()
        swap.prepare(lostKey)
        val new = if (lostKey) keyManager.newKey() else null
        val phoneKey = new?.second ?: keyManager.databaseKey(databaseFile)
        var staged = false
        try {
            openSqlCipher(backup.file, backup.key).use { it.copyInto(swap.stagedTemporary, phoneKey) }
            check(!File(swap.stagedTemporary.path + "-wal").exists())
            swap.stage(RestoreNote(backup.createdAt, new?.first ?: 0))
            staged = true
        } finally {
            if (!staged) {
                delete(swap.stagedTemporary)
                keyManager.discardNewKeys()
            }
        }
    }

    /** Drops the copies made while looking at a backup. */
    suspend fun discard() = lock.withLock { temporary.deleteRecursively() }

    private fun usesWriteAheadLog() =
        // What Room chooses by itself.
        !context.getSystemService(ActivityManager::class.java).isLowRamDevice

    private fun fresh(file: String): File {
        temporary.mkdirs()
        return File(temporary, file).also { delete(it) }
    }

    private fun delete(database: File) {
        listOf("", "-wal", "-shm", "-journal").forEach { File(database.path + it).delete() }
    }

    companion object {
        private const val LAST_BACKUP = "lastBackup"

        fun lastBackupAt(context: Context, name: String = "backup"): Long? =
            context.getSharedPreferences(name, Context.MODE_PRIVATE).getLong(LAST_BACKUP, 0).takeIf { it > 0 }

        private fun temporaryFolder(context: Context, name: String) = File(context.noBackupFilesDir, "$name-tmp")

        /** Removes what an operation that was cut off left behind. Call at start, before any other. */
        fun cleanUp(context: Context) {
            temporaryFolder(context, "backup").deleteRecursively()
        }
    }
}
