package com.example

import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.repository.DemoDataSeeder
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AnalyticsEngine
import com.example.domain.engine.CsvStatementEngine
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.TransactionParserEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenFinanceEngineTest {

    @Test
    fun `money formatter parses and formats Indian numbering accurately in paise`() {
        val paise = MoneyFormatter.parseRupeesToPaise("1,23,456.78")
        assertEquals(12345678L, paise)
        assertEquals("₹1,23,456.78", MoneyFormatter.formatPaise(paise!!))
        assertEquals("₹ •••••", MoneyFormatter.formatPaise(paise, masked = true))

        assertNull(MoneyFormatter.parsePositiveRupeesToPaise("0"))
        assertNull(MoneyFormatter.parsePositiveRupeesToPaise("-50"))
        assertEquals(0L, MoneyFormatter.parseNonNegativeRupeesToPaise("0"))
        assertNull(MoneyFormatter.parseNonNegativeRupeesToPaise("-10"))
    }

    @Test
    fun `accounting rules exclude transfers and CC bill payments from expenses and link refunds`() {
        val acct = AccountEntity(id = "a1", name = "HDFC", openingBalancePaise = 100_000_00L)
        val acct2 = AccountEntity(id = "a2", name = "SBI", openingBalancePaise = 0L)
        val card = CreditCardEntity(id = "c1", bankName = "HDFC", nickname = "Millennia", lastFourDigits = "1234", creditLimitPaise = 200_000_00L, statementBalancePaise = 10_000_00L)
        val now = System.currentTimeMillis()
        val monthKey = DateUtils.currentMonthKey(now)

        val txs = listOf(
            // Income: ₹50,000
            TransactionEntity(amountPaise = 50_000_00L, type = TransactionType.INCOME.name, accountId = "a1", timestampMillis = now),
            // Bank Expense: ₹5,000
            TransactionEntity(id = "exp_dining", amountPaise = 5_000_00L, type = TransactionType.EXPENSE.name, accountId = "a1", categoryId = "cat_food", timestampMillis = now),
            // Credit Card Expense: ₹2,000 (counts as monthly expense, adds to card unbilled, does NOT reduce bank balance)
            TransactionEntity(id = "exp_shop", amountPaise = 2_000_00L, type = TransactionType.EXPENSE.name, creditCardId = "c1", categoryId = "cat_shopping", timestampMillis = now),
            // Internal Transfer: ₹10,000 (does NOT count as income or expense)
            TransactionEntity(amountPaise = 10_000_00L, type = TransactionType.TRANSFER.name, accountId = "a1", destinationAccountId = "a2", timestampMillis = now),
            // CC Bill Payment: ₹4,000 (reduces bank balance AND reduces card liability, NOT counted as duplicate expense)
            TransactionEntity(amountPaise = 4_000_00L, type = TransactionType.TRANSFER.name, accountId = "a1", creditCardId = "c1", isCreditCardBillPayment = true, timestampMillis = now),
            // Linked Refund to exp_shop: ₹500 (nets Shopping category & budgets)
            TransactionEntity(amountPaise = 500_00L, type = TransactionType.REFUND.name, creditCardId = "c1", linkedTransactionId = "exp_shop", timestampMillis = now),
            // Reversed transaction: ₹9,999 (ignored)
            TransactionEntity(amountPaise = 9_999_00L, type = TransactionType.EXPENSE.name, accountId = "a1", status = TransactionStatus.REVERSED.name, timestampMillis = now)
        )

        val flow = AccountingEngine.computeMonthlyCashFlow(monthKey, txs)
        assertEquals(50_000_00L, flow.incomePaise)
        // Gross expense 5000 + 2000 = 7000; minus refund 500 = 6500
        assertEquals(6_500_00L, flow.expensePaise)

        // Bank a1: 100,000 + 50,000 - 5,000 - 10,000 - 4,000 = 131,000
        assertEquals(131_000_00L, AccountingEngine.computeAccountBalancePaise(acct, txs))
        assertEquals(10_000_00L, AccountingEngine.computeAccountBalancePaise(acct2, txs))

        // Card c1: statement 10,000 - bill payment 4,000 + unbilled (2,000 - 500) = 7,500
        val cardSummary = AccountingEngine.computeCreditCardSummary(card, txs, now)
        assertEquals(1_500_00L, cardSummary.unbilledPaise)
        assertEquals(7_500_00L, cardSummary.currentOutstandingPaise)

        // Linked refund reduces Shopping budget and Analytics categoryBreakdown
        val shoppingBudget = BudgetEntity(name = "Shopping", categoryId = "cat_shopping", monthKey = monthKey, limitPaise = 5_000_00L)
        val overallBudget = BudgetEntity(name = "Overall", categoryId = null, monthKey = monthKey, limitPaise = 10_000_00L)
        val txById = txs.associateBy { it.id }
        assertEquals(1_500_00L, AccountingEngine.computeMonthlyBudgetSpentPaise(shoppingBudget, txs, txById))
        assertEquals(6_500_00L, AccountingEngine.computeMonthlyBudgetSpentPaise(overallBudget, txs, txById))

        val breakdown = AnalyticsEngine.categoryBreakdown(monthKey, txs, DemoDataSeeder.defaultCategories())
        val shopSlice = breakdown.first { it.categoryId == "cat_shopping" }
        assertEquals(1_500_00L, shopSlice.amountPaise)
    }

    @Test
    fun `loan emi calculator generates schedule and prepayment savings`() {
        val loan = LoanEntity(
            name = "Test Loan",
            lender = "HDFC",
            originalPrincipalPaise = 500_000_00L,
            interestRateBps = 900, // 9.0%
            emiAmountPaise = LoanEmiCalculator.calculateMonthlyEmiPaise(500_000_00L, 900, 36),
            startDateMillis = System.currentTimeMillis(),
            tenureMonths = 36,
            paidInstallments = 6
        )
        val schedule = LoanEmiCalculator.generateSchedule(loan)
        assertEquals(36, schedule.size)
        assertEquals(0L, schedule.last().closingBalancePaise)

        val noPrepay = LoanEmiCalculator.simulateEarlyRepayment(loan, extraMonthlyPaise = 0L, lumpSumPrepaymentPaise = 0L)
        assertEquals(0, noPrepay.monthsSaved)

        val prepay = LoanEmiCalculator.simulateEarlyRepayment(loan, extraMonthlyPaise = 5_000_00L, lumpSumPrepaymentPaise = 50_000_00L)
        assertTrue(prepay.monthsSaved > 0)
        assertTrue(prepay.interestSavedPaise > 0L)

        val verifiedLoan = loan.copy(verifiedOutstandingPaise = 400_000_00L)
        val nextPrincipal = LoanEmiCalculator.nextInstallmentPrincipalPaise(verifiedLoan)
        assertTrue(nextPrincipal > 0L)
        assertTrue(nextPrincipal < verifiedLoan.emiAmountPaise)
    }

    @Test
    fun `parser ignores OTPs and detects Indian UPI debits and duplicates`() {
        val cats = DemoDataSeeder.defaultCategories()
        assertEquals(20, cats.size)

        val otp = TransactionParserEngine.parseText(
            "482910 is your OTP for INR 5,000 transaction. Do not share.",
            "HDFC",
            cats
        )
        assertNull(otp)

        val upi = TransactionParserEngine.parseText(
            "INR 445.00 debited from A/c XX4821 via UPI to Swiggy. Avl Bal: INR 42,310.50",
            "HDFC Bank",
            cats
        )
        assertNotNull(upi)
        assertEquals(445_00L, upi!!.amountPaise)
        assertEquals(DetectionDirection.DEBIT, upi.direction)
        assertEquals("XX4821", upi.accountHint)
        assertTrue(upi.confidencePercent >= 90)

        val now = System.currentTimeMillis()
        val existing = listOf(
            TransactionEntity(
                id = "existing_1",
                amountPaise = 445_00L,
                type = TransactionType.EXPENSE.name,
                merchant = "Swiggy",
                timestampMillis = now - 60_000L
            )
        )
        val dupId = TransactionParserEngine.findDuplicateTransactionId(upi, now, existing)
        assertEquals("existing_1", dupId)
    }

    @Test
    fun `csv importer parses valid statement rows`() {
        val csv = """
            Date,Description,Debit,Credit
            2026-11-01,TechCorp Salary,,112500.00
            2026-11-03,Blinkit Groceries,1420.50,
        """.trimIndent()
        val detections = CsvStatementEngine.parseCsvToDetections(csv, DemoDataSeeder.defaultCategories(), emptyList())
        assertEquals(2, detections.size)
        assertEquals(112500_00L, detections[0].amountPaise)
        assertEquals(DetectionDirection.CREDIT.name, detections[0].direction)
        assertEquals(1420_50L, detections[1].amountPaise)
        assertEquals(DetectionDirection.DEBIT.name, detections[1].direction)
    }
}
