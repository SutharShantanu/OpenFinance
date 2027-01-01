package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.platform.backup.BackupConfig
import com.example.platform.backup.BackupEntry
import com.example.platform.backup.BackupReminder
import com.example.platform.notifications.AlertNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpportunityAndReminderTest {
    private fun at(day: String) = DateUtils.isoDayToMillis(day)!! + 43_200_000L
    private fun tx(day: String, type: String, paise: Long, category: String? = null, card: String? = null) =
        TransactionEntity(amountPaise = paise, type = type, timestampMillis = at(day), accountId = if (card == null) "a" else null, creditCardId = card, categoryId = category, merchant = "M")

    private fun find(
        entries: List<TransactionEntity>, opening: Long = 0, budgets: List<BudgetEntity> = emptyList(), cards: List<CreditCardEntity> = emptyList(), loans: List<LoanEntity> = emptyList(), slips: List<PayslipRecordEntity> = emptyList()
    ) = OpportunityEngine.find("2026-12", listOf(AccountEntity(id = "a", name = "Main", openingBalancePaise = opening)), cards, loans, entries, emptyList(), budgets, emptyList(), slips, emptyList(), at("2026-12-28"))

    @Test
    fun `an empty ledger has nothing to report`() = assertEquals(emptyList<Opportunity>(), find(emptyList()))

    @Test
    fun `an overspent budget and a heavily used card are named with their own figures`() {
        val found = find(
            listOf(tx("2026-12-05", "EXPENSE", 900_00, "food"), tx("2026-12-06", "EXPENSE", 400_00, "food", card = "c")), opening = 10_000_00,
            budgets = listOf(BudgetEntity(name = "Food", categoryId = "food", monthKey = "2026-12", limitPaise = 1_000_00), BudgetEntity(name = "Old", categoryId = "food", monthKey = "2026-11", limitPaise = 1)),
            cards = listOf(CreditCardEntity(id = "c", bankName = "ICICI", nickname = "Card", lastFourDigits = "1", creditLimitPaise = 1_000_00))
        )
        assertEquals(listOf(OpportunityKind.BUDGET, OpportunityKind.CARD), found.map { it.kind })
        assertEquals("+₹300", found[0].figure)
        assertTrue(found[1].title.contains("40%"))
    }

    @Test
    fun `a loan is only mentioned when the surplus covers it and three months stay in the bank`() {
        val loan = LoanEntity(id = "l", name = "Phone", lender = "B", originalPrincipalPaise = 12_000_00, interestRateBps = 1200, emiAmountPaise = 1_066_19, startDateMillis = at("2026-06-05"), tenureMonths = 12, paidInstallments = 6)
        val history = listOf("2026-09-10", "2026-10-10", "2026-11-10").map { tx(it, "EXPENSE", 1_000_00) }
        val pay = tx("2026-12-01", "INCOME", 9_000_00)
        assertTrue(find(history + pay, opening = 5_000_00, loans = listOf(loan)).any { it.kind == OpportunityKind.LOAN })
        assertTrue("not enough would be left", find(history + pay, opening = 0, loans = listOf(loan)).none { it.kind == OpportunityKind.LOAN })
        assertTrue("no surplus this month", find(history, opening = 50_000_00, loans = listOf(loan)).none { it.kind == OpportunityKind.LOAN })
    }

    @Test
    fun `cash is compared with whole earlier months`() {
        val spend = listOf("2026-10-10", "2026-11-10").map { tx(it, "EXPENSE", 1_000_00) }
        val low = find(spend, opening = 4_500_00).single()
        assertEquals(OpportunityKind.CASH, low.kind)
        assertEquals("2.5 months", low.figure)
        assertTrue(find(spend, opening = 9_000_00).isEmpty())
    }

    @Test
    fun `a payslip is missing only for someone who saves payslips`() {
        val pay = listOf(tx("2026-11-30", "INCOME", 10, "cat_salary"), tx("2026-12-31", "INCOME", 10, "cat_salary"))
        val schedule = PaySchedule()
        val worked = pay.map { schedule.workedMonth(it.timestampMillis) }
        assertTrue(find(pay).none { it.kind == OpportunityKind.PAYSLIP })
        val found = find(pay, slips = listOf(PayslipRecordEntity(monthKey = worked[0], employerName = "A"))).single { it.kind == OpportunityKind.PAYSLIP }
        assertTrue(found.title.contains(DateUtils.formatMonthLabel(worked[1])))
    }

    @Test
    fun `backup reminders are off by default and count from the last good backup anywhere`() {
        val now = at("2026-12-31")
        val day = 86_400_000L
        fun entries(n: Int, made: Long) = List(n) { tx("2026-12-30", "EXPENSE", 1).copy(createdAt = made) }
        fun reason(c: BackupConfig, n: Int = 1, drive: String = "", slips: List<PayslipRecordEntity> = emptyList()) = BackupReminder.reason(c, drive, entries(n, now - day), slips, now)
        val good = BackupEntry(name = "x", location = "/x", place = "", createdAtMillis = now - 10 * day, verifiedAtMillis = now)
        assertNull(reason(BackupConfig()))
        assertEquals("You have no backup yet.", reason(BackupConfig(remindEveryDays = 7)))
        assertTrue(reason(BackupConfig(remindEveryDays = 7, history = listOf(good)))!!.contains("10 days"))
        assertNull(reason(BackupConfig(remindEveryDays = 14, history = listOf(good))))
        assertNotNull("an unchecked file doesn't count", reason(BackupConfig(remindEveryDays = 14, history = listOf(good.copy(verifiedAtMillis = null)))))
        assertNull("a Drive backup counts", reason(BackupConfig(remindEveryDays = 7), drive = "2026-12-29T10:00:00.000Z"))
        assertNull("nothing to back up", BackupReminder.reason(BackupConfig(remindEveryDays = 7), "", emptyList(), emptyList(), now))
        val smart = BackupConfig(remindAfterEntries = true, remindAfterPayslips = true, history = listOf(good))
        assertNull(reason(smart, 49)); assertTrue(reason(smart, 50)!!.startsWith("50"))
        val slip = PayslipRecordEntity(monthKey = "2026-11", employerName = "A", localFilePath = "/p.pdf", createdAt = now)
        assertNotNull(reason(smart, slips = listOf(slip)))
        assertNull(reason(smart, slips = listOf(slip.copy(createdAt = now - 20 * day))))
    }

    @Test
    fun `backup reminders are a week apart, whatever day it is`() {
        val day = 86_400_000L; val hour = day / 24
        var last = 0L; val shown = mutableListOf<Long>()
        // A check at about 9:00 on each of 60 days, a few minutes early or late.
        for (d in 0 until 60L) { val now = at("2026-12-30") + d * day + (d % 5 - 2) * hour / 6; if (BackupReminder.mayRemindAgain(last, 0L, now)) { shown += d; last = now } }
        assertEquals((0L until 60L step 7).toList(), shown)
        val now = at("2026-12-31")
        assertTrue("a backup was made since, so this is a new reason", BackupReminder.mayRemindAgain(now - 2 * day, now - day, now))
        assertTrue("the clock was set back", BackupReminder.mayRemindAgain(now + day, 0L, now))
    }

    @Test
    fun `hidden notifications keep the words and lose every amount`() {
        val out = AlertNotificationHelper.withoutAmounts("Spent ₹1,24,500.50 of ₹2.00L, ₹12.3K or -₹40 due on 5 Jan (75%).")
        assertEquals("Spent ₹••• of ₹•••, ₹••• or ₹••• due on 5 Jan (75%).", out)
    }
}
