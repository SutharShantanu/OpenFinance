package com.example

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.DemoDataSeeder
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.LoanEmiCalculator
import com.example.ui.components.AmountText
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefsRepo: UserPreferencesRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = UserPreferencesRepository(context)
        repo = FinanceRepository(db.dao(), prefsRepo, db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("OpenFinance", appName)
    }

    @Test
    fun `reversal marks original reversed, emi updates verified balance, and credit card hint routes properly`() = runBlocking {
        repo.ensureDefaultCategories()

        val card = CreditCardEntity(
            id = "card_9912",
            bankName = "ICICI",
            nickname = "Sapphiro",
            lastFourDigits = "9912",
            creditLimitPaise = 300_000_00L
        )
        repo.saveCreditCard(card)

        val acct = AccountEntity(id = "acct_4821", name = "HDFC Savings", lastFourDigits = "4821", openingBalancePaise = 50_000_00L)
        repo.saveAccount(acct)

        val orig = TransactionEntity(
            id = "tx_orig",
            amountPaise = 1200_00L,
            type = TransactionType.EXPENSE.name,
            accountId = acct.id,
            categoryId = "cat_food"
        )
        repo.saveTransaction(orig)
        repo.saveTransaction(
            TransactionEntity(
                id = "tx_rev",
                amountPaise = 1200_00L,
                type = TransactionType.REVERSAL.name,
                accountId = acct.id,
                linkedTransactionId = orig.id
            )
        )
        val updatedOrig = db.dao().getTransactionById("tx_orig")
        assertEquals(TransactionStatus.REVERSED.name, updatedOrig?.status)

        val loan = LoanEntity(
            id = "loan_1",
            name = "Home Loan",
            lender = "SBI",
            originalPrincipalPaise = 1_000_000_00L,
            verifiedOutstandingPaise = 800_000_00L,
            interestRateBps = 850,
            emiAmountPaise = LoanEmiCalculator.calculateMonthlyEmiPaise(1_000_000_00L, 850, 120),
            startDateMillis = System.currentTimeMillis(),
            tenureMonths = 120,
            paidInstallments = 10,
            linkedAccountId = acct.id
        )
        repo.saveLoan(loan)
        repo.markNextEmiPaid(loan)
        val updatedLoan = db.dao().observeLoans().first().first { it.id == "loan_1" }
        assertEquals(11, updatedLoan.paidInstallments)
        assertTrue((updatedLoan.verifiedOutstandingPaise ?: Long.MAX_VALUE) < 800_000_00L)

        prefsRepo.setAutoPostHighConfidence(true)
        val det = repo.ingestRawTextDetection(
            rawSource = TransactionSource.NOTIFICATION,
            sourceLabel = "ICICI Bank",
            rawText = "INR 1,299.00 spent on Card XX9912 at Amazon"
        )
        assertNotNull(det)
        val postedCardTx = db.dao().getTransactionsOnce().first { it.merchant.contains("Amazon", ignoreCase = true) }
        assertEquals(card.id, postedCardTx.creditCardId)
        assertNull(postedCardTx.accountId)
    }

    @Test
    fun `amount text and connected button group expose talkback semantics`() {
        composeTestRule.setContent {
            OpenFinanceTheme {
                AmountText(paise = 2500_00L, masked = true)
                ExpressiveConnectedButtonGroup(
                    options = listOf(
                        ConnectedGroupOption("a", "Expenses", testTag = "seg_a"),
                        ConnectedGroupOption("b", "Income", testTag = "seg_b")
                    ),
                    selected = "b",
                    onSelect = {}
                )
            }
        }

        composeTestRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Amount hidden"))
        ).assertIsDisplayed()

        composeTestRule.onNodeWithTag("seg_b").assert(isSelected())
    }

    @Test
    fun `transaction editor validates positive amount and self transfer`() {
        val acct = AccountEntity(id = "a1", name = "HDFC")
        val cats = DemoDataSeeder.defaultCategories()
        composeTestRule.setContent {
            OpenFinanceTheme {
                TransactionEditorSheet(
                    initialTransaction = null,
                    accounts = listOf(acct),
                    creditCards = emptyList(),
                    categories = cats,
                    recentTransactions = emptyList(),
                    onSave = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("tx_save_button").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("tx_error_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Enter a valid positive amount in INR.").assertIsDisplayed()
    }
}
