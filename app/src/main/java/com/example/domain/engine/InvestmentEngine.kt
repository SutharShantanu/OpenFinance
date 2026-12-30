package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.CompoundingFrequency
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.FdPayoutMode
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.remainingPaise
import com.example.platform.detection.PfSnapshot
import java.util.Locale
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class InvestmentValuation(
    val investment: InvestmentEntity,
    val currentValuePaise: Long,
    val investedPaise: Long,
    val gainOrAccruedPaise: Long,
    val projectedMaturityPaise: Long?,
    val periodicPayoutPaise: Long?,
    val annualizedYieldBps: Int
)

data class AccountInterestEstimate(
    val account: AccountEntity,
    val balancePaise: Long,
    val rateBps: Int,
    val estimatedAnnualInterestPaise: Long,
    val estimatedQuarterlyInterestPaise: Long
)

data class NetWorthAssetSlice(
    val id: String,
    val label: String,
    val amountPaise: Long
)

data class NetWorthBreakdown(
    val liquidBankAndCashPaise: Long,
    val fixedDepositsPaise: Long,
    val epfAndPpfPaise: Long,
    val npsAndMarketPaise: Long,
    val otherInvestmentsPaise: Long,
    val lentReceivablesPaise: Long,
    val totalAssetsPaise: Long,
    val cardDebtPaise: Long,
    val loanDebtPaise: Long,
    val borrowedPayablesPaise: Long,
    val totalLiabilitiesPaise: Long,
    val netWorthPaise: Long,
    val assetSlices: List<NetWorthAssetSlice>,
    val annualSavingsInterestPaise: Long
)

object InvestmentEngine {

    private const val MS_PER_DAY = 86_400_000.0
    private const val DAYS_PER_YEAR = 365.25
    const val DEFAULT_EPF_RATE_BPS = 825

    fun defaultSavingsRateBps(institutionOrName: String): Int {
        val k = institutionOrName.lowercase(Locale.ROOT)
        return when {
            "idfc" in k -> 500
            "au " in k || "aubank" in k || "au small" in k -> 450
            "indusind" in k || "yes bank" in k -> 400
            "kotak" in k || "rbl" in k -> 350
            "federal" in k -> 325
            "hdfc" in k || "icici" in k || "axis" in k -> 300
            "sbi" in k || "state bank" in k || "baroda" in k || "pnb" in k || "canara" in k -> 270
            else -> 300
        }
    }

    fun effectiveSavingsRateBps(account: AccountEntity): Int =
        if (account.interestRateBps > 0) account.interestRateBps
        else defaultSavingsRateBps("${account.institution} ${account.name}")

    fun estimateSavingsInterest(
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>
    ): List<AccountInterestEstimate> {
        val eligibleTypes = setOf(AccountType.SAVINGS.name, AccountType.DIGITAL_WALLET.name)
        return accounts
            .filter { !it.isDeleted && !it.isArchived && it.type in eligibleTypes }
            .map { acc ->
                val balance = AccountingEngine.computeAccountBalancePaise(acc, transactions).coerceAtLeast(0L)
                val rateBps = effectiveSavingsRateBps(acc)
                val annual = (balance * rateBps) / 10_000L
                val quarterly = annual / 4L
                AccountInterestEstimate(
                    account = acc,
                    balancePaise = balance,
                    rateBps = rateBps,
                    estimatedAnnualInterestPaise = annual,
                    estimatedQuarterlyInterestPaise = quarterly
                )
            }
    }

    fun evaluateInvestment(
        inv: InvestmentEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): InvestmentValuation {
        val kind = runCatching { InvestmentKind.valueOf(inv.kind) }.getOrDefault(InvestmentKind.OTHER)
        return when (kind) {
            InvestmentKind.FD -> evaluateFd(inv, nowMillis)
            InvestmentKind.EPF, InvestmentKind.PPF -> evaluateContributionCorpus(inv, nowMillis)
            InvestmentKind.NPS, InvestmentKind.MUTUAL_FUND, InvestmentKind.STOCK -> evaluateMarketInstrument(inv)
            InvestmentKind.OTHER -> InvestmentValuation(
                investment = inv,
                currentValuePaise = max(0L, inv.currentValuePaise),
                investedPaise = max(0L, inv.principalPaise),
                gainOrAccruedPaise = inv.currentValuePaise - inv.principalPaise,
                projectedMaturityPaise = null,
                periodicPayoutPaise = null,
                annualizedYieldBps = inv.interestRateBps
            )
        }
    }

    private fun evaluateFd(inv: InvestmentEntity, nowMillis: Long): InvestmentValuation {
        val principal = max(0L, inv.principalPaise)
        val rate = (inv.interestRateBps / 10_000.0).coerceAtLeast(0.0)
        val freq = runCatching { CompoundingFrequency.valueOf(inv.compounding) }
            .getOrDefault(CompoundingFrequency.QUARTERLY)
        val payout = runCatching { FdPayoutMode.valueOf(inv.payoutMode) }
            .getOrDefault(FdPayoutMode.CUMULATIVE)
        val n = freq.periodsPerYear.coerceAtLeast(1)
        val effectiveEndNow = inv.maturityMillis?.let { minOf(nowMillis, it) } ?: nowMillis
        val elapsedYears = ((effectiveEndNow - inv.startMillis).coerceAtLeast(0L) / MS_PER_DAY) / DAYS_PER_YEAR
        val totalTenureYears = inv.maturityMillis?.let {
            ((it - inv.startMillis).coerceAtLeast(0L) / MS_PER_DAY) / DAYS_PER_YEAR
        } ?: 1.0

        return if (payout == FdPayoutMode.CUMULATIVE) {
            val currentVal = if (rate > 0.0 && elapsedYears > 0.0) {
                (principal * (1.0 + rate / n).pow(n * elapsedYears)).roundToLong()
            } else {
                principal
            }
            val projectedMaturity = if (inv.maturityMillis != null) {
                (principal * (1.0 + rate / n).pow(n * totalTenureYears)).roundToLong()
            } else {
                null
            }
            InvestmentValuation(
                investment = inv,
                currentValuePaise = currentVal,
                investedPaise = principal,
                gainOrAccruedPaise = currentVal - principal,
                projectedMaturityPaise = projectedMaturity,
                periodicPayoutPaise = null,
                annualizedYieldBps = inv.interestRateBps
            )
        } else {
            val annualInterest = (principal * rate).roundToLong()
            val periods = if (payout == FdPayoutMode.MONTHLY_PAYOUT) 12 else 4
            val periodic = annualInterest / periods
            val paidSoFar = (annualInterest * elapsedYears).roundToLong()
            val maturityTotal = inv.maturityMillis?.let { principal + (annualInterest * totalTenureYears).roundToLong() }
            InvestmentValuation(
                investment = inv,
                currentValuePaise = principal,
                investedPaise = principal,
                gainOrAccruedPaise = paidSoFar,
                projectedMaturityPaise = maturityTotal,
                periodicPayoutPaise = periodic,
                annualizedYieldBps = inv.interestRateBps
            )
        }
    }

    private fun evaluateContributionCorpus(inv: InvestmentEntity, nowMillis: Long): InvestmentValuation {
        val baseCorpus = max(inv.principalPaise, inv.currentValuePaise)
        val rateBps = if (inv.interestRateBps > 0) inv.interestRateBps else DEFAULT_EPF_RATE_BPS
        val monthlyRate = (rateBps / 10_000.0) / 12.0
        val monthsElapsed = (((nowMillis - inv.startMillis).coerceAtLeast(0L) / MS_PER_DAY) / 30.4375).toInt()
        val monthlyAddition = (inv.monthlyContributionPaise + inv.employerContributionPaise).coerceAtLeast(0L)

        var corpus = inv.principalPaise.toDouble()
        for (m in 0 until monthsElapsed) {
            corpus = corpus * (1.0 + monthlyRate) + monthlyAddition
        }
        val computedVal = if (monthsElapsed > 0) corpus.roundToLong() else baseCorpus
        val currentVal = max(baseCorpus, computedVal)
        val contributed = inv.principalPaise + (monthlyAddition * monthsElapsed)

        // 1-year ahead projection
        var nextYear = currentVal.toDouble()
        for (m in 0 until 12) {
            nextYear = nextYear * (1.0 + monthlyRate) + monthlyAddition
        }
        return InvestmentValuation(
            investment = inv,
            currentValuePaise = currentVal,
            investedPaise = contributed,
            gainOrAccruedPaise = currentVal - contributed,
            projectedMaturityPaise = nextYear.roundToLong(),
            periodicPayoutPaise = monthlyAddition.takeIf { it > 0L },
            annualizedYieldBps = rateBps
        )
    }

    private fun evaluateMarketInstrument(inv: InvestmentEntity): InvestmentValuation {
        val computedByNav = if (inv.units > 0.0 && inv.navPaise > 0L) {
            (inv.units * inv.navPaise).roundToLong()
        } else {
            inv.currentValuePaise
        }
        val currentVal = max(0L, computedByNav)
        val invested = max(0L, inv.principalPaise)
        return InvestmentValuation(
            investment = inv,
            currentValuePaise = currentVal,
            investedPaise = invested,
            gainOrAccruedPaise = currentVal - invested,
            projectedMaturityPaise = null,
            periodicPayoutPaise = inv.monthlyContributionPaise.takeIf { it > 0L },
            annualizedYieldBps = inv.interestRateBps
        )
    }

    /** Parses mfapi.in / NPS JSON payload `{"data":[{"date":"dd-MM-yyyy","nav":"123.4567"}]}` into paise. */
    fun parseNavResponsePaise(jsonText: String): Long? = runCatching {
        val root = Json.parseToJsonElement(jsonText).jsonObject
        val first = root["data"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
        val navStr = first["nav"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@runCatching null
        val navDouble = navStr.toDoubleOrNull() ?: return@runCatching null
        if (navDouble <= 0.0) null else (navDouble * 100.0).roundToLong()
    }.getOrNull()

    fun buildEpfSeedFromSmsAndSalary(
        existing: List<InvestmentEntity>,
        pfSnapshot: PfSnapshot?,
        latestSalary: SalaryRecordEntity?
    ): InvestmentEntity? {
        val alreadyHasEpf = existing.any { !it.isDeleted && it.kind == InvestmentKind.EPF.name }
        if (alreadyHasEpf) return null
        val corpus = pfSnapshot?.balancePaise ?: 0L
        val empPf = latestSalary?.pfContributionPaise ?: (pfSnapshot?.contributions?.firstOrNull()?.amountPaise ?: 0L)
        if (corpus <= 0L && empPf <= 0L) return null
        return InvestmentEntity(
            kind = InvestmentKind.EPF.name,
            name = latestSalary?.employerName?.takeIf { it.isNotBlank() }?.let { "$it EPF" } ?: "EPF Passbook",
            institution = "EPFO",
            principalPaise = corpus,
            currentValuePaise = corpus,
            interestRateBps = DEFAULT_EPF_RATE_BPS,
            compounding = CompoundingFrequency.YEARLY.name,
            startMillis = pfSnapshot?.balanceAtMillis ?: System.currentTimeMillis(),
            monthlyContributionPaise = empPf,
            employerContributionPaise = empPf,
            isTaxSaving = true
        )
    }

    const val PF_PAGE_ID = "pf_page_balance"

    /**
     * Investments as they count in net worth. When the PF page has a balance, it stands in for every EPF investment,
     * so provident fund counts exactly once. PPF and everything else stay as they are, and nothing stored changes.
     */
    fun forNetWorth(investments: List<InvestmentEntity>, pfBalance: PfBalance?, nowMillis: Long = System.currentTimeMillis()): List<InvestmentEntity> {
        if (pfBalance == null) return investments
        val (epf, others) = investments.partition { it.kind == InvestmentKind.EPF.name && !it.isDeleted }
        val total = max(0L, pfBalance.totalPaise)
        return others + InvestmentEntity(
            id = PF_PAGE_ID, kind = InvestmentKind.EPF.name, name = "Provident fund", institution = "EPFO", principalPaise = total, currentValuePaise = total,
            // Starts today, so no growth is estimated on top of the worked-out balance.
            startMillis = nowMillis, monthlyContributionPaise = epf.sumOf { it.monthlyContributionPaise }, employerContributionPaise = epf.sumOf { it.employerContributionPaise }
        )
    }

    fun computeNetWorthBreakdown(
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        investments: List<InvestmentEntity>,
        personDebts: List<PersonDebtEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        splitup: SplitupTotals = SplitupTotals()
    ): NetWorthBreakdown {
        val liveAccounts = accounts.filter { !it.isDeleted && !it.isArchived }
        var bankCash = 0L
        var accountFds = 0L
        var accountInvestments = 0L

        for (acc in liveAccounts) {
            val bal = AccountingEngine.computeAccountBalancePaise(acc, transactions)
            when (acc.type) {
                AccountType.FIXED_DEPOSIT.name -> accountFds += bal
                AccountType.INVESTMENT.name -> accountInvestments += bal
                else -> bankCash += bal
            }
        }

        val liveInv = investments.filter { !it.isDeleted }
        var invFds = 0L
        var epfPpf = 0L
        var npsMarket = 0L
        var otherInv = 0L
        for (inv in liveInv) {
            val v = evaluateInvestment(inv, nowMillis).currentValuePaise
            when (runCatching { InvestmentKind.valueOf(inv.kind) }.getOrDefault(InvestmentKind.OTHER)) {
                InvestmentKind.FD -> invFds += v
                InvestmentKind.EPF, InvestmentKind.PPF -> epfPpf += v
                InvestmentKind.NPS, InvestmentKind.MUTUAL_FUND, InvestmentKind.STOCK -> npsMarket += v
                InvestmentKind.OTHER -> otherInv += v
            }
        }

        val totalFds = accountFds + invFds
        val totalMarket = accountInvestments + npsMarket

        // Avoid double-counting if PersonDebt records point to transactions already in cat_lent/cat_borrowed.
        val linkedIds = personDebts.filter { !it.isDeleted }.mapNotNull { it.linkedTransactionId }.toSet()
        val unlinkedTxs = transactions.filter { it.id !in linkedIds }
        val (txLent, txBorrowed) = AccountingEngine.lendingPositions(unlinkedTxs, splitup)
        val personLent = personDebts.filter { !it.isDeleted && it.direction == DebtDirection.LENT.name }
            .sumOf { it.remainingPaise }
        val personBorrowed = personDebts.filter { !it.isDeleted && it.direction == DebtDirection.BORROWED.name }
            .sumOf { it.remainingPaise }
        val totalLent = txLent + personLent
        val totalBorrowed = txBorrowed + personBorrowed

        val cardDebt = cards.filter { !it.isDeleted }
            .sumOf { AccountingEngine.computeCreditCardSummary(it, transactions, nowMillis).currentOutstandingPaise }
        val loanDebt = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
            .sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }

        val totalAssets = bankCash + totalFds + epfPpf + totalMarket + otherInv + totalLent
        val totalLiabilities = cardDebt + loanDebt + totalBorrowed
        val slices = listOf(
            NetWorthAssetSlice("cash", "Bank & Cash", max(0L, bankCash)),
            NetWorthAssetSlice("fd", "Fixed Deposits", max(0L, totalFds)),
            NetWorthAssetSlice("epf", if (liveInv.any { it.kind == InvestmentKind.PPF.name }) "EPF & PPF" else "EPFO", max(0L, epfPpf)),
            NetWorthAssetSlice("market", "NPS / MF / Stocks", max(0L, totalMarket)),
            NetWorthAssetSlice("other", "Other Assets", max(0L, otherInv)),
            NetWorthAssetSlice("lent", "Lent Receivables", max(0L, totalLent))
        ).filter { it.amountPaise > 0L }

        val annualSavingsInt = estimateSavingsInterest(liveAccounts, transactions)
            .sumOf { it.estimatedAnnualInterestPaise }

        return NetWorthBreakdown(
            liquidBankAndCashPaise = bankCash,
            fixedDepositsPaise = totalFds,
            epfAndPpfPaise = epfPpf,
            npsAndMarketPaise = totalMarket,
            otherInvestmentsPaise = otherInv,
            lentReceivablesPaise = totalLent,
            totalAssetsPaise = totalAssets,
            cardDebtPaise = cardDebt,
            loanDebtPaise = loanDebt,
            borrowedPayablesPaise = totalBorrowed,
            totalLiabilitiesPaise = totalLiabilities,
            netWorthPaise = totalAssets - totalLiabilities,
            assetSlices = slices,
            annualSavingsInterestPaise = annualSavingsInt
        )
    }
}
