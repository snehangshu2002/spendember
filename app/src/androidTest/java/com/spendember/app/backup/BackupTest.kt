package com.spendember.app.backup

import android.content.Context
import android.net.Uri
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spendember.app.core.Money
import com.spendember.app.core.crypto.DatabaseKeyLostException
import com.spendember.app.core.crypto.DatabaseKeyManager
import com.spendember.app.core.crypto.SecretFile
import com.spendember.app.data.DatabaseFactory
import com.spendember.app.data.RoomLedgerStore
import com.spendember.app.data.db.MoneyDatabase
import com.spendember.app.data.db.SCHEMA_VERSION
import com.spendember.app.data.sqlCipherRawKey
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.AccountRef
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.BatchRequest
import com.spendember.app.ledger.BatchResult
import com.spendember.app.ledger.CandidateEntry
import com.spendember.app.ledger.CandidateSplit
import com.spendember.app.ledger.DefaultLedgerWriter
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Due
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.MatchedBy
import com.spendember.app.ledger.PayeeRule
import com.spendember.app.ledger.Person
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.RowDecision
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import com.spendember.app.ledger.StatementRow
import java.io.File
import java.security.KeyStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PASSPHRASE = "a test passphrase"
private const val OLD_SCHEMA_DB = "backup-test-old-schema.db"
private val DATA_KEY = ByteArray(32) { (it + 5).toByte() }

/** One phone of the test, with names of its own, so that the app's real files are never touched. */
private class Phone(val database: String, val keyFile: String, val alias: String, val name: String)

private val SOURCE = Phone("backup-test.db", "backup-test.key", "backup_test_key", "backup-test")
private val TARGET = Phone("backup-test-other.db", "backup-test-other.key", "backup_test_other_key", "backup-test-other")

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    init {
        System.loadLibrary("sqlcipher")
    }

    /** Makes databases of older versions, encrypted as the one inside a backup is. */
    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation,
        MoneyDatabase::class.java,
        emptyList(),
        SupportOpenHelperFactory(sqlCipherRawKey(payloadKey(DATA_KEY))),
    )

    private val opened = mutableListOf<MoneyDatabase>()
    private val at: Instant = Instant.ofEpochMilli(1_750_000_000_000)
    private val backupFile get() = File(context.cacheDir, "backup-test.mtbak")
    private val code = SpareCode.create()

    @Before
    fun setUp() = clean()

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        clean()
    }

    private fun clean() {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        listOf(SOURCE, TARGET).forEach { phone ->
            val database = context.getDatabasePath(phone.database)
            database.parentFile?.listFiles()?.filter { it.name.startsWith("${phone.database}.") }?.forEach { it.delete() }
            context.deleteDatabase(phone.database)
            context.noBackupFilesDir.listFiles()?.filter { it.name.startsWith(phone.keyFile) }?.forEach { it.delete() }
            keyStore.deleteEntry(phone.alias)
            keyStore.deleteEntry("${phone.alias}_2")
            SecretFile(context, "${phone.name}_keys").delete()
            context.deleteSharedPreferences(phone.name)
            File(context.noBackupFilesDir, "${phone.name}-tmp").deleteRecursively()
        }
        context.deleteDatabase(OLD_SCHEMA_DB)
        backupFile.delete()
    }

    private fun keys(phone: Phone) = DatabaseKeyManager(context, phone.keyFile, phone.alias)

    private fun service(phone: Phone) = BackupService(context, phone.database, keys(phone), phone.name)

    private fun open(phone: Phone): MoneyDatabase =
        DatabaseFactory(context, phone.database, keys(phone)).open().also { opened += it }

    private suspend fun snapshot(db: MoneyDatabase) = RoomLedgerStore(db).snapshot.first()

    /** An account, a payment with a due, and a budget. */
    private suspend fun fill(db: MoneyDatabase, opening: Int) {
        val store = RoomLedgerStore(db)
        // One of the categories the app made. Read before the transaction, which the snapshot would wait for.
        val category = store.snapshot.first().categories.first().id
        store.transaction {
            val bank = store.insertAccount(
                Account(name = "Bank", kind = AccountKind.BANK, opening = Money.rupees(opening.toLong()), openingAt = at),
            )
            val entry = store.insertEntry(
                Entry(
                    accountId = bank, occurredAt = at, amount = Money.rupees(500), direction = Direction.OUT,
                    source = Source.MANUAL, createdAt = at, updatedAt = at,
                ),
            )
            val person = store.insertPerson(Person(name = "Amit"))
            val split = store.insertSplit(
                Split(entryId = entry, amount = Money.rupees(500), type = SplitType.LENT, personId = person),
            )
            store.insertDue(
                Due(
                    personId = person, direction = DueDirection.TO_RECEIVE, original = Money.rupees(500),
                    expectedOn = LocalDate.of(2027, 1, 5), originSplitId = split,
                ),
            )
            store.putBudget(category, Money.rupees(3_000))
        }
        fillImports(store)
    }

    /** Something in every table that importing uses, with a join, a correction and an undo. */
    private suspend fun fillImports(store: RoomLedgerStore) {
        val writer = DefaultLedgerWriter(store, Clock.fixed(at, ZoneOffset.UTC)) { ZoneOffset.UTC }
        val bank = store.snapshot.first().accounts.first().id
        val day = at.atZone(ZoneOffset.UTC).toLocalDate()
        fun row(number: Int, rupees: Long, payee: String) =
            StatementRow(number, day, Money.rupees(rupees), Direction.OUT, payee, "R$number")
        suspend fun typed(rupees: Long): Long {
            val result = writer.post(
                CandidateEntry(
                    account = AccountRef.ById(bank), occurredAt = at, amount = Money.rupees(rupees),
                    direction = Direction.OUT, source = Source.MANUAL,
                    splits = listOf(CandidateSplit(Money.rupees(rupees), SplitType.EXPENSE, note = "a\tnote")),
                ),
            )
            return (result as PostResult.Posted).entryId
        }

        writer.saveAccountKey(bank, "1234")
        writer.savePayeeRule(PayeeRule(payee = "Tea Stall", type = SplitType.EXPENSE))
        writer.saveStatementLayout("date,amount", "0,1")
        val joined = typed(70)
        val corrected = typed(80)
        val result = writer.saveBatch(
            BatchRequest("hash", bank, listOf(row(1, 20, "Tea Stall"), row(2, 70, "Shop"), row(3, 90, "Mart"))),
            mapOf(
                1 to RowDecision.SaveNew,
                2 to RowDecision.Join(joined, MatchedBy.AMOUNT),
                3 to RowDecision.Correct(corrected),
            ),
        )
        check(result is BatchResult.Saved) { "$result" }
        check(writer.undoJoin(joined) is PostResult.Posted)
    }

    /** A backup of [SOURCE], made while its database is open, so that what was written is still in the -wal file. */
    private suspend fun makeBackup(): LedgerSnapshot {
        val db = open(SOURCE)
        fill(db, 20_000)
        val data = snapshot(db)
        assertTrue(File(context.getDatabasePath(SOURCE.database).path + "-wal").length() > 0)
        val service = service(SOURCE)
        service.setUp(PASSPHRASE, code)
        service.backUp(Uri.fromFile(backupFile))
        assertTrue(service.lastBackup != null)
        // The app's own connection still works and still uses the write-ahead log.
        assertEquals(data, snapshot(db))
        db.openHelper.writableDatabase.query("PRAGMA journal_mode").use {
            it.moveToFirst()
            assertEquals("wal", it.getString(0))
        }
        db.close()
        return data
    }

    private suspend fun restore(lostKey: Boolean = false, typed: String = PASSPHRASE, isCode: Boolean = false) {
        val service = service(TARGET)
        val restorable = service.unlock(service.open(Uri.fromFile(backupFile)), typed, isCode)
        service.replace(restorable, lostKey)
    }

    private fun assertSame(expected: LedgerSnapshot, actual: LedgerSnapshot) {
        assertEquals(expected, actual)
        val before = Balances(expected)
        val after = Balances(actual)
        assertEquals(before.availableNow, after.availableNow)
        assertEquals(before.dues, after.dues)
        assertEquals(expected.budgets, actual.budgets)
    }

    private fun startsLikeSqlite(file: File) =
        String(file.inputStream().use { input -> ByteArray(15).also { input.read(it) } }, Charsets.US_ASCII) ==
            "SQLite format 3"

    @Test
    fun restoresUnderAnotherPhonesKeyAndCanGoBack() = runBlocking {
        val data = makeBackup()
        val first = open(TARGET)
        fill(first, 1)
        val mine = snapshot(first)
        first.close()

        restore(typed = SpareCode.format(code).lowercase(), isCode = true)
        val restored = open(TARGET)

        assertSame(data, snapshot(restored))
        with(snapshot(restored)) {
            assertEquals(1, accountKeys.size)
            assertEquals(1, importBatches.size)
            assertEquals(3, importItems.size)
            assertEquals(1, payeeRules.size)
            assertEquals(1, statementLayouts.size)
            assertEquals(1, refusedMatches.size)
        }
        assertFalse(startsLikeSqlite(context.getDatabasePath(TARGET.database)))
        restored.close()

        val swap = service(TARGET).swap
        assertTrue(swap.canGoBack)
        swap.requestGoBack()
        assertSame(mine, snapshot(open(TARGET)))
    }

    @Test
    fun olderDatabasesAreUpgraded() = runBlocking {
        for (version in 1..3) {
            context.deleteDatabase(OLD_SCHEMA_DB)
            helper.createDatabase(OLD_SCHEMA_DB, version).use { db ->
                db.execSQL("INSERT INTO category (id, name, icon) VALUES (1, 'Food', '')")
                db.execSQL("INSERT INTO account (id, name, kind, openingPaise, openingAt) VALUES (1, 'Cash', 'CASH', 5000, 0)")
                db.execSQL(
                    "INSERT INTO entry (id, accountId, occurredAt, amountPaise, direction, source, createdAt, updatedAt) " +
                        "VALUES (1, 1, 10, 2000, 'OUT', 'MANUAL', 10, 10)",
                )
                db.execSQL("INSERT INTO split (id, entryId, amountPaise, type, categoryId) VALUES (1, 1, 2000, 'EXPENSE', 1)")
            }
            write(version, context.getDatabasePath(OLD_SCHEMA_DB))
            open(TARGET).also { snapshot(it) }.close()

            restore()
            val db = open(TARGET)

            assertEquals(Money(3000), Balances(snapshot(db)).availableNow)
            assertEquals(SCHEMA_VERSION, db.openHelper.readableDatabase.version)
            db.close()
            service(TARGET).swap.keep()
        }
    }

    /** A backup file around [database], which is encrypted with the key that belongs to [DATA_KEY]. */
    private fun write(schemaVersion: Int, database: File) {
        backupFile.outputStream().use {
            BackupFormat.write(it, database, schemaVersion, 1L, LockKeys.create(PASSPHRASE, code), DATA_KEY)
        }
    }

    @Test
    fun aBadFileOrSecretLeavesTheLedgerAlone() = runBlocking {
        makeBackup()
        val good = backupFile.readBytes()
        val db = open(TARGET)
        fill(db, 7)
        val mine = snapshot(db)
        db.close()
        val live = context.getDatabasePath(TARGET.database)
        val bytes = live.readBytes()

        suspend fun refused(expected: BackupException.Problem, typed: String = PASSPHRASE) {
            val problem = runCatching { restore(typed = typed) }.exceptionOrNull()
            assertEquals(expected, (problem as BackupException).problem)
            assertArrayEquals(bytes, live.readBytes())
            assertFalse(File(live.path + ".restore").exists())
        }

        refused(BackupException.Problem.WRONG_SECRET, "not the passphrase")
        backupFile.writeBytes(good.copyOf(good.size - 100))
        refused(BackupException.Problem.CUT_OFF)
        backupFile.writeBytes(good.clone().also { it[good.size / 2] = (it[good.size / 2] + 1).toByte() })
        refused(BackupException.Problem.DAMAGED)
        write(SCHEMA_VERSION + 1, live)
        refused(BackupException.Problem.NEWER)

        assertSame(mine, snapshot(open(TARGET)))
    }

    @Test
    fun aLostKeyRestoreKeepsTheOldKeyAndDatabase() = runBlocking {
        val data = makeBackup()
        open(TARGET).also { fill(it, 7) }.close()
        val live = context.getDatabasePath(TARGET.database)
        val oldDatabase = live.readBytes()
        val oldKeyFile = File(context.noBackupFilesDir, TARGET.keyFile)
        val oldKey = oldKeyFile.readBytes()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.deleteEntry(TARGET.alias)
        assertTrue(runCatching { open(TARGET) }.exceptionOrNull() is DatabaseKeyLostException)

        restore(lostKey = true)
        val restored = open(TARGET)

        assertSame(data, snapshot(restored))
        assertArrayEquals(oldKey, oldKeyFile.readBytes())
        assertTrue(File(context.noBackupFilesDir, "${TARGET.keyFile}.2").exists())
        val swap = service(TARGET).swap
        assertArrayEquals(oldDatabase, swap.lost(2).readBytes())
        assertFalse(swap.canGoBack)
        swap.keep()
        assertTrue(swap.lost(2).exists())
    }
}
