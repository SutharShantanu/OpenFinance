package com.example.data.local.entity

import kotlinx.serialization.Serializable

@Serializable
data class OpenFinanceBackupPayload(
    val formatVersion: Int = 1,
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
    val personDebts: List<PersonDebtEntity> = emptyList()
)
