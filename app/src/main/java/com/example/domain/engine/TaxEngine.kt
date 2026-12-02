package com.example.domain.engine

import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TaxRegime
import kotlin.math.min
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class TaxProfileInputs(
    val preferredRegime: String = TaxRegime.NEW.name,
    val annualIncomeOverridePaise: Long = 0L,
    val extra80cPaise: Long = 0L,
    val nps80ccd1bPaise: Long = 0L,
    val health80dPaise: Long = 0L,
    val homeLoan24bPaise: Long = 0L,
    val isSeniorCitizen: Boolean = false
)

data class TaxDeductionLine(
    val section: String,
    val title: String,
    val claimedPaise: Long,
    val capPaise: Long
)

data class RegimeTaxBreakdown(
    val regime: TaxRegime,
    val grossIncomePaise: Long,
    val totalDeductionsPaise: Long,
    val taxableIncomePaise: Long,
    val slabTaxPaise: Long,
    val rebate87aPaise: Long,
    val surchargePaise: Long,
    val cessPaise: Long,
    val totalTaxPaise: Long,
    val effectiveRatePercent: Double,
    val deductions: List<TaxDeductionLine>
)

data class TaxComparisonReport(
    val annualSalaryPaise: Long,
    val savingsInterestPaise: Long,
    val autoEpfAndTaxSaving80cPaise: Long,
    val autoNps80ccd1bPaise: Long,
    val autoHomeLoan24bPaise: Long,
    val newRegime: RegimeTaxBreakdown,
    val oldRegime: RegimeTaxBreakdown,
    val recommendedRegime: TaxRegime,
    val annualTaxSavingsPaise: Long
)

object TaxEngine {

    private const val LAKH = 10_000_000L // Rs 1,00,000 in paise
    private const val CAP_80C = 15_000_000L // Rs 1,50,000
    private const val CAP_80CCD_1B = 5_000_000L // Rs 50,000
    private const val CAP_80D_REGULAR = 2_500_000L // Rs 25,000
    private const val CAP_80D_SENIOR = 5_000_000L // Rs 50,000
    private const val CAP_80TTA = 1_000_000L // Rs 10,000
    private const val CAP_80TTB = 5_000_000L // Rs 50,000
    private const val CAP_24B = 20_000_000L // Rs 2,00,000
    private const val STD_DED_NEW = 7_500_000L // Rs 75,000
    private const val STD_DED_OLD = 5_000_000L // Rs 50,000

    private val json = Json { ignoreUnknownKeys = true }

    fun decodeInputs(raw: String): TaxProfileInputs =
        if (raw.isBlank()) TaxProfileInputs()
        else runCatching { json.decodeFromString<TaxProfileInputs>(raw) }.getOrDefault(TaxProfileInputs())

    fun encodeInputs(inputs: TaxProfileInputs): String = json.encodeToString(inputs)

    fun compareRegimes(
        inputs: TaxProfileInputs,
        latestSalary: SalaryRecordEntity?,
        investments: List<InvestmentEntity>,
        loans: List<LoanEntity>,
        savingsInterestPaise: Long
    ): TaxComparisonReport {
        val salaryGross = when {
            inputs.annualIncomeOverridePaise > 0L -> inputs.annualIncomeOverridePaise
            latestSalary != null && latestSalary.annualCtcPaise > 0L -> latestSalary.annualCtcPaise
            latestSalary != null && latestSalary.monthlyGrossPaise > 0L -> latestSalary.monthlyGrossPaise * 12L
            else -> 0L
        }

        val epfAnnual = (latestSalary?.pfContributionPaise ?: 0L) * 12L
        val taxSavingInvestments = investments
            .filter { !it.isDeleted && (it.isTaxSaving || it.kind == InvestmentKind.PPF.name) && it.kind != InvestmentKind.NPS.name }
            .sumOf { maxOf(it.monthlyContributionPaise * 12L, it.principalPaise) }
        val auto80c = epfAnnual + taxSavingInvestments

        val autoNps = investments
            .filter { !it.isDeleted && it.kind == InvestmentKind.NPS.name }
            .sumOf { if (it.monthlyContributionPaise > 0L) it.monthlyContributionPaise * 12L else it.principalPaise }

        val homeLoans = loans.filter { !it.isDeleted && it.loanType == LoanType.HOME.name && it.paidInstallments < it.tenureMonths }
        val autoHomeInterest = homeLoans.sumOf { loan ->
            val outstanding = LoanEmiCalculator.effectiveOutstandingPaise(loan)
            (outstanding * loan.interestRateBps.coerceAtLeast(0)) / 10_000L
        }

        val totalGross = salaryGross + savingsInterestPaise.coerceAtLeast(0L)
        val hasSalary = salaryGross > 0L

        val newRegime = calculateNewRegime(totalGross, hasSalary)
        val oldRegime = calculateOldRegime(
            grossIncomePaise = totalGross,
            hasSalary = hasSalary,
            raw80cPaise = auto80c + inputs.extra80cPaise.coerceAtLeast(0L),
            raw80ccd1bPaise = if (inputs.nps80ccd1bPaise > 0L) inputs.nps80ccd1bPaise else autoNps,
            raw80dPaise = inputs.health80dPaise.coerceAtLeast(0L),
            savingsInterestPaise = savingsInterestPaise.coerceAtLeast(0L),
            raw24bPaise = if (inputs.homeLoan24bPaise > 0L) inputs.homeLoan24bPaise else autoHomeInterest,
            isSenior = inputs.isSeniorCitizen
        )

        val recommended = if (newRegime.totalTaxPaise <= oldRegime.totalTaxPaise) TaxRegime.NEW else TaxRegime.OLD
        val delta = kotlin.math.abs(oldRegime.totalTaxPaise - newRegime.totalTaxPaise)

        return TaxComparisonReport(
            annualSalaryPaise = salaryGross,
            savingsInterestPaise = savingsInterestPaise,
            autoEpfAndTaxSaving80cPaise = auto80c,
            autoNps80ccd1bPaise = autoNps,
            autoHomeLoan24bPaise = autoHomeInterest,
            newRegime = newRegime,
            oldRegime = oldRegime,
            recommendedRegime = recommended,
            annualTaxSavingsPaise = delta
        )
    }

    /** FY 2025-26 / 2026-27 New Tax Regime slabs + ₹75k standard deduction + ₹12L 87A rebate. */
    fun calculateNewRegime(grossIncomePaise: Long, hasSalary: Boolean = true): RegimeTaxBreakdown {
        val stdDed = if (hasSalary) min(grossIncomePaise, STD_DED_NEW) else 0L
        val taxable = (grossIncomePaise - stdDed).coerceAtLeast(0L)
        val slabTax = progressiveSlabTax(
            taxable,
            listOf(
                4L * LAKH to 0.0,
                8L * LAKH to 0.05,
                12L * LAKH to 0.10,
                16L * LAKH to 0.15,
                20L * LAKH to 0.20,
                24L * LAKH to 0.25,
                Long.MAX_VALUE to 0.30
            )
        )
        // Section 87A rebate (up to ₹60,000 when taxable <= ₹12L) + marginal relief just over ₹12L.
        val rebate = if (taxable <= 12L * LAKH) {
            min(slabTax, 6_000_000L)
        } else {
            val excessOver12L = taxable - 12L * LAKH
            val afterTax = slabTax - excessOver12L
            if (afterTax > 0L) afterTax else 0L
        }
        val baseTax = (slabTax - rebate).coerceAtLeast(0L)
        val surcharge = computeSurcharge(taxable, baseTax, newRegimeCap25 = true)
        val cess = ((baseTax + surcharge) * 0.04).roundToLong()
        val totalTax = baseTax + surcharge + cess
        val ratePct = if (grossIncomePaise > 0L) (totalTax * 100.0) / grossIncomePaise else 0.0
        val lines = buildList {
            if (stdDed > 0L) add(TaxDeductionLine("Std", "Standard Deduction (Salaried)", stdDed, STD_DED_NEW))
        }
        return RegimeTaxBreakdown(
            regime = TaxRegime.NEW,
            grossIncomePaise = grossIncomePaise,
            totalDeductionsPaise = stdDed,
            taxableIncomePaise = taxable,
            slabTaxPaise = slabTax,
            rebate87aPaise = rebate,
            surchargePaise = surcharge,
            cessPaise = cess,
            totalTaxPaise = totalTax,
            effectiveRatePercent = ratePct,
            deductions = lines
        )
    }

    fun calculateOldRegime(
        grossIncomePaise: Long,
        hasSalary: Boolean = true,
        raw80cPaise: Long = 0L,
        raw80ccd1bPaise: Long = 0L,
        raw80dPaise: Long = 0L,
        savingsInterestPaise: Long = 0L,
        raw24bPaise: Long = 0L,
        isSenior: Boolean = false
    ): RegimeTaxBreakdown {
        val stdDed = if (hasSalary) min(grossIncomePaise, STD_DED_OLD) else 0L
        val ded80c = min(raw80cPaise.coerceAtLeast(0L), CAP_80C)
        val dedNps = min(raw80ccd1bPaise.coerceAtLeast(0L), CAP_80CCD_1B)
        val cap80d = if (isSenior) CAP_80D_SENIOR else CAP_80D_REGULAR
        val ded80d = min(raw80dPaise.coerceAtLeast(0L), cap80d)
        val capTtaTtb = if (isSenior) CAP_80TTB else CAP_80TTA
        val dedSavings = min(savingsInterestPaise.coerceAtLeast(0L), capTtaTtb)
        val ded24b = min(raw24bPaise.coerceAtLeast(0L), CAP_24B)

        val totalDed = min(grossIncomePaise, stdDed + ded80c + dedNps + ded80d + dedSavings + ded24b)
        val taxable = (grossIncomePaise - totalDed).coerceAtLeast(0L)
        val zeroLimit = if (isSenior) 3L * LAKH else 25L * 1_000_000L / 10L // 2.5L
        val slabTax = progressiveSlabTax(
            taxable,
            listOf(
                zeroLimit to 0.0,
                5L * LAKH to 0.05,
                10L * LAKH to 0.20,
                Long.MAX_VALUE to 0.30
            )
        )
        val rebate = if (taxable <= 5L * LAKH) min(slabTax, 1_250_000L) else 0L
        val baseTax = (slabTax - rebate).coerceAtLeast(0L)
        val surcharge = computeSurcharge(taxable, baseTax, newRegimeCap25 = false)
        val cess = ((baseTax + surcharge) * 0.04).roundToLong()
        val totalTax = baseTax + surcharge + cess
        val ratePct = if (grossIncomePaise > 0L) (totalTax * 100.0) / grossIncomePaise else 0.0

        val lines = listOf(
            TaxDeductionLine("Std", "Standard Deduction", stdDed, STD_DED_OLD),
            TaxDeductionLine("80C", "Sec 80C (EPF, PPF, ELSS, Tax FD)", ded80c, CAP_80C),
            TaxDeductionLine("80CCD(1B)", "Sec 80CCD(1B) (NPS Tier-I)", dedNps, CAP_80CCD_1B),
            TaxDeductionLine("80D", "Sec 80D (Health Insurance)", ded80d, cap80d),
            TaxDeductionLine(if (isSenior) "80TTB" else "80TTA", "Savings Bank Interest", dedSavings, capTtaTtb),
            TaxDeductionLine("24(b)", "Home Loan Interest", ded24b, CAP_24B)
        )
        return RegimeTaxBreakdown(
            regime = TaxRegime.OLD,
            grossIncomePaise = grossIncomePaise,
            totalDeductionsPaise = totalDed,
            taxableIncomePaise = taxable,
            slabTaxPaise = slabTax,
            rebate87aPaise = rebate,
            surchargePaise = surcharge,
            cessPaise = cess,
            totalTaxPaise = totalTax,
            effectiveRatePercent = ratePct,
            deductions = lines
        )
    }

    private fun progressiveSlabTax(taxablePaise: Long, upperBoundToRate: List<Pair<Long, Double>>): Long {
        var prev = 0L
        var tax = 0.0
        for ((upper, rate) in upperBoundToRate) {
            if (taxablePaise <= prev) break
            val slice = min(taxablePaise, upper) - prev
            if (slice > 0L) tax += slice * rate
            prev = upper
        }
        return tax.roundToLong()
    }

    private fun computeSurcharge(taxablePaise: Long, baseTaxPaise: Long, newRegimeCap25: Boolean): Long {
        val crore = 100L * LAKH
        val rate = when {
            taxablePaise > 5L * crore -> if (newRegimeCap25) 0.25 else 0.37
            taxablePaise > 2L * crore -> 0.25
            taxablePaise > 1L * crore -> 0.15
            taxablePaise > 50L * LAKH -> 0.10
            else -> 0.0
        }
        return (baseTaxPaise * rate).roundToLong()
    }
}
