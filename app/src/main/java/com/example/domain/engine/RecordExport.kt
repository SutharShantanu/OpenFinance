package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.OpenFinanceBackupPayload
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Csv {
    /** Exact rupees with two decimals, from paise. */
    fun money(paise: Long): String = BigDecimal.valueOf(paise, 2).toPlainString()

    /**
     * Quotes a cell where needed. Text starting with = + - or @ gets a leading apostrophe: a payee name comes from
     * outside, and a spreadsheet would run it as a formula.
     */
    fun cell(value: String): String {
        val number = value.toBigDecimalOrNull() != null
        val safe = if (!number && value.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun table(header: List<String>, rows: List<List<String>>): String = buildString {
        (listOf(header) + rows).forEach { row -> append(row.joinToString(",", transform = ::cell)); append("\r\n") }
    }
}

/** Kinds of records that can be exported on their own. */
enum class ExportKind(val title: String, val file: String) {
    TRANSACTIONS("Transactions", "transactions"), ACCOUNTS("Accounts", "accounts"), CARDS("Credit cards", "credit_cards"), LOANS("Loans and EMIs", "loans"), BUDGETS("Budgets", "budgets"),
    GOALS("Savings goals", "goals"), BILLS("Bills and subscriptions", "bills"), SALARY("Salary and payslips", "salary"), EPF("EPF and EPS", "epf"), INCOME("Income sources", "income_sources"),
    INVESTMENTS("Investments", "investments"), IOUS("Money lent and borrowed", "ious")
}

object RecordExport {
    private fun day(millis: Long) = DateUtils.isoDay(millis)

    /** Deleted records are left out everywhere: these files are for reading, not for restoring. */
    fun rows(kind: ExportKind, d: OpenFinanceBackupPayload, period: ReportPeriod? = null, transfers: Boolean = true): Pair<List<String>, List<List<String>>> {
        val m = Csv::money
        val categories = d.categories.associate { it.id to it.name }
        val accounts = d.accounts.associate { it.id to it.name }
        return when (kind) {
            ExportKind.TRANSACTIONS -> {
                val cards = d.creditCards.associate { it.id to "${it.bankName} ${it.lastFourDigits}" }
                val time = SimpleDateFormat("HH:mm", Locale.ROOT)
                listOf("Date", "Time", "Type", "AmountINR", "Account", "ToAccount", "Card", "Category", "Merchant", "PaymentMethod", "Status", "Source", "Tags", "Notes") to
                    d.transactions.filter { !it.isDeleted && (period == null || it.timestampMillis in period.startMillis..period.endMillis) && (transfers || it.type != "TRANSFER") }.sortedByDescending { it.timestampMillis }.map {
                        listOf(day(it.timestampMillis), time.format(Date(it.timestampMillis)), it.type, m(it.amountPaise), accounts[it.accountId].orEmpty(), accounts[it.destinationAccountId].orEmpty(), cards[it.creditCardId].orEmpty(),
                            categories[it.categoryId].orEmpty(), it.merchant, it.paymentMethod, it.status, it.source, it.tagsCsv, it.notes)
                    }
            }
            ExportKind.ACCOUNTS -> listOf("Name", "Type", "Bank", "LastFour", "BalanceINR", "Archived") to d.accounts.filter { !it.isDeleted }.map {
                listOf(it.name, it.type, it.institution, it.lastFourDigits, m(AccountingEngine.computeAccountBalancePaise(it, d.transactions)), "${it.isArchived}")
            }
            ExportKind.CARDS -> listOf("Bank", "Name", "LastFour", "LimitINR", "OutstandingINR", "StatementINR", "MinimumDueINR", "BillingDay", "DueDay") to d.creditCards.filter { !it.isDeleted }.map {
                listOf(it.bankName, it.nickname, it.lastFourDigits, m(it.creditLimitPaise), m(AccountingEngine.computeCreditCardSummary(it, d.transactions).currentOutstandingPaise), m(it.statementBalancePaise), m(it.minimumDuePaise), "${it.billingDayOfMonth}", "${it.dueDayOfMonth}")
            }
            ExportKind.LOANS -> listOf("Name", "EmiINR", "OutstandingINR", "PaidEmis", "TotalEmis") to d.loans.filter { !it.isDeleted }.map {
                listOf(it.name, m(it.emiAmountPaise), m(LoanEmiCalculator.effectiveOutstandingPaise(it)), "${it.paidInstallments}", "${it.tenureMonths}")
            }
            ExportKind.BUDGETS -> listOf("Month", "Name", "Category", "LimitINR", "CarriedINR", "SpentINR") to d.budgets.filter { !it.isDeleted }.sortedByDescending { it.monthKey }.let { all ->
                val live = d.transactions.filter { !it.isDeleted }
                all.map { listOf(it.monthKey, it.name, categories[it.categoryId].orEmpty(), m(it.limitPaise), m(it.rolloverCarriedPaise), m(BudgetEngine.evaluateBudget(it, live, d.transactionSplits).actualSpentPaise)) }
            }
            ExportKind.GOALS -> listOf("Name", "TargetINR", "SavedINR", "Completed") to d.savingsGoals.filter { !it.isDeleted }.map { listOf(it.name, m(it.targetAmountPaise), m(it.savedAmountPaise), "${it.isCompleted}") }
            ExportKind.BILLS -> listOf("Title", "AmountINR", "Frequency", "NextDue", "Category") to d.recurringPayments.filter { !it.isDeleted }.map { listOf(it.title, m(it.amountPaise), it.frequency, day(it.nextDueDateMillis), categories[it.categoryId].orEmpty()) }
            ExportKind.SALARY -> listOf("Kind", "Employer", "MonthOrStart", "GrossINR", "DeductionsINR", "NetINR") to
                (d.salaryRecords.filter { !it.isDeleted }.map { listOf("Salary setup", it.employerName, day(it.effectiveDateMillis), m(it.monthlyGrossPaise), m(it.deductionsPaise), m(it.actualInHandPaise)) } +
                    d.payslipRecords.filter { !it.isDeleted }.sortedByDescending { it.monthKey }.map { listOf("Payslip", it.employerName, it.monthKey, it.grossPaise?.let(m).orEmpty(), it.totalDeductionsPaise?.let(m).orEmpty(), it.netPaise?.let(m).orEmpty()) })
            ExportKind.EPF -> listOf("Month", "EmployeeEpfINR", "EmployerEpfINR", "EpsINR") to d.epfContributions.filter { !it.isDeleted }.sortedByDescending { it.monthKey }.map { listOf(it.monthKey, m(it.employeeEpfPaise), m(it.employerEpfPaise), m(it.epsPaise)) }
            ExportKind.INCOME -> listOf("Name", "ExpectedINR") to d.incomeSources.filter { !it.isDeleted }.map { listOf(it.name, m(it.expectedAmountPaise)) }
            ExportKind.INVESTMENTS -> listOf("Name", "Kind", "Institution", "InvestedINR", "RecordedValueINR") to d.investments.filter { !it.isDeleted }.map { listOf(it.name, it.kind, it.institution, m(it.principalPaise), m(it.currentValuePaise)) }
            ExportKind.IOUS -> listOf("Person", "Direction", "AmountINR", "SettledINR") to d.personDebts.filter { !it.isDeleted }.map { listOf(it.personName, it.direction, m(it.amountPaise), m(it.settledPaise)) }
        }
    }
}
