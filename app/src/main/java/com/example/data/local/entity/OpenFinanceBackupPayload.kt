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
    val pfAccounts: List<PfAccountEntity> = emptyList(),
    /** Groups left out by the user. */
    val leftOut: List<BackupGroup> = emptyList(),
    val attachments: List<BackupAttachment> = emptyList(),
    /** Rules, policies and tax inputs. Never PINs, passphrases, tokens or API keys. */
    val settings: Map<String, String> = emptyMap()
) {
    val recordCount: Int
        get() = accounts.size + categories.size + transactions.size + creditCards.size + loans.size + salaryRecords.size + budgets.size +
            savingsGoals.size + goalContributions.size + recurringPayments.size + transactionSplits.size + investments.size + personDebts.size +
            incomeSources.size + incomeEntries.size + payslipRecords.size + epfContributions.size + pfAccounts.size

    /** Whole kinds of records are missing, so replacing everything with this backup would lose them. */
    val recordsLeftOut: Boolean get() = leftOut.any { it == BackupGroup.PLANS || it == BackupGroup.SALARY || it == BackupGroup.WEALTH }

    /** This backup without the groups not in [keep]. */
    fun only(keep: Set<BackupGroup>): OpenFinanceBackupPayload {
        val out = BackupGroup.entries.filter { it != BackupGroup.CORE && it !in keep }
        if (out.isEmpty()) return this
        var p = copy(leftOut = out).let { if (it.recordsLeftOut) it.copy(formatVersion = PARTIAL_VERSION) else it }
        if (BackupGroup.PLANS in out) p = p.copy(loans = emptyList(), budgets = emptyList(), savingsGoals = emptyList(), goalContributions = emptyList(), recurringPayments = emptyList())
        if (BackupGroup.SALARY in out) p = p.copy(salaryRecords = emptyList(), incomeSources = emptyList(), incomeEntries = emptyList(), payslipRecords = emptyList(), epfContributions = emptyList(), pfAccounts = emptyList())
        if (BackupGroup.WEALTH in out) p = p.copy(investments = emptyList(), personDebts = emptyList())
        if (BackupGroup.DOCUMENTS in out) p = p.copy(attachments = emptyList())
        if (BackupGroup.SETTINGS in out) p = p.copy(settings = emptyMap())
        return p
    }

    companion object {
        /** Older app versions don't know about missing groups and refuse this version instead of losing data. */
        const val PARTIAL_VERSION = 4
    }
}
