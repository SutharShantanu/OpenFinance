package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity

enum class OpportunityKind(val label: String) {
    BUDGET("Spending control"), UNUSUAL("Unusual spending"), CARD("Card usage"), LOAN("Debt payoff"), CASH("Cash buffer"), PAYSLIP("Record completeness")
}

/** Something in the user's own records worth a look. [figure] is the number behind it, [why] how it was worked out. */
data class Opportunity(val kind: OpportunityKind, val title: String, val figure: String, val why: String)

/**
 * Observations from records the user already has. It repeats what the other engines work out and never suggests
 * a product: OpenFinance doesn't know enough about anyone to give financial advice.
 */
object OpportunityEngine {
    const val CARD_USAGE_PERCENT = 30
    const val LOW_CASH_MONTHS = 3

    fun find(
        monthKey: String,
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        splits: List<TransactionSplitEntity>,
        budgets: List<BudgetEntity>,
        salaries: List<SalaryRecordEntity>,
        payslips: List<PayslipRecordEntity>,
        unusual: List<UnusualSpendingAlert>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Opportunity> {
        fun rupees(paise: Long) = MoneyFormatter.formatPaise(paise)
        val live = transactions.filter { !it.isDeleted }
        val flow = AccountingEngine.computeMonthlyCashFlow(monthKey, live)
        // Whole months before this one, so a half-finished month doesn't make spending look low.
        val spent = (1..3).map { AccountingEngine.computeMonthlyCashFlow(DateUtils.shiftMonthKey(monthKey, -it), live).expensePaise }.filter { it > 0 }
        val typical = if (spent.isEmpty()) 0L else spent.sum() / spent.size
        val cash = accounts.filter { !it.isDeleted && !it.isArchived && it.type in LIQUID }.sumOf { AccountingEngine.computeAccountBalancePaise(it, live) }

        return buildList {
            budgets.filter { !it.isDeleted && it.monthKey == monthKey }.map { it to BudgetEngine.evaluateBudget(it, live, splits, nowMillis) }.filter { it.second.isOverspent }
                .sortedBy { it.second.remainingPaise }.forEach { (b, e) ->
                    add(Opportunity(OpportunityKind.BUDGET, "${b.name} is over its budget", "+${rupees(-e.remainingPaise)}", "Spent ${rupees(e.actualSpentPaise)} of ${rupees(e.effectiveLimitPaise)} in ${DateUtils.formatMonthLabel(monthKey)}."))
                }
            unusual.sortedByDescending { it.excessPaise }.take(3).forEach {
                add(Opportunity(OpportunityKind.UNUSUAL, "${it.label} is higher than usual", "+${rupees(it.excessPaise)}", "${rupees(it.currentPaise)} this month against a recent average of ${rupees(it.baselineAvgPaise)}."))
            }
            cards.filter { !it.isDeleted && it.creditLimitPaise > 0 }.forEach { c ->
                val s = AccountingEngine.computeCreditCardSummary(c, live, nowMillis)
                if (s.utilizationPercent > CARD_USAGE_PERCENT) add(Opportunity(OpportunityKind.CARD, "${c.bankName} ${c.nickname}".trim() + " uses ${s.utilizationPercent}% of its limit", rupees(s.currentOutstandingPaise),
                    "Above the common $CARD_USAGE_PERCENT% mark. The limit is ${rupees(c.creditLimitPaise)}."))
            }
            loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }.forEach { l ->
                val left = LoanEmiCalculator.effectiveOutstandingPaise(l)
                val interest = LoanEmiCalculator.totalInterestRemainingPaise(l)
                // Only when this month's own surplus covers it and a usual three months of spending stay in the bank.
                if (left in 1..flow.savingsPaise && interest > 0 && typical > 0 && cash - left >= typical * LOW_CASH_MONTHS)
                    add(Opportunity(OpportunityKind.LOAN, "This month's surplus covers ${l.name}", "${rupees(interest)} interest left", "${rupees(left)} is still owed over ${l.tenureMonths - l.paidInstallments} EMIs. Ask the lender about closing charges first."))
            }
            if (typical > 0 && cash < typical * LOW_CASH_MONTHS) {
                val tenths = (cash.coerceAtLeast(0) * 10 / typical)
                add(Opportunity(OpportunityKind.CASH, "Cash covers less than $LOW_CASH_MONTHS months of spending", "${tenths / 10}.${tenths % 10} months", "${rupees(cash)} in bank and cash, against ${rupees(typical)} spent in a usual month."))
            }
            val schedule = PaySchedule(salaries)
            val year = FinancialYear.ofMonth(monthKey)
            val paid = live.filter { it.type == "INCOME" && it.categoryId == "cat_salary" }.map { schedule.workedMonth(it.timestampMillis) }.distinct()
            // Someone who never saved a payslip is not missing one.
            val have = payslips.filter { !it.isDeleted }.map { it.monthKey }.toSet()
            val missing = if (have.isEmpty()) emptyList() else paid.filter { it !in have && FinancialYear.ofMonth(it) == year }.sorted()
            if (missing.isNotEmpty()) add(Opportunity(OpportunityKind.PAYSLIP, if (missing.size == 1) "The ${DateUtils.formatMonthLabel(missing.single())} payslip is missing" else "${missing.size} payslips are missing",
                if (missing.size == 1) "1 file" else "${missing.size} files", "Salary was credited for ${missing.joinToString { DateUtils.formatMonthLabel(it) }}, but no payslip is saved."))
        }
    }

    private val LIQUID = setOf(AccountType.SAVINGS.name, AccountType.CURRENT.name, AccountType.CASH.name, AccountType.DIGITAL_WALLET.name)
}
