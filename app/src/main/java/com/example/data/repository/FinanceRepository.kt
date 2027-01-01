package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.security.BackupCryptoManager
import com.example.data.local.OpenFinanceDao
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.GoalContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.BackupGroup
import com.example.data.local.entity.DeleteGroup
import com.example.data.local.entity.OpenFinanceBackupPayload
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.SyncOutboxEntity
import com.example.data.local.entity.SyncState
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.engine.CsvStatementEngine
import com.example.domain.engine.isConfirmedDebit
import com.example.domain.engine.EmiReceiptMatcher
import com.example.domain.engine.SmsEmi
import com.example.domain.engine.canLinkPayment
import com.example.domain.engine.installmentNear
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.TransactionParserEngine
import com.example.domain.engine.AccountEngine
import com.example.domain.engine.AccountMatcher
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsInsights
import com.example.domain.engine.SmsMessage
import com.example.domain.engine.WhatsAppBalanceParser
import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.LoanType
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/**
 * Stable key for a merchant name ("PAANS KING Dlf" -> "paans king dlf"). Null for generic bank labels,
 * which cover many unrelated payments and must never become a rule.
 */
fun merchantKey(merchant: String): String? {
    val k = merchant.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    if (k.length < 3 || Regex("""\bbank\b|^upi\b|^transaction$""").containsMatchIn(k)) return null
    return k
}

private val payeeVpaRegex = Regex("""(?i)\b[a-z0-9][a-z0-9._-]{1,}@[a-z][a-z0-9.-]{1,}\b""")

private fun transactionCategoryKeys(merchant: String, notes: String): Set<String> = buildSet {
    payeeVpaRegex.findAll("$merchant $notes").forEach { add("upi:${it.value.lowercase()}") }
    merchantKey(merchant)?.let(::add)
}

/** Notes marker on a transaction already used to pay an EMI / bill / card. */
const val LINKED_PAYMENT_PREFIX = "Paid: "

/** Loans the message scan creates. Loans the user adds never have it, so only these can be replaced by a statement's plan. */
private const val SMS_LOAN_PREFIX = "smsemi-"

class FinanceRepository(
    private val dao: OpenFinanceDao,
    private val prefsRepo: UserPreferencesRepository,
    private val database: OpenFinanceDatabase
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val ai = com.example.data.ai.ByokAiService()
    // ponytail: payees already answered this process run, so each sync doesn't re-ask; resets on app restart.
    private val aiAsked = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private suspend fun <T> runInTransaction(block: suspend () -> T): T {
        return database.withTransaction { block() }
    }

    val accounts: Flow<List<AccountEntity>> = dao.observeAccounts()
    val categories: Flow<List<CategoryEntity>> = dao.observeCategories()
    val transactions: Flow<List<TransactionEntity>> = dao.observeTransactions()
    val creditCards: Flow<List<CreditCardEntity>> = dao.observeCreditCards()
    val loans: Flow<List<LoanEntity>> = dao.observeLoans()
    val salaryRecords: Flow<List<SalaryRecordEntity>> = dao.observeSalaryRecords()
    val budgets: Flow<List<BudgetEntity>> = dao.observeBudgets()
    val savingsGoals: Flow<List<SavingsGoalEntity>> = dao.observeSavingsGoals()
    val goalContributions: Flow<List<GoalContributionEntity>> = dao.observeGoalContributions()
    val recurringPayments: Flow<List<RecurringPaymentEntity>> = dao.observeRecurringPayments()
    val detections: Flow<List<DetectionRecordEntity>> = dao.observeDetections()
    val syncOutbox: Flow<List<SyncOutboxEntity>> = dao.observeSyncOutbox()
    val transactionSplits: Flow<List<TransactionSplitEntity>> = dao.observeTransactionSplits()
    val investments: Flow<List<InvestmentEntity>> = dao.observeInvestments()
    val personDebts: Flow<List<PersonDebtEntity>> = dao.observePersonDebts()
    val incomeSources: Flow<List<IncomeSourceEntity>> = dao.observeIncomeSources()
    val incomeEntries: Flow<List<IncomeEntryEntity>> = dao.observeIncomeEntries()
    val payslipRecords: Flow<List<PayslipRecordEntity>> = dao.observePayslipRecords()
    val epfContributions: Flow<List<EpfContributionEntity>> = dao.observeEpfContributions()
    val pfAccount: Flow<PfAccountEntity?> = dao.observePfAccount()

    /** The one PF balance of the app, from the PF page; null until an opening balance is entered. */
    val pfBalance: Flow<com.example.domain.engine.PfBalance?> = combine(dao.observePfAccount(), dao.observeEpfContributions(), dao.observeTransactions()) { account, rows, txs ->
        com.example.domain.engine.EpfEpsEngine.pfBalance(account, rows, txs.filter { it.categoryId == "cat_pf" })
    }

    /** What every net worth figure adds up. Use [investments] to show or edit the entries themselves. */
    val netWorthInvestments: Flow<List<InvestmentEntity>> = combine(dao.observeInvestments(), pfBalance) { items, pf ->
        com.example.domain.engine.InvestmentEngine.forNetWorth(items, pf)
    }

    suspend fun ensureDefaultCategories() {
        val existingIds = dao.getCategoriesOnce().map { it.id }.toSet()
        // Lending categories were renamed once; refresh their names on existing installs too.
        val refreshed = setOf("cat_lent", "cat_borrowed", "cat_settlement")
        val missing = DemoDataSeeder.defaultCategories().filter { it.id !in existingIds || it.id in refreshed }
        if (missing.isNotEmpty()) {
            dao.upsertCategories(missing)
        }
    }

    suspend fun loadDemoData() {
        ensureDefaultCategories()
        val demo = DemoDataSeeder.createRealisticIndianDemo()
        dao.upsertAccounts(demo.accounts)
        dao.upsertCreditCards(demo.creditCards)
        dao.upsertTransactions(demo.transactions)
        dao.upsertLoans(demo.loans)
        dao.upsertSalaryRecords(demo.salaries)
        dao.upsertBudgets(demo.budgets)
        dao.upsertSavingsGoals(demo.goals)
        dao.upsertGoalContributions(demo.goalContributions)
        dao.upsertRecurringPayments(demo.recurringPayments)
        dao.upsertDetections(demo.detections)
        prefsRepo.setDemoDataLoaded(true)
    }

    suspend fun seedDecoyWorkspace() {
        ensureDefaultCategories()
        if (dao.getAccountsOnce().isNotEmpty()) return
        val demo = DemoDataSeeder.createRealisticIndianDemo()
        dao.upsertAccounts(demo.accounts.map { it.copy(isDemoData = false) })
        dao.upsertCreditCards(demo.creditCards.map { it.copy(isDemoData = false) })
        dao.upsertTransactions(demo.transactions.map { it.copy(isDemoData = false) })
        dao.upsertLoans(demo.loans.map { it.copy(isDemoData = false) })
        dao.upsertSalaryRecords(demo.salaries.map { it.copy(isDemoData = false) })
        dao.upsertBudgets(demo.budgets.map { it.copy(isDemoData = false) })
        dao.upsertSavingsGoals(demo.goals.map { it.copy(isDemoData = false) })
        dao.upsertGoalContributions(demo.goalContributions.map { it.copy(isDemoData = false) })
        dao.upsertRecurringPayments(demo.recurringPayments.map { it.copy(isDemoData = false) })
    }

    suspend fun clearDemoData() {
        dao.deleteDemoTransactions()
        dao.deleteDemoAccounts()
        dao.deleteDemoCreditCards()
        dao.deleteDemoLoans()
        dao.deleteDemoSalaries()
        dao.deleteDemoBudgets()
        dao.deleteDemoGoalContributions()
        dao.deleteDemoGoals()
        dao.deleteDemoRecurring()
        dao.deleteDemoDetections()
        dao.deleteDemoTransactionSplits()
        dao.deleteDemoInvestments()
        dao.deleteDemoPersonDebts()
        dao.deleteDemoIncomeSources()
        dao.deleteDemoIncomeEntries()
        dao.deleteDemoPayslipRecords()
        dao.deleteDemoEpfContributions()
        prefsRepo.setDemoDataLoaded(false)
    }

    suspend fun replaceTransactionSplits(
        transactionId: String,
        splits: List<TransactionSplitEntity>
    ) {
        runInTransaction {
            val now = System.currentTimeMillis()
            dao.softDeleteSplitsForTransaction(transactionId, now)
            if (splits.isNotEmpty()) {
                dao.upsertTransactionSplits(
                    splits.map {
                        it.copy(
                            transactionId = transactionId,
                            updatedAt = now,
                            revision = it.revision + 1,
                            isDeleted = false
                        )
                    }
                )
            }
        }
    }

    suspend fun saveInvestment(investment: InvestmentEntity) {
        val updated = investment.copy(updatedAt = System.currentTimeMillis(), revision = investment.revision + 1)
        dao.upsertInvestment(updated)
        recordOutbox("Investment", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun deleteInvestmentSoft(investment: InvestmentEntity) {
        val deleted = investment.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = investment.revision + 1)
        dao.upsertInvestment(deleted)
        recordOutbox("Investment", deleted.id, "DELETE", "{}", deleted.revision)
    }

    suspend fun savePersonDebt(debt: PersonDebtEntity) {
        val updated = debt.copy(updatedAt = System.currentTimeMillis(), revision = debt.revision + 1)
        dao.upsertPersonDebt(updated)
        recordOutbox("PersonDebt", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun settlePersonDebt(debt: PersonDebtEntity, settledAmountPaise: Long) {
        val newSettled = (debt.settledPaise + settledAmountPaise.coerceAtLeast(0L)).coerceAtMost(debt.amountPaise)
        savePersonDebt(debt.copy(settledPaise = newSettled))
    }

    suspend fun deletePersonDebtSoft(debt: PersonDebtEntity) {
        val deleted = debt.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = debt.revision + 1)
        dao.upsertPersonDebt(deleted)
        recordOutbox("PersonDebt", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // Account CRUD
    suspend fun saveAccount(account: AccountEntity) {
        com.example.domain.engine.LedgerValidator.requireValidAccount(account)
        val updated = account.copy(updatedAt = System.currentTimeMillis(), revision = account.revision + 1)
        dao.upsertAccount(updated)
        recordOutbox("Account", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    /**
     * Saves account details together with the balance the user sees. A new account opens with [balancePaise]; for an
     * existing one a changed balance becomes a dated adjustment entry, so earlier entries and balances stay as they were.
     * Bank messages older than this moment no longer change it; see [AccountMatcher].
     */
    suspend fun saveAccountWithBalance(account: AccountEntity, balancePaise: Long) = runInTransaction {
        val stored = dao.getAccountsOnce().firstOrNull { it.id == account.id }
        if (stored == null) {
            saveAccount(account.copy(openingBalancePaise = balancePaise))
        } else {
            saveAccount(account)
            val delta = balancePaise - AccountingEngine.computeAccountBalancePaise(stored, dao.getTransactionsOnce())
            if (delta != 0L) recordBalanceAdjustment(account.id, delta, "Balance corrected by you")
            if (AccountMatcher.keepsManualBalance(account) && !AccountMatcher.keepsManualBalance(stored)) {
                prefsRepo.recordConfirmedBalanceTimestamp(account.id, System.currentTimeMillis())
            }
        }
    }

    /** Archives an account while preserving 100% of its historical transactions. */
    suspend fun archiveAccount(account: AccountEntity) {
        saveAccount(account.copy(isArchived = true))
    }

    /** Reactivates a previously archived account. */
    suspend fun reactivateAccount(account: AccountEntity) {
        saveAccount(account.copy(isArchived = false))
    }

    /** Records an explicit, auditable ledger ADJUSTMENT rather than overwriting history. */
    suspend fun recordBalanceAdjustment(
        accountId: String,
        deltaPaise: Long,
        reason: String = "Balance reconciliation adjustment"
    ) = runInTransaction {
        require(deltaPaise != 0L) { "Adjustment delta cannot be zero." }
        saveTransaction(
            TransactionEntity(
                amountPaise = deltaPaise,
                type = TransactionType.ADJUSTMENT.name,
                accountId = accountId,
                merchant = "Balance Adjustment",
                description = reason,
                paymentMethod = PaymentMethod.OTHER.name,
                source = TransactionSource.MANUAL.name,
                status = TransactionStatus.CONFIRMED.name,
                isReviewed = true,
                notes = reason
            )
        )
    }

    suspend fun deleteAccountSoft(account: AccountEntity) {
        val deleted = account.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = account.revision + 1)
        dao.upsertAccount(deleted)
        recordOutbox("Account", deleted.id, "DELETE", "{}", deleted.revision)
    }

    /** Finds the one active account a bank WhatsApp balance belongs to, or null when ambiguous. */
    suspend fun matchAccountForWhatsAppBalance(bankName: String, digits: String): AccountEntity? {
        val accounts = dao.getAccountsOnce().filter { !it.isArchived && !it.isDeleted }
        val tail = digits.filter { it.isDigit() }.takeLast(4)
        return if (tail.length >= 3) AccountMatcher.findUnique(accounts, bankName, tail)
        else accounts.filter { AccountMatcher.sameBank(it, bankName) }.singleOrNull()
    }

    /** Applies a balance snapshot at [timestampMillis] without undoing transactions after it or regressing a newer snapshot. */
    suspend fun applyConfirmedBalance(accountId: String, balancePaise: Long, timestampMillis: Long): AccountEntity? {
        if (balancePaise < 0L) return null
        val account = dao.getAccountsOnce().firstOrNull { it.id == accountId } ?: return null
        val transactions = dao.getTransactionsOnce()
        val messageAt = prefsRepo.preferences.first().whatsappBalanceTimestamps[accountId]
        if (AccountMatcher.keepsManualBalance(account)) return null
        if (timestampMillis <= AccountMatcher.balanceKnownAtMillis(account, transactions, messageAt)) return null
        val computedWithoutOffset = AccountingEngine.computeAccountBalancePaise(
            account.copy(reconciliationOffsetPaise = 0L),
            transactions.filter { it.timestampMillis <= timestampMillis }
        )
        val updated = account.copy(
            reconciliationOffsetPaise = balancePaise - computedWithoutOffset,
            balanceProvenance = BalanceProvenance.DISCOVERED.name
        )
        prefsRepo.recordConfirmedBalanceTimestamp(accountId, timestampMillis)
        saveAccount(updated)
        return updated
    }

    // Category CRUD
    suspend fun saveCategory(category: CategoryEntity) {
        dao.upsertCategory(category.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteCategorySoft(category: CategoryEntity) {
        dao.upsertCategory(category.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
    }

    // Transaction CRUD
    /** [splits] null leaves the stored split lines alone; a list, even an empty one, replaces them in the same write. */
    suspend fun saveTransaction(tx: TransactionEntity, splits: List<TransactionSplitEntity>? = null) {
        com.example.domain.engine.LedgerValidator.requireValidTransaction(tx)
        runInTransaction {
            val now = System.currentTimeMillis()
            val stored = dao.getTransactionById(tx.id)
            val updated = tx.copy(
                updatedAt = now,
                revision = (stored?.revision ?: tx.revision) + 1,
                paymentTarget = if (stored != null) stored.paymentTarget else tx.paymentTarget,
                paymentInstallment = if (stored != null) stored.paymentInstallment else tx.paymentInstallment
            )
            writeTransaction(updated)
            if (splits != null) replaceTransactionSplits(tx.id, splits)

            if (updated.type == TransactionType.REVERSAL.name && !updated.linkedTransactionId.isNullOrBlank()) {
                val original = dao.getTransactionById(updated.linkedTransactionId)
                if (original != null && original.status != TransactionStatus.REVERSED.name) {
                    val reversedOriginal = original.copy(
                        status = TransactionStatus.REVERSED.name,
                        updatedAt = now,
                        revision = original.revision + 1
                    )
                    dao.upsertTransaction(reversedOriginal)
                    recordOutbox(
                        "Transaction",
                        reversedOriginal.id,
                        "UPSERT",
                        json.encodeToString(reversedOriginal),
                        reversedOriginal.revision
                    )
                }
            }
        }
    }

    private suspend fun writeTransaction(tx: TransactionEntity) {
        dao.upsertTransaction(tx)
        recordOutbox("Transaction", tx.id, "UPSERT", json.encodeToString(tx), tx.revision)
    }

    /** A rule or inbox scan can finish after the user edits or claims a debit. Skip stale results. */
    private suspend fun applyScannedTransactions(updates: List<TransactionEntity>) {
        if (updates.isEmpty()) return
        runInTransaction {
            val current = dao.getTransactionsOnce().associateBy { it.id }
            val fresh = updates.filter { update -> current[update.id]?.revision == update.revision - 1 }
            if (fresh.isNotEmpty()) dao.upsertTransactions(fresh)
        }
    }

    suspend fun deleteTransactionSoft(tx: TransactionEntity) {
        val deleted = tx.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = tx.revision + 1)
        dao.upsertTransaction(deleted)
        recordOutbox("Transaction", deleted.id, "DELETE", "{}", deleted.revision)
    }

    /** What the sync faults of older versions may have deleted. Changes nothing. */
    suspend fun removedEntries(): List<com.example.domain.engine.RemovedEntry> = com.example.domain.engine.RemovedEntries.find(
        dao.getAllTransactionsIncludingDeleted(), dao.getAllLoansIncludingDeleted(),
        syncOutbox.first().filter { it.operation == "DELETE" }.map { it.entityId }.toSet(), prefsRepo.syncFixedAt()
    )

    /**
     * Brings back the chosen [ids], and only ones [removedEntries] lists. Each keeps its id, so splits, receipt and links fit again.
     * The fault moved the balance when it deleted the entry, so it moves back. A balance set right since then stays, see [setRightSince].
     */
    suspend fun restoreRemoved(ids: Set<String>): Int {
        val chosen = removedEntries().filter { it.id in ids }
        if (chosen.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val rows = (dao.getAllTransactionsIncludingDeleted().map { it.id to it.revision } + dao.getAllLoansIncludingDeleted().map { it.id to it.revision }).toMap()
        // Written first, so a phone that dies right after the records are back can still undo. Without them it does nothing.
        prefsRepo.setRestoredEntries(chosen.map { Triple(it.id, rows.getValue(it.id) + 1, it.removedAtMillis) })
        runInTransaction {
            for (e in chosen) {
                val settled = setRightSince(e.removedAtMillis)
                if (e.isLoan) {
                    val loan = dao.getAllLoansIncludingDeleted().first { it.id == e.id }.let { it.copy(isDeleted = false, updatedAt = now, revision = it.revision + 1) }
                    dao.upsertLoan(loan)
                    recordOutbox("Loan", loan.id, "UPSERT", json.encodeToString(loan), loan.revision)
                } else {
                    val tx = dao.getAllTransactionsIncludingDeleted().first { it.id == e.id }.let { it.copy(isDeleted = false, updatedAt = now, revision = it.revision + 1) }
                    com.example.domain.engine.LedgerValidator.requireValidTransaction(tx)
                    writeTransaction(tx)
                }
                keepSettled(settled)
            }
        }
        return chosen.size
    }

    /**
     * Balances that were right after an entry was deleted at [removedAt]: read from a bank message, which every sync applies again,
     * or typed or corrected by the user later than that. Older entries don't move them.
     */
    private suspend fun setRightSince(removedAt: Long): Map<String, Pair<Long, Long>> {
        val stored = dao.getTransactionsOnce()
        val messageAt = prefsRepo.preferences.first().whatsappBalanceTimestamps
        return dao.getAccountsOnce().associate { account ->
            val own = AccountMatcher.balanceKnownAtMillis(account, stored, null).takeIf { it > removedAt } ?: 0L
            val at = maxOf(own, messageAt[account.id] ?: 0L)
            account.id to (at to AccountEngine.balanceAsOfMillis(account, stored, at))
        }.filterValues { it.first > 0L }
    }

    /** Takes back the last [restoreRemoved]. An entry changed since then stays. Returns how many were removed and how many stayed. */
    suspend fun undoRestoreRemoved(): Pair<Int, Int> {
        val last = prefsRepo.restoredEntries.first()
        var gone = 0
        runInTransaction {
            val transactions = dao.getTransactionsOnce().associateBy { it.id }
            val loans = dao.getAllLoansIncludingDeleted().filter { !it.isDeleted }.associateBy { it.id }
            for ((id, revision, at) in last) {
                val settled = setRightSince(at)
                // The old time goes back in, since it is the proof the list is built on.
                transactions[id]?.takeIf { it.revision == revision }?.let { writeTransaction(it.copy(isDeleted = true, updatedAt = at, revision = it.revision + 1)); gone++ }
                loans[id]?.takeIf { it.revision == revision }?.let { dao.upsertLoan(it.copy(isDeleted = true, updatedAt = at, revision = it.revision + 1)); gone++ }
                keepSettled(settled)
            }
        }
        prefsRepo.setRestoredEntries(emptyList())
        return gone to last.size - gone
    }

    suspend fun recordCreditCardPayment(
        cardId: String,
        fromAccountId: String,
        amountPaise: Long,
        notes: String = "Credit card bill payment",
        allowDuplicate: Boolean = false
    ) = runInTransaction {
        require(amountPaise > 0L) { "Card payment amount must be positive." }
        val now = System.currentTimeMillis()
        if (!allowDuplicate && com.example.domain.engine.CreditCardEngine.hasDuplicateRepayment(
                cardId = cardId,
                amountPaise = amountPaise,
                timestampMillis = now,
                existingTransactions = dao.getTransactionsOnce()
            )
        ) {
            throw IllegalStateException("A matching credit card repayment for this amount was already recorded within 24 hours.")
        }
        val tx = TransactionEntity(
            amountPaise = amountPaise,
            type = TransactionType.TRANSFER.name,
            timestampMillis = now,
            accountId = fromAccountId,
            creditCardId = cardId,
            merchant = "Credit Card Bill Payment",
            description = notes,
            paymentMethod = PaymentMethod.NET_BANKING.name,
            source = TransactionSource.MANUAL.name,
            status = TransactionStatus.CONFIRMED.name,
            isCreditCardBillPayment = true
        )
        saveTransaction(tx)
    }

    // Credit Card CRUD
    suspend fun saveCreditCard(card: CreditCardEntity) {
        com.example.domain.engine.LedgerValidator.requireValidCreditCard(card)
        val updated = card.copy(updatedAt = System.currentTimeMillis(), revision = card.revision + 1)
        dao.upsertCreditCard(updated)
        recordOutbox("CreditCard", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun archiveCreditCard(card: CreditCardEntity) {
        saveCreditCard(card.copy(isArchived = true))
    }

    suspend fun reactivateCreditCard(card: CreditCardEntity) {
        saveCreditCard(card.copy(isArchived = false))
    }

    suspend fun deleteCreditCardSoft(card: CreditCardEntity) {
        val deleted = card.copy(
            isDeleted = true,
            updatedAt = System.currentTimeMillis(),
            revision = card.revision + 1
        )
        dao.upsertCreditCard(deleted)
        recordOutbox("CreditCard", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // Loan CRUD
    suspend fun saveLoan(loan: LoanEntity) {
        com.example.domain.engine.LedgerValidator.requireValidLoan(loan)
        val now = System.currentTimeMillis()
        val updated = loan.copy(
            verifiedAsOfMillis = loan.verifiedAsOfMillis ?: now.takeIf { loan.verifiedOutstandingPaise != null },
            updatedAt = now, revision = loan.revision + 1
        )
        dao.upsertLoan(updated)
        recordOutbox("Loan", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    /**
     * Atomically records a partial principal prepayment from [fromAccountId] without altering
     * previously recorded EMI payment history.
     */
    suspend fun recordLoanPrepayment(
        loanId: String,
        fromAccountId: String?,
        prepaymentPaise: Long,
        nowMillis: Long = System.currentTimeMillis(),
        notes: String = "Loan principal prepayment"
    ): com.example.domain.engine.LoanPrepaymentPlan = runInTransaction {
        val live = dao.getLoanPayments(loanId)?.resolved()
            ?: throw IllegalArgumentException("Loan not found.")
        val plan = com.example.domain.engine.LoanEngine.planPartialPrepayment(live, prepaymentPaise, nowMillis)
        if (!fromAccountId.isNullOrBlank()) {
            saveTransaction(
                TransactionEntity(
                    amountPaise = prepaymentPaise,
                    type = TransactionType.TRANSFER.name,
                    timestampMillis = nowMillis,
                    accountId = fromAccountId,
                    merchant = "${live.lender} Prepayment",
                    description = notes,
                    paymentMethod = PaymentMethod.NET_BANKING.name,
                    source = TransactionSource.MANUAL.name,
                    status = TransactionStatus.CONFIRMED.name,
                    paymentTarget = "loan_prepay:${live.id}",
                    isReviewed = true,
                    notes = notes
                )
            )
        }
        val nextStatus = if (plan.outstandingAfterPaise == 0L) {
            com.example.domain.engine.LoanStatus.CLOSED.name
        } else {
            live.status
        }
        saveLoan(
            live.copy(
                verifiedOutstandingPaise = plan.outstandingAfterPaise,
                verifiedAsOfMillis = nowMillis,
                status = nextStatus
            )
        )
        plan
    }

    /**
     * Atomically forecloses a loan: records the principal payoff transfer, records any optional
     * foreclosure charge separately as an EXPENSE, and marks status = FORECLOSED.
     */
    suspend fun forecloseLoan(
        loanId: String,
        fromAccountId: String?,
        foreclosureChargePaise: Long = 0L,
        nowMillis: Long = System.currentTimeMillis(),
        notes: String = "Loan foreclosure"
    ) = runInTransaction {
        require(foreclosureChargePaise >= 0L) { "Foreclosure charge cannot be negative." }
        val live = dao.getLoanPayments(loanId)?.resolved()
            ?: throw IllegalArgumentException("Loan not found.")
        val remaining = com.example.domain.engine.LoanEmiCalculator.effectiveOutstandingPaise(live)
        if (remaining > 0L && !fromAccountId.isNullOrBlank()) {
            saveTransaction(
                TransactionEntity(
                    amountPaise = remaining,
                    type = TransactionType.TRANSFER.name,
                    timestampMillis = nowMillis,
                    accountId = fromAccountId,
                    merchant = "${live.lender} Foreclosure Principal",
                    description = notes,
                    paymentMethod = PaymentMethod.NET_BANKING.name,
                    source = TransactionSource.MANUAL.name,
                    status = TransactionStatus.CONFIRMED.name,
                    paymentTarget = "loan_foreclose:${live.id}",
                    isReviewed = true,
                    notes = notes
                )
            )
        }
        if (foreclosureChargePaise > 0L && !fromAccountId.isNullOrBlank()) {
            saveTransaction(
                TransactionEntity(
                    amountPaise = foreclosureChargePaise,
                    type = TransactionType.EXPENSE.name,
                    timestampMillis = nowMillis,
                    accountId = fromAccountId,
                    categoryId = "cat_bills",
                    merchant = "${live.lender} Foreclosure Charge",
                    description = "Foreclosure fee",
                    paymentMethod = PaymentMethod.NET_BANKING.name,
                    source = TransactionSource.MANUAL.name,
                    status = TransactionStatus.CONFIRMED.name,
                    isReviewed = true,
                    notes = notes
                )
            )
        }
        saveLoan(
            live.copy(
                verifiedOutstandingPaise = 0L,
                verifiedAsOfMillis = nowMillis,
                paidInstallments = live.tenureMonths,
                status = com.example.domain.engine.LoanStatus.FORECLOSED.name
            )
        )
    }

    private fun TransactionEntity.hasActivePaymentLink(): Boolean {
        val target = paymentTarget.orEmpty()
        return target.startsWith("loan:") || target.startsWith("card:") || target.startsWith("bill:")
    }

    private suspend fun manualPaymentCandidate(id: String) =
        dao.getTransactionById(id)?.takeIf { !it.isDeleted && it.amountPaise > 0L && !it.hasActivePaymentLink() }

    /** Claim one stored transaction manually as an EMI payment (any amount/type, one debit per EMI). */
    suspend fun markNextEmiPaid(
        loan: LoanEntity, paidWith: TransactionEntity, number: Int? = null
    ): Boolean = runInTransaction {
        val live = dao.getLoanPayments(loan.id)?.resolved() ?: return@runInTransaction false
        val installment = number ?: live.nextUnmatchedInstallment ?: return@runInTransaction false
        if (live.id.startsWith("ccemi-") || installment !in 1..live.tenureMonths || live.isInstallmentPaid(installment)) {
            return@runInTransaction false
        }
        val tx = manualPaymentCandidate(paidWith.id) ?: return@runInTransaction false
        linkLoanDebit(live, tx, installment, automatic = false)
        true
    }

    private suspend fun availablePayment(id: String) =
        dao.getTransactionById(id)?.takeIf { it.canLinkPayment() && it.timestampMillis <= System.currentTimeMillis() }

    private suspend fun linkLoanDebit(loan: LoanEntity, tx: TransactionEntity, number: Int, automatic: Boolean) {
        writeTransaction(tx.copy(
            type = TransactionType.EXPENSE.name,
            status = if (automatic) tx.status else TransactionStatus.CONFIRMED.name,
            categoryId = "cat_emi",
            paymentTarget = "loan:${loan.id}",
            paymentInstallment = if (automatic) null else number,
            updatedAt = System.currentTimeMillis(),
            revision = tx.revision + 1,
            isReviewed = !automatic || tx.isReviewed
        ))
        // Demo records carry a starting count. Real loan counts are always read from linked debits.
        if (loan.isDemoData || loan.id.startsWith("demo_loan_")) saveLoan(loan.copy(paidInstallments = number))
    }

    suspend fun unlinkLoanPayment(loanId: String, transactionId: String) = runInTransaction {
        val tx = dao.getTransactionById(transactionId) ?: return@runInTransaction
        if (tx.paymentTarget != "loan:$loanId") return@runInTransaction
        writeTransaction(tx.copy(paymentTarget = "", paymentInstallment = null,
            updatedAt = System.currentTimeMillis(), revision = tx.revision + 1))
    }

    /** Marks any picked unlinked transaction as this card's bill payment (regardless of amount vs statement). */
    suspend fun linkCardBillPayment(cardId: String, cardLabel: String, paidWith: TransactionEntity): Boolean = runInTransaction {
        val tx = manualPaymentCandidate(paidWith.id) ?: return@runInTransaction false
        if (dao.getCreditCardsOnce().none { it.id == cardId }) return@runInTransaction false
        writeTransaction(tx.copy(
            type = TransactionType.TRANSFER.name,
            status = TransactionStatus.CONFIRMED.name,
            destinationAccountId = null,
            creditCardId = cardId,
            categoryId = null,
            isCreditCardBillPayment = true,
            paymentTarget = "card:$cardId",
            paymentInstallment = null,
            notes = linkNote(tx.notes, "$cardLabel bill"),
            isReviewed = true,
            updatedAt = System.currentTimeMillis(),
            revision = tx.revision + 1
        ))
        true
    }

    suspend fun linkRecurringPayment(payment: RecurringPaymentEntity, nextDueMillis: Long, paidWith: TransactionEntity): Boolean =
        runInTransaction {
            val tx = manualPaymentCandidate(paidWith.id) ?: return@runInTransaction false
            val live = dao.getRecurringPaymentsOnce().firstOrNull { it.id == payment.id } ?: return@runInTransaction false
            if (live.nextDueDateMillis != payment.nextDueDateMillis || !live.isActive) return@runInTransaction false
            writeTransaction(tx.copy(
                status = TransactionStatus.CONFIRMED.name,
                categoryId = live.categoryId ?: tx.categoryId,
                paymentTarget = "bill:${live.id}",
                paymentInstallment = null,
                notes = linkNote(tx.notes, live.title),
                isReviewed = true,
                updatedAt = System.currentTimeMillis(),
                revision = tx.revision + 1
            ))
            saveRecurringPayment(live.copy(lastPaidMillis = tx.timestampMillis, nextDueDateMillis = nextDueMillis, isConfirmed = true))
            true
        }

    /**
     * Remembers "this merchant/UPI goes in this category (plus optional tags & clean name)" from a
     * user's pick, and files every other uncategorised transaction matching it. Returns how many
     * extra transactions were updated.
     */
    suspend fun learnMerchantCategory(merchant: String, categoryId: String, notes: String = ""): Int =
        learnPayeeRule(merchant = merchant, notes = notes, categoryId = categoryId)

    suspend fun learnPayeeRule(
        merchant: String,
        notes: String = "",
        categoryId: String? = null,
        tags: List<String> = emptyList(),
        displayName: String? = null,
        defaultType: String? = null,
        source: String = com.example.domain.engine.PayeeRule.SOURCE_USER
    ): Int {
        val cleanTags = com.example.domain.engine.PayeeRuleEngine.learnableTags(tags)
        val cleanName = displayName?.trim()?.takeIf { it.length >= 2 }
        if (categoryId == null && cleanTags.isEmpty() && cleanName == null && defaultType == null) return 0
        val keys = com.example.domain.engine.PayeeRuleEngine.keysFor(merchant, notes)
            .filter { it.startsWith(com.example.domain.engine.PayeeRule.UPI_PREFIX) || it.startsWith(com.example.domain.engine.PayeeRule.STEM_PREFIX) }
            .ifEmpty { transactionCategoryKeys(merchant, notes).toList() }
        if (keys.isEmpty()) return 0
        val now = System.currentTimeMillis()
        // Prefer saving UPI key + stem key separately so exact UPI VPA always wins.
        keys.take(2).forEach { key ->
            prefsRepo.putPayeeRule(
                com.example.domain.engine.PayeeRule(
                    key = key,
                    categoryId = categoryId,
                    tags = cleanTags,
                    displayName = cleanName,
                    defaultType = defaultType,
                    source = source,
                    hitCount = 1,
                    lastUsedAt = now
                )
            )
        }
        return applyMerchantRules()
    }

    suspend fun getPayeeRules(): Map<String, com.example.domain.engine.PayeeRule> = prefsRepo.getPayeeRules()

    suspend fun savePayeeRule(rule: com.example.domain.engine.PayeeRule, replace: Boolean = false): Int {
        prefsRepo.putPayeeRule(rule, replace)
        return applyMerchantRules()
    }

    suspend fun deletePayeeRule(key: String) {
        prefsRepo.deletePayeeRule(key)
    }

    /** Files uncategorised income/expense transactions using strict UPI → stem → raw → keyword priority. */
    suspend fun applyMerchantRules(): Int {
        val cats = dao.getCategoriesOnce().associateBy { it.id }
        val all = dao.getTransactionsOnce()
        val fullRules = buildEffectivePayeeRules(all, cats.values.toList())
        val now = System.currentTimeMillis()
        val updates = all.mapNotNull { tx ->
            if (tx.isDeleted) return@mapNotNull null
            if (tx.type != TransactionType.EXPENSE.name && tx.type != TransactionType.INCOME.name) return@mapNotNull null
            val isIncome = tx.type == TransactionType.INCOME.name
            val rules = com.example.domain.engine.PayeeRuleEngine.rulesFor(tx.merchant, tx.notes, fullRules)
            val rule = rules.firstOrNull()
            val ruleCat = rules.firstNotNullOfOrNull { r ->
                r.categoryId?.let(cats::get)?.takeIf { (it.type == CategoryType.INCOME.name) == isIncome }
            }

            var newCatId = tx.categoryId
            var newTags = tx.tagsCsv
            var newMerchant = tx.merchant
            var changed = false

            if (newCatId == null) {
                val resolved = ruleCat ?: TransactionParserEngine.suggestCategoryForText(
                    tx.merchant, tx.merchant.lowercase(), isIncome, cats.values.toList()
                )?.takeIf { (it.type == CategoryType.INCOME.name) == isIncome }
                if (resolved != null) {
                    newCatId = resolved.id
                    changed = true
                }
            }
            // Tags carry to the next payments, not back over old ones that were already filed.
            if (rule != null && rule.tags.isNotEmpty() && !tx.isReviewed && (tx.categoryId == null || tx.createdAt >= rule.lastUsedAt)) {
                val merged = com.example.domain.engine.PayeeRuleEngine.mergeTagsCsv(newTags, rule.tags)
                if (merged != newTags) {
                    newTags = merged
                    changed = true
                }
            }
            if (rule != null && !rule.displayName.isNullOrBlank() &&
                com.example.domain.engine.PayeeRuleEngine.looksRawMerchantName(tx.merchant)
            ) {
                if (newMerchant != rule.displayName) {
                    newMerchant = rule.displayName
                    changed = true
                }
            }
            if (!changed) null
            else tx.copy(
                categoryId = newCatId,
                tagsCsv = newTags,
                merchant = newMerchant,
                updatedAt = now,
                revision = tx.revision + 1
            )
        }
        applyScannedTransactions(updates)
        return updates.size
    }

    private suspend fun buildEffectivePayeeRules(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>
    ): Map<String, com.example.domain.engine.PayeeRule> {
        val categoriesById = categories.associateBy { it.id }
        val implicit = mutableMapOf<String, com.example.domain.engine.PayeeRule>()
        transactions.filter {
            !it.isDeleted && it.isReviewed && it.paymentTarget.isNullOrEmpty() && it.categoryId != null &&
                categoriesById[it.categoryId]?.accountingRole !=
                com.example.data.local.entity.CategoryAccountingRole.TRANSFER.name
        }.sortedBy { it.updatedAt }.forEach { t ->
            val tags = com.example.domain.engine.PayeeRuleEngine.learnableTags(t.tagsCsv.split(','))
            com.example.domain.engine.PayeeRuleEngine.keysFor(t.merchant, t.notes).forEach { key ->
                implicit[key] = com.example.domain.engine.PayeeRule(
                    key = key,
                    categoryId = t.categoryId,
                    tags = tags,
                    source = com.example.domain.engine.PayeeRule.SOURCE_USER,
                    hitCount = (implicit[key]?.hitCount ?: 0) + 1,
                    lastUsedAt = t.updatedAt
                )
            }
        }
        // Saved explicit rules override implicit guesses.
        return implicit + prefsRepo.getPayeeRules()
    }

    private suspend fun merchantCategoryRules(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>
    ): Map<String, String> = buildEffectivePayeeRules(transactions, categories)
        .mapNotNull { (k, r) -> r.categoryId?.let { k to it } }
        .toMap()

    private fun learnedCategoryId(
        merchant: String,
        notes: String,
        isIncome: Boolean,
        categories: List<CategoryEntity>,
        rules: Map<String, String>
    ): String? {
        val categoriesById = categories.associateBy { it.id }
        return com.example.domain.engine.PayeeRuleEngine.keysFor(merchant, notes).asSequence()
            .mapNotNull { rules[it]?.let(categoriesById::get) }
            .firstOrNull { (it.type == CategoryType.INCOME.name) == isIncome }
            ?.id
    }

    /**
     * Files transactions that rules couldn't place by asking the user's own AI provider (BYOK) with
     * anonymized context (payee name, UPI handle suffix, typical amount, repeat count, existing
     * tags, and up to 10 user rule examples). Zero account numbers or raw SMS bodies leave the phone.
     * High-confidence picks also save as `source = "ai"` rules (never overriding user rules).
     */
    suspend fun aiCategorize(
        manual: Boolean = false,
        onProgress: (filed: Int, done: Int, total: Int) -> Unit = { _, _, _ -> }
    ): Int? {
        val prefs = prefsRepo.preferences.first()
        if (!prefs.aiEnabled || !prefs.aiConsentGranted) return 0
        val cats = dao.getCategoriesOnce().filter { !it.isDeleted }
        val allTxs = dao.getTransactionsOnce().filter { !it.isDeleted }
        val pending = allTxs.filter {
            it.categoryId == null && (manual || !it.isReviewed) &&
                (it.type == TransactionType.EXPENSE.name || it.type == TransactionType.INCOME.name) &&
                (com.example.domain.engine.PayeeRuleEngine.keysFor(it.merchant, it.notes).isNotEmpty())
        }
        if (pending.isEmpty()) return 0

        val existingTags = allTxs.flatMap { it.tagsCsv.split(',') }
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .map { it.key }
            .take(20)
        val catsById = cats.associateBy { it.id }
        val userRuleExamples = prefsRepo.getPayeeRules().values
            // Never a UPI ID: it can identify a person.
            .filter { it.isUserRule && it.categoryId != null && (!it.isUpiRule || !it.displayName.isNullOrBlank()) }
            .sortedByDescending { it.lastUsedAt }
            .take(10)
            .mapNotNull { r ->
                val catName = catsById[r.categoryId]?.name ?: return@mapNotNull null
                val tagSuffix = if (r.tags.isNotEmpty()) " ${r.tags.joinToString(" ") { "#$it" }}" else ""
                "${r.displayName?.takeIf { it.isNotBlank() } ?: r.displayKey()} -> $catName$tagSuffix"
            }

        fun groupKey(tx: TransactionEntity): String =
            com.example.domain.engine.PayeeRuleEngine.keysFor(tx.merchant, tx.notes).firstOrNull()
                ?: tx.merchant.lowercase()

        val grouped = pending.groupBy(::groupKey)
        val distinctKeys = grouped.entries
            .sortedByDescending { (_, list) -> list.maxOf { it.timestampMillis } }
            .map { it.key }
        val batches = if (manual) distinctKeys.chunked(30)
        else listOf(distinctKeys.filter { it !in aiAsked }.take(30))
        var filed = 0

        for ((index, askKeys) in batches.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (askKeys.isEmpty()) {
                onProgress(filed, index + 1, batches.size)
                continue
            }
            val keysByMerchantLabel = mutableMapOf<String, MutableList<String>>()
            val contexts = askKeys.mapNotNull { gKey ->
                val list = grouped[gKey] ?: return@mapNotNull null
                val sample = list.maxByOrNull { it.timestampMillis } ?: return@mapNotNull null
                val label = com.example.domain.engine.PayeeRuleEngine.aiLabel(sample.merchant) ?: return@mapNotNull null
                keysByMerchantLabel.getOrPut(label) { mutableListOf() } += gKey
                val avgRupees = (list.sumOf { it.amountPaise } / list.size / 100L)
                com.example.data.ai.ByokAiService.PayeeContext(
                    name = label,
                    isIncome = sample.type == TransactionType.INCOME.name,
                    upiHandle = com.example.domain.engine.PayeeRuleEngine.upiHandleHint(sample.merchant, sample.notes),
                    typicalAmountRupees = avgRupees,
                    count = list.size
                )
            }
            val answer = if (contexts.isEmpty()) emptyMap() else ai.categorizePayeesRich(
                prefs = prefs,
                keys = prefsRepo.getAiKeys(),
                payees = contexts,
                categories = cats,
                existingTags = existingTags,
                userRuleExamples = userRuleExamples
            ) ?: return if (filed > 0) filed else null

            askKeys.forEach { aiAsked.add(it) }
            val picksByGroupKey = answer.flatMap { (name, pick) ->
                val gKeys = keysByMerchantLabel[name]
                    ?: com.example.domain.engine.PayeeRuleEngine.keysFor(name, "").take(1)
                gKeys.map { it to pick }
            }.toMap()

            val now = System.currentTimeMillis()
            val updates = mutableListOf<TransactionEntity>()
            picksByGroupKey.forEach { (gKey, pick) ->
                val cat = catsById[pick.categoryId] ?: return@forEach
                val matching = grouped[gKey].orEmpty()
                val sample = matching.firstOrNull() ?: return@forEach
                val catIsIncome = cat.type == CategoryType.INCOME.name
                matching.forEach { tx ->
                    if ((tx.type == TransactionType.INCOME.name) != catIsIncome) return@forEach
                    val newTags = if (pick.tags.isNotEmpty()) {
                        com.example.domain.engine.PayeeRuleEngine.mergeTagsCsv(tx.tagsCsv, pick.tags)
                    } else tx.tagsCsv
                    val newMerchant = if (!pick.displayName.isNullOrBlank() &&
                        com.example.domain.engine.PayeeRuleEngine.looksRawMerchantName(tx.merchant)
                    ) pick.displayName else tx.merchant
                    updates += tx.copy(
                        categoryId = cat.id,
                        tagsCsv = newTags,
                        merchant = newMerchant,
                        isReviewed = false,
                        updatedAt = now,
                        revision = tx.revision + 1
                    )
                }
                if (pick.confidence == "high") {
                    prefsRepo.putPayeeRule(
                        com.example.domain.engine.PayeeRule(
                            key = gKey,
                            categoryId = cat.id,
                            tags = pick.tags,
                            displayName = pick.displayName?.takeIf {
                                com.example.domain.engine.PayeeRuleEngine.looksRawMerchantName(sample.merchant)
                            },
                            source = com.example.domain.engine.PayeeRule.SOURCE_AI,
                            hitCount = matching.size,
                            lastUsedAt = now
                        )
                    )
                }
            }
            applyScannedTransactions(updates)
            filed += updates.size
            onProgress(filed, index + 1, batches.size)
        }
        return filed
    }

    /** Income/expense transactions added since [sinceMillis] that rules and AI couldn't categorise. */
    suspend fun uncategorizedSince(sinceMillis: Long): List<TransactionEntity> =
        dao.getTransactionsOnce().filter {
            !it.isDeleted && it.createdAt >= sinceMillis && it.categoryId == null && !it.isReviewed &&
                (it.type == TransactionType.EXPENSE.name || it.type == TransactionType.INCOME.name)
        }

    private fun linkNote(existing: String, what: String): String {
        val tag = "$LINKED_PAYMENT_PREFIX$what"
        val parts = existing.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
        return if (tag in parts) parts.joinToString(" · ") else (parts + tag).joinToString(" · ")
    }

    suspend fun deleteLoanSoft(loan: LoanEntity) {
        val deleted = loan.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = loan.revision + 1)
        dao.upsertLoan(deleted)
        recordOutbox("Loan", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // Salary CRUD
    suspend fun saveSalaryRecord(record: SalaryRecordEntity) {
        com.example.domain.engine.LedgerValidator.requireValidSalaryRecord(record)
        val updated = record.copy(updatedAt = System.currentTimeMillis(), revision = record.revision + 1)
        dao.upsertSalaryRecord(updated)
        recordOutbox("SalaryRecord", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun deleteSalaryRecordSoft(record: SalaryRecordEntity) {
        val deleted = record.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = record.revision + 1)
        dao.upsertSalaryRecord(deleted)
        recordOutbox("SalaryRecord", deleted.id, "DELETE", "{}", deleted.revision)
    }

    suspend fun archiveSalaryRecord(record: SalaryRecordEntity) {
        val updated = record.copy(isArchived = true, updatedAt = System.currentTimeMillis(), revision = record.revision + 1)
        dao.upsertSalaryRecord(updated)
        recordOutbox("SalaryRecord", updated.id, "ARCHIVE", "{}", updated.revision)
    }

    suspend fun reactivateSalaryRecord(record: SalaryRecordEntity) {
        val updated = record.copy(isArchived = false, updatedAt = System.currentTimeMillis(), revision = record.revision + 1)
        dao.upsertSalaryRecord(updated)
        recordOutbox("SalaryRecord", updated.id, "REACTIVATE", "{}", updated.revision)
    }

    // Income Sources & Entries (Sprint 4)
    suspend fun saveIncomeSource(source: IncomeSourceEntity) {
        val errors = com.example.domain.engine.IncomeEngine.validateSource(
            source.name, source.expectedAmountPaise, source.expectedDayOfMonth
        )
        require(errors.isEmpty()) { errors.joinToString(" ") }
        val updated = source.copy(updatedAt = System.currentTimeMillis(), revision = source.revision + 1)
        dao.upsertIncomeSource(updated)
        recordOutbox("IncomeSource", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun archiveIncomeSource(source: IncomeSourceEntity) {
        val updated = source.copy(isArchived = true, updatedAt = System.currentTimeMillis(), revision = source.revision + 1)
        dao.upsertIncomeSource(updated)
        recordOutbox("IncomeSource", updated.id, "ARCHIVE", "{}", updated.revision)
    }

    suspend fun reactivateIncomeSource(source: IncomeSourceEntity) {
        val updated = source.copy(isArchived = false, updatedAt = System.currentTimeMillis(), revision = source.revision + 1)
        dao.upsertIncomeSource(updated)
        recordOutbox("IncomeSource", updated.id, "REACTIVATE", "{}", updated.revision)
    }

    suspend fun saveIncomeEntry(entry: IncomeEntryEntity) {
        require(entry.expectedAmountPaise >= 0L) { "Expected income amount cannot be negative." }
        require(entry.receivedAmountPaise >= 0L) { "Received income amount cannot be negative." }
        val updated = entry.copy(updatedAt = System.currentTimeMillis(), revision = entry.revision + 1)
        dao.upsertIncomeEntry(updated)
        recordOutbox("IncomeEntry", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    /**
     * Atomically records a received (full or partial) payment against an [IncomeEntryEntity].
     * Creates an INCOME transaction ONLY if no existing matching transaction is supplied or matched
     * (when [createLedgerTransaction] is true). Expected entries never modify balances until received.
     */
    suspend fun recordIncomeReceipt(
        entry: IncomeEntryEntity,
        source: IncomeSourceEntity,
        amountPaise: Long,
        accountId: String?,
        receivedDateMillis: Long = System.currentTimeMillis(),
        notes: String = "",
        createLedgerTransaction: Boolean = true,
        existingTransactionId: String? = null
    ): IncomeEntryEntity = runInTransaction {
        val errors = com.example.domain.engine.IncomeEngine.validateReceipt(amountPaise)
        require(errors.isEmpty()) { errors.joinToString(" ") }
        ensureDefaultCategories()
        if (!existingTransactionId.isNullOrBlank()) {
            require(dao.getIncomeEntriesOnce().none { it.linkedTransactionId == existingTransactionId }) {
                "That transaction already counts as received income."
            }
        }

        val linkedTxId = when {
            !existingTransactionId.isNullOrBlank() -> existingTransactionId
            createLedgerTransaction -> {
                val tx = TransactionEntity(
                    amountPaise = amountPaise,
                    type = TransactionType.INCOME.name,
                    timestampMillis = receivedDateMillis,
                    accountId = accountId ?: source.accountId,
                    categoryId = source.categoryId ?: runCatching {
                        com.example.domain.engine.IncomeSourceKind.valueOf(source.kind).defaultCategoryId
                    }.getOrDefault("cat_other_income"),
                    merchant = source.name,
                    description = notes.ifBlank { "Income received (${entry.periodKey})" },
                    paymentMethod = PaymentMethod.NET_BANKING.name,
                    source = TransactionSource.MANUAL.name,
                    status = TransactionStatus.CONFIRMED.name,
                    isReviewed = true,
                    notes = notes
                )
                saveTransaction(tx)
                tx.id
            }
            else -> entry.linkedTransactionId
        }

        val newReceived = entry.receivedAmountPaise + amountPaise
        val newStatus = com.example.domain.engine.IncomeEngine.resolveStatus(
            storedStatus = entry.status,
            expectedAmountPaise = entry.expectedAmountPaise,
            receivedAmountPaise = newReceived,
            expectedDateMillis = entry.expectedDateMillis,
            nowMillis = receivedDateMillis
        )
        val updated = entry.copy(
            receivedAmountPaise = newReceived,
            receivedDateMillis = receivedDateMillis,
            status = newStatus.name,
            linkedTransactionId = linkedTxId ?: entry.linkedTransactionId,
            accountId = accountId ?: entry.accountId ?: source.accountId,
            notes = if (notes.isNotBlank()) listOf(entry.notes, notes).filter { it.isNotBlank() }.joinToString(" · ") else entry.notes,
            updatedAt = System.currentTimeMillis(),
            revision = entry.revision + 1
        )
        dao.upsertIncomeEntry(updated)
        recordOutbox("IncomeEntry", updated.id, "RECEIPT", json.encodeToString(updated), updated.revision)
        updated
    }

    // Payslip Records (Sprint 4)
    suspend fun savePayslipRecord(record: PayslipRecordEntity) {
        require(Regex("""^\d{4}-\d{2}$""").matches(record.monthKey)) { "Payslip month must be yyyy-MM." }
        if (record.grossPaise != null) require(record.grossPaise >= 0L) { "Gross salary cannot be negative." }
        if (record.totalDeductionsPaise != null) require(record.totalDeductionsPaise >= 0L) { "Deductions cannot be negative." }
        if (record.netPaise != null) require(record.netPaise >= 0L) { "Net salary cannot be negative." }
        val updated = record.copy(updatedAt = System.currentTimeMillis(), revision = record.revision + 1)
        dao.upsertPayslipRecord(updated)
        recordOutbox("PayslipRecord", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun deletePayslipRecordSoft(record: PayslipRecordEntity) {
        val deleted = record.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = record.revision + 1)
        dao.upsertPayslipRecord(deleted)
        recordOutbox("PayslipRecord", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // EPF / EPS Contributions (Sprint 4)
    suspend fun savePfAccount(account: PfAccountEntity) {
        val errors = com.example.domain.engine.EpfEpsEngine.validatePfAccount(account)
        require(errors.isEmpty()) { errors.joinToString(" ") }
        val updated = account.copy(updatedAt = System.currentTimeMillis(), revision = account.revision + 1)
        dao.upsertPfAccounts(listOf(updated))
        // The outbox gets no UAN digits.
        recordOutbox("PfAccount", updated.id, "UPSERT", json.encodeToString(updated.copy(uanLastFour = null)), updated.revision)
    }

    suspend fun saveEpfContribution(entry: EpfContributionEntity) {
        val errors = com.example.domain.engine.EpfEpsEngine.validateContribution(entry)
        require(errors.isEmpty()) { errors.joinToString(" ") }
        val updated = entry.copy(updatedAt = System.currentTimeMillis(), revision = entry.revision + 1)
        dao.upsertEpfContribution(updated)
        recordOutbox("EpfContribution", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun deleteEpfContributionSoft(entry: EpfContributionEntity) {
        val deleted = entry.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = entry.revision + 1)
        dao.upsertEpfContribution(deleted)
        recordOutbox("EpfContribution", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // Budget CRUD
    suspend fun saveBudget(budget: BudgetEntity) {
        val updated = budget.copy(updatedAt = System.currentTimeMillis(), revision = budget.revision + 1)
        dao.upsertBudget(updated)
        recordOutbox("Budget", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    /** Duplicates a budget into [targetMonthKey] with optional carry-forward rollover. */
    suspend fun duplicateBudget(
        source: BudgetEntity,
        targetMonthKey: String = com.example.domain.engine.BudgetEngine.nextMonthKey(source.monthKey),
        rolloverMode: com.example.domain.engine.BudgetRolloverMode =
            if (source.rolloverEnabled) com.example.domain.engine.BudgetRolloverMode.POSITIVE_ONLY
            else com.example.domain.engine.BudgetRolloverMode.NONE
    ): BudgetEntity = runInTransaction {
        val eval = com.example.domain.engine.BudgetEngine.evaluateBudget(
            budget = source,
            transactions = dao.getTransactionsOnce(),
            splits = dao.getTransactionSplitsOnce()
        )
        val carry = com.example.domain.engine.BudgetEngine.computeRolloverCarryForwardPaise(
            effectiveLimitPaise = eval.effectiveLimitPaise,
            actualSpentPaise = eval.actualSpentPaise,
            mode = rolloverMode
        )
        val copy = com.example.domain.engine.BudgetEngine.duplicateForPeriod(source, targetMonthKey, carry)
        dao.upsertBudget(copy)
        recordOutbox("Budget", copy.id, "UPSERT", json.encodeToString(copy), copy.revision)
        copy
    }

    suspend fun deleteBudgetSoft(budget: BudgetEntity) {
        val deleted = budget.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = budget.revision + 1)
        dao.upsertBudget(deleted)
        recordOutbox("Budget", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // Savings Goals
    suspend fun saveSavingsGoal(goal: SavingsGoalEntity) {
        val updated = goal.copy(updatedAt = System.currentTimeMillis(), revision = goal.revision + 1)
        dao.upsertSavingsGoal(updated)
        recordOutbox("SavingsGoal", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun addGoalContribution(
        goal: SavingsGoalEntity,
        amountPaise: Long,
        accountId: String?,
        notes: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) = runInTransaction {
        val validation = com.example.domain.engine.LedgerValidator.validateGoalContribution(amountPaise)
        require(validation is com.example.domain.engine.LedgerValidationResult.Valid) {
            (validation as com.example.domain.engine.LedgerValidationResult.Invalid).message
        }
        val contribution = GoalContributionEntity(
            goalId = goal.id,
            amountPaise = amountPaise,
            timestampMillis = timestampMillis,
            accountId = accountId,
            notes = notes
        )
        dao.upsertGoalContribution(contribution)
        val now = System.currentTimeMillis()
        val newSaved = goal.savedAmountPaise + amountPaise
        val completed = newSaved >= goal.targetAmountPaise
        val updatedGoal = goal.copy(
            savedAmountPaise = newSaved,
            isCompleted = completed,
            completedAtMillis = if (completed && goal.completedAtMillis == null) now else goal.completedAtMillis,
            updatedAt = now,
            revision = goal.revision + 1
        )
        dao.upsertSavingsGoal(updatedGoal)
        recordOutbox("SavingsGoal", updatedGoal.id, "UPSERT", json.encodeToString(updatedGoal), updatedGoal.revision)
    }

    /** Atomically withdraws a virtual allocation from a savings goal without altering bank net worth. */
    suspend fun withdrawGoalContribution(
        goal: SavingsGoalEntity,
        amountPaise: Long,
        accountId: String?,
        notes: String = "Goal withdrawal"
    ) = runInTransaction {
        require(amountPaise > 0L) { "Withdrawal amount must be positive." }
        require(amountPaise <= goal.savedAmountPaise) { "Cannot withdraw more than the saved goal amount." }
        val contribution = GoalContributionEntity(
            goalId = goal.id,
            amountPaise = -amountPaise,
            accountId = accountId,
            notes = notes
        )
        dao.upsertGoalContribution(contribution)
        val now = System.currentTimeMillis()
        val newSaved = (goal.savedAmountPaise - amountPaise).coerceAtLeast(0L)
        val updatedGoal = goal.copy(
            savedAmountPaise = newSaved,
            isCompleted = newSaved >= goal.targetAmountPaise,
            completedAtMillis = if (newSaved < goal.targetAmountPaise) null else goal.completedAtMillis,
            updatedAt = now,
            revision = goal.revision + 1
        )
        dao.upsertSavingsGoal(updatedGoal)
        recordOutbox("SavingsGoal", updatedGoal.id, "UPSERT", json.encodeToString(updatedGoal), updatedGoal.revision)
    }

    suspend fun deleteGoalSoft(goal: SavingsGoalEntity) {
        val deleted = goal.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = goal.revision + 1)
        dao.upsertSavingsGoal(deleted)
        recordOutbox("SavingsGoal", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // Recurring Payments
    suspend fun saveRecurringPayment(payment: RecurringPaymentEntity) {
        val updated = payment.copy(updatedAt = System.currentTimeMillis(), revision = payment.revision + 1)
        dao.upsertRecurringPayment(updated)
        recordOutbox("RecurringPayment", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun deleteRecurringSoft(payment: RecurringPaymentEntity) {
        val deleted = payment.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = payment.revision + 1)
        dao.upsertRecurringPayment(deleted)
        recordOutbox("RecurringPayment", deleted.id, "DELETE", "{}", deleted.revision)
    }

    /**
     * Atomically and idempotently executes a recurring schedule into a ledger transaction.
     * Repeated calls for the same schedule + due date return null without creating duplicates.
     */
    suspend fun executeRecurringPayment(
        payment: RecurringPaymentEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): TransactionEntity? = runInTransaction {
        val live = dao.getRecurringPaymentsOnce().firstOrNull { it.id == payment.id && !it.isDeleted }
            ?: return@runInTransaction null
        if (!live.isActive) return@runInTransaction null
        val targetDue = payment.nextDueDateMillis
        val key = com.example.domain.engine.RecurringPaymentsEngine.executionKey(live.id, targetDue)
        val alreadyExecuted = dao.getTransactionsOnce().any { !it.isDeleted && it.paymentTarget == key }
        if (alreadyExecuted || live.nextDueDateMillis != targetDue) return@runInTransaction null

        val txType = if (live.type == TransactionType.INCOME.name) TransactionType.INCOME else TransactionType.EXPENSE
        val tx = TransactionEntity(
            amountPaise = live.amountPaise,
            type = txType.name,
            timestampMillis = nowMillis,
            accountId = live.accountId,
            categoryId = live.categoryId,
            merchant = live.title,
            description = "Scheduled recurring execution",
            paymentMethod = PaymentMethod.AUTO_DEBIT.name,
            source = TransactionSource.MANUAL.name,
            status = TransactionStatus.CONFIRMED.name,
            paymentTarget = key,
            isReviewed = true,
            notes = "Executed from recurring schedule ${live.id}"
        )
        saveTransaction(tx)
        val nextDue = com.example.domain.engine.RecurringPaymentsEngine.nextDueDate(live)
        saveRecurringPayment(live.copy(nextDueDateMillis = nextDue, lastPaidMillis = nowMillis))
        tx
    }

    /**
     * Atomically settles an IOU principal balance while recording any interest/fee separately.
     * Principal repayment is recorded as a TRANSFER (never income/expense).
     */
    suspend fun settlePersonDebtWithInterest(
        debt: PersonDebtEntity,
        principalPaise: Long,
        interestOrFeePaise: Long = 0L,
        accountId: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        note: String = ""
    ) = runInTransaction {
        val live = dao.getPersonDebtsOnce().firstOrNull { it.id == debt.id && !it.isDeleted }
            ?: throw IllegalArgumentException("IOU record not found.")
        val breakdown = com.example.domain.engine.IouEngine.computeSettlement(live, principalPaise, interestOrFeePaise)
        val isLent = live.direction == com.example.data.local.entity.DebtDirection.LENT.name
        if (breakdown.principalAppliedPaise > 0L && !accountId.isNullOrBlank()) {
            saveTransaction(
                TransactionEntity(
                    amountPaise = breakdown.principalAppliedPaise,
                    type = TransactionType.TRANSFER.name,
                    timestampMillis = nowMillis,
                    accountId = if (isLent) null else accountId,
                    destinationAccountId = if (isLent) accountId else null,
                    categoryId = "cat_settlement",
                    merchant = "${live.personName} IOU Settlement",
                    description = "Principal settlement",
                    paymentMethod = PaymentMethod.UPI.name,
                    source = TransactionSource.MANUAL.name,
                    status = TransactionStatus.CONFIRMED.name,
                    isReviewed = true,
                    notes = note,
                    paymentTarget = "iou:${live.id}"
                )
            )
        }
        if (breakdown.interestOrFeePaise > 0L && !accountId.isNullOrBlank()) {
            saveTransaction(
                TransactionEntity(
                    amountPaise = breakdown.interestOrFeePaise,
                    type = if (isLent) TransactionType.INCOME.name else TransactionType.EXPENSE.name,
                    timestampMillis = nowMillis,
                    accountId = accountId,
                    categoryId = if (isLent) "cat_interest" else "cat_bills",
                    merchant = "${live.personName} IOU Interest",
                    description = "Interest/fee component",
                    paymentMethod = PaymentMethod.UPI.name,
                    source = TransactionSource.MANUAL.name,
                    status = TransactionStatus.CONFIRMED.name,
                    isReviewed = true,
                    notes = note,
                    paymentTarget = "iou:${live.id}"
                )
            )
        }
        savePersonDebt(live.copy(settledPaise = live.settledPaise + breakdown.principalAppliedPaise))
    }

    // Automated Detection Pipeline
    suspend fun ingestRawTextDetection(
        rawSource: TransactionSource,
        sourceLabel: String,
        rawText: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): DetectionRecordEntity? {
        ensureDefaultCategories()
        val categories = dao.getCategoriesOnce()
        val existingTx = dao.getTransactionsOnce()
        val existingDet = dao.getDetectionsOnce()
        val isSmsSource = rawSource == TransactionSource.SMS_INBOX || rawSource == TransactionSource.SMS_PASTE
        val parsedRecord = if (isSmsSource) {
            val pipeline = com.example.domain.sms.SmsParserPipeline()
            val sanitized = com.example.domain.sms.SmsParserPipeline.sanitize(rawText)
            val outcome = pipeline.parse(
                message = com.example.domain.engine.SmsMessage(sourceLabel, rawText, timestampMillis),
                categories = categories,
                existingTransactions = existingTx
            )
            when (outcome) {
                is com.example.domain.sms.SmsParseOutcome.Ignored -> {
                    // For pasted SMS without bank header, fall back safely to generic parser (still rejects OTP/promo).
                    if (rawSource == TransactionSource.SMS_PASTE &&
                        outcome.reason == com.example.domain.sms.SmsRejectionReason.NON_FINANCIAL_SENDER
                    ) {
                        TransactionParserEngine.buildDetectionRecord(
                            rawSource = rawSource,
                            sourceLabel = sourceLabel,
                            rawText = sanitized,
                            timestampMillis = timestampMillis,
                            categories = categories,
                            existingTransactions = existingTx,
                            existingDetections = existingDet
                        )
                    } else null
                }
                is com.example.domain.sms.SmsParseOutcome.Parsed -> {
                    val c = outcome.candidate
                    DetectionRecordEntity(
                        rawSource = rawSource.name,
                        sourceLabel = sourceLabel,
                        amountPaise = c.amountPaise,
                        direction = c.direction.name,
                        merchant = c.merchant,
                        accountHint = c.accountHint,
                        timestampMillis = c.timestampMillis,
                        confidencePercent = c.confidencePercent,
                        suggestedCategoryId = c.suggestedCategoryId,
                        matchedDuplicateTxId = null,
                        // Raw SMS body is intentionally never persisted on detection records.
                        notes = "Adapter: ${c.adapterId} · fp:${c.messageFingerprint.take(12)}"
                    )
                }
                is com.example.domain.sms.SmsParseOutcome.Duplicate -> {
                    val c = outcome.candidate
                    DetectionRecordEntity(
                        rawSource = rawSource.name,
                        sourceLabel = sourceLabel,
                        amountPaise = c.amountPaise,
                        direction = c.direction.name,
                        merchant = c.merchant,
                        accountHint = c.accountHint,
                        timestampMillis = c.timestampMillis,
                        confidencePercent = c.confidencePercent,
                        suggestedCategoryId = c.suggestedCategoryId,
                        matchedDuplicateTxId = outcome.matchedFingerprintOrTxId,
                        notes = "Duplicate (${c.adapterId}) · fp:${c.messageFingerprint.take(12)}"
                    )
                }
            }
        } else {
            TransactionParserEngine.buildDetectionRecord(
                rawSource = rawSource,
                sourceLabel = sourceLabel,
                rawText = rawText,
                timestampMillis = timestampMillis,
                categories = categories,
                existingTransactions = existingTx,
                existingDetections = existingDet
            )
        } ?: return null
        val rules = merchantCategoryRules(existingTx, categories)
        val learnedCategory = learnedCategoryId(
            merchant = parsedRecord.merchant,
            notes = parsedRecord.notes,
            isIncome = parsedRecord.direction == DetectionDirection.CREDIT.name,
            categories = categories,
            rules = rules
        )
        val record = parsedRecord.copy(suggestedCategoryId = learnedCategory ?: parsedRecord.suggestedCategoryId)

        val prefs = prefsRepo.preferences.first()
        val shouldAutoPost = prefs.autoPostHighConfidence &&
            record.confidencePercent >= 90 &&
            record.matchedDuplicateTxId == null &&
            record.suggestedCategoryId != null

        if (shouldAutoPost) {
            val (defaultAccountId, defaultCardId) = matchAccountOrCardByHint(record.accountHint, record.sourceLabel)
            runInTransaction {
                saveTransaction(
                    TransactionEntity(
                        amountPaise = record.amountPaise,
                        type = if (record.direction == DetectionDirection.CREDIT.name) {
                            TransactionType.INCOME.name
                        } else {
                            TransactionType.EXPENSE.name
                        },
                        timestampMillis = record.timestampMillis,
                        accountId = defaultAccountId,
                        creditCardId = defaultCardId,
                        categoryId = record.suggestedCategoryId,
                        merchant = record.merchant,
                        description = "Auto-posted from ${record.sourceLabel}",
                        paymentMethod = if (defaultCardId != null) PaymentMethod.CARD.name else PaymentMethod.UPI.name,
                        source = record.rawSource,
                        status = TransactionStatus.CONFIRMED.name,
                        isReviewed = false,
                        notes = record.notes
                    )
                )
                val approvedRecord = record.copy(status = DetectionStatus.APPROVED.name)
                dao.upsertDetection(approvedRecord)
            }
            return record.copy(status = DetectionStatus.APPROVED.name)
        } else {
            dao.upsertDetection(record)
            return record
        }
    }

    /** Accounts whose balance is known to be right, with when and how much. */
    private suspend fun settledBalances(): Map<String, Pair<Long, Long>> {
        val stored = dao.getTransactionsOnce()
        val messageAt = prefsRepo.preferences.first().whatsappBalanceTimestamps
        return dao.getAccountsOnce().associate { account ->
            val at = AccountMatcher.balanceKnownAtMillis(account, stored, messageAt[account.id])
            account.id to (at to AccountEngine.balanceAsOfMillis(account, stored, at))
        }.filterValues { it.first > 0L }
    }

    /** Older entries added or removed since [settled] was read are already part of a known balance, so they don't move it. */
    private suspend fun keepSettled(settled: Map<String, Pair<Long, Long>>, except: Set<String> = emptySet()) {
        val stored = dao.getTransactionsOnce()
        for (account in dao.getAccountsOnce()) {
            if (account.id in except) continue
            val (at, before) = settled[account.id] ?: continue
            val shift = before - AccountEngine.balanceAsOfMillis(account, stored, at)
            if (shift != 0L) saveAccount(account.copy(reconciliationOffsetPaise = account.reconciliationOffsetPaise + shift))
        }
    }

    /** [rows] compared with everything already here. */
    suspend fun markCsvDuplicates(rows: List<com.example.domain.engine.ImportRow>, accountId: String?, cardId: String?) = CsvStatementEngine.markDuplicates(
        rows, dao.getTransactionsOnce(), dao.getDetectionsOnce().filter { it.status == DetectionStatus.PENDING.name }, accountId, cardId
    )

    /**
     * Imports statement rows in one transaction: into an account or card, or into the review queue when both are null.
     * Ids start with [batch], so [undoCsvImport] can find them again.
     */
    suspend fun importCsvRows(rows: List<com.example.domain.engine.ImportRow>, accountId: String?, cardId: String?, batch: String): Int {
        ensureDefaultCategories()
        val categories = dao.getCategoriesOnce()
        val good = rows.filter { it.error == null }
        if (accountId == null && cardId == null) {
            dao.upsertDetections(good.map { CsvStatementEngine.toDetection(it, categories, "${batch}_${it.line}") })
            return good.size
        }
        val rules = merchantCategoryRules(dao.getTransactionsOnce(), categories)
        val digits = accountId?.let { id -> dao.getAccountsOnce().first { it.id == id }.lastFourDigits } ?: dao.getCreditCardsOnce().first { it.id == cardId }.lastFourDigits
        runInTransaction {
            val settled = settledBalances()
            for (row in good) {
                // Paying a card bill moves money you already spent, so it is a transfer on both sides.
                val billPayment = if (row.moneyIn) cardId != null && cardCreditRegex.containsMatchIn(row.merchant) else cardId == null && cardBillRegex.containsMatchIn(row.merchant)
                val category = if (billPayment) null else learnedCategoryId(row.merchant, row.notes, row.moneyIn, categories, rules) ?: CsvStatementEngine.suggestCategoryId(row, categories)
                saveTransaction(
                    TransactionEntity(
                        id = "${batch}_${row.line}", amountPaise = row.paise, timestampMillis = row.timestampMillis, accountId = accountId, creditCardId = cardId, categoryId = category,
                        type = when {
                            billPayment -> TransactionType.TRANSFER.name
                            !row.moneyIn -> TransactionType.EXPENSE.name
                            cardId != null || category == "cat_refund" -> TransactionType.REFUND.name
                            else -> TransactionType.INCOME.name
                        },
                        merchant = row.merchant.take(120), description = "From CSV statement $digits".trim(), notes = row.notes,
                        paymentMethod = if (cardId != null) PaymentMethod.CREDIT_CARD.name else PaymentMethod.OTHER.name, source = TransactionSource.CSV_IMPORT.name,
                        isReviewed = false, isCreditCardBillPayment = billPayment
                    )
                )
            }
            keepSettled(settled)
        }
        return good.size
    }

    /** Takes back everything one import added, including entries still waiting for review. Returns how many. */
    suspend fun undoCsvImport(batch: String): Int {
        var count = 0
        runInTransaction {
            val settled = settledBalances()
            dao.getTransactionsOnce().filter { it.id.startsWith("${batch}_") }.forEach { deleteTransactionSoft(it); count++ }
            dao.getDetectionsOnce().filter { it.id.startsWith("${batch}_") && it.status == DetectionStatus.PENDING.name }.forEach { dismissDetection(it); count++ }
            keepSettled(settled)
        }
        return count
    }

    suspend fun accountBalances(): Map<String, Long> {
        val stored = dao.getTransactionsOnce()
        return dao.getAccountsOnce().associate { it.id to AccountingEngine.computeAccountBalancePaise(it, stored) }
    }

    suspend fun approveDetection(
        detection: DetectionRecordEntity,
        accountId: String?,
        creditCardId: String?,
        categoryId: String?,
        merchantOverride: String,
        typeOverride: TransactionType? = null,
        isCreditCardBillPayment: Boolean = false
    ) {
        val finalCatId = categoryId ?: detection.suggestedCategoryId
        val selectedCat = finalCatId?.let { id -> dao.getCategoriesOnce().firstOrNull { it.id == id } }
        val resolvedType = when {
            typeOverride != null -> typeOverride
            selectedCat?.id == "cat_refund" -> TransactionType.REFUND
            selectedCat?.type == CategoryType.INCOME.name -> TransactionType.INCOME
            selectedCat?.type == CategoryType.EXPENSE.name -> TransactionType.EXPENSE
            detection.direction == DetectionDirection.CREDIT.name -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }
        val persistedCatId = if (resolvedType == TransactionType.TRANSFER || resolvedType == TransactionType.REVERSAL) {
            null
        } else {
            finalCatId
        }
        runInTransaction {
            saveTransaction(
                TransactionEntity(
                    amountPaise = detection.amountPaise,
                    type = resolvedType.name,
                    timestampMillis = detection.timestampMillis,
                    accountId = if (resolvedType != TransactionType.TRANSFER && creditCardId != null) null else accountId,
                    creditCardId = if (resolvedType == TransactionType.TRANSFER && !isCreditCardBillPayment) null else creditCardId,
                    categoryId = persistedCatId,
                    merchant = merchantOverride.ifBlank { detection.merchant },
                    description = "Confirmed from ${detection.sourceLabel}",
                    paymentMethod = if (creditCardId != null && resolvedType != TransactionType.TRANSFER) PaymentMethod.CARD.name else PaymentMethod.UPI.name,
                    source = detection.rawSource,
                    status = TransactionStatus.CONFIRMED.name,
                    isReviewed = true,
                    notes = detection.notes,
                    isCreditCardBillPayment = resolvedType == TransactionType.TRANSFER && isCreditCardBillPayment
                )
            )
            dao.upsertDetection(detection.copy(status = DetectionStatus.APPROVED.name))
        }
    }

    suspend fun dismissDetection(detection: DetectionRecordEntity) {
        dao.upsertDetection(detection.copy(status = DetectionStatus.DISMISSED.name))
    }

    /** No safe match leaves the entry unassigned rather than changing the wrong account's balance. */
    private suspend fun matchAccountOrCardByHint(hint: String, bankLabel: String): Pair<String?, String?> =
        AccountMatcher.matchEntry(hint, bankLabel, dao.getAccountsOnce(), dao.getCreditCardsOnce())

    /**
     * Reads what bank SMS say about the user's money and mirrors it into the ledger:
     * accounts (with latest SMS balance), credit cards (bill, min due, due date, limit),
     * EMIs (loans when tenure is known, otherwise monthly recurring dues), and recent
     * transactions as review-able detections. Safe to run repeatedly.
     */
    suspend fun syncFromSms(messages: List<SmsMessage>, nowMillis: Long = System.currentTimeMillis()): SmsSyncResult {
        val ignoreUntil = prefsRepo.preferences.first().ignoreMessagesUntilMillis
        @Suppress("NAME_SHADOWING") val messages = messages.filter { it.timestampMillis > ignoreUntil }
        ensureDefaultCategories()
        val insights = SmsInsightEngine.analyze(messages)
        val dayMs = 24L * 60L * 60L * 1000L
        var accountsTouched = 0
        var cardsTouched = 0
        var emisTouched = 0
        var detectionsAdded = 0

        // Balances the user or a bank message already settled, so older entries found by this scan don't shift them.
        val settled = settledBalances()
        // Accounts whose balance comes from an SMS in this scan, with that SMS's time.
        val balanceSmsAt = mutableMapOf<String, Long>()

        // Entities are mirrored twice: first so new accounts/cards exist for transaction matching,
        // then again so balances reconcile to SMS after the transactions are posted.
        suspend fun mirrorEntities() = runInTransaction {
            var transactions = dao.getTransactionsOnce()
            val confirmedTimestamps = prefsRepo.preferences.first().whatsappBalanceTimestamps

            // Accounts: only ones active in the last ~13 months.
            val allAccounts = dao.getAllAccountsIncludingDeleted()
            val existingAccounts = allAccounts.filter { !it.isDeleted }.toMutableList()
            for (acc in insights.accounts.filter { nowMillis - it.lastSeenMillis <= 400 * dayMs }) {
                val candidates = allAccounts.filter { AccountMatcher.isSameAccount(it, acc.bankName, acc.digits) }
                val live = existingAccounts.filter { a -> candidates.any { it.id == a.id } }
                // Several accounts fit and the message can't say which one: change nothing.
                if (live.count(AccountMatcher::isTyped) > 1 ||
                    live.any { a -> live.any { !AccountMatcher.sameDigits(a.lastFourDigits, it.lastFourDigits) } }
                ) continue
                // A deleted row still owns the history; reuse it (undeleted) and fold duplicates into it,
                // otherwise a fresh row would sit frozen at the last SMS balance. An account the user typed is always kept.
                val existing = live.firstOrNull(AccountMatcher::isTyped) ?: live.firstOrNull()
                    ?: candidates.maxByOrNull { a -> transactions.count { it.accountId == a.id } }?.copy(isDeleted = false)
                val sameDigits = candidates.filter { existing != null && AccountMatcher.sameDigits(it.lastFourDigits, existing.lastFourDigits) }
                if (existing != null) {
                    val existingItem = existing
                    val strays = sameDigits.map { it.id }.toSet() - existingItem.id
                    val moved = transactions.filter { it.accountId in strays || it.destinationAccountId in strays }.map {
                        it.copy(
                            accountId = if (it.accountId in strays) existingItem.id else it.accountId,
                            destinationAccountId = if (it.destinationAccountId in strays) existingItem.id else it.destinationAccountId
                        )
                    }
                    if (moved.isNotEmpty()) {
                        dao.upsertTransactions(moved)
                        transactions = dao.getTransactionsOnce()
                    }
                    sameDigits.filter { it.id in strays && !it.isDeleted }.forEach { deleteAccountSoft(it) }
                    if (existingAccounts.none { it.id == existingItem.id }) {
                        existingAccounts.removeAll { it.id in strays }
                        saveAccount(existingItem)
                        existingAccounts += existingItem
                    }
                }
                var entity = existing ?: AccountEntity(
                    name = "${acc.bankName} ••${acc.digits}",
                    type = AccountType.SAVINGS.name,
                    institution = acc.bankName,
                    lastFourDigits = acc.digits,
                    balanceProvenance = BalanceProvenance.DISCOVERED.name
                )
                if (entity.lastFourDigits.length < acc.digits.length) entity = entity.copy(lastFourDigits = acc.digits)
                val smsBalance = acc.balancePaise
                val knownAt = if (existing == null) 0L
                else AccountMatcher.balanceKnownAtMillis(entity, transactions, confirmedTimestamps[entity.id])
                // The latest bank SMS is authoritative unless a newer balance was typed, corrected or read from WhatsApp.
                // RECONCILED was set by old builds and used to freeze the balance forever; treat it like any other discovered balance.
                if (smsBalance != null &&
                    !AccountMatcher.keepsManualBalance(entity) &&
                    acc.balanceAtMillis >= knownAt
                ) {
                    balanceSmsAt[entity.id] = acc.balanceAtMillis
                    // The SMS balance is a snapshot at that message; later transactions must still move it.
                    val computedWithoutOffset = AccountingEngine.computeAccountBalancePaise(
                        entity.copy(reconciliationOffsetPaise = 0L),
                        transactions.filter { it.timestampMillis <= acc.balanceAtMillis }
                    )
                    entity = entity.copy(
                        reconciliationOffsetPaise = smsBalance - computedWithoutOffset,
                        balanceProvenance = BalanceProvenance.DISCOVERED.name
                    )
                }
                if (entity != existing) {
                    saveAccount(entity)
                    existingAccounts.removeAll { it.id == entity.id }
                    existingAccounts += entity
                    accountsTouched++
                }
            }

            // Credit cards
            val freshCards = insights.cards.filter { nowMillis - it.lastSeenMillis <= 400 * dayMs }
            val existingCards = dao.getCreditCardsOnce().filter { !it.isDeleted }
            val bankOutstandingSums = freshCards.groupBy { it.bankName }.mapValues { (_, list) -> list.sumOf { it.outstandingPaise } }
            val explicitBankLimits = buildMap {
                existingCards.filter { it.creditLimitPaise > 0L }.forEach { put(it.bankName, it.creditLimitPaise) }
                freshCards.forEach { c -> c.creditLimitPaise?.let { put(c.bankName, it) } }
            }
            // Also check for unlinked bank-account bill payments (e.g. Bharat Connect / BBPS / CRED)
            // where the card issuer didn't send a separate "payment received" SMS for that cycle.
            val matchedBillPaymentIds = mutableSetOf<String>()
            val unpaidByCard = freshCards.mapNotNull { c ->
                val stmtDue = c.statementTotalDuePaise
                    ?.let { (it - c.paymentsSinceStatementPaise).coerceAtLeast(0L) } ?: 0L
                val stmtDate = c.statementDateMillis
                if (stmtDue > 0L && stmtDate != null) Triple(c.last4, stmtDue, stmtDate) else null
            }
            val matchedPaymentByLast4 = mutableMapOf<String, Long>()
            if (unpaidByCard.isNotEmpty()) {
                // A debit already linked to a card (by the user or an earlier sync) still pays that card's bill.
                val cardIdByLast4 = existingCards.associate { it.lastFourDigits to it.id }
                fun linkedCardId(tx: TransactionEntity) =
                    tx.creditCardId ?: tx.paymentTarget?.removePrefix("card:")?.takeIf { tx.paymentTarget!!.startsWith("card:") }
                val candidateBillPayments = transactions.filter { tx ->
                    !tx.isDeleted && tx.type != TransactionType.INCOME.name && tx.type != TransactionType.REFUND.name &&
                        (linkedCardId(tx) != null || tx.paymentTarget.isNullOrBlank()) &&
                        (tx.isCreditCardBillPayment || billPaymentRegex.containsMatchIn("${tx.merchant} ${tx.notes}"))
                }.sortedByDescending { it.timestampMillis }
                for (tx in candidateBillPayments) {
                    val linked = linkedCardId(tx)
                    val hits = unpaidByCard.filter { (last4, stmtDue, stmtDate) ->
                        last4 !in matchedPaymentByLast4 &&
                            (linked == null || cardIdByLast4[last4] == linked) &&
                            tx.timestampMillis > stmtDate &&
                            kotlin.math.abs(tx.amountPaise - stmtDue) <= 200L
                    }
                    if (hits.size == 1 && tx.id !in matchedBillPaymentIds) {
                        val (last4, stmtDue, _) = hits.first()
                        matchedPaymentByLast4[last4] = stmtDue
                        matchedBillPaymentIds += tx.id
                    }
                }
            }
            for (card in freshCards) {
                val existing = existingCards.firstOrNull { it.lastFourDigits == card.last4 }
                val matchedBillPaid = matchedPaymentByLast4[card.last4] ?: 0L
                val outstanding = (card.outstandingPaise - matchedBillPaid).coerceAtLeast(0L)
                // When multiple cards from one bank share a credit limit (e.g. HDFC UPI RuPay + primary card),
                // combined outstanding + reported available limit matches the sibling's exact limit.
                val siblingLimit = explicitBankLimits[card.bankName]
                val sharesSiblingLimit = siblingLimit != null && card.availableLimitPaise != null &&
                    (bankOutstandingSums[card.bankName] ?: 0L).let { combined ->
                        kotlin.math.abs((combined + card.availableLimitPaise) - siblingLimit) <= 50_000L
                    }
                // An exact limit (statement or "credit limit set to" SMS) wins; then a verified shared limit;
                // otherwise keep what's stored. Only a card with no limit yet gets available + owed.
                val limit = card.creditLimitPaise
                    ?: siblingLimit?.takeIf { sharesSiblingLimit }
                    ?: existing?.creditLimitPaise?.takeIf { it > 0L }
                    ?: card.availableLimitPaise?.let { it + outstanding }
                    ?: 0L
                val statementRemaining = card.statementTotalDuePaise
                    ?.let { (it - card.paymentsSinceStatementPaise - matchedBillPaid).coerceAtLeast(0L) } ?: 0L
                val dueDay = card.dueDateMillis?.let { dayOfMonth(it) } ?: existing?.dueDayOfMonth ?: 5
                val billingDay = card.statementDateMillis?.let { dayOfMonth(it) } ?: existing?.billingDayOfMonth ?: 15
                val base = (existing ?: CreditCardEntity(
                    bankName = card.bankName,
                    nickname = "••${card.last4}",
                    lastFourDigits = card.last4,
                    creditLimitPaise = 0L
                )).copy(
                    creditLimitPaise = limit,
                    statementBalancePaise = statementRemaining,
                    minimumDuePaise = card.statementMinDuePaise?.takeIf { statementRemaining > 0L } ?: 0L,
                    dueDayOfMonth = dueDay,
                    billingDayOfMonth = billingDay,
                    manualOutstandingAdjustmentPaise = 0L,
                    lastStatementMillis = card.lastStatementCycleStartMillis,
                    nickname = existing?.nickname?.takeUnless { it.startsWith(card.bankName) } ?: "••${card.last4}"
                )
                // Reconcile so the app shows the SMS-derived outstanding, whatever has been recorded in-app.
                val inApp = AccountingEngine.computeCreditCardSummary(base, transactions, nowMillis).currentOutstandingPaise
                val entity = base.copy(manualOutstandingAdjustmentPaise = outstanding - inApp)
                if (entity != existing) {
                    saveCreditCard(entity)
                    cardsTouched++
                }
            }

            // EMIs: active means an EMI message in the last ~75 days.
            val emiCategoryId = dao.getCategoriesOnce()
                .firstOrNull { it.id == "cat_emi" || it.name.contains("EMI", ignoreCase = true) }?.id
            val existingLoans = dao.getLoansOnce().filter { !it.isDeleted }
            val existingRecurring = dao.getRecurringPaymentsOnce().filter { !it.isDeleted }
            for (emi in insights.emis.filter { nowMillis - it.lastSeenMillis <= 75 * dayMs }) {
                val title = "${emi.lender} EMI"
                if (emi.principalPaise != null && emi.tenureMonths != null) {
                    // Statement-mirrored card EMI ("ccemi-…") already covers this plan.
                    if (existingLoans.any { it.id.startsWith("ccemi-") && kotlin.math.abs(it.originalPrincipalPaise - emi.principalPaise) <= 10_000 }) continue
                    val existing = existingLoans.firstOrNull { it.name == title && it.emiAmountPaise == emi.emiPaise }
                    val loan = existing ?: LoanEntity(
                        id = SMS_LOAN_PREFIX + java.util.UUID.randomUUID(),
                        name = title,
                        lender = emi.lender,
                        loanType = if (emi.linkedCardLast4 != null) LoanType.CREDIT_CARD_EMI.name else LoanType.PERSONAL.name,
                        originalPrincipalPaise = emi.principalPaise,
                        interestRateBps = impliedAnnualRateBps(emi.principalPaise, emi.emiPaise, emi.tenureMonths),
                        emiAmountPaise = emi.emiPaise,
                        startDateMillis = emi.startMillis,
                        tenureMonths = emi.tenureMonths,
                        paymentDayOfMonth = emi.dueDayOfMonth
                    )
                    if (loan != existing) {
                        saveLoan(loan)
                        emisTouched++
                    }
                } else {
                    // Already tracked as a loan (the user added its details): don't bring the bare EMI back.
                    if (existingLoans.any { kotlin.math.abs(it.emiAmountPaise - emi.emiPaise) <= 100L }) continue
                    val existing = existingRecurring.firstOrNull { it.title == title && kotlin.math.abs(it.amountPaise - emi.emiPaise) <= 100L }
                    val preservedNextDue = existing
                        ?.takeIf { it.lastPaidMillis != null && it.nextDueDateMillis > nowMillis }
                        ?.nextDueDateMillis
                    val payment = (existing ?: RecurringPaymentEntity(
                        title = title,
                        amountPaise = emi.emiPaise,
                        nextDueDateMillis = 0L,
                        categoryId = emiCategoryId,
                        reminderDaysBefore = 3
                    )).copy(
                        amountPaise = emi.emiPaise,
                        nextDueDateMillis = preservedNextDue
                            ?: DateUtils.nextOccurrenceForDayOfMonth(emi.dueDayOfMonth, nowMillis)
                    )
                    if (payment != existing) {
                        saveRecurringPayment(payment)
                        emisTouched++
                    }
                }
            }
        }

        // Entries the user made are never removed here. Builds before 27 November 2026 invented one for "Mark paid", but nothing
        // in the record tells it from a typed entry, so it stays. A bank debit that may be the same payment waits for review below.

        // Older builds booked card-bill payments as expenses and loan disbursals as income; fix unreviewed ones.
        val misbooked = dao.getTransactionsOnce().filter {
            !it.isDeleted && !it.isReviewed && it.source == TransactionSource.SMS_INBOX.name &&
                it.creditCardId == null && (
                    (it.type == TransactionType.EXPENSE.name && billPaymentRegex.containsMatchIn("${it.merchant} ${it.notes}")) ||
                        (it.type == TransactionType.INCOME.name && loanCreditRegex.containsMatchIn(it.merchant))
                    )
        }
        if (misbooked.isNotEmpty()) applyScannedTransactions(misbooked.map {
            val isBillPay = it.type == TransactionType.EXPENSE.name && billPaymentRegex.containsMatchIn("${it.merchant} ${it.notes}")
            it.copy(
                type = TransactionType.TRANSFER.name,
                categoryId = null,
                isCreditCardBillPayment = isBillPay || it.isCreditCardBillPayment,
                updatedAt = nowMillis,
                revision = it.revision + 1
            )
        })

        // Older builds fell back to cat_food / cat_salary whenever no keyword matched; leave those uncategorized so user can pick.
        val allCats = dao.getCategoriesOnce()
        val categoryFixes = dao.getTransactionsOnce().mapNotNull { tx ->
            if (tx.isDeleted || tx.isReviewed || tx.source != TransactionSource.SMS_INBOX.name) return@mapNotNull null
            if (tx.type != TransactionType.EXPENSE.name && tx.type != TransactionType.INCOME.name) return@mapNotNull null
            val isCredit = tx.type == TransactionType.INCOME.name
            val inferred = TransactionParserEngine.suggestCategoryForText(tx.merchant, tx.notes, isCredit, allCats)
            when {
                (tx.categoryId == "cat_food" || tx.categoryId == "cat_salary") && inferred == null ->
                    tx.copy(categoryId = null, updatedAt = nowMillis, revision = tx.revision + 1)
                tx.categoryId == null && inferred != null ->
                    tx.copy(categoryId = inferred.id, updatedAt = nowMillis, revision = tx.revision + 1)
                tx.categoryId == "cat_food" && inferred != null && inferred.id != "cat_food" ->
                    tx.copy(categoryId = inferred.id, updatedAt = nowMillis, revision = tx.revision + 1)
                else -> null
            }
        }
        applyScannedTransactions(categoryFixes)

        // Older builds posted card spends to an account when the card had not been discovered yet.
        // Re-check unreviewed SMS transactions against their source detection and move them.
        val approvedDetections = dao.getDetectionsOnce().filter {
            it.rawSource == TransactionSource.SMS_INBOX.name && it.status == DetectionStatus.APPROVED.name
        }
        val reassigned = dao.getTransactionsOnce().mapNotNull { tx ->
            if (tx.isDeleted || tx.isReviewed || tx.source != TransactionSource.SMS_INBOX.name) return@mapNotNull null
            if (tx.type != TransactionType.EXPENSE.name && tx.type != TransactionType.INCOME.name) return@mapNotNull null
            val det = approvedDetections.firstOrNull {
                it.amountPaise == tx.amountPaise && it.timestampMillis == tx.timestampMillis &&
                    (it.direction == DetectionDirection.DEBIT.name) == (tx.type == TransactionType.EXPENSE.name)
            } ?: return@mapNotNull null
            if (det.accountHint.isBlank()) return@mapNotNull null
            val (accountId, cardId) = matchAccountOrCardByHint(det.accountHint, det.sourceLabel)
            when {
                cardId != null && tx.creditCardId != cardId -> tx.copy(
                    accountId = null,
                    creditCardId = cardId,
                    paymentMethod = PaymentMethod.CREDIT_CARD.name,
                    updatedAt = nowMillis,
                    revision = tx.revision + 1
                )
                cardId == null && accountId != null && tx.creditCardId == null && tx.accountId != accountId -> tx.copy(
                    accountId = accountId,
                    updatedAt = nowMillis,
                    revision = tx.revision + 1
                )
                else -> null
            }
        }
        applyScannedTransactions(reassigned)

        mirrorEntities()

        // Recent money movements: bank SMS are authoritative, so confident ones post straight to the ledger
        // (balances are re-reconciled below, so nothing is double counted); the rest wait for review.
        val categories = dao.getCategoriesOnce()
        val existingTx = dao.getTransactionsOnce()
        val rules = merchantCategoryRules(existingTx, categories)
        val newDetections = mutableListOf<DetectionRecordEntity>()
        val knownDetections = dao.getDetectionsOnce().toMutableList()
        // The ordinary inbox window is shorter than many loans. Backfill a historical bank debit
        // only when a lender independently acknowledged that amount from the same payee.
        val receiptsByAmount = insights.paymentReceipts.groupBy { it.emiPaise }
        for (msg in insights.transactionMessages) {
            if (nowMillis - msg.timestampMillis > 60 * dayMs) {
                if (insights.paymentReceipts.none { EmiReceiptMatcher.nearReceipt(it, msg.timestampMillis) }) continue
                val parsed = TransactionParserEngine.parseText(msg.body, SmsInsightEngine.bankForSender(msg.sender).orEmpty(), categories) ?: continue
                if (parsed.direction != DetectionDirection.DEBIT || receiptsByAmount[parsed.amountPaise].orEmpty().none {
                        EmiReceiptMatcher.nearReceipt(it, msg.timestampMillis) && EmiReceiptMatcher.samePayee(it, parsed.merchant)
                    }) continue
            }
            val label = SmsInsightEngine.bankForSender(msg.sender) ?: msg.sender
            val parsedRecord = TransactionParserEngine.buildDetectionRecord(
                rawSource = TransactionSource.SMS_INBOX,
                sourceLabel = label,
                rawText = msg.body,
                timestampMillis = msg.timestampMillis,
                categories = categories,
                existingTransactions = existingTx,
                existingDetections = knownDetections
            ) ?: continue
            val learnedCategory = learnedCategoryId(
                merchant = parsedRecord.merchant,
                notes = parsedRecord.notes,
                isIncome = parsedRecord.direction == DetectionDirection.CREDIT.name,
                categories = categories,
                rules = rules
            )
            val record = parsedRecord.copy(suggestedCategoryId = learnedCategory ?: parsedRecord.suggestedCategoryId)
            if (record.matchedDuplicateTxId != null) continue
            val own = existingTx.filter { it.mayBeSamePayment(record) }
            val checked = if (own.isEmpty()) record else record.copy(matchedDuplicateTxId = own.minBy { kotlin.math.abs(it.timestampMillis - record.timestampMillis) }.id)
            newDetections += checked
            knownDetections += checked
        }
        if (newDetections.isNotEmpty()) dao.upsertDetections(newDetections)
        detectionsAdded = newDetections.size

        val toPost = dao.getDetectionsOnce().filter {
            it.rawSource == TransactionSource.SMS_INBOX.name &&
                it.status == DetectionStatus.PENDING.name &&
                it.matchedDuplicateTxId == null &&
                it.confidencePercent >= 70
        }
        runInTransaction {
            for (det in toPost) {
                val (accountId, cardId) = matchAccountOrCardByHint(det.accountHint, det.sourceLabel)
                val isDebit = det.direction == DetectionDirection.DEBIT.name
                val billPayment = isDebit && cardId == null &&
                    billPaymentRegex.containsMatchIn("${det.merchant} ${det.notes}")
                saveTransaction(
                    TransactionEntity(
                        amountPaise = det.amountPaise,
                        type = when {
                            billPayment || (!isDebit && cardId == null && loanCreditRegex.containsMatchIn(det.merchant)) ->
                                TransactionType.TRANSFER.name
                            isDebit -> TransactionType.EXPENSE.name
                            cardId != null || det.notes.contains("refund", true) || det.merchant.contains("refund", true) ->
                                TransactionType.REFUND.name
                            else -> TransactionType.INCOME.name
                        },
                        timestampMillis = det.timestampMillis,
                        accountId = if (cardId != null) null else accountId,
                        creditCardId = cardId,
                        categoryId = if (billPayment) null else det.suggestedCategoryId,
                        merchant = det.merchant,
                        description = "From ${det.sourceLabel} SMS",
                        paymentMethod = if (cardId != null) PaymentMethod.CREDIT_CARD.name else PaymentMethod.UPI.name,
                        source = det.rawSource,
                        status = TransactionStatus.CONFIRMED.name,
                        isReviewed = false,
                        notes = det.notes,
                        isCreditCardBillPayment = billPayment
                    )
                )
                dao.upsertDetection(det.copy(status = DetectionStatus.APPROVED.name))
            }
        }
        reconcileEmiReceipts(insights.paymentReceipts)
        if (toPost.isNotEmpty()) mirrorEntities()
        runInTransaction { keepSettled(settled, except = balanceSmsAt.keys) }
        balanceSmsAt.forEach { (id, at) -> prefsRepo.recordConfirmedBalanceTimestamp(id, at) }
        applyMerchantRules()
        runCatching { aiCategorize() }

        return SmsSyncResult(accountsTouched, cardsTouched, emisTouched, detectionsAdded, insights)
    }

    /**
     * An instalment or recurring payment the user entered, with the same amount near the same day as a bank debit. Too little
     * to treat them as one and too much to count both, so the user decides in Review. Nothing is changed or removed.
     */
    private fun TransactionEntity.mayBeSamePayment(bank: DetectionRecordEntity): Boolean =
        !isDeleted && source == TransactionSource.MANUAL.name && type == TransactionType.EXPENSE.name &&
            bank.direction == DetectionDirection.DEBIT.name && amountPaise == bank.amountPaise &&
            kotlin.math.abs(timestampMillis - bank.timestampMillis) <= 3 * 86_400_000L &&
            (paymentMethod == PaymentMethod.AUTO_DEBIT.name || description == "Recurring payment")

    private suspend fun reconcileEmiReceipts(receipts: List<SmsEmi>) {
        if (receipts.isEmpty()) return
        runInTransaction {
            val loans = dao.getLoansOnce()
            val debits = dao.getTransactionsOnce().filter {
                it.source != TransactionSource.MANUAL.name && it.isConfirmedDebit() && it.accountId != null
            }.groupBy { it.amountPaise }
            for (receipt in receipts) {
                // Include already-owned debits in ambiguity checks. A repeated receipt must not
                // spill onto a different debit after the first one has been claimed.
                val tx = debits[receipt.emiPaise].orEmpty().singleOrNull {
                    EmiReceiptMatcher.nearReceipt(receipt, it.timestampMillis) && EmiReceiptMatcher.samePayee(receipt, it.merchant)
                } ?: continue
                val loan = EmiReceiptMatcher.matchingLoan(receipt, loans, tx) ?: continue
                val number = loan.installmentNear(tx.timestampMillis) ?: continue
                val current = availablePayment(tx.id) ?: continue
                if (current.paymentTarget != null) continue
                val live = dao.getLoanPayments(loan.id)?.resolved() ?: continue
                if (!live.isInstallmentPaid(number)) linkLoanDebit(live, current, number, automatic = true)
            }
        }
    }

    // ponytail: name match only; a real CRED cashback also lands here, but those are tiny.
    private val loanCreditRegex = Regex("""(?i)^cred\b|disburs|loan""")
    // Narrower than billPaymentRegex: a statement also lists electricity and phone bills, which are spending.
    private val cardBillRegex = Regex("""(?i)cred club|\bcred\b|credit\s*card|(?:sbi|hdfc|icici|axis)\s*card|\bcc\s*(?:payment|bill)|\bcheq\b""")
    private val cardCreditRegex = Regex("""(?i)payment|auto\s*pay|\bbbps\b|\bneft\b|\bimps\b|\bupi\b|\bcred\b|thank you""")
    private val billPaymentRegex = Regex("""(?i)cred club|cred\b|bbps|bharat\s*connect|bharat\s*bill|billdesk|bill\s*pay|credit\s*card|sbi\s*card|hdfc\s*card|icici\s*card|axis\s*card|cc\s*(?:payment|bill)|cheq\b""")

    /**
     * Mirrors the EMI plans card statements list into loans (one per plan, id "ccemi-…"), so the
     * card and the EMI section both show paid / pending instalments. A rename by the user is kept.
     * Plans gone from a card's latest statement are marked fully paid. Duplicates of a statement plan
     * (same amount) are removed when the message scan made them, never when the user did.
     */
    suspend fun syncCardEmis(emis: List<com.example.domain.engine.CardEmi>): Int {
        if (emis.isEmpty()) return 0
        val cards = dao.getCreditCardsOnce().filter { !it.isDeleted }
        val loans = dao.getLoansOnce().filter { !it.isDeleted }
        val now = System.currentTimeMillis()
        val updates = mutableListOf<LoanEntity>()
        for (e in emis) {
            // Some statements print only the last 2 digits.
            val card = cards.firstOrNull { it.lastFourDigits.endsWith(e.last4) } ?: continue
            val id = "ccemi-${e.key}"
            val existing = loans.firstOrNull { it.id == id }
            val (y, m) = e.plan.bookedMonthKey.split("-").map { it.toInt() }
            val loan = LoanEntity(
                id = id,
                name = existing?.name ?: e.name,
                lender = "${card.bankName} ••${card.lastFourDigits}",
                loanType = LoanType.CREDIT_CARD_EMI.name,
                originalPrincipalPaise = e.principalPaise,
                // SBI's balance still includes the instalment just billed; take it out so every bank means
                // "principal left after this bill".
                verifiedOutstandingPaise = e.plan.outstandingPaise - (e.plan.billedPrincipalPaise ?: 0L),
                interestRateBps = impliedAnnualRateBps(e.principalPaise, e.plan.emiPaise, e.plan.tenure),
                emiAmountPaise = e.plan.emiPaise,
                startDateMillis = java.util.Calendar.getInstance().apply { clear(); set(y, m - 1, e.plan.bookedDay ?: 1) }.timeInMillis,
                tenureMonths = e.plan.tenure,
                paidInstallments = e.plan.tenure - e.plan.pending,
                // Instalments fall on the booking day when the statement prints it (ICICI), else on the bill.
                paymentDayOfMonth = e.plan.bookedDay ?: card.billingDayOfMonth,
                createdAt = existing?.createdAt ?: now,
                revision = (existing?.revision ?: 0) + 1
            )
            if (existing?.copy(updatedAt = loan.updatedAt, revision = loan.revision) != loan) updates += loan
        }
        val liveIds = emis.map { "ccemi-${it.key}" }.toSet()
        val cardsWithStatements = emis.map { it.last4 }.toSet()
        loans.filter { it.id.startsWith("ccemi-") && it.id !in liveIds && it.id.removePrefix("ccemi-").substringBefore('-') in cardsWithStatements && it.paidInstallments < it.tenureMonths }
            .forEach { updates += it.copy(paidInstallments = it.tenureMonths, verifiedOutstandingPaise = 0, updatedAt = now, revision = it.revision + 1) }
        val principals = emis.map { it.principalPaise }
        // Only a loan the message scan made itself, and only while nobody changed it or linked a payment. A typed loan with the same amount stays.
        val paid = dao.getTransactionsOnce().mapNotNull { it.paymentTarget }.toSet()
        loans.filter {
            it.id.startsWith(SMS_LOAN_PREFIX) && it.revision <= 2 && it.name == "${it.lender} EMI" && "loan:${it.id}" !in paid &&
                it.loanType == LoanType.CREDIT_CARD_EMI.name && principals.any { p -> kotlin.math.abs(p - it.originalPrincipalPaise) <= 10_000 }
        }.forEach { updates += it.copy(isDeleted = true, updatedAt = now, revision = it.revision + 1) }
        if (updates.isNotEmpty()) dao.upsertLoans(updates)
        return updates.size
    }

    private fun dayOfMonth(millis: Long): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = millis }.get(java.util.Calendar.DAY_OF_MONTH)

    /** Annual rate (bps) that makes the EMI formula reproduce the lender's EMI. Bisection, 0–60% p.a. */
    private fun impliedAnnualRateBps(principal: Long, emi: Long, months: Int): Int {
        if (emi * months <= principal) return 0
        var lo = 0
        var hi = 6000
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (LoanEmiCalculator.calculateMonthlyEmiPaise(principal, mid, months) < emi) lo = mid else hi = mid
        }
        return hi
    }

    // Export & Encrypted Backup / Restore
    /** [plainText] marks an export that leaves the app unencrypted: it carries no UAN digits. */
    suspend fun exportJsonBackupString(plainText: Boolean = false): String =
        backupPayload(plainText).let { if (plainText) Json(backupFormat) { prettyPrint = true }.encodeToString(it) else backupJson(it) }

    /** Every record of the database, read in one transaction. */
    suspend fun backupPayload(plainText: Boolean = false): OpenFinanceBackupPayload = runInTransaction {
            OpenFinanceBackupPayload(
                accounts = dao.getAllAccountsIncludingDeleted(),
                categories = dao.getAllCategoriesIncludingDeleted(),
                transactions = dao.getAllTransactionsIncludingDeleted(),
                creditCards = dao.getAllCreditCardsIncludingDeleted(),
                loans = dao.getAllLoansIncludingDeleted(),
                salaryRecords = dao.getAllSalaryRecordsIncludingDeleted(),
                budgets = dao.getAllBudgetsIncludingDeleted(),
                savingsGoals = dao.getAllSavingsGoalsIncludingDeleted(),
                goalContributions = dao.getGoalContributionsOnce(),
                recurringPayments = dao.getAllRecurringPaymentsIncludingDeleted(),
                transactionSplits = dao.getAllTransactionSplitsIncludingDeleted(),
                investments = dao.getAllInvestmentsIncludingDeleted(),
                personDebts = dao.getAllPersonDebtsIncludingDeleted(),
                incomeSources = dao.getAllIncomeSourcesIncludingDeleted(),
                incomeEntries = dao.getAllIncomeEntriesIncludingDeleted(),
                payslipRecords = dao.getAllPayslipRecordsIncludingDeleted(),
                epfContributions = dao.getAllEpfContributionsIncludingDeleted(),
                pfAccounts = dao.getAllPfAccountsIncludingDeleted().map { if (plainText) it.copy(uanLastFour = null) else it }
            )
    }

    // Defaults are written out: several are "now", so a missing value would read back as a different time.
    private val backupFormat = Json(json) { encodeDefaults = true; prettyPrint = false }

    fun backupJson(payload: OpenFinanceBackupPayload): String = backupFormat.encodeToString(payload)

    /** Reads a backup's JSON, refusing versions this app doesn't know. */
    fun parseBackup(plainJson: String): OpenFinanceBackupPayload = json.decodeFromString<OpenFinanceBackupPayload>(plainJson).also {
        val newest = com.example.core.security.OfbakArchiveManager.MAX_SUPPORTED_PAYLOAD_SCHEMA_VERSION
        if (it.formatVersion !in 1..newest) throw com.example.core.security.OfbakException.UnsupportedSchema(it.formatVersion, newest)
    }

    fun encryptBackup(payload: OpenFinanceBackupPayload, password: String): ByteArray = com.example.core.security.OfbakArchiveManager.createArchive(
        plainJson = backupJson(payload), password = password,
        payloadSchemaVersion = maxOf(payload.formatVersion, com.example.core.security.OfbakArchiveManager.CURRENT_PAYLOAD_SCHEMA_VERSION)
    )

    fun decryptBackup(archive: ByteArray, password: String): OpenFinanceBackupPayload =
        parseBackup(com.example.core.security.OfbakArchiveManager.openArchive(archive, password).second)

    suspend fun setPayslipFile(id: String, path: String) {
        dao.getAllPayslipRecordsIncludingDeleted().firstOrNull { it.id == id }?.let { dao.upsertPayslipRecord(it.copy(localFilePath = path)) }
    }

    /**
     * Permanently deletes the chosen kinds of records. What stays keeps its figures: account balances, card dues and
     * the PF balance are carried over when only the transactions behind them go.
     */
    suspend fun deleteRecords(chosen: Set<DeleteGroup>) {
        // Transactions without their accounts would belong nowhere.
        val groups = if (DeleteGroup.ACCOUNTS in chosen) chosen + DeleteGroup.TRANSACTIONS else chosen
        val now = System.currentTimeMillis()
        runInTransaction {
            if (DeleteGroup.TRANSACTIONS in groups) {
                val old = dao.getTransactionsOnce()
                val accounts = dao.getAccountsOnce()
                val cards = dao.getCreditCardsOnce()
                val epf = dao.getEpfContributionsOnce()
                fun pf(account: PfAccountEntity?, left: List<TransactionEntity>) = com.example.domain.engine.EpfEpsEngine.pfBalance(account, epf, left)?.totalPaise
                val pfAccount = dao.getAllPfAccountsIncludingDeleted().firstOrNull { !it.isDeleted }
                val withdrawals = old.filter { it.categoryId == "cat_pf" }
                dao.clearTransactions(); dao.clearTransactionSplits(); dao.clearDetections()
                if (DeleteGroup.ACCOUNTS in groups) { dao.clearAccounts(); dao.clearCreditCards() }
                else {
                    dao.upsertAccounts(accounts.map { it.copy(openingBalancePaise = AccountingEngine.computeAccountBalancePaise(it, old), reconciliationOffsetPaise = 0L, updatedAt = now, revision = it.revision + 1) })
                    dao.upsertCreditCards(cards.map { card ->
                        val gap = AccountingEngine.computeCreditCardSummary(card, old).currentOutstandingPaise - AccountingEngine.computeCreditCardSummary(card, emptyList()).currentOutstandingPaise
                        card.copy(manualOutstandingAdjustmentPaise = card.manualOutstandingAdjustmentPaise + gap, updatedAt = now, revision = card.revision + 1)
                    })
                }
                val pfGap = (pf(pfAccount, withdrawals) ?: 0L) - (pf(pfAccount, emptyList()) ?: 0L)
                if (pfAccount != null && pfGap != 0L && DeleteGroup.SALARY !in groups)
                    dao.upsertPfAccounts(listOf(pfAccount.copy(openingBalancePaise = (pfAccount.openingBalancePaise ?: 0L) + pfGap, updatedAt = now, revision = pfAccount.revision + 1)))
                dao.upsertIncomeEntries(dao.getIncomeEntriesOnce().filter { it.linkedTransactionId != null }.map { it.copy(linkedTransactionId = null, updatedAt = now, revision = it.revision + 1) })
                dao.upsertPersonDebts(dao.getAllPersonDebtsIncludingDeleted().filter { it.linkedTransactionId != null }.map { it.copy(linkedTransactionId = null, updatedAt = now, revision = it.revision + 1) })
            }
            if (DeleteGroup.PLANS in groups) {
                dao.clearLoans(); dao.clearBudgets(); dao.clearGoalContributions(); dao.clearGoals(); dao.clearRecurring()
                dao.upsertTransactions(dao.getAllTransactionsIncludingDeleted().filter { it.paymentTarget != null && !it.paymentTarget.startsWith("card:") }.map { it.copy(paymentTarget = null, paymentInstallment = null, updatedAt = now, revision = it.revision + 1) })
            }
            if (DeleteGroup.SALARY in groups) { dao.clearSalaries(); dao.clearIncomeSources(); dao.clearIncomeEntries(); dao.clearPayslipRecords(); dao.clearEpfContributions(); dao.clearPfAccounts() }
            if (DeleteGroup.WEALTH in groups) { dao.clearInvestments(); dao.clearPersonDebts() }
            if (DeleteGroup.DOCUMENTS in groups) {
                dao.upsertTransactions(dao.getAllTransactionsIncludingDeleted().filter { it.receiptUri != null }.map { it.copy(receiptUri = null, updatedAt = now, revision = it.revision + 1) })
                dao.upsertPayslipRecords(dao.getAllPayslipRecordsIncludingDeleted().filter { it.localFilePath != null }.map { it.copy(localFilePath = null, updatedAt = now, revision = it.revision + 1) })
            }
            // Holds copies of changed records as text.
            dao.clearSyncOutbox()
        }
        if (DeleteGroup.TRANSACTIONS in groups) {
            prefsRepo.setIgnoreMessagesUntil(now)
            dao.getAccountsOnce().forEach { prefsRepo.recordConfirmedBalanceTimestamp(it.id, now) }
        }
    }

    /** Compares a backup with this phone record by record. Changes nothing. */
    suspend fun compareWithPhone(payload: OpenFinanceBackupPayload): List<com.example.platform.backup.RecordDifference> {
        val phone = backupPayload()
        fun rupees(p: Long) = com.example.core.util.MoneyFormatter.formatPaise(p)
        fun day(m: Long) = com.example.core.util.DateUtils.formatShortDate(m)
        val out = mutableListOf<com.example.platform.backup.RecordDifference>()
        fun <T> compare(type: String, here: List<T>, there: List<T>, id: (T) -> String, at: (T) -> Long, rev: (T) -> Int, plain: (T) -> T, gone: (T) -> Boolean, title: (T) -> String, says: (T) -> String) {
            val local = here.associateBy(id)
            val incoming = there.associateBy(id)
            for (b in there) {
                val p = local[id(b)]
                val kind = when {
                    p == null -> com.example.platform.backup.DifferenceKind.ONLY_IN_BACKUP
                    plain(p) == plain(b) -> com.example.platform.backup.DifferenceKind.SAME
                    at(b) > at(p) || (at(b) == at(p) && rev(b) > rev(p)) -> com.example.platform.backup.DifferenceKind.BACKUP_NEWER
                    else -> com.example.platform.backup.DifferenceKind.PHONE_NEWER
                }
                fun show(x: T) = if (gone(x)) "Deleted" else says(x)
                out += com.example.platform.backup.RecordDifference(id(b), type, title(p ?: b), kind, p?.let(::show).orEmpty(), show(b))
            }
            for (p in here) if (id(p) !in incoming) out += com.example.platform.backup.RecordDifference(id(p), type, title(p), com.example.platform.backup.DifferenceKind.ONLY_ON_PHONE)
        }
        val left = payload.leftOut
        // Timestamps and revisions alone are not a difference worth asking about.
        compare("Account", phone.accounts, payload.accounts, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.name },
            { "${it.name}, balance ${rupees(AccountingEngine.computeAccountBalancePaise(it, if (phone.accounts.any { p -> p === it }) phone.transactions else payload.transactions))}" })
        compare("Category", phone.categories, payload.categories, { it.id }, { it.updatedAt }, { 0 }, { it.copy(updatedAt = 0) }, { it.isDeleted }, { it.name }, { it.name })
        compare("Transaction", phone.transactions, payload.transactions, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.merchant.ifBlank { it.type } }, { listOfNotNull("${rupees(it.amountPaise)} on ${day(it.timestampMillis)}", it.merchant.ifBlank { null }, phone.categories.firstOrNull { c -> c.id == it.categoryId }?.name, it.notes.ifBlank { null }?.take(40)).joinToString(", ") })
        compare("Split", phone.transactionSplits, payload.transactionSplits, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { "Split entry" }, { rupees(it.amountPaise) })
        compare("Card", phone.creditCards, payload.creditCards, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { "${it.bankName} ${it.nickname}" }, { "Limit ${rupees(it.creditLimitPaise)}, bill ${rupees(it.statementBalancePaise)}" })
        if (BackupGroup.PLANS !in left) {
            compare("Loan", phone.loans, payload.loans, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0, installmentPayments = null) }, { it.isDeleted }, { it.name }, { "${it.paidInstallments} of ${it.tenureMonths} paid, EMI ${rupees(it.emiAmountPaise)}" })
            compare("Budget", phone.budgets, payload.budgets, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { "${it.name} ${it.monthKey}" }, { "Limit ${rupees(it.limitPaise)}" })
            compare("Goal", phone.savingsGoals, payload.savingsGoals, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.name }, { "${rupees(it.savedAmountPaise)} of ${rupees(it.targetAmountPaise)}" })
            compare("Goal payment", phone.goalContributions, payload.goalContributions, { it.id }, { 0L }, { 0 }, { it }, { false }, { "Goal payment" }, { rupees(it.amountPaise) })
            compare("Bill", phone.recurringPayments, payload.recurringPayments, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.title }, { "${rupees(it.amountPaise)}, next ${day(it.nextDueDateMillis)}" })
        }
        if (BackupGroup.SALARY !in left) {
            compare("Salary", phone.salaryRecords, payload.salaryRecords, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.employerName }, { "Take-home ${rupees(it.actualInHandPaise)}" })
            compare("Income source", phone.incomeSources, payload.incomeSources, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.name }, { rupees(it.expectedAmountPaise) })
            compare("Expected income", phone.incomeEntries, payload.incomeEntries, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { "Income ${it.periodKey}" }, { "${rupees(it.receivedAmountPaise)} of ${rupees(it.expectedAmountPaise)}" })
            // The file path differs between phones and is set again on restore.
            compare("Payslip", phone.payslipRecords, payload.payslipRecords, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0, localFilePath = null) }, { it.isDeleted }, { "Payslip ${it.monthKey}" }, { "Net ${it.netPaise?.let(::rupees) ?: "not given"}" })
            compare("EPF month", phone.epfContributions, payload.epfContributions, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { "EPF ${it.monthKey}" }, { "Employee ${rupees(it.employeeEpfPaise)}, employer ${rupees(it.employerEpfPaise)}, EPS ${rupees(it.epsPaise)}" })
            compare("PF details", phone.pfAccounts, payload.pfAccounts, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { "PF details" }, { it.openingBalancePaise?.let { p -> "Opening ${rupees(p)}" } ?: "No opening balance" })
        }
        if (BackupGroup.WEALTH !in left) {
            compare("Investment", phone.investments, payload.investments, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.name }, { rupees(it.currentValuePaise) })
            compare("IOU", phone.personDebts, payload.personDebts, { it.id }, { it.updatedAt }, { it.revision }, { it.copy(updatedAt = 0, revision = 0) }, { it.isDeleted }, { it.personName }, { "${rupees(it.settledPaise)} of ${rupees(it.amountPaise)} settled" })
        }
        return out
    }

    suspend fun exportEncryptedBackup(passphrase: String): String {
        val plain = exportJsonBackupString()
        return BackupCryptoManager.encryptBackup(plain, passphrase)
    }

    /** Creates a versioned, header-authenticated `.ofbak` archive (PBKDF2-HMAC-SHA256 + AES-256-GCM + AAD). */
    suspend fun exportOfbakArchive(passphrase: String, confirmation: String = passphrase): ByteArray {
        com.example.core.security.OfbakArchiveManager.validatePasswordPair(passphrase, confirmation)
        val plain = exportJsonBackupString()
        return com.example.core.security.OfbakArchiveManager.createArchive(
            plainJson = plain,
            password = passphrase
        )
    }

    /** Decrypts and inspects an `.ofbak` archive WITHOUT mutating the database. */
    suspend fun previewOfbakRestore(
        archiveBytes: ByteArray,
        passphrase: String
    ): BackupRestorePreview {
        val (header, plainJson) = com.example.core.security.OfbakArchiveManager.openArchive(archiveBytes, passphrase)
        val payload = json.decodeFromString<OpenFinanceBackupPayload>(plainJson)
        val existingTxIds = dao.getAllTransactionsIncludingDeleted().map { it.id }.toSet()
        val existingAcctIds = dao.getAllAccountsIncludingDeleted().map { it.id }.toSet()
        val conflictingTxCount = payload.transactions.count { it.id in existingTxIds }
        val conflictingAccountCount = payload.accounts.count { it.id in existingAcctIds }
        return BackupRestorePreview(
            header = header,
            exportedAtMillis = payload.exportedAtMillis,
            accountCount = payload.accounts.size,
            transactionCount = payload.transactions.size,
            creditCardCount = payload.creditCards.size,
            loanCount = payload.loans.size,
            salaryRecordCount = payload.salaryRecords.size,
            budgetCount = payload.budgets.size,
            goalCount = payload.savingsGoals.size,
            recurringCount = payload.recurringPayments.size,
            investmentCount = payload.investments.size,
            incomeSourceCount = payload.incomeSources.size,
            incomeEntryCount = payload.incomeEntries.size,
            payslipCount = payload.payslipRecords.size,
            epfContributionCount = payload.epfContributions.size,
            hasPfAccount = payload.pfAccounts.any { !it.isDeleted },
            conflictingAccountCount = conflictingAccountCount,
            conflictingTransactionCount = conflictingTxCount
        )
    }

    /**
     * Atomically restores an `.ofbak` archive inside a single database transaction.
     * Any failure rolls back the entire restore, leaving existing local records intact.
     * External archive files are never modified or deleted.
     */
    suspend fun restoreFromOfbakArchive(
        archiveBytes: ByteArray,
        passphrase: String,
        replaceExisting: Boolean = false
    ): BackupRestoreSummary {
        val (_, plainJson) = com.example.core.security.OfbakArchiveManager.openArchive(archiveBytes, passphrase)
        return restoreFromJsonPayload(plainJson, replaceExisting = replaceExisting)
    }

    suspend fun restoreFromEncryptedBackup(
        envelopeText: String,
        passphrase: String,
        replaceExisting: Boolean = false
    ): BackupRestoreSummary {
        val plain = BackupCryptoManager.decryptBackup(envelopeText, passphrase)
        return restoreFromJsonPayload(plain, replaceExisting = replaceExisting)
    }

    suspend fun restoreFromJsonPayload(
        plainJson: String,
        replaceExisting: Boolean = false
    ): BackupRestoreSummary = restorePayload(parseBackup(plainJson), replaceExisting)

    /**
     * Restores in one database transaction. A merge takes the newer version of each record, except where the user
     * chose: [useBackupFor] and [keepPhoneFor] hold record ids. A replace is compared with the backup before it is
     * committed, and rolled back if any record or account balance differs.
     */
    suspend fun restorePayload(
        payload: OpenFinanceBackupPayload,
        replaceExisting: Boolean = false,
        useBackupFor: Set<String> = emptySet(),
        keepPhoneFor: Set<String> = emptySet()
    ): BackupRestoreSummary {
        require(!(replaceExisting && payload.recordsLeftOut)) { "This backup holds only part of your data, so it can be merged but not replace everything." }
        var addedOrUpdated = 0
        var skippedOlder = 0
        runInTransaction {
            if (replaceExisting) {
                dao.clearTransactions()
                dao.clearAccounts()
                dao.clearCreditCards()
                dao.clearLoans()
                dao.clearSalaries()
                dao.clearBudgets()
                dao.clearGoalContributions()
                dao.clearGoals()
                dao.clearRecurring()
                dao.clearDetections()
                dao.clearTransactionSplits()
                dao.clearInvestments()
                dao.clearPersonDebts()
                dao.clearIncomeSources()
                dao.clearIncomeEntries()
                dao.clearPayslipRecords()
                dao.clearEpfContributions()
                dao.clearPfAccounts()

                if (payload.categories.isNotEmpty()) dao.upsertCategories(payload.categories) else ensureDefaultCategories()
                if (payload.accounts.isNotEmpty()) dao.upsertAccounts(payload.accounts)
                if (payload.creditCards.isNotEmpty()) dao.upsertCreditCards(payload.creditCards)
                if (payload.transactions.isNotEmpty()) dao.upsertTransactions(payload.transactions)
                if (payload.loans.isNotEmpty()) dao.upsertLoans(payload.loans)
                if (payload.salaryRecords.isNotEmpty()) dao.upsertSalaryRecords(payload.salaryRecords)
                if (payload.budgets.isNotEmpty()) dao.upsertBudgets(payload.budgets)
                if (payload.savingsGoals.isNotEmpty()) dao.upsertSavingsGoals(payload.savingsGoals)
                if (payload.goalContributions.isNotEmpty()) dao.upsertGoalContributions(payload.goalContributions)
                if (payload.recurringPayments.isNotEmpty()) dao.upsertRecurringPayments(payload.recurringPayments)
                if (payload.transactionSplits.isNotEmpty()) dao.upsertTransactionSplits(payload.transactionSplits)
                if (payload.investments.isNotEmpty()) dao.upsertInvestments(payload.investments)
                if (payload.personDebts.isNotEmpty()) dao.upsertPersonDebts(payload.personDebts)
                if (payload.incomeSources.isNotEmpty()) dao.upsertIncomeSources(payload.incomeSources)
                if (payload.incomeEntries.isNotEmpty()) dao.upsertIncomeEntries(payload.incomeEntries)
                if (payload.payslipRecords.isNotEmpty()) dao.upsertPayslipRecords(payload.payslipRecords)
                if (payload.epfContributions.isNotEmpty()) dao.upsertEpfContributions(payload.epfContributions)
                if (payload.pfAccounts.isNotEmpty()) dao.upsertPfAccounts(payload.pfAccounts)
                addedOrUpdated = payload.categories.size + payload.accounts.size + payload.creditCards.size +
                    payload.transactions.size + payload.loans.size + payload.salaryRecords.size +
                    payload.budgets.size + payload.savingsGoals.size + payload.goalContributions.size +
                    payload.recurringPayments.size + payload.transactionSplits.size +
                    payload.investments.size + payload.personDebts.size +
                    payload.incomeSources.size + payload.incomeEntries.size +
                    payload.payslipRecords.size + payload.epfContributions.size + payload.pfAccounts.size
                verifyReplaced(payload)
                com.example.data.local.migratePaymentNotes(database.openHelper.writableDatabase)
                com.example.data.local.repairIncomeCategories(database.openHelper.writableDatabase)
                return@runInTransaction
            }

            fun <T> mergeByVersion(
                existing: List<T>,
                incoming: List<T>,
                idOf: (T) -> String,
                updatedAtOf: (T) -> Long,
                revisionOf: (T) -> Int
            ): List<T> {
                val map = existing.associateBy(idOf)
                val winners = mutableListOf<T>()
                for (item in incoming) {
                    val local = map[idOf(item)]
                    val take = backupWins(local, item, idOf(item), updatedAtOf, revisionOf, useBackupFor, keepPhoneFor)
                    if (take) {
                        winners += item
                        addedOrUpdated++
                    } else {
                        skippedOlder++
                    }
                }
                return winners
            }

            val cats = mergeByVersion(dao.getAllCategoriesIncludingDeleted(), payload.categories, { it.id }, { it.updatedAt }, { 0 })
            if (cats.isNotEmpty()) dao.upsertCategories(cats)
            ensureDefaultCategories()

            val accts = mergeByVersion(dao.getAllAccountsIncludingDeleted(), payload.accounts, { it.id }, { it.updatedAt }, { it.revision })
            if (accts.isNotEmpty()) dao.upsertAccounts(accts)

            val cards = mergeByVersion(dao.getAllCreditCardsIncludingDeleted(), payload.creditCards, { it.id }, { it.updatedAt }, { it.revision })
            if (cards.isNotEmpty()) dao.upsertCreditCards(cards)

            val txs = mergeByVersion(dao.getAllTransactionsIncludingDeleted(), payload.transactions, { it.id }, { it.updatedAt }, { it.revision })
            if (txs.isNotEmpty()) dao.upsertTransactions(txs)

            val loans = mergeByVersion(dao.getAllLoansIncludingDeleted(), payload.loans, { it.id }, { it.updatedAt }, { it.revision })
            if (loans.isNotEmpty()) dao.upsertLoans(loans)

            val salaries = mergeByVersion(dao.getAllSalaryRecordsIncludingDeleted(), payload.salaryRecords, { it.id }, { it.updatedAt }, { it.revision })
            if (salaries.isNotEmpty()) dao.upsertSalaryRecords(salaries)

            val budgets = mergeByVersion(dao.getAllBudgetsIncludingDeleted(), payload.budgets, { it.id }, { it.updatedAt }, { it.revision })
            if (budgets.isNotEmpty()) dao.upsertBudgets(budgets)

            val goals = mergeByVersion(dao.getAllSavingsGoalsIncludingDeleted(), payload.savingsGoals, { it.id }, { it.updatedAt }, { it.revision })
            if (goals.isNotEmpty()) dao.upsertSavingsGoals(goals)

            val existingContribIds = dao.getGoalContributionsOnce().map { it.id }.toSet()
            val newContribs = payload.goalContributions.filter { it.id !in existingContribIds }
            addedOrUpdated += newContribs.size
            skippedOlder += (payload.goalContributions.size - newContribs.size)
            if (newContribs.isNotEmpty()) dao.upsertGoalContributions(newContribs)

            val recurring = mergeByVersion(dao.getAllRecurringPaymentsIncludingDeleted(), payload.recurringPayments, { it.id }, { it.updatedAt }, { it.revision })
            if (recurring.isNotEmpty()) dao.upsertRecurringPayments(recurring)

            val splits = mergeByVersion(dao.getAllTransactionSplitsIncludingDeleted(), payload.transactionSplits, { it.id }, { it.updatedAt }, { it.revision })
            if (splits.isNotEmpty()) dao.upsertTransactionSplits(splits)

            val investments = mergeByVersion(dao.getAllInvestmentsIncludingDeleted(), payload.investments, { it.id }, { it.updatedAt }, { it.revision })
            if (investments.isNotEmpty()) dao.upsertInvestments(investments)

            val personDebts = mergeByVersion(dao.getAllPersonDebtsIncludingDeleted(), payload.personDebts, { it.id }, { it.updatedAt }, { it.revision })
            if (personDebts.isNotEmpty()) dao.upsertPersonDebts(personDebts)

            val incSources = mergeByVersion(dao.getAllIncomeSourcesIncludingDeleted(), payload.incomeSources, { it.id }, { it.updatedAt }, { it.revision })
            if (incSources.isNotEmpty()) dao.upsertIncomeSources(incSources)

            val incEntries = mergeByVersion(dao.getAllIncomeEntriesIncludingDeleted(), payload.incomeEntries, { it.id }, { it.updatedAt }, { it.revision })
            if (incEntries.isNotEmpty()) dao.upsertIncomeEntries(incEntries)

            val payslips = mergeByVersion(dao.getAllPayslipRecordsIncludingDeleted(), payload.payslipRecords, { it.id }, { it.updatedAt }, { it.revision })
            if (payslips.isNotEmpty()) dao.upsertPayslipRecords(payslips)

            val epfContribs = mergeByVersion(dao.getAllEpfContributionsIncludingDeleted(), payload.epfContributions, { it.id }, { it.updatedAt }, { it.revision })
            if (epfContribs.isNotEmpty()) dao.upsertEpfContributions(epfContribs)

            val localPf = dao.getAllPfAccountsIncludingDeleted()
            val pfAccounts = mergeByVersion(localPf, payload.pfAccounts, { it.id }, { it.updatedAt }, { it.revision })
                // A plain-text export has no digits, so their absence must not wipe the ones stored here.
                .map { incoming -> incoming.copy(uanLastFour = incoming.uanLastFour ?: localPf.firstOrNull { it.id == incoming.id }?.uanLastFour) }
            if (pfAccounts.isNotEmpty()) dao.upsertPfAccounts(pfAccounts)
            com.example.data.local.migratePaymentNotes(database.openHelper.writableDatabase)
            com.example.data.local.repairIncomeCategories(database.openHelper.writableDatabase)
        }
        return BackupRestoreSummary(addedOrUpdated = addedOrUpdated, skippedOlder = skippedOlder, replaced = replaceExisting)
    }

    /**
     * Account balances that a restore would change, as (name, before, after). An account and its entries can come from
     * different sides in a merge, so the result isn't always one of the two balances the user knows.
     */
    suspend fun balancesAfterRestore(payload: OpenFinanceBackupPayload, replaceExisting: Boolean, useBackupFor: Set<String> = emptySet(), keepPhoneFor: Set<String> = emptySet()): List<Triple<String, Long, Long>> {
        val phone = backupPayload()
        fun <T> merged(local: List<T>, incoming: List<T>, id: (T) -> String, at: (T) -> Long, rev: (T) -> Int): List<T> {
            if (replaceExisting) return incoming
            val here = local.associateBy(id).toMutableMap()
            for (b in incoming) if (backupWins(here[id(b)], b, id(b), at, rev, useBackupFor, keepPhoneFor)) here[id(b)] = b
            return here.values.toList()
        }
        val accounts = merged(phone.accounts, payload.accounts, { it.id }, { it.updatedAt }, { it.revision })
        val entries = merged(phone.transactions, payload.transactions, { it.id }, { it.updatedAt }, { it.revision })
        val before = phone.accounts.filter { !it.isDeleted }.associate { it.id to AccountingEngine.computeAccountBalancePaise(it, phone.transactions) }
        return accounts.filter { !it.isDeleted && it.id in before }.mapNotNull { a ->
            val after = AccountingEngine.computeAccountBalancePaise(a, entries)
            Triple(a.name, before.getValue(a.id), after).takeIf { it.second != after }
        }
    }

    /** The one rule for merges: the newer record wins unless the user chose. */
    private fun <T> backupWins(local: T?, incoming: T, id: String, at: (T) -> Long, rev: (T) -> Int, useBackupFor: Set<String>, keepPhoneFor: Set<String>): Boolean =
        local == null || id in useBackupFor || id !in keepPhoneFor && (at(incoming) > at(local) || (at(incoming) == at(local) && rev(incoming) > rev(local)))

    /** Reads everything back and compares it with the backup, record by record and balance by balance. */
    private suspend fun verifyReplaced(payload: OpenFinanceBackupPayload) {
        val now = backupPayload()
        fun <T> same(what: String, a: List<T>, b: List<T>) = check(a.size == b.size && a.toSet() == b.toSet()) { "The restored $what don't match the backup, so nothing was changed." }
        same("accounts", now.accounts, payload.accounts); same("transactions", now.transactions, payload.transactions)
        if (payload.categories.isNotEmpty()) check(now.categories.toSet().containsAll(payload.categories)) { "The restored categories don't match the backup, so nothing was changed." }
        same("splits", now.transactionSplits, payload.transactionSplits); same("cards", now.creditCards, payload.creditCards)
        same("loans", now.loans.map { it.copy(installmentPayments = null) }, payload.loans.map { it.copy(installmentPayments = null) })
        same("budgets", now.budgets, payload.budgets); same("goals", now.savingsGoals, payload.savingsGoals); same("goal payments", now.goalContributions, payload.goalContributions)
        same("bills", now.recurringPayments, payload.recurringPayments); same("salary records", now.salaryRecords, payload.salaryRecords)
        same("income sources", now.incomeSources, payload.incomeSources); same("income entries", now.incomeEntries, payload.incomeEntries)
        same("payslips", now.payslipRecords, payload.payslipRecords); same("EPF months", now.epfContributions, payload.epfContributions); same("PF details", now.pfAccounts, payload.pfAccounts)
        same("investments", now.investments, payload.investments); same("IOUs", now.personDebts, payload.personDebts)
        fun balances(p: OpenFinanceBackupPayload) = p.accounts.associate { it.id to AccountingEngine.computeAccountBalancePaise(it, p.transactions) }
        check(balances(now) == balances(payload)) { "An account balance doesn't match the backup, so nothing was changed." }
    }

    suspend fun exportCsvString(): String {
        val all = backupPayload()
        return com.example.domain.engine.RecordExport.rows(com.example.domain.engine.ExportKind.TRANSACTIONS, all).let { (header, rows) -> com.example.domain.engine.Csv.table(header, rows) }
    }

    suspend fun processOutboxDryRun() {
        val items = dao.observeSyncOutbox().first()
        items.filter { it.syncState == SyncState.PENDING.name }.forEach {
            dao.updateSyncOutboxState(it.id, SyncState.SYNCED.name)
        }
    }

    private suspend fun recordOutbox(
        entityType: String,
        entityId: String,
        operation: String,
        payloadJson: String,
        revision: Int
    ) {
        val prefs = prefsRepo.preferences.first()
        if (!prefs.syncOutboxEnabled) return
        dao.upsertSyncOutbox(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = entityType,
                entityId = entityId,
                operation = operation,
                payloadJson = payloadJson,
                revision = revision
            )
        )
    }
}

data class BackupRestoreSummary(
    val addedOrUpdated: Int,
    val skippedOlder: Int,
    val replaced: Boolean
)

data class BackupRestorePreview(
    val header: com.example.core.security.OfbakHeader,
    val exportedAtMillis: Long,
    val accountCount: Int,
    val transactionCount: Int,
    val creditCardCount: Int,
    val loanCount: Int,
    val salaryRecordCount: Int,
    val budgetCount: Int,
    val goalCount: Int,
    val recurringCount: Int,
    val investmentCount: Int,
    val incomeSourceCount: Int = 0,
    val incomeEntryCount: Int = 0,
    val payslipCount: Int = 0,
    val epfContributionCount: Int = 0,
    val hasPfAccount: Boolean = false,
    val conflictingAccountCount: Int,
    val conflictingTransactionCount: Int
) {
    val totalRecords: Int
        get() = accountCount + transactionCount + creditCardCount + loanCount +
            salaryRecordCount + budgetCount + goalCount + recurringCount + investmentCount +
            incomeSourceCount + incomeEntryCount + payslipCount + epfContributionCount + (if (hasPfAccount) 1 else 0)
}

data class SmsSyncResult(
    val accountsUpdated: Int,
    val cardsUpdated: Int,
    val emisUpdated: Int,
    val transactionsDetected: Int,
    val insights: SmsInsights
)
