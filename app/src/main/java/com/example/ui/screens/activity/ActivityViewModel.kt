package com.example.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CategoryAccountingRole
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.parsedTags
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class TransactionSortOption(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    AMOUNT_DESC("Highest Amount"),
    AMOUNT_ASC("Lowest Amount")
}

data class ActivityFilterState(
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val accountFilterId: String? = null,
    val categoryFilterId: String? = null,
    val sourceFilter: TransactionSource? = null,
    val tagFilter: String? = null,
    val uncategorizedOnly: Boolean = false,
    val minRupees: String = "",
    val maxRupees: String = "",
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null,
    val sortOption: TransactionSortOption = TransactionSortOption.NEWEST
)

data class ActivityUiState(
    val prefs: UserPreferences = UserPreferences(),
    val filters: ActivityFilterState = ActivityFilterState(),
    val filteredConfirmed: List<TransactionEntity> = emptyList(),
    val filteredPending: List<TransactionEntity> = emptyList(),
    val needsCategorization: List<TransactionEntity> = emptyList(),
    val allTransactions: List<TransactionEntity> = emptyList(),
    val pendingDetections: List<DetectionRecordEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val creditCards: List<CreditCardEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val splitsByTxId: Map<String, List<TransactionSplitEntity>> = emptyMap(),
    val personDebts: List<PersonDebtEntity> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val statusBanner: String? = null
)

data class AiCategorizeProgress(
    val filed: Int,
    val done: Int,
    val total: Int
)

class ActivityViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val syncSms: suspend () -> com.example.data.repository.SmsSyncResult? = { null }
) : ViewModel() {

    /** Re-reads bank SMS (and cached statements) so new transactions show up. */
    fun syncFromSms() {
        viewModelScope.launch { syncSms() }
    }

    private val filtersFlow = MutableStateFlow(ActivityFilterState())
    private val bannerFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ActivityUiState> = combine(
        prefsRepo.preferences,
        filtersFlow,
        repo.transactions,
        repo.detections,
        repo.accounts,
        repo.creditCards,
        repo.categories,
        repo.transactionSplits,
        repo.personDebts,
        bannerFlow
    ) { values ->
        val prefs = values[0] as UserPreferences
        val filters = values[1] as ActivityFilterState
        @Suppress("UNCHECKED_CAST")
        val txs = values[2] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val detections = values[3] as List<DetectionRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val accounts = values[4] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val cards = values[5] as List<CreditCardEntity>
        @Suppress("UNCHECKED_CAST")
        val categories = values[6] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val splits = values[7] as List<TransactionSplitEntity>
        @Suppress("UNCHECKED_CAST")
        val personDebts = values[8] as List<PersonDebtEntity>
        val banner = values[9] as String?

        val splitsByTxId = splits.filter { !it.isDeleted }.groupBy { it.transactionId }
        val availableTags = txs.filter { !it.isDeleted }
            .flatMap { it.parsedTags() }
            .distinct()
            .sorted()

        val minPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(filters.minRupees)
        val maxPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(filters.maxRupees)
        val query = filters.searchQuery.trim()
        val queryPaise = MoneyFormatter.parsePositiveRupeesToPaise(query)

        val filtered = txs.filter { tx ->
            val matchesQuery = query.isEmpty() ||
                tx.merchant.contains(query, ignoreCase = true) ||
                tx.description.contains(query, ignoreCase = true) ||
                tx.notes.contains(query, ignoreCase = true) ||
                tx.tagsCsv.contains(query, ignoreCase = true) ||
                tx.amountPaise == queryPaise
            val matchesType = filters.typeFilter == null || tx.type == filters.typeFilter.name
            val matchesAcct = filters.accountFilterId == null ||
                tx.accountId == filters.accountFilterId ||
                tx.destinationAccountId == filters.accountFilterId
            val matchesCat = filters.categoryFilterId == null ||
                tx.categoryId == filters.categoryFilterId ||
                splitsByTxId[tx.id].orEmpty().any { it.categoryId == filters.categoryFilterId }
            val matchesSource = filters.sourceFilter == null || tx.source == filters.sourceFilter.name
            val matchesTag = filters.tagFilter == null || filters.tagFilter in tx.parsedTags()
            val matchesUncat = !filters.uncategorizedOnly || tx.needsCategory()
            val matchesMin = minPaise == null || tx.amountPaise >= minPaise
            val matchesMax = maxPaise == null || tx.amountPaise <= maxPaise
            val matchesStart = filters.startDateMillis == null || tx.timestampMillis >= filters.startDateMillis
            val matchesEnd = filters.endDateMillis == null || tx.timestampMillis <= filters.endDateMillis
            matchesQuery && matchesType && matchesAcct && matchesCat && matchesSource && matchesTag && matchesUncat && matchesMin && matchesMax && matchesStart && matchesEnd
        }

        val sorted = when (filters.sortOption) {
            TransactionSortOption.NEWEST -> filtered.sortedByDescending { it.timestampMillis }
            TransactionSortOption.OLDEST -> filtered.sortedBy { it.timestampMillis }
            TransactionSortOption.AMOUNT_DESC -> filtered.sortedByDescending { it.amountPaise }
            TransactionSortOption.AMOUNT_ASC -> filtered.sortedBy { it.amountPaise }
        }
        val needsCategorization = txs.filter {
            !it.isDeleted &&
                it.status == TransactionStatus.CONFIRMED.name &&
                it.needsCategory()
        }.sortedByDescending { it.timestampMillis }

        ActivityUiState(
            prefs = prefs,
            filters = filters,
            filteredConfirmed = sorted.filter { it.status != TransactionStatus.PENDING.name },
            filteredPending = sorted.filter { it.status == TransactionStatus.PENDING.name },
            needsCategorization = needsCategorization,
            allTransactions = txs,
            pendingDetections = detections.filter { it.status == DetectionStatus.PENDING.name },
            accounts = accounts,
            creditCards = cards,
            categories = categories,
            splitsByTxId = splitsByTxId,
            personDebts = personDebts.filter { !it.isDeleted },
            availableTags = availableTags,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ActivityUiState()
    )

    fun updateFilters(transform: (ActivityFilterState) -> ActivityFilterState) {
        filtersFlow.value = transform(filtersFlow.value)
    }

    fun clearFilters() {
        filtersFlow.value = ActivityFilterState()
    }

    fun saveTransaction(tx: TransactionEntity, splits: List<TransactionSplitEntity> = emptyList()) {
        viewModelScope.launch {
            val previous = uiState.value.allTransactions.firstOrNull { it.id == tx.id }
            runCatching { repo.saveTransaction(tx.copy(isReviewed = true), splits) }.onFailure {
                bannerFlow.value = it.message ?: "Could not save the transaction."
                return@launch
            }
            // Learn category, tags, and clean merchant alias when edited in the full editor too!
            val tags = tx.tagsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val renamed = previous != null &&
                previous.merchant != tx.merchant &&
                com.example.domain.engine.PayeeRuleEngine.looksRawMerchantName(previous.merchant) &&
                !com.example.domain.engine.PayeeRuleEngine.looksRawMerchantName(tx.merchant)
            val catObj = uiState.value.categories.firstOrNull { it.id == tx.categoryId }
            val isTransferRole = catObj?.accountingRole == CategoryAccountingRole.TRANSFER.name
            val isRegularFlow = tx.type == TransactionType.EXPENSE.name || tx.type == TransactionType.INCOME.name
            val isOneOffRefund = tx.type == TransactionType.REFUND.name || tx.categoryId == "cat_refund"
            val learnCat = if (splits.isEmpty() && isRegularFlow && !isTransferRole && !isOneOffRefund) tx.categoryId else null
            val shouldLearn = learnCat != null || tags.isNotEmpty() || renamed
            if (shouldLearn) {
                val extra = repo.learnPayeeRule(
                    merchant = if (renamed) previous!!.merchant else tx.merchant,
                    notes = tx.notes,
                    categoryId = learnCat,
                    tags = tags,
                    displayName = if (renamed) tx.merchant else null,
                    source = com.example.domain.engine.PayeeRule.SOURCE_USER
                )
                if (extra > 0) {
                    bannerFlow.value = "Saved rule & updated $extra matching transaction(s)."
                }
            }
        }
    }

    /** [balancePaise] is the balance shown in the form; see [FinanceRepository.saveAccountWithBalance]. */
    fun saveAccount(account: AccountEntity, balancePaise: Long) {
        viewModelScope.launch {
            bannerFlow.value = runCatching { repo.saveAccountWithBalance(account, balancePaise) }
                .fold({ "${account.name} saved." }, { it.message ?: "Could not save the account." })
        }
    }

    fun setAccountArchived(account: AccountEntity, archived: Boolean) {
        viewModelScope.launch {
            if (archived) repo.archiveAccount(account) else repo.reactivateAccount(account)
            bannerFlow.value = if (archived) "${account.name} archived. Its history is kept." else "${account.name} is active again."
        }
    }

    /** Only for accounts without entries: removing one that has history would orphan it. */
    fun removeAccount(account: AccountEntity) {
        viewModelScope.launch {
            repo.deleteAccountSoft(account)
            bannerFlow.value = "${account.name} removed."
        }
    }

    fun showMessage(message: String) {
        bannerFlow.value = message
    }

    fun savePayeeRule(rule: com.example.domain.engine.PayeeRule) {
        viewModelScope.launch {
            val extra = repo.savePayeeRule(rule, replace = true)
            bannerFlow.value = if (extra > 0) {
                "Rule updated & applied to $extra transaction(s)."
            } else {
                "Rule saved for ${rule.displayKey()}."
            }
        }
    }

    fun deletePayeeRule(key: String) {
        viewModelScope.launch {
            repo.deletePayeeRule(key)
            bannerFlow.value = "Rule removed."
        }
    }

    fun savePersonDebt(
        personName: String,
        direction: DebtDirection,
        amountPaise: Long,
        dueMillis: Long? = null,
        linkedTransactionId: String? = null,
        note: String = ""
    ) {
        val clean = personName.trim()
        if (clean.isEmpty() || amountPaise <= 0L) return
        viewModelScope.launch {
            repo.savePersonDebt(
                PersonDebtEntity(
                    personName = clean,
                    direction = direction.name,
                    amountPaise = amountPaise,
                    dueMillis = dueMillis,
                    linkedTransactionId = linkedTransactionId,
                    note = note.trim()
                )
            )
            bannerFlow.value = "Saved IOU with $clean."
        }
    }

    fun settlePersonDebt(debt: PersonDebtEntity, settledAmountPaise: Long) {
        viewModelScope.launch {
            repo.settlePersonDebt(debt, settledAmountPaise)
            bannerFlow.value = "Updated settlement with ${debt.personName}."
        }
    }

    fun deletePersonDebt(debt: PersonDebtEntity) {
        viewModelScope.launch {
            repo.deletePersonDebtSoft(debt)
            bannerFlow.value = "Removed IOU with ${debt.personName}."
        }
    }

    fun deleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repo.deleteTransactionSoft(tx)
            bannerFlow.value = "Transaction deleted and balances updated."
        }
    }

    /** Creates an independent copy of an existing transaction without copying payment/installment links. */
    fun duplicateTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val copy = tx.copy(
                id = java.util.UUID.randomUUID().toString(),
                timestampMillis = now,
                source = TransactionSource.MANUAL.name,
                status = if (tx.status == TransactionStatus.REVERSED.name) TransactionStatus.CONFIRMED.name else tx.status,
                linkedTransactionId = null,
                paymentTarget = null,
                paymentInstallment = null,
                isReviewed = true,
                createdAt = now,
                updatedAt = now,
                revision = 1,
                isDeleted = false
            )
            runCatching { repo.saveTransaction(copy) }
                .onSuccess { bannerFlow.value = "Duplicated '${copy.merchant}'." }
                .onFailure { bannerFlow.value = it.message ?: "Could not duplicate transaction." }
        }
    }

    fun markReviewed(tx: TransactionEntity) {
        viewModelScope.launch {
            repo.saveTransaction(tx.copy(isReviewed = true))
        }
    }

    fun quickApproveDetection(det: DetectionRecordEntity) {
        val currentState = uiState.value
        val activeAccounts = currentState.accounts.filter { !it.isArchived }
        val digits = det.accountHint.filter { it.isDigit() }
        val matchedCard = currentState.creditCards.filter { !it.isDeleted }.firstOrNull { c ->
            digits.length >= 2 &&
                c.lastFourDigits.endsWith(digits.takeLast(minOf(3, digits.length))) &&
                (digits.length >= 3 || c.bankName.contains(det.sourceLabel, true) || det.sourceLabel.contains(c.bankName, true))
        }
        val matchedAccount = if (matchedCard == null && digits.length >= 3) {
            activeAccounts.firstOrNull { it.lastFourDigits.endsWith(digits.takeLast(3)) }
        } else null
        val fallbackAccountId = matchedAccount?.id ?: activeAccounts.firstOrNull()?.id

        approveDetection(
            det = det,
            accountId = if (matchedCard != null) null else fallbackAccountId,
            creditCardId = matchedCard?.id,
            categoryId = det.suggestedCategoryId,
            merchant = det.merchant
        )
    }

    fun approveDetection(
        det: DetectionRecordEntity,
        accountId: String?,
        creditCardId: String?,
        categoryId: String?,
        merchant: String,
        typeOverride: TransactionType? = null,
        isCreditCardBillPayment: Boolean = false
    ) {
        viewModelScope.launch {
            repo.approveDetection(
                detection = det,
                accountId = accountId,
                creditCardId = creditCardId,
                categoryId = categoryId,
                merchantOverride = merchant,
                typeOverride = typeOverride,
                isCreditCardBillPayment = isCreditCardBillPayment
            )
            bannerFlow.value = "Posted ${merchant.ifBlank { det.merchant }}."
        }
    }

    /** Files [tx] under [category]; the category decides what kind of entry it is. No category means a transfer. */
    fun fileUnder(tx: TransactionEntity, category: CategoryEntity?) = categorizeTransaction(
        tx, category,
        when {
            category == null || category.accountingRole == CategoryAccountingRole.TRANSFER.name -> TransactionType.TRANSFER
            category.id == "cat_refund" -> TransactionType.REFUND
            category.type == CategoryType.INCOME.name -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }
    )

    fun categorizeTransaction(
        tx: TransactionEntity,
        category: CategoryEntity?,
        asType: TransactionType? = null
    ) {
        viewModelScope.launch {
            val resolvedType = when {
                asType != null -> asType
                category?.id == "cat_refund" -> TransactionType.REFUND
                category?.type == CategoryType.INCOME.name -> TransactionType.INCOME
                else -> TransactionType.EXPENSE
            }
            val isTransfer = resolvedType == TransactionType.TRANSFER
            // A transfer keeps its direction: money in lands on destinationAccountId, money out leaves accountId.
            val moneyIn = tx.type == TransactionType.INCOME.name || tx.type == TransactionType.REFUND.name ||
                (tx.type == TransactionType.TRANSFER.name && tx.accountId == null && tx.destinationAccountId != null)
            val keepsCategory = category?.accountingRole == CategoryAccountingRole.TRANSFER.name
            val inbound = isTransfer && moneyIn && tx.creditCardId == null
            val bankAccount = tx.accountId ?: tx.destinationAccountId
            val updated = tx.copy(
                type = resolvedType.name,
                categoryId = if (isTransfer && !keepsCategory) null else category?.id,
                accountId = if (inbound) null else bankAccount,
                destinationAccountId = if (inbound) bankAccount else null,
                isReviewed = true,
                isCreditCardBillPayment = if (isTransfer) tx.isCreditCardBillPayment else false
            )
            repo.saveTransaction(updated)
            val label = if (resolvedType == TransactionType.TRANSFER) "Transfer" else category?.name ?: resolvedType.label
            // Learn the merchant/UPI + existing tags so its other and future transactions land here too (skip one-off refunds/transfers).
            val tags = tx.tagsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val isOneOffRefund = resolvedType == TransactionType.REFUND || category?.id == "cat_refund"
            val more = if (category != null && !keepsCategory && !isOneOffRefund) {
                repo.learnPayeeRule(
                    merchant = tx.merchant,
                    notes = tx.notes,
                    categoryId = category.id,
                    tags = tags,
                    source = com.example.domain.engine.PayeeRule.SOURCE_USER
                )
            } else {
                0
            }
            bannerFlow.value = if (more > 0) "Filed under $label, plus $more more from ${tx.merchant}." else "Filed under $label."
        }
    }

    fun dismissDetection(det: DetectionRecordEntity) {
        viewModelScope.launch {
            repo.dismissDetection(det)
        }
    }

    fun parsePastedSms(rawText: String) {
        viewModelScope.launch {
            val result = repo.ingestRawTextDetection(
                rawSource = TransactionSource.SMS_PASTE,
                sourceLabel = "Pasted SMS Alert",
                rawText = rawText
            )
            bannerFlow.value = if (result == null) {
                "Could not extract a valid INR transaction (OTPs & promos are ignored)."
            } else if (result.status == DetectionStatus.APPROVED.name) {
                "High-confidence (${result.confidencePercent}%) transaction auto-posted."
            } else {
                "Parsed ${result.merchant} (${result.confidencePercent}% confidence) into Review Queue."
            }
        }
    }

    fun saveCategory(name: String, type: CategoryType) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repo.saveCategory(
                CategoryEntity(
                    name = clean,
                    type = type.name,
                    iconName = if (type == CategoryType.INCOME) "payments" else "category",
                    colorHex = if (type == CategoryType.INCOME) 0xFF0A7E5C else 0xFF0277BD
                )
            )
            bannerFlow.value = "Category '$clean' created."
        }
    }

    fun deleteCategory(cat: CategoryEntity) {
        viewModelScope.launch {
            repo.deleteCategorySoft(cat)
            bannerFlow.value = "Removed category '${cat.name}'."
        }
    }

    private val _aiCategorizing = MutableStateFlow(false)
    val aiCategorizing: StateFlow<Boolean> = _aiCategorizing
    private val _aiProgress = MutableStateFlow<AiCategorizeProgress?>(null)
    val aiProgress: StateFlow<AiCategorizeProgress?> = _aiProgress
    private var aiJob: Job? = null

    /**
     * Asks the user's AI provider to file every uncategorised payee. A second tap stops the run.
     * Progress is reported per batch and the whole run is capped so a slow provider cannot leave
     * the spinner on screen forever.
     */
    fun aiCategorize() {
        if (aiJob?.isActive == true) {
            val filedSoFar = _aiProgress.value?.filed ?: 0
            aiJob?.cancel()
            _aiCategorizing.value = false
            _aiProgress.value = null
            bannerFlow.value = if (filedSoFar > 0) {
                "Stopping AI after $filedSoFar transaction(s)…"
            } else {
                "Stopping AI…"
            }
            return
        }
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val prefs = prefsRepo.preferences.first()
            if (!prefs.aiEnabled || !prefs.aiConsentGranted) {
                bannerFlow.value = "Turn on the AI assistant in Settings to sort categories with AI."
                return@launch
            }
            bannerFlow.value = null
            _aiCategorizing.value = true
            _aiProgress.value = AiCategorizeProgress(filed = 0, done = 0, total = 0)
            var lastFiled = 0
            try {
                val filed = withTimeoutOrNull(180_000L) {
                    repo.aiCategorize(manual = true) { filed, done, total ->
                        lastFiled = filed
                        _aiProgress.value = AiCategorizeProgress(filed, done, total)
                    }
                }
                bannerFlow.value = when {
                    filed == null && lastFiled > 0 ->
                        "AI stopped after filing $lastFiled transaction(s). Tap AI to continue."
                    filed == null ->
                        "AI could not reach your provider in time. Check your connection or key and try again."
                    filed == 0 -> "AI couldn't place any of the remaining payees."
                    else -> "AI filed $filed transaction(s). Check them in Needs category's review list."
                }
            } catch (e: CancellationException) {
                if (aiJob === this.coroutineContext[Job]) {
                    val filedSoFar = maxOf(lastFiled, _aiProgress.value?.filed ?: 0)
                    bannerFlow.value = if (filedSoFar > 0) {
                        "AI stopped after filing $filedSoFar transaction(s)."
                    } else {
                        "AI stopped before filing anything."
                    }
                }
                throw e
            } finally {
                if (aiJob === this.coroutineContext[Job]) {
                    _aiCategorizing.value = false
                    _aiProgress.value = null
                    aiJob = null
                }
            }
        }
        aiJob = job
        job.start()
    }

    fun clearBanner() {
        bannerFlow.value = null
    }
}
