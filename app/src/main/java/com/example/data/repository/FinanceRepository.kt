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

/**
 * Stable key for a merchant name ("PAANS KING Dlf" -> "paans king dlf"). Null for generic bank labels,
 * which cover many unrelated payments and must never become a rule.
 */
fun merchantKey(merchant: String): String? {
    val k = merchant.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    if (k.length < 3 || Regex("""\bbank\b|^upi\b|^transaction$""").containsMatchIn(k)) return null
    return k
}

/** Notes marker on a transaction already used to pay an EMI / bill / card. */
const val LINKED_PAYMENT_PREFIX = "Paid: "

class FinanceRepository(
    private val dao: OpenFinanceDao,
    private val prefsRepo: UserPreferencesRepository,
    private val database: OpenFinanceDatabase? = null
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val ai = com.example.data.ai.ByokAiService()
    // ponytail: payees already answered this process run, so each sync doesn't re-ask; resets on app restart.
    private val aiAsked = java.util.Collections.synchronizedSet(mutableSetOf<String>())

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

    /**
     * Marks the next EMI paid against a transaction the user picked (usually the bank SMS debit), so the
     * payment is never invented or double counted.
     */
    suspend fun markNextEmiPaid(loan: LoanEntity, paidWith: TransactionEntity) {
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
            val emiCatId = dao.getCategoriesOnce().firstOrNull { it.id == "cat_emi" || it.name.contains("EMI", ignoreCase = true) }?.id
            saveTransaction(
                paidWith.copy(
                    type = TransactionType.EXPENSE.name,
                    categoryId = emiCatId ?: paidWith.categoryId,
                    notes = linkNote(paidWith.notes, "${loan.name} EMI #${updated.paidInstallments}"),
                    isReviewed = true
                )
            )
        }
    }

    /** Marks a picked bank debit as this card's bill payment (a transfer into the card). */
    suspend fun linkCardBillPayment(cardId: String, cardLabel: String, paidWith: TransactionEntity) {
        saveTransaction(
            paidWith.copy(
                type = TransactionType.TRANSFER.name,
                creditCardId = cardId,
                categoryId = null,
                isCreditCardBillPayment = true,
                notes = linkNote(paidWith.notes, "$cardLabel bill"),
                isReviewed = true
            )
        )
    }

    /** Tags a picked transaction as this bill's payment and advances its next due date. */
    suspend fun linkRecurringPayment(payment: RecurringPaymentEntity, nextDueMillis: Long, paidWith: TransactionEntity) {
        runInTransaction {
            saveTransaction(
                paidWith.copy(
                    categoryId = payment.categoryId ?: paidWith.categoryId,
                    notes = linkNote(paidWith.notes, payment.title),
                    isReviewed = true
                )
            )
            saveRecurringPayment(
                payment.copy(lastPaidMillis = paidWith.timestampMillis, nextDueDateMillis = nextDueMillis, isConfirmed = true)
            )
        }
    }

    /**
     * Remembers "this merchant goes in this category" from a user's pick, and files every other
     * uncategorised transaction from the same merchant. Returns how many extra were filed.
     */
    suspend fun learnMerchantCategory(merchant: String, categoryId: String): Int {
        val key = merchantKey(merchant) ?: return 0
        prefsRepo.putMerchantRule(key, categoryId)
        return applyMerchantRules()
    }

    /** Files uncategorised, unreviewed income/expense transactions whose merchant has a learned rule. */
    suspend fun applyMerchantRules(): Int {
        val cats = dao.getCategoriesOnce().associateBy { it.id }
        val all = dao.getTransactionsOnce()
        // Past choices the user made by hand count as rules too (latest pick per merchant wins);
        // explicit rules from learnMerchantCategory override them.
        val implicit = all.filter {
            !it.isDeleted && it.isReviewed && it.categoryId != null &&
                cats[it.categoryId]?.accountingRole != com.example.data.local.entity.CategoryAccountingRole.TRANSFER.name
        }.sortedBy { it.updatedAt }.mapNotNull { t -> merchantKey(t.merchant)?.let { it to t.categoryId!! } }.toMap()
        val rules = implicit + prefsRepo.getMerchantRules()
        val updates = all.mapNotNull { tx ->
            if (tx.isDeleted || tx.categoryId != null) return@mapNotNull null
            if (tx.type != TransactionType.EXPENSE.name && tx.type != TransactionType.INCOME.name) return@mapNotNull null
            val cat = merchantKey(tx.merchant)?.let(rules::get)?.let(cats::get)
                ?: TransactionParserEngine.suggestCategoryForText(
                    tx.merchant, tx.merchant.lowercase(), tx.type == TransactionType.INCOME.name, cats.values.toList()
                )
                ?: return@mapNotNull null
            // Only file into a category of the same direction (expense vs income).
            val catIsIncome = cat.type == com.example.data.local.entity.CategoryType.INCOME.name
            if (catIsIncome != (tx.type == TransactionType.INCOME.name)) return@mapNotNull null
            tx.copy(categoryId = cat.id, updatedAt = System.currentTimeMillis(), revision = tx.revision + 1)
        }
        if (updates.isNotEmpty()) dao.upsertTransactions(updates)
        return updates.size
    }

    /**
     * Files transactions that rules couldn't place by asking the user's own AI provider (BYOK) what
     * each payee is. Only payee names leave the phone. No-op unless AI is on and consented.
     * AI picks stay unreviewed, so a later manual pick still wins.
     */
    suspend fun aiCategorize(): Int {
        val prefs = prefsRepo.preferences.first()
        if (!prefs.aiEnabled || !prefs.aiConsentGranted) return 0
        val cats = dao.getCategoriesOnce().filter { !it.isDeleted }
        val pending = dao.getTransactionsOnce().filter {
            !it.isDeleted && it.categoryId == null && !it.isReviewed &&
                (it.type == TransactionType.EXPENSE.name || it.type == TransactionType.INCOME.name) && merchantKey(it.merchant) != null
        }
        if (pending.isEmpty()) return 0
        // ponytail: newest 60 payees per run; older ones get picked up on later syncs.
        val ask = pending.sortedByDescending { it.timestampMillis }
            .distinctBy { merchantKey(it.merchant) }
            .filter { merchantKey(it.merchant) !in aiAsked }.take(60)
        if (ask.isEmpty()) return 0
        val payees = ask.map { it.merchant.trim() to (it.type == TransactionType.INCOME.name) }
        val answer = ai.categorizePayees(prefs, prefsRepo.getAiKeys(), payees, cats) ?: return 0
        ask.forEach { tx -> merchantKey(tx.merchant)?.let(aiAsked::add) }
        val picks = answer.mapNotNull { (name, id) -> merchantKey(name)?.let { it to id } }.toMap()
        val byId = cats.associateBy { it.id }
        val now = System.currentTimeMillis()
        val updates = pending.mapNotNull { tx ->
            val cat = merchantKey(tx.merchant)?.let(picks::get)?.let(byId::get) ?: return@mapNotNull null
            val catIsIncome = cat.type == com.example.data.local.entity.CategoryType.INCOME.name
            if (catIsIncome != (tx.type == TransactionType.INCOME.name)) return@mapNotNull null
            tx.copy(categoryId = cat.id, updatedAt = now, revision = tx.revision + 1)
        }
        if (updates.isNotEmpty()) dao.upsertTransactions(updates)
        return updates.size
    }

    /** Income/expense transactions added since [sinceMillis] that rules and AI couldn't categorise. */
    suspend fun uncategorizedSince(sinceMillis: Long): List<TransactionEntity> =
        dao.getTransactionsOnce().filter {
            !it.isDeleted && it.createdAt >= sinceMillis && it.categoryId == null && !it.isReviewed &&
                (it.type == TransactionType.EXPENSE.name || it.type == TransactionType.INCOME.name)
        }

    private fun linkNote(existing: String, what: String) =
        listOf(existing.trim(), "$LINKED_PAYMENT_PREFIX$what").filter { it.isNotEmpty() }.joinToString(" · ")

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
            record.matchedDuplicateTxId == null &&
            record.suggestedCategoryId != null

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

    private suspend fun matchAccountOrCardByHint(hint: String, bankLabel: String = ""): Pair<String?, String?> {
        val accounts = dao.getAccountsOnce().filter { !it.isArchived && !it.isDeleted }
        val cards = dao.getCreditCardsOnce().filter { !it.isDeleted }
        val digits = hint.filter { it.isDigit() }
        if (digits.length == 2 && bankLabel.isNotBlank()) {
            val bankCards = cards.filter {
                it.bankName.contains(bankLabel, ignoreCase = true) ||
                    bankLabel.contains(it.bankName, ignoreCase = true)
            }
            val hit = bankCards.filter { it.lastFourDigits.endsWith(digits) }
            if (hit.size == 1) return null to hit.first().id
        }
        if (digits.length >= 3) {
            val tail = digits.takeLast(3)
            val cardHits = cards.filter { it.lastFourDigits.endsWith(tail) }
            val matchedCard = cardHits.firstOrNull {
                bankLabel.isNotBlank() && (it.bankName.contains(bankLabel, true) || bankLabel.contains(it.bankName, true))
            } ?: cardHits.firstOrNull()
            if (matchedCard != null) return null to matchedCard.id

            val acctHits = accounts.filter { it.lastFourDigits.endsWith(tail) }
            val matchedAcct = acctHits.firstOrNull {
                bankLabel.isNotBlank() && (it.institution.contains(bankLabel, true) || bankLabel.contains(it.institution, true))
            } ?: acctHits.firstOrNull()
            if (matchedAcct != null) return matchedAcct.id to null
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
            var transactions = dao.getTransactionsOnce()

            // Accounts: only ones active in the last ~13 months.
            val allAccounts = dao.getAllAccountsIncludingDeleted()
            val existingAccounts = allAccounts.filter { !it.isDeleted }.toMutableList()
            for (acc in insights.accounts.filter { nowMillis - it.lastSeenMillis <= 400 * dayMs }) {
                val tail = acc.digits.takeLast(3)
                val sameDigits = allAccounts.filter { it.lastFourDigits.isNotBlank() && it.lastFourDigits.endsWith(tail) }
                // A deleted row still owns the history; reuse it (undeleted) and fold duplicates into it,
                // otherwise a fresh row would sit frozen at the last SMS balance.
                var existing = existingAccounts.firstOrNull { it.lastFourDigits.isNotBlank() && it.lastFourDigits.endsWith(tail) }
                    ?: sameDigits.maxByOrNull { a -> transactions.count { it.accountId == a.id } }?.copy(isDeleted = false)
                if (existing != null) {
                    val strays = sameDigits.map { it.id }.toSet() - existing.id
                    val moved = transactions.filter { it.accountId in strays || it.destinationAccountId in strays }.map {
                        it.copy(
                            accountId = if (it.accountId in strays) existing!!.id else it.accountId,
                            destinationAccountId = if (it.destinationAccountId in strays) existing!!.id else it.destinationAccountId
                        )
                    }
                    if (moved.isNotEmpty()) {
                        dao.upsertTransactions(moved)
                        transactions = dao.getTransactionsOnce()
                    }
                    sameDigits.filter { it.id in strays && !it.isDeleted }.forEach { deleteAccountSoft(it) }
                    if (existingAccounts.none { it.id == existing!!.id }) {
                        existingAccounts.removeAll { it.id in strays }
                        saveAccount(existing!!)
                        existingAccounts += existing!!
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
                val userReconciledLater = entity.balanceProvenance == BalanceProvenance.RECONCILED.name &&
                    acc.balanceAtMillis <= entity.updatedAt
                if (smsBalance != null && entity.balanceProvenance != BalanceProvenance.MANUAL.name && !userReconciledLater) {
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
            val existingCards = dao.getCreditCardsOnce().filter { !it.isDeleted }
            for (card in insights.cards.filter { nowMillis - it.lastSeenMillis <= 400 * dayMs }) {
                val existing = existingCards.firstOrNull { it.lastFourDigits == card.last4 }
                val outstanding = card.outstandingPaise
                // An exact limit (statement or "credit limit set to" SMS) wins; otherwise keep what's stored
                // (the user may have set it). Only a card with no limit yet gets the rough
                // available + owed estimate, which runs high once EMIs block part of the limit.
                val limit = card.creditLimitPaise
                    ?: existing?.creditLimitPaise?.takeIf { it > 0L }
                    ?: card.availableLimitPaise?.let { it + outstanding }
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
                    // Already tracked as a loan (the user added its details): don't bring the bare EMI back.
                    if (existingLoans.any { kotlin.math.abs(it.emiAmountPaise - emi.emiPaise) <= 100L }) continue
                    val existing = existingRecurring.firstOrNull { it.title == title && kotlin.math.abs(it.amountPaise - emi.emiPaise) <= 100L }
                    val alreadyPaidForCycle = existing?.lastPaidMillis != null && existing.nextDueDateMillis > nowMillis
                    val payment = (existing ?: RecurringPaymentEntity(
                        title = title,
                        amountPaise = emi.emiPaise,
                        nextDueDateMillis = 0L,
                        categoryId = emiCategoryId,
                        reminderDaysBefore = 3
                    )).copy(
                        amountPaise = emi.emiPaise,
                        nextDueDateMillis = if (alreadyPaidForCycle) {
                            existing!!.nextDueDateMillis
                        } else {
                            DateUtils.nextOccurrenceForDayOfMonth(emi.dueDayOfMonth, nowMillis)
                        }
                    )
                    if (payment != existing) {
                        saveRecurringPayment(payment)
                        emisTouched++
                    }
                }
            }
        }

        // Older builds' "Mark paid" invented a transaction instead of linking the real debit; drop those.
        val invented = dao.getTransactionsOnce().filter {
            !it.isDeleted && it.source == TransactionSource.MANUAL.name &&
                (it.description == "Recurring payment" ||
                    (it.paymentMethod == PaymentMethod.AUTO_DEBIT.name && Regex(""" EMI #\d+$""").containsMatchIn(it.description)))
        }
        if (invented.isNotEmpty()) dao.upsertTransactions(invented.map {
            it.copy(isDeleted = true, updatedAt = nowMillis, revision = it.revision + 1)
        })

        // Older builds booked card-bill payments as expenses and loan disbursals as income; fix unreviewed ones.
        val misbooked = dao.getTransactionsOnce().filter {
            !it.isDeleted && !it.isReviewed && it.source == TransactionSource.SMS_INBOX.name &&
                it.creditCardId == null && (
                    (it.type == TransactionType.EXPENSE.name && billPaymentRegex.containsMatchIn("${it.merchant} ${it.notes}")) ||
                        (it.type == TransactionType.INCOME.name && loanCreditRegex.containsMatchIn(it.merchant))
                    )
        }
        if (misbooked.isNotEmpty()) dao.upsertTransactions(misbooked.map {
            it.copy(type = TransactionType.TRANSFER.name, categoryId = null, updatedAt = nowMillis, revision = it.revision + 1)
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
        if (categoryFixes.isNotEmpty()) dao.upsertTransactions(categoryFixes)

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
                        notes = det.notes
                    )
                )
                dao.upsertDetection(det.copy(status = DetectionStatus.APPROVED.name))
            }
        }
        if (toPost.isNotEmpty()) mirrorEntities()
        applyMerchantRules()
        runCatching { aiCategorize() }

        return SmsSyncResult(accountsTouched, cardsTouched, emisTouched, detectionsAdded, insights)
    }

    // ponytail: name match only; a real CRED cashback also lands here, but those are tiny.
    private val loanCreditRegex = Regex("""(?i)^cred\b|disburs|loan""")
    private val billPaymentRegex = Regex("""(?i)cred club|cred\b|bbps|bharat connect|billdesk|credit card|cc payment""")

    /**
     * Mirrors the EMI plans card statements list into loans (one per plan, id "ccemi-…"), so the
     * card and the EMI section both show paid / pending instalments. A rename by the user is kept.
     * Plans gone from a card's latest statement are marked fully paid. SMS-made duplicates of a
     * statement plan (same amount) are removed.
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
        loans.filter { !it.id.startsWith("ccemi-") && it.loanType == LoanType.CREDIT_CARD_EMI.name && principals.any { p -> kotlin.math.abs(p - it.originalPrincipalPaise) <= 10_000 } }
            .forEach { updates += it.copy(isDeleted = true, updatedAt = now, revision = it.revision + 1) }
        if (updates.isNotEmpty()) dao.upsertLoans(updates)
        return updates.size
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
