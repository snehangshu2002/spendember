package com.moneytrail.app.data

import androidx.room.withTransaction
import com.moneytrail.app.data.db.MoneyDatabase
import com.moneytrail.app.data.db.toEntity
import com.moneytrail.app.data.db.toModel
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.BalanceCheck
import com.moneytrail.app.ledger.Due
import com.moneytrail.app.ledger.Entry
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ledger.LedgerStore
import com.moneytrail.app.ledger.Person
import com.moneytrail.app.ledger.Settlement
import com.moneytrail.app.ledger.Split
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class RoomLedgerStore(private val db: MoneyDatabase) : LedgerStore {
    private val dao = db.ledgerDao()

    // One signal for all tables, then one transaction to read them, so no half-written state is seen.
    override val snapshot: Flow<LedgerSnapshot> = db.invalidationTracker
        .createFlow("account", "entry", "split", "person", "due", "settlement", "category")
        .conflate()
        .map { readSnapshot() }
        .flowOn(Dispatchers.IO)
        .conflate()

    private suspend fun readSnapshot(): LedgerSnapshot = db.withTransaction {
        LedgerSnapshot(
            accounts = dao.accounts().map { it.toModel() },
            entries = dao.entries().map { it.toModel() },
            splits = dao.splits().map { it.toModel() },
            people = dao.people().map { it.toModel() },
            dues = dao.dues().map { it.toModel() },
            settlements = dao.settlements().map { it.toModel() },
            categories = dao.categories().map { it.toModel() },
        )
    }

    override suspend fun <T> transaction(block: suspend () -> T): T = db.withTransaction { block() }

    override suspend fun account(id: Long): Account? = dao.account(id)?.toModel()

    override suspend fun entry(id: Long): Entry? = dao.entry(id)?.toModel()

    override suspend fun entryByKey(idempotencyKey: String): Entry? =
        dao.entryByKey(idempotencyKey)?.toModel()

    override suspend fun entriesInGroup(transferGroupId: String): List<Entry> =
        dao.entriesInGroup(transferGroupId).map { it.toModel() }

    override suspend fun entriesOfAccount(accountId: Long): List<Entry> =
        dao.entriesOfAccount(accountId).map { it.toModel() }

    override suspend fun split(id: Long): Split? = dao.split(id)?.toModel()

    override suspend fun splitsOf(entryId: Long): List<Split> = dao.splitsOf(entryId).map { it.toModel() }

    override suspend fun people(): List<Person> = dao.people().map { it.toModel() }

    override suspend fun due(id: Long): Due? = dao.due(id)?.toModel()

    override suspend fun duesOf(personId: Long): List<Due> = dao.duesOf(personId).map { it.toModel() }

    override suspend fun duesFromEntry(entryId: Long): List<Due> =
        dao.duesFromEntry(entryId).map { it.toModel() }

    override suspend fun settlementsOfDue(dueId: Long): List<Settlement> =
        dao.settlementsOfDue(dueId).map { it.toModel() }

    override suspend fun settlementsFromEntry(entryId: Long): List<Settlement> =
        dao.settlementsFromEntry(entryId).map { it.toModel() }

    override suspend fun insertAccount(account: Account): Long = dao.insertAccount(account.toEntity())

    override suspend fun updateAccount(account: Account) = dao.updateAccount(account.toEntity())

    override suspend fun insertEntry(entry: Entry): Long = dao.insertEntry(entry.toEntity())

    override suspend fun updateEntry(entry: Entry) = dao.updateEntry(entry.toEntity())

    override suspend fun insertSplit(split: Split): Long = dao.insertSplit(split.toEntity())

    override suspend fun insertPerson(person: Person): Long = dao.insertPerson(person.toEntity())

    override suspend fun insertDue(due: Due): Long = dao.insertDue(due.toEntity())

    override suspend fun insertSettlement(settlement: Settlement): Long =
        dao.insertSettlement(settlement.toEntity())

    override suspend fun insertBalanceCheck(check: BalanceCheck): Long =
        dao.insertBalanceCheck(check.toEntity())

    // Order matters: each step removes rows that point at the next one.
    override suspend fun deleteSplitsOf(entryId: Long) = db.withTransaction {
        dao.deleteSettlementsTouching(entryId)
        dao.deleteDuesFrom(entryId)
        dao.deleteSplits(entryId)
    }
}
