package com.spendember.app.backup

import android.database.sqlite.SQLiteFullException
import android.system.ErrnoException
import android.system.OsConstants
import com.spendember.app.data.sqlCipherRawKey
import java.io.File
import net.zetetic.database.sqlcipher.SQLiteDatabase

/**
 * A connection of its own to one database file, apart from Room's. [wal] must match how the file is used,
 * because opening it otherwise would change its journal mode.
 */
internal fun openSqlCipher(file: File, key: ByteArray, wal: Boolean = false): SQLiteDatabase {
    System.loadLibrary("sqlcipher")
    check(file.exists()) { "No database to open" }
    val flags = SQLiteDatabase.OPEN_READWRITE or if (wal) SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING else 0
    // The library's own handler deletes a database it cannot read. This one must never do that.
    return SQLiteDatabase.openDatabase(file.absolutePath, sqlCipherRawKey(key), null, flags, { _, _ -> }, null)
}

/** Copies everything committed, also what is still in the -wal file, into a new database under [key]. */
internal fun SQLiteDatabase.copyInto(target: File, key: ByteArray) {
    target.delete()
    // Attached databases are opened like this one, which may not create files.
    check(target.createNewFile())
    // One transaction, which also keeps every statement on the same connection.
    beginTransactionNonExclusive()
    try {
        val version = version
        // rawExecSQL, because execSQL turns the write-ahead log off when it sees ATTACH.
        rawExecSQL("ATTACH DATABASE ? AS copy KEY ?", target.absolutePath, String(sqlCipherRawKey(key)))
        rawQuery("SELECT sqlcipher_export('copy')", null).use { it.moveToFirst() }
        // The export leaves this out, and Room would take the copy for a new database.
        rawExecSQL("PRAGMA copy.user_version = $version")
        setTransactionSuccessful()
    } finally {
        endTransaction()
    }
    // Closing the connection detaches the copy.
}

internal fun Throwable.isOutOfSpace(): Boolean = generateSequence(this) { it.cause }.take(10).any {
    it is SQLiteFullException ||
        (it is ErrnoException && it.errno == OsConstants.ENOSPC) ||
        it.message.orEmpty().let { text -> "ENOSPC" in text || "disk is full" in text }
}
