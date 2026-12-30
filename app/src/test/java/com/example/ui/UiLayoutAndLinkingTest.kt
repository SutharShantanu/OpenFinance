package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.TaxRegime
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.TaxEngine
import com.example.domain.engine.TaxProfileInputs
import com.example.ui.components.SummaryList
import com.example.ui.components.SummaryRow
import com.example.ui.screens.insights.InsightsUiState
import com.example.ui.screens.insights.TaxRegimeTab
import com.example.ui.screens.planning.PickPaymentTransactionSheet
import com.example.ui.screens.planning.PlanningScreen
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class UiLayoutAndLinkingTest {

    @get:Rule
    val composeRule = createComposeRule()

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
    fun teardown() = Unit

    @Test
    fun summaryRowNeverSqueezesLabelWithLongMerchantValue() {
        composeRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                Box(modifier = Modifier.width(340.dp)) {
                    SummaryList {
                        SummaryRow(
                            label = "Top merchant",
                            value = "NACH trxn ACH/PRP739878/ICIC703030925201 (₹66.7K)"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val labelBounds = composeRule.onNodeWithText("Top merchant").fetchSemanticsNode().boundsInRoot
        val valBounds = composeRule.onNodeWithText("NACH trxn ACH/PRP739878/ICIC703030925201 (₹66.7K)").fetchSemanticsNode().boundsInRoot
        // At xxhdpi (3x density), "Top merchant" must occupy normal single-line width (>150px) and never overlap value.
        assertTrue("Label squeezed to width=${labelBounds.width}", labelBounds.width >= 150f)
        assertTrue(
            "Label (${labelBounds.right}) overlaps value (${valBounds.left})",
            labelBounds.right < valBounds.left
        )
    }

    @Test
    fun paymentPickerShowsAmountsWithLongMerchantsAndAllowsLargerOrSmallerSelection() {
        val now = System.currentTimeMillis()
        val txs = listOf(
            TransactionEntity(
                id = "tx-less",
                amountPaise = 59_500L,
                type = TransactionType.TRANSFER.name,
                merchant = "Very Long Merchant Name For BBPS Credit Card Payment Test",
                timestampMillis = now - 3_600_000L
            ),
            TransactionEntity(
                id = "tx-more",
                amountPaise = 2_500_064L,
                type = TransactionType.EXPENSE.name,
                merchant = "CRED Overpayment Transfer",
                timestampMillis = now - 7_200_000L
            )
        )
        var pickedId: String? = null
        composeRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                PickPaymentTransactionSheet(
                    title = "HDFC Bank ••2462",
                    expectedPaise = 1_518_200L,
                    candidates = txs,
                    hideBalances = false,
                    loan = null,
                    error = null,
                    onPick = { tx, _ -> pickedId = tx.id },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("₹595").assertIsDisplayed()
        composeRule.onNodeWithText("₹25,000.64").assertIsDisplayed()

        // Selecting a transaction whose amount is GREATER than expected bill succeeds.
        composeRule.onNodeWithText("CRED Overpayment Transfer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Link ₹25,000.64").performClick()
        composeRule.waitForIdle()
        assertEquals("tx-more", pickedId)
    }

    @Test
    fun loansTabHidesLinkPaymentButtonWhileKeepingSimulator(): Unit = runBlocking {
        repo.ensureDefaultCategories()
        repo.loadDemoData()
        val planningVm = PlanningViewModel(repo, prefsRepo)
        composeRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                PlanningScreen(viewModel = planningVm)
            }
        }
        composeRule.waitForIdle()
        // Loan rows on the Planning landing page open the Loans section.
        composeRule.waitUntil(15_000) {
            runCatching { composeRule.onNodeWithTag("planning_hub").performScrollToNode(hasText("EMI ", substring = true)) }.isSuccess
        }
        composeRule.onAllNodesWithText("EMI ", substring = true)[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Link payment").assertDoesNotExist()
        listOf("Payment history", "Prepayment simulator", "View repayment schedule").forEach {
            composeRule.onNodeWithTag("loan_detail").performScrollToNode(hasText(it))
            composeRule.onNodeWithText(it).assertIsDisplayed()
        }
        composeRule.onNodeWithText("View repayment schedule").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("loan_schedule").performScrollToNode(hasText("#1 ·", substring = true))
        composeRule.onNodeWithText("Repayment schedule").assertIsDisplayed()
    }

    @Test
    fun updateDownloadProgressUsesWavyIndicator() {
        val progress = mutableStateOf(0.52f)
        var activeColor = Color.Unspecified
        composeRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                activeColor = MaterialTheme.colorScheme.primary
                UpdateDownloadProgressBar(progress = progress.value)
            }
        }
        composeRule.waitForIdle()
        val node = composeRule.onNodeWithTag("update_download_wavy_progress")
        node.assertIsDisplayed()
        node.assertHeightIsAtLeast(15.dp)
        node.assertRangeInfoEquals(ProgressBarRangeInfo(0.52f, 0f..1f))
        // The top edge of the filled stroke rises and falls inside the active segment.
        val pixels = node.captureToImage().toPixelMap()
        val topEdges = (pixels.width / 10 until pixels.width * 4 / 10).mapNotNull { x ->
            (0 until pixels.height).firstOrNull { y -> pixels[x, y] == activeColor }
        }
        assertTrue("Expected a wave in the active stroke", topEdges.distinct().size > 1)
        composeRule.runOnIdle { progress.value = -1f }
        node.assertRangeInfoEquals(ProgressBarRangeInfo.Indeterminate)
    }

    @Test
    fun taxRegimeDefaultsToNewAndSwitchesToOld() {
        val inputs = mutableStateOf(TaxProfileInputs())
        composeRule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                TaxRegimeTab(
                    state = InsightsUiState(
                        taxInputs = inputs.value,
                        taxReport = TaxEngine.compareRegimes(inputs.value, null, emptyList(), emptyList(), 0L)
                    ),
                    onUpdateTaxInputs = { inputs.value = it }
                )
            }
        }
        composeRule.onNodeWithText("INCOME TAX (NEW REGIME)").assertIsDisplayed()
        composeRule.onNodeWithTag("tax_regime_old").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(TaxRegime.OLD.name, inputs.value.preferredRegime) }
        composeRule.onNodeWithText("INCOME TAX (OLD REGIME)").assertIsDisplayed()
    }
}
