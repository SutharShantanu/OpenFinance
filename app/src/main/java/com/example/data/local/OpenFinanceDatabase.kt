package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.core.security.DatabaseKeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.GoalContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.SyncOutboxEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        CreditCardEntity::class,
        LoanEntity::class,
        SalaryRecordEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        GoalContributionEntity::class,
        RecurringPaymentEntity::class,
        DetectionRecordEntity::class,
        SyncOutboxEntity::class,
        TransactionSplitEntity::class,
        InvestmentEntity::class,
        PersonDebtEntity::class,
        IncomeSourceEntity::class,
        IncomeEntryEntity::class,
        PayslipRecordEntity::class,
        EpfContributionEntity::class,
        PfAccountEntity::class
    ],
    version = 11,
    exportSchema = true
)
abstract class OpenFinanceDatabase : RoomDatabase() {
    abstract fun dao(): OpenFinanceDao

    companion object {
        private const val DB_NAME = "openfinance_finance.db"

        @Volatile
        private var INSTANCE: OpenFinanceDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN parentId TEXT")
                db.execSQL("ALTER TABLE categories ADD COLUMN accountingRole TEXT NOT NULL DEFAULT 'EXPENSE'")
                db.execSQL("ALTER TABLE categories ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE categories ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE categories SET accountingRole = 'INCOME' WHERE type = 'INCOME'")
                db.execSQL("UPDATE categories SET accountingRole = 'DEBT_SERVICE' WHERE id = 'cat_emi'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN lastStatementMillis INTEGER")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN interestRateBps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN tagsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN warrantyUntilMillis INTEGER")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `transaction_splits` (`id` TEXT NOT NULL, `transactionId` TEXT NOT NULL, `categoryId` TEXT, `amountPaise` INTEGER NOT NULL, `note` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `investments` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `institution` TEXT NOT NULL, `schemeCode` TEXT NOT NULL, `principalPaise` INTEGER NOT NULL, `currentValuePaise` INTEGER NOT NULL, `interestRateBps` INTEGER NOT NULL, `compounding` TEXT NOT NULL, `payoutMode` TEXT NOT NULL, `startMillis` INTEGER NOT NULL, `maturityMillis` INTEGER, `units` REAL NOT NULL, `navPaise` INTEGER NOT NULL, `monthlyContributionPaise` INTEGER NOT NULL, `employerContributionPaise` INTEGER NOT NULL, `isTaxSaving` INTEGER NOT NULL, `lastNavUpdatedMillis` INTEGER, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `person_debts` (`id` TEXT NOT NULL, `personName` TEXT NOT NULL, `direction` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `settledPaise` INTEGER NOT NULL, `dueMillis` INTEGER, `linkedTransactionId` TEXT, `note` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN paymentTarget TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN paymentInstallment INTEGER")
                db.execSQL("CREATE INDEX index_transactions_paymentTarget ON transactions(paymentTarget)")
                db.execSQL("ALTER TABLE loans ADD COLUMN verifiedAsOfMillis INTEGER")
                db.execSQL("UPDATE loans SET verifiedAsOfMillis = updatedAt WHERE verifiedOutstandingPaise IS NOT NULL")
                migratePaymentNotes(db)
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_paymentTarget ON transactions(paymentTarget)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_accountId ON transactions(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_categoryId ON transactions(categoryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_creditCardId ON transactions(creditCardId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_timestampMillis ON transactions(timestampMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_isDeleted ON transactions(isDeleted)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_splits_transactionId ON transaction_splits(transactionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_goal_contributions_goalId ON goal_contributions(goalId)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE salary_records ADD COLUMN employeeEpfPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE salary_records ADD COLUMN employerEpfPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE salary_records ADD COLUMN epsPaise INTEGER NOT NULL DEFAULT 0")
                // Preserve existing legacy pfContributionPaise into employeeEpfPaise for rows that had it.
                db.execSQL("UPDATE salary_records SET employeeEpfPaise = pfContributionPaise WHERE employeeEpfPaise = 0 AND pfContributionPaise > 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE loans ADD COLUMN status TEXT NOT NULL DEFAULT 'ACTIVE'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE salary_records ADD COLUMN effectiveToMillis INTEGER")
                db.execSQL("ALTER TABLE salary_records ADD COLUMN payFrequency TEXT NOT NULL DEFAULT 'MONTHLY'")
                db.execSQL("ALTER TABLE salary_records ADD COLUMN payDayOfMonth INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE salary_records ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE salary_records ADD COLUMN componentsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `income_sources` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, `expectedAmountPaise` INTEGER NOT NULL, `frequency` TEXT NOT NULL, `expectedDayOfMonth` INTEGER NOT NULL, `nextExpectedDateMillis` INTEGER, `accountId` TEXT, `categoryId` TEXT, `isArchived` INTEGER NOT NULL, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `income_entries` (`id` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `periodKey` TEXT NOT NULL, `expectedAmountPaise` INTEGER NOT NULL, `receivedAmountPaise` INTEGER NOT NULL, `expectedDateMillis` INTEGER NOT NULL, `receivedDateMillis` INTEGER, `status` TEXT NOT NULL, `linkedTransactionId` TEXT, `accountId` TEXT, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_entries_sourceId` ON `income_entries` (`sourceId`)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `payslip_records` (`id` TEXT NOT NULL, `salaryRecordId` TEXT, `employerName` TEXT NOT NULL, `monthKey` TEXT NOT NULL, `source` TEXT NOT NULL, `localFileName` TEXT NOT NULL, `localFilePath` TEXT, `driveFileId` TEXT, `grossPaise` INTEGER, `totalDeductionsPaise` INTEGER, `netPaise` INTEGER, `employeeEpfPaise` INTEGER, `employerEpfPaise` INTEGER, `epsPaise` INTEGER, `variablePaise` INTEGER, `bonusPaise` INTEGER, `reimbursementPaise` INTEGER, `isLocked` INTEGER NOT NULL, `reviewedByUser` INTEGER NOT NULL, `reconciliationStatus` TEXT NOT NULL, `notes` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payslip_records_monthKey` ON `payslip_records` (`monthKey`)")
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `epf_contributions` (`id` TEXT NOT NULL, `monthKey` TEXT NOT NULL, `employerName` TEXT NOT NULL, `epfWagePaise` INTEGER NOT NULL, `epsWagePaise` INTEGER NOT NULL, `employeeEpfPaise` INTEGER NOT NULL, `employerEpfPaise` INTEGER NOT NULL, `epsPaise` INTEGER NOT NULL, `source` TEXT NOT NULL, `isEstimated` INTEGER NOT NULL, `auditNote` TEXT NOT NULL, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_epf_contributions_monthKey` ON `epf_contributions` (`monthKey`)")
            }
        }

        /** Adds the optional PF account facts and makes the income categories written by v9 builds valid. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `pf_accounts` (`id` TEXT NOT NULL, `establishmentName` TEXT NOT NULL, `uanLastFour` TEXT, `openingBalancePaise` INTEGER, `openingBalanceDate` TEXT, `isDemoData` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"""
                )
                repairIncomeCategories(db)
            }
        }

        /** Existing salary records keep the timing the app always used: paid in the following month. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE salary_records ADD COLUMN paidInSameMonth INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11
        )

        internal const val FILE_NAME = DB_NAME

        fun getInstance(context: Context): OpenFinanceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildEncrypted(context.applicationContext).also { INSTANCE = it }
            }
        }

        /** Isolated transient in-memory database used for Decoy PIN sessions. */
        fun buildInMemory(context: Context): OpenFinanceDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, OpenFinanceDatabase::class.java)
                .build()

        private fun buildEncrypted(context: Context): OpenFinanceDatabase =
            Room.databaseBuilder(context, OpenFinanceDatabase::class.java, DB_NAME)
                .openHelperFactory(LazyOpenHelperFactory { configuration ->
                    System.loadLibrary("sqlcipher")
                    val passphrase = DatabaseKeyManager.getPassphrase(context)
                    if (!DatabaseKeyManager.isEncrypted(context)) {
                        DatabaseEncryptionMigrator.migrateIfNeeded(context, passphrase)
                        DatabaseKeyManager.markEncrypted(context)
                    } else {
                        DatabaseEncryptionMigrator.cleanupAfterSuccess(context)
                    }
                    SupportOpenHelperFactory(passphrase).create(configuration)
                })
                .addMigrations(*ALL_MIGRATIONS)
                .build()
    }
}
