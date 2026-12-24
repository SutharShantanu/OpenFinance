package com.example.platform.schedule

import com.example.data.local.entity.CreditCardEntity
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleAndBillTest {
    private fun at(month: Int, day: Int, hour: Int = 10, minute: Int = 0, year: Int = 2026) =
        Calendar.getInstance().apply { clear(); set(year, month, day, hour, minute) }.timeInMillis

    @Test
    fun dailyRunIsTheNextTimeTheClockShowsIt() {
        val noon = 12 * 60
        assertEquals(at(Calendar.DECEMBER, 24, 12), TaskScheduler.nextRunAt(noon, at(Calendar.DECEMBER, 24, 9)))
        assertEquals(at(Calendar.DECEMBER, 25, 12), TaskScheduler.nextRunAt(noon, at(Calendar.DECEMBER, 24, 12)))
        assertEquals(at(Calendar.JANUARY, 1, 12, year = 2027), TaskScheduler.nextRunAt(noon, at(Calendar.DECEMBER, 31, 13)))
    }

    private val spend = SmsMessage("AX-SBICRD-S", "Rs.12,360.00 spent on your SBI Credit Card ending 1234 at SHOP on 14/12/26.", at(Calendar.DECEMBER, 14))
    private fun credBill(last4: String) = SmsMessage(
        "TX-CREDIN-S",
        "Your credit card bill for SBI XXXX-$last4 has been generated.\n\nTotal amount: INR 22,096.00\nDue date: January 12, 2027\n\nTap on the link to pay: https://example.com - CRED",
        at(Calendar.DECEMBER, 24)
    )

    @Test
    fun credBillMessageUpdatesAKnownCard() {
        val card = SmsInsightEngine.analyze(listOf(spend, credBill("1234"))).cards.single()
        assertEquals(22_096_00L, card.statementTotalDuePaise)
        assertEquals(0L, card.unbilledPaise)
        val due = Calendar.getInstance().apply { timeInMillis = card.dueDateMillis!! }
        assertEquals(listOf(2027, Calendar.JANUARY, 12), listOf(due.get(Calendar.YEAR), due.get(Calendar.MONTH), due.get(Calendar.DAY_OF_MONTH)))
        // After November's statement, a spend made once December's closed stays unbilled.
        val november = SmsMessage("AX-SBICRD-S", "Credit Card XX1234 Statement dated 23/11/2026. Total Amt Due Rs 5,000.00; Payable by 12/12/2026", at(Calendar.NOVEMBER, 24))
        val late = SmsMessage("AX-SBICRD-S", "Rs.700.00 spent on your SBI Credit Card ending 1234 at SHOP on 24/12/26.", at(Calendar.DECEMBER, 24, 9))
        val withHistory = SmsInsightEngine.analyze(listOf(november, spend, late, credBill("1234"))).cards.single()
        assertEquals(22_096_00L, withHistory.statementTotalDuePaise)
        assertEquals(700_00L, withHistory.unbilledPaise)
        // A card the bank never mentioned isn't created from CRED alone.
        assertEquals(listOf("1234"), SmsInsightEngine.analyze(listOf(spend, credBill("9999"))).cards.map { it.last4 })
    }

    @Test
    fun paidCardWaitsForItsNextBillAfterAMonth() {
        val card = CreditCardEntity(
            bankName = "SBI Card", nickname = "x", lastFourDigits = "1234", creditLimitPaise = 78_000_00L,
            lastStatementMillis = at(Calendar.NOVEMBER, 23, 23, 59), manualOutstandingAdjustmentPaise = 12_360_00L
        )
        fun waiting(now: Long) = AccountingEngine.computeCreditCardSummary(card, emptyList(), now).awaitingBill(now)
        assertFalse(waiting(at(Calendar.DECEMBER, 20)))
        assertTrue(waiting(at(Calendar.DECEMBER, 24)))
    }
}
