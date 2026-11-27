package com.example

import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.domain.engine.BillKind
import com.example.domain.engine.BillPlanner
import com.example.domain.engine.CreditCardSummary
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillPlannerTest {

    private fun at(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 10, 0) }.timeInMillis

    @Test
    fun splitsBillsIntoThisAndNextMonth() {
        val now = at(2026, 11, 27)
        val rent = RecurringPaymentEntity(title = "Rent", amountPaise = 1_000_000, nextDueDateMillis = at(2026, 11, 30))
        val card = CreditCardSummary(
            card = CreditCardEntity(bankName = "HDFC", nickname = "", lastFourDigits = "1111", creditLimitPaise = 0, billingDayOfMonth = 20, dueDayOfMonth = 10),
            unbilledPaise = 50_000, currentOutstandingPaise = 200_000, utilizationPercent = 0, nextDueDateMillis = at(2026, 12, 10)
        )
        val loan = LoanEntity(
            name = "Bike", lender = "X", originalPrincipalPaise = 1, interestRateBps = 0, emiAmountPaise = 300_000,
            startDateMillis = now, tenureMonths = 12, paidInstallments = 2, paymentDayOfMonth = 5
        )
        val m = BillPlanner.group(listOf(rent), listOf(card), listOf(loan), now)

        // Nov: rent on the 30th. Dec: rent again, card bill (10th), EMI (5th). Jan holds the card estimate.
        assertEquals(listOf("Rent"), m.thisMonth.map { it.title })
        assertEquals(1_000_000L, m.thisMonthTotalPaise)
        assertTrue(m.nextMonth.any { it.kind == BillKind.CARD && it.amountPaise == 200_000L && !it.estimated })
        assertTrue(m.nextMonth.any { it.kind == BillKind.EMI && it.amountPaise == 300_000L })
        assertTrue(m.nextMonth.any { it.title == "Rent" })
        assertTrue(m.nextMonth.none { it.estimated })
    }
}
