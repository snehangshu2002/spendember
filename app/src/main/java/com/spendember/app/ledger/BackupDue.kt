package com.spendember.app.ledger

import java.time.Duration
import java.time.Instant

private val BACKUP_EVERY = Duration.ofDays(7)

/**
 * Whether to ask for a backup: the last one is over 7 days old, or there never was one and the first entry
 * was made over 7 days ago, and an entry was added, changed or deleted since.
 */
fun backupOverdue(lastBackup: Instant?, entries: List<Entry>, now: Instant): Boolean {
    if (entries.isEmpty()) return false
    val since = lastBackup ?: entries.minOf { it.createdAt }
    if (Duration.between(since, now) <= BACKUP_EVERY) return false
    return lastBackup == null || entries.any { maxOf(it.createdAt, it.updatedAt) > lastBackup }
}
