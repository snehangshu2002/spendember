package com.spendember.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.spendember.app.core.crypto.DatabaseKeyManager
import com.spendember.app.data.db.MIGRATIONS
import com.spendember.app.data.db.MoneyDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/** Opens the encrypted database. The file itself is opened by the first query, off the main thread. */
class DatabaseFactory(
    private val context: Context,
    private val databaseName: String = "spendember.db",
    private val keyManager: DatabaseKeyManager = DatabaseKeyManager(context),
) {
    /** Throws DatabaseKeyLostException if the database exists but its key cannot be read. */
    fun open(): MoneyDatabase {
        System.loadLibrary("sqlcipher")
        val databaseFile = context.getDatabasePath(databaseName)
        val key = keyManager.databaseKey(databaseFile)
        val passphrase = rawKey(key)
        key.fill(0)
        // The factory keeps this array to reopen the database, so it must not be cleared.
        return Room.databaseBuilder(context, MoneyDatabase::class.java, databaseFile.absolutePath)
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .addMigrations(*MIGRATIONS)
            .addCallback(Setup)
            .build()
    }

    /** SQLCipher uses x'<64 hex digits>' as the key itself, without slow passphrase stretching. */
    private fun rawKey(key: ByteArray): ByteArray {
        val digits = "0123456789abcdef"
        val raw = ByteArray(key.size * 2 + 3)
        raw[0] = 'x'.code.toByte()
        raw[1] = '\''.code.toByte()
        key.forEachIndexed { i, byte ->
            val value = byte.toInt() and 0xff
            raw[2 + i * 2] = digits[value shr 4].code.toByte()
            raw[3 + i * 2] = digits[value and 0x0f].code.toByte()
        }
        raw[raw.lastIndex] = '\''.code.toByte()
        return raw
    }

    private object Setup : RoomDatabase.Callback() {
        private val categories = listOf(
            "Food" to "🍽️",
            "Groceries" to "🛒",
            "Transport" to "🚌",
            "Rent" to "🏠",
            "Shopping" to "🛍️",
            "Bills" to "🧾",
            "Health" to "💊",
            "Phone instalment" to "📱",
            "Entertainment" to "🎬",
            "Other" to "📦",
        )

        // Runs once, in the same transaction that creates the tables.
        override fun onCreate(db: SupportSQLiteDatabase) {
            categories.forEach { (name, icon) ->
                db.execSQL("INSERT INTO category (name, icon) VALUES (?, ?)", arrayOf<Any>(name, icon))
            }
        }

        override fun onOpen(db: SupportSQLiteDatabase) {
            db.setForeignKeyConstraintsEnabled(true)
        }
    }
}
