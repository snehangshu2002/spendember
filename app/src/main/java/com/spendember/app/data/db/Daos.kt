package com.spendember.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert

@Dao
interface LedgerDao {
    @Query("SELECT * FROM account ORDER BY id")
    suspend fun accounts(): List<AccountEntity>

    @Query("SELECT * FROM entry ORDER BY id")
    suspend fun entries(): List<EntryEntity>

    @Query("SELECT * FROM split ORDER BY id")
    suspend fun splits(): List<SplitEntity>

    @Query("SELECT * FROM person ORDER BY id")
    suspend fun people(): List<PersonEntity>

    @Query("SELECT * FROM due ORDER BY id")
    suspend fun dues(): List<DueEntity>

    @Query("SELECT * FROM settlement ORDER BY id")
    suspend fun settlements(): List<SettlementEntity>

    @Query("SELECT * FROM category ORDER BY id")
    suspend fun categories(): List<CategoryEntity>

    @Query("SELECT * FROM budget ORDER BY categoryId")
    suspend fun budgets(): List<BudgetEntity>

    @Query("SELECT * FROM repeating ORDER BY id")
    suspend fun repeating(): List<RepeatingEntity>

    @Query("SELECT * FROM repeating WHERE id = :id")
    suspend fun repeating(id: Long): RepeatingEntity?

    @Query("SELECT * FROM quick_button ORDER BY position, id")
    suspend fun buttons(): List<QuickButtonEntity>

    @Insert
    suspend fun insertButton(button: QuickButtonEntity): Long

    @Update
    suspend fun updateButton(button: QuickButtonEntity)

    @Query("DELETE FROM quick_button WHERE id = :id")
    suspend fun deleteButton(id: Long)

    @Query("SELECT value FROM setting WHERE name = :name")
    suspend fun setting(name: String): String?

    @Upsert
    suspend fun putBudget(budget: BudgetEntity)

    @Query("DELETE FROM budget WHERE categoryId = :categoryId")
    suspend fun deleteBudget(categoryId: Long)

    @Insert
    suspend fun insertRepeating(repeating: RepeatingEntity): Long

    @Update
    suspend fun updateRepeating(repeating: RepeatingEntity)

    @Query("DELETE FROM repeating WHERE id = :id")
    suspend fun deleteRepeating(id: Long)

    @Upsert
    suspend fun putSetting(setting: SettingEntity)

    @Query("DELETE FROM setting WHERE name = :name")
    suspend fun deleteSetting(name: String)

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun account(id: Long): AccountEntity?

    @Query("SELECT * FROM entry WHERE id = :id")
    suspend fun entry(id: Long): EntryEntity?

    @Query("SELECT * FROM entry WHERE idempotencyKey = :key")
    suspend fun entryByKey(key: String): EntryEntity?

    @Query("SELECT * FROM entry WHERE transferGroupId = :groupId ORDER BY id")
    suspend fun entriesInGroup(groupId: String): List<EntryEntity>

    @Query("SELECT * FROM entry WHERE accountId = :accountId ORDER BY id")
    suspend fun entriesOfAccount(accountId: Long): List<EntryEntity>

    @Query("SELECT * FROM split WHERE id = :id")
    suspend fun split(id: Long): SplitEntity?

    @Query("SELECT * FROM split WHERE entryId = :entryId ORDER BY id")
    suspend fun splitsOf(entryId: Long): List<SplitEntity>

    @Query("SELECT * FROM due WHERE id = :id")
    suspend fun due(id: Long): DueEntity?

    @Query("SELECT * FROM due WHERE personId = :personId ORDER BY id")
    suspend fun duesOf(personId: Long): List<DueEntity>

    @Query(
        "SELECT * FROM due WHERE originSplitId IN " +
            "(SELECT id FROM split WHERE entryId = :entryId) ORDER BY id",
    )
    suspend fun duesFromEntry(entryId: Long): List<DueEntity>

    @Query("SELECT * FROM settlement WHERE dueId = :dueId ORDER BY id")
    suspend fun settlementsOfDue(dueId: Long): List<SettlementEntity>

    @Query(
        "SELECT * FROM settlement WHERE repaymentSplitId IN " +
            "(SELECT id FROM split WHERE entryId = :entryId) ORDER BY id",
    )
    suspend fun settlementsFromEntry(entryId: Long): List<SettlementEntity>

    @Insert
    suspend fun insertAccount(account: AccountEntity): Long

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Insert
    suspend fun insertEntry(entry: EntryEntity): Long

    @Update
    suspend fun updateEntry(entry: EntryEntity)

    @Insert
    suspend fun insertSplit(split: SplitEntity): Long

    @Insert
    suspend fun insertPerson(person: PersonEntity): Long

    @Insert
    suspend fun insertDue(due: DueEntity): Long

    @Insert
    suspend fun insertSettlement(settlement: SettlementEntity): Long

    @Insert
    suspend fun insertBalanceCheck(check: BalanceCheckEntity): Long

    /** Settlements the entry paid, and settlements against dues the entry created. */
    @Query(
        "DELETE FROM settlement WHERE repaymentSplitId IN " +
            "(SELECT id FROM split WHERE entryId = :entryId) " +
            "OR dueId IN (SELECT id FROM due WHERE originSplitId IN " +
            "(SELECT id FROM split WHERE entryId = :entryId))",
    )
    suspend fun deleteSettlementsTouching(entryId: Long)

    @Query("DELETE FROM due WHERE originSplitId IN (SELECT id FROM split WHERE entryId = :entryId)")
    suspend fun deleteDuesFrom(entryId: Long)

    @Query("DELETE FROM split WHERE entryId = :entryId")
    suspend fun deleteSplits(entryId: Long)

    @Update
    suspend fun updateSplit(split: SplitEntity)

    @Update
    suspend fun updateDue(due: DueEntity)

    @Query(
        "DELETE FROM settlement WHERE repaymentSplitId = :splitId " +
            "OR dueId IN (SELECT id FROM due WHERE originSplitId = :splitId)",
    )
    suspend fun deleteSettlementsOfSplit(splitId: Long)

    @Query("DELETE FROM due WHERE originSplitId = :splitId")
    suspend fun deleteDuesOfSplit(splitId: Long)

    @Query("DELETE FROM split WHERE id = :id")
    suspend fun deleteSplit(id: Long)

    @Query("DELETE FROM settlement WHERE repaymentSplitId IN (SELECT id FROM split WHERE entryId = :entryId)")
    suspend fun deleteSettlementsFrom(entryId: Long)

    @Query("SELECT * FROM account_key ORDER BY accountId, digits")
    suspend fun accountKeys(): List<AccountKeyEntity>

    @Query("SELECT * FROM import_batch ORDER BY id")
    suspend fun importBatches(): List<ImportBatchEntity>

    @Query("SELECT * FROM import_item ORDER BY id")
    suspend fun importItems(): List<ImportItemEntity>

    @Query("SELECT * FROM payee_rule ORDER BY id")
    suspend fun payeeRules(): List<PayeeRuleEntity>

    @Query("SELECT * FROM statement_layout ORDER BY headerSignature")
    suspend fun statementLayouts(): List<StatementLayoutEntity>

    @Query("SELECT * FROM refused_match ORDER BY entryId, fingerprint")
    suspend fun refusedMatches(): List<RefusedMatchEntity>

    @Query("SELECT * FROM import_batch WHERE id = :id")
    suspend fun importBatch(id: Long): ImportBatchEntity?

    @Query("SELECT * FROM import_batch WHERE fileHash = :fileHash")
    suspend fun importBatchByHash(fileHash: String): ImportBatchEntity?

    @Insert
    suspend fun insertImportBatch(batch: ImportBatchEntity): Long

    @Query("SELECT * FROM import_item WHERE id = :id")
    suspend fun importItem(id: Long): ImportItemEntity?

    @Query("SELECT * FROM import_item WHERE entryId = :entryId")
    suspend fun importItemOfEntry(entryId: Long): ImportItemEntity?

    @Query(
        "SELECT * FROM import_item WHERE fingerprint = :fingerprint AND state IN ('SAVED', 'JOINED') " +
            "AND batchId IN (SELECT id FROM import_batch WHERE accountId = :accountId) LIMIT 1",
    )
    suspend fun importedItem(accountId: Long, fingerprint: String): ImportItemEntity?

    @Insert
    suspend fun insertImportItem(item: ImportItemEntity): Long

    @Update
    suspend fun updateImportItem(item: ImportItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRefusedMatch(refused: RefusedMatchEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAccountKey(key: AccountKeyEntity)

    @Query("SELECT * FROM payee_rule WHERE payee = :payee")
    suspend fun payeeRule(payee: String): PayeeRuleEntity?

    @Insert
    suspend fun insertPayeeRule(rule: PayeeRuleEntity): Long

    @Update
    suspend fun updatePayeeRule(rule: PayeeRuleEntity)

    @Query("DELETE FROM payee_rule WHERE id = :id")
    suspend fun deletePayeeRule(id: Long)

    @Upsert
    suspend fun putStatementLayout(layout: StatementLayoutEntity)
}
