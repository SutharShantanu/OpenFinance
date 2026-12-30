package com.example.domain.engine

import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.SalaryRecordEntity
import com.example.core.util.DateUtils
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PayTimingAndPfNetWorthTest {
    private fun at(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis
    private fun record(from: Long, day: Int, same: Boolean) = SalaryRecordEntity(
        employerName = "A", designation = "D", effectiveDateMillis = from, monthlyGrossPaise = 1, fixedCompensationPaise = 1, variableCompensationPaise = 0, annualCtcPaise = 1,
        actualInHandPaise = 1, deductionsPaise = 0, pfContributionPaise = 0, payDayOfMonth = day, paidInSameMonth = same
    )

    @Test
    fun `following month stays the default`() {
        listOf(PaySchedule(), PaySchedule(listOf(record(at(2025, 1, 1), 3, false)))).forEach { s ->
            assertEquals("2026-11", s.workedMonth(at(2026, 12, 3)))
            assertEquals("2025-12", s.workedMonth(at(2026, 1, 1)))
            assertTrue(s.isPayDay(at(2026, 12, 6))); assertFalse(s.isPayDay(at(2026, 12, 7)))
            assertEquals("2027-01-03", DateUtils.isoDay(s.expectedPayDateMillis("2026-12")!!))
        }
    }

    @Test
    fun `same month pay belongs to the month it arrives in`() {
        val s = PaySchedule(listOf(record(at(2025, 1, 1), 25, true)))
        assertEquals("2026-12", s.workedMonth(at(2026, 12, 25)))
        assertTrue(s.isPayDay(at(2026, 12, 24)))
        assertEquals("2026-12-25", DateUtils.isoDay(s.expectedPayDateMillis("2026-12")!!))
        // A month-end pay day, in a short month and slipping past the end.
        val end = PaySchedule(listOf(record(at(2025, 1, 1), 31, true)))
        assertTrue(end.isPayDay(at(2026, 2, 28)))
        assertEquals("2026-02", end.workedMonth(at(2026, 3, 2)))
        assertTrue(end.isPayDay(at(2026, 3, 2)))
        assertEquals("2026-02-28", DateUtils.isoDay(end.expectedPayDateMillis("2026-02")!!))
    }

    @Test
    fun `a revision changes the timing only from its own start`() {
        val s = PaySchedule(listOf(record(at(2025, 1, 1), 3, false), record(at(2026, 12, 1), 25, true)))
        assertEquals("earlier months stay", "2026-08", s.workedMonth(at(2026, 9, 3)))
        assertEquals("last pay of the old rule", "2026-11", s.workedMonth(at(2026, 12, 3)))
        assertEquals("first pay of the new rule", "2026-12", s.workedMonth(at(2026, 12, 25)))
        assertEquals("2026-12-03" to "2026-12-25", DateUtils.isoDay(s.expectedPayDateMillis("2026-11")!!) to DateUtils.isoDay(s.expectedPayDateMillis("2026-12")!!))
    }

    private fun netWorth(items: List<InvestmentEntity>) = InvestmentEngine.computeNetWorthBreakdown(emptyList(), emptyList(), emptyList(), emptyList(), items, emptyList())

    @Test
    fun `provident fund counts exactly once`() {
        val old = at(2020, 1, 1)
        val items = listOf(
            InvestmentEntity(id = "epf", kind = InvestmentKind.EPF.name, name = "EPF", principalPaise = 800_000_00L, startMillis = old, monthlyContributionPaise = 7_200_00L),
            InvestmentEntity(id = "epf2", kind = InvestmentKind.EPF.name, name = "Old job", principalPaise = 100_000_00L, startMillis = old),
            InvestmentEntity(id = "ppf", kind = InvestmentKind.PPF.name, name = "PPF", principalPaise = 50_000_00L, startMillis = System.currentTimeMillis()),
            InvestmentEntity(id = "mf", kind = InvestmentKind.MUTUAL_FUND.name, name = "MF", principalPaise = 1_00L, currentValuePaise = 30_000_00L)
        )
        val pf = PfBalance(openingPaise = 722_600_75L, openingDate = "2026-04-01", employeePaise = 1_00L, employerPaise = 2_00L, withdrawnPaise = 0L, monthsInsideOpening = emptyList())
        val counted = InvestmentEngine.forNetWorth(items, pf)
        val b = netWorth(counted)
        assertEquals("PF page balance plus PPF", 722_603_75L + 50_000_00L, b.epfAndPpfPaise)
        assertEquals(b.epfAndPpfPaise + 30_000_00L, b.netWorthPaise)
        assertEquals(4, items.size)
        assertSame("without a PF balance nothing changes", items, InvestmentEngine.forNetWorth(items, null))
        assertEquals("a PF balance counts without any investment", 722_603_75L, netWorth(InvestmentEngine.forNetWorth(emptyList(), pf)).netWorthPaise)
        assertEquals("withdrawn in full", 0L, netWorth(InvestmentEngine.forNetWorth(emptyList(), pf.copy(withdrawnPaise = 722_603_75L))).netWorthPaise)
    }
}
