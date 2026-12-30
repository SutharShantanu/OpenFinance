package com.example.data.local.entity

import kotlinx.serialization.Serializable

@Serializable
data class OpenFinanceBackupPayload(
    val formatVersion: Int = 3,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val creditCards: List<CreditCardEntity> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val salaryRecords: List<SalaryRecordEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val goalContributions: List<GoalContributionEntity> = emptyList(),
    val recurringPayments: List<RecurringPaymentEntity> = emptyList(),
    val transactionSplits: List<TransactionSplitEntity> = emptyList(),
    val investments: List<InvestmentEntity> = emptyList(),
    val personDebts: List<PersonDebtEntity> = emptyList(),
    /** Sprint 4 Salary & Income tables (default empty for v1/v2 backup compatibility). */
    val incomeSources: List<IncomeSourceEntity> = emptyList(),
    val incomeEntries: List<IncomeEntryEntity> = emptyList(),
    val payslipRecords: List<PayslipRecordEntity> = emptyList(),
    val epfContributions: List<EpfContributionEntity> = emptyList(),
    /** Optional PF account facts; absent in backups made before schema v10. */
    val pfAccounts: List<PfAccountEntity> = emptyList()
)
