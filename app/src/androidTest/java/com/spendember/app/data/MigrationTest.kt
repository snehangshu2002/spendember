package com.spendember.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spendember.app.data.db.MIGRATIONS
import com.spendember.app.data.db.MoneyDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val DB = "migration-test.db"

/** An update must keep every saved entry. Add a test here for each new database version. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), MoneyDatabase::class.java)

    @Test
    fun version1KeepsItsDataAndGetsPlans() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO category (id, name, icon) VALUES (1, 'Food', '')")
            db.execSQL("INSERT INTO account (id, name, kind, openingPaise, openingAt) VALUES (1, 'Cash', 'CASH', 5000, 0)")
            db.execSQL(
                "INSERT INTO entry (id, accountId, occurredAt, amountPaise, direction, source, createdAt, updatedAt) " +
                    "VALUES (1, 1, 10, 2000, 'OUT', 'MANUAL', 10, 10)",
            )
            db.execSQL("INSERT INTO split (id, entryId, amountPaise, type, categoryId) VALUES (1, 1, 2000, 'EXPENSE', 1)")
        }

        // Compares every table with what this version of the app expects.
        helper.runMigrationsAndValidate(DB, 2, true, *MIGRATIONS).use { db ->
            db.query("SELECT amountPaise FROM entry").use { rows ->
                assertEquals(1, rows.count)
                rows.moveToFirst()
                assertEquals(2000, rows.getLong(0))
            }
            db.execSQL("INSERT INTO budget (categoryId, limitPaise) VALUES (1, 300000)")
            db.execSQL("INSERT INTO setting (name, value) VALUES ('salaryDay', '1')")
        }
    }

    @Test
    fun version2KeepsItsPlansAndGetsButtons() {
        helper.createDatabase(DB, 2).use { db ->
            db.execSQL("INSERT INTO category (id, name, icon) VALUES (1, 'Food', '')")
            db.execSQL("INSERT INTO budget (categoryId, limitPaise) VALUES (1, 300000)")
        }

        helper.runMigrationsAndValidate(DB, 3, true, *MIGRATIONS).use { db ->
            db.query("SELECT limitPaise FROM budget").use { rows ->
                assertEquals(1, rows.count)
                rows.moveToFirst()
                assertEquals(300000, rows.getLong(0))
            }
            db.execSQL("INSERT INTO quick_button (name, categoryId, position) VALUES ('Coffee', 1, 0)")
        }
    }

    @Test
    fun everyOlderVersionReachesImportsWithItsDataUnchanged() {
        for (version in 1..3) {
            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(DB)
            helper.createDatabase(DB, version).use { db ->
                db.execSQL("INSERT INTO category (id, name, icon) VALUES (1, 'Food', '')")
                db.execSQL(
                    "INSERT INTO account (id, name, kind, openingPaise, openingAt) VALUES (1, 'Cash', 'CASH', 5000, 0)",
                )
                db.execSQL(
                    "INSERT INTO entry (id, accountId, occurredAt, amountPaise, direction, source, createdAt, updatedAt) " +
                        "VALUES (1, 1, 10, 2000, 'OUT', 'MANUAL', 10, 10)",
                )
                db.execSQL(
                    "INSERT INTO split (id, entryId, amountPaise, type, categoryId) VALUES (1, 1, 2000, 'EXPENSE', 1)",
                )
            }

            helper.runMigrationsAndValidate(DB, 4, true, *MIGRATIONS).use { db ->
                db.query("SELECT occurredAt, amountPaise, updatedAt FROM entry").use { rows ->
                    assertEquals(1, rows.count)
                    rows.moveToFirst()
                    assertEquals(listOf(10L, 2000L, 10L), (0..2).map { rows.getLong(it) })
                }
                db.query("SELECT amountPaise FROM split").use { rows ->
                    rows.moveToFirst()
                    assertEquals(2000, rows.getLong(0))
                }
                db.execSQL("INSERT INTO account_key (accountId, digits) VALUES (1, '1234')")
                db.execSQL(
                    "INSERT INTO import_batch (id, fileHash, accountId, firstOn, lastOn, createdAt) " +
                        "VALUES (1, 'h', 1, '2026-01-01', '2026-01-31', 0)",
                )
                db.execSQL(
                    "INSERT INTO import_item (batchId, rowNo, fingerprint, onDate, amountPaise, direction, state, entryId) " +
                        "VALUES (1, 1, 'f', '2026-01-01', 2000, 'OUT', 'SAVED', 1)",
                )
                db.execSQL("INSERT INTO payee_rule (payee, type, categoryId) VALUES ('tea', 'EXPENSE', 1)")
                db.execSQL("INSERT INTO statement_layout (headerSignature, mapping) VALUES ('a', 'b')")
                db.execSQL("INSERT INTO refused_match (entryId, fingerprint) VALUES (1, 'f')")
            }
        }
    }
}
