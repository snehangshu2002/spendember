package com.spendember.app.ledger

import com.spendember.app.core.Money
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupDueTest {
    private val now = Instant.parse("2026-12-28T09:00:00Z")

    private fun ago(days: Long) = now.minus(Duration.ofDays(days))

    private fun entry(created: Long, updated: Long = created, deleted: Long? = null) = Entry(
        accountId = 1, occurredAt = ago(created), amount = Money.rupees(1), direction = Direction.OUT,
        source = Source.MANUAL, createdAt = ago(created), updatedAt = ago(updated), deletedAt = deleted?.let(::ago),
    )

    @Test
    fun anEmptyLedgerNeedsNoBackup() {
        assertFalse(backupOverdue(null, emptyList(), now))
        assertFalse(backupOverdue(ago(30), emptyList(), now))
    }

    @Test
    fun withoutABackupTheOldestEntryCounts() {
        assertFalse(backupOverdue(null, listOf(entry(7)), now))
        assertTrue(backupOverdue(null, listOf(entry(8)), now))
        assertTrue(backupOverdue(null, listOf(entry(1), entry(8)), now))
    }

    @Test
    fun anOldBackupNeedsAChangeSince() {
        assertFalse(backupOverdue(ago(8), listOf(entry(9)), now))
        assertTrue(backupOverdue(ago(8), listOf(entry(2)), now))
        assertTrue(backupOverdue(ago(8), listOf(entry(9, updated = 1)), now))
        assertTrue(backupOverdue(ago(8), listOf(entry(9, updated = 1, deleted = 1)), now))
    }

    @Test
    fun aWeekOldBackupIsStillFine() {
        assertFalse(backupOverdue(ago(7), listOf(entry(1)), now))
    }
}
