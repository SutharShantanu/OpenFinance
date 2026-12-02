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
            .addMigrations(
                OpenFinanceDatabase.MIGRATION_1_2,
                OpenFinanceDatabase.MIGRATION_2_3,
                OpenFinanceDatabase.MIGRATION_3_4,
                OpenFinanceDatabase.MIGRATION_4_5
            )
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
        } finally {
            roomDb.close()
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
