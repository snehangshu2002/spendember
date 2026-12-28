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

/** Adds what importing statements keeps. Nothing that was saved before changes. */
private val ADD_IMPORTS = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `account_key` (`accountId` INTEGER NOT NULL, `digits` TEXT NOT NULL, " +
                "PRIMARY KEY(`accountId`, `digits`), " +
                "FOREIGN KEY(`accountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `import_batch` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`fileHash` TEXT NOT NULL, `accountId` INTEGER NOT NULL, `firstOn` TEXT NOT NULL, " +
                "`lastOn` TEXT NOT NULL, `openingPaise` INTEGER, `closingPaise` INTEGER, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`accountId`) REFERENCES `account`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_batch_fileHash` ON `import_batch` (`fileHash`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_batch_accountId` ON `import_batch` (`accountId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `import_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`batchId` INTEGER NOT NULL, `rowNo` INTEGER NOT NULL, `fingerprint` TEXT NOT NULL, " +
                "`onDate` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `direction` TEXT NOT NULL, `payee` TEXT, " +
                "`referenceNo` TEXT, `state` TEXT NOT NULL, `entryId` INTEGER, `matchedBy` TEXT, `beforeAt` INTEGER, " +
                "`beforeAmountPaise` INTEGER, `beforePayee` TEXT, `beforeReferenceNo` TEXT, `beforeParts` TEXT, " +
                "`appliedAt` INTEGER, `appliedParts` TEXT, `beforeOtherAt` INTEGER, " +
                "FOREIGN KEY(`batchId`) REFERENCES `import_batch`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , " +
                "FOREIGN KEY(`entryId`) REFERENCES `entry`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_import_item_batchId_rowNo` ON `import_item` (`batchId`, `rowNo`)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_import_item_entryId` ON `import_item` (`entryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_item_fingerprint` ON `import_item` (`fingerprint`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `payee_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`payee` TEXT NOT NULL, `type` TEXT NOT NULL, `categoryId` INTEGER, `personId` INTEGER, " +
                "FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , " +
                "FOREIGN KEY(`personId`) REFERENCES `person`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payee_rule_payee` ON `payee_rule` (`payee`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payee_rule_categoryId` ON `payee_rule` (`categoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payee_rule_personId` ON `payee_rule` (`personId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `statement_layout` (`headerSignature` TEXT NOT NULL, " +
                "`mapping` TEXT NOT NULL, PRIMARY KEY(`headerSignature`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `refused_match` (`entryId` INTEGER NOT NULL, `fingerprint` TEXT NOT NULL, " +
                "PRIMARY KEY(`entryId`, `fingerprint`), " +
                "FOREIGN KEY(`entryId`) REFERENCES `entry`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
    }
}

val MIGRATIONS = arrayOf(ADD_PLANS, ADD_BUTTONS, ADD_IMPORTS)
