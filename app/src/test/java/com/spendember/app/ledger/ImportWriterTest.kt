package com.spendember.app.ledger

import com.spendember.app.core.Money
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportWriterTest {
    private val store = InMemoryLedgerStore()
    private val writer = DefaultLedgerWriter(store, Clock.fixed(day(100), ZoneOffset.UTC)) { ZoneOffset.UTC }
    private var files = 0

    private suspend fun account(name: String = "Bank", opening: Long = 1000): Long =
        writer.saveAccount(Account(name = name, kind = AccountKind.BANK, opening = rs(opening), openingAt = OPENED))

    private fun balance(account: Long): Money =
        Balances(store.data).ofAccount(store.data.accounts.first { it.id == account })

    private fun noon(number: Int): Instant = on(number).atTime(12, 0).toInstant(ZoneOffset.UTC)

    private fun entry(id: Long) = store.data.entries.single { it.id == id }
    private fun splits(id: Long) = store.data.splits.filter { it.entryId == id }.sortedBy { it.id }
    private fun item(row: Int = 1) = store.data.importItems.last { it.rowNo == row }
    private fun dues() = Balances(store.data).dues

    private suspend fun import(
        account: Long,
        vararg rows: Pair<StatementRow, RowDecision>,
        hash: String = "file${++files}",
    ): BatchResult = writer.saveBatch(
        BatchRequest(hash, account, rows.map { it.first }),
        rows.associate { it.first.rowNo to it.second },
    )

    private suspend fun saved(account: Long, vararg rows: Pair<StatementRow, RowDecision>) =
        assertTrue(import(account, *rows) is BatchResult.Saved)

    private fun join(id: Long) = RowDecision.Join(id, MatchedBy.AMOUNT)

    private suspend fun typed(account: Long?, amount: Long, vararg parts: CandidateSplit, onDay: Int = 1, direction: Direction = Direction.OUT) =
        writer.post(candidate(account, amount, direction, *parts, onDay = onDay)).id()

    // Saving a file

    @Test
    fun newRowsAreUnclearOrFollowTheirRule() = runTest {
        val bank = account()
        assertNull(writer.savePayeeRule(PayeeRule(payee = " Tea  STALL ", type = SplitType.EXPENSE, categoryId = 4)))

        saved(
            bank,
            row(1, 20, payee = "UPI/123456789012/Tea Stall/bank", reference = "R1") to RowDecision.SaveNew,
            row(2, 50, payee = "Someone") to RowDecision.SaveNew,
            row(3, 500, direction = Direction.IN) to RowDecision.SaveNew,
        )

        val tea = entry(item(1).entryId!!)
        assertEquals(Source.STATEMENT, tea.source)
        assertEquals(noon(1), tea.occurredAt)
        assertEquals("R1", tea.referenceNo)
        assertEquals(SplitType.EXPENSE, splits(tea.id).single().type)
        assertEquals(4L, splits(tea.id).single().categoryId)
        assertEquals(SplitType.UNCLEAR, splits(item(2).entryId!!).single().type)
        assertEquals(rs(1430), balance(bank))
        assertEquals(ItemState.SAVED, item(1).state)
        val batch = store.data.importBatches.single()
        assertEquals(on(1), batch.firstOn)
    }

    @Test
    fun aRuleWithAPersonCreatesADueAndOneThatDoesNotFitStaysUnclear() = runTest {
        val bank = account()
        typed(bank, 10, lent(10, "Amit"))
        val amit = store.data.people.single().id
        assertNull(writer.savePayeeRule(PayeeRule(payee = "amit", type = SplitType.LENT, personId = amit)))

        saved(
            bank,
            row(1, 100, payee = "Amit") to RowDecision.SaveNew,
            // Lending cannot bring money in.
            row(2, 100, payee = "Amit", direction = Direction.IN) to RowDecision.SaveNew,
        )

        assertEquals(rs(110), Balances(store.data).toReceive)
        assertEquals(SplitType.UNCLEAR, splits(item(2).entryId!!).single().type)

        writer.savePayeeRule(PayeeRule(payee = "amit", type = SplitType.REPAYMENT, personId = amit))
        saved(bank, row(1, 900, onDay = 2, payee = "Amit", direction = Direction.IN) to RowDecision.SaveNew)
        assertEquals(SplitType.UNCLEAR, splits(item(1).entryId!!).single().type)
        assertEquals(1, store.data.payeeRules.size)
    }

    @Test
    fun ruleKeysAndLayoutsAreCheckedAndReplaced() = runTest {
        val bank = account()

        assertEquals(LedgerError.PAYEE_REQUIRED, writer.savePayeeRule(PayeeRule(payee = " ", type = SplitType.EXPENSE)))
        assertEquals(LedgerError.PERSON_REQUIRED, writer.savePayeeRule(PayeeRule(payee = "a", type = SplitType.LENT)))
        assertEquals(LedgerError.DIGITS_REQUIRED, writer.saveAccountKey(bank, "12a4"))
        assertEquals(LedgerError.ACCOUNT_NOT_FOUND, writer.saveAccountKey(999, "1234"))
        assertNull(writer.saveAccountKey(bank, " 1234 "))
        assertNull(writer.saveAccountKey(bank, "1234"))
        assertEquals(listOf(AccountKey(bank, "1234")), store.data.accountKeys)

        writer.saveStatementLayout("a,b", "one")
        writer.saveStatementLayout("a,b", "two")
        assertEquals(listOf(StatementLayout("a,b", "two")), store.data.statementLayouts)

        writer.savePayeeRule(PayeeRule(payee = "a", type = SplitType.EXPENSE))
        writer.deletePayeeRule(store.data.payeeRules.single().id)
        assertTrue(store.data.payeeRules.isEmpty())
    }

    @Test
    fun theSameFileAddsNothing() = runTest {
        val bank = account()
        saved(bank, row(1, 20) to RowDecision.SaveNew)
        val before = store.data

        val again = import(bank, row(1, 20) to RowDecision.SaveNew, hash = "file1")

        assertEquals(BatchResult.Rejected(LedgerError.FILE_ALREADY_IMPORTED), again)
        assertEquals(before, store.data)
    }

    @Test
    fun overlappingFilesAndTwoEqualRows() = runTest {
        val bank = account()
        saved(bank, row(1, 20) to RowDecision.SaveNew, row(2, 20) to RowDecision.SaveNew)
        assertEquals(rs(960), balance(bank))

        saved(
            bank,
            row(5, 20) to RowDecision.SaveNew,
            row(6, 20) to RowDecision.SaveNew,
            row(7, 30, onDay = 2) to RowDecision.SaveNew,
        )

        assertEquals(rs(930), balance(bank))
        assertEquals(3, store.data.entries.size)
        assertEquals(ItemState.IGNORED, item(5).state)
        assertEquals(ItemState.IGNORED, item(6).state)
    }

    @Test
    fun aBatchThatFailsHalfwayLeavesNothing() = runTest {
        val bank = account()
        val mine = typed(bank, 50, expense(50))
        saved(bank, row(1, 50) to join(mine))
        val before = store.data

        val linked = import(bank, row(1, 70) to RowDecision.SaveNew, row(2, 50, onDay = 2) to join(mine))
        assertEquals(BatchResult.Rejected(LedgerError.ENTRY_ALREADY_LINKED, 2), linked)
        assertEquals(before, store.data)

        val other = typed(bank, 80, expense(80))
        val start = store.data
        val twice = import(bank, row(1, 80, onDay = 2) to join(other), row(2, 80, onDay = 3) to join(other))
        assertEquals(BatchResult.Rejected(LedgerError.ENTRY_ALREADY_LINKED, 2), twice)
        assertEquals(start, store.data)

        val undecided = writer.saveBatch(BatchRequest("h", bank, listOf(row(1, 5))), emptyMap())
        assertEquals(BatchResult.Rejected(LedgerError.ROWS_INCOMPLETE), undecided)
        assertEquals(start, store.data)
    }

    @Test
    fun aStorageFailureHalfwayLeavesNothing() = runTest {
        val bank = account()
        typed(bank, 10, lent(10, "Amit"))
        val amit = store.data.people.single().id
        writer.savePayeeRule(PayeeRule(payee = "amit", type = SplitType.LENT, personId = amit))
        val before = store.data
        store.failOnInsertDue = true

        val outcome = runCatching {
            import(bank, row(1, 5) to RowDecision.SaveNew, row(2, 5, onDay = 2, payee = "Amit") to RowDecision.SaveNew)
        }

        assertTrue(outcome.exceptionOrNull() is IllegalStateException)
        assertEquals(before, store.data)
    }

    @Test
    fun aRowCanWaitAndBeDecidedLater() = runTest {
        val bank = account()
        saved(bank, row(1, 20) to RowDecision.Wait, row(2, 30) to RowDecision.Ignore)
        assertTrue(store.data.entries.isEmpty())

        assertNull(writer.resolveRow(item(1).id, RowDecision.SaveNew))
        assertNull(writer.resolveRow(item(2).id, RowDecision.SaveNew))

        assertEquals(rs(950), balance(bank))
        assertEquals(LedgerError.ROW_ALREADY_SAVED, writer.resolveRow(item(1).id, RowDecision.Ignore))
        assertEquals(LedgerError.ROW_NOT_FOUND, writer.resolveRow(999, RowDecision.Ignore))
    }

    @Test
    fun cashFromAnAtmIsATransferAndTheOtherSideCanBeMatched() = runTest {
        val bank = account()
        val cash = account("Cash", 0)

        saved(bank, row(1, 500, payee = "ATM", reference = "A1") to RowDecision.SaveAsTransfer(cash))

        assertEquals(rs(500), balance(bank))
        assertEquals(rs(500), balance(cash))
        assertEquals(Money.ZERO, Balances(store.data).spent(day(-10), day(10)))
        val own = entry(item().entryId!!)
        val other = store.data.entries.single { it.accountId == cash }
        assertEquals("ATM", own.payee)
        assertNull(other.payee)

        saved(cash, row(1, 500, direction = Direction.IN) to join(other.id))
        assertEquals(2, store.data.entries.size)
        assertEquals(
            BatchResult.Rejected(LedgerError.SAME_ACCOUNT, 1),
            import(bank, row(1, 9) to RowDecision.SaveAsTransfer(bank)),
        )
    }

    @Test
    fun typedTransfersKeepTheirReference() = runTest {
        val bank = account()
        val cash = account("Cash", 0)

        writer.postTransfer(TransferRequest(bank, cash, rs(5), day(1), Source.MANUAL, referenceNo = "T9"))

        assertEquals(listOf("T9", "T9"), store.data.entries.map { it.referenceNo })
    }

    // Joining and undo

    @Test
    fun joiningKeepsWhatWasTypedAndTakesTheBanksDetails() = runTest {
        val bank = account()
        val at = day(1).plus(Duration.ofHours(9))
        val id = writer.post(
            candidate(bank, 100, Direction.OUT, expense(60), lent(40, "Amit"))
                .copy(occurredAt = at, payee = "lunch", note = "with Amit"),
        ).id()
        val parts = splits(id)

        saved(bank, row(1, 100, reference = "R7") to join(id))

        val joined = entry(id)
        assertEquals(at, joined.occurredAt)
        // The bank gave no payee.
        assertEquals("lunch", joined.payee)
        assertEquals("R7", joined.referenceNo)
        assertEquals("with Amit", joined.note)
        assertEquals(parts, splits(id))
        assertEquals(rs(900), balance(bank))
        assertEquals(ItemState.JOINED, item().state)
        assertEquals(MatchedBy.AMOUNT, item().matchedBy)
    }

    @Test
    fun undoGivesBackTwoEntries() = runTest {
        val bank = account()
        val id = writer.post(
            candidate(bank, 100, Direction.OUT, expense(60), lent(40, "Amit")).copy(payee = "lunch", note = "n"),
        ).id()
        val before = entry(id)
        val parts = splits(id)
        saved(bank, row(1, 100, onDay = 3, payee = "BANK NAME", reference = "R7") to join(id))
        assertEquals(noon(3), entry(id).occurredAt)

        val bankEntry = writer.undoJoin(id).id()

        assertEquals(before.copy(updatedAt = entry(id).updatedAt), entry(id))
        assertEquals(parts, splits(id))
        assertEquals(rs(40), Balances(store.data).toReceive)
        assertEquals(rs(800), balance(bank))
        assertEquals("BANK NAME", entry(bankEntry).payee)
        assertEquals(noon(3), entry(bankEntry).occurredAt)
        assertEquals(bankEntry, item().entryId)
        assertEquals(ItemState.SAVED, item().state)
        assertEquals(listOf(RefusedMatch(id, item().fingerprint)), store.data.refusedMatches)
        assertEquals(PostResult.Rejected(LedgerError.NOT_JOINED), writer.undoJoin(id))
    }

    @Test
    fun undoAfterAnEditKeepsTheEdit() = runTest {
        val bank = account()
        val id = writer.post(candidate(bank, 100, Direction.OUT, expense(100)).copy(payee = "lunch")).id()
        saved(bank, row(1, 100, onDay = 3, payee = "BANK", reference = "R7") to join(id))
        val joined = entry(id)
        writer.edit(
            id,
            candidate(bank, 100, Direction.OUT, expense(100))
                .copy(occurredAt = joined.occurredAt, payee = "dinner", referenceNo = joined.referenceNo),
        ).id()

        writer.undoJoin(id).id()

        assertEquals("dinner", entry(id).payee)
        assertNull(entry(id).referenceNo)
        assertEquals(day(1), entry(id).occurredAt)
    }

    // Correcting from a statement

    @Test
    fun aCorrectionResizesOnePartAndCanBeUndone() = runTest {
        val bank = account()
        val id = typed(bank, 100, lent(100, "Amit").copy(expectedOn = LocalDate.of(2026, 3, 1), note = "a\tb\\n\nc"))
        val parts = splits(id)
        val due = dues().single().due

        saved(bank, row(1, 120, onDay = 2) to RowDecision.Correct(id))

        assertEquals(rs(120), entry(id).amount)
        assertEquals(rs(120), Balances(store.data).toReceive)
        assertEquals(rs(880), balance(bank))
        assertEquals(due.id, dues().single().due.id)

        writer.undoJoin(id).id()

        assertEquals(rs(100), entry(id).amount)
        assertEquals(parts, splits(id))
        assertEquals(due, dues().single().due)
        assertEquals(rs(780), balance(bank))
    }

    @Test
    fun aCorrectionOfSeveralPartsNeedsThemAndUndoRestoresThem() = runTest {
        val bank = account()
        val id = typed(bank, 100, expense(60), lent(40, "Amit"))
        val parts = splits(id)

        assertEquals(
            BatchResult.Rejected(LedgerError.CHOOSE_PARTS, 1),
            import(bank, row(1, 120) to RowDecision.Correct(id)),
        )
        assertEquals(
            BatchResult.Rejected(LedgerError.SPLITS_DO_NOT_ADD_UP, 1),
            import(bank, row(1, 120) to RowDecision.Correct(id, listOf(expense(60), lent(40, "Amit")))),
        )

        saved(bank, row(1, 120) to RowDecision.Correct(id, listOf(expense(50), lent(70, "Amit"))))
        assertEquals(rs(70), Balances(store.data).toReceive)
        assertEquals(rs(50), Balances(store.data).spent(day(-10), day(10)))

        writer.undoJoin(id).id()
        assertEquals(parts, splits(id))
        assertEquals(rs(40), Balances(store.data).toReceive)
    }

    @Test
    fun aPartlyRepaidDueKeepsItsRepaymentsAndNeverShrinksBelowThem() = runTest {
        val bank = account()
        val id = typed(bank, 500, lent(500, "Rahul"))
        typed(bank, 200, repayment(200, "Rahul"), onDay = 2, direction = Direction.IN)
        val settlements = store.data.settlements

        assertEquals(LedgerError.PAID_MORE_THAN_THAT, writer.correct(id, rs(150)))
        assertEquals(
            LedgerError.DUE_ALREADY_SETTLED,
            writer.correct(id, rs(400), parts = listOf(expense(400))),
        )
        assertEquals(rs(300), Balances(store.data).toReceive)

        assertNull(writer.correct(id, rs(600)))
        assertEquals(rs(400), Balances(store.data).toReceive)
        assertNull(writer.correct(id, rs(200)))
        assertEquals(Money.ZERO, Balances(store.data).toReceive)
        assertNull(writer.correct(id, rs(700), parts = listOf(expense(300), lent(400, "Rahul"))))
        assertEquals(rs(200), Balances(store.data).toReceive)
        assertEquals(settlements, store.data.settlements)
        assertEquals(rs(500), balance(bank))
    }

    @Test
    fun aCorrectedRepaymentSettlesTheSameDueFirst() = runTest {
        val bank = account()
        typed(bank, 100, lent(100, "Rahul"), onDay = 1)
        typed(bank, 100, lent(100, "Rahul"), onDay = 2)
        val second = dues().maxBy { it.due.id }.due.id
        val back = typed(
            bank, 50, repayment(50, "Rahul").copy(settlesDueId = second), onDay = 3, direction = Direction.IN,
        )

        assertNull(writer.correct(back, rs(80)))
        assertEquals(rs(20), dues().single { it.due.id == second }.remaining)

        assertEquals(LedgerError.REPAYMENT_TOO_LARGE, writer.correct(back, rs(201)))
        assertNull(writer.correct(back, rs(150)))
        assertEquals(Money.ZERO, dues().single { it.due.id == second }.remaining)
        assertEquals(rs(50), Balances(store.data).toReceive)
    }

    @Test
    fun bothSidesOfATransferAreCorrectedTogether() = runTest {
        val bank = account()
        val cash = account("Cash", 0)
        val id = writer.postTransfer(TransferRequest(bank, cash, rs(100), day(1), Source.MANUAL)).id()

        assertEquals(LedgerError.TRANSFER_NOT_EDITABLE, writer.correct(id, rs(90), parts = listOf(expense(90))))
        saved(bank, row(1, 150, onDay = 2) to RowDecision.Correct(id))
        assertEquals(rs(850), balance(bank))
        assertEquals(rs(150), balance(cash))
        assertEquals(listOf(noon(2), noon(2)), store.data.entries.map { it.occurredAt })

        writer.undoJoin(id).id()
        assertEquals(rs(150), balance(cash) + rs(50))
        assertEquals(listOf(day(1), day(1)), store.data.entries.take(2).map { it.occurredAt })
        assertEquals(rs(750), balance(bank))
    }

    @Test
    fun aNewDateAloneLeavesThePartsAlone() = runTest {
        val bank = account()
        val id = typed(bank, 100, expense(60), lent(40, "Amit"))
        val parts = splits(id)

        assertNull(writer.correct(id, occurredAt = day(5)))

        assertEquals(day(5), entry(id).occurredAt)
        assertEquals(parts, splits(id))
        assertEquals(LedgerError.AMOUNT_NOT_POSITIVE, writer.correct(id, Money.ZERO))
        assertEquals(LedgerError.ENTRY_NOT_FOUND, writer.correct(999, rs(1)))
    }

    // Deleting, restoring and editing linked entries

    @Test
    fun aDeletedEntryStaysDeletedAndRestoreKeepsTheLink() = runTest {
        val bank = account()
        saved(bank, row(1, 20) to RowDecision.SaveNew)
        val id = item().entryId!!
        assertNull(writer.delete(id))

        saved(bank, row(1, 20) to RowDecision.SaveNew)
        assertEquals(1, store.data.entries.size)
        assertEquals(rs(1000), balance(bank))

        assertNull(writer.restore(id))
        assertNotNull(store.data.importItems.single { it.entryId == id })
        assertEquals(rs(980), balance(bank))
    }

    @Test
    fun movingAnEntryToAnotherAccountFreesItButItsRowStaysKnown() = runTest {
        val bank = account()
        val wallet = account("Wallet", 100)
        saved(bank, row(1, 20) to RowDecision.SaveNew)
        val id = item().entryId!!

        writer.edit(id, candidate(wallet, 20, Direction.OUT, expense(20))).id()

        assertNull(store.data.importItems.single().entryId)
        saved(bank, row(1, 20) to RowDecision.SaveNew)
        assertEquals(1, store.data.entries.size)
    }
}
