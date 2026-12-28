package com.spendember.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds budgets, repeating entries and settings. Nothing that was saved before changes. */
private val ADD_PLANS = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budget` (`categoryId` INTEGER NOT NULL, `limitPaise` INTEGER NOT NULL, " +
                "PRIMARY KEY(`categoryId`), FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `repeating` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `categoryId` INTEGER, `accountId` INTEGER, " +
                "`every` TEXT NOT NULL, `startOn` TEXT NOT NULL, `nextOn` TEXT NOT NULL, " +
                "FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , " +
                "FOREIGN KEY(`accountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_repeating_categoryId` ON `repeating` (`categoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_repeating_accountId` ON `repeating` (`accountId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `setting` (`name` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`name`))",
        )
    }
}

/** Adds the user's own widget buttons. */
private val ADD_BUTTONS = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `quick_button` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `pricePaise` INTEGER, `categoryId` INTEGER, `accountId` INTEGER, " +
                "`position` INTEGER NOT NULL, " +
                "FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , " +
                "FOREIGN KEY(`accountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_quick_button_categoryId` ON `quick_button` (`categoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_quick_button_accountId` ON `quick_button` (`accountId`)")
    }
}

val MIGRATIONS = arrayOf(ADD_PLANS, ADD_BUTTONS)
