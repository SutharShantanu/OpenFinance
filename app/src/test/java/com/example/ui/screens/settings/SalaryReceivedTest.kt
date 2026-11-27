package com.example.ui.screens.settings

import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.platform.drive.SalarySlip
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class SalaryReceivedTest {
    private fun credit(month: Int, day: Int, rupees: Long, cat: String?) = TransactionEntity(
        amountPaise = rupees * 100,
        type = TransactionType.INCOME.name,
        timestampMillis = Calendar.getInstance().apply { set(2026, month, day, 12, 0) }.timeInMillis,
        categoryId = cat
    )

    @Test
    fun creditsBelongToTheMonthBeforeAndSitNextToTheSlip() {
        val months = payMonths(
            listOf(
                credit(Calendar.OCTOBER, 2, 30_100, null),          // October pay day, near slip: September's salary
                credit(Calendar.NOVEMBER, 3, 47_000, null),         // near expected in-hand: October's salary
                credit(Calendar.NOVEMBER, 24, 15_000, "cat_salary"), // off pay day: October variable
                credit(Calendar.NOVEMBER, 4, 20_000, null)          // unfiled, not near anything: ignored
            ),
            expectedInHandPaise = 46_000_00,
            slips = listOf(SalarySlip("f", "Sept'26 A.pdf", "2026-09", 30_100_00, 32_000_00, 1_500_00))
        )
        assertEquals(listOf("2026-10", "2026-09"), months.map { it.monthKey })
        assertEquals(47_000_00L, months[0].salaryPaise)
        assertEquals(listOf(15_000_00L), months[0].variable.map { it.first })
        assertEquals(30_100_00L, months[1].salaryPaise)
        assertEquals("f", months[1].slip?.fileId)
    }
}
