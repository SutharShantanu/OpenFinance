package com.example.ui.screens.settings

import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class SalaryReceivedTest {
    private fun credit(day: Int, rupees: Long, cat: String?) = TransactionEntity(
        amountPaise = rupees * 100,
        type = TransactionType.INCOME.name,
        timestampMillis = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, day, 12, 0) }.timeInMillis,
        categoryId = cat
    )

    @Test
    fun salaryOnPayDayOthersVariable() {
        val months = receivedByMonth(
            listOf(
                credit(3, 47_000, null),            // unfiled, on pay day, near expected: salary
                credit(9, 28_000, "cat_freelance"), // bonus: variable
                credit(24, 15_000, "cat_salary"),   // filed as salary but off pay day: variable
                credit(4, 20_000, null)             // unfiled, not near expected: ignored
            ),
            expectedInHandPaise = 46_000_00
        )
        assertEquals(1, months.size)
        assertEquals(47_000_00L, months[0].salaryPaise)
        assertEquals(43_000_00L, months[0].variablePaise)
    }
}
