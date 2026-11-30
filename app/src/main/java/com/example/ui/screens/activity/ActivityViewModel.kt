package com.example.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CategoryAccountingRole
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val statusBanner: String? = null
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
        val banner = values[7] as String?

        val minPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(filters.minRupees)
        val maxPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(filters.maxRupees)
        val query = filters.searchQuery.trim()

        val filtered = txs.filter { tx ->
            val matchesQuery = query.isEmpty() ||
                tx.merchant.contains(query, ignoreCase = true) ||
                tx.description.contains(query, ignoreCase = true) ||
                tx.notes.contains(query, ignoreCase = true)
            val matchesType = filters.typeFilter == null || tx.type == filters.typeFilter.name
            val matchesAcct = filters.accountFilterId == null ||
                tx.accountId == filters.accountFilterId ||
                tx.destinationAccountId == filters.accountFilterId
            val matchesCat = filters.categoryFilterId == null || tx.categoryId == filters.categoryFilterId
            val matchesUncat = !filters.uncategorizedOnly || (
                tx.categoryId == null &&
                    tx.type != TransactionType.TRANSFER.name &&
                    tx.type != TransactionType.REVERSAL.name
                )
            val matchesMin = minPaise == null || tx.amountPaise >= minPaise
            val matchesMax = maxPaise == null || tx.amountPaise <= maxPaise
            val matchesStart = filters.startDateMillis == null || tx.timestampMillis >= filters.startDateMillis
            val matchesEnd = filters.endDateMillis == null || tx.timestampMillis <= filters.endDateMillis
            matchesQuery && matchesType && matchesAcct && matchesCat && matchesUncat && matchesMin && matchesMax && matchesStart && matchesEnd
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
                it.categoryId == null &&
                it.type != TransactionType.TRANSFER.name &&
                it.type != TransactionType.REVERSAL.name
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

    fun saveTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repo.saveTransaction(tx)
        }
    }

    fun deleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repo.deleteTransactionSoft(tx)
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
            // Learn the merchant so its other and future transactions land here too (not for one-off lending).
            val more = if (category != null && !keepsCategory) repo.learnMerchantCategory(tx.merchant, category.id) else 0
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

    fun clearBanner() {
        bannerFlow.value = null
    }
}
