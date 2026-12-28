package com.spendember.app.data.db

import com.spendember.app.core.Money
import com.spendember.app.ledger.BeforeJoin
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.ImportItem
import com.spendember.app.ledger.ItemState
import com.spendember.app.ledger.MatchedBy
import com.spendember.app.ledger.SavedPart
import com.spendember.app.ledger.SplitType
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportItemEntityTest {
    @Test
    fun whatAnEntryHeldSurvivesTheDatabaseColumns() {
        val at = Instant.ofEpochMilli(1_750_000_000_000)
        val item = ImportItem(
            id = 1, batchId = 2, rowNo = 3, fingerprint = "f", date = LocalDate.of(2026, 2, 28),
            amount = Money(12_345), direction = Direction.OUT, state = ItemState.JOINED, entryId = 4,
            matchedBy = MatchedBy.USER,
            before = BeforeJoin(
                occurredAt = at, amount = Money(100), payee = null, referenceNo = "r", appliedAt = at, otherAt = at,
                parts = listOf(
                    SavedPart(Money(60), SplitType.EXPENSE, categoryId = 5, note = "a\tb\\n\nc\\"),
                    SavedPart(Money(40), SplitType.LENT, personId = 6, note = "", expectedOn = LocalDate.of(2027, 1, 5)),
                ),
                appliedParts = listOf(SavedPart(Money(100), SplitType.UNCLEAR)),
            ),
        )

        assertEquals(item, item.toEntity().toModel())
    }
}
