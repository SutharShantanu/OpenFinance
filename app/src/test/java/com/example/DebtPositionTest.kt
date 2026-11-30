package com.example

import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.DebtPosition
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
    fun coverageIsSavingsOverDebt() {
        val p = DebtPosition(cashPaise = 10_000_00, lentPaise = 2_000_00, cardDebtPaise = 20_000_00, loansLeftPaise = 100_000_00, borrowedPaise = 0)
        assertEquals(10, p.coveragePercent) // 12k of 120k
        assertEquals(-108_000_00L, p.netPaise)
    }
}
