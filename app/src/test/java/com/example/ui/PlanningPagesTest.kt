package com.example.ui

import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AmortizationRow
import com.example.ui.screens.home.BudgetProgressUi
import com.example.ui.screens.planning.EmiState
import com.example.ui.screens.planning.budgetEntries
import com.example.ui.screens.planning.budgetTotals
import com.example.ui.screens.planning.cardLimitUsedPaise
import com.example.ui.screens.planning.emiStates
import com.example.ui.screens.planning.repaidPercent
import com.example.ui.screens.planning.weeklySpend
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
}
