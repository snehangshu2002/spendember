package com.spendember.app.ledger

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

private const val BANK = 1L

/** Day 1 of the tests, the day after the accounts are opened. */
private val FIRST: LocalDate = LocalDate.of(2026, 1, 2)

internal fun on(number: Int): LocalDate = FIRST.plusDays(number - 1L)

internal fun row(
    number: Int,
    amount: Long,
    onDay: Int = 1,
    reference: String? = null,
    payee: String? = null,
    direction: Direction = Direction.OUT,
    balance: Long? = null,
) = StatementRow(number, on(onDay), rs(amount), direction, payee, reference, balance?.let { rs(it) })

private fun entry(
    id: Long,
    amount: Long,
    onDay: Int = 1,
    reference: String? = null,
    account: Long? = BANK,
    direction: Direction = Direction.OUT,
    source: Source = Source.MANUAL,
) = Entry(
    id = id, accountId = account, occurredAt = day(onDay), amount = rs(amount), direction = direction,
    referenceNo = reference, source = source, createdAt = day(onDay), updatedAt = day(onDay),
)

class MatchingTest {
    private fun match(rows: List<StatementRow>, vararg entries: Entry, zone: ZoneId = ZoneOffset.UTC) =
        rowsOf(LedgerSnapshot(entries = entries.toList()), rows, zone)

    private fun rowsOf(data: LedgerSnapshot, rows: List<StatementRow>, zone: ZoneId = ZoneOffset.UTC) =
        (matchStatement(data, BANK, rows, zone) as StatementMatch.Rows).rows

    /** Matches, and checks that the order of rows and entries makes no difference. */
    private fun shuffled(rows: List<StatementRow>, vararg entries: Entry): Map<Int, RowMatch> {
        val expected = match(rows, *entries)
        val random = Random(7)
        repeat(50) {
            val some = entries.toMutableList().apply { shuffle(random) }
            val other = rows.toMutableList().apply { shuffle(random) }
            assertEquals(expected, match(other, *some.toTypedArray()))
        }
        return expected
    }

    private fun same(id: Long, by: MatchedBy = MatchedBy.AMOUNT) = RowMatch.Same(id, by)
    private fun ask(vararg ids: Long) = RowMatch.Ask(ids.toList())

    @Test
    fun referenceMatchesAtAnyDistanceIgnoringCaseSpacesAndZeros() {
        val answers = match(listOf(row(1, 100, onDay = 30, reference = " 00ab12 ")), entry(10, 100, reference = "AB12"))

        assertEquals(same(10, MatchedBy.REFERENCE), answers[1])
    }

    @Test
    fun differentReferencesAreNeverTheSame() {
        val answers = match(listOf(row(1, 100, reference = "111")), entry(10, 100, reference = "222"))

        assertEquals(RowMatch.New, answers[1])
    }

    @Test
    fun blankAndAllZeroReferencesCountAsNone() {
        assertEquals(same(10), match(listOf(row(1, 100, reference = "  ")), entry(10, 100, reference = "222"))[1])
        assertEquals(same(10), match(listOf(row(1, 100, reference = "0000")), entry(10, 100, reference = "222"))[1])
        assertEquals(same(10), match(listOf(row(1, 100, reference = "333")), entry(10, 100))[1])
    }

    @Test
    fun sameReferenceWithAnotherAmountIsDifferent() {
        val answers = shuffled(
            listOf(row(1, 120, reference = "55"), row(2, 100)),
            entry(10, 100, reference = "55"),
        )

        assertEquals(RowMatch.Different(listOf(10)), answers[1])
        // The entry is spoken for, so the other row does not take it.
        assertEquals(RowMatch.New, answers[2])
    }

    @Test
    fun aReversalWithTheSameReferenceIsNew() {
        val answers = match(listOf(row(1, 100, reference = "55", direction = Direction.IN)), entry(10, 100, reference = "55"))

        assertEquals(RowMatch.New, answers[1])
    }

    @Test
    fun threeDaysAreNearAndFourAreNot() {
        assertEquals(same(10), match(listOf(row(1, 100, onDay = 4)), entry(10, 100, onDay = 1))[1])
        assertEquals(same(10), match(listOf(row(1, 100, onDay = 1)), entry(10, 100, onDay = 4))[1])
        assertEquals(RowMatch.New, match(listOf(row(1, 100, onDay = 5)), entry(10, 100, onDay = 1))[1])
        assertEquals(RowMatch.New, match(listOf(row(1, 100, onDay = 1)), entry(10, 100, onDay = 5))[1])
    }

    @Test
    fun daysAreCountedAcrossMonthsAndYears() {
        val januaryEnd = row(1, 100).copy(date = LocalDate.of(2026, 2, 2))
        assertEquals(same(10), match(listOf(januaryEnd), entry(10, 100, onDay = 30))[1]) // 31 January

        val newYear = row(1, 100).copy(date = LocalDate.of(2027, 1, 2))
        assertEquals(same(10), match(listOf(newYear), entry(10, 100, onDay = 364))[1]) // 31 December 2026
    }

    @Test
    fun theDayIsTheOneInTheGivenZone() {
        // 20:00 UTC on day 1 is already day 2 in India, so day 5 is three days away.
        val late = entry(10, 100).copy(occurredAt = day(1).plusSeconds(20 * 3600))
        val rows = listOf(row(1, 100, onDay = 5))

        assertEquals(RowMatch.New, match(rows, late.copy(occurredAt = day(1)), zone = ZoneId.of("Asia/Kolkata"))[1])
        assertEquals(same(10), match(rows, late, zone = ZoneId.of("Asia/Kolkata"))[1])
        assertEquals(RowMatch.New, match(rows, late, zone = ZoneOffset.UTC)[1])
    }

    @Test
    fun otherAccountsDirectionsAmountsAndDeletedEntriesDoNotMatch() {
        val answers = match(
            listOf(row(1, 100)),
            entry(10, 100, account = 2),
            entry(11, 100, account = null),
            entry(12, 100, direction = Direction.IN),
            entry(13, 101),
            entry(14, 100).copy(deletedAt = day(2)),
        )

        assertEquals(RowMatch.New, answers[1])
    }

    @Test
    fun severalFitsAsk() {
        val answers = shuffled(listOf(row(1, 100, onDay = 3)), entry(10, 100, onDay = 2), entry(11, 100, onDay = 4))

        assertEquals(ask(10, 11), answers[1])
    }

    @Test
    fun twoEqualRowsForOneEntryAsk() {
        val answers = shuffled(listOf(row(1, 20, onDay = 2), row(2, 20, onDay = 2)), entry(10, 20, onDay = 1))

        assertEquals(mapOf(1 to ask(10), 2 to ask(10)), answers)
    }

    @Test
    fun twoEqualRowsAndTwoEqualEntriesAsk() {
        val answers = shuffled(listOf(row(1, 20), row(2, 20)), entry(10, 20), entry(11, 20))

        assertEquals(mapOf(1 to ask(10, 11), 2 to ask(10, 11)), answers)
    }

    @Test
    fun equalDatesSettleFirstWhenOneWayIsLeft() {
        val answers = shuffled(
            listOf(row(1, 20, onDay = 1), row(2, 20, onDay = 3)),
            entry(10, 20, onDay = 1),
            entry(11, 20, onDay = 4),
        )

        assertEquals(mapOf(1 to same(10), 2 to same(11)), answers)
    }

    @Test
    fun equalDateLeavesTheOtherRowNew() {
        val answers = shuffled(listOf(row(1, 20, onDay = 1), row(2, 20, onDay = 3)), entry(10, 20, onDay = 3))

        assertEquals(mapOf<Int, RowMatch>(1 to RowMatch.New, 2 to same(10)), answers)
    }

    @Test
    fun equalDatesDoNotSettleWhenTheRestStaysOpen() {
        val answers = shuffled(
            listOf(row(1, 20, onDay = 2), row(2, 20, onDay = 4)),
            entry(10, 20, onDay = 2),
            entry(11, 20, onDay = 3),
            entry(12, 20, onDay = 5),
        )

        assertEquals(mapOf(1 to ask(10, 11, 12), 2 to ask(10, 11, 12)), answers)
    }

    @Test
    fun aChainWithoutEqualDatesAsks() {
        val answers = shuffled(
            listOf(row(1, 20, onDay = 4), row(2, 20, onDay = 8)),
            entry(10, 20, onDay = 2),
            entry(11, 20, onDay = 6),
        )

        assertEquals(mapOf(1 to ask(10, 11), 2 to ask(11)), answers)
    }

    @Test
    fun refusedPairsNeverMatch() {
        val rows = listOf(row(1, 100, reference = "9"))
        val data = LedgerSnapshot(
            entries = listOf(entry(10, 100, reference = "9"), entry(11, 100)),
            refusedMatches = listOf(RefusedMatch(10, rowFingerprints(rows).getValue(1))),
        )

        assertEquals(same(11), rowsOf(data, rows)[1])
    }

    private fun imported(vararg items: Pair<StatementRow, Long?>, rows: List<StatementRow>) = LedgerSnapshot(
        importBatches = listOf(ImportBatch(1, "old", BANK, on(1), on(9), createdAt = day(9))),
        importItems = items.mapIndexed { i, (row, entryId) ->
            ImportItem(
                id = i + 1L, batchId = 1, rowNo = row.rowNo, fingerprint = rowFingerprints(rows).getValue(row.rowNo),
                date = row.date, amount = row.amount, direction = row.direction, referenceNo = row.referenceNo,
                state = ItemState.SAVED, entryId = entryId,
            )
        },
    )

    @Test
    fun aKnownFileIsKnownWhole() {
        val data = imported(rows = emptyList())

        assertEquals(StatementMatch.FileKnown(1), matchStatement(data, BANK, listOf(row(1, 1)), ZoneOffset.UTC, "old"))
    }

    @Test
    fun overlappingRowsAreKnownAndAnExtraEqualOneIsNew() {
        val first = listOf(row(1, 20))
        val data = imported(first[0] to 10L, rows = first).copy(entries = listOf(entry(10, 20)))

        val answers = rowsOf(data, listOf(row(7, 20), row(8, 20)))

        assertEquals(mapOf(7 to RowMatch.Known(10), 8 to RowMatch.New), answers)
    }

    @Test
    fun aLinkedEntryTakesNoSecondRow() {
        val first = listOf(row(1, 100, payee = "a"))
        val data = imported(first[0] to 10L, rows = first).copy(entries = listOf(entry(10, 100)))

        assertEquals(RowMatch.New, rowsOf(data, listOf(row(1, 100, payee = "b")))[1])
    }

    @Test
    fun aKnownReferenceIsKnownAlthoughTheTextChanged() {
        val first = listOf(row(1, 100, reference = "77", payee = "a"))
        val data = imported(first[0] to 10L, rows = first)

        assertEquals(RowMatch.Known(10), rowsOf(data, listOf(row(1, 100, reference = "077", payee = "A LTD")))[1])
        // A standing payment with the same reference a month later is another payment.
        assertEquals(RowMatch.New, rowsOf(data, listOf(row(1, 100, onDay = 31, reference = "77", payee = "a")))[1])
    }

    @Test
    fun fingerprintsNumberEqualRowsAndUseTheBalance() {
        val equal = rowFingerprints(listOf(row(1, 20), row(2, 20)))
        assertNotEquals(equal[1], equal[2])
        assertEquals(equal[1], rowFingerprints(listOf(row(9, 20)))[9])

        val balanced = rowFingerprints(listOf(row(1, 20, balance = 500), row(2, 20, balance = 480)))
        assertNotEquals(balanced[1], balanced[2])
        // The second of the two alone is still itself.
        assertEquals(balanced[2], rowFingerprints(listOf(row(1, 20, balance = 480)))[1])
    }

    @Test
    fun aTransferSideCanMatchARow() {
        val side = entry(10, 500).copy(transferGroupId = "t")

        assertEquals(same(10), match(listOf(row(1, 500)), side)[1])
    }

    @Test
    fun aTypedEntryFindsTheStatementEntry() {
        val data = LedgerSnapshot(
            entries = listOf(
                entry(10, 100, onDay = 2, source = Source.STATEMENT, reference = "5"),
                entry(11, 100, onDay = 3, source = Source.STATEMENT),
                entry(12, 100, onDay = 2),
            ),
        )
        fun find(onDay: Int, reference: String? = null, amount: Long = 100) = statementEntriesFor(
            data,
            candidate(BANK, amount, Direction.OUT, onDay = onDay).copy(referenceNo = reference),
            ZoneOffset.UTC,
        )

        assertEquals(listOf(10L, 11L), find(2))
        assertEquals(listOf(10L), find(20, reference = "005"))
        assertEquals(listOf(11L), find(2, reference = "6"))
        assertEquals(listOf(11L), find(6))
        assertEquals(emptyList<Long>(), find(7))
        assertEquals(emptyList<Long>(), find(2, amount = 99))
    }
}
