package com.example.data.local

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DatabaseMigrationTest {

    private val dbName = "migration_1_to_3_test.db"

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @After
    fun cleanup() {
        context().deleteDatabase(dbName)
        context().deleteDatabase("openfinance_finance.db")
        File(context().getDatabasePath("openfinance_finance.db").path + ".plaintext").delete()
        File(context().getDatabasePath("openfinance_finance.db").path + ".encrypted_tmp").delete()
    }

    @Test
    fun migrateFrom1To3PreservesExistingDataAndValidatesSchema() = runBlocking {
        val ctx = context()
        ctx.deleteDatabase(dbName)
        File(ctx.getDatabasePath(dbName).path + "-wal").delete()
        File(ctx.getDatabasePath(dbName).path + "-shm").delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createV1Schema(db)
                seedV1Rows(db)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbName)
                .callback(callback)
                .build()
        )
        helper.writableDatabase.use { db ->
            assertEquals(1, db.version)
        }
        helper.close()

        val roomDb = Room.databaseBuilder(ctx, OpenFinanceDatabase::class.java, dbName)
            .addMigrations(*OpenFinanceDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = roomDb.dao()
            val accounts = dao.getAccountsOnce()
            val categories = dao.getCategoriesOnce()
            val transactions = dao.getTransactionsOnce()
            val cards = dao.getCreditCardsOnce()

            assertEquals(1, accounts.size)
            assertEquals("HDFC Salary", accounts.single().name)
            assertEquals(250_000L, accounts.single().openingBalancePaise)
            assertEquals(0, accounts.single().interestRateBps)

            assertEquals(1, categories.size)
            assertEquals("Dining", categories.single().name)
            assertEquals("EXPENSE", categories.single().accountingRole)
            assertEquals(false, categories.single().isArchived)
            assertEquals(0, categories.single().sortOrder)
            assertNull(categories.single().parentId)

            assertEquals(1, transactions.size)
            assertEquals("Swiggy", transactions.single().merchant)
            assertEquals(42_500L, transactions.single().amountPaise)
            assertEquals("", transactions.single().tagsCsv)
            assertNull(transactions.single().warrantyUntilMillis)

            assertEquals(1, cards.size)
            assertEquals("HDFC Millennia", cards.single().nickname)
            assertNull(cards.single().lastStatementMillis)

            // Verify newly migrated v4 tables accept inserts cleanly.
            assertEquals(0, dao.getInvestmentsOnce().size)
            assertEquals(0, dao.getTransactionSplitsOnce().size)
            assertEquals(0, dao.getPersonDebtsOnce().size)

            // Verify v6 performance indices were created during migration.
            val indexNames = mutableSetOf<String>()
            roomDb.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'index'"
            ).use { cursor ->
                while (cursor.moveToNext()) indexNames += cursor.getString(0)
            }
            listOf(
                "index_transactions_paymentTarget",
                "index_transactions_accountId",
                "index_transactions_categoryId",
                "index_transactions_creditCardId",
                "index_transactions_timestampMillis",
                "index_transactions_isDeleted",
                "index_transaction_splits_transactionId",
                "index_goal_contributions_goalId"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indexNames)
            }

            // Verify v7 EPF/EPS columns exist and default cleanly.
            val salaryCols = mutableSetOf<String>()
            roomDb.openHelper.readableDatabase.query("PRAGMA table_info(salary_records)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) salaryCols += c.getString(nameIdx)
            }
            assertTrue("employeeEpfPaise" in salaryCols)
            assertTrue("employerEpfPaise" in salaryCols)
            assertTrue("epsPaise" in salaryCols)

            // Verify v8 card archival & loan status columns exist and default cleanly.
            val cardCols = mutableSetOf<String>()
            roomDb.openHelper.readableDatabase.query("PRAGMA table_info(credit_cards)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) cardCols += c.getString(nameIdx)
            }
            assertTrue("isArchived" in cardCols)
            assertEquals(false, dao.getCreditCardsOnce().single().isArchived)

            val loanCols = mutableSetOf<String>()
            roomDb.openHelper.readableDatabase.query("PRAGMA table_info(loans)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) loanCols += c.getString(nameIdx)
            }
            assertTrue("status" in loanCols)

            // Verify v9 salary_records additive columns and new Sprint 4 tables exist.
            val v9SalaryCols = mutableSetOf<String>()
            roomDb.openHelper.readableDatabase.query("PRAGMA table_info(salary_records)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) v9SalaryCols += c.getString(nameIdx)
            }
            listOf("effectiveToMillis", "payFrequency", "payDayOfMonth", "isArchived", "componentsJson").forEach { col ->
                assertTrue("Missing salary_records column $col", col in v9SalaryCols)
            }
            assertEquals(0, dao.getIncomeSourcesOnce().size)
            assertEquals(0, dao.getIncomeEntriesOnce().size)
            assertEquals(0, dao.getPayslipRecordsOnce().size)
            assertEquals(0, dao.getEpfContributionsOnce().size)
            assertEquals(11, roomDb.openHelper.readableDatabase.version)
        } finally {
            roomDb.close()
        }
    }

    /** Builds the exact v9 database from its exported schema, fills it, and opens it with today's code. */
    @Test
    fun migrateFrom9To10KeepsEveryRowAndRepairsIncomeCategories() = runBlocking {
        val ctx = context()
        ctx.deleteDatabase(dbName)
        val schema = org.json.JSONObject(File("schemas/com.example.data.local.OpenFinanceDatabase/9.json").readText()).getJSONObject("database")
        val tables = schema.getJSONArray("entities")
        val rowsBefore = mutableMapOf<String, List<String?>>()
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx).name(dbName).callback(object : SupportSQLiteOpenHelper.Callback(9) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    for (i in 0 until tables.length()) {
                        val t = tables.getJSONObject(i)
                        val name = t.getString("tableName")
                        db.execSQL(t.getString("createSql").replace("\${TABLE_NAME}", name))
                        t.optJSONArray("indices")?.let { ix -> for (k in 0 until ix.length()) db.execSQL(ix.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", name)) }
                        // One filled row per table, every column set.
                        val fields = t.getJSONArray("fields")
                        val cols = (0 until fields.length()).map { fields.getJSONObject(it) }
                        val values = cols.map { c ->
                            val col = c.getString("columnName")
                            when {
                                col == "id" -> "$name-1"
                                col == "categoryId" -> if (name == "income_sources") "cat_other_income" else "cat_refunds"
                                col == "kind" && name == "income_sources" -> "INTEREST"
                                col == "isDeleted" || col == "isDemoData" -> 0
                                c.getString("affinity") == "TEXT" -> "v-$col"
                                else -> 12345
                            }
                        }
                        db.execSQL("INSERT INTO $name (${cols.joinToString { it.getString("columnName") }}) VALUES (${cols.joinToString { "?" }})", values.toTypedArray())
                    }
                    db.execSQL("INSERT INTO transactions SELECT 'rent', amountPaise, type, timestampMillis, accountId, destinationAccountId, creditCardId, 'cat_other_income', merchant, description, paymentMethod, source, status, linkedTransactionId, receiptUri, isReviewed, notes, isCreditCardBillPayment, isDemoData, createdAt, updatedAt, revision, isDeleted, tagsCsv, warrantyUntilMillis, paymentTarget, paymentInstallment FROM transactions")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        ).use { helper ->
            val db = helper.writableDatabase
            for (i in 0 until tables.length()) tables.getJSONObject(i).getString("tableName").let { rowsBefore[it] = dump(db, it) }
        }

        val room = Room.databaseBuilder(ctx, OpenFinanceDatabase::class.java, dbName).addMigrations(*OpenFinanceDatabase.ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            val db = room.openHelper.writableDatabase
            assertEquals(11, db.version)
            for ((table, before) in rowsBefore) {
                val after = dump(db, table)
                if (table == "categories") {
                    assertTrue(after.containsAll(before))
                    assertEquals("only the category old entries point to is added", before.size + 1, after.size)
                } else {
                    if (table == "salary_records") {
                        assertEquals("only the new column, off", before.map { "$it|paidInSameMonth=0" }, after)
                        continue
                    }
                    val expected = before.map { it!!.replace("cat_refunds", "cat_refund").let { row -> if (table == "income_sources") row.replace("cat_other_income", "cat_interest") else row } }
                    // The names differ only in tables that carry a repaired category.
                    val untouched = table !in setOf("transactions", "transaction_splits", "income_sources")
                    assertEquals(table, if (untouched) before else expected, after)
                }
            }
            assertEquals("cat_other_income", room.dao().getTransactionById("rent")!!.categoryId)
            assertEquals(0, room.dao().getAllPfAccountsIncludingDeleted().size)
        } finally {
            room.close()
            ctx.deleteDatabase(dbName)
        }
    }

    private fun dump(db: SupportSQLiteDatabase, table: String): List<String> = db.query("SELECT * FROM $table ORDER BY id").use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).joinToString("|") { "${c.getColumnName(it)}=${c.getString(it)}" }) }
    }

    @Test
    fun encryptionMigratorUpgradesPlaintextV1ToLatestAndPreservesRows() = runBlocking {
        val ctx = context()
        val prodDbName = "openfinance_finance.db"
        ctx.deleteDatabase(prodDbName)
        File(ctx.getDatabasePath(prodDbName).path + "-wal").delete()
        File(ctx.getDatabasePath(prodDbName).path + "-shm").delete()

        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createV1Schema(db)
                seedV1Rows(db)
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(prodDbName)
                .callback(callback)
                .build()
        ).use { helper ->
            assertEquals(1, helper.writableDatabase.version)
        }

        // Before our fix, DatabaseEncryptionMigrator omitted MIGRATION_3_4 and MIGRATION_4_5 and crashed here.
        DatabaseEncryptionMigrator.migrateIfNeeded(
            context = ctx,
            passphrase = ByteArray(32) { 1 },
            targetFactory = FrameworkSQLiteOpenHelperFactory(),
            allowMainThreadForTests = true
        )

        val migratedDb = Room.databaseBuilder(ctx, OpenFinanceDatabase::class.java, prodDbName)
            .addMigrations(*OpenFinanceDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = migratedDb.dao()
            assertEquals(1, dao.getAccountsOnce().size)
            assertEquals("HDFC Salary", dao.getAccountsOnce().single().name)
            assertEquals(1, dao.getTransactionsOnce().size)
            assertEquals("Swiggy", dao.getTransactionsOnce().single().merchant)
            assertNull(dao.getTransactionsOnce().single().paymentTarget)
            assertEquals(0, dao.getInvestmentsOnce().size)
        } finally {
            migratedDb.close()
        }
    }

    private fun createV1Schema(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `institution` TEXT NOT NULL, `lastFourDigits` TEXT NOT NULL, `openingBalancePaise` INTEGER NOT NULL, `reconciliationOffsetPaise` INTEGER NOT NULL, `balanceProvenance` TEXT NOT NULL, `isArchived` INTEGER NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `categories` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `iconName` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `isDefault` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `transactions` (`id` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `type` TEXT NOT NULL, `timestampMillis` INTEGER NOT NULL, `accountId` TEXT, `destinationAccountId` TEXT, `creditCardId` TEXT, `categoryId` TEXT, `merchant` TEXT NOT NULL, `description` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `source` TEXT NOT NULL, `status` TEXT NOT NULL, `linkedTransactionId` TEXT, `receiptUri` TEXT, `isReviewed` INTEGER NOT NULL, `notes` TEXT NOT NULL, `isCreditCardBillPayment` INTEGER NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `credit_cards` (`id` TEXT NOT NULL, `bankName` TEXT NOT NULL, `nickname` TEXT NOT NULL, `lastFourDigits` TEXT NOT NULL, `creditLimitPaise` INTEGER NOT NULL, `billingDayOfMonth` INTEGER NOT NULL, `dueDayOfMonth` INTEGER NOT NULL, `statementBalancePaise` INTEGER NOT NULL, `minimumDuePaise` INTEGER NOT NULL, `manualOutstandingAdjustmentPaise` INTEGER NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `loans` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `lender` TEXT NOT NULL, `loanType` TEXT NOT NULL, `originalPrincipalPaise` INTEGER NOT NULL, `verifiedOutstandingPaise` INTEGER, `interestRateBps` INTEGER NOT NULL, `rateType` TEXT NOT NULL, `emiAmountPaise` INTEGER NOT NULL, `startDateMillis` INTEGER NOT NULL, `tenureMonths` INTEGER NOT NULL, `paidInstallments` INTEGER NOT NULL, `paymentDayOfMonth` INTEGER NOT NULL, `linkedAccountId` TEXT, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `salary_records` (`id` TEXT NOT NULL, `employerName` TEXT NOT NULL, `designation` TEXT NOT NULL, `effectiveDateMillis` INTEGER NOT NULL, `monthlyGrossPaise` INTEGER NOT NULL, `fixedCompensationPaise` INTEGER NOT NULL, `variableCompensationPaise` INTEGER NOT NULL, `annualCtcPaise` INTEGER NOT NULL, `actualInHandPaise` INTEGER NOT NULL, `deductionsPaise` INTEGER NOT NULL, `pfContributionPaise` INTEGER NOT NULL, `incrementPercentBps` INTEGER NOT NULL, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `budgets` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `categoryId` TEXT, `periodType` TEXT NOT NULL, `monthKey` TEXT NOT NULL, `limitPaise` INTEGER NOT NULL, `rolloverEnabled` INTEGER NOT NULL, `rolloverCarriedPaise` INTEGER NOT NULL, `alert50` INTEGER NOT NULL, `alert75` INTEGER NOT NULL, `alert90` INTEGER NOT NULL, `alert100` INTEGER NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `savings_goals` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `targetAmountPaise` INTEGER NOT NULL, `savedAmountPaise` INTEGER NOT NULL, `deadlineMillis` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `completedAtMillis` INTEGER, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `goal_contributions` (`id` TEXT NOT NULL, `goalId` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `timestampMillis` INTEGER NOT NULL, `accountId` TEXT, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `recurring_payments` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `frequency` TEXT NOT NULL, `nextDueDateMillis` INTEGER NOT NULL, `accountId` TEXT, `categoryId` TEXT, `reminderDaysBefore` INTEGER NOT NULL, `isConfirmed` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `lastPaidMillis` INTEGER, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `detection_records` (`id` TEXT NOT NULL, `rawSource` TEXT NOT NULL, `sourceLabel` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `direction` TEXT NOT NULL, `merchant` TEXT NOT NULL, `accountHint` TEXT NOT NULL, `timestampMillis` INTEGER NOT NULL, `confidencePercent` INTEGER NOT NULL, `suggestedCategoryId` TEXT, `matchedDuplicateTxId` TEXT, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `sync_outbox` (`id` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `operation` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `revision` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `syncState` TEXT NOT NULL, PRIMARY KEY(`id`))"""
        )
    }

    private fun seedV1Rows(db: SupportSQLiteDatabase) {
        db.execSQL(
            """INSERT INTO accounts (id, name, type, institution, lastFourDigits, openingBalancePaise, reconciliationOffsetPaise, balanceProvenance, isArchived, isDemoData, createdAt, updatedAt, revision, isDeleted)
               VALUES ('acc-v1', 'HDFC Salary', 'SAVINGS', 'HDFC Bank', '1234', 250000, 0, 'CALCULATED', 0, 0, 1000, 1000, 1, 0)"""
        )
        db.execSQL(
            """INSERT INTO categories (id, name, type, iconName, colorHex, isDefault, updatedAt, isDeleted)
               VALUES ('cat-v1', 'Dining', 'EXPENSE', 'restaurant', 4280391411, 1, 1000, 0)"""
        )
        db.execSQL(
            """INSERT INTO transactions (id, amountPaise, type, timestampMillis, accountId, destinationAccountId, creditCardId, categoryId, merchant, description, paymentMethod, source, status, linkedTransactionId, receiptUri, isReviewed, notes, isCreditCardBillPayment, isDemoData, createdAt, updatedAt, revision, isDeleted)
               VALUES ('tx-v1', 42500, 'EXPENSE', 2000, 'acc-v1', NULL, NULL, 'cat-v1', 'Swiggy', 'Lunch', 'UPI', 'MANUAL', 'CONFIRMED', NULL, NULL, 1, '', 0, 0, 2000, 2000, 1, 0)"""
        )
        db.execSQL(
            """INSERT INTO credit_cards (id, bankName, nickname, lastFourDigits, creditLimitPaise, billingDayOfMonth, dueDayOfMonth, statementBalancePaise, minimumDuePaise, manualOutstandingAdjustmentPaise, isDemoData, createdAt, updatedAt, revision, isDeleted)
               VALUES ('cc-v1', 'HDFC', 'HDFC Millennia', '9876', 10000000, 15, 5, 125000, 5000, 0, 0, 1000, 1000, 1, 0)"""
        )
    }
}
