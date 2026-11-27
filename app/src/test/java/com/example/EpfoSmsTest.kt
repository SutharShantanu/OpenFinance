package com.example

import com.example.platform.detection.EpfoSms
import org.junit.Assert.assertEquals
import org.junit.Test

class EpfoSmsTest {
    @Test
    fun parsesBalanceAndContributions() {
        val s = EpfoSms.parse(
            listOf(
                "Dear Member,Your UAN 100000000001Details:Available, TOTAL BALANCE:12345. Team EPFO" to 300L,
                "Dear XXXX, your passbook balance against XXXX is Rs. 7,654/-. Contribution of Rs. 6,000/- for due month 102026 has been received. Team EPFO" to 200L,
                "Dear XXXX, your passbook balance against XXXX is Rs. 1,654/-. Contribution of Rs. 6,000/- for due month 092026 has been received." to 100L,
                "Password for your UAN has been changed successfully." to 400L
            )
        )
        assertEquals(1_234_500L, s.balancePaise)
        assertEquals(300L, s.balanceAtMillis)
        assertEquals(listOf("2026-10", "2026-09"), s.contributions.map { it.monthKey })
        assertEquals(600_000L, s.contributions.first().amountPaise)
    }
}
