package com.example.ui.screens.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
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
    val minRupees: String = "",
    val maxRupees: String = "",
    val sortOption: TransactionSortOption = TransactionSortOption.NEWEST
)

data class ActivityUiState(
    val prefs: UserPreferences = UserPreferences(),
    val filters: ActivityFilterState = ActivityFilterState(),
    val filteredConfirmed: List<TransactionEntity> = emptyList(),
    val filteredPending: List<TransactionEntity> = emptyList(),
    val allTransactions: List<TransactionEntity> = emptyList(),
    val pendingDetections: List<DetectionRecordEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val creditCards: List<CreditCardEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val statusBanner: String? = null
)

class ActivityViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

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
            val matchesMin = minPaise == null || tx.amountPaise >= minPaise
            val matchesMax = maxPaise == null || tx.amountPaise <= maxPaise
            matchesQuery && matchesType && matchesAcct && matchesCat && matchesMin && matchesMax
        }

        val sorted = when (filters.sortOption) {
            TransactionSortOption.NEWEST -> filtered.sortedByDescending { it.timestampMillis }
            TransactionSortOption.OLDEST -> filtered.sortedBy { it.timestampMillis }
            TransactionSortOption.AMOUNT_DESC -> filtered.sortedByDescending { it.amountPaise }
            TransactionSortOption.AMOUNT_ASC -> filtered.sortedBy { it.amountPaise }
        }

        ActivityUiState(
            prefs = prefs,
            filters = filters,
            filteredConfirmed = sorted.filter { it.status != TransactionStatus.PENDING.name },
            filteredPending = sorted.filter { it.status == TransactionStatus.PENDING.name },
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
        val matchedCard = if (digits.length == 4) {
            currentState.creditCards.firstOrNull { it.lastFourDigits == digits }
        } else null
        val matchedAccount = if (matchedCard == null && digits.length == 4) {
            activeAccounts.firstOrNull { it.lastFourDigits == digits }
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
        merchant: String
    ) {
        viewModelScope.launch {
            repo.approveDetection(det, accountId, creditCardId, categoryId, merchant)
            bannerFlow.value = "Posted ${merchant.ifBlank { det.merchant }} to ledger."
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
