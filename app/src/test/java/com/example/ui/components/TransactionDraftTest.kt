package com.example.ui.components

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.TransactionType.EXPENSE
import com.example.data.local.entity.TransactionType.INCOME
import com.example.data.local.entity.TransactionType.REFUND
import com.example.data.local.entity.TransactionType.TRANSFER
import com.example.data.repository.DemoDataSeeder
import com.example.domain.engine.AccountEngine
import com.example.domain.engine.AccountingEngine
import com.example.ui.screens.accounts.accountFormError
import com.example.ui.screens.accounts.editableBalance
import com.example.ui.screens.activity.datePresets
import com.example.ui.screens.activity.dayNetPaise
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionDraftTest {
    private fun tx(type: TransactionType, account: String? = null, to: String? = null, card: String? = null, bill: Boolean = false, paise: Long = 100) =
        TransactionEntity(id = "t", amountPaise = paise, type = type.name, accountId = account, destinationAccountId = to, creditCardId = card, isCreditCardBillPayment = bill)

    @Test
    fun `editing without touching accounts keeps every stored link`() {
        listOf(
            tx(EXPENSE), tx(EXPENSE, "a"), tx(EXPENSE, "a", card = "c"), tx(REFUND, card = "c"), tx(INCOME, "a"),
            tx(TRANSFER), tx(TRANSFER, "a"), tx(TRANSFER, to = "b"), tx(TRANSFER, "a", "b"), tx(TRANSFER, card = "c"),
            tx(TRANSFER, "a", bill = true), tx(TRANSFER, "a", card = "c", bill = true), tx(TRANSFER, card = "c", bill = true),
            tx(TransactionType.ADJUSTMENT, "a"), tx(TransactionType.REVERSAL, "a")
        ).forEach {
            assertNull(it.toString(), endsError(typeOf(it), endsOf(it), it))
            assertEquals(it, it.withEnds(typeOf(it), endsOf(it), it))
        }
    }

    @Test
    fun `reopening a changed entry shows what was saved`() {
        listOf(
            EXPENSE to MoneyEnds(accountKey("b")), EXPENSE to MoneyEnds(cardKey("c")), INCOME to MoneyEnds(accountKey("b")),
            TRANSFER to MoneyEnds(accountKey("a"), accountKey("b")), TRANSFER to MoneyEnds(OUTSIDE, accountKey("b")),
            TRANSFER to MoneyEnds(accountKey("a"), OUTSIDE), TRANSFER to MoneyEnds(accountKey("a"), cardKey("c"))
        ).forEach { (type, ends) ->
            val old = tx(EXPENSE, "z")
            assertNull(endsError(type, ends, old))
            assertEquals(ends, endsOf(old.withEnds(type, ends, old)))
        }
    }

    @Test
    fun `changing type keeps the account on the side money moves`() {
        assertEquals(MoneyEnds(accountKey("a")), endsAfterTypeChange(MoneyEnds(accountKey("a")), EXPENSE, TRANSFER))
        assertEquals(MoneyEnds(UNSET, accountKey("a")), endsAfterTypeChange(MoneyEnds(accountKey("a")), INCOME, TRANSFER))
        assertEquals(MoneyEnds(accountKey("b")), endsAfterTypeChange(MoneyEnds(OUTSIDE, accountKey("b")), TRANSFER, INCOME))
        assertEquals(MoneyEnds(accountKey("a")), endsAfterTypeChange(MoneyEnds(accountKey("a"), accountKey("b")), TRANSFER, EXPENSE))
        assertEquals("a card can't receive income", MoneyEnds(UNSET), endsAfterTypeChange(MoneyEnds(cardKey("c")), EXPENSE, INCOME))
    }

    @Test
    fun `incomplete or impossible transfers are refused`() {
        val a = accountKey("a")
        listOf(MoneyEnds(UNSET, a), MoneyEnds(a), MoneyEnds(a, a), MoneyEnds(OUTSIDE, OUTSIDE), MoneyEnds(cardKey("c"), cardKey("d")))
            .forEach { assertNotNull(it.toString(), endsError(TRANSFER, it, null)) }
        assertNotNull(endsError(EXPENSE, MoneyEnds(UNSET), null))
    }

    @Test
    fun `every built-in category is listed once`() {
        val all = DemoDataSeeder.defaultCategories()
        assertEquals(all.map { it.id }.sorted(), groupCategories(all).flatMap { it.second }.map { it.id }.sorted())
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis

    @Test
    fun `closing balances follow the ledger and end at today's balance`() {
        val account = AccountEntity(id = "a", name = "A", openingBalancePaise = 1_000, reconciliationOffsetPaise = 50, createdAt = at(2026, 12, 1))
        val txs = listOf(
            tx(INCOME, "a", paise = 500).copy(id = "1", timestampMillis = at(2026, 10, 31, 23)),
            tx(EXPENSE, "a", paise = 200).copy(id = "2", timestampMillis = at(2026, 11, 1, 0)),
            tx(EXPENSE, "a", card = "c", paise = 999).copy(id = "3", timestampMillis = at(2026, 11, 2)),
            tx(TRANSFER, "a", "b", paise = 300).copy(id = "4", timestampMillis = at(2026, 12, 5)),
            tx(EXPENSE, "a", paise = 77).copy(id = "5", timestampMillis = at(2026, 12, 6), status = TransactionStatus.PENDING.name)
        )
        val months = AccountEngine.monthlyClosingBalances(account, txs, at(2026, 12, 30))
        assertEquals(listOf("2026-10" to 1_550L, "2026-11" to 1_350L, "2026-12" to 1_050L), months)
        assertEquals(AccountingEngine.computeAccountBalancePaise(account, txs), months.last().second)
        assertEquals(months.last().second, AccountEngine.accountLedgerWithRunningBalances(account, txs).first().runningBalancePaise)
    }

    @Test
    fun `day total counts only confirmed income and spending`() {
        assertEquals(300L, dayNetPaise(listOf(
            tx(INCOME, "a", paise = 500), tx(EXPENSE, "a", paise = 200), tx(TRANSFER, "a", "b", paise = 9_000),
            tx(EXPENSE, "a", paise = 50).copy(status = TransactionStatus.PENDING.name)
        )))
    }

    @Test
    fun `picked days stay on the same local day in any time zone`() {
        val saved = TimeZone.getDefault()
        try {
            listOf("Asia/Kolkata", "UTC", "America/Los_Angeles").forEach { zone ->
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                listOf(0, 3, 23).forEach { hour ->
                    val t = at(2026, 12, 29, hour)
                    assertEquals(t, DateUtils.utcDayToLocal(DateUtils.localDayToUtc(t), timeOf = t))
                    assertEquals(at(2026, 12, 29, 0), DateUtils.utcDayToLocal(DateUtils.localDayToUtc(t)))
                }
                val week = datePresets(at(2026, 12, 30, 1)).first { it.first == "Last 7 days" }.second
                assertEquals(at(2026, 12, 24, 0) to at(2026, 12, 31, 0) - 1, week)
            }
        } finally {
            TimeZone.setDefault(saved)
        }
    }

    @Test
    fun `account form refuses digits the SMS scan would merge`() {
        val others = listOf(AccountEntity(id = "x", name = "HDFC", lastFourDigits = "4821"))
        assertNotNull(accountFormError("New", "9821", 0, null, others))
        assertNull(accountFormError("HDFC", "4821", 0, "x", others))
        assertNull(accountFormError("New", "", -500, null, others))
        assertNotNull(accountFormError("New", "12", 0, null, others))
        assertNotNull(accountFormError(" ", "", 0, null, others))
        assertNotNull(accountFormError("New", "", null, null, others))
        assertEquals("-12.50", editableBalance(-1_250))
    }
}
