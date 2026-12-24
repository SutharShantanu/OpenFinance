package com.example.domain.engine

import android.app.Application
import com.example.data.ai.AiProposedAction
import com.example.data.ai.parseAiReplyWithActions
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PhaseTwoEnginesTest {

    @Test
    fun creditScoreEngineParsesPdfAndSimulatesUtilization() {
        val text = "TransUnion CIBIL Credit Information Report\nCIBIL Score: 782\nActive accounts: 4"
        val entry = CreditScoreEngine.parseScoreFromPdfText(text, nowMillis = 1_798_000_000_000L)
        assertNotNull(entry)
        assertEquals("CIBIL", entry!!.bureau)
        assertEquals(782, entry.score)
        assertEquals("Excellent", CreditScoreEngine.bandFor(782))

        val encoded = CreditScoreEngine.encodeEntries(listOf(entry))
        val decoded = CreditScoreEngine.decodeEntries(encoded)
        assertEquals(1, decoded.size)
        assertEquals(782, decoded.first().score)

        assertEquals(60, CreditScoreEngine.simulateUtilization(totalUsedPaise = 7_500_000L, totalLimitPaise = 10_000_000L, paydownPaise = 1_500_000L))
    }

    @Test
    fun refundMatcherSuggestsExactRefundAndPartialFriendSplit() {
        val day = 24L * 60L * 60L * 1000L
        val base = 1_798_000_000_000L
        val dinner = TransactionEntity(
            id = "e-dinner",
            type = TransactionType.EXPENSE.name,
            amountPaise = 600_000L,
            merchant = "Dinner Club",
            timestampMillis = base
        )
        val zepto = TransactionEntity(
            id = "e-zepto",
            type = TransactionType.EXPENSE.name,
            amountPaise = 120_000L,
            merchant = "Zepto",
            timestampMillis = base + day
        )
        val friendRepay = TransactionEntity(
            id = "r-1",
            type = TransactionType.REFUND.name,
            amountPaise = 200_000L,
            merchant = "Rahul UPI",
            timestampMillis = base + 2 * day
        )
        val suggestions = RefundMatcher.suggestOriginalExpenses(friendRepay, listOf(dinner, zepto, friendRepay))
        assertEquals("e-dinner", suggestions.first().expense.id)
        assertTrue(suggestions.first().reason.contains("Even split"))

        val linked = friendRepay.copy(linkedTransactionId = "e-dinner")
        val (count, total) = RefundMatcher.totalLinkedAgainst("e-dinner", listOf(dinner, linked))
        assertEquals(1, count)
        assertEquals(200_000L, total)
    }

    @Test
    fun parseAiReplyWithActionsExtractsValidatedBlockAndCleansMarkdown() {
        val raw = """
            Sure, I can categorize those Zepto orders and set a budget.
            ```openfinance-actions
            [
              {"type":"categorize_merchant","merchant":"Zepto","categoryId":"cat_groceries"},
              {"type":"set_budget","name":"Dining","categoryId":"cat_food","amountRupees":5000},
              {"type":"categorize_merchant","merchant":"Bad","categoryId":"cat_missing"},
              {"type":"pause_bill","billTitle":"Netflix"}
            ]
            ```
        """.trimIndent()
        val parsed = parseAiReplyWithActions(
            rawReply = raw,
            validCategoryIds = setOf("cat_groceries", "cat_food"),
            categoryNames = mapOf("cat_groceries" to "Groceries", "cat_food" to "Food")
        )
        assertTrue(!parsed.cleanMarkdown.contains("openfinance-actions"))
        assertEquals(3, parsed.actions.size)
        assertTrue(parsed.actions[0] is AiProposedAction.CategorizeMerchant)
        assertTrue(parsed.actions[1] is AiProposedAction.CreateOrUpdateBudget)
        assertTrue(parsed.actions[2] is AiProposedAction.PauseBill)
    }
}
