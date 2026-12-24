package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.platform.detection.PfContribution
import com.example.platform.detection.PfSnapshot
import com.example.platform.drive.SalarySlip
import com.example.platform.files.EpfoPassbookData
import com.example.platform.files.EpfoPassbookEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val CAREER_PAY_DAY = 3
private const val CAREER_PAY_WINDOW = 3

data class CareerMonthPoint(
    val monthKey: String,
    val shortLabel: String,
    val fullLabel: String,
    val monthlyCtcPaise: Long,
    val expectedInHandPaise: Long,
    val actualBankInHandPaise: Long,
    val variablePayPaise: Long,
    val monthlyPfPaise: Long,
    val hasBankCredit: Boolean,
    val hasSlip: Boolean
) {
    val totalBankReceivedPaise: Long get() = actualBankInHandPaise + variablePayPaise
    val takeHomePercentOfCtc: Int
        get() = if (monthlyCtcPaise > 0L) ((actualBankInHandPaise * 100f) / monthlyCtcPaise).roundToInt().coerceIn(0, 200) else 0
    val totalBankPercentOfCtc: Int
        get() = if (monthlyCtcPaise > 0L) ((totalBankReceivedPaise * 100f) / monthlyCtcPaise).roundToInt().coerceIn(0, 250) else 0
}

data class CareerSalaryMilestone(
    val record: SalaryRecordEntity,
    val monthlyCtcPaise: Long,
    val monthlyInHandPaise: Long,
    val takeHomePercent: Int,
    val incrementPercent: Double,
    val annualEmployerPfPaise: Long
)

data class CareerEpfoSummary(
    val hasTrackedEpf: Boolean,
    val name: String,
    val currentCorpusPaise: Long,
    val employeeBalancePaise: Long,
    val employerBalancePaise: Long,
    val pensionBalancePaise: Long,
    val totalWithdrawalsPaise: Long,
    val monthlyEmployeePfPaise: Long,
    val monthlyEmployerPfPaise: Long,
    val monthlyPensionPfPaise: Long,
    val latestEpfWagePaise: Long,
    val earliestEpfWagePaise: Long,
    val financialYear: String,
    val interestRateBps: Int,
    val projected1YrPaise: Long,
    val projected5YrPaise: Long,
    val projected10YrPaise: Long,
    val recentContributions: List<PfContribution>,
    val passbookEntries: List<EpfoPassbookEntry>,
    val canImportFromSmsOrSalary: Boolean
) {
    val monthlyTotalPfPaise: Long get() = monthlyEmployeePfPaise + monthlyEmployerPfPaise
    val monthlyTotalWithPensionPaise: Long get() = monthlyEmployeePfPaise + monthlyEmployerPfPaise + monthlyPensionPfPaise
    val totalWithPensionPaise: Long get() = currentCorpusPaise + pensionBalancePaise
    val annualTotalPfPaise: Long get() = monthlyTotalPfPaise * 12L
    val epfWageGrowthPercent: Double
        get() = if (earliestEpfWagePaise > 0L && latestEpfWagePaise > earliestEpfWagePaise) {
            (((latestEpfWagePaise - earliestEpfWagePaise) * 1000.0) / earliestEpfWagePaise.toDouble()).roundToInt() / 10.0
        } else 0.0
}

data class CareerCtcSplit(
    val bankInHandPaise: Long,
    val totalPfPaise: Long,
    val variableMonthlyPaise: Long,
    val taxAndDeductionsPaise: Long
) {
    val totalPaise: Long
        get() = (bankInHandPaise + totalPfPaise + variableMonthlyPaise + taxAndDeductionsPaise).coerceAtLeast(1L)
}

data class CareerReport(
    val hasData: Boolean,
    val latestSalary: SalaryRecordEntity?,
    val currentAnnualCtcPaise: Long,
    val currentMonthlyCtcPaise: Long,
    val currentExpectedInHandPaise: Long,
    val avgBankInHandPaise: Long,
    val avgTotalBankMonthlyPaise: Long,
    val monthsWithBankCredits: Int,
    val actualTakeHomeRatioPercent: Int,
    val expectedTakeHomeRatioPercent: Int,
    val retentionGapPaise: Long,
    val effectiveMonthlyWealthPaise: Long,
    val ctcToBankAndEpfoPercent: Int,
    val totalBankCredits12mPaise: Long,
    val totalVariable12mPaise: Long,
    val cagrPercent: Double,
    val totalHikePercent: Double,
    val ctcSplit: CareerCtcSplit,
    val monthlyTrend: List<CareerMonthPoint>,
    val milestones: List<CareerSalaryMilestone>,
    val epfo: CareerEpfoSummary
)

object CareerEngine {

    /**
     * Next salary date, from the days recent salary credits actually arrived (a salary record's effective
     * date is when that pay started, not a payday). Null when there is no past credit to go by.
     */
    fun nextSalaryMillis(inHandPaise: Long, transactions: List<TransactionEntity>, nowMillis: Long): Long? {
        val credits = transactions.filter {
            !it.isDeleted && it.type == TransactionType.INCOME.name && it.timestampMillis <= nowMillis &&
                (it.categoryId == "cat_salary" || it.categoryId.isNullOrBlank()) &&
                abs(it.amountPaise - inHandPaise) <= inHandPaise / 5L
        }.sortedByDescending { it.timestampMillis }.take(3)
        val last = credits.firstOrNull() ?: return null
        val payDay = credits.map { DateUtils.dayOfMonth(it.timestampMillis) }.sorted()[credits.size / 2]
        val next = DateUtils.nextOccurrenceForDayOfMonth(payDay, nowMillis)
        // Paid a few days early, or already paid today: this cycle is done.
        return next.takeIf { it - last.timestampMillis > 20L * 86_400_000L }
    }

    fun buildReport(
        selectedMonthKey: String,
        salaryRecords: List<SalaryRecordEntity>,
        transactions: List<TransactionEntity>,
        investments: List<InvestmentEntity>,
        slips: List<SalarySlip> = emptyList(),
        pfSnapshot: PfSnapshot? = null,
        epfoPassbook: EpfoPassbookData? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): CareerReport {
        val activeRecords = salaryRecords
            .filter { !it.isDeleted }
            .sortedBy { it.effectiveDateMillis }
        val latest = activeRecords.lastOrNull()

        val epfEntities = investments.filter { !it.isDeleted && it.kind == InvestmentKind.EPF.name }
        val epfValuations = epfEntities.map { InvestmentEngine.evaluateInvestment(it, nowMillis) }
        val epfEntity = epfEntities.firstOrNull()

        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        val shortFmt = SimpleDateFormat("MMM", Locale.getDefault())
        val fullFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())

        fun workedMonth(millis: Long): String = Calendar.getInstance().apply {
            timeInMillis = millis
            add(Calendar.MONTH, -1)
        }.let { monthFmt.format(it.time) }

        fun isPayDay(millis: Long): Boolean {
            val day = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.DAY_OF_MONTH)
            return abs(day - CAREER_PAY_DAY) <= CAREER_PAY_WINDOW
        }

        val slipByMonth = slips.associateBy { it.monthKey }
        fun near(paise: Long, target: Long?): Boolean =
            target != null && target > 0L && abs(paise - target) <= target / 5L

        val credits = transactions.filter { !it.isDeleted && it.type == TransactionType.INCOME.name }
        val expectedFallback = latest?.actualInHandPaise ?: 0L

        val salaryCreditsByMonth = credits.filter {
            isPayDay(it.timestampMillis) && (
                it.categoryId == "cat_salary" ||
                    (it.categoryId.isNullOrBlank() && (
                        near(it.amountPaise, expectedFallback) ||
                            near(it.amountPaise, slipByMonth[workedMonth(it.timestampMillis)]?.netPaise)
                        ))
                )
        }.groupBy { workedMonth(it.timestampMillis) }

        val variableCreditsByMonth = credits.filter {
            it.categoryId == "cat_freelance" ||
                (it.categoryId == "cat_salary" && !isPayDay(it.timestampMillis))
        }.groupBy { workedMonth(it.timestampMillis) }

        val pfContribByMonth = pfSnapshot?.contributions.orEmpty().associateBy { it.monthKey }
        val passbookByMonth = epfoPassbook?.contributions.orEmpty().associateBy { it.monthKey }

        // Active salary record as of a worked month (falls back to earliest record if month predates it).
        fun recordForMonth(mk: String): SalaryRecordEntity? {
            if (activeRecords.isEmpty()) return null
            val monthEnd = runCatching {
                val parsed = monthFmt.parse(mk) ?: return@runCatching null
                Calendar.getInstance().apply {
                    time = parsed
                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                }.timeInMillis
            }.getOrNull() ?: return latest
            return activeRecords.lastOrNull { it.effectiveDateMillis <= monthEnd } ?: activeRecords.first()
        }

        // Last 12 worked months ending at selectedMonthKey (oldest first for chart readability).
        val monthKeys12 = (11 downTo 0).map { offset -> DateUtils.shiftMonthKey(selectedMonthKey, -offset) }
        val trend = monthKeys12.map { mk ->
            val rec = recordForMonth(mk)
            val slip = slipByMonth[mk]
            val targetNet = slip?.netPaise ?: rec?.actualInHandPaise ?: 0L
            val bankSalary = salaryCreditsByMonth[mk]
                ?.minByOrNull { abs(it.amountPaise - targetNet) }
                ?.amountPaise
            val variable = variableCreditsByMonth[mk].orEmpty().sumOf { it.amountPaise }
            val monthlyCtc = (rec?.annualCtcPaise ?: 0L) / 12L
            val expectedNet = rec?.actualInHandPaise ?: slip?.netPaise ?: 0L
            val actualNet = bankSalary ?: slip?.netPaise ?: 0L
            val pfFromPassbook = passbookByMonth[mk]?.epfAdditionPaise
            val pfFromSms = pfContribByMonth[mk]?.amountPaise
            val empPf = slip?.pfPaise ?: rec?.pfContributionPaise ?: 0L
            val totalPf = pfFromPassbook ?: pfFromSms ?: (epfEntity?.let { it.monthlyContributionPaise + it.employerContributionPaise } ?: (empPf * 2L))
            val parsedDate = runCatching { monthFmt.parse(mk) }.getOrNull() ?: Date(nowMillis)
            CareerMonthPoint(
                monthKey = mk,
                shortLabel = shortFmt.format(parsedDate),
                fullLabel = fullFmt.format(parsedDate),
                monthlyCtcPaise = monthlyCtc,
                expectedInHandPaise = expectedNet,
                actualBankInHandPaise = actualNet,
                variablePayPaise = variable,
                monthlyPfPaise = totalPf,
                hasBankCredit = bankSalary != null,
                hasSlip = slip != null
            )
        }

        // Keep only the active trailing window (from first month with any credit/slip/record, capped at 12, at least 6 if data exists).
        val activeStartIdx = trend.indexOfFirst { it.hasBankCredit || it.hasSlip || it.variablePayPaise > 0L }
        val displayTrend = when {
            activeStartIdx >= 0 -> trend.drop(max(0, minOf(activeStartIdx, trend.size - 6)))
            latest != null -> trend.takeLast(6)
            else -> emptyList()
        }

        val creditedMonths = trend.filter { it.hasBankCredit || it.hasSlip }
        val currentAnnualCtc = latest?.annualCtcPaise ?: 0L
        val currentMonthlyCtc = currentAnnualCtc / 12L
        val currentExpectedInHand = latest?.actualInHandPaise ?: 0L

        val avgBankInHand = if (creditedMonths.isNotEmpty()) {
            creditedMonths.sumOf { it.actualBankInHandPaise } / creditedMonths.size
        } else {
            currentExpectedInHand
        }
        val avgTotalBank = if (creditedMonths.isNotEmpty()) {
            creditedMonths.sumOf { it.totalBankReceivedPaise } / creditedMonths.size
        } else {
            currentExpectedInHand + ((latest?.variableCompensationPaise ?: 0L) / 12L)
        }

        val totalBank12m = trend.sumOf { it.totalBankReceivedPaise }
        val totalVar12m = trend.sumOf { it.variablePayPaise }

        // EPFO summary combining imported Passbook PDF, InvestmentEntity, SalaryRecord PF, and EpfoSms snapshot.
        val trackedCorpus = epfValuations.sumOf { it.currentValuePaise }
        val smsCorpus = pfSnapshot?.balancePaise ?: 0L
        val passbookCorpus = epfoPassbook?.epfCorpusPaise ?: 0L
        val effectiveCorpus = when {
            passbookCorpus > 0L -> passbookCorpus
            trackedCorpus > 0L -> max(trackedCorpus, smsCorpus)
            else -> smsCorpus
        }
        val empPf = when {
            epfoPassbook != null && epfoPassbook.latestMonthlyEmployeePaise > 0L -> epfoPassbook.latestMonthlyEmployeePaise
            epfEntity != null && epfEntity.monthlyContributionPaise > 0L -> epfEntity.monthlyContributionPaise
            latest != null && latest.pfContributionPaise > 0L -> latest.pfContributionPaise
            pfSnapshot?.contributions?.isNotEmpty() == true -> pfSnapshot.contributions.first().amountPaise / 2L
            else -> 0L
        }
        val emprPf = when {
            epfoPassbook != null && epfoPassbook.latestMonthlyEmployerPaise > 0L -> epfoPassbook.latestMonthlyEmployerPaise
            epfEntity != null && epfEntity.employerContributionPaise > 0L -> epfEntity.employerContributionPaise
            empPf > 0L -> empPf
            else -> 0L
        }
        val penPf = epfoPassbook?.latestMonthlyPensionPaise ?: 0L
        val rateBps = epfEntity?.interestRateBps?.takeIf { it > 0 } ?: InvestmentEngine.DEFAULT_EPF_RATE_BPS
        val monthlyTotalPf = empPf + emprPf
        val proj1 = projectCorpus(effectiveCorpus, monthlyTotalPf, rateBps, years = 1)
        val proj5 = projectCorpus(effectiveCorpus, monthlyTotalPf, rateBps, years = 5)
        val proj10 = projectCorpus(effectiveCorpus, monthlyTotalPf, rateBps, years = 10)
        val canImportEpf = epfEntities.isEmpty() && epfoPassbook == null && (smsCorpus > 0L || (latest?.pfContributionPaise ?: 0L) > 0L)

        val epfo = CareerEpfoSummary(
            hasTrackedEpf = epfoPassbook != null || epfEntities.isNotEmpty() || smsCorpus > 0L,
            name = epfoPassbook?.employerName?.takeIf { it.isNotBlank() }?.let { "$it · EPF" }
                ?: epfEntity?.name
                ?: latest?.employerName?.takeIf { it.isNotBlank() }?.let { "$it EPF" }
                ?: "EPF Passbook",
            currentCorpusPaise = effectiveCorpus,
            employeeBalancePaise = epfoPassbook?.employeeBalancePaise ?: 0L,
            employerBalancePaise = epfoPassbook?.employerBalancePaise ?: 0L,
            pensionBalancePaise = epfoPassbook?.pensionBalancePaise ?: 0L,
            totalWithdrawalsPaise = epfoPassbook?.totalWithdrawalsPaise ?: 0L,
            monthlyEmployeePfPaise = empPf,
            monthlyEmployerPfPaise = emprPf,
            monthlyPensionPfPaise = penPf,
            latestEpfWagePaise = epfoPassbook?.latestEpfWagePaise ?: 0L,
            earliestEpfWagePaise = epfoPassbook?.earliestEpfWagePaise ?: 0L,
            financialYear = epfoPassbook?.financialYear.orEmpty(),
            interestRateBps = rateBps,
            projected1YrPaise = proj1,
            projected5YrPaise = proj5,
            projected10YrPaise = proj10,
            recentContributions = pfSnapshot?.contributions.orEmpty().take(4),
            passbookEntries = epfoPassbook?.entries.orEmpty().sortedByDescending { it.monthKey },
            canImportFromSmsOrSalary = canImportEpf
        )

        val baseCtcForRatio = currentMonthlyCtc.takeIf { it > 0L } ?: 0L
        val actualRatio = if (baseCtcForRatio > 0L) {
            ((avgBankInHand * 100f) / baseCtcForRatio).roundToInt().coerceIn(0, 150)
        } else 0
        val expectedRatio = if (baseCtcForRatio > 0L) {
            ((currentExpectedInHand * 100f) / baseCtcForRatio).roundToInt().coerceIn(0, 150)
        } else 0
        val retentionGap = (baseCtcForRatio - avgBankInHand).coerceAtLeast(0L)
        val effectiveMonthlyWealth = avgBankInHand + monthlyTotalPf
        val ctcToBankAndEpfo = if (baseCtcForRatio > 0L) {
            ((effectiveMonthlyWealth * 100f) / baseCtcForRatio).roundToInt().coerceIn(0, 150)
        } else 0

        val monthlyVariable = if (creditedMonths.isNotEmpty() && totalVar12m > 0L) {
            totalVar12m / creditedMonths.size
        } else {
            (latest?.variableCompensationPaise ?: 0L) / 12L
        }
        val residualTaxAndDed = (baseCtcForRatio - avgBankInHand - monthlyTotalPf - monthlyVariable).coerceAtLeast(0L)
        val ctcSplit = CareerCtcSplit(
            bankInHandPaise = avgBankInHand.coerceAtLeast(0L),
            totalPfPaise = monthlyTotalPf.coerceAtLeast(0L),
            variableMonthlyPaise = monthlyVariable.coerceAtLeast(0L),
            taxAndDeductionsPaise = residualTaxAndDed
        )

        val milestones = activeRecords.mapIndexed { idx, rec ->
            val prev = if (idx > 0) activeRecords[idx - 1] else null
            val hike = when {
                rec.incrementPercentBps != 0 -> rec.incrementPercentBps / 100.0
                prev != null && prev.annualCtcPaise > 0L ->
                    ((rec.annualCtcPaise - prev.annualCtcPaise) * 100.0) / prev.annualCtcPaise.toDouble()
                else -> 0.0
            }
            val mCtc = rec.annualCtcPaise / 12L
            val thPct = if (mCtc > 0L) ((rec.actualInHandPaise * 100f) / mCtc).roundToInt().coerceIn(0, 150) else 0
            CareerSalaryMilestone(
                record = rec,
                monthlyCtcPaise = mCtc,
                monthlyInHandPaise = rec.actualInHandPaise,
                takeHomePercent = thPct,
                incrementPercent = (hike * 10.0).roundToInt() / 10.0,
                annualEmployerPfPaise = rec.pfContributionPaise * 12L
            )
        }.reversed() // Newest first for timeline UI.

        val cagr = SalaryCalculator.annualGrowthRatePercent(activeRecords)
        val totalHike = if (activeRecords.size >= 2 && activeRecords.first().annualCtcPaise > 0L) {
            val pct = ((activeRecords.last().annualCtcPaise - activeRecords.first().annualCtcPaise) * 100.0) /
                activeRecords.first().annualCtcPaise.toDouble()
            (pct * 10.0).roundToInt() / 10.0
        } else {
            (latest?.incrementPercentBps ?: 0) / 100.0
        }

        val hasData = latest != null || creditedMonths.isNotEmpty() || epfo.hasTrackedEpf

        return CareerReport(
            hasData = hasData,
            latestSalary = latest,
            currentAnnualCtcPaise = currentAnnualCtc,
            currentMonthlyCtcPaise = currentMonthlyCtc,
            currentExpectedInHandPaise = currentExpectedInHand,
            avgBankInHandPaise = avgBankInHand,
            avgTotalBankMonthlyPaise = avgTotalBank,
            monthsWithBankCredits = creditedMonths.size,
            actualTakeHomeRatioPercent = actualRatio,
            expectedTakeHomeRatioPercent = expectedRatio,
            retentionGapPaise = retentionGap,
            effectiveMonthlyWealthPaise = effectiveMonthlyWealth,
            ctcToBankAndEpfoPercent = ctcToBankAndEpfo,
            totalBankCredits12mPaise = totalBank12m,
            totalVariable12mPaise = totalVar12m,
            cagrPercent = cagr,
            totalHikePercent = totalHike,
            ctcSplit = ctcSplit,
            monthlyTrend = displayTrend,
            milestones = milestones,
            epfo = epfo
        )
    }

    internal fun projectCorpus(
        currentCorpusPaise: Long,
        monthlyAdditionPaise: Long,
        rateBps: Int,
        years: Int
    ): Long {
        if (years <= 0) return currentCorpusPaise
        val monthlyRate = (rateBps.coerceAtLeast(0) / 10_000.0) / 12.0
        var bal = currentCorpusPaise.coerceAtLeast(0L).toDouble()
        repeat(years * 12) {
            bal = bal * (1.0 + monthlyRate) + monthlyAdditionPaise.coerceAtLeast(0L)
        }
        return bal.roundToLong()
    }
}
