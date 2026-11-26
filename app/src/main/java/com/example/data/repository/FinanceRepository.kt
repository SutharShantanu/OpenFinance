package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.security.BackupCryptoManager
import com.example.data.local.OpenFinanceDao
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.GoalContributionEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.OpenFinanceBackupPayload
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.SyncOutboxEntity
import com.example.data.local.entity.SyncState
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.engine.CsvStatementEngine
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.TransactionParserEngine
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsInsights
import com.example.domain.engine.SmsMessage
import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.LoanType
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

class FinanceRepository(
    private val dao: OpenFinanceDao,
    private val prefsRepo: UserPreferencesRepository,
    private val database: OpenFinanceDatabase? = null
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private suspend fun <T> runInTransaction(block: suspend () -> T): T {
        return database?.withTransaction { block() } ?: block()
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

    suspend fun ensureDefaultCategories() {
        val existingIds = dao.getCategoriesOnce().map { it.id }.toSet()
        val missing = DemoDataSeeder.defaultCategories().filter { it.id !in existingIds }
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
        prefsRepo.setDemoDataLoaded(false)
    }

    // Account CRUD
    suspend fun saveAccount(account: AccountEntity) {
        val updated = account.copy(updatedAt = System.currentTimeMillis(), revision = account.revision + 1)
        dao.upsertAccount(updated)
        recordOutbox("Account", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun deleteAccountSoft(account: AccountEntity) {
        val deleted = account.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = account.revision + 1)
        dao.upsertAccount(deleted)
        recordOutbox("Account", deleted.id, "DELETE", "{}", deleted.revision)
    }

    // Category CRUD
    suspend fun saveCategory(category: CategoryEntity) {
        dao.upsertCategory(category.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteCategorySoft(category: CategoryEntity) {
        dao.upsertCategory(category.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
    }

    // Transaction CRUD
    suspend fun saveTransaction(tx: TransactionEntity) {
        runInTransaction {
            val now = System.currentTimeMillis()
            val updated = tx.copy(updatedAt = now, revision = tx.revision + 1)
            dao.upsertTransaction(updated)
            recordOutbox("Transaction", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)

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

    suspend fun deleteTransactionSoft(tx: TransactionEntity) {
        val deleted = tx.copy(isDeleted = true, updatedAt = System.currentTimeMillis(), revision = tx.revision + 1)
        dao.upsertTransaction(deleted)
        recordOutbox("Transaction", deleted.id, "DELETE", "{}", deleted.revision)
    }

    suspend fun recordCreditCardPayment(
        cardId: String,
        fromAccountId: String,
        amountPaise: Long,
        notes: String = "Credit card bill payment"
    ) {
        val tx = TransactionEntity(
            amountPaise = amountPaise,
            type = TransactionType.TRANSFER.name,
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
        val updated = card.copy(updatedAt = System.currentTimeMillis(), revision = card.revision + 1)
        dao.upsertCreditCard(updated)
        recordOutbox("CreditCard", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun deleteCreditCardSoft(card: CreditCardEntity) {
        dao.upsertCreditCard(card.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
    }

    // Loan CRUD
    suspend fun saveLoan(loan: LoanEntity) {
        val updated = loan.copy(updatedAt = System.currentTimeMillis(), revision = loan.revision + 1)
        dao.upsertLoan(updated)
        recordOutbox("Loan", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
    }

    suspend fun markNextEmiPaid(loan: LoanEntity) {
        if (loan.paidInstallments >= loan.tenureMonths) return
        runInTransaction {
            val principalComp = LoanEmiCalculator.nextInstallmentPrincipalPaise(loan)
            val newVerified = loan.verifiedOutstandingPaise?.let { max(0L, it - principalComp) }
            val now = System.currentTimeMillis()
            val updated = loan.copy(
                paidInstallments = loan.paidInstallments + 1,
                verifiedOutstandingPaise = newVerified,
                updatedAt = now,
                revision = loan.revision + 1
            )
            dao.upsertLoan(updated)
            recordOutbox("Loan", updated.id, "UPSERT", json.encodeToString(updated), updated.revision)
            val categories = dao.getCategoriesOnce()
            val emiCatId = categories.firstOrNull { it.id == "cat_emi" || it.name.contains("EMI", ignoreCase = true) }?.id
            saveTransaction(
                TransactionEntity(
                    amountPaise = loan.emiAmountPaise,
                    type = TransactionType.EXPENSE.name,
                    accountId = loan.linkedAccountId,
                    categoryId = emiCatId,
                    merchant = loan.lender,
                    description = "${loan.name} EMI #${updated.paidInstallments}",
                    paymentMethod = PaymentMethod.AUTO_DEBIT.name,
                    source = TransactionSource.MANUAL.name,
                    status = TransactionStatus.CONFIRMED.name
                )
            )
        }
    }

    suspend fun deleteLoanSoft(loan: LoanEntity) {
        dao.upsertLoan(loan.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
    }

    // Salary CRUD
    suspend fun saveSalaryRecord(record: SalaryRecordEntity) {
        dao.upsertSalaryRecord(record.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSalaryRecordSoft(record: SalaryRecordEntity) {
        dao.upsertSalaryRecord(record.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
    }

    // Budget CRUD
    suspend fun saveBudget(budget: BudgetEntity) {
        dao.upsertBudget(budget.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteBudgetSoft(budget: BudgetEntity) {
        dao.upsertBudget(budget.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
    }

    // Savings Goals
    suspend fun saveSavingsGoal(goal: SavingsGoalEntity) {
        dao.upsertSavingsGoal(goal.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun addGoalContribution(
        goal: SavingsGoalEntity,
        amountPaise: Long,
        accountId: String?,
        notes: String
    ) {
        val contribution = GoalContributionEntity(
            goalId = goal.id,
            amountPaise = amountPaise,
            accountId = accountId,
            notes = notes
        )
        dao.upsertGoalContribution(contribution)
        val newSaved = goal.savedAmountPaise + amountPaise
        val completed = newSaved >= goal.targetAmountPaise
        dao.upsertSavingsGoal(
            goal.copy(
                savedAmountPaise = newSaved,
                isCompleted = completed,
                completedAtMillis = if (completed && goal.completedAtMillis == null) System.currentTimeMillis() else goal.completedAtMillis,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteGoalSoft(goal: SavingsGoalEntity) {
        dao.upsertSavingsGoal(goal.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
    }

    // Recurring Payments
    suspend fun saveRecurringPayment(payment: RecurringPaymentEntity) {
        dao.upsertRecurringPayment(payment.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteRecurringSoft(payment: RecurringPaymentEntity) {
        dao.upsertRecurringPayment(payment.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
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
        val record = TransactionParserEngine.buildDetectionRecord(
            rawSource = rawSource,
            sourceLabel = sourceLabel,
            rawText = rawText,
            timestampMillis = timestampMillis,
            categories = categories,
            existingTransactions = existingTx,
            existingDetections = existingDet
        ) ?: return null

        val prefs = prefsRepo.preferences.first()
        val shouldAutoPost = prefs.autoPostHighConfidence &&
            record.confidencePercent >= 90 &&
            record.matchedDuplicateTxId == null

        if (shouldAutoPost) {
            val (defaultAccountId, defaultCardId) = matchAccountOrCardByHint(record.accountHint)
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

    suspend fun importCsvText(csvContent: String): Int {
        ensureDefaultCategories()
        val categories = dao.getCategoriesOnce()
        val existingTx = dao.getTransactionsOnce()
        val parsed = CsvStatementEngine.parseCsvToDetections(csvContent, categories, existingTx)
        if (parsed.isNotEmpty()) {
            dao.upsertDetections(parsed)
        }
        return parsed.size
    }

    suspend fun approveDetection(
        detection: DetectionRecordEntity,
        accountId: String?,
        creditCardId: String?,
        categoryId: String?,
        merchantOverride: String
    ) {
        val txType = if (detection.direction == DetectionDirection.CREDIT.name) {
            TransactionType.INCOME.name
        } else {
            TransactionType.EXPENSE.name
        }
        runInTransaction {
            saveTransaction(
                TransactionEntity(
                    amountPaise = detection.amountPaise,
                    type = txType,
                    timestampMillis = detection.timestampMillis,
                    accountId = if (creditCardId != null) null else accountId,
                    creditCardId = creditCardId,
                    categoryId = categoryId ?: detection.suggestedCategoryId,
                    merchant = merchantOverride.ifBlank { detection.merchant },
                    description = "Confirmed from ${detection.sourceLabel}",
                    paymentMethod = if (creditCardId != null) PaymentMethod.CARD.name else PaymentMethod.UPI.name,
                    source = detection.rawSource,
                    status = TransactionStatus.CONFIRMED.name,
                    isReviewed = true,
                    notes = detection.notes
                )
            )
            dao.upsertDetection(detection.copy(status = DetectionStatus.APPROVED.name))
        }
    }

    suspend fun dismissDetection(detection: DetectionRecordEntity) {
        dao.upsertDetection(detection.copy(status = DetectionStatus.DISMISSED.name))
    }

    private suspend fun matchAccountOrCardByHint(hint: String): Pair<String?, String?> {
        val accounts = dao.getAccountsOnce().filter { !it.isArchived && !it.isDeleted }
        val cards = dao.getCreditCardsOnce().filter { !it.isDeleted }
        val digits = hint.filter { it.isDigit() }
        if (digits.length >= 3) {
            val tail = digits.takeLast(3)
            cards.firstOrNull { it.lastFourDigits.endsWith(tail) }?.let { return null to it.id }
            accounts.firstOrNull { it.lastFourDigits.endsWith(tail) }?.let { return it.id to null }
        }
        return accounts.firstOrNull()?.id to null
    }

    /**
     * Reads what bank SMS say about the user's money and mirrors it into the ledger:
     * accounts (with latest SMS balance), credit cards (bill, min due, due date, limit),
     * EMIs (loans when tenure is known, otherwise monthly recurring dues), and recent
     * transactions as review-able detections. Safe to run repeatedly.
     */
    suspend fun syncFromSms(messages: List<SmsMessage>, nowMillis: Long = System.currentTimeMillis()): SmsSyncResult {
        ensureDefaultCategories()
        val insights = SmsInsightEngine.analyze(messages)
        val dayMs = 24L * 60L * 60L * 1000L
        var accountsTouched = 0
        var cardsTouched = 0
        var emisTouched = 0
        var detectionsAdded = 0

        // Entities are mirrored twice: first so new accounts/cards exist for transaction matching,
        // then again so balances reconcile to SMS after the transactions are posted.
        suspend fun mirrorEntities() = runInTransaction {
            val transactions = dao.getTransactionsOnce()

            // Accounts: only ones active in the last ~13 months.
            val existingAccounts = dao.getAccountsOnce().filter { !it.isDeleted }.toMutableList()
            for (acc in insights.accounts.filter { nowMillis - it.lastSeenMillis <= 400 * dayMs }) {
                val tail = acc.digits.takeLast(3)
                val existing = existingAccounts.firstOrNull { it.lastFourDigits.isNotBlank() && it.lastFourDigits.endsWith(tail) }
                var entity = existing ?: AccountEntity(
                    name = "${acc.bankName} ••${acc.digits}",
                    type = AccountType.SAVINGS.name,
                    institution = acc.bankName,
                    lastFourDigits = acc.digits,
                    balanceProvenance = BalanceProvenance.DISCOVERED.name
                )
                if (entity.lastFourDigits.length < acc.digits.length) entity = entity.copy(lastFourDigits = acc.digits)
                val smsBalance = acc.balancePaise
                if (smsBalance != null && entity.balanceProvenance != BalanceProvenance.MANUAL.name) {
                    val computedWithoutOffset = AccountingEngine.computeAccountBalancePaise(
                        entity.copy(reconciliationOffsetPaise = 0L), transactions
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
            val existingCards = dao.getCreditCardsOnce().filter { !it.isDeleted }
            for (card in insights.cards.filter { nowMillis - it.lastSeenMillis <= 400 * dayMs }) {
                val existing = existingCards.firstOrNull { it.lastFourDigits == card.last4 }
                val outstanding = card.outstandingPaise
                val limit = card.creditLimitPaise
                    ?: card.availableLimitPaise?.let { it + outstanding } // ponytail: limit ≈ available + owed; exact limit needs a limit SMS
                    ?: existing?.creditLimitPaise
                    ?: 0L
                val statementRemaining = card.statementTotalDuePaise
                    ?.let { (it - card.paymentsSinceStatementPaise).coerceAtLeast(0L) } ?: 0L
                val dueDay = card.dueDateMillis?.let { dayOfMonth(it) } ?: existing?.dueDayOfMonth ?: 5
                val billingDay = card.statementDateMillis?.let { dayOfMonth(it) } ?: existing?.billingDayOfMonth ?: 15
                val base = (existing ?: CreditCardEntity(
                    bankName = card.bankName,
                    nickname = "••${card.last4}",
                    lastFourDigits = card.last4,
                    creditLimitPaise = 0L
                )).copy(
                    creditLimitPaise = maxOf(limit, existing?.creditLimitPaise ?: 0L),
                    statementBalancePaise = statementRemaining,
                    minimumDuePaise = card.statementMinDuePaise?.takeIf { statementRemaining > 0L } ?: 0L,
                    dueDayOfMonth = dueDay,
                    billingDayOfMonth = billingDay,
                    manualOutstandingAdjustmentPaise = 0L,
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
                    val existing = existingLoans.firstOrNull { it.name == title && it.emiAmountPaise == emi.emiPaise }
                    val elapsed = monthsBetween(emi.startMillis, nowMillis).coerceIn(0, emi.tenureMonths)
                    val loan = (existing ?: LoanEntity(
                        name = title,
                        lender = emi.lender,
                        loanType = if (emi.linkedCardLast4 != null) LoanType.CREDIT_CARD_EMI.name else LoanType.PERSONAL.name,
                        originalPrincipalPaise = emi.principalPaise,
                        interestRateBps = impliedAnnualRateBps(emi.principalPaise, emi.emiPaise, emi.tenureMonths),
                        emiAmountPaise = emi.emiPaise,
                        startDateMillis = emi.startMillis,
                        tenureMonths = emi.tenureMonths,
                        paymentDayOfMonth = emi.dueDayOfMonth
                    )).let { if (it.paidInstallments < elapsed) it.copy(paidInstallments = elapsed) else it }
                    if (loan != existing) {
                        saveLoan(loan)
                        emisTouched++
                    }
                } else {
                    val existing = existingRecurring.firstOrNull { it.title == title && kotlin.math.abs(it.amountPaise - emi.emiPaise) <= 100L }
                    val payment = (existing ?: RecurringPaymentEntity(
                        title = title,
                        amountPaise = emi.emiPaise,
                        nextDueDateMillis = 0L,
                        categoryId = emiCategoryId,
                        reminderDaysBefore = 3
                    )).copy(
                        amountPaise = emi.emiPaise,
                        nextDueDateMillis = DateUtils.nextOccurrenceForDayOfMonth(emi.dueDayOfMonth, nowMillis)
                    )
                    if (payment != existing) {
                        saveRecurringPayment(payment)
                        emisTouched++
                    }
                }
            }
        }

        mirrorEntities()

        // Recent money movements: bank SMS are authoritative, so confident ones post straight to the ledger
        // (balances are re-reconciled below, so nothing is double counted); the rest wait for review.
        val categories = dao.getCategoriesOnce()
        val existingTx = dao.getTransactionsOnce()
        val newDetections = mutableListOf<DetectionRecordEntity>()
        val knownDetections = dao.getDetectionsOnce().toMutableList()
        for (msg in insights.transactionMessages.filter { nowMillis - it.timestampMillis <= 60 * dayMs }) {
            val label = SmsInsightEngine.bankForSender(msg.sender) ?: msg.sender
            val record = TransactionParserEngine.buildDetectionRecord(
                rawSource = TransactionSource.SMS_INBOX,
                sourceLabel = label,
                rawText = msg.body,
                timestampMillis = msg.timestampMillis,
                categories = categories,
                existingTransactions = existingTx,
                existingDetections = knownDetections
            ) ?: continue
            if (record.matchedDuplicateTxId != null) continue
            newDetections += record
            knownDetections += record
        }
        if (newDetections.isNotEmpty()) dao.upsertDetections(newDetections)
        detectionsAdded = newDetections.size

        val toPost = dao.getDetectionsOnce().filter {
            it.rawSource == TransactionSource.SMS_INBOX.name &&
                it.status == DetectionStatus.PENDING.name &&
                it.confidencePercent >= 70
        }
        runInTransaction {
            for (det in toPost) {
                val (accountId, cardId) = matchAccountOrCardByHint(det.accountHint)
                val isDebit = det.direction == DetectionDirection.DEBIT.name
                val billPayment = isDebit && cardId == null &&
                    Regex("""(?i)cred club|cred\b|bbps|bharat connect|billdesk|credit card|cc payment""").containsMatchIn("${det.merchant} ${det.notes}")
                saveTransaction(
                    TransactionEntity(
                        amountPaise = det.amountPaise,
                        type = when {
                            billPayment -> TransactionType.TRANSFER.name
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
                        notes = det.notes
                    )
                )
                dao.upsertDetection(det.copy(status = DetectionStatus.APPROVED.name))
            }
        }
        if (toPost.isNotEmpty()) mirrorEntities()

        return SmsSyncResult(accountsTouched, cardsTouched, emisTouched, detectionsAdded, insights)
    }

    private fun dayOfMonth(millis: Long): Int =
        java.util.Calendar.getInstance().apply { timeInMillis = millis }.get(java.util.Calendar.DAY_OF_MONTH)

    private fun monthsBetween(start: Long, end: Long): Int {
        val a = java.util.Calendar.getInstance().apply { timeInMillis = start }
        val b = java.util.Calendar.getInstance().apply { timeInMillis = end }
        return (b.get(java.util.Calendar.YEAR) - a.get(java.util.Calendar.YEAR)) * 12 +
            (b.get(java.util.Calendar.MONTH) - a.get(java.util.Calendar.MONTH))
    }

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
    suspend fun exportJsonBackupString(): String {
        val payload = OpenFinanceBackupPayload(
            accounts = dao.getAccountsOnce(),
            categories = dao.getCategoriesOnce(),
            transactions = dao.getTransactionsOnce(),
            creditCards = dao.getCreditCardsOnce(),
            loans = dao.getLoansOnce(),
            salaryRecords = dao.getSalaryRecordsOnce(),
            budgets = dao.getBudgetsOnce(),
            savingsGoals = dao.getSavingsGoalsOnce(),
            goalContributions = dao.getGoalContributionsOnce(),
            recurringPayments = dao.getRecurringPaymentsOnce()
        )
        return json.encodeToString(payload)
    }

    suspend fun exportEncryptedBackup(passphrase: String): String {
        val plain = exportJsonBackupString()
        return BackupCryptoManager.encryptBackup(plain, passphrase)
    }

    suspend fun restoreFromEncryptedBackup(envelopeText: String, passphrase: String) {
        val plain = BackupCryptoManager.decryptBackup(envelopeText, passphrase)
        restoreFromJsonPayload(plain)
    }

    suspend fun restoreFromJsonPayload(plainJson: String) {
        val payload = json.decodeFromString<OpenFinanceBackupPayload>(plainJson)
        runInTransaction {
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
        }
    }

    suspend fun exportCsvString(): String {
        return CsvStatementEngine.exportTransactionsCsv(
            transactions = dao.getTransactionsOnce(),
            accounts = dao.getAccountsOnce(),
            categories = dao.getCategoriesOnce()
        )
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

data class SmsSyncResult(
    val accountsUpdated: Int,
    val cardsUpdated: Int,
    val emisUpdated: Int,
    val transactionsDetected: Int,
    val insights: SmsInsights
)
