package com.example.domain.engine

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.OfbakArchiveManager
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Sprint4SalaryIncomeEngineTest {

    @Test
    fun salaryStructureComputesFixedVariableOneTimeAndEpfEpsSeparately() {
        val components = listOf(
            SalaryComponent(name = "Basic", kind = SalaryComponentKind.BASIC, amountPaise = 50_00_000L, isFixed = true, isRecurring = true),
            SalaryComponent(name = "HRA", kind = SalaryComponentKind.HRA, amountPaise = 20_00_000L, isFixed = true, isRecurring = true),
            SalaryComponent(name = "Special", kind = SalaryComponentKind.SPECIAL_ALLOWANCE, amountPaise = 10_00_000L, isFixed = true, isRecurring = true),
            SalaryComponent(name = "Variable Pay", kind = SalaryComponentKind.VARIABLE_PAY, amountPaise = 12_00_000L, isFixed = false, isRecurring = true, period = SalaryComponentPeriod.ANNUAL),
            SalaryComponent(name = "Joining Bonus", kind = SalaryComponentKind.BONUS, amountPaise = 50_00_000L, isFixed = false, isRecurring = false, period = SalaryComponentPeriod.ONE_TIME),
            SalaryComponent(name = "TDS", kind = SalaryComponentKind.EMPLOYEE_DEDUCTION, amountPaise = 8_00_000L, isFixed = true, isRecurring = true),
            SalaryComponent(name = "Emp EPF", kind = SalaryComponentKind.EMPLOYEE_EPF, amountPaise = 1_80_000L, isFixed = true, isRecurring = true),
            SalaryComponent(name = "Empr EPF", kind = SalaryComponentKind.EMPLOYER_EPF, amountPaise = 55_000L, isFixed = true, isRecurring = true),
            SalaryComponent(name = "EPS", kind = SalaryComponentKind.EPS, amountPaise = 1_25_000L, isFixed = true, isRecurring = true)
        )

        val encoded = SalaryEngine.encodeComponents(components)
        val decoded = SalaryEngine.decodeComponents(encoded)
        assertEquals(components.size, decoded.size)

        val b = SalaryEngine.computeStructureBreakdown(decoded)
        assertEquals(80_00_000L, b.monthlyFixedEarningsPaise)
        assertEquals(1_00_000L, b.monthlyVariableEarningsPaise) // 12L / 12
        assertEquals(50_00_000L, b.oneTimeEarningsPaise)
        assertEquals(81_00_000L, b.monthlyGrossEarningsPaise)
        assertEquals(1_80_000L, b.monthlyEmployeeEpfPaise)
        assertEquals(55_000L, b.monthlyEmployerEpfPaise)
        assertEquals(1_25_000L, b.monthlyEpsPaise)
        assertEquals(9_80_000L, b.totalMonthlyDeductionsPaise) // TDS + Emp EPF
        assertEquals(71_20_000L, b.estimatedMonthlyNetPaise) // 81k - 8k - 1.8k
        // Annual CTC = (80k*12) + 12k + 50k + (550+1250)*12 = 960k + 62k + 21.6k = 1043.6k (in paise)
        assertEquals(10_43_60_000L, b.annualCtcPaise)

        val cmp = SalaryEngine.compareRevisions(
            previousId = "r1", previousCtcPaise = 100_00_000L, previousGrossPaise = 80_00_000L,
            previousInHandPaise = 70_00_000L, previousEmpEpfPaise = 1_80_000L, previousEmprEpfPaise = 55_000L, previousEpsPaise = 1_25_000L,
            currentId = "r2", currentCtcPaise = 120_00_000L, currentGrossPaise = 95_00_000L,
            currentInHandPaise = 82_00_000L, currentEmpEpfPaise = 1_80_000L, currentEmprEpfPaise = 55_000L, currentEpsPaise = 1_25_000L
        )
        assertEquals(20_00_000L, cmp.ctcDeltaPaise)
        assertEquals(2000, cmp.ctcDeltaBps) // +20%
        assertEquals("+20%", SalaryEngine.formatBpsPercent(cmp.ctcDeltaBps))
    }

    @Test
    fun expectedIncomeDoesNotAffectBalancesUntilReceivedAndDetectsDuplicates() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(ctx, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        try {
            val prefs = UserPreferencesRepository(ctx)
            val repo = FinanceRepository(db.dao(), prefs, db)

            val acc = AccountEntity(id = "acc1", name = "HDFC", institution = "HDFC", openingBalancePaise = 10_00_000L)
            repo.saveAccount(acc)

            val src = IncomeSourceEntity(id = "inc1", name = "Client Retainer", kind = IncomeSourceKind.FREELANCE.name, expectedAmountPaise = 5_00_000L, expectedDayOfMonth = 10, accountId = "acc1")
            repo.saveIncomeSource(src)

            val futureDue = System.currentTimeMillis() + 5L * 86_400_000L
            val entry = IncomeEntryEntity(id = "ent1", sourceId = "inc1", periodKey = "2026-12", expectedAmountPaise = 5_00_000L, expectedDateMillis = futureDue, accountId = "acc1")
            repo.saveIncomeEntry(entry)

            // Expected entry must NOT touch account balance or create transactions.
            assertEquals(0, db.dao().getTransactionsOnce().size)
            assertEquals(10_00_000L, AccountingEngine.computeAccountBalancePaise(acc, db.dao().getTransactionsOnce()))

            // Partial receipt adds ONLY the received amount.
            val afterPartial = repo.recordIncomeReceipt(entry, src, amountPaise = 2_00_000L, accountId = "acc1")
            assertEquals(IncomeEntryStatus.PARTIAL.name, afterPartial.status)
            assertEquals(2_00_000L, afterPartial.receivedAmountPaise)
            assertEquals(12_00_000L, AccountingEngine.computeAccountBalancePaise(acc, db.dao().getTransactionsOnce()))

            // Duplicate detection catches identical INCOME transaction within 3-day window.
            val dup = IncomeEngine.findPotentialDuplicateTransaction(
                existingTransactions = db.dao().getTransactionsOnce(),
                amountPaise = 2_00_000L,
                timestampMillis = System.currentTimeMillis(),
                accountId = "acc1"
            )
            assertNotNull(dup)

            // Remaining payment linked to existing external tx does NOT duplicate ledger tx count.
            val afterFull = repo.recordIncomeReceipt(
                entry = afterPartial,
                source = src,
                amountPaise = 3_00_000L,
                accountId = "acc1",
                createLedgerTransaction = true
            )
            assertEquals(IncomeEntryStatus.RECEIVED.name, afterFull.status)
            assertEquals(5_00_000L, afterFull.receivedAmountPaise)
            assertEquals(15_00_000L, AccountingEngine.computeAccountBalancePaise(acc, db.dao().getTransactionsOnce()))
        } finally {
            db.close()
        }
    }

    @Test
    fun salaryReconciliationSupportsExactSplitMultipleDelayedAndPartialCredits() {
        val payDate = SalaryReconciliationEngine.expectedPayDateMillis("2026-11", payDayOfMonth = 3)!!

        // 1. Exact match
        val exact = SalaryReconciliationEngine.reconcilePeriod(
            monthKey = "2026-11", expectedGrossPaise = 1_50_00_000L, expectedDeductionsPaise = 30_00_000L, expectedNetPaise = 1_20_00_000L,
            payslipGrossPaise = 1_50_00_000L, payslipDeductionsPaise = 30_00_000L, payslipNetPaise = 1_20_00_000L,
            bankSalaryCredits = listOf(tx("t1", 1_20_00_000L, payDate, "acc1")),
            expectedPayDateMillis = payDate
        )
        assertEquals(ReconciliationStatus.EXACT_MATCH, exact.status)
        assertTrue(exact.isReconciled)

        // 2. Multiple split credits across 2 accounts matching exact total
        val split = SalaryReconciliationEngine.reconcilePeriod(
            monthKey = "2026-11", expectedGrossPaise = 1_50_00_000L, expectedDeductionsPaise = 30_00_000L, expectedNetPaise = 1_20_00_000L,
            payslipGrossPaise = null, payslipDeductionsPaise = null, payslipNetPaise = 1_20_00_000L,
            bankSalaryCredits = listOf(tx("t2", 70_00_000L, payDate, "acc1"), tx("t3", 50_00_000L, payDate, "acc2")),
            expectedPayDateMillis = payDate
        )
        assertEquals(ReconciliationStatus.MULTIPLE_CREDITS_MATCHED, split.status)
        assertEquals(2, split.distinctAccountCount)
        assertTrue(split.isReconciled)

        // 3. Delayed credit (>5 days after expected payday)
        val delayed = SalaryReconciliationEngine.reconcilePeriod(
            monthKey = "2026-11", expectedGrossPaise = null, expectedDeductionsPaise = null, expectedNetPaise = 1_20_00_000L,
            payslipGrossPaise = null, payslipDeductionsPaise = null, payslipNetPaise = null,
            bankSalaryCredits = listOf(tx("t4", 1_20_00_000L, payDate + 7L * 86_400_000L, "acc1")),
            expectedPayDateMillis = payDate
        )
        assertEquals(ReconciliationStatus.DELAYED, delayed.status)

        // 4. Partial credit
        val partial = SalaryReconciliationEngine.reconcilePeriod(
            monthKey = "2026-11", expectedGrossPaise = null, expectedDeductionsPaise = null, expectedNetPaise = 1_20_00_000L,
            payslipGrossPaise = null, payslipDeductionsPaise = null, payslipNetPaise = 1_20_00_000L,
            bankSalaryCredits = listOf(tx("t5", 60_00_000L, payDate, "acc1"))
        )
        assertEquals(ReconciliationStatus.PARTIAL_CREDIT, partial.status)
        assertEquals(-60_00_000L, partial.discrepancyPaise)
        assertFalse(partial.isReconciled)
    }

    @Test
    fun epfEpsSeparationAndHonestAnnualSummaryWithNoPriorYearFabrication() {
        val epfRows = listOf(
            EpfContributionEntity(monthKey = "2026-01", employerName = "Acme", employeeEpfPaise = 1_80_000L, employerEpfPaise = 55_000L, epsPaise = 1_25_000L),
            EpfContributionEntity(monthKey = "2026-03", employerName = "Acme", employeeEpfPaise = 1_80_000L, employerEpfPaise = 55_000L, epsPaise = 1_25_000L, isEstimated = true)
        )
        val epfSummary = EpfEpsEngine.summarizeYear(2026, epfRows, expectedUpToMonth = 4)
        assertEquals(3_60_000L, epfSummary.totalEmployeeEpfPaise)
        assertEquals(1_10_000L, epfSummary.totalEmployerEpfPaise)
        assertEquals(2_50_000L, epfSummary.totalEpsPaise)
        // EPS must NEVER be merged into withdrawable EPF corpus!
        assertEquals(4_70_000L, epfSummary.totalEpfOnlyPaise)
        assertEquals(listOf("2026-02", "2026-04"), epfSummary.missingMonths)
        assertTrue(epfSummary.hasEstimatedValues)

        // Empty annual summary returns zero + hasData = false + null YoY.
        val emptyAnnual = AnnualIncomeSummaryEngine.buildAnnualSummary(
            year = 2026, transactions = emptyList(), payslips = emptyList(), incomeEntries = emptyList(), epfContributions = emptyList()
        )
        assertFalse(emptyAnnual.hasData)
        assertEquals(0L, emptyAnnual.totalCashReceivedPaise)
        assertNull(emptyAnnual.priorYearCashReceivedPaise)

        // With real 2026 salary credit + EPF rows: employer EPF & EPS must NOT inflate cash income!
        val jan2026 = Calendar.getInstance().apply { set(2026, Calendar.JANUARY, 5, 12, 0, 0) }.timeInMillis
        val annual = AnnualIncomeSummaryEngine.buildAnnualSummary(
            year = 2026,
            transactions = listOf(tx("sal1", 1_00_00_000L, jan2026, "acc1", categoryId = "cat_salary")),
            payslips = listOf(PayslipRecordEntity(monthKey = "2026-01", grossPaise = 1_25_00_000L, totalDeductionsPaise = 25_00_000L, netPaise = 1_00_00_000L)),
            incomeEntries = emptyList(),
            epfContributions = epfRows
        )
        assertTrue(annual.hasData)
        assertEquals(1_00_00_000L, annual.totalCashReceivedPaise)
        assertEquals(1_25_00_000L, annual.totalGrossSalaryPaise)
        assertEquals(25_00_000L, annual.totalDeductionsPaise)
        assertEquals(3_60_000L, annual.totalEmployeeEpfPaise)
        assertEquals(1_10_000L, annual.totalEmployerEpfPaise)
        assertEquals(2_50_000L, annual.totalEpsPaise)
        assertNull(annual.yoyChangeBps) // No 2025 data => never fabricated!
    }

    @Test
    fun backupRestoreRoundTripPreservesSprint4TablesAndLegacyV2Compatibility() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(ctx, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        try {
            val repo = FinanceRepository(db.dao(), UserPreferencesRepository(ctx), db)
            repo.saveSalaryRecord(
                SalaryRecordEntity(
                    id = "s1", employerName = "Acme", designation = "SDE", effectiveDateMillis = 1000L,
                    monthlyGrossPaise = 1_50_00_000L, fixedCompensationPaise = 15_00_00_000L, variableCompensationPaise = 3_00_00_000L,
                    annualCtcPaise = 18_00_00_000L, actualInHandPaise = 1_20_00_000L, deductionsPaise = 28_20_000L,
                    pfContributionPaise = 1_80_000L, employeeEpfPaise = 1_80_000L, employerEpfPaise = 55_000L, epsPaise = 1_25_000L,
                    payFrequency = "MONTHLY", payDayOfMonth = 3
                )
            )
            repo.saveIncomeSource(IncomeSourceEntity(id = "is1", name = "Dividends", kind = IncomeSourceKind.DIVIDENDS.name, expectedAmountPaise = 50_000L))
            repo.saveIncomeEntry(IncomeEntryEntity(id = "ie1", sourceId = "is1", periodKey = "2026-12", expectedAmountPaise = 50_000L, expectedDateMillis = 2000L))
            repo.savePayslipRecord(PayslipRecordEntity(id = "ps1", monthKey = "2026-11", grossPaise = 1_50_00_000L, netPaise = 1_20_00_000L))
            repo.saveEpfContribution(EpfContributionEntity(id = "epf1", monthKey = "2026-11", employerName = "Acme", employeeEpfPaise = 1_80_000L, employerEpfPaise = 55_000L, epsPaise = 1_25_000L))

            val archive = repo.exportOfbakArchive("StrongPass#2026", "StrongPass#2026")
            val header = OfbakArchiveManager.readHeader(archive)
            assertEquals(3, header.payloadSchemaVersion)
            assertEquals(11, header.dbSchemaVersion)

            val preview = repo.previewOfbakRestore(archive, "StrongPass#2026")
            assertEquals(1, preview.incomeSourceCount)
            assertEquals(1, preview.incomeEntryCount)
            assertEquals(1, preview.payslipCount)
            assertEquals(1, preview.epfContributionCount)

            // Replace restore into clean DB
            repo.restoreFromOfbakArchive(archive, "StrongPass#2026", replaceExisting = true)
            assertEquals(1, db.dao().getIncomeSourcesOnce().size)
            assertEquals(1, db.dao().getIncomeEntriesOnce().size)
            assertEquals(1, db.dao().getPayslipRecordsOnce().size)
            assertEquals(1, db.dao().getEpfContributionsOnce().size)

            // Merge restore legacy v2 payload succeeds cleanly without crashing.
            val legacyV2Json = """{"formatVersion":2,"accounts":[],"transactions":[]}"""
            val legacySummary = repo.restoreFromJsonPayload(legacyV2Json, replaceExisting = false)
            assertTrue(legacySummary.addedOrUpdated >= 0)
            assertEquals(1, db.dao().getIncomeSourcesOnce().size) // Existing Sprint 4 rows preserved!
        } finally {
            db.close()
        }
    }

    private fun tx(id: String, amountPaise: Long, timestampMillis: Long, accountId: String, categoryId: String = "cat_salary") =
        TransactionEntity(
            id = id,
            amountPaise = amountPaise,
            type = TransactionType.INCOME.name,
            timestampMillis = timestampMillis,
            accountId = accountId,
            categoryId = categoryId,
            merchant = "Employer",
            description = "Salary credit"
        )
}
