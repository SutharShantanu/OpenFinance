package com.example

import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.DebtPosition
import com.example.domain.engine.InvestmentEngine
import com.example.domain.engine.SplitupTotals
import org.junit.Assert.assertEquals
import org.junit.Test

class DebtPositionTest {
    private fun tx(cat: String, type: TransactionType, rupees: Long) =
        TransactionEntity(amountPaise = rupees * 100, type = type.name, categoryId = cat, merchant = "x", description = "", paymentMethod = "UPI", source = "MANUAL", status = "CONFIRMED")

    @Test
    fun lentComesBackAndBorrowedGetsRepaid() {
        val (lent, borrowed) = AccountingEngine.lendingPositions(
            listOf(
                tx("cat_lent", TransactionType.EXPENSE, 5000),     // lent 5000
                tx("cat_lent", TransactionType.INCOME, 2000),      // 2000 back
                tx("cat_settlement", TransactionType.INCOME, 500), // 500 settled
                tx("cat_borrowed", TransactionType.INCOME, 3000),  // borrowed 3000
                tx("cat_borrowed", TransactionType.EXPENSE, 1000)  // repaid 1000
            )
        )
        assertEquals(250_000L, lent)
        assertEquals(200_000L, borrowed)
    }

    @Test
    fun splitupBalancesAddToMoneyLentAndOwed() {
        val txs = listOf(tx("cat_lent", TransactionType.EXPENSE, 5000))
        val splitup = SplitupTotals(owedPaise = 869_040, owePaise = 477_670, updatedMillis = 1)
        val p = AccountingEngine.debtPosition(emptyList(), emptyList(), emptyList(), txs, splitup)
        assertEquals(500_000L + 869_040L, p.lentPaise)
        assertEquals(477_670L, p.borrowedPaise)
        val nw = InvestmentEngine.computeNetWorthBreakdown(emptyList(), emptyList(), emptyList(), txs, emptyList(), emptyList(), splitup = splitup)
        assertEquals(p.lentPaise, nw.lentReceivablesPaise)
        assertEquals(p.borrowedPaise, nw.borrowedPayablesPaise)
    }

    @Test
    fun coverageIsSavingsOverDebt() {
        val p = DebtPosition(cashPaise = 10_000_00, lentPaise = 2_000_00, cardDebtPaise = 20_000_00, loansLeftPaise = 100_000_00, borrowedPaise = 0)
        assertEquals(10, p.coveragePercent) // 12k of 120k
        assertEquals(-108_000_00L, p.netPaise)
    }

    /** Home, the widget and financial health use one figure, net worth the other. They must agree on money between people. */
    @Test
    fun iousCountOnceAndAgreeWithNetWorth() {
        val first = tx("cat_lent", TransactionType.EXPENSE, 5000)
        val debts = listOf(
            PersonDebtEntity(personName = "A", direction = "LENT", amountPaise = 500_000, settledPaise = 200_000, linkedTransactionId = first.id),
            PersonDebtEntity(personName = "B", direction = "BORROWED", amountPaise = 100_000),
            PersonDebtEntity(personName = "Gone", direction = "LENT", amountPaise = 900_000, isDeleted = true)
        )
        val txs = listOf(
            first,
            tx("cat_borrowed", TransactionType.INCOME, 3000),
            // A paid 2000 back into an account. That isn't the user repaying the 3000.
            tx("cat_settlement", TransactionType.TRANSFER, 2000).copy(paymentTarget = "iou:a")
        )
        val splitup = SplitupTotals(owedPaise = 10_000, owePaise = 5_000, updatedMillis = 1)
        val p = AccountingEngine.debtPosition(emptyList(), emptyList(), emptyList(), txs, splitup, debts)
        assertEquals(300_000L + 10_000L, p.lentPaise)
        assertEquals(300_000L + 100_000L + 5_000L, p.borrowedPaise)
        val nw = InvestmentEngine.computeNetWorthBreakdown(emptyList(), emptyList(), emptyList(), txs, emptyList(), debts, splitup = splitup)
        assertEquals(p.lentPaise, nw.lentReceivablesPaise)
        assertEquals(p.borrowedPaise, nw.borrowedPayablesPaise)
    }
}
