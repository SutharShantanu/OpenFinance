package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.OpenFinanceBackupPayload
import com.example.data.local.entity.TransactionEntity

enum class ReportKind(val title: String, val note: String, /** Whether the period and filters apply, or it is always today's state. */ val usesPeriod: Boolean, val usesFilters: Boolean = usesPeriod) {
    SUMMARY("Financial report", "Income, spending and savings", true),
    INCOME("Income statement", "Every credit by category and payer", true),
    EXPENSES("Expense ledger", "Spending by category, without transfers", true),
    BUDGETS("Budget performance", "Budgets against actual spending", true, false),
    NET_WORTH("Net worth statement", "What you own and owe today", false),
    DEBTS("Debt statement", "Cards, loans and money borrowed", false)
}

/** Days are inclusive and start at midnight on this phone. */
data class ReportPeriod(val startMillis: Long, val endMillis: Long, val label: String) {
    companion object {
        fun month(key: String): ReportPeriod = DateUtils.monthBounds(key).let { (s, e) -> ReportPeriod(s, e, DateUtils.formatMonthLabel(key)) }
        fun year(fy: FinancialYear): ReportPeriod = ReportPeriod(DateUtils.monthBounds(fy.monthKeys.first()).first, DateUtils.monthBounds(fy.monthKeys.last()).second, fy.label)
        /** [first] and [last] are any moments on the first and last day. */
        fun days(first: Long, last: Long): ReportPeriod {
            val start = DateUtils.isoDayToMillis(DateUtils.isoDay(minOf(first, last)))!!
            // A day later by the calendar, so a clock change can't cut an hour off.
            val end = java.util.Calendar.getInstance().apply { timeInMillis = DateUtils.isoDayToMillis(DateUtils.isoDay(maxOf(first, last)))!!; add(java.util.Calendar.DAY_OF_MONTH, 1) }.timeInMillis - 1
            return ReportPeriod(start, end, "${DateUtils.formatShortDate(start)} – ${DateUtils.formatShortDate(end)}")
        }
    }
}

/** [placeId] is an account or card. */
data class ReportFilter(val placeId: String? = null, val categoryId: String? = null) {
    val isEmpty: Boolean get() = placeId == null && categoryId == null
}

data class ReportRow(val label: String, val paise: Long?, val detail: String = "", val strong: Boolean = false)
data class ReportSection(val title: String, val rows: List<ReportRow>, val empty: String = "Nothing in this period.")

/** One statement. The screen, the PDF and the CSV all show exactly this. */
data class Statement(val title: String, val period: String, val headline: String, val headlinePaise: Long, val notes: List<String>, val sections: List<ReportSection>)

object StatementReports {
    /** [netWorth] comes from the same calculation as the Home and Insights figures. */
    fun build(kind: ReportKind, period: ReportPeriod, data: OpenFinanceBackupPayload, netWorth: NetWorthBreakdown, filter: ReportFilter = ReportFilter(), nowMillis: Long = System.currentTimeMillis()): Statement {
        val active = if (kind.usesFilters) filter else ReportFilter()
        val transactions = data.transactions.filter {
            (active.placeId == null || it.accountId == active.placeId || it.creditCardId == active.placeId) && (active.categoryId == null || it.categoryId == active.categoryId)
        }
        val place = active.placeId?.let { id -> data.accounts.firstOrNull { it.id == id }?.name ?: data.creditCards.firstOrNull { it.id == id }?.let { "${it.bankName} ${it.nickname}" } }
        val category = active.categoryId?.let { id -> data.categories.firstOrNull { it.id == id }?.name }
        val notes = buildList {
            if (!active.isEmpty) add("Only ${listOfNotNull(place, category).joinToString(", ")}.")
        }
        val today = "As of ${DateUtils.formatShortDate(nowMillis)}"
        return when (kind) {
            ReportKind.SUMMARY -> summary(period, transactions, data, notes)
            ReportKind.INCOME -> ledger(kind, period, transactions, data, notes, income = true)
            ReportKind.EXPENSES -> ledger(kind, period, transactions, data, notes, income = false)
            ReportKind.BUDGETS -> budgets(period, data, nowMillis)
            ReportKind.NET_WORTH -> Statement(
                kind.title, today, "Net worth", netWorth.netWorthPaise, listOf("Balances are today's. Past balances are not stored, so there is no statement for an earlier day."),
                listOf(
                    ReportSection("Assets", listOf(
                        "Bank and cash" to netWorth.liquidBankAndCashPaise, "Fixed deposits" to netWorth.fixedDepositsPaise, "EPF and PPF" to netWorth.epfAndPpfPaise,
                        "NPS, funds and stocks" to netWorth.npsAndMarketPaise, "Other investments" to netWorth.otherInvestmentsPaise, "Money lent" to netWorth.lentReceivablesPaise
                    ).filter { it.second != 0L }.map { ReportRow(it.first, it.second) } + ReportRow("Total assets", netWorth.totalAssetsPaise, strong = true)),
                    ReportSection("Liabilities", listOf("Credit cards" to netWorth.cardDebtPaise, "Loans" to netWorth.loanDebtPaise, "Money borrowed" to netWorth.borrowedPayablesPaise)
                        .filter { it.second != 0L }.map { ReportRow(it.first, it.second) } + ReportRow("Total liabilities", netWorth.totalLiabilitiesPaise, strong = true)),
                    ReportSection("Accounts", data.accounts.filter { !it.isDeleted && !it.isArchived }.map { ReportRow(it.name, AccountingEngine.computeAccountBalancePaise(it, data.transactions), it.institution) }, "No accounts.")
                )
            )
            ReportKind.DEBTS -> Statement(
                kind.title, today, "Total owed", netWorth.totalLiabilitiesPaise, emptyList(),
                listOf(
                    ReportSection("Credit cards", data.creditCards.filter { !it.isDeleted }.map { c ->
                        val owed = AccountingEngine.computeCreditCardSummary(c, data.transactions, nowMillis).currentOutstandingPaise
                        ReportRow("${c.bankName} ${c.nickname}".trim(), owed, if (c.creditLimitPaise > 0) "${owed.coerceAtLeast(0) * 100 / c.creditLimitPaise}% of ${MoneyFormatter.formatPaise(c.creditLimitPaise)} limit" else "")
                    }, "No cards."),
                    ReportSection("Loans", data.loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }.map {
                        ReportRow(it.name, LoanEmiCalculator.effectiveOutstandingPaise(it), "${it.tenureMonths - it.paidInstallments} of ${it.tenureMonths} EMIs left, ${MoneyFormatter.formatPaise(it.emiAmountPaise)} each")
                    }, "No running loans."),
                    ReportSection("Money borrowed", listOf(ReportRow("Total borrowed", netWorth.borrowedPayablesPaise)).filter { it.paise != 0L }, "Nothing borrowed.")
                )
            )
        }
    }

    private fun summary(period: ReportPeriod, transactions: List<TransactionEntity>, data: OpenFinanceBackupPayload, notes: List<String>): Statement {
        val r = ReportEngine.buildDateRangeReport(period.startMillis, period.endMillis, transactions, data.categories, data.transactionSplits)
        val months = months(period)
        val rate = if (r.incomePaise > 0) "${(r.netSavingsPaise * 100 / r.incomePaise).coerceIn(-100, 100)}% of income" else ""
        return Statement(
            ReportKind.SUMMARY.title, period.label, "Net savings", r.netSavingsPaise, notes + "Transfers between your own accounts, card bill payments and money lent or borrowed are not income or spending.",
            listOfNotNull(
                ReportSection("Cash flow", listOfNotNull(
                    ReportRow("Income", r.incomePaise),
                    ReportRow("Spending", r.expensePaise, if (r.refundPaise > 0) "after ${MoneyFormatter.formatPaise(r.refundPaise)} refunds" else ""),
                    ReportRow("Net savings", r.netSavingsPaise, rate, strong = true),
                    ReportRow("Transfers left out", r.transferPaise).takeIf { r.transferPaise > 0 }
                )),
                if (months.size > 1) ReportSection("Month by month", months.map { m ->
                    val (s, e) = DateUtils.monthBounds(m)
                    val f = ReportEngine.buildDateRangeReport(maxOf(s, period.startMillis), minOf(e, period.endMillis), transactions, data.categories)
                    ReportRow(DateUtils.formatMonthLabel(m), f.netSavingsPaise, "in ${MoneyFormatter.formatPaise(f.incomePaise)}, out ${MoneyFormatter.formatPaise(f.expensePaise)}")
                }) else null,
                ReportSection("Top spending categories", r.topCategories.map { ReportRow(it.categoryName, it.amountPaise, share(it.sharePercent.toLong())) }),
                ReportSection("Top payees", r.topMerchants.map { ReportRow(it.merchant, it.totalPaise, "${it.count} payment${if (it.count == 1) "" else "s"}") })
            )
        )
    }

    private fun share(percent: Long) = if (percent < 1) "under 1%" else "$percent%"

    private fun ledger(kind: ReportKind, period: ReportPeriod, transactions: List<TransactionEntity>, data: OpenFinanceBackupPayload, notes: List<String>, income: Boolean): Statement {
        val r = ReportEngine.buildDateRangeReport(period.startMillis, period.endMillis, transactions, data.categories, data.transactionSplits)
        val wanted = if (income) setOf("INCOME") else setOf("EXPENSE", "REFUND")
        val rows = r.transactions.filter { it.type in wanted && it.categoryId !in AccountingEngine.TRANSFER_ONLY_CATEGORIES }
        val names = data.categories.associate { it.id to it.name }
        val splits = data.transactionSplits.filter { !it.isDeleted }.groupBy { it.transactionId }
        val byCategory = if (income) rows.groupBy { it.categoryId }.mapValues { (_, t) -> t.sumOf { it.amountPaise } }
        else rows.flatMap { t -> if (t.type == "REFUND") listOf(t.categoryId to -t.amountPaise) else AccountingEngine.expenseAllocations(t, splits) }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val total = if (income) r.incomePaise else r.expensePaise
        return Statement(
            kind.title, period.label, if (income) "Total income" else "Total spending", total, notes,
            listOf(
                ReportSection("By category", byCategory.entries.filter { it.value != 0L }.sortedByDescending { it.value }.map { (id, p) -> ReportRow(names[id] ?: "Uncategorized", p, if (total > 0 && p > 0) share(p * 100 / total) else "") } +
                    ReportRow("Total", total, strong = true)),
                ReportSection("${rows.size} ${if (rows.size == 1) "entry" else "entries"}", rows.map {
                    ReportRow(it.merchant.ifBlank { names[it.categoryId] ?: "Entry" }, if (it.type == "REFUND") -it.amountPaise else it.amountPaise, listOfNotNull(DateUtils.formatShortDate(it.timestampMillis), names[it.categoryId], "Refund".takeIf { _ -> it.type == "REFUND" }).joinToString(" · "))
                })
            )
        )
    }

    private fun budgets(period: ReportPeriod, data: OpenFinanceBackupPayload, nowMillis: Long): Statement {
        val names = data.categories.associate { it.id to it.name }
        val live = data.transactions.filter { !it.isDeleted }
        val byMonth = months(period).mapNotNull { m ->
            data.budgets.filter { !it.isDeleted && it.monthKey == m }.takeIf { it.isNotEmpty() }?.map { it to BudgetEngine.evaluateBudget(it, live, data.transactionSplits, nowMillis) }?.let { m to it }
        }
        val all = byMonth.flatMap { it.second }
        return Statement(
            ReportKind.BUDGETS.title, period.label, "Left in budgets", all.sumOf { it.second.remainingPaise },
            if (byMonth.isEmpty()) listOf("No budgets were set in this period.") else listOf("${all.count { it.second.isOverspent }} of ${all.size} budgets went over."),
            byMonth.map { (m, rows) ->
                ReportSection(DateUtils.formatMonthLabel(m), rows.map { (b, e) ->
                    ReportRow(b.name.ifBlank { names[b.categoryId] ?: "Budget" }, e.actualSpentPaise, "${e.consumedPercent}% of ${MoneyFormatter.formatPaise(e.effectiveLimitPaise)}" + if (e.isOverspent) ", over by ${MoneyFormatter.formatPaise(-e.remainingPaise)}" else "")
                })
            }
        )
    }

    fun months(period: ReportPeriod): List<String> {
        val last = DateUtils.monthKeyFromMillis(period.endMillis)
        return generateSequence(DateUtils.monthKeyFromMillis(period.startMillis)) { DateUtils.shiftMonthKey(it, 1) }.takeWhile { it <= last }.toList()
    }

    /** Categories worth offering as a filter for [kind]. */
    fun categoryTypes(kind: ReportKind): Set<String> = when (kind) {
        ReportKind.INCOME -> setOf(CategoryType.INCOME.name)
        ReportKind.EXPENSES -> setOf(CategoryType.EXPENSE.name)
        else -> CategoryType.entries.map { it.name }.toSet()
    }

    fun csv(s: Statement): String = Csv.table(
        listOf("Section", "Item", "AmountINR", "Detail"),
        listOf(listOf(s.title, s.period, "", ""), listOf(s.headline, "", Csv.money(s.headlinePaise), "")) + s.notes.map { listOf("Note", it, "", "") } +
            s.sections.flatMap { sec -> sec.rows.map { listOf(sec.title, it.label, it.paise?.let(Csv::money).orEmpty(), it.detail) } }
    )
}
