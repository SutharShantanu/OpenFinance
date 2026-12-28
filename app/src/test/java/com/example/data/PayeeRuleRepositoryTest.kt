package com.example.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PayeeRuleRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
    private val prefs = UserPreferencesRepository(context)
    private val repo = FinanceRepository(db.dao(), prefs, db)

    private fun tx(id: String, category: String?, createdAt: Long) = TransactionEntity(
        id = id, amountPaise = 100_00L, type = TransactionType.EXPENSE.name, categoryId = category, merchant = "Corner Shop",
        notes = "Parsed from SMS • UPI ID: shop@ybl", isReviewed = false, createdAt = createdAt
    )

    @Test
    fun ruleFilesTheNextPaymentButLeavesOldTagsAlone() = runBlocking {
        repo.ensureDefaultCategories()
        prefs.putMerchantRule("old shop", "cat_food")
        assertTrue(prefs.preferences.first().payeeRulesJson.contains("old shop"))
        val now = System.currentTimeMillis()
        db.dao().upsertTransaction(tx("old", "cat_food", now - 86_400_000L))
        db.dao().upsertTransaction(tx("unfiled", null, now - 86_400_000L))
        repo.learnPayeeRule("Corner Shop", "UPI ID: shop@ybl", categoryId = "cat_groceries", tags = listOf("office"))
        db.dao().upsertTransaction(tx("next", "cat_groceries", System.currentTimeMillis() + 1000))
        repo.applyMerchantRules()
        val byId = db.dao().getTransactionsOnce().associateBy { it.id }
        assertEquals("cat_food" to "", byId.getValue("old").let { it.categoryId to it.tagsCsv })
        assertEquals("cat_groceries" to "office", byId.getValue("unfiled").let { it.categoryId to it.tagsCsv })
        assertEquals("office", byId.getValue("next").tagsCsv)

        // Clearing tags in the rule editor sticks.
        val rule = repo.getPayeeRules().getValue("upi:shop@ybl")
        repo.savePayeeRule(rule.copy(tags = emptyList()), replace = true)
        assertTrue(repo.getPayeeRules().getValue("upi:shop@ybl").tags.isEmpty())
    }
}
