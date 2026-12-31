package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.ai.ByokAiService
import com.example.data.local.OpenFinanceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.ui.screens.insights.InsightsScreen
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.cancel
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp")
class InsightsPagesTest {
    @get:Rule
    val rule = createComposeRule()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var vm: InsightsViewModel
    private val opened = mutableListOf<String>()
    private var look by mutableStateOf(1f to 0)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        val repo = FinanceRepository(db.dao(), prefs, db)
        runBlocking { prefs.setHideBalances(false); repo.ensureDefaultCategories(); repo.loadDemoData() }
        vm = InsightsViewModel(repo, prefs, ByokAiService())
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, look.first)) {
                OpenFinanceTheme(darkTheme = look.first > 1f, dynamicColor = false) { key(look.second) { InsightsScreen(vm, { opened += "salary" }, { opened += "reports" }, { opened += it }, { opened += "account:$it" }, { opened += "ious" }) } }
            }
        }
        rule.waitUntil(20_000) { rule.waitForIdle(); vm.uiState.value.hasLoadedData }
        rule.waitForIdle()
    }

    @After
    fun tearDown() { vm.viewModelScope.cancel(); db.close() }

    private fun tap(tag: String, list: String) { rule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag)); rule.onAllNodesWithTag(tag)[0].performClick(); rule.waitForIdle() }
    private fun tapText(text: String, list: String) { rule.onNodeWithTag(list).performScrollToNode(hasText(text)); rule.onAllNodesWithText(text)[0].performClick(); rule.waitForIdle() }
    private fun figure(expected: Long) = rule.onNodeWithTag("page_figure").assertTextEquals(MoneyFormatter.formatPaise(expected))
    private fun back() { rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle() }

    @Test
    fun `pages show the figures of the engines behind them`() {
        val s = vm.uiState.value
        tapText("Spending", "insights_hub")
        figure(s.monthlyTrend.last().expensePaise)
        tap("spending_categories", "spending_page")
        val c = s.categoryBreakdown.first()
        tap("category_row", "categories_page")
        figure(c.amountPaise)
        tap("category_budget", "category_page")
        assertTrue(opened.last().startsWith("BUDGETS"))
        back(); back(); back()
        tapText("Total net worth", "insights_hub")
        figure(s.netWorthBreakdown.netWorthPaise)
        tap("worth_assets", "net_worth_page")
        rule.onNodeWithTag("assets_page").performScrollToNode(hasText("Liabilities"))
        back(); back()
        tapText("Debt & commitments", "insights_hub")
        figure(s.netWorthBreakdown.loanDebtPaise + s.netWorthBreakdown.cardDebtPaise)
        tap("debt_loan", "debt_page")
        tap("repayment_schedule", "repayment_page")
        assertTrue(opened.last(), opened.last().matches(Regex("LOANS:.+:schedule")))
    }

    /** Every page, plain and at 175%, light and dark: opens, has a heading, controls are named and large enough. */
    @Test
    fun `every insights page is usable at normal and large text`() {
        val problems = mutableListOf<String>()
        for (scale in listOf(1f, 1.75f)) {
            fun visit(name: String, open: () -> Unit, more: () -> Unit = {}) { open(); problems += rule.pageProblems("$name@$scale"); more(); back() }
            look = scale to (look.second + 1); rule.waitForIdle()
            visit("cash", { tapText("Full analysis", "insights_hub") }) {
                visit("cashHistory", { tap("cash_history", "cash_flow_page") }) { visit("month", { tap("month_row", "cash_history_page") }) }
                visit("year", { tap("cash_year", "cash_flow_page") })
            }
            visit("spending", { tapText("Spending", "insights_hub") }) {
                visit("categories", { tap("spending_categories", "spending_page") }) { visit("category", { tap("category_row", "categories_page") }) }
                visit("merchants", { tap("spending_merchants", "spending_page") }); visit("unusual", { tap("spending_unusual", "spending_page") })
            }
            visit("worth", { tapText("Total net worth", "insights_hub") }) {
                visit("worthHistory", { tapText("History", "net_worth_page") }) ; visit("assets", { tap("worth_assets", "net_worth_page") }) { visit("interest", { tap("assets_interest", "assets_page") }) }
            }
            visit("savings", { tapText("Savings analytics", "insights_hub") })
            visit("health", { tapText("Financial health", "insights_hub") }) { visit("healthDetails", { tapText("Full breakdown", "health_page") }) }
            visit("debt", { tapText("Debt & commitments", "insights_hub") }) { visit("utilization", { tap("debt_cards", "debt_page") }); visit("repayment", { tap("debt_loan", "debt_page") }) }
            visit("exports", { tapText("Reports & exports", "insights_hub") })
        }
        assertEquals(problems.distinct().joinToString("\n"), 0, problems.size)
    }

    @Test
    fun `hidden balances hide every rupee on the pages`() {
        runBlocking { prefs.setHideBalances(true) }
        rule.waitUntil(20_000) { rule.waitForIdle(); vm.uiState.value.prefs.hideBalances }
        val leaks = mutableListOf<String>()
        fun check(page: String) { rule.waitForIdle(); rule.onAllNodes(hasText("₹", substring = true)).fetchSemanticsNodes().forEach { n -> n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].forEach { t -> if (Regex("₹\\s?\\d").containsMatchIn(t.text) && "₹1,000" !in t.text) leaks += "$page: ${t.text}" } } }
        mapOf("Full analysis" to "cash", "Spending" to "spending", "Total net worth" to "worth", "Savings analytics" to "savings", "Financial health" to "health", "Debt & commitments" to "debt").forEach { (text, page) -> tapText(text, "insights_hub"); check(page); back() }
        tapText("Spending", "insights_hub")
        listOf("spending_categories", "spending_merchants", "spending_unusual").forEach { tap(it, "spending_page"); check(it); back() }
        assertEquals(leaks.joinToString("\n"), 0, leaks.size)
        runBlocking { prefs.setHideBalances(false) }
    }

    @Test
    fun `an earlier month is shown as it was then`() {
        tapText("Full analysis", "insights_hub")
        val before = DateUtils.shiftMonthKey(DateUtils.currentMonthKey(), -1)
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.waitUntil(20_000) { rule.waitForIdle(); vm.uiState.value.selectedMonthKey == before }
        assertEquals(before, vm.uiState.value.netWorthHistory.last().monthKey)
        rule.onNodeWithContentDescription("Next month").performClick()
    }
}
