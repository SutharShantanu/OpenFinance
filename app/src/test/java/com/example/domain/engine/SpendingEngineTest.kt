package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendingEngineTest {
    private fun tx(id: String, day: String, paise: Long, category: String? = "food", merchant: String = "Shop", type: String = "EXPENSE", target: String? = null) =
        TransactionEntity(id = id, amountPaise = paise, type = type, timestampMillis = DateUtils.isoDayToMillis(day)!! + 3_600_000L, accountId = "a", categoryId = category, merchant = merchant, paymentTarget = target)
    private val categories = listOf("food", "home", "cat_lent").map { CategoryEntity(id = it, name = it, type = "EXPENSE", iconName = "x", colorHex = 1L) }

    @Test
    fun `entries, days, weeks, payees and categories all add up to the cash flow`() {
        val all = listOf(
            tx("1", "2026-12-01", 500_00), tx("2", "2026-12-08", 300_00, "home", "Rent"), tx("3", "2026-12-31", 200_00, merchant = "shop "), tx("4", "2026-12-09", 900_00, "cat_lent", "Friend"),
            tx("5", "2026-12-10", 50_00, type = "TRANSFER"), tx("6", "2026-12-11", 7_00).copy(isDeleted = true), tx("7", "2026-11-30", 1_00)
        )
        val spent = AccountingEngine.computeMonthlyCashFlow("2026-12", all).expensePaise
        val entries = SpendingEngine.entries("2026-12", all)
        assertEquals(1_000_00L, spent)
        assertEquals(spent, entries.sumOf { it.paise })
        assertEquals("money lent is not spending anywhere", spent, AnalyticsEngine.categoryBreakdown("2026-12", all, categories).sumOf { it.amountPaise })
        assertEquals(spent, AnalyticsEngine.paymentMethodBreakdown("2026-12", all).sumOf { it.amountPaise })
        val weeks = SpendingEngine.weekly(AnalyticsEngine.dailySpendingSeries("2026-12", all))
        assertEquals(listOf(500_00L, 300_00L, 0L, 0L, 200_00L), weeks)
        assertEquals(spent, SpendingEngine.byPayee(entries).sumOf { it.paise })
    }

    @Test
    fun `split purchases count by part`() {
        val e = SpendingEngine.entries("2026-12", listOf(tx("1", "2026-12-01", 100_00)))
        val splits = listOf(TransactionSplitEntity(id = "s", transactionId = "1", categoryId = "food", amountPaise = 60_00), TransactionSplitEntity(id = "t", transactionId = "1", categoryId = "home", amountPaise = 40_00))
        assertEquals(60_00L, SpendingEngine.inCategory(e, "food", splits).single().paise)
        assertEquals(40_00L, SpendingEngine.inCategory(e, "home", splits).single().paise)
    }

    @Test
    fun `recurring means linked, or about the same amount in two earlier months`() {
        val all = listOf(tx("o", "2026-10-05", 100_00, merchant = "Net"), tx("n", "2026-11-05", 104_00, merchant = "Net"), tx("d", "2026-12-05", 100_00, merchant = "net"), tx("c", "2026-12-06", 30_00, merchant = "Coffee"), tx("c2", "2026-11-06", 30_00, merchant = "Coffee"), tx("b", "2026-12-07", 9_00, target = "bill:x@1"), tx("big", "2026-12-08", 500_00, merchant = "Net"))
        val recurring = SpendingEngine.entries("2026-12", all).filter { it.recurring }.map { it.tx.id }.toSet()
        assertEquals(setOf("d", "b"), recurring)
        assertFalse("c" in recurring)
    }

    @Test
    fun `an earlier month doesn't get today's net worth`() {
        val account = listOf(AccountEntity(id = "a", name = "A", openingBalancePaise = 1_000_00))
        val all = listOf(tx("i", "2026-12-02", 500_00, "cat_salary", type = "INCOME"), tx("e", "2026-11-02", 100_00))
        val now = DateUtils.isoDayToMillis("2026-12-20")!!
        fun worth(anchor: String) = AnalyticsEngine.netWorthHistory(anchor, 2, account, emptyList(), emptyList(), all, nowMillis = now).associate { it.monthKey to it.netWorthPaise }
        assertEquals(mapOf("2026-11" to 900_00L, "2026-12" to 1_400_00L), worth("2026-12"))
        assertEquals(mapOf("2026-10" to 1_000_00L, "2026-11" to 900_00L), worth("2026-11"))
        assertTrue(worth("2026-12").getValue("2026-11") == worth("2026-11").getValue("2026-11"))
    }
}
