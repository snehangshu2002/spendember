package com.spendember.app.ledger

import com.spendember.app.core.Money
import com.spendember.app.core.total
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class DefaultLedgerWriter(
    private val store: LedgerStore,
    private val clock: Clock,
) : LedgerWriter {

    /** Thrown inside a transaction, so that a rejected call also rolls back. */
    private class Rejection(val error: LedgerError) : RuntimeException()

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
    ): List<List<Payment>> {
        val wanted = if (direction == Direction.IN) DueDirection.TO_RECEIVE else DueDirection.TO_PAY
        val plan = MutableList(splits.size) { emptyList<Payment>() }
        val planned = mutableMapOf<Long, Money>()
        // Splits that name a due go first, so that oldest-first cannot use up their room.
        for (i in splits.indices.sortedBy { splits[it].settlesDueId == null }) {
            val split = splits[i]
            if (split.type != SplitType.REPAYMENT) continue
            val personId = knownPersonId(split.person)
            val dues = if (personId == null) emptyList() else openDues(personId, wanted, editedEntryId)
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
