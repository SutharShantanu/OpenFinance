package com.example.ui

import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AmortizationRow
import com.example.ui.screens.home.BudgetProgressUi
import com.example.ui.screens.planning.EmiState
import com.example.ui.screens.planning.billDaysInMonth
import com.example.ui.screens.planning.billPayments
import com.example.ui.screens.planning.budgetEntries
import com.example.ui.screens.planning.budgetTotals
import com.example.ui.screens.planning.cardLimitUsedPaise
import com.example.ui.screens.planning.emiStates
import com.example.ui.screens.planning.repaidPercent
import com.example.ui.screens.planning.weeklySpend
import com.example.ui.screens.planning.withDayOfMonth
import com.example.ui.screens.planning.withTarget
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanningPagesTest {
    private fun day(d: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, d, 12, 0) }.timeInMillis
    private fun tx(id: String, paise: Long, d: Int, cat: String?, type: TransactionType = TransactionType.EXPENSE, linked: String? = null) =
        TransactionEntity(id = id, amountPaise = paise, timestampMillis = day(d), categoryId = cat, type = type.name, linkedTransactionId = linked)

    @Test
    fun `budget entries add up to the spent total, with splits and refunds`() {
        val budget = BudgetEntity(name = "Food", categoryId = "food", monthKey = "2026-12", limitPaise = 100_000)
        val txs = listOf(
            tx("a", 10_000, 1, "food"),
            tx("split", 9_000, 8, "shop"),
            tx("other", 5_000, 9, "shop"),
            tx("refund", 2_000, 31, null, TransactionType.REFUND, linked = "a")
        )
        val splits = listOf(
            TransactionSplitEntity(transactionId = "split", categoryId = "food", amountPaise = 4_000),
            TransactionSplitEntity(transactionId = "split", categoryId = "shop", amountPaise = 5_000)
        )
        val byId = txs.associateBy { it.id }
        val entries = budgetEntries(budget, txs, byId, splits)
        assertEquals(mapOf("a" to 10_000L, "split" to 4_000L, "refund" to -2_000L), entries.associate { it.tx.id to it.paise })
        assertEquals(AccountingEngine.computeMonthlyBudgetSpentPaise(budget, txs, byId, splits), entries.sumOf { it.paise })
        assertEquals(listOf(10_000L, 4_000L, 0L, 0L), weeklySpend(entries))
    }

    @Test
    fun `overall budget is not added to category budgets`() {
        fun bp(cat: String?, spent: Long, limit: Long) =
            BudgetProgressUi(BudgetEntity(name = "b", categoryId = cat, monthKey = "2026-12", limitPaise = limit), spent, limit, 0)
        assertEquals(300L to 1_000L, budgetTotals(listOf(bp("x", 100, 400), bp("y", 200, 600))))
        assertEquals(500L to 2_000L, budgetTotals(listOf(bp(null, 500, 2_000), bp("x", 100, 400))))
    }

    private fun loan(paid: Int, verified: Long?, type: LoanType = LoanType.PERSONAL, lender: String = "SBI") = LoanEntity(
        name = "L", lender = lender, loanType = type.name, originalPrincipalPaise = 1_200_000, verifiedOutstandingPaise = verified,
        interestRateBps = 0, emiAmountPaise = 100_000, startDateMillis = day(1), tenureMonths = 12, paidInstallments = paid
    )

    @Test
    fun `loan repaid percent and card limit use outstanding balances`() {
        assertEquals(25, repaidPercent(listOf(loan(3, 900_000))))
        assertEquals(0, repaidPercent(emptyList()))
        val card = CreditCardEntity(bankName = "HDFC", nickname = "M", lastFourDigits = "1234", creditLimitPaise = 5_000_000, statementBalancePaise = 50_000)
        val cs = AccountingEngine.computeCreditCardSummary(card, emptyList())
        val emi = loan(3, 900_000, LoanType.CREDIT_CARD_EMI, "HDFC ••1234")
        assertEquals(950_000L, cardLimitUsedPaise(cs, listOf(emi, loan(3, 900_000))))
    }

    @Test
    fun `schedule marks one upcoming EMI and flags missed ones`() {
        fun row(n: Int, d: Int, paid: Boolean) = AmortizationRow(n, day(d), 1, 1, 0, 0, paid)
        assertEquals(
            listOf(EmiState.PAID, EmiState.OVERDUE, EmiState.UPCOMING, EmiState.SCHEDULED),
            emiStates(listOf(row(1, 1, true), row(2, 5, false), row(3, 20, false), row(4, 25, false)), day(10))
        )
    }

    private fun bill(freq: RecurrenceFrequency, y: Int, m: Int, d: Int) = RecurringPaymentEntity(
        id = "b", title = "Rent", amountPaise = 1, frequency = freq.name,
        nextDueDateMillis = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 9, 0) }.timeInMillis
    )

    @Test
    fun `calendar shows bills only in the months they fall in`() {
        val quarterly = bill(RecurrenceFrequency.QUARTERLY, 2026, 12, 31)
        assertEquals(listOf(31), billDaysInMonth(quarterly, "2026-12"))
        assertEquals(emptyList<Int>(), billDaysInMonth(quarterly, "2027-01"))
        assertEquals(listOf(31), billDaysInMonth(quarterly, "2027-03"))
        assertEquals(listOf(30), billDaysInMonth(quarterly, "2026-09"))
        assertEquals(listOf(28), billDaysInMonth(bill(RecurrenceFrequency.MONTHLY, 2026, 12, 31), "2027-02"))
        assertEquals(emptyList<Int>(), billDaysInMonth(bill(RecurrenceFrequency.YEARLY, 2026, 12, 5), "2027-11"))
        val weekly = bill(RecurrenceFrequency.WEEKLY, 2026, 12, 30)
        assertEquals(listOf(2, 9, 16, 23, 30), billDaysInMonth(weekly, "2026-12"))
        assertEquals(listOf(6, 13, 20, 27), billDaysInMonth(weekly, "2027-01"))
        assertEquals(listOf(4, 11, 18, 25), billDaysInMonth(weekly, "2026-11"))
    }

    @Test
    fun `bill history takes linked and recorded payments, not another bill's`() {
        val txs = listOf(
            tx("linked", 1, 1, null).copy(paymentTarget = "bill:b"),
            tx("recorded", 1, 2, null).copy(paymentTarget = "bill:b@2026-12-02"),
            tx("named", 1, 3, null).copy(merchant = "House Rent"),
            tx("other", 1, 4, null).copy(merchant = "Rent", paymentTarget = "bill:bb"),
            tx("deleted", 1, 5, null).copy(paymentTarget = "bill:b", isDeleted = true)
        )
        assertEquals(listOf("named", "recorded", "linked"), billPayments(bill(RecurrenceFrequency.MONTHLY, 2026, 12, 1), txs).map { it.id })
    }

    @Test
    fun `changing a goal target completes or reopens it`() {
        val goal = SavingsGoalEntity(name = "Trip", targetAmountPaise = 1_000, savedAmountPaise = 600, deadlineMillis = day(31))
        val done = goal.withTarget(500, now = 7)
        assertEquals(true to 7L, done.isCompleted to done.completedAtMillis)
        assertEquals(7L, done.withTarget(400, now = 9).completedAtMillis)
        assertEquals(false to null, done.withTarget(700, now = 9).let { it.isCompleted to it.completedAtMillis })
    }

    @Test
    fun `changing a due day keeps month and year`() {
        val feb = Calendar.getInstance().apply { clear(); set(2027, Calendar.FEBRUARY, 10, 9, 0) }.timeInMillis
        val moved = Calendar.getInstance().apply { timeInMillis = feb.withDayOfMonth(31) }
        assertEquals(listOf(2027, Calendar.FEBRUARY, 28), listOf(Calendar.YEAR, Calendar.MONTH, Calendar.DAY_OF_MONTH).map(moved::get))
    }
}
