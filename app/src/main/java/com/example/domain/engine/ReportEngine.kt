package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryAccountingRole
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.util.Calendar
import kotlin.math.max

data class MerchantSpendItem(
    val merchant: String,
    val totalPaise: Long,
    val count: Int
)

data class MonthlyReportData(
    val monthKey: String,
    val monthLabel: String,
    val cashFlow: MonthlyCashFlowSummary,
    val topCategories: List<CategoryBreakdownItem>,
    val topMerchants: List<MerchantSpendItem>,
    val netWorth: NetWorthBreakdown,
    val transactionCount: Int
)

data class YearInReviewReport(
    val year: Int,
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val totalSavingsPaise: Long,
    val savingsRatePercent: Int,
    val totalTransactions: Int,
    val highestSpendMonthLabel: String,
    val highestSpendMonthPaise: Long,
    val bestSavingsMonthLabel: String,
    val bestSavingsMonthPaise: Long,
    val topCategories: List<CategoryBreakdownItem>,
    val topMerchants: List<MerchantSpendItem>,
    val goalsCompletedCount: Int,
    val activeGoalsCount: Int,
    val netWorthPaise: Long
)

object ReportEngine {

    fun buildMonthlyReport(
        monthKey: String,
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        splits: List<TransactionSplitEntity>,
        investments: List<InvestmentEntity>,
        personDebts: List<PersonDebtEntity>,
        splitup: SplitupTotals = SplitupTotals()
    ): MonthlyReportData {
        val (start, end) = DateUtils.monthBounds(monthKey)
        val monthTxs = transactions.filter {
            !it.isDeleted &&
                it.status == TransactionStatus.CONFIRMED.name &&
                it.timestampMillis in start..end
        }
        val catMap = categories.associateBy { it.id }
        val excludedMerchantCategoryIds = excludedMerchantCategoryIds(categories)
        val topMerchants = topMerchantsFromTransactions(monthTxs, excludedMerchantCategoryIds, limit = 8)

        return MonthlyReportData(
            monthKey = monthKey,
            monthLabel = DateUtils.formatMonthLabel(monthKey),
            cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, transactions),
            topCategories = AnalyticsEngine.categoryBreakdown(monthKey, transactions, categories, splits),
            topMerchants = topMerchants,
            netWorth = InvestmentEngine.computeNetWorthBreakdown(
                accounts, cards, loans, transactions, investments, personDebts, splitup = splitup
            ),
            transactionCount = monthTxs.size
        )
    }

    fun buildYearInReview(
        year: Int,
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        splits: List<TransactionSplitEntity>,
        goals: List<SavingsGoalEntity>,
        investments: List<InvestmentEntity>,
        personDebts: List<PersonDebtEntity>,
        splitup: SplitupTotals = SplitupTotals()
    ): YearInReviewReport {
        val monthSummaries = (1..12).map { m ->
            val key = "%04d-%02d".format(year, m)
            AccountingEngine.computeMonthlyCashFlow(key, transactions)
        }
        val totalIncome = monthSummaries.sumOf { it.incomePaise }
        val totalExpense = monthSummaries.sumOf { it.expensePaise }
        val totalSavings = totalIncome - totalExpense
        val rate = if (totalIncome > 0L) ((totalSavings * 100L) / totalIncome).toInt().coerceIn(-100, 100) else 0

        val peakSpend = monthSummaries.maxByOrNull { it.expensePaise }
        val bestSave = monthSummaries.maxByOrNull { it.savingsPaise }

        val calStart = Calendar.getInstance().apply {
            set(year, Calendar.JANUARY, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val calEnd = Calendar.getInstance().apply {
            set(year, Calendar.DECEMBER, 31, 23, 59, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val yearTxs = transactions.filter {
            !it.isDeleted &&
                it.status == TransactionStatus.CONFIRMED.name &&
                it.timestampMillis in calStart..calEnd
        }

        val catMap = categories.associateBy { it.id }
        val excludedMerchantCategoryIds = excludedMerchantCategoryIds(categories)
        val splitsByTx = splits.filter { !it.isDeleted }.groupBy { it.transactionId }
        val catTotals = mutableMapOf<String?, Long>()
        for (tx in yearTxs) {
            if (tx.type == TransactionType.EXPENSE.name) {
                for ((cid, amt) in AccountingEngine.expenseAllocations(tx, splitsByTx)) {
                    catTotals[cid] = (catTotals[cid] ?: 0L) + amt
                }
            }
        }
        val catGrand = catTotals.values.sum().coerceAtLeast(1L)
        val topCats = catTotals.filterValues { it > 0L }.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (cid, amt) ->
                val cat = cid?.let { catMap[it] }
                CategoryBreakdownItem(
                    categoryId = cid,
                    categoryName = cat?.name ?: "Uncategorized",
                    colorHex = cat?.colorHex ?: 0xFF64748B,
                    amountPaise = amt,
                    sharePercent = ((amt * 100L) / catGrand).toInt()
                )
            }

        val topMerchants = topMerchantsFromTransactions(yearTxs, excludedMerchantCategoryIds, limit = 5)

        val goalsCompleted = goals.count {
            !it.isDeleted && it.isCompleted &&
                (it.completedAtMillis == null || it.completedAtMillis in calStart..calEnd)
        }
        val nw = InvestmentEngine.computeNetWorthBreakdown(
            accounts, cards, loans, transactions, investments, personDebts, splitup = splitup
        )

        return YearInReviewReport(
            year = year,
            totalIncomePaise = totalIncome,
            totalExpensePaise = totalExpense,
            totalSavingsPaise = totalSavings,
            savingsRatePercent = rate,
            totalTransactions = yearTxs.size,
            highestSpendMonthLabel = peakSpend?.let { DateUtils.formatShortMonth(it.monthKey) } ?: "-",
            highestSpendMonthPaise = peakSpend?.expensePaise ?: 0L,
            bestSavingsMonthLabel = bestSave?.let { DateUtils.formatShortMonth(it.monthKey) } ?: "-",
            bestSavingsMonthPaise = bestSave?.savingsPaise ?: 0L,
            topCategories = topCats,
            topMerchants = topMerchants,
            goalsCompletedCount = goalsCompleted,
            activeGoalsCount = goals.count { !it.isDeleted && !it.isCompleted },
            netWorthPaise = nw.netWorthPaise
        )
    }

    private val fallbackNonMerchantCategories = setOf(
        "cat_emi", "cat_lent", "cat_borrowed", "cat_settlement", "cat_pf", "cat_investment"
    )
    private val nonMerchantRoles = setOf(
        CategoryAccountingRole.DEBT_SERVICE.name,
        CategoryAccountingRole.TRANSFER.name,
        CategoryAccountingRole.INVESTMENT.name
    )

    private fun excludedMerchantCategoryIds(categories: List<CategoryEntity>): Set<String> =
        fallbackNonMerchantCategories + categories
            .filter { !it.isDeleted && it.accountingRole in nonMerchantRoles }
            .map { it.id }

    private fun topMerchantsFromTransactions(
        txs: List<TransactionEntity>,
        excludedCategoryIds: Set<String>,
        limit: Int
    ): List<MerchantSpendItem> {
        val refundByOriginal = txs
            .mapNotNull { tx ->
                tx.linkedTransactionId?.takeIf { tx.type == TransactionType.REFUND.name && it.isNotBlank() }
                    ?.let { it to tx.amountPaise }
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.sum() }

        return txs
            .filter {
                it.type == TransactionType.EXPENSE.name &&
                    it.merchant.isNotBlank() &&
                    !it.isCreditCardBillPayment &&
                    !it.paymentTarget.orEmpty().startsWith("loan:") &&
                    it.categoryId !in excludedCategoryIds
            }
            .mapNotNull { tx ->
                val netPaise = (tx.amountPaise - (refundByOriginal[tx.id] ?: 0L)).coerceAtLeast(0L)
                if (netPaise <= 0L) null else tx.merchant.trim() to netPaise
            }
            .groupBy({ it.first }, { it.second })
            .map { (m, amounts) -> MerchantSpendItem(m, amounts.sum(), amounts.size) }
            .sortedByDescending { it.totalPaise }
            .take(limit)
    }
}
