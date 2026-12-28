package com.spendember.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

const val SCHEMA_VERSION = 4

/** Schema changes need a new version and a migration. Never fall back to destructive migration. */
@Database(
    entities = [
        AccountEntity::class,
        EntryEntity::class,
        SplitEntity::class,
        PersonEntity::class,
        DueEntity::class,
        SettlementEntity::class,
        CategoryEntity::class,
        BalanceCheckEntity::class,
        BudgetEntity::class,
        RepeatingEntity::class,
        SettingEntity::class,
        QuickButtonEntity::class,
        AccountKeyEntity::class,
        ImportBatchEntity::class,
        ImportItemEntity::class,
        PayeeRuleEntity::class,
        StatementLayoutEntity::class,
        RefusedMatchEntity::class,
    ],
    version = SCHEMA_VERSION,
    exportSchema = true,
)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
}
