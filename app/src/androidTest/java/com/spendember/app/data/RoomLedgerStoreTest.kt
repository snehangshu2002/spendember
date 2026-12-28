package com.spendember.app.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spendember.app.core.Money
import com.spendember.app.core.crypto.DatabaseKeyLostException
import com.spendember.app.core.crypto.DatabaseKeyManager
import com.spendember.app.data.db.MoneyDatabase
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKey
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.BatchRequest
import com.spendember.app.ledger.BatchResult
import com.spendember.app.ledger.DefaultLedgerWriter
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Due
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.ImportBatch
import com.spendember.app.ledger.ImportItem
import com.spendember.app.ledger.ItemState
import com.spendember.app.ledger.LedgerError
import com.spendember.app.ledger.LedgerStore
import com.spendember.app.ledger.MatchedBy
import com.spendember.app.ledger.Person
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.RowDecision
import com.spendember.app.ledger.Settlement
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
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val DB = "store-test.db"
private const val KEY_FILE = "store-test.key"
private const val ALIAS = "store_test_key"
private const val OTHER_KEY_FILE = "store-test-other.key"
private const val OTHER_ALIAS = "store_test_other_key"

@RunWith(AndroidJUnit4::class)
class RoomLedgerStoreTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val opened = mutableListOf<MoneyDatabase>()
    private val at: Instant = Instant.ofEpochMilli(1_750_000_000_000)

    private val databaseFile get() = context.getDatabasePath(DB)
    private val keyFile get() = File(context.noBackupFilesDir, KEY_FILE)

    @Before
    fun setUp() = clean()

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        clean()
    }

    private fun clean() {
        context.deleteDatabase(DB)
        listOf(KEY_FILE, OTHER_KEY_FILE).forEach { File(context.noBackupFilesDir, it).delete() }
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        listOf(ALIAS, OTHER_ALIAS).forEach { keyStore.deleteEntry(it) }
    }

    private fun open(keyFileName: String = KEY_FILE, alias: String = ALIAS): MoneyDatabase =
        DatabaseFactory(context, DB, DatabaseKeyManager(context, keyFileName, alias)).open()
            .also { opened += it }

    private fun newEntry(
        accountId: Long,
        amount: Money,
        key: String? = null,
        direction: Direction = Direction.OUT,
    ) =
        Entry(
            accountId = accountId,
            occurredAt = at,
            amount = amount,
            direction = direction,
            source = Source.MANUAL,
            createdAt = at,
            updatedAt = at,
            idempotencyKey = key,
        )

    private suspend fun LedgerStore.addBank(): Long = insertAccount(
        Account(name = "Bank", kind = AccountKind.BANK, opening = Money.rupees(20_000), openingAt = at),
    )

    /** A 10,000 rent payment for five: my 2,000 and four dues of 2,000. Returns the entry id. */
    private suspend fun LedgerStore.addRent(): Long = transaction {
        val bank = addBank()
        val entryId = insertEntry(newEntry(bank, Money.rupees(10_000), "rent"))
        insertSplit(Split(entryId = entryId, amount = Money.rupees(2_000), type = SplitType.EXPENSE))
        listOf("Amit", "Rahul", "Sumit", "Priya").forEach { name ->
            val person = insertPerson(Person(name = name))
            val split = insertSplit(
                Split(entryId = entryId, amount = Money.rupees(2_000), type = SplitType.LENT, personId = person),
            )
            insertDue(
                Due(
                    personId = person,
                    direction = DueDirection.TO_RECEIVE,
                    original = Money.rupees(2_000),
                    expectedOn = LocalDate.of(2027, 1, 5),
                    originSplitId = split,
                ),
            )
        }
        entryId
    }

    @Test
    fun rentSplitSurvivesReopen() = runBlocking {
        val first = open()
        RoomLedgerStore(first).addRent()
        val before = RoomLedgerStore(first).snapshot.first()
        first.close()

        val after = RoomLedgerStore(open()).snapshot.first()

        assertEquals(before, after)
        val balances = Balances(after)
        assertEquals(Money.rupees(10_000), balances.availableNow)
        assertEquals(Money.rupees(8_000), balances.toReceive)
        assertEquals(Money.rupees(2_000), balances.spent(at, at.plusSeconds(1)))
        assertEquals(LocalDate.of(2027, 1, 5), after.dues.first().expectedOn)
    }

    @Test
    fun throwingTransactionChangesNothing() = runBlocking {
        val store = RoomLedgerStore(open())

        val result = runCatching {
            store.transaction<Unit> {
                store.addRent()
                throw IllegalStateException("stop")
            }
        }

        assertTrue(result.exceptionOrNull() is IllegalStateException)
        val snapshot = store.snapshot.first()
        assertTrue(snapshot.accounts.isEmpty())
        assertTrue(snapshot.entries.isEmpty())
        assertTrue(snapshot.splits.isEmpty())
        assertTrue(snapshot.people.isEmpty())
        assertTrue(snapshot.dues.isEmpty())
    }

    @Test
    fun idempotencyKeyIsUnique() = runBlocking {
        val store = RoomLedgerStore(open())
        val bank = store.addBank()
        val id = store.insertEntry(newEntry(bank, Money.rupees(10), "same"))

        assertTrue(runCatching { store.insertEntry(newEntry(bank, Money.rupees(20), "same")) }.isFailure)
        assertEquals(id, store.entryByKey("same")?.id)

        // Entries without a key never collide.
        store.insertEntry(newEntry(bank, Money.rupees(30)))
        store.insertEntry(newEntry(bank, Money.rupees(30)))
        assertEquals(3, store.entriesOfAccount(bank).size)
    }

    @Test
    fun foreignKeysAreEnforced() = runBlocking {
        val store = RoomLedgerStore(open())

        val result = runCatching {
            store.insertSplit(Split(entryId = 999, amount = Money.rupees(1), type = SplitType.EXPENSE))
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun deleteSplitsRemovesDuesAndSettlements() = runBlocking {
        val store = RoomLedgerStore(open())
        val rent = store.addRent()
        val due = store.duesFromEntry(rent).first()
        val bank = store.entry(rent)!!.accountId!!
        val repayment = store.insertEntry(newEntry(bank, Money.rupees(500), direction = Direction.IN))
        val split = store.insertSplit(
            Split(entryId = repayment, amount = Money.rupees(500), type = SplitType.REPAYMENT, personId = due.personId),
        )
        store.insertSettlement(Settlement(dueId = due.id, repaymentSplitId = split, amount = Money.rupees(500)))

        store.deleteSplitsOf(rent)

        assertTrue(store.splitsOf(rent).isEmpty())
        assertTrue(store.duesOf(due.personId).isEmpty())
        assertTrue(store.settlementsFromEntry(repayment).isEmpty())
        assertEquals(1, store.splitsOf(repayment).size)
    }

    @Test
    fun snapshotNeverShowsHalfATransaction() = runBlocking {
        val store = RoomLedgerStore(open())
        val bank = store.addBank()
        val writes = 20

        val last = async {
            store.snapshot
                .onEach { snapshot ->
                    assertEquals(
                        snapshot.entries.map { it.id to it.amount },
                        snapshot.splits.map { it.entryId to it.amount },
                    )
                }
                .first { it.entries.size == writes }
        }
        repeat(writes) {
            store.transaction<Unit> {
                val id = store.insertEntry(newEntry(bank, Money.rupees(it + 1L)))
                delay(5)
                store.insertSplit(Split(entryId = id, amount = Money.rupees(it + 1L), type = SplitType.EXPENSE))
            }
        }

        assertEquals(writes, withTimeout(10_000) { last.await() }.splits.size)
    }

    private fun row(number: Int, rupees: Long) =
        StatementRow(number, LocalDate.of(2025, 6, 15), Money.rupees(rupees), Direction.OUT)

    @Test
    fun aBatchIsSavedWholeOrNotAtAll() = runBlocking {
        val store = RoomLedgerStore(open())
        val writer = DefaultLedgerWriter(store, Clock.fixed(at, ZoneOffset.UTC)) { ZoneOffset.UTC }
        val bank = store.addBank()
        val typed = store.transaction {
            store.insertEntry(newEntry(bank, Money.rupees(50))).also {
                store.insertSplit(Split(entryId = it, amount = Money.rupees(50), type = SplitType.EXPENSE))
            }
        }
        val rows = listOf(row(1, 20), row(2, 50), row(3, 50))
        fun join() = RowDecision.Join(typed, MatchedBy.AMOUNT)

        val twice = writer.saveBatch(
            BatchRequest("h", bank, rows),
            mapOf(1 to RowDecision.SaveNew, 2 to join(), 3 to join()),
        )

        assertEquals(BatchResult.Rejected(LedgerError.ENTRY_ALREADY_LINKED, 3), twice)
        val nothing = store.snapshot.first()
        assertTrue(nothing.importBatches.isEmpty())
        assertTrue(nothing.importItems.isEmpty())
        assertEquals(1, nothing.entries.size)

        val saved = writer.saveBatch(
            BatchRequest("h", bank, rows),
            mapOf(1 to RowDecision.SaveNew, 2 to join(), 3 to RowDecision.SaveNew),
        )
        assertTrue(saved is BatchResult.Saved)
        assertEquals(3, store.snapshot.first().entries.size)
        assertTrue(writer.undoJoin(typed) is PostResult.Posted)
        assertEquals(4, store.snapshot.first().entries.size)
    }

    @Test
    fun importKeysAndLinksAreUnique() = runBlocking {
        val store = RoomLedgerStore(open())
        val bank = store.addBank()
        val entry = store.insertEntry(newEntry(bank, Money.rupees(10)))
        val day = LocalDate.of(2025, 6, 15)
        val batch = ImportBatch(fileHash = "h", accountId = bank, firstOn = day, lastOn = day, createdAt = at)
        val id = store.insertImportBatch(batch)
        fun item(row: Int, entryId: Long?) = ImportItem(
            batchId = id, rowNo = row, fingerprint = "f$row", date = day, amount = Money.rupees(10),
            direction = Direction.OUT, state = ItemState.SAVED, entryId = entryId,
        )
        store.insertImportItem(item(1, entry))

        assertTrue(runCatching { store.insertImportBatch(batch) }.isFailure)
        assertTrue(runCatching { store.insertImportItem(item(1, null)) }.isFailure)
        assertTrue(runCatching { store.insertImportItem(item(2, entry)) }.isFailure)
        assertTrue(runCatching { store.insertImportItem(item(2, 999)) }.isFailure)
        // Rows without an entry never collide.
        store.insertImportItem(item(3, null))
        store.insertImportItem(item(4, null))

        store.insertAccountKey(AccountKey(bank, "1234"))
        store.insertAccountKey(AccountKey(bank, "1234"))
        assertEquals(1, store.snapshot.first().accountKeys.size)
    }

    @Test
    fun databaseFileIsEncrypted() = runBlocking {
        val db = open()
        RoomLedgerStore(db).addRent()
        db.close()

        val header = databaseFile.inputStream().use { input -> ByteArray(15).also { input.read(it) } }

        assertTrue(databaseFile.length() > 0)
        assertFalse(String(header, Charsets.US_ASCII) == "SQLite format 3")
    }

    @Test
    fun wrongKeyCannotOpenAndLosesNothing() = runBlocking {
        val db = open()
        val rent = RoomLedgerStore(db).addRent()
        db.close()
        // A second key, made while no database of that name exists.
        DatabaseKeyManager(context, OTHER_KEY_FILE, OTHER_ALIAS)
            .databaseKey(context.getDatabasePath("store-test-absent.db"))

        val wrong = open(OTHER_KEY_FILE, OTHER_ALIAS)
        assertTrue(runCatching { RoomLedgerStore(wrong).entry(rent) }.isFailure)
        wrong.close()

        assertNotNull(RoomLedgerStore(open()).entry(rent))
    }

    @Test
    fun lostKeyThrowsAndLeavesTheDatabaseAlone() = runBlocking {
        val db = open()
        RoomLedgerStore(db).addRent()
        db.close()
        val before = databaseFile.readBytes()
        assertTrue(keyFile.delete())

        val result = runCatching { open() }

        assertTrue(result.exceptionOrNull() is DatabaseKeyLostException)
        assertArrayEquals(before, databaseFile.readBytes())
        assertFalse(keyFile.exists())
    }

    @Test
    fun categoriesAreSeededOnce() = runBlocking {
        val first = open()
        val seeded = RoomLedgerStore(first).snapshot.first().categories
        first.close()

        val reopened = RoomLedgerStore(open()).snapshot.first().categories

        assertEquals(10, seeded.size)
        assertEquals(seeded, reopened)
    }
}
