package com.spendember.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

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
    ],
    version = 3,
    exportSchema = true,
)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
}
