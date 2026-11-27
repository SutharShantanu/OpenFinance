package com.example

import com.example.platform.drive.SalarySlips
import org.junit.Assert.assertEquals
import org.junit.Test

class SalarySlipsTest {
    @Test
    fun monthFromFileNames() {
        assertEquals("2026-09", SalarySlips.monthKeyFromName("Sept'26 Shantanu.pdf"))
        assertEquals("2026-02", SalarySlips.monthKeyFromName("Shantanu Feb'26.pdf"))
        assertEquals("2026-03", SalarySlips.monthKeyFromName("March'26 Shantanu.pdf"))
        assertEquals("2026-07", SalarySlips.monthKeyFromName("July'26 Shantanu.pdf"))
        assertEquals("2025-12", SalarySlips.monthKeyFromName("Payslip December 2025.pdf"))
    }

    @Test
    fun tableLayoutSlip() {
        val text = """
            Pay Slip for the m/o September’26
            Earning Amount Deductions Amount
            Basic Pay 15000 TDS 0
            HRA 10000 Provident Fund 1500
            Total Earning 32000 Total 1500
            Deductions
            Net Payable 30500
        """.trimIndent()
        val s = SalarySlips.parse("x", "Sept'26 A.pdf", text)!!
        assertEquals("2026-09", s.monthKey)
        assertEquals(3_050_000L, s.netPaise)
        assertEquals(3_200_000L, s.grossPaise)
        assertEquals(150_000L, s.pfPaise)
    }

    @Test
    fun amountsFromText() {
        val s = SalarySlips.parse("x", "Sept'26 A.pdf", "Gross Earnings 60,000.00\nProvident Fund 3,600.00\nNet Pay Rs. 31,000.00")!!
        assertEquals(3_100_000L, s.netPaise)
        assertEquals(6_000_000L, s.grossPaise)
        assertEquals(360_000L, s.pfPaise)
    }
}
