package com.example.data.local

import androidx.room.Embedded
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.example.domain.engine.withPayments

data class LoanPaymentRows(
    @Embedded val loan: LoanEntity,
    val targetKey: String,
    @Relation(parentColumn = "targetKey", entityColumn = "paymentTarget")
    val payments: List<TransactionEntity>
) {
    fun resolved(): LoanEntity = loan.withPayments(payments)
}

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

    @Query("SELECT * FROM categories")
    suspend fun getAllCategoriesIncludingDeleted(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    // Transactions
    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY timestampMillis DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY timestampMillis DESC")
    suspend fun getTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions")
    suspend fun getAllTransactionsIncludingDeleted(): List<TransactionEntity>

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

    @Query("SELECT * FROM credit_cards")
    suspend fun getAllCreditCardsIncludingDeleted(): List<CreditCardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreditCard(card: CreditCardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreditCards(cards: List<CreditCardEntity>)

    // Loans
    @Transaction
    @Query("SELECT *, 'loan:' || id AS targetKey FROM loans WHERE isDeleted = 0 ORDER BY startDateMillis DESC")
    fun observeLoanPayments(): Flow<List<LoanPaymentRows>>

    fun observeLoans(): Flow<List<LoanEntity>> = observeLoanPayments().map { rows -> rows.map { it.resolved() } }

    @Transaction
    @Query("SELECT *, 'loan:' || id AS targetKey FROM loans WHERE isDeleted = 0")
    suspend fun getLoanPaymentsOnce(): List<LoanPaymentRows>

    suspend fun getLoansOnce(): List<LoanEntity> = getLoanPaymentsOnce().map { it.resolved() }

    @Transaction
    @Query("SELECT *, 'loan:' || id AS targetKey FROM loans WHERE id = :id AND isDeleted = 0")
    suspend fun getLoanPayments(id: String): LoanPaymentRows?

    @Query("SELECT * FROM loans")
    suspend fun getAllLoansIncludingDeleted(): List<LoanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoan(loan: LoanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoans(loans: List<LoanEntity>)

    // Salary Records
    @Query("SELECT * FROM salary_records WHERE isDeleted = 0 ORDER BY effectiveDateMillis DESC")
    fun observeSalaryRecords(): Flow<List<SalaryRecordEntity>>

    @Query("SELECT * FROM salary_records WHERE isDeleted = 0 ORDER BY effectiveDateMillis DESC")
    suspend fun getSalaryRecordsOnce(): List<SalaryRecordEntity>

    @Query("SELECT * FROM salary_records")
    suspend fun getAllSalaryRecordsIncludingDeleted(): List<SalaryRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSalaryRecord(record: SalaryRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSalaryRecords(records: List<SalaryRecordEntity>)

    // Budgets
    @Query("SELECT * FROM budgets WHERE isDeleted = 0 ORDER BY monthKey DESC, name ASC")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE isDeleted = 0")
    suspend fun getBudgetsOnce(): List<BudgetEntity>

    @Query("SELECT * FROM budgets")
    suspend fun getAllBudgetsIncludingDeleted(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgets(budgets: List<BudgetEntity>)

    // Savings Goals & Contributions
    @Query("SELECT * FROM savings_goals WHERE isDeleted = 0 ORDER BY isCompleted ASC, deadlineMillis ASC")
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE isDeleted = 0")
    suspend fun getSavingsGoalsOnce(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals")
    suspend fun getAllSavingsGoalsIncludingDeleted(): List<SavingsGoalEntity>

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

    @Query("SELECT * FROM recurring_payments")
    suspend fun getAllRecurringPaymentsIncludingDeleted(): List<RecurringPaymentEntity>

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

    // Transaction Splits
    @Query("SELECT * FROM transaction_splits WHERE isDeleted = 0")
    fun observeTransactionSplits(): Flow<List<TransactionSplitEntity>>

    @Query("SELECT * FROM transaction_splits WHERE isDeleted = 0")
    suspend fun getTransactionSplitsOnce(): List<TransactionSplitEntity>

    @Query("SELECT * FROM transaction_splits WHERE transactionId = :transactionId AND isDeleted = 0")
    suspend fun getSplitsForTransaction(transactionId: String): List<TransactionSplitEntity>

    @Query("SELECT * FROM transaction_splits")
    suspend fun getAllTransactionSplitsIncludingDeleted(): List<TransactionSplitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactionSplits(splits: List<TransactionSplitEntity>)

    @Query("UPDATE transaction_splits SET isDeleted = 1, updatedAt = :updatedAt, revision = revision + 1 WHERE transactionId = :transactionId AND isDeleted = 0")
    suspend fun softDeleteSplitsForTransaction(transactionId: String, updatedAt: Long)

    @Query("DELETE FROM transaction_splits WHERE isDemoData = 1")
    suspend fun deleteDemoTransactionSplits()

    @Query("DELETE FROM transaction_splits")
    suspend fun clearTransactionSplits()

    // Investments (FD, EPF, NPS, MF, Stocks, PPF)
    @Query("SELECT * FROM investments WHERE isDeleted = 0 ORDER BY startMillis DESC")
    fun observeInvestments(): Flow<List<InvestmentEntity>>

    @Query("SELECT * FROM investments WHERE isDeleted = 0")
    suspend fun getInvestmentsOnce(): List<InvestmentEntity>

    @Query("SELECT * FROM investments")
    suspend fun getAllInvestmentsIncludingDeleted(): List<InvestmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvestment(investment: InvestmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvestments(investments: List<InvestmentEntity>)

    @Query("DELETE FROM investments WHERE isDemoData = 1")
    suspend fun deleteDemoInvestments()

    @Query("DELETE FROM investments")
    suspend fun clearInvestments()

    // Person-level IOUs / Debts
    @Query("SELECT * FROM person_debts WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observePersonDebts(): Flow<List<PersonDebtEntity>>

    @Query("SELECT * FROM person_debts WHERE isDeleted = 0")
    suspend fun getPersonDebtsOnce(): List<PersonDebtEntity>

    @Query("SELECT * FROM person_debts")
    suspend fun getAllPersonDebtsIncludingDeleted(): List<PersonDebtEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonDebt(debt: PersonDebtEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonDebts(debts: List<PersonDebtEntity>)

    @Query("DELETE FROM person_debts WHERE isDemoData = 1")
    suspend fun deleteDemoPersonDebts()

    @Query("DELETE FROM person_debts")
    suspend fun clearPersonDebts()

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

    // Income Sources (Sprint 4)
    @Query("SELECT * FROM income_sources WHERE isDeleted = 0 ORDER BY isArchived ASC, name ASC")
    fun observeIncomeSources(): Flow<List<IncomeSourceEntity>>

    @Query("SELECT * FROM income_sources WHERE isDeleted = 0")
    suspend fun getIncomeSourcesOnce(): List<IncomeSourceEntity>

    @Query("SELECT * FROM income_sources")
    suspend fun getAllIncomeSourcesIncludingDeleted(): List<IncomeSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeSource(source: IncomeSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeSources(sources: List<IncomeSourceEntity>)

    @Query("DELETE FROM income_sources WHERE isDemoData = 1")
    suspend fun deleteDemoIncomeSources()

    @Query("DELETE FROM income_sources")
    suspend fun clearIncomeSources()

    // Income Entries (Sprint 4)
    @Query("SELECT * FROM income_entries WHERE isDeleted = 0 ORDER BY expectedDateMillis DESC")
    fun observeIncomeEntries(): Flow<List<IncomeEntryEntity>>

    @Query("SELECT * FROM income_entries WHERE isDeleted = 0")
    suspend fun getIncomeEntriesOnce(): List<IncomeEntryEntity>

    @Query("SELECT * FROM income_entries")
    suspend fun getAllIncomeEntriesIncludingDeleted(): List<IncomeEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeEntry(entry: IncomeEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeEntries(entries: List<IncomeEntryEntity>)

    @Query("DELETE FROM income_entries WHERE isDemoData = 1")
    suspend fun deleteDemoIncomeEntries()

    @Query("DELETE FROM income_entries")
    suspend fun clearIncomeEntries()

    // Payslip Records (Sprint 4)
    @Query("SELECT * FROM payslip_records WHERE isDeleted = 0 ORDER BY monthKey DESC, updatedAt DESC")
    fun observePayslipRecords(): Flow<List<PayslipRecordEntity>>

    @Query("SELECT * FROM payslip_records WHERE isDeleted = 0")
    suspend fun getPayslipRecordsOnce(): List<PayslipRecordEntity>

    @Query("SELECT * FROM payslip_records")
    suspend fun getAllPayslipRecordsIncludingDeleted(): List<PayslipRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayslipRecord(record: PayslipRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayslipRecords(records: List<PayslipRecordEntity>)

    @Query("DELETE FROM payslip_records WHERE isDemoData = 1")
    suspend fun deleteDemoPayslipRecords()

    @Query("DELETE FROM payslip_records")
    suspend fun clearPayslipRecords()

    @Query("SELECT * FROM pf_accounts WHERE isDeleted = 0 LIMIT 1")
    fun observePfAccount(): Flow<PfAccountEntity?>

    @Query("SELECT * FROM pf_accounts")
    suspend fun getAllPfAccountsIncludingDeleted(): List<PfAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPfAccounts(accounts: List<PfAccountEntity>)

    @Query("DELETE FROM pf_accounts")
    suspend fun clearPfAccounts()

    // EPF & EPS Contributions (Sprint 4)
    @Query("SELECT * FROM epf_contributions WHERE isDeleted = 0 ORDER BY monthKey DESC, updatedAt DESC")
    fun observeEpfContributions(): Flow<List<EpfContributionEntity>>

    @Query("SELECT * FROM epf_contributions WHERE isDeleted = 0")
    suspend fun getEpfContributionsOnce(): List<EpfContributionEntity>

    @Query("SELECT * FROM epf_contributions")
    suspend fun getAllEpfContributionsIncludingDeleted(): List<EpfContributionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpfContribution(entry: EpfContributionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpfContributions(entries: List<EpfContributionEntity>)

    @Query("DELETE FROM epf_contributions WHERE isDemoData = 1")
    suspend fun deleteDemoEpfContributions()

    @Query("DELETE FROM epf_contributions")
    suspend fun clearEpfContributions()
}
