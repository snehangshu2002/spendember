package com.moneytrail.app.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moneytrail.app.core.Money
import com.moneytrail.app.core.crypto.DatabaseKeyLostException
import com.moneytrail.app.core.crypto.DatabaseKeyManager
import com.moneytrail.app.data.db.MoneyDatabase
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.Direction
import com.moneytrail.app.ledger.Due
import com.moneytrail.app.ledger.DueDirection
import com.moneytrail.app.ledger.Entry
import com.moneytrail.app.ledger.LedgerStore
import com.moneytrail.app.ledger.Person
import com.moneytrail.app.ledger.Settlement
import com.moneytrail.app.ledger.Source
import com.moneytrail.app.ledger.Split
import com.moneytrail.app.ledger.SplitType
import java.io.File
import java.security.KeyStore
import java.time.Instant
import java.time.LocalDate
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
