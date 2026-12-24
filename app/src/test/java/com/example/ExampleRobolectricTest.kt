package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.ai.ByokAiService
import com.example.data.preferences.AccentPalette
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.DemoDataSeeder
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.LoanEmiCalculator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.example.ui.AppLockOverlay
import com.example.ui.components.AmountText
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.screens.activity.ActivityScreen
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.insights.InsightsScreen
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.screens.planning.PlanningScreen
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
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
        // Not closed: screen view models keep collecting Room flows briefly after a test, and querying a
        // closed in-memory DB made these tests flaky ("connection pool has been closed").
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("OpenFinance Test", appName)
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
        val emiDebit = TransactionEntity(
            id = "tx_emi",
            amountPaise = loan.emiAmountPaise,
            type = TransactionType.EXPENSE.name,
            accountId = acct.id,
            merchant = "SBI LOAN"
        )
        repo.saveTransaction(emiDebit)
        val txCountBefore = db.dao().getTransactionsOnce().size
        assertTrue(repo.markNextEmiPaid(loan, emiDebit))
        val updatedLoan = db.dao().observeLoans().first().first { it.id == "loan_1" }
        // Stored paid count marks pre-existing EMIs (1..10); the first linked debit advances it to 11.
        assertEquals(11, updatedLoan.paidInstallments)
        assertTrue(updatedLoan.isInstallmentPaid(11))
        // Linked, not invented: no new transaction, and the picked one is tagged.
        assertEquals(txCountBefore, db.dao().getTransactionsOnce().size)
        assertEquals("loan:loan_1", db.dao().getTransactionById("tx_emi")!!.paymentTarget)
        // One debit pays one EMI: a second claim on the same transaction is refused.
        assertTrue(!repo.markNextEmiPaid(loan, emiDebit))
        assertEquals(11, db.dao().observeLoans().first().first { it.id == "loan_1" }.paidInstallments)
        assertTrue(LoanEmiCalculator.effectiveOutstandingPaise(updatedLoan) < 800_000_00L)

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
                    initialType = TransactionType.INCOME,
                    accounts = listOf(acct),
                    creditCards = emptyList(),
                    categories = cats,
                    recentTransactions = emptyList(),
                    onSave = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Record Expense").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tx_type_income").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tx_type_transfer").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tx_save_button").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("tx_error_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Enter a valid positive amount in INR.").assertIsDisplayed()
    }

    @Test
    fun `home screen renders demo data in amoled dark theme`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.loadDemoData()
        val homeVm = HomeViewModel(repo, prefsRepo)

        composeTestRule.setContent {
            OpenFinanceTheme(
                darkTheme = true,
                dynamicColor = false,
                accentPalette = AccentPalette.EMERALD_TEAL,
                amoledBlack = true
            ) {
                HomeScreen(
                    viewModel = homeVm,
                    onNavigateToActivity = {},
                    onNavigateToInsights = {},
                    onNavigateToPlanning = {},
                    onNavigateToSettings = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_screen").assertIsDisplayed()
    }

    /** Rows come from Room on a background thread, which waitForIdle() does not track. */
    private fun waitForTag(tag: String) = composeTestRule.waitUntil(timeoutMillis = 15_000) {
        composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `activity screen switches transactions review and categories tabs`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.loadDemoData()
        repo.saveTransaction(
            TransactionEntity(
                id = "uncategorized-for-ai-button",
                amountPaise = 1_000L,
                merchant = "Uncategorized transaction"
            )
        )
        val activityVm = ActivityViewModel(repo, prefsRepo)

        composeTestRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                ActivityScreen(viewModel = activityVm)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("activity_screen").assertIsDisplayed()
        waitForTag("activity_ai_categorize")
        composeTestRule.onNodeWithTag("activity_ai_categorize").assertIsDisplayed()
        composeTestRule.onNodeWithTag("activity_tab_review").performClick()
        composeTestRule.onNodeWithTag("activity_tab_categories").performClick()
    }

    @Test
    fun `activity transaction ledger groups transactions under their year`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        listOf(2025, 2024).forEach { year ->
            val timestamp = Calendar.getInstance().apply {
                clear()
                set(year, Calendar.JUNE, 15, 12, 0, 0)
            }.timeInMillis
            repo.saveTransaction(
                TransactionEntity(
                    id = "tx_year_$year",
                    amountPaise = 1_200_00L,
                    categoryId = "cat_food",
                    merchant = "Year $year transaction",
                    timestampMillis = timestamp
                )
            )
        }
        val activityVm = ActivityViewModel(repo, prefsRepo)

        composeTestRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                ActivityScreen(viewModel = activityVm)
            }
        }
        composeTestRule.waitForIdle()

        waitForTag("activity_year_header_2025")
        composeTestRule.onNodeWithTag("activity_year_header_2025").assertIsDisplayed()
        composeTestRule.onNodeWithTag("activity_transaction_list")
            .performScrollToNode(hasTestTag("activity_year_header_2024"))
        composeTestRule.onNodeWithTag("activity_year_header_2024").assertIsDisplayed()
    }

    @Test
    fun `learned UPI payee category is applied to future notification transactions`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.saveTransaction(
            TransactionEntity(
                id = "known-paan-king",
                amountPaise = 950_00L,
                categoryId = "cat_food",
                merchant = "Paan King",
                notes = "UPI ID: paanking@okaxis"
            )
        )
        prefsRepo.setAutoPostHighConfidence(true)

        val detection = repo.ingestRawTextDetection(
            rawSource = TransactionSource.NOTIFICATION,
            sourceLabel = "Google Pay",
            rawText = "INR 120.00 debited to paanking@okaxis. Avl Bal: INR 5,000.00"
        )

        assertEquals(DetectionStatus.APPROVED.name, detection?.status)
        val posted = db.dao().getTransactionsOnce().first { it.merchant == "paanking@okaxis" }
        assertEquals("cat_food", posted.categoryId)
        assertTrue(posted.notes.contains("UPI ID: paanking@okaxis"))
    }

    @Test
    fun `insights and planning screens render and switch sections cleanly`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.loadDemoData()
        val planningVm = PlanningViewModel(repo, prefsRepo)

        composeTestRule.setContent {
            OpenFinanceTheme(darkTheme = true, dynamicColor = false, amoledBlack = false) {
                PlanningScreen(viewModel = planningVm)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("planning_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cards").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Loans").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Calendar").performScrollTo().performClick()
    }

    @Test
    fun `insights screen renders all tabs`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.loadDemoData()
        val insightsVm = InsightsViewModel(repo, prefsRepo, ByokAiService())

        composeTestRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                InsightsScreen(viewModel = insightsVm, onOpenAiSettings = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("insights_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Categories").performClick()
        composeTestRule.onNodeWithText("Net Worth").performClick()
        composeTestRule.onNodeWithText("Career").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("career_tab").assertIsDisplayed()
        composeTestRule.onNodeWithText("Health").performClick()
        composeTestRule.onNodeWithText("Tune Weights").assertDoesNotExist()
        composeTestRule.onNodeWithTag("insights_ai_fab").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_chat_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_attach_button").performClick()
        listOf("Camera", "Photos", "Files").forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
        composeTestRule.onNodeWithText("Splitup balances").assertDoesNotExist() // not connected
        composeTestRule.onNodeWithText("Think harder").assertDoesNotExist()
    }

    @Test
    fun `settings screen opens appearance subpage with haptics switch`(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        val settingsVm = SettingsViewModel(repo, prefsRepo)

        composeTestRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(viewModel = settingsVm)
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Appearance & Motion").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Expressive haptics").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `app lock overlay shows pin boxes and fingerprint button only when enabled`() {
        var biometric by androidx.compose.runtime.mutableStateOf<(() -> Unit)?>(null)
        composeTestRule.setContent {
            OpenFinanceTheme(darkTheme = true, amoledBlack = true) {
                AppLockOverlay(onVerifyPin = { _, cb -> cb(true, null) }, onBiometric = biometric)
            }
        }
        composeTestRule.onNodeWithTag("app_lock_pin_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Unlock with fingerprint").assertDoesNotExist()
        biometric = {}
        composeTestRule.onNodeWithContentDescription("Unlock with fingerprint").performScrollTo().assertIsDisplayed()
    }
}
