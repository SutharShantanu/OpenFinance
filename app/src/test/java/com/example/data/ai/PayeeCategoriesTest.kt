package com.example.data.ai

import android.app.Application
import com.example.core.util.DateUtils
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric: org.json is a stub in plain JVM unit tests.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PayeeCategoriesTest {
    @Test
    fun keepsOnlyKnownCategoryIdsFromFencedReply() {
        val reply = "```json\n{\"Sharma Paan Corner\": \"cat_food\", \"DMRC\": \"cat_transport\", \"Ravi\": \"cat_made_up\"}\n```"
        val picks = parsePayeeCategories(reply, setOf("cat_food", "cat_transport"))
        assertEquals(mapOf("Sharma Paan Corner" to "cat_food", "DMRC" to "cat_transport"), picks)
    }

    @Test
    fun garbageReplyGivesNothing() {
        assertEquals(emptyMap<String, String>(), parsePayeeCategories("no idea", setOf("cat_food")))
    }

    @Test
    fun aiShareDebtGatesLendingAndBorrowingSummaryLines() {
        val monthKey = DateUtils.currentMonthKey()
        val txs = listOf(
            TransactionEntity(
                amountPaise = 50_000_00L,
                type = TransactionType.EXPENSE.name,
                categoryId = "cat_lent",
                merchant = "Friend"
            ),
            TransactionEntity(
                amountPaise = 20_000_00L,
                type = TransactionType.INCOME.name,
                categoryId = "cat_borrowed",
                merchant = "Peer"
            )
        )
        val service = ByokAiService()

        val withoutDebt = service.buildSanitizedAggregateContext(
            monthKey = monthKey,
            prefs = UserPreferences(aiEnabled = true, aiConsentGranted = true, aiShareDebt = false),
            transactions = txs,
            categories = emptyList(),
            budgets = emptyList(),
            cards = emptyList(),
            loans = emptyList(),
            goals = emptyList()
        )
        assertFalse(withoutDebt.contains("Money lent out"))
        assertFalse(withoutDebt.contains("Money borrowed"))

        val withDebt = service.buildSanitizedAggregateContext(
            monthKey = monthKey,
            prefs = UserPreferences(aiEnabled = true, aiConsentGranted = true, aiShareDebt = true),
            transactions = txs,
            categories = emptyList(),
            budgets = emptyList(),
            cards = emptyList(),
            loans = emptyList(),
            goals = emptyList()
        )
        assertTrue(withDebt.contains("Money lent out"))
        assertTrue(withDebt.contains("Money borrowed"))
    }
}
