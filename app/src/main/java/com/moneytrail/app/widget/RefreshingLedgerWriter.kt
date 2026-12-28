package com.moneytrail.app.widget

import com.moneytrail.app.core.Money
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.CandidateEntry
import com.moneytrail.app.ledger.LedgerError
import com.moneytrail.app.ledger.LedgerWriter
import com.moneytrail.app.ledger.PostResult
import com.moneytrail.app.ledger.TransferRequest
import java.time.Instant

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
