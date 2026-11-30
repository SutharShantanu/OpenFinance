package com.example

import com.example.domain.engine.CardEmiParser
import com.example.domain.engine.StatementEmis
import org.junit.Assert.assertEquals
import org.junit.Test

// Fake figures in the layouts SBI Card and ICICI statements use.
class CardEmiParserTest {
    private val sbiNov = """
        23 Nov 26 FP EMI 06/06(EXCL TAX   12.24) 1,000.00 M
        23 Nov 26 FP EMI 02/06(EXCL TAX   69.36) 2,000.00 M
        23 Nov 26 FP EMI 01/09(EXCL TAX  110.88) 3,000.00 M
        04 Nov 26 #REL*SOME STORE  HTTPS://EXAMPLE. IN (Pay in EMIs) 24,000.66 D
        MERCHANT EMI(6 MONTHS)(Oct.'26) Apr 27 9000.00 2000.00(1800.00+200.00)
        NORMAL LOAN - 9 MONTHS(Nov.'26) Aug 27 24000.00 3000.00(2600.00+400.00)
    """.trimIndent()
    private val sbiOct = """
        23 Oct 26 FP EMI 01/06(EXCL TAX   60.61) 2,000.00 M
        20 Oct 26 #PPSL*SHOP INTERNET Bangalore     IN (Pay in EMIs) 11,000.00 D
        MERCHANT EMI(6 MONTHS)(Oct.'26) Apr 27 11000.00 2000.00(1800.00+200.00)
    """.trimIndent()

    @Test
    fun sbiPlansTakePaidCountFromInstalmentLines() {
        val plans = CardEmiParser.parse(sbiNov)
        assertEquals(2, plans.size)
        assertEquals(4, plans[0].pending) // 02/06
        assertEquals(8, plans[1].pending) // 01/09
        assertEquals("2026-11", plans[1].bookedMonthKey)
        assertEquals(2_400_000L, plans[1].outstandingPaise)
        assertEquals(260_000L, plans[1].billedPrincipalPaise) // principal part of this bill's EMI
    }

    @Test
    fun activePlansGetMerchantNameAndOriginalAmount() {
        val st = listOf(
            StatementEmis("1111", 2, CardEmiParser.parse(sbiNov), CardEmiParser.purchases(sbiNov)),
            StatementEmis("1111", 1, CardEmiParser.parse(sbiOct), CardEmiParser.purchases(sbiOct))
        )
        val active = CardEmiParser.active(st).associateBy { it.plan.tenure }
        assertEquals("SOME STORE", active.getValue(9).name)
        assertEquals("SHOP INTERNET Bangalore", active.getValue(6).name)
        assertEquals(1_100_000L, active.getValue(6).principalPaise) // largest balance seen = booked amount
    }

    @Test
    fun iciciTableRows() {
        val plans = CardEmiParser.parse(
            "Merchant EMI 16/09/2026 16/02/2027 6 12,000.00 3 6,100.00 2,050.00\nEMI on Call 12/11/2026 12/07/2027 9 9,000.00 8 8,100.00 1,050.00"
        )
        assertEquals(2, plans.size)
        assertEquals(3, plans[0].pending)
        assertEquals(1_200_000L, plans[0].principalPaise)
        assertEquals("2026-11", plans[1].bookedMonthKey)
        assertEquals(12, plans[1].bookedDay)
    }
}
