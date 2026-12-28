package com.spendember.app.ledger

import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// Which statement rows are payments the ledger already has. It only reads: the user sees the answer
// before LedgerWriter saves anything. Plain Kotlin only, like the rest of this package.

private const val NEAR_DAYS = 3L

/** What one row of a statement is to the ledger. */
sealed interface RowMatch {
    /** An earlier import brought this row in. [entryId] is null when its entry has moved away. */
    data class Known(val entryId: Long?) : RowMatch

    /** The payment of this entry: join them. */
    data class Same(val entryId: Long, val by: MatchedBy) : RowMatch

    /** It could be any of these, so the user chooses. */
    data class Ask(val entryIds: List<Long>) : RowMatch

    /** The reference number of these entries, with another amount. The user decides. */
    data class Different(val entryIds: List<Long>) : RowMatch

    data object New : RowMatch
}

sealed interface StatementMatch {
    /** This very file was imported before. */
    data class FileKnown(val batchId: Long) : StatementMatch

    /** One answer for each row, by row number. */
    data class Rows(val rows: Map<Int, RowMatch>) : StatementMatch
}

/** Trimmed, without case or leading zeros. Null when there is none. */
fun normaliseReference(reference: String?): String? =
    reference?.trim()?.lowercase()?.trimStart('0')?.ifEmpty { null }

/**
 * What tells a row apart from every other row of its account, by row number. The same row in a later,
 * overlapping file gets the same one. Rows that are equal in everything are numbered, so both are kept.
 */
fun rowFingerprints(rows: List<StatementRow>): Map<Int, String> {
    val seen = mutableMapOf<String, Int>()
    return rows.sortedBy { it.rowNo }.associate { row ->
        val text = listOf(
            row.date,
            row.amount.paise,
            row.direction,
            normaliseReference(row.referenceNo).orEmpty(),
            row.payee.orEmpty().trim().replace(Regex("\\s+"), " ").lowercase(),
            row.balance?.paise ?: "",
        ).joinToString("\u0001")
        val occurrence = (seen[text] ?: 0) + 1
        seen[text] = occurrence
        val digest = MessageDigest.getInstance("SHA-256").digest("$text\u0001$occurrence".toByteArray())
        row.rowNo to digest.joinToString("") { "%02x".format(it) }
    }
}

/** Matches the rows of one file of [accountId] against that account's entries. */
fun matchStatement(
    data: LedgerSnapshot,
    accountId: Long,
    rows: List<StatementRow>,
    zone: ZoneId,
    fileHash: String? = null,
): StatementMatch {
    data.importBatches.firstOrNull { it.fileHash == fileHash }?.let { return StatementMatch.FileKnown(it.id) }

    val answers = mutableMapOf<Int, RowMatch>()
    val fingerprints = rowFingerprints(rows)
    val batches = data.importBatches.filter { it.accountId == accountId }.map { it.id }.toSet()
    val imported = data.importItems
        .filter { it.batchId in batches && (it.state == ItemState.SAVED || it.state == ItemState.JOINED) }
        .toMutableList()

    fun known(row: StatementRow, item: ImportItem) {
        answers[row.rowNo] = RowMatch.Known(item.entryId)
        imported.remove(item)
    }
    fun open() = rows.filter { it.rowNo !in answers }.sortedBy { it.rowNo }

    open().forEach { row ->
        imported.firstOrNull { it.fingerprint == fingerprints[row.rowNo] }?.let { known(row, it) }
    }

    // An imported row whose text reads differently in this file still has its day and reference number.
    // The day matters: a standing payment can carry the same reference every month.
    open().forEach { row ->
        val reference = normaliseReference(row.referenceNo) ?: return@forEach
        imported.firstOrNull {
            it.date == row.date && normaliseReference(it.referenceNo) == reference &&
                it.amount == row.amount && it.direction == row.direction
        }?.let { known(row, it) }
    }

    val linked = data.importItems.mapNotNull { it.entryId }.toSet()
    val free = data.entries
        .filter { it.deletedAt == null && it.accountId == accountId && it.id !in linked }
        .sortedBy { it.id }
        .toMutableList()
    val refused = data.refusedMatches.toSet()

    fun allowed(row: StatementRow, entry: Entry): Boolean =
        entry.direction == row.direction &&
            RefusedMatch(entry.id, fingerprints.getValue(row.rowNo)) !in refused

    fun dayOf(entry: Entry): LocalDate = entry.occurredAt.atZone(zone).toLocalDate()

    // The same reference number, direction and amount.
    val byReference = open().associateWith { row ->
        val reference = normaliseReference(row.referenceNo)
        free.filter {
            reference != null && normaliseReference(it.referenceNo) == reference &&
                it.amount == row.amount && allowed(row, it)
        }
    }
    settle(byReference, ::dayOf, MatchedBy.REFERENCE, answers)
    // Entries that are spoken for are not offered again, not even when the user still has to choose.
    free.removeAll { entry -> byReference.values.any { entry in it } }


    val different = open().associateWith { row ->
        val reference = normaliseReference(row.referenceNo)
        free.filter { reference != null && normaliseReference(it.referenceNo) == reference && allowed(row, it) }
    }.filterValues { it.isNotEmpty() }
    different.forEach { (row, entries) -> answers[row.rowNo] = RowMatch.Different(entries.map { it.id }) }
    free.removeAll { entry -> different.values.any { entry in it } }

    val byAmount = open().associateWith { row ->
        val reference = normaliseReference(row.referenceNo)
        free.filter {
            val other = normaliseReference(it.referenceNo)
            it.amount == row.amount && allowed(row, it) &&
                (reference == null || other == null || reference == other) &&
                abs(ChronoUnit.DAYS.between(row.date, dayOf(it))) <= NEAR_DAYS
        }
    }
    settle(byAmount, ::dayOf, MatchedBy.AMOUNT, answers)

    open().forEach { answers[it.rowNo] = RowMatch.New }
    return StatementMatch.Rows(answers)
}

/**
 * Answers Same or Ask for every row that has a candidate. Rows that share candidates are decided
 * together, from the whole group, so that the order of the rows cannot matter.
 */
private fun settle(
    candidates: Map<StatementRow, List<Entry>>,
    dayOf: (Entry) -> LocalDate,
    by: MatchedBy,
    answers: MutableMap<Int, RowMatch>,
) {
    val left = candidates.filterValues { it.isNotEmpty() }.toMutableMap()
    while (left.isNotEmpty()) {
        val first = left.keys.first()
        val group = mutableMapOf(first to left.getValue(first))
        left.remove(first)
        do {
            val entries = group.values.flatten().toSet()
            val more = left.filterValues { own -> own.any { it in entries } }
            group.putAll(more)
            more.keys.forEach { left.remove(it) }
        } while (more.isNotEmpty())

        val pairs = onlyWay(group, dayOf)
        group.forEach { (row, own) ->
            if (pairs == null) {
                answers[row.rowNo] = RowMatch.Ask(own.map { it.id }.sorted())
            } else {
                // A row without a partner is left for the next rule, or is new.
                pairs[row]?.let { answers[row.rowNo] = RowMatch.Same(it.id, by) }
            }
        }
    }
}

/** The pairs of a group when there is only one sensible way to make them, else null. */
private fun onlyWay(
    group: Map<StatementRow, List<Entry>>,
    dayOf: (Entry) -> LocalDate,
): Map<StatementRow, Entry>? {
    // Pairs of the same day first, but only where that day has no second choice on either side.
    val sameDay = group.mapValues { (row, own) -> own.filter { dayOf(it) == row.date } }
    val settled = sameDay.mapNotNull { (row, own) ->
        val entry = own.singleOrNull() ?: return@mapNotNull null
        if (sameDay.values.count { entry in it } == 1) row to entry else null
    }.toMap()
    val taken = settled.values.toSet()
    val rest = group.filterKeys { it !in settled }
        .mapValues { (_, own) -> own.filterNot { it in taken } }
        .filterValues { it.isNotEmpty() }
    val single = rest.values.all { own -> own.size == 1 && rest.values.count { own.single() in it } == 1 }
    return if (single) settled + rest.mapValues { it.value.single() } else null
}

/**
 * The other way round: entries a statement made that a newly typed [candidate] is probably about,
 * so that its details can be added to one instead of saving the payment twice. Several mean ask.
 */
fun statementEntriesFor(data: LedgerSnapshot, candidate: CandidateEntry, zone: ZoneId): List<Long> {
    val accountId = (candidate.account as? AccountRef.ById)?.id ?: return emptyList()
    val reference = normaliseReference(candidate.referenceNo)
    val day = candidate.occurredAt.atZone(zone).toLocalDate()
    val possible = data.entries.filter {
        it.deletedAt == null && it.source == Source.STATEMENT && it.accountId == accountId &&
            it.direction == candidate.direction && it.amount == candidate.amount
    }
    val sameReference = possible.filter { reference != null && normaliseReference(it.referenceNo) == reference }
    return sameReference.ifEmpty {
        possible.filter {
            (reference == null || normaliseReference(it.referenceNo) == null) &&
                abs(ChronoUnit.DAYS.between(day, it.occurredAt.atZone(zone).toLocalDate())) <= NEAR_DAYS
        }
    }.map { it.id }.sorted()
}
