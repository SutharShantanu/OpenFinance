package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.repository.DemoDataSeeder
import com.example.platform.detection.EpfoSms
import com.example.platform.drive.SalarySlips
import com.example.ui.screens.salary.SalaryMonth
import com.example.ui.screens.salary.confirmationOf
import com.example.ui.screens.salary.editable
import com.example.ui.screens.salary.explain
import com.example.ui.screens.salary.maskedUan
import com.example.ui.screens.salary.salaryCreditCandidates
import com.example.ui.screens.salary.salaryMonths
import com.example.ui.screens.salary.withComponents
import com.example.ui.screens.salary.withMonthlyFigures
import com.example.ui.screens.salary.yearTotals
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialYearAndPfTest {
    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis
    private fun income(id: String, paise: Long, at: Long, category: String? = "cat_salary") =
        TransactionEntity(id = id, amountPaise = paise, type = TransactionType.INCOME.name, timestampMillis = at, categoryId = category, accountId = "a", merchant = id)

    @Test
    fun `financial year runs April to March in every time zone`() {
        val saved = TimeZone.getDefault()
        try {
            listOf("Asia/Kolkata", "UTC", "America/Los_Angeles").forEach { zone ->
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                assertEquals(zone, 2025, FinancialYear.ofMillis(at(2026, 3, 31, 23, 59)).startYear)
                assertEquals(zone, 2026, FinancialYear.ofMillis(at(2026, 4, 1, 0, 0)).startYear)
                assertEquals(zone, 2026, FinancialYear.ofMillis(at(2027, 1, 1, 0, 0)).startYear)
                assertEquals("leap day", 2023, FinancialYear.ofMillis(at(2024, 2, 29, 23, 59)).startYear)
            }
        } finally {
            TimeZone.setDefault(saved)
        }
        val fy = FinancialYear(2026)
        assertEquals("FY 2026–27", fy.label)
        assertEquals("FY 2099–00", FinancialYear(2099).label)
        assertEquals(12, fy.monthKeys.size)
        assertEquals("2026-04" to "2027-03", fy.monthKeys.first() to fy.monthKeys.last())
        assertTrue("2027-03" in fy); assertFalse("2027-04" in fy); assertFalse("2026-03" in fy)
        assertNull(FinancialYear.ofMonth("2026-13")); assertNull(FinancialYear.ofMonth("bad"))
        assertEquals(listOf(2026, 2025, 2019), FinancialYear.available(listOf("2026-03", "2020-01", "oops"), at(2026, 12, 31)).map { it.startYear })
    }

    @Test
    fun `every record lands in exactly one financial year`() {
        val txs = listOf(income("mar", 100, at(2026, 3, 31, 23, 59)), income("apr", 200, at(2026, 4, 1, 0, 0)), income("rent", 50, at(2027, 3, 31), "cat_other_income"), income("next", 7, at(2027, 4, 1)))
        val epf = listOf("2026-03" to 1L, "2026-04" to 10L, "2027-03" to 100L).map { (m, p) -> EpfContributionEntity(monthKey = m, employeeEpfPaise = p, employerEpfPaise = p * 2, epsPaise = p * 3) }
        val slips = listOf(PayslipRecordEntity(monthKey = "2026-03", grossPaise = 5), PayslipRecordEntity(monthKey = "2026-04", grossPaise = 9))
        val entries = listOf(IncomeEntryEntity(sourceId = "s", periodKey = "2027-02", expectedAmountPaise = 40, expectedDateMillis = 1))
        fun year(y: Int) = AnnualIncomeSummaryEngine.buildFinancialYearSummary(FinancialYear(y), txs, slips, entries, epf)
        val y26 = year(2026)
        assertEquals(250L, y26.totalCashReceivedPaise)
        assertEquals(200L, y26.totalNetSalaryReceivedPaise)
        assertEquals(50L, y26.totalOtherIncomePaise)
        assertEquals("expected income is kept apart", 40L, y26.totalExpectedPendingPaise)
        assertEquals(9L, y26.totalGrossSalaryPaise)
        assertEquals(Triple(110L, 220L, 330L), Triple(y26.totalEmployeeEpfPaise, y26.totalEmployerEpfPaise, y26.totalEpsPaise))
        assertEquals(100L, y26.priorYearCashReceivedPaise)
        assertEquals(txs.sumOf { it.amountPaise }, (2025..2027).sumOf { year(it).totalCashReceivedPaise })
        assertNull("no earlier year is made up", year(2025).priorYearCashReceivedPaise)
    }

    @Test
    fun `missing EPF months start at the first record and stop before this month`() {
        val rows = listOf("2026-06", "2026-08").map { EpfContributionEntity(monthKey = it, employeeEpfPaise = 1) }
        assertEquals(listOf("2026-07", "2026-09", "2026-10", "2026-11"), EpfEpsEngine.summarizeFinancialYear(FinancialYear(2026), rows, "2026-12").missingMonths)
        assertTrue(EpfEpsEngine.summarizeFinancialYear(FinancialYear(2025), rows, "2026-12").missingMonths.isEmpty())
        assertTrue(EpfEpsEngine.summarizeFinancialYear(FinancialYear(2026), emptyList(), "2026-12").missingMonths.isEmpty())
    }

    @Test
    fun `opening balance is a starting point, never a contribution`() {
        val rows = listOf("2026-02", "2026-03", "2026-04", "2026-05").map { EpfContributionEntity(monthKey = it, employeeEpfPaise = 720_050, employerEpfPaise = 595_000, epsPaise = 125_000) }
        val account = PfAccountEntity(openingBalancePaise = 72_260_075, openingBalanceDate = "2026-04-01")
        val withdrawals = listOf(income("old", 999, at(2026, 3, 31, 23), "cat_pf"), income("new", 1_000, at(2026, 4, 1, 0), "cat_pf"))
        val b = EpfEpsEngine.pfBalance(account, rows, withdrawals)!!
        assertEquals(72_260_075L + 2 * (720_050 + 595_000) - 1_000, b.totalPaise)
        assertEquals("earlier months are reported, not lost and not added", listOf("2026-02", "2026-03"), b.monthsInsideOpening)
        val year = EpfEpsEngine.summarizeFinancialYear(FinancialYear(2026), rows, "2026-06")
        assertEquals("not in contributions", 1_440_100L, year.totalEmployeeEpfPaise)
        assertNull(EpfEpsEngine.pfBalance(PfAccountEntity(), rows, emptyList()))
        assertNull(EpfEpsEngine.pfBalance(null, rows, emptyList()))
    }

    @Test
    fun `PF details are checked and the UAN never shows`() {
        fun errors(a: PfAccountEntity) = EpfEpsEngine.validatePfAccount(a, todayIso = "2026-12-31").size
        assertEquals(0, errors(PfAccountEntity()))
        assertEquals(0, errors(PfAccountEntity(uanLastFour = "0042", openingBalancePaise = 0, openingBalanceDate = "2026-04-01")))
        listOf("42", "00421", "00a2", "१२३४", "").forEach { assertEquals(it, 1, errors(PfAccountEntity(uanLastFour = it))) }
        assertTrue(errors(PfAccountEntity(openingBalancePaise = -1, openingBalanceDate = "2026-04-01")) > 0)
        assertTrue(errors(PfAccountEntity(openingBalancePaise = 1)) > 0)
        assertTrue(errors(PfAccountEntity(openingBalancePaise = 1, openingBalanceDate = "2026-02-30")) > 0)
        assertTrue(errors(PfAccountEntity(openingBalancePaise = 1, openingBalanceDate = "2027-01-01")) > 0)
        assertFalse(PfAccountEntity(uanLastFour = "7391").toString().contains("7391"))
        assertFalse(maskedUan("7391").contains("73"))
        assertEquals("Not added", maskedUan(null))
    }

    @Test
    fun `every income type has a real income category`() {
        val categories = DemoDataSeeder.defaultCategories().associateBy { it.id }
        IncomeSourceKind.entries.forEach { assertEquals(it.name, "INCOME", categories[it.defaultCategoryId]?.type) }
        assertEquals(categories.size, DemoDataSeeder.defaultCategories().map { it.name.lowercase() }.distinct().size)
    }

    @Test
    fun `paise survive reading and editing`() {
        listOf(1L, 99L, 100L, 115L, 5_432_150L, 12_345_678_905L).forEach {
            assertEquals(it, com.example.core.util.MoneyFormatter.parseNonNegativeRupeesToPaise(editable(it)))
        }
        val slip = SalarySlips.parse("f", "Dec 2026.pdf", "Gross Earnings 1,54,200.29\nProvident Fund 7,200.58\nNet Pay 1,28,000.07")!!
        assertEquals(Triple(15_420_029L, 720_058L, 12_800_007L), Triple(slip.grossPaise, slip.pfPaise, slip.netPaise))
        assertEquals(1_440_029L, EpfoSms.parse(listOf("Contribution of Rs. 14,400.29 for due month 112026 has been received" to 1L)).contributions.single().amountPaise)
    }

    private val record = SalaryRecordEntity(
        id = "r", employerName = "Acme", designation = "Dev", effectiveDateMillis = at(2026, 1, 1), monthlyGrossPaise = 13_600_000, fixedCompensationPaise = 148_000_000,
        variableCompensationPaise = 15_200_000, annualCtcPaise = 163_200_000, actualInHandPaise = 11_250_050, deductionsPaise = 1_450_000, pfContributionPaise = 900_000
    )

    @Test
    fun `editing one salary figure keeps the stored yearly ones`() {
        val same = record.withMonthlyFigures(13_600_000, 15_200_000, 900_000, 0, 0, 1_500_000, 11_250_050)
        assertEquals(record.annualCtcPaise to record.fixedCompensationPaise, same.annualCtcPaise to same.fixedCompensationPaise)
        assertEquals(1_500_000L, same.deductionsPaise)
        assertEquals("a new gross gives a new CTC", 14_000_000L * 12 + 15_200_000, record.withMonthlyFigures(14_000_000, 15_200_000, 900_000, 0, 0, 0, null).annualCtcPaise)
    }

    @Test
    fun `one-time pay never becomes monthly`() {
        val parts = listOf(
            SalaryComponent(name = "Basic", kind = SalaryComponentKind.BASIC, amountPaise = 6_000_050),
            SalaryComponent(name = "Variable", kind = SalaryComponentKind.VARIABLE_PAY, amountPaise = 1_200_000, isFixed = false, period = SalaryComponentPeriod.ANNUAL),
            SalaryComponent(name = "Joining", kind = SalaryComponentKind.BONUS, amountPaise = 50_000_000, isRecurring = false, period = SalaryComponentPeriod.ONE_TIME),
            SalaryComponent(name = "EPF", kind = SalaryComponentKind.EMPLOYEE_EPF, amountPaise = 720_000),
            SalaryComponent(name = "Employer EPF", kind = SalaryComponentKind.EMPLOYER_EPF, amountPaise = 595_000),
            SalaryComponent(name = "EPS", kind = SalaryComponentKind.EPS, amountPaise = 125_000)
        )
        val r = record.withComponents(parts, null)
        assertEquals(6_100_050L, r.monthlyGrossPaise)
        assertEquals(6_000_050L * 12, r.fixedCompensationPaise)
        assertEquals(1_200_000L, r.variableCompensationPaise)
        assertEquals(5_380_050L, r.actualInHandPaise)
        assertEquals(Triple(720_000L, 595_000L, 125_000L), Triple(r.employeeEpfPaise, r.employerEpfPaise, r.epsPaise))
        assertEquals(parts, SalaryEngine.decodeComponents(r.componentsJson))
        assertEquals(1L, record.withComponents(parts, 1L).actualInHandPaise)
    }

    private fun month(slipNet: Long?, credits: List<TransactionEntity>, slip: PayslipRecordEntity? = slipNet?.let { PayslipRecordEntity(monthKey = "2026-11", grossPaise = it + 100, netPaise = it, employeeEpfPaise = 5) }): SalaryMonth {
        val rec = SalaryReconciliationEngine.reconcilePeriod("2026-11", null, null, 1_000L, slip?.grossPaise, null, slipNet, credits)
        return salaryMonths(listOf(rec), listOfNotNull(slip), emptyList(), listOf(record), credits).single()
    }

    @Test
    fun `accepting a difference holds only while the figures stay the same`() {
        val credit = income("c", 990, at(2026, 12, 3))
        val open = month(1_000, listOf(credit))
        assertTrue(open.needsReview)
        assertTrue(explain(open, false).contains("₹0.10 less"))
        val accepted = open.slip!!.copy(reconciliationStatus = confirmationOf(open.rec))
        assertTrue(month(1_000, listOf(credit), accepted).confirmed)
        assertFalse(month(1_000, listOf(credit.copy(amountPaise = 980)), accepted).confirmed)
        assertEquals("hidden amounts stay hidden", false, explain(open, true).contains("0.10"))
    }

    @Test
    fun `a payslip without EPF does not borrow it from the salary setup`() {
        val bare = PayslipRecordEntity(monthKey = "2026-11", grossPaise = 2_000, netPaise = 1_000)
        assertNull(month(1_000, emptyList(), bare).employeeEpfPaise)
        assertEquals(900_000L, month(null, emptyList()).employeeEpfPaise)
    }

    @Test
    fun `suggested credits are near, similar and not counted yet`() {
        val m = month(100_000, emptyList())
        val due = SalaryReconciliationEngine.expectedPayDateMillis("2026-11", 3)!!
        val good = income("good", 99_000, due, null)
        val others = listOf(income("far", 99_000, due + 40 * 86_400_000L, null), income("small", 10_000, due, null), income("filed", 100_000, due), good.copy(id = "used"), good.copy(id = "gone", isDeleted = true))
        assertEquals(listOf("good"), salaryCreditCandidates(m, others + good, setOf("used")).map { it.id })
    }

    @Test
    fun `year totals add payslips and credits without counting a month twice`() {
        val m = month(1_000, listOf(income("c", 1_000, at(2026, 12, 3))))
        val t = yearTotals(FinancialYear(2026), listOf(m))
        assertEquals(1_000L, t.net); assertEquals(1_100L, t.gross); assertEquals(100L, t.deductions); assertEquals(1 to 1, t.slips to t.months)
        assertEquals(0, yearTotals(FinancialYear(2025), listOf(m)).months)
        assertEquals("2026-12-03", DateUtils.isoDay(at(2026, 12, 3, 0)))
    }
}
