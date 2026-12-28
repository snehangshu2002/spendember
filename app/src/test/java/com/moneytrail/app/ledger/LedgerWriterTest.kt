package com.moneytrail.app.ledger

import com.moneytrail.app.core.Money
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Helpers shared with BalancesTest. Amounts are in whole rupees.

internal val OPENED: Instant = Instant.parse("2026-01-01T00:00:00Z")

internal fun day(number: Int): Instant = OPENED.plus(number.toLong(), ChronoUnit.DAYS)

internal fun rs(value: Long): Money = Money.rupees(value)

internal class TestLedger {
    val store = InMemoryLedgerStore()
    val writer = DefaultLedgerWriter(store, Clock.fixed(day(100), ZoneOffset.UTC))

    suspend fun account(opening: Long, name: String = "Bank", kind: AccountKind = AccountKind.BANK): Long =
        writer.saveAccount(Account(name = name, kind = kind, opening = rs(opening), openingAt = OPENED))

    fun balances() = Balances(store.data)

    fun balanceOf(accountId: Long): Money =
        balances().ofAccount(store.data.accounts.first { it.id == accountId })

    fun spent(): Money = balances().spent(day(-1000), day(1000))
}

/** A null [account] means a friend paid. */
internal fun candidate(
    account: Long?,
    amount: Long,
    direction: Direction,
    vararg splits: CandidateSplit,
    onDay: Int = 1,
    key: String? = null,
) = CandidateEntry(
    account = if (account == null) AccountRef.PaidByPerson else AccountRef.ById(account),
    occurredAt = day(onDay),
    amount = rs(amount),
    direction = direction,
    source = Source.MANUAL,
    splits = splits.toList(),
    idempotencyKey = key,
)

internal fun expense(amount: Long) = CandidateSplit(rs(amount), SplitType.EXPENSE)

internal fun lent(amount: Long, name: String) =
    CandidateSplit(rs(amount), SplitType.LENT, person = PersonRef.New(name))

internal fun borrowed(amount: Long, name: String) =
    CandidateSplit(rs(amount), SplitType.BORROWED, person = PersonRef.New(name))

internal fun repayment(amount: Long, name: String) =
    CandidateSplit(rs(amount), SplitType.REPAYMENT, person = PersonRef.New(name))

internal fun PostResult.id(): Long = (this as PostResult.Posted).entryId

class LedgerWriterTest {
    private val ledger = TestLedger()
    private val writer = ledger.writer

    @Test
    fun splitMismatchRejected() = runTest {
        val bank = ledger.account(1000)

        val result = writer.post(candidate(bank, 500, Direction.OUT, expense(200), expense(200)))

        assertEquals(PostResult.Rejected(LedgerError.SPLITS_DO_NOT_ADD_UP), result)
        assertTrue(ledger.store.data.entries.isEmpty())
        assertTrue(ledger.store.data.splits.isEmpty())
    }

    @Test
    fun partialRepaymentReducesDue() = runTest {
        val bank = ledger.account(1000)
        writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul")))

        writer.post(candidate(bank, 200, Direction.IN, repayment(200, " rahul "), onDay = 2)).id()

        assertEquals(1, ledger.store.data.people.size)
        assertEquals(rs(300), ledger.balances().toReceive)
        assertEquals(rs(700), ledger.balanceOf(bank))
        assertEquals(rs(1000), ledger.balances().afterDues)
        assertEquals(Money.ZERO, ledger.spent())
    }

    @Test
    fun repaymentSettlesOldestFirst() = runTest {
        val bank = ledger.account(1000)
        writer.post(candidate(bank, 300, Direction.OUT, lent(300, "Rahul"), onDay = 2))
        writer.post(candidate(bank, 200, Direction.OUT, lent(200, "Rahul"), onDay = 1))

        writer.post(candidate(bank, 250, Direction.IN, repayment(250, "Rahul"), onDay = 3)).id()

        val remaining = ledger.balances().dues.associate { it.due.original to it.remaining }
        assertEquals(Money.ZERO, remaining[rs(200)])
        assertEquals(rs(250), remaining[rs(300)])
        assertEquals(2, ledger.store.data.settlements.size)
    }

    @Test
    fun overRepaymentRejected() = runTest {
        val bank = ledger.account(1000)
        writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul")))

        val result = writer.post(candidate(bank, 600, Direction.IN, repayment(600, "Rahul")))

        assertEquals(PostResult.Rejected(LedgerError.REPAYMENT_TOO_LARGE), result)
        assertEquals(1, ledger.store.data.entries.size)
        assertEquals(rs(500), ledger.balances().toReceive)
    }

    @Test
    fun twoRepaymentSplitsCannotOverpay() = runTest {
        val bank = ledger.account(1000)
        writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul")))

        val result = writer.post(
            candidate(bank, 600, Direction.IN, repayment(300, "Rahul"), repayment(300, "Rahul")),
        )

        assertEquals(PostResult.Rejected(LedgerError.REPAYMENT_TOO_LARGE), result)
        assertTrue(ledger.store.data.settlements.isEmpty())
        assertEquals(1, ledger.store.data.entries.size)
    }

    @Test
    fun deleteBlockedWhenDueSettled() = runTest {
        val bank = ledger.account(1000)
        val loan = writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul"))).id()
        val back = writer.post(candidate(bank, 200, Direction.IN, repayment(200, "Rahul"))).id()

        assertEquals(LedgerError.DUE_ALREADY_SETTLED, writer.delete(loan))
        assertEquals(2, ledger.balances().liveEntries.size)

        assertNull(writer.delete(back))
        assertNull(writer.delete(loan))
        assertEquals(rs(1000), ledger.balanceOf(bank))
        assertEquals(Money.ZERO, ledger.balances().toReceive)
    }

    @Test
    fun restoreRepaymentBlockedWhenDueAlreadyPaid() = runTest {
        val bank = ledger.account(1000)
        writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul")))
        val first = writer.post(candidate(bank, 500, Direction.IN, repayment(500, "Rahul"))).id()
        assertNull(writer.delete(first))
        writer.post(candidate(bank, 500, Direction.IN, repayment(500, "Rahul"))).id()

        assertEquals(LedgerError.REPAYMENT_TOO_LARGE, writer.restore(first))

        assertEquals(Money.ZERO, ledger.balances().toReceive)
        assertEquals(rs(1000), ledger.balanceOf(bank))
    }

    @Test
    fun restoreRepaymentBlockedWhenDueWasReplaced() = runTest {
        val bank = ledger.account(1000)
        val loan = writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul"))).id()
        val back = writer.post(candidate(bank, 200, Direction.IN, repayment(200, "Rahul"))).id()
        assertNull(writer.delete(back))
        writer.edit(loan, candidate(bank, 500, Direction.OUT, expense(500))).id()

        assertEquals(LedgerError.DUE_NOT_FOUND, writer.restore(back))
        assertEquals(rs(500), ledger.balanceOf(bank))
    }

    @Test
    fun editKeepsIdAndRecalculatesDues() = runTest {
        val bank = ledger.account(1000)
        val id = writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul"), key = "k1")).id()
        val before = ledger.store.data.entries.single()

        val result = writer.edit(
            id,
            candidate(bank, 800, Direction.OUT, expense(200), lent(600, "Rahul"), onDay = 2),
        )

        assertEquals(PostResult.Posted(id), result)
        val after = ledger.store.data.entries.single()
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(before.source, after.source)
        assertEquals("k1", after.idempotencyKey)
        assertEquals(rs(800), after.amount)
        assertEquals(rs(600), ledger.balances().toReceive)
        assertEquals(rs(200), ledger.balanceOf(bank))
        assertEquals(rs(200), ledger.spent())
        assertEquals(1, ledger.store.data.dues.size)
    }

    @Test
    fun settledDueAllowsOnlyEditsThatKeepSplits() = runTest {
        val bank = ledger.account(1000)
        val id = writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul"))).id()
        writer.post(candidate(bank, 200, Direction.IN, repayment(200, "Rahul"))).id()
        val splits = ledger.store.data.splits

        val changed = writer.edit(id, candidate(bank, 400, Direction.OUT, lent(400, "Rahul")))
        assertEquals(PostResult.Rejected(LedgerError.DUE_ALREADY_SETTLED), changed)

        val renamed = candidate(bank, 500, Direction.OUT, lent(500, "Rahul")).copy(note = "Movie")
        assertEquals(PostResult.Posted(id), writer.edit(id, renamed))
        assertEquals(splits, ledger.store.data.splits)
        assertEquals(rs(300), ledger.balances().toReceive)
    }

    @Test
    fun duplicateKeySavesOnce() = runTest {
        val bank = ledger.account(1000)
        val entry = candidate(bank, 100, Direction.OUT, expense(100), key = "tap-1")
        val id = writer.post(entry).id()

        assertEquals(PostResult.Duplicate(id), writer.post(entry))
        assertNull(writer.delete(id))
        assertEquals(PostResult.Duplicate(id), writer.post(entry))
        assertEquals(1, ledger.store.data.entries.size)
    }

    @Test
    fun rejectedEntryCreatesNoPerson() = runTest {
        val bank = ledger.account(1000)

        val mismatch = writer.post(candidate(bank, 500, Direction.OUT, lent(400, "Rahul")))
        val nothingDue = writer.post(
            candidate(bank, 500, Direction.IN, borrowed(200, "Amit"), repayment(300, "Sima")),
        )

        assertEquals(PostResult.Rejected(LedgerError.SPLITS_DO_NOT_ADD_UP), mismatch)
        assertEquals(PostResult.Rejected(LedgerError.REPAYMENT_TOO_LARGE), nothingDue)
        assertTrue(ledger.store.data.people.isEmpty())
        assertTrue(ledger.store.data.entries.isEmpty())
    }

    @Test
    fun failureInsideTransactionWritesNothing() = runTest {
        val bank = ledger.account(1000)
        val before = ledger.store.data
        ledger.store.failOnInsertDue = true

        val outcome = runCatching { writer.post(candidate(bank, 500, Direction.OUT, lent(500, "Rahul"))) }

        assertTrue(outcome.exceptionOrNull() is IllegalStateException)
        assertEquals(before, ledger.store.data)
    }

    @Test
    fun countCashRecordsDifference() = runTest {
        val cash = ledger.account(1000, "Cash", AccountKind.CASH)
        writer.post(candidate(cash, 200, Direction.OUT, expense(200), onDay = 1))
        writer.post(candidate(cash, 100, Direction.OUT, expense(100), onDay = 5))

        // On day 2 there should be 800. The day 5 expense has not happened yet.
        assertEquals(rs(-50), writer.countCash(cash, rs(750), day(2)))

        val missing = ledger.store.data.entries.single { it.payee == "Unexplained cash" }
        assertEquals(rs(50), missing.amount)
        assertEquals(Direction.OUT, missing.direction)
        assertEquals(rs(650), ledger.balanceOf(cash))
        assertEquals(listOf(missing.id), ledger.balances().unclear.map { it.id })

        assertEquals(rs(150), writer.countCash(cash, rs(800), day(6)))
        assertEquals(rs(800), ledger.balanceOf(cash))

        assertEquals(Money.ZERO, writer.countCash(cash, rs(800), day(7)))
        assertEquals(4, ledger.store.data.entries.size)
        assertEquals(3, ledger.store.balanceChecks.size)
    }

    @Test
    fun unconfirmedVoiceRejected() = runTest {
        val bank = ledger.account(1000)
        val spoken = candidate(bank, 100, Direction.OUT, expense(100)).copy(source = Source.VOICE)

        assertEquals(PostResult.Rejected(LedgerError.NOT_CONFIRMED), writer.post(spoken))
        assertTrue(ledger.store.data.entries.isEmpty())

        writer.post(spoken.copy(userConfirmed = true)).id()
        assertEquals(rs(900), ledger.balanceOf(bank))
    }
}
