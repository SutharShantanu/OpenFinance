package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.GoalContributionEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.SyncOutboxEntity
import com.example.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OpenFinanceDao {

    // Accounts
    @Query("SELECT * FROM accounts WHERE isDeleted = 0 ORDER BY isArchived ASC, createdAt ASC")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isDeleted = 0")
    suspend fun getAccountsOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts")
    suspend fun getAllAccountsIncludingDeleted(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccounts(accounts: List<AccountEntity>)

    // Categories
    @Query("SELECT * FROM categories WHERE isDeleted = 0 AND isArchived = 0 ORDER BY type ASC, sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE isDeleted = 0")
    suspend fun getCategoriesOnce(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    // Transactions
    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY timestampMillis DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY timestampMillis DESC")
    suspend fun getTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(transactions: List<TransactionEntity>)

    // Credit Cards
    @Query("SELECT * FROM credit_cards WHERE isDeleted = 0 ORDER BY createdAt ASC")
    fun observeCreditCards(): Flow<List<CreditCardEntity>>

    @Query("SELECT * FROM credit_cards WHERE isDeleted = 0")
    suspend fun getCreditCardsOnce(): List<CreditCardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreditCard(card: CreditCardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreditCards(cards: List<CreditCardEntity>)

    // Loans
    @Query("SELECT * FROM loans WHERE isDeleted = 0 ORDER BY startDateMillis DESC")
    fun observeLoans(): Flow<List<LoanEntity>>

    @Query("SELECT * FROM loans WHERE isDeleted = 0")
    suspend fun getLoansOnce(): List<LoanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoan(loan: LoanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoans(loans: List<LoanEntity>)

    // Salary Records
    @Query("SELECT * FROM salary_records WHERE isDeleted = 0 ORDER BY effectiveDateMillis DESC")
    fun observeSalaryRecords(): Flow<List<SalaryRecordEntity>>

    @Query("SELECT * FROM salary_records WHERE isDeleted = 0 ORDER BY effectiveDateMillis DESC")
    suspend fun getSalaryRecordsOnce(): List<SalaryRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSalaryRecord(record: SalaryRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSalaryRecords(records: List<SalaryRecordEntity>)

    // Budgets
    @Query("SELECT * FROM budgets WHERE isDeleted = 0 ORDER BY monthKey DESC, name ASC")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE isDeleted = 0")
    suspend fun getBudgetsOnce(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgets(budgets: List<BudgetEntity>)

    // Savings Goals & Contributions
    @Query("SELECT * FROM savings_goals WHERE isDeleted = 0 ORDER BY isCompleted ASC, deadlineMillis ASC")
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE isDeleted = 0")
    suspend fun getSavingsGoalsOnce(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsGoal(goal: SavingsGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavingsGoals(goals: List<SavingsGoalEntity>)

    @Query("SELECT * FROM goal_contributions ORDER BY timestampMillis DESC")
    fun observeGoalContributions(): Flow<List<GoalContributionEntity>>

    @Query("SELECT * FROM goal_contributions ORDER BY timestampMillis DESC")
    suspend fun getGoalContributionsOnce(): List<GoalContributionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoalContribution(contribution: GoalContributionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoalContributions(contributions: List<GoalContributionEntity>)

    // Recurring Payments
    @Query("SELECT * FROM recurring_payments WHERE isDeleted = 0 ORDER BY nextDueDateMillis ASC")
    fun observeRecurringPayments(): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments WHERE isDeleted = 0")
    suspend fun getRecurringPaymentsOnce(): List<RecurringPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringPayment(payment: RecurringPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringPayments(payments: List<RecurringPaymentEntity>)

    // Detections
    @Query("SELECT * FROM detection_records ORDER BY timestampMillis DESC")
    fun observeDetections(): Flow<List<DetectionRecordEntity>>

    @Query("SELECT * FROM detection_records ORDER BY timestampMillis DESC")
    suspend fun getDetectionsOnce(): List<DetectionRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDetection(detection: DetectionRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDetections(detections: List<DetectionRecordEntity>)

    // Sync Outbox
    @Query("SELECT * FROM sync_outbox ORDER BY createdAt DESC")
    fun observeSyncOutbox(): Flow<List<SyncOutboxEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncOutbox(item: SyncOutboxEntity)

    @Query("UPDATE sync_outbox SET syncState = :state WHERE id = :id")
    suspend fun updateSyncOutboxState(id: String, state: String)

    @Query("DELETE FROM sync_outbox")
    suspend fun clearSyncOutbox()

    // Demo Data Cleanup
    @Query("DELETE FROM accounts WHERE isDemoData = 1")
    suspend fun deleteDemoAccounts()

    @Query("DELETE FROM transactions WHERE isDemoData = 1")
    suspend fun deleteDemoTransactions()

    @Query("DELETE FROM credit_cards WHERE isDemoData = 1")
    suspend fun deleteDemoCreditCards()

    @Query("DELETE FROM loans WHERE isDemoData = 1")
    suspend fun deleteDemoLoans()

    @Query("DELETE FROM salary_records WHERE isDemoData = 1")
    suspend fun deleteDemoSalaries()

    @Query("DELETE FROM budgets WHERE isDemoData = 1")
    suspend fun deleteDemoBudgets()

    @Query("DELETE FROM savings_goals WHERE isDemoData = 1")
    suspend fun deleteDemoGoals()

    @Query("DELETE FROM goal_contributions WHERE isDemoData = 1")
    suspend fun deleteDemoGoalContributions()

    @Query("DELETE FROM recurring_payments WHERE isDemoData = 1")
    suspend fun deleteDemoRecurring()

    @Query("DELETE FROM detection_records WHERE isDemoData = 1")
    suspend fun deleteDemoDetections()

    // Wipe All Financial Data (for Restore / Reset)
    @Query("DELETE FROM accounts")
    suspend fun clearAccounts()

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("DELETE FROM credit_cards")
    suspend fun clearCreditCards()

    @Query("DELETE FROM loans")
    suspend fun clearLoans()

    @Query("DELETE FROM salary_records")
    suspend fun clearSalaries()

    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()

    @Query("DELETE FROM savings_goals")
    suspend fun clearGoals()

    @Query("DELETE FROM goal_contributions")
    suspend fun clearGoalContributions()

    @Query("DELETE FROM recurring_payments")
    suspend fun clearRecurring()

    @Query("DELETE FROM detection_records")
    suspend fun clearDetections()
}
