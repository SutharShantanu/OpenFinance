package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.OpenFinanceBackupPayload
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.repository.DemoDataSeeder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementReportsTest {
    private val categories = DemoDataSeeder.defaultCategories()
    private val food = categories.first { it.name.startsWith("Food") }.id
    private val travel = categories.first { it.type == "EXPENSE" && it.id != food }.id
    private fun at(day: String, hour: Int = 12) = DateUtils.isoDayToMillis(day)!! + hour * 3_600_000L
    private fun tx(id: String, day: String, type: String, paise: Long, category: String? = null, account: String? = "a", hour: Int = 12) =
        TransactionEntity(id = id, amountPaise = paise, type = type, timestampMillis = at(day, hour), accountId = account, categoryId = category, merchant = "M$id")

    private val data = OpenFinanceBackupPayload(
        accounts = listOf(AccountEntity(id = "a", name = "Main"), AccountEntity(id = "b", name = "Other")), categories = categories,
        transactions = listOf(
            tx("1", "2026-12-01", "INCOME", 100_000_33L, "cat_salary", hour = 0), tx("2", "2026-12-05", "EXPENSE", 640_10L, food), tx("3", "2026-12-06", "REFUND", 40_10L, food),
            tx("4", "2026-12-07", "TRANSFER", 5_000_00L), tx("5", "2026-12-08", "EXPENSE", 9_000_00L, "cat_lent"), tx("6", "2026-12-31", "EXPENSE", 1_000_00L, travel, "b", hour = 23),
            tx("7", "2026-11-30", "EXPENSE", 77_00L, food), tx("8", "2026-12-09", "EXPENSE", 1L, food).copy(isDeleted = true), tx("9", "2026-12-10", "EXPENSE", 300_00L, food)
        ),
        transactionSplits = listOf(TransactionSplitEntity(id = "s1", transactionId = "9", categoryId = food, amountPaise = 100_00L), TransactionSplitEntity(id = "s2", transactionId = "9", categoryId = travel, amountPaise = 200_00L)),
        budgets = listOf(BudgetEntity(id = "g", name = "Food", categoryId = food, monthKey = "2026-12", limitPaise = 500_00L))
    )
    private val worth = InvestmentEngine.computeNetWorthBreakdown(data.accounts, emptyList(), emptyList(), data.transactions, emptyList(), emptyList())
    private fun report(kind: ReportKind, period: ReportPeriod = ReportPeriod.month("2026-12"), filter: ReportFilter = ReportFilter()) = StatementReports.build(kind, period, data, worth, filter, at("2026-12-31", 20))
    private fun Statement.row(label: String) = sections.flatMap { it.rows }.first { it.label == label }.paise

    @Test
    fun `a month's report matches the monthly cash flow used everywhere else`() {
        val flow = AccountingEngine.computeMonthlyCashFlow("2026-12", data.transactions)
        val s = report(ReportKind.SUMMARY)
        assertEquals(flow.incomePaise, s.row("Income"))
        assertEquals(flow.expensePaise, s.row("Spending"))
        assertEquals(flow.savingsPaise, s.headlinePaise)
        assertEquals(5_000_00L, s.row("Transfers left out"))
    }

    @Test
    fun `the expense ledger adds up, with refunds and splits in their categories`() {
        val s = report(ReportKind.EXPENSES)
        val (byCategory, entries) = s.sections.map { it.rows }
        assertEquals(s.headlinePaise, byCategory.filter { !it.strong }.sumOf { it.paise!! })
        assertEquals(s.headlinePaise, entries.sumOf { it.paise!! })
        assertEquals(700_00L, byCategory.first { it.label.startsWith("Food") }.paise)
        assertTrue("lent money is not spending", entries.none { it.label == "M5" })
    }

    @Test
    fun `custom dates include both days in full and filters narrow the figures`() {
        val one = ReportPeriod.days(at("2026-12-31", 15), at("2026-12-01", 9))
        assertEquals(report(ReportKind.SUMMARY).headlinePaise, report(ReportKind.SUMMARY, one).headlinePaise)
        assertEquals(1_000_00L, report(ReportKind.EXPENSES, ReportPeriod.days(at("2026-12-31"), at("2026-12-31"))).headlinePaise)
        assertEquals(1_000_00L, report(ReportKind.EXPENSES, filter = ReportFilter(placeId = "b")).headlinePaise)
        assertEquals(900_00L, report(ReportKind.EXPENSES, filter = ReportFilter(categoryId = food)).headlinePaise)
        val fy = report(ReportKind.SUMMARY, ReportPeriod.year(FinancialYear(2026)))
        assertEquals(12, fy.sections.first { it.title == "Month by month" }.rows.size)
        assertEquals(fy.headlinePaise, fy.sections.first { it.title == "Month by month" }.rows.sumOf { it.paise!! })
    }

    @Test
    fun `budgets and net worth agree with their own engines`() {
        val spent = BudgetEngine.evaluateBudget(data.budgets.single(), data.transactions, data.transactionSplits)
        assertEquals(spent.remainingPaise, report(ReportKind.BUDGETS).headlinePaise)
        assertEquals(worth.netWorthPaise, report(ReportKind.NET_WORTH).headlinePaise)
        assertEquals(worth.totalLiabilitiesPaise, report(ReportKind.DEBTS).headlinePaise)
    }

    @Test
    fun `cells can't run as formulas and money keeps every paisa`() {
        assertEquals("'=1+1", Csv.cell("=1+1"))
        assertEquals("\"'@SUM(A1,A2)\"", Csv.cell("@SUM(A1,A2)"))
        assertEquals("-5.10", Csv.cell("-5.10"))
        assertEquals("-0.05", Csv.money(-5)); assertEquals("100000.33", Csv.money(100_000_33L))
    }

    @Test
    fun `exported transactions can be read back unchanged`() {
        val odd = data.copy(transactions = listOf(tx("x", "2026-12-05", "EXPENSE", 640_10L, food, hour = 9).copy(merchant = "=HYPERLINK(\"x\"), Café", notes = "two\nlines")))
        val (header, rows) = RecordExport.rows(ExportKind.TRANSACTIONS, odd)
        val file = CsvStatementEngine.read("\uFEFF" + Csv.table(header, rows))!!
        val back = CsvStatementEngine.rows(file, CsvStatementEngine.guess(file)).single()
        assertEquals("=HYPERLINK(\"x\"), Café", back.merchant)
        assertEquals(at("2026-12-05", 9), back.timestampMillis)
        assertEquals(640_10L, back.paise); assertFalse(back.moneyIn)
        assertEquals(1, RecordExport.rows(ExportKind.TRANSACTIONS, data, ReportPeriod.month("2026-11")).second.size)
        ExportKind.entries.forEach { k -> RecordExport.rows(k, data).let { (h, r) -> assertTrue(k.name, r.all { it.size == h.size }) } }
    }
}
