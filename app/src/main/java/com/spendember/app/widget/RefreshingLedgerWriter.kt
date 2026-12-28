package com.spendember.app.widget

import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.BatchRequest
import com.spendember.app.ledger.BatchResult
import com.spendember.app.ledger.CandidateSplit
import com.spendember.app.ledger.CandidateEntry
import com.spendember.app.ledger.LedgerError
import com.spendember.app.ledger.LedgerWriter
import com.spendember.app.ledger.PayeeRule
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.RowDecision
import com.spendember.app.ledger.TransferRequest
import java.time.Instant
import java.time.LocalDate

/**
 * Calls [onChanged] after every write that changed the ledger, so the widgets can redraw.
 * A failure there never fails the write, which is already saved.
 */
class RefreshingLedgerWriter(
    private val writer: LedgerWriter,
    private val onChanged: () -> Unit,
) : LedgerWriter {
    override suspend fun post(candidate: CandidateEntry): PostResult = posted(writer.post(candidate))

    override suspend fun postTransfer(request: TransferRequest): PostResult = posted(writer.postTransfer(request))

    override suspend fun edit(entryId: Long, replacement: CandidateEntry): PostResult =
        posted(writer.edit(entryId, replacement))

    override suspend fun delete(entryId: Long): LedgerError? =
        writer.delete(entryId).also { if (it == null) changed() }

    override suspend fun restore(entryId: Long): LedgerError? =
        writer.restore(entryId).also { if (it == null) changed() }

    override suspend fun saveAccount(account: Account): Long = writer.saveAccount(account).also { changed() }

    override suspend fun countCash(accountId: Long, actual: Money, at: Instant): Money =
        writer.countCash(accountId, actual, at).also { changed() }

    override suspend fun setBudget(categoryId: Long, limit: Money?) =
        writer.setBudget(categoryId, limit).also { changed() }

    override suspend fun setSalaryDay(day: Int?) = writer.setSalaryDay(day).also { changed() }

    override suspend fun saveRepeating(repeating: Repeating): Long =
        writer.saveRepeating(repeating).also { changed() }

    override suspend fun deleteRepeating(id: Long) = writer.deleteRepeating(id).also { changed() }

    override suspend fun confirmRepeating(id: Long, dueOn: LocalDate, accountId: Long, at: Instant): PostResult =
        posted(writer.confirmRepeating(id, dueOn, accountId, at))

    override suspend fun skipRepeating(id: Long, dueOn: LocalDate): LedgerError? =
        writer.skipRepeating(id, dueOn).also { if (it == null) changed() }

    override suspend fun saveButton(button: QuickButton): Long = writer.saveButton(button).also { changed() }

    override suspend fun deleteButton(id: Long) = writer.deleteButton(id).also { changed() }

    override suspend fun moveButton(id: Long, earlier: Boolean) = writer.moveButton(id, earlier).also { changed() }

    override suspend fun hideSuggestion(name: String) = writer.hideSuggestion(name).also { changed() }

    // No widget shows a summary.
    override suspend fun saveSummary(period: String, text: String) = writer.saveSummary(period, text)

    override suspend fun closeSummary(period: String) = writer.closeSummary(period)

    override suspend fun saveBatch(batch: BatchRequest, decisions: Map<Int, RowDecision>): BatchResult =
        writer.saveBatch(batch, decisions).also { if (it is BatchResult.Saved) changed() }

    override suspend fun resolveRow(itemId: Long, decision: RowDecision): LedgerError? =
        writer.resolveRow(itemId, decision).also { if (it == null) changed() }

    override suspend fun undoJoin(entryId: Long): PostResult = posted(writer.undoJoin(entryId))

    override suspend fun correct(
        entryId: Long,
        amount: Money?,
        occurredAt: Instant?,
        parts: List<CandidateSplit>?,
    ): LedgerError? = writer.correct(entryId, amount, occurredAt, parts).also { if (it == null) changed() }

    // No widget shows rules, account digits or layouts.
    override suspend fun savePayeeRule(rule: PayeeRule): LedgerError? = writer.savePayeeRule(rule)

    override suspend fun deletePayeeRule(id: Long) = writer.deletePayeeRule(id)

    override suspend fun saveAccountKey(accountId: Long, digits: String): LedgerError? =
        writer.saveAccountKey(accountId, digits)

    override suspend fun saveStatementLayout(headerSignature: String, mapping: String) =
        writer.saveStatementLayout(headerSignature, mapping)

    private fun posted(result: PostResult): PostResult {
        if (result is PostResult.Posted) changed()
        return result
    }

    private fun changed() {
        try {
            onChanged()
        } catch (e: Exception) {
            // The widgets catch up at their next update.
        }
    }
}
