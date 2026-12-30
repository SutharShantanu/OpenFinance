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

    data class DateRangeReportData(
        val startMillis: Long,
        val endMillis: Long,
        val incomePaise: Long,
        val expensePaise: Long,
        val refundPaise: Long,
        val transferPaise: Long,
        val netSavingsPaise: Long,
        val transactionCount: Int,
        val topCategories: List<CategoryBreakdownItem>,
        val topMerchants: List<MerchantSpendItem>,
        val transactions: List<TransactionEntity>
    )

    fun buildDateRangeReport(
        startMillis: Long,
        endMillis: Long,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        splits: List<TransactionSplitEntity> = emptyList()
    ): DateRangeReportData {
        require(startMillis <= endMillis) { "Report start date must not be after end date." }
        val filtered = transactions.filter {
            !it.isDeleted &&
                it.status == TransactionStatus.CONFIRMED.name &&
                it.timestampMillis in startMillis..endMillis
        }.sortedByDescending { it.timestampMillis }

        var income = 0L
        var expense = 0L
        var refund = 0L
        var transfer = 0L
        val catMap = categories.associateBy { it.id }
        val splitsByTx = splits.filter { !it.isDeleted }.groupBy { it.transactionId }
        val catTotals = mutableMapOf<String?, Long>()
        for (tx in filtered) {
            // Same rule as the monthly cash flow, so a one-month report shows the same figures as Insights.
            if (tx.categoryId in AccountingEngine.TRANSFER_ONLY_CATEGORIES) continue
            when (tx.type) {
                TransactionType.INCOME.name -> income += tx.amountPaise
                TransactionType.EXPENSE.name -> {
                    expense += tx.amountPaise
                    for ((cid, amt) in AccountingEngine.expenseAllocations(tx, splitsByTx)) {
                        catTotals[cid] = (catTotals[cid] ?: 0L) + amt
                    }
                }
                TransactionType.REFUND.name -> refund += tx.amountPaise
                TransactionType.TRANSFER.name -> transfer += tx.amountPaise
            }
        }
        val netExpense = (expense - refund).coerceAtLeast(0L)
        val catGrand = catTotals.values.sum().coerceAtLeast(1L)
        val topCats = catTotals.filterValues { it > 0L }.entries
            .sortedByDescending { it.value }
            .take(10)
            .map { (cid, amt) ->
                val cat = cid?.let { catMap[it] }
                CategoryBreakdownItem(cid, cat?.name ?: "Uncategorized", cat?.colorHex ?: 0xFF64748B, amt, ((amt * 100L) / catGrand).toInt())
            }
        val topMerchants = topMerchantsFromTransactions(filtered, excludedMerchantCategoryIds(categories), limit = 10)
        return DateRangeReportData(
            startMillis = startMillis,
            endMillis = endMillis,
            incomePaise = income,
            expensePaise = netExpense,
            refundPaise = refund,
            transferPaise = transfer,
            netSavingsPaise = income - netExpense,
            transactionCount = filtered.size,
            topCategories = topCats,
            topMerchants = topMerchants,
            transactions = filtered
        )
    }

    /** RFC 4180 escaped CSV export for a date-range report using exact integer paise conversion. */
    fun exportDateRangeCsv(report: DateRangeReportData, categories: List<CategoryEntity>): String {
        val catMap = categories.associateBy { it.id }
        val dateFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
        fun esc(s: String): String =
            if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        fun fmtPaise(p: Long): String {
            val sign = if (p < 0L) "-" else ""
            val abs = kotlin.math.abs(p)
            return "$sign${abs / 100L}.${"%02d".format(abs % 100L)}"
        }
        return buildString {
            appendLine("Date,Type,Merchant,Category,AmountINR,Status,Notes")
            report.transactions.forEach { tx ->
                val catName = tx.categoryId?.let { catMap[it]?.name } ?: "Uncategorized"
                appendLine(
                    listOf(
                        dateFmt.format(java.util.Date(tx.timestampMillis)),
                        tx.type,
                        esc(tx.merchant),
                        esc(catName),
                        fmtPaise(tx.amountPaise),
                        tx.status,
                        esc(tx.notes)
                    ).joinToString(",")
                )
            }
        }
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
