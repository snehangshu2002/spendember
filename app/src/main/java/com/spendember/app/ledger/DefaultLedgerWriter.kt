package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class DefaultLedgerWriter(
    private val store: LedgerStore,
    private val clock: Clock,
    /** The phone's zone, which turns a statement's day into a time. */
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : LedgerWriter {

    /** Thrown inside a transaction, so that a rejected call also rolls back. */
    private class Rejection(val error: LedgerError, val rowNo: Int? = null) : RuntimeException()

    /** Part of one REPAYMENT split going to one due. */
    private data class Payment(val dueId: Long, val amount: Money)

    private data class OpenDue(val id: Long, val since: Instant, val left: Money)

    override suspend fun post(candidate: CandidateEntry): PostResult = posting { insert(candidate) }

    /** Call only inside [posting]. */
    private suspend fun insert(candidate: CandidateEntry): PostResult {
        val existing = candidate.idempotencyKey?.let { store.entryByKey(it) }
        if (existing != null) return PostResult.Duplicate(existing.id)

        val splits = validate(candidate)
        val plan = planRepayments(candidate.direction, splits, editedEntryId = null)
        val now = clock.instant()
        val entryId = store.insertEntry(
            Entry(
                accountId = candidate.account.idOrNull(),
                occurredAt = candidate.occurredAt,
                amount = candidate.amount,
                direction = candidate.direction,
                payee = candidate.payee,
                referenceNo = candidate.referenceNo,
                source = candidate.source,
                note = candidate.note,
                createdAt = now,
                updatedAt = now,
                idempotencyKey = candidate.idempotencyKey,
            ),
        )
        writeSplits(entryId, splits, plan)
        return PostResult.Posted(entryId)
    }

    override suspend fun postTransfer(request: TransferRequest): PostResult = posting {
        val existing = request.idempotencyKey?.let { store.entryByKey(it) }
        if (existing != null) return@posting PostResult.Duplicate(existing.id)

        if (request.source == Source.VOICE && !request.userConfirmed) reject(LedgerError.NOT_CONFIRMED)
        if (!request.amount.isPositive) reject(LedgerError.AMOUNT_NOT_POSITIVE)
        if (request.fromAccountId == request.toAccountId) reject(LedgerError.SAME_ACCOUNT)
        if (store.account(request.fromAccountId) == null || store.account(request.toAccountId) == null) {
            reject(LedgerError.ACCOUNT_NOT_FOUND)
        }

        val groupId = UUID.randomUUID().toString()
        val now = clock.instant()
        val out = Entry(
            accountId = request.fromAccountId,
            occurredAt = request.occurredAt,
            amount = request.amount,
            direction = Direction.OUT,
            source = request.source,
            transferGroupId = groupId,
            note = request.note,
            createdAt = now,
            updatedAt = now,
            idempotencyKey = request.idempotencyKey,
            referenceNo = request.referenceNo,
        )
        val outId = store.insertEntry(out)
        val inId = store.insertEntry(
            out.copy(accountId = request.toAccountId, direction = Direction.IN, idempotencyKey = null),
        )
        for (id in listOf(outId, inId)) {
            store.insertSplit(Split(entryId = id, amount = request.amount, type = SplitType.TRANSFER))
        }
        PostResult.Posted(outId)
    }

    override suspend fun edit(entryId: Long, replacement: CandidateEntry): PostResult = posting {
        val old = liveEntry(entryId)
        if (old.transferGroupId != null) reject(LedgerError.TRANSFER_NOT_EDITABLE)

        val splits = validate(replacement)
        // A repayment that changes direction settles different dues, so its rows are rebuilt.
        val keepRows = sameSplits(entryId, splits) &&
            (replacement.direction == old.direction || splits.none { it.type == SplitType.REPAYMENT })
        var plan = emptyList<List<Payment>>()
        if (!keepRows) {
            if (hasLiveSettlements(entryId)) reject(LedgerError.DUE_ALREADY_SETTLED)
            plan = planRepayments(replacement.direction, splits, editedEntryId = entryId)
        }

        store.updateEntry(
            old.copy(
                accountId = replacement.account.idOrNull(),
                occurredAt = replacement.occurredAt,
                amount = replacement.amount,
                direction = replacement.direction,
                payee = replacement.payee,
                referenceNo = replacement.referenceNo,
                note = replacement.note,
                updatedAt = clock.instant(),
            ),
        )
        // Moved to another account or turned round, it is no longer what that statement row said.
        // The row stays saved, so the same file does not bring it back.
        if (replacement.account.idOrNull() != old.accountId || replacement.direction != old.direction) {
            store.importItemOfEntry(entryId)?.let { store.updateImportItem(it.copy(entryId = null, before = null)) }
        }
        if (!keepRows) {
            store.deleteSplitsOf(entryId)
            writeSplits(entryId, splits, plan)
        }
        PostResult.Posted(entryId)
    }

    override suspend fun delete(entryId: Long): LedgerError? = changing {
        val sides = sidesOf(liveEntry(entryId)).filter { it.deletedAt == null }
        if (sides.any { hasLiveSettlements(it.id) }) reject(LedgerError.DUE_ALREADY_SETTLED)
        val now = clock.instant()
        sides.forEach { store.updateEntry(it.copy(deletedAt = now, updatedAt = now)) }
    }

    override suspend fun restore(entryId: Long): LedgerError? = changing {
        val entry = store.entry(entryId) ?: reject(LedgerError.ENTRY_NOT_FOUND)
        // Restoring something that is already live does nothing.
        val sides = sidesOf(entry).filter { it.deletedAt != null }
        sides.forEach { checkRepaymentStillFits(it.id) }
        val now = clock.instant()
        sides.forEach { store.updateEntry(it.copy(deletedAt = null, updatedAt = now)) }
    }

    override suspend fun saveAccount(account: Account): Long = store.transaction {
        if (account.id == 0L) {
            store.insertAccount(account)
        } else {
            require(store.account(account.id) != null) { "Unknown account ${account.id}" }
            store.updateAccount(account)
            account.id
        }
    }

    override suspend fun countCash(accountId: Long, actual: Money, at: Instant): Money = store.transaction {
        val account = requireNotNull(store.account(accountId)) { "Unknown account $accountId" }
        // An earlier entry would be history only and could not correct the balance.
        require(at >= account.openingAt) { "Cash was counted before the account was opened" }

        val moved = store.entriesOfAccount(accountId)
            .filter { it.deletedAt == null && it.occurredAt >= account.openingAt && it.occurredAt <= at }
            .map { Balances.signed(it) }
            .total()
        val difference = actual - (account.opening + moved)
        store.insertBalanceCheck(
            BalanceCheck(accountId = accountId, at = at, reported = actual, source = Source.MANUAL),
        )
        if (difference != Money.ZERO) {
            val amount = if (difference.isPositive) difference else -difference
            val now = clock.instant()
            val entryId = store.insertEntry(
                Entry(
                    accountId = accountId,
                    occurredAt = at,
                    amount = amount,
                    direction = if (difference.isPositive) Direction.IN else Direction.OUT,
                    payee = "Unexplained cash",
                    source = Source.MANUAL,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            store.insertSplit(Split(entryId = entryId, amount = amount, type = SplitType.UNCLEAR))
        }
        difference
    }

    override suspend fun setBudget(categoryId: Long, limit: Money?) {
        require(limit == null || limit.isPositive) { "A budget must be above zero" }
        store.transaction { store.putBudget(categoryId, limit) }
    }

    override suspend fun setSalaryDay(day: Int?) {
        require(day == null || day in 1..31) { "Not a day of the month: $day" }
        store.transaction { store.putSalaryDay(day) }
    }

    override suspend fun saveRepeating(repeating: Repeating): Long {
        require(repeating.amount.isPositive && repeating.name.isNotBlank()) { "Incomplete repeating entry" }
        return store.transaction {
            if (repeating.id == 0L) {
                store.insertRepeating(repeating)
            } else {
                store.updateRepeating(repeating)
                repeating.id
            }
        }
    }

    override suspend fun deleteRepeating(id: Long) = store.transaction { store.deleteRepeating(id) }

    override suspend fun confirmRepeating(
        id: Long,
        dueOn: LocalDate,
        accountId: Long,
        at: Instant,
    ): PostResult = posting {
        val key = "repeat:$id:$dueOn"
        val item = store.repeating(id)
        if (item == null || item.nextOn != dueOn) {
            // A second tap finds the entry the first one made.
            val saved = store.entryByKey(key) ?: reject(LedgerError.REPEAT_NOT_DUE)
            return@posting PostResult.Duplicate(saved.id)
        }
        val result = insert(
            CandidateEntry(
                account = AccountRef.ById(accountId),
                occurredAt = at,
                amount = item.amount,
                direction = Direction.OUT,
                source = Source.MANUAL,
                payee = item.name,
                splits = listOf(CandidateSplit(item.amount, SplitType.EXPENSE, categoryId = item.categoryId)),
                idempotencyKey = key,
                userConfirmed = true,
            ),
        )
        store.updateRepeating(item.copy(nextOn = item.after(dueOn)))
        result
    }

    override suspend fun skipRepeating(id: Long, dueOn: LocalDate): LedgerError? = changing {
        val item = store.repeating(id)?.takeIf { it.nextOn == dueOn } ?: reject(LedgerError.REPEAT_NOT_DUE)
        store.updateRepeating(item.copy(nextOn = item.after(dueOn)))
    }

    override suspend fun saveButton(button: QuickButton): Long {
        require(button.name.isNotBlank() && button.price?.isPositive != false) { "Incomplete button" }
        val clean = button.copy(name = button.name.trim())
        return store.transaction {
            val old = store.buttons().firstOrNull { it.id == button.id }
            if (old == null) {
                store.insertButton(clean.copy(id = 0, position = (store.buttons().maxOfOrNull { it.position } ?: -1) + 1))
            } else {
                store.updateButton(clean.copy(position = old.position))
                old.id
            }
        }
    }

    override suspend fun deleteButton(id: Long) = store.transaction { store.deleteButton(id) }

    override suspend fun moveButton(id: Long, earlier: Boolean) = store.transaction {
        val all = store.buttons()
        val from = all.indexOfFirst { it.id == id }
        val to = if (earlier) from - 1 else from + 1
        if (from >= 0 && to in all.indices) {
            store.updateButton(all[from].copy(position = all[to].position))
            store.updateButton(all[to].copy(position = all[from].position))
        }
    }

    override suspend fun hideSuggestion(name: String) = store.transaction {
        store.putHiddenSuggestions(store.hiddenSuggestions() + name.trim().lowercase())
    }

    override suspend fun saveSummary(period: String, text: String) = store.transaction {
        store.putSummaries(store.summaries().copy(writtenFor = period, text = text))
    }

    override suspend fun closeSummary(period: String) = store.transaction {
        // Old ones never come back, so a few are enough.
        val state = store.summaries()
        store.putSummaries(state.copy(closed = (state.closed + period).toList().takeLast(4).toSet()))
    }

    override suspend fun saveBatch(batch: BatchRequest, decisions: Map<Int, RowDecision>): BatchResult =
        try {
            store.transaction { BatchResult.Saved(insertBatch(batch, decisions)) }
        } catch (e: Rejection) {
            BatchResult.Rejected(e.error, e.rowNo)
        }

    /** Call only inside [saveBatch]. */
    private suspend fun insertBatch(batch: BatchRequest, decisions: Map<Int, RowDecision>): Long {
        val rows = batch.rows
        if (rows.isEmpty()) reject(LedgerError.NOTHING_TO_IMPORT)
        val numbers = rows.map { it.rowNo }.toSet()
        if (numbers.size != rows.size || numbers != decisions.keys) reject(LedgerError.ROWS_INCOMPLETE)
        rows.firstOrNull { !it.amount.isPositive }?.let { throw Rejection(LedgerError.AMOUNT_NOT_POSITIVE, it.rowNo) }
        if (store.account(batch.accountId) == null) reject(LedgerError.ACCOUNT_NOT_FOUND)
        if (store.importBatchByHash(batch.fileHash) != null) reject(LedgerError.FILE_ALREADY_IMPORTED)

        val batchId = store.insertImportBatch(
            ImportBatch(
                fileHash = batch.fileHash,
                accountId = batch.accountId,
                firstOn = rows.minOf { it.date },
                lastOn = rows.maxOf { it.date },
                opening = batch.opening,
                closing = batch.closing,
                createdAt = clock.instant(),
            ),
        )
        val fingerprints = rowFingerprints(rows)
        // Oldest first, whatever the order of the file, so that a repayment finds what it repays.
        rows.sortedWith(compareBy<StatementRow> { it.date }.thenBy { it.rowNo }).forEach { row ->
            val item = ImportItem(
                batchId = batchId,
                rowNo = row.rowNo,
                fingerprint = fingerprints.getValue(row.rowNo),
                date = row.date,
                amount = row.amount,
                direction = row.direction,
                payee = row.payee?.trim()?.ifEmpty { null },
                referenceNo = row.referenceNo?.trim()?.ifEmpty { null },
                state = ItemState.WAITING,
            )
            val id = store.insertImportItem(item)
            try {
                apply(item.copy(id = id), batch.accountId, decisions.getValue(row.rowNo))
            } catch (e: Rejection) {
                throw Rejection(e.error, row.rowNo)
            }
        }
        return batchId
    }

    override suspend fun resolveRow(itemId: Long, decision: RowDecision): LedgerError? = changing {
        val item = store.importItem(itemId) ?: reject(LedgerError.ROW_NOT_FOUND)
        if (item.state != ItemState.WAITING && item.state != ItemState.IGNORED) reject(LedgerError.ROW_ALREADY_SAVED)
        apply(item, accountOf(item), decision)
    }

    private suspend fun accountOf(item: ImportItem): Long =
        store.importBatch(item.batchId)?.accountId ?: reject(LedgerError.ROW_NOT_FOUND)

    /** Does what was decided for a row that has no entry yet. */
    private suspend fun apply(item: ImportItem, accountId: Long, decision: RowDecision) {
        val done = when (decision) {
            RowDecision.Ignore -> item.copy(state = ItemState.IGNORED)
            RowDecision.Wait -> item.copy(state = ItemState.WAITING)
            // An earlier, overlapping file brought this row in already.
            else -> if (store.importedItem(accountId, item.fingerprint) != null) {
                item.copy(state = ItemState.IGNORED)
            } else {
                when (decision) {
                    RowDecision.SaveNew -> saveRow(item, accountId)
                    is RowDecision.SaveAsTransfer -> saveRowAsTransfer(item, accountId, decision.otherAccountId)
                    is RowDecision.Join -> join(item, accountId, decision.entryId, decision.matchedBy)
                    is RowDecision.Correct -> join(
                        item, accountId, decision.entryId, MatchedBy.USER,
                        correcting = true, parts = decision.parts,
                    )
                    RowDecision.Ignore, RowDecision.Wait -> item
                }
            }
        }
        store.updateImportItem(done)
    }

    private fun keyOf(item: ImportItem, accountId: Long) = "stmt:$accountId:${item.fingerprint}"

    private fun noon(date: LocalDate): Instant = date.atTime(12, 0).atZone(zone()).toInstant()

    private fun dayOf(time: Instant): LocalDate = time.atZone(zone()).toLocalDate()

    /** The row as an entry of its own. */
    private suspend fun saveRow(item: ImportItem, accountId: Long): ImportItem {
        val plain = CandidateEntry(
            account = AccountRef.ById(accountId),
            occurredAt = noon(item.date),
            amount = item.amount,
            direction = item.direction,
            source = Source.STATEMENT,
            payee = item.payee,
            referenceNo = item.referenceNo,
            idempotencyKey = keyOf(item, accountId),
        )
        var candidate = plain
        val rule = normalisePayee(item.payee)?.let { store.payeeRule(it) }
        if (rule != null) {
            val person = rule.personId?.let { PersonRef.Existing(it) }
            val ruled = plain.copy(splits = listOf(CandidateSplit(item.amount, rule.type, rule.categoryId, person)))
            // A rule that does not fit this payment, such as more paid back than is due, leaves it unclear.
            try {
                planRepayments(ruled.direction, validate(ruled), editedEntryId = null)
                candidate = ruled
            } catch (e: Rejection) {
                // The checks write nothing, so there is nothing to undo.
            }
        }
        return when (val result = insert(candidate)) {
            is PostResult.Posted -> item.copy(state = ItemState.SAVED, entryId = result.entryId)
            is PostResult.Duplicate -> item.copy(state = ItemState.IGNORED)
            is PostResult.Rejected -> reject(result.error)
        }
    }

    private suspend fun saveRowAsTransfer(item: ImportItem, accountId: Long, otherId: Long): ImportItem {
        if (otherId == accountId) reject(LedgerError.SAME_ACCOUNT)
        if (store.account(otherId) == null) reject(LedgerError.ACCOUNT_NOT_FOUND)
        val key = keyOf(item, accountId)
        if (store.entryByKey(key) != null) return item.copy(state = ItemState.IGNORED)
        val now = clock.instant()
        val own = Entry(
            accountId = accountId,
            occurredAt = noon(item.date),
            amount = item.amount,
            direction = item.direction,
            payee = item.payee,
            referenceNo = item.referenceNo,
            source = Source.STATEMENT,
            transferGroupId = UUID.randomUUID().toString(),
            createdAt = now,
            updatedAt = now,
            idempotencyKey = key,
        )
        // The other account's own statement may name this payment differently, so its side gets
        // neither the payee nor the reference, and can be matched by amount.
        val other = own.copy(
            accountId = otherId,
            direction = if (item.direction == Direction.OUT) Direction.IN else Direction.OUT,
            payee = null,
            referenceNo = null,
            idempotencyKey = null,
        )
        val ownId = store.insertEntry(own)
        for (id in listOf(ownId, store.insertEntry(other))) {
            store.insertSplit(Split(entryId = id, amount = item.amount, type = SplitType.TRANSFER))
        }
        return item.copy(state = ItemState.SAVED, entryId = ownId)
    }

    /** Gives the entry the statement's time, payee and reference, and its amount when [correcting]. */
    private suspend fun join(
        item: ImportItem,
        accountId: Long,
        entryId: Long,
        matchedBy: MatchedBy,
        correcting: Boolean = false,
        parts: List<CandidateSplit>? = null,
    ): ImportItem {
        val entry = liveEntry(entryId)
        val theirs = normaliseReference(item.referenceNo)
        val mine = normaliseReference(entry.referenceNo)
        if (entry.accountId != accountId || entry.direction != item.direction ||
            (theirs != null && mine != null && theirs != mine) ||
            (!correcting && entry.amount != item.amount)
        ) {
            reject(LedgerError.NOT_THE_SAME_PAYMENT)
        }
        if (store.importItemOfEntry(entryId) != null) reject(LedgerError.ENTRY_ALREADY_LINKED)

        // The row has only a day, so a typed time of that day is better than none.
        val at = if (dayOf(entry.occurredAt) == item.date) entry.occurredAt else noon(item.date)
        var before = BeforeJoin(entry.occurredAt, entry.amount, entry.payee, entry.referenceNo, appliedAt = at)
        if (entry.amount != item.amount || parts != null) {
            val old = savedParts(entryId)
            val otherAt = sidesOf(entry).firstOrNull { it.id != entryId }?.occurredAt
            change(entry, item.amount, parts) { at }
            before = before.copy(parts = old, appliedParts = savedParts(entryId), otherAt = otherAt)
        }
        store.updateEntry(
            liveEntry(entryId).copy(
                occurredAt = at,
                payee = item.payee ?: entry.payee,
                referenceNo = item.referenceNo ?: entry.referenceNo,
                updatedAt = clock.instant(),
            ),
        )
        return item.copy(state = ItemState.JOINED, entryId = entryId, matchedBy = matchedBy, before = before)
    }

    override suspend fun undoJoin(entryId: Long): PostResult = posting {
        val entry = liveEntry(entryId)
        val item = store.importItemOfEntry(entryId)?.takeIf { it.state == ItemState.JOINED }
        val before = item?.before ?: reject(LedgerError.NOT_JOINED)
        val accountId = accountOf(item)

        // Only what still holds the statement's value goes back. Anything else was edited since.
        fun <T> back(now: T, written: T, old: T): T = if (now == written) old else now

        // Parts that were given by hand can change while the amount stays, so both count.
        val corrected = before.parts.isNotEmpty() && entry.amount == item.amount
        if (corrected) {
            val current = savedParts(entryId)
            val untouched = current == before.appliedParts
            if (before.amount != entry.amount || untouched) {
                val parts = partsToRestore(current, before, untouched).takeIf { entry.transferGroupId == null }
                change(entry, before.amount, parts, keepDates = !untouched) { side ->
                    if (side.id == entryId) {
                        side.occurredAt
                    } else {
                        back(side.occurredAt, before.appliedAt, before.otherAt ?: side.occurredAt)
                    }
                }
            }
        }
        store.updateEntry(
            liveEntry(entryId).copy(
                occurredAt = back(entry.occurredAt, before.appliedAt, before.occurredAt),
                payee = back(entry.payee, item.payee ?: before.payee, before.payee),
                referenceNo = back(entry.referenceNo, item.referenceNo ?: before.referenceNo, before.referenceNo),
                updatedAt = clock.instant(),
            ),
        )
        store.insertRefusedMatch(RefusedMatch(entryId, item.fingerprint))
        // Unlinked first, so that the row no longer counts as imported while it is saved again.
        val free = item.copy(state = ItemState.WAITING, entryId = null, matchedBy = null, before = null)
        store.updateImportItem(free)
        val saved = saveRow(free, accountId)
        store.updateImportItem(saved)
        PostResult.Posted(saved.entryId ?: reject(LedgerError.ROW_ALREADY_SAVED))
    }

    /** The parts to go with the old amount, keeping categories and notes changed after the correction. */
    private fun partsToRestore(current: List<SavedPart>, before: BeforeJoin, untouched: Boolean): List<CandidateSplit> {
        val old = before.parts
        val sameShape = current.size == old.size &&
            current.zip(old).all { (now, then) -> now.type == then.type && now.personId == then.personId }
        val parts = when {
            untouched -> old
            sameShape -> current.zip(old).map { (now, then) -> now.copy(amount = then.amount, expectedOn = null) }
            current.size == 1 -> listOf(current.single().copy(amount = before.amount, expectedOn = null))
            else -> old
        }
        return parts.map {
            CandidateSplit(
                amount = it.amount,
                type = it.type,
                categoryId = it.categoryId,
                person = it.personId?.let { id -> PersonRef.Existing(id) },
                note = it.note,
                expectedOn = it.expectedOn,
            )
        }
    }

    private suspend fun savedParts(entryId: Long): List<SavedPart> {
        val dues = store.duesFromEntry(entryId).associateBy { it.originSplitId }
        return store.splitsOf(entryId).sortedBy { it.id }.map {
            SavedPart(it.amount, it.type, it.categoryId, it.personId, it.note, dues[it.id]?.expectedOn)
        }
    }

    override suspend fun correct(
        entryId: Long,
        amount: Money?,
        occurredAt: Instant?,
        parts: List<CandidateSplit>?,
    ): LedgerError? = changing {
        val entry = liveEntry(entryId)
        change(entry, amount ?: entry.amount, parts) { occurredAt ?: it.occurredAt }
    }

    /** Writes a new amount and time to an entry, or to both sides of its transfer. */
    private suspend fun change(
        entry: Entry,
        amount: Money,
        parts: List<CandidateSplit>?,
        keepDates: Boolean = true,
        timeOf: (Entry) -> Instant,
    ) {
        if (!amount.isPositive) reject(LedgerError.AMOUNT_NOT_POSITIVE)
        val now = clock.instant()
        if (entry.transferGroupId != null) {
            if (parts != null) reject(LedgerError.TRANSFER_NOT_EDITABLE)
            sidesOf(entry).filter { it.deletedAt == null }.forEach { side ->
                store.updateEntry(side.copy(amount = amount, occurredAt = timeOf(side), updatedAt = now))
                store.splitsOf(side.id).forEach { store.updateSplit(it.copy(amount = amount)) }
            }
            return
        }
        if (parts != null || amount != entry.amount) divide(entry, amount, parts ?: resized(entry, amount), keepDates)
        store.updateEntry(entry.copy(amount = amount, occurredAt = timeOf(entry), updatedAt = now))
    }

    /** The single part of an entry at another amount. Several parts cannot be divided by guessing. */
    private suspend fun resized(entry: Entry, amount: Money): List<CandidateSplit> {
        val split = store.splitsOf(entry.id).singleOrNull() ?: reject(LedgerError.CHOOSE_PARTS)
        val person = split.personId?.let { PersonRef.Existing(it) }
        return listOf(CandidateSplit(amount, split.type, split.categoryId, person, split.note))
    }

    /**
     * Replaces an entry's parts. A part of the same type and person keeps its row, so that what was
     * paid back towards its due stays with it.
     */
    private suspend fun divide(entry: Entry, amount: Money, wanted: List<CandidateSplit>, keepDates: Boolean) {
        val parts = validate(
            CandidateEntry(
                account = entry.accountId?.let { AccountRef.ById(it) } ?: AccountRef.PaidByPerson,
                occurredAt = entry.occurredAt,
                amount = amount,
                direction = entry.direction,
                source = entry.source,
                splits = wanted,
                userConfirmed = true,
            ),
        )
        val old = store.splitsOf(entry.id)
        val dues = store.duesFromEntry(entry.id).associateBy { it.originSplitId }
        val paid = old.associate { split -> split.id to (dues[split.id]?.let { paidOn(it.id) } ?: Money.ZERO) }

        // Equal amounts pair first. Then the largest part takes the due with the most paid on it.
        val pairs = mutableMapOf<Int, Split>()
        val free = old.sortedByDescending { paid.getValue(it.id) }.toMutableList()
        for (equalOnly in listOf(true, false)) {
            for (i in parts.indices.sortedByDescending { parts[it].amount }) {
                if (i in pairs) continue
                val part = parts[i]
                val personId = knownPersonId(part.person)
                if (part.person != null && personId == null) continue
                val match = free.firstOrNull {
                    it.type == part.type && it.personId == personId && (!equalOnly || it.amount == part.amount)
                } ?: continue
                pairs[i] = match
                free.remove(match)
            }
        }
        if (free.any { paid.getValue(it.id).isPositive }) reject(LedgerError.DUE_ALREADY_SETTLED)
        if (pairs.any { (i, split) -> parts[i].amount < paid.getValue(split.id) }) {
            reject(LedgerError.PAID_MORE_THAN_THAT)
        }

        val settled = store.settlementsFromEntry(entry.id).map { it.dueId }.distinct()
        store.deleteSettlementsFrom(entry.id)
        free.forEach { store.deleteSplit(it.id) }
        val plan = planRepayments(entry.direction, parts, editedEntryId = entry.id, preferred = settled)
        parts.forEachIndexed { i, part ->
            val split = pairs[i]
            if (split == null) {
                writeSplits(entry.id, listOf(part), listOf(plan[i]))
                return@forEachIndexed
            }
            store.updateSplit(split.copy(amount = part.amount, categoryId = part.categoryId, note = part.note))
            dues[split.id]?.let { due ->
                val expected = if (keepDates) part.expectedOn ?: due.expectedOn else part.expectedOn
                store.updateDue(due.copy(original = part.amount, expectedOn = expected))
            }
            plan[i].forEach {
                store.insertSettlement(Settlement(dueId = it.dueId, repaymentSplitId = split.id, amount = it.amount))
            }
        }
    }

    override suspend fun savePayeeRule(rule: PayeeRule): LedgerError? = changing {
        val payee = normalisePayee(rule.payee) ?: reject(LedgerError.PAYEE_REQUIRED)
        val personId = rule.personId
        if (personId == null && rule.type in NEEDS_PERSON) reject(LedgerError.PERSON_REQUIRED)
        if (personId != null && store.people().none { it.id == personId }) reject(LedgerError.PERSON_REQUIRED)
        val old = store.payeeRule(payee)
        if (old == null) {
            store.insertPayeeRule(rule.copy(id = 0, payee = payee))
        } else {
            store.updatePayeeRule(rule.copy(id = old.id, payee = payee))
        }
    }

    override suspend fun deletePayeeRule(id: Long) = store.transaction { store.deletePayeeRule(id) }

    override suspend fun saveAccountKey(accountId: Long, digits: String): LedgerError? = changing {
        val clean = digits.trim()
        if (clean.isEmpty() || !clean.all(Char::isDigit)) reject(LedgerError.DIGITS_REQUIRED)
        if (store.account(accountId) == null) reject(LedgerError.ACCOUNT_NOT_FOUND)
        store.insertAccountKey(AccountKey(accountId, clean))
    }

    override suspend fun saveStatementLayout(headerSignature: String, mapping: String) {
        require(headerSignature.isNotBlank() && mapping.isNotBlank()) { "Incomplete layout" }
        store.transaction { store.putStatementLayout(StatementLayout(headerSignature, mapping)) }
    }

    private suspend fun posting(block: suspend () -> PostResult): PostResult =
        try {
            store.transaction(block)
        } catch (e: Rejection) {
            PostResult.Rejected(e.error)
        }

    private suspend fun changing(block: suspend () -> Unit): LedgerError? =
        try {
            store.transaction(block)
            null
        } catch (e: Rejection) {
            e.error
        }

    private fun reject(error: LedgerError): Nothing = throw Rejection(error)

    /** Checks everything except repayment limits, and returns the splits to write. */
    private suspend fun validate(candidate: CandidateEntry): List<CandidateSplit> {
        if (candidate.source == Source.VOICE && !candidate.userConfirmed) reject(LedgerError.NOT_CONFIRMED)
        val splits = candidate.splits.ifEmpty { listOf(CandidateSplit(candidate.amount, SplitType.UNCLEAR)) }
        if (!candidate.amount.isPositive || splits.any { !it.amount.isPositive }) {
            reject(LedgerError.AMOUNT_NOT_POSITIVE)
        }
        if (splits.map { it.amount }.total() != candidate.amount) reject(LedgerError.SPLITS_DO_NOT_ADD_UP)
        val accountId = candidate.account.idOrNull()
        if (accountId != null && store.account(accountId) == null) reject(LedgerError.ACCOUNT_NOT_FOUND)
        splits.forEach { validateSplit(it, accountId != null, candidate.direction) }
        return splits
    }

    private suspend fun validateSplit(split: CandidateSplit, hasAccount: Boolean, direction: Direction) {
        if (!hasAccount && split.type != SplitType.BORROWED) reject(LedgerError.ACCOUNT_NOT_FOUND)
        val directionFits = when (split.type) {
            SplitType.LENT -> direction == Direction.OUT
            // With an account it is a cash loan. Without one, a friend paid for me.
            SplitType.BORROWED -> direction == (if (hasAccount) Direction.IN else Direction.OUT)
            SplitType.INCOME -> direction == Direction.IN
            SplitType.EXPENSE, SplitType.TRANSFER, SplitType.REPAYMENT, SplitType.UNCLEAR -> true
        }
        if (!directionFits) reject(LedgerError.WRONG_DIRECTION)
        when (val person = split.person) {
            null -> if (split.type in NEEDS_PERSON) reject(LedgerError.PERSON_REQUIRED)
            is PersonRef.Existing ->
                if (store.people().none { it.id == person.id }) reject(LedgerError.PERSON_REQUIRED)
            is PersonRef.New -> if (person.name.isBlank()) reject(LedgerError.PERSON_REQUIRED)
        }
    }

    /** The person's id, or null for no person or a new name that is not saved yet. */
    private suspend fun knownPersonId(ref: PersonRef?): Long? = when (ref) {
        null -> null
        is PersonRef.Existing -> ref.id
        is PersonRef.New -> store.people()
            .firstOrNull { it.name.trim().equals(ref.name.trim(), ignoreCase = true) }
            ?.id
    }

    /**
     * Decides which dues each REPAYMENT split settles, one list per split. The entry being edited
     * is ignored: its old payments are replaced and its old dues are about to be removed.
     */
    private suspend fun planRepayments(
        direction: Direction,
        splits: List<CandidateSplit>,
        editedEntryId: Long?,
        preferred: List<Long> = emptyList(),
    ): List<List<Payment>> {
        val wanted = if (direction == Direction.IN) DueDirection.TO_RECEIVE else DueDirection.TO_PAY
        val plan = MutableList(splits.size) { emptyList<Payment>() }
        val planned = mutableMapOf<Long, Money>()
        // Splits that name a due go first, so that oldest-first cannot use up their room.
        for (i in splits.indices.sortedBy { splits[it].settlesDueId == null }) {
            val split = splits[i]
            if (split.type != SplitType.REPAYMENT) continue
            val personId = knownPersonId(split.person)
            // What a corrected repayment paid before is paid again first.
            val dues = if (personId == null) {
                emptyList()
            } else {
                openDues(personId, wanted, editedEntryId)
                    .sortedBy { preferred.indexOf(it.id).takeIf { at -> at >= 0 } ?: preferred.size }
            }
            val targets = if (split.settlesDueId == null) {
                dues
            } else {
                listOf(dues.find { it.id == split.settlesDueId } ?: reject(LedgerError.DUE_NOT_FOUND))
            }

            var rest = split.amount
            val payments = mutableListOf<Payment>()
            for (due in targets) {
                val used = planned[due.id] ?: Money.ZERO
                val pay = minOf(due.left - used, rest)
                if (!pay.isPositive) continue
                payments.add(Payment(due.id, pay))
                planned[due.id] = used + pay
                rest -= pay
            }
            if (rest.isPositive) reject(LedgerError.REPAYMENT_TOO_LARGE)
            plan[i] = payments
        }
        return plan
    }

    /** This person's dues from live entries, oldest first. */
    private suspend fun openDues(personId: Long, direction: DueDirection, editedEntryId: Long?): List<OpenDue> =
        store.duesOf(personId)
            .filter { it.direction == direction }
            .mapNotNull { due ->
                val origin = entryOfSplit(due.originSplitId)
                if (origin == null || origin.deletedAt != null || origin.id == editedEntryId) {
                    null
                } else {
                    OpenDue(due.id, origin.occurredAt, due.original - paidOn(due.id, editedEntryId))
                }
            }
            .sortedWith(compareBy<OpenDue> { it.since }.thenBy { it.id })

    private suspend fun writeSplits(entryId: Long, splits: List<CandidateSplit>, plan: List<List<Payment>>) {
        splits.forEachIndexed { index, split ->
            // Looked up one split at a time, so a new name used twice creates one person.
            val personId = split.person?.let { ref ->
                knownPersonId(ref)
                    ?: store.insertPerson(Person(name = (ref as PersonRef.New).name.trim()))
            }
            val splitId = store.insertSplit(
                Split(
                    entryId = entryId,
                    amount = split.amount,
                    type = split.type,
                    categoryId = split.categoryId,
                    personId = personId,
                    note = split.note,
                ),
            )
            val dueDirection = when (split.type) {
                SplitType.LENT -> DueDirection.TO_RECEIVE
                SplitType.BORROWED -> DueDirection.TO_PAY
                SplitType.EXPENSE, SplitType.TRANSFER, SplitType.REPAYMENT,
                SplitType.INCOME, SplitType.UNCLEAR,
                -> null
            }
            if (dueDirection != null) {
                store.insertDue(
                    Due(
                        personId = requireNotNull(personId),
                        direction = dueDirection,
                        original = split.amount,
                        expectedOn = split.expectedOn,
                        originSplitId = splitId,
                    ),
                )
            }
            plan[index].forEach {
                store.insertSettlement(Settlement(dueId = it.dueId, repaymentSplitId = splitId, amount = it.amount))
            }
        }
    }

    /** True when [replacement] would recreate the rows the entry already has. */
    private suspend fun sameSplits(entryId: Long, replacement: List<CandidateSplit>): Boolean {
        val old = store.splitsOf(entryId).sortedBy { it.id }
        if (old.size != replacement.size) return false
        val dues = store.duesFromEntry(entryId).associateBy { it.originSplitId }
        val payments = store.settlementsFromEntry(entryId).groupBy { it.repaymentSplitId }
        return old.zip(replacement).all { (split, new) ->
            val samePerson = if (new.person == null) {
                split.personId == null
            } else {
                split.personId != null && split.personId == knownPersonId(new.person)
            }
            val due = dues[split.id]
            val sameExpected = due == null || due.expectedOn == new.expectedOn
            val sameTarget = split.type != SplitType.REPAYMENT || new.settlesDueId == null ||
                payments[split.id].orEmpty().all { it.dueId == new.settlesDueId }
            split.amount == new.amount && split.type == new.type && split.categoryId == new.categoryId &&
                split.note == new.note && samePerson && sameExpected && sameTarget
        }
    }

    private suspend fun checkRepaymentStillFits(entryId: Long) {
        val payments = store.settlementsFromEntry(entryId)
        store.splitsOf(entryId).filter { it.type == SplitType.REPAYMENT }.forEach { split ->
            // Less than the split means the due it paid has since been edited away.
            val linked = payments.filter { it.repaymentSplitId == split.id }.map { it.amount }.total()
            if (linked != split.amount) reject(LedgerError.DUE_NOT_FOUND)
        }
        payments.groupBy { it.dueId }.forEach { (dueId, own) ->
            val due = store.due(dueId)
            if (due == null || entryOfSplit(due.originSplitId)?.let { it.deletedAt == null } != true) {
                reject(LedgerError.DUE_NOT_FOUND)
            }
            if (paidOn(dueId) + own.map { it.amount }.total() > due.original) {
                reject(LedgerError.REPAYMENT_TOO_LARGE)
            }
        }
    }

    /** What live entries have paid towards a due, leaving out [ignoreEntryId]. */
    private suspend fun paidOn(dueId: Long, ignoreEntryId: Long? = null): Money =
        store.settlementsOfDue(dueId)
            .filter {
                val entry = entryOfSplit(it.repaymentSplitId)
                entry != null && entry.deletedAt == null && entry.id != ignoreEntryId
            }
            .map { it.amount }
            .total()

    private suspend fun hasLiveSettlements(entryId: Long): Boolean =
        store.duesFromEntry(entryId).any { paidOn(it.id).isPositive }

    private suspend fun entryOfSplit(splitId: Long): Entry? =
        store.split(splitId)?.let { store.entry(it.entryId) }

    private suspend fun liveEntry(id: Long): Entry =
        store.entry(id)?.takeIf { it.deletedAt == null } ?: reject(LedgerError.ENTRY_NOT_FOUND)

    /** The entry itself, or both sides of its transfer. */
    private suspend fun sidesOf(entry: Entry): List<Entry> =
        entry.transferGroupId?.let { store.entriesInGroup(it) } ?: listOf(entry)

    private fun AccountRef.idOrNull(): Long? = when (this) {
        is AccountRef.ById -> id
        AccountRef.PaidByPerson -> null
    }

    private companion object {
        val NEEDS_PERSON = setOf(SplitType.LENT, SplitType.BORROWED, SplitType.REPAYMENT)
    }
}
