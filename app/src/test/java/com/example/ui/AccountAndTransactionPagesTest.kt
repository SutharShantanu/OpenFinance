package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.ui.screens.accounts.AccountScreen
import com.example.ui.screens.activity.ActivityScreen
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp")
class AccountAndTransactionPagesTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefs: UserPreferencesRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        repo = FinanceRepository(db.dao(), prefs, db)
    }

    private fun account(id: String) = runBlocking { db.dao().getAccountsOnce().first { it.id == id } }
    private fun transactions() = runBlocking { db.dao().getTransactionsOnce() }
    private fun waitForTag(tag: String) = rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `changing a balance adds a correction and leaves history alone`(): Unit = runBlocking {
        repo.saveAccountWithBalance(AccountEntity(id = "a", name = "Axis"), 1_000_00L)
        assertEquals(1_000_00L, account("a").openingBalancePaise)
        repo.saveTransaction(TransactionEntity(id = "t", amountPaise = 200_00L, accountId = "a", merchant = "Shop"))
        val before = transactions().single()

        repo.saveAccountWithBalance(account("a").copy(name = "Axis Priority"), 800_00L)
        assertEquals("renaming adds no entry", listOf(before), transactions())

        repo.saveAccountWithBalance(account("a"), 750_00L)
        assertEquals(1_000_00L, account("a").openingBalancePaise)
        assertEquals(before, transactions().first { it.id == "t" })
        assertEquals(-50_00L, transactions().single { it.type == TransactionType.ADJUSTMENT.name }.amountPaise)
        val vm = ActivityViewModel(repo, prefs)
        rule.setContent { OpenFinanceTheme { ActivityScreen(vm) } }
        rule.waitUntil(15_000) { vm.uiState.value.allTransactions.size == 2 }
        assertEquals("a correction never asks for a category", listOf("t"), vm.uiState.value.needsCategorization.map { it.id })
        assertEquals(750_00L, AccountingEngine.computeAccountBalancePaise(account("a"), transactions()))
    }

    @Test
    fun `transaction and its splits are saved together`(): Unit = runBlocking {
        val tx = TransactionEntity(id = "t", amountPaise = 100L, merchant = "Shop")
        repo.saveTransaction(tx, listOf(TransactionSplitEntity(transactionId = "t", categoryId = "cat_food", amountPaise = 100L)))
        fun splits() = runBlocking { db.dao().getTransactionSplitsOnce().filter { !it.isDeleted } }
        assertEquals(1, splits().size)
        repo.saveTransaction(tx.copy(notes = "x"))
        assertEquals("a save that doesn't mention splits keeps them", 1, splits().size)
        repo.saveTransaction(tx, emptyList())
        assertEquals(0, splits().size)
    }

    @Test
    fun `account page opens ledger, history and an entry, and edits it`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.saveAccount(AccountEntity(id = "a", name = "HDFC Savings", institution = "HDFC Bank", lastFourDigits = "4821", openingBalancePaise = 1_000_00L, createdAt = System.currentTimeMillis() - 70 * 86_400_000L))
        repo.saveTransaction(TransactionEntity(id = "in", amountPaise = 300_00L, type = TransactionType.TRANSFER.name, destinationAccountId = "a", categoryId = "cat_settlement", merchant = "Friend"))
        val vm = ActivityViewModel(repo, prefs)
        rule.setContent { OpenFinanceTheme(darkTheme = false, dynamicColor = false) { AccountScreen("a", vm, onBack = {}) } }
        waitForTag("account_details")
        rule.onNodeWithTag("account_history").performClick()
        rule.onNodeWithTag("account_balance_history").assertIsDisplayed()
        rule.onNodeWithText("Balance history").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithTag("account_details").performScrollToNode(hasText("Friend"))
        rule.onNodeWithText("Friend").performClick()
        rule.onNodeWithTag("tx_detail").assertIsDisplayed()
        rule.onNodeWithTag("tx_detail_edit").performClick()
        // Only the amount changes: the missing sender and the settlement category must survive.
        rule.onNodeWithTag("tx_amount_input").performTextReplacement("350")
        rule.onNodeWithTag("tx_save_button").performScrollTo().performClick()
        rule.waitUntil(15_000) { transactions().single().amountPaise == 350_00L }
        val saved = transactions().single()
        assertEquals(null, saved.accountId)
        assertEquals("a", saved.destinationAccountId)
        assertEquals("cat_settlement", saved.categoryId)
        assertEquals(1_350_00L, AccountingEngine.computeAccountBalancePaise(account("a"), transactions()))
    }

    @Test
    fun `filters, sources and duplicate review work from Activity`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.saveTransaction(TransactionEntity(id = "m", amountPaise = 100_00L, categoryId = "cat_food", merchant = "Manual lunch"))
        repo.saveTransaction(TransactionEntity(id = "s", amountPaise = 200_00L, type = TransactionType.INCOME.name, categoryId = "cat_salary", merchant = "Sms salary", source = TransactionSource.SMS_INBOX.name))
        db.dao().upsertDetection(
            DetectionRecordEntity(
                id = "d", rawSource = TransactionSource.SMS_PASTE.name, sourceLabel = "HDFC", amountPaise = 100_00L,
                direction = DetectionDirection.DEBIT.name, merchant = "Lunch again", confidencePercent = 60, matchedDuplicateTxId = "m"
            )
        )
        val vm = ActivityViewModel(repo, prefs)
        rule.setContent { OpenFinanceTheme(darkTheme = false, dynamicColor = false) { ActivityScreen(vm) } }
        waitForTag("activity_filters")
        rule.onNodeWithTag("activity_filters").performClick()
        rule.onNodeWithText("Income").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(TransactionType.INCOME, vm.uiState.value.filters.typeFilter)
        assertEquals(listOf("s"), vm.uiState.value.filteredConfirmed.map { it.id })
        rule.onNodeWithText("Show 1 matching entry").performClick()
        rule.onNodeWithText("Filters (1)").assertIsDisplayed()

        rule.onNodeWithTag("activity_sources").performClick()
        rule.onNodeWithTag("sources_page").performScrollToNode(hasText("Manual"))
        rule.onNodeWithText("Manual").performClick()
        rule.waitForIdle()
        assertEquals(TransactionSource.MANUAL, vm.uiState.value.filters.sourceFilter)
        assertEquals(listOf("m"), vm.uiState.value.filteredConfirmed.map { it.id })

        rule.onNodeWithTag("activity_tab_review").performClick()
        waitForTag("review_duplicates")
        rule.onNodeWithTag("review_duplicates").performClick()
        rule.onNodeWithTag("duplicates_page").performScrollToNode(hasText("Skip"))
        rule.onNodeWithText("Skip").performClick()
        rule.waitUntil(15_000) { runBlocking { db.dao().getDetectionsOnce().single().status } == DetectionStatus.DISMISSED.name }
        assertTrue(transactions().size == 2)
    }
}
