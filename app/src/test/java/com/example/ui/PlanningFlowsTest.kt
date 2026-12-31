package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.util.DateUtils
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.remainingPaise
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.ui.screens.activity.ActivityScreen
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.planning.PlanningScreen
import com.example.ui.screens.planning.PlanningViewModel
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

/** Cards, loans, budgets, goals, bills, calendar and money between people: the pages and what they do to the ledger. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp")
class PlanningFlowsTest {
    @get:Rule
    val rule = createComposeRule()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var planning: PlanningViewModel
    private lateinit var activity: ActivityViewModel
    private var look by mutableStateOf(1f to 0)
    private var target by mutableStateOf<String?>(null)
    private var ious by mutableStateOf(false)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        val prefs = UserPreferencesRepository(context)
        repo = FinanceRepository(db.dao(), prefs, db)
        runBlocking {
            prefs.setHideBalances(false); repo.ensureDefaultCategories(); repo.loadDemoData()
            repo.savePersonDebt(PersonDebtEntity(id = "iou1", personName = "Asha", direction = DebtDirection.LENT.name, amountPaise = 10_000_00L))
        }
        planning = PlanningViewModel(repo, prefs)
        activity = ActivityViewModel(repo, prefs)
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, look.first)) {
                OpenFinanceTheme(darkTheme = look.first > 1f, dynamicColor = false) {
                    key(look.second, ious) {
                        if (ious) ActivityScreen(activity, openIous = true) else PlanningScreen(planning, openTarget = target, onConsumedTarget = { target = null })
                    }
                }
            }
        }
        rule.waitUntil(20_000) { rule.waitForIdle(); planning.uiState.value.loans.isNotEmpty() && planning.uiState.value.cardSummaries.isNotEmpty() }
    }

    @After
    fun tearDown() { planning.viewModelScope.cancel(); activity.viewModelScope.cancel(); db.close() }

    private fun shown(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun settle(done: () -> Boolean) = rule.waitUntil(15_000) { rule.waitForIdle(); done() }
    private fun goTo(t: String) { target = t; settle { target == null } }
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag).onFirst().performClick(); rule.waitForIdle() }
    private fun tapIn(list: String, text: String) { rule.onNodeWithTag(list).performScrollToNode(hasText(text)); rule.onAllNodesWithText(text).onFirst().performClick(); rule.waitForIdle() }
    private fun type(tag: String, text: String) { rule.onNodeWithTag(tag).performScrollTo().performTextClearance(); rule.onNodeWithTag(tag).performTextInput(text) }
    private fun pick(tag: String, choice: String) { rule.onNodeWithTag(tag).performScrollTo().performClick(); rule.waitForIdle(); rule.onAllNodesWithText(choice).onFirst().performClick(); rule.waitForIdle() }
    private fun save() { rule.onNodeWithTag("form_save").performScrollTo().performClick(); rule.waitForIdle() }
    private fun back() { rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle() }
    private fun flow() = runBlocking { AccountingEngine.computeMonthlyCashFlow(DateUtils.currentMonthKey(), db.dao().getTransactionsOnce()) }
    private fun allTx() = runBlocking { db.dao().getTransactionsOnce().filter { !it.isDeleted } }

    @Test
    fun `a recorded card payment is a transfer and lowers what the card owes`() {
        val cs = planning.uiState.value.cardSummaries.first { it.currentOutstandingPaise > 5_000_00L }
        val before = flow()
        goTo("CARDS:${cs.card.id}:payments")
        rule.onNodeWithTag("card_activity").performScrollToNode(hasTestTag("record_card_payment"))
        tap("record_card_payment")
        type("card_payment_amount", "0"); save()
        assertTrue(shown("sheet_error_text"))
        type("card_payment_amount", "1234"); save()
        settle { allTx().any { it.isCreditCardBillPayment && it.amountPaise == 1_234_00L } }
        settle { planning.uiState.value.cardSummaries.first { it.card.id == cs.card.id }.currentOutstandingPaise == cs.currentOutstandingPaise - 1_234_00L }
        assertEquals(before.incomePaise to before.expensePaise, flow().let { it.incomePaise to it.expensePaise })
    }

    @Test
    fun `editing a loan keeps its status and history`() {
        val loan = planning.uiState.value.loans.first { !it.id.startsWith("ccemi-") }
        runBlocking { repo.saveLoan(loan.copy(status = "FORECLOSED")) }
        settle { planning.uiState.value.loans.first { it.id == loan.id }.status == "FORECLOSED" }
        goTo("LOANS:${loan.id}")
        tap("planning_edit"); type("loan_name", "Renamed loan"); save()
        settle { planning.uiState.value.loans.first { it.id == loan.id }.name == "Renamed loan" }
        val after = planning.uiState.value.loans.first { it.id == loan.id }
        assertEquals("FORECLOSED", after.status)
        assertEquals(
            listOf<Any?>(loan.originalPrincipalPaise, loan.interestRateBps, loan.emiAmountPaise, loan.tenureMonths, loan.paidInstallments, loan.paymentDayOfMonth, DateUtils.monthKeyFromMillis(loan.startDateMillis), loan.createdAt),
            listOf<Any?>(after.originalPrincipalPaise, after.interestRateBps, after.emiAmountPaise, after.tenureMonths, after.paidInstallments, after.paymentDayOfMonth, DateUtils.monthKeyFromMillis(after.startDateMillis), after.createdAt)
        )
    }

    @Test
    fun `repayments between people never count as income and only a chosen account changes`() {
        ious = true
        settle { shown("ious_page") && activity.uiState.value.personDebts.isNotEmpty() }
        val count = allTx().size
        val before = flow()
        tapIn("ious_page", "Asha")
        rule.onNodeWithTag("person_details").performScrollToNode(hasTestTag("record_repayment"))
        tap("record_repayment")
        type("repayment_amount", "10001"); save()
        assertTrue("more than the open amount is refused", shown("form_error"))
        type("repayment_amount", "3000"); save()
        settle { runBlocking { db.dao().getPersonDebtsOnce().first { it.id == "iou1" }.remainingPaise == 7_000_00L } }
        assertEquals("no account chosen, so the ledger stays as it was", count, allTx().size)

        val account = activity.uiState.value.accounts.first()
        rule.onNodeWithTag("person_details").performScrollToNode(hasTestTag("record_repayment"))
        tap("record_repayment")
        type("repayment_amount", "2000"); pick("repayment_account", account.name); type("repayment_interest", "50"); save()
        settle { runBlocking { db.dao().getPersonDebtsOnce().first { it.id == "iou1" }.remainingPaise == 5_000_00L } }
        settle { activity.uiState.value.allTransactions.count { it.paymentTarget == "iou:iou1" } == 2 }
        val now = flow()
        assertEquals("only the interest is income", before.incomePaise + 50_00L, now.incomePaise)
        assertEquals(before.expensePaise, now.expensePaise)
        listOf("Repayment", "Interest or fee", "Recorded without an account").forEach { rule.onNodeWithTag("person_details").performScrollToNode(hasText(it)) }
    }

    /** Every page and form, plain and at 175%, light and dark: opens, controls are named and large enough. */
    @Test
    fun `every planning page is usable at normal and large text`() {
        val problems = mutableListOf<String>()
        val s = planning.uiState.value
        val card = s.cardSummaries.first().card.id
        val loan = s.loans.first { !it.id.startsWith("ccemi-") }.id
        val pages = listOf(
            "CARDS:$card:billing" to "card_billing", "CARDS:$card:activity" to "card_activity", "CARDS:$card:payments" to "card_activity",
            "LOANS:$loan:schedule" to "loan_schedule", "BUDGETS::history" to "budget_history", "BUDGETS::alerts" to "budget_alerts"
        )
        for (scale in listOf(1f, 1.75f)) {
            look = scale to (look.second + 1); rule.waitForIdle()
            fun check(name: String) { problems += rule.pageProblems("$name@$scale", needsHeading = false) }
            fun form(name: String) { assertTrue(name, shown("form_save") || shown("prepay_simulator")); check(name); rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle() }
            pages.forEach { (t, tag) -> goTo(t); assertTrue(t, shown(tag)); check(tag) }
            goTo("LOANS:$loan:schedule")
            rule.onAllNodes(hasText("#", substring = true)).onFirst().performClick(); rule.waitForIdle()
            assertTrue(shown("emi_details")); check("emi_details"); back(); assertTrue(shown("loan_schedule")); back()
            tap("planning_edit"); form("edit_loan")
            tapIn("loan_detail", "Prepayment simulator"); form("prepay")
            listOf("BUDGETS", "CARDS", "LOANS", "GOALS", "RECURRING").forEach { goTo(it); tap("planning_add"); form("add_$it") }
            goTo("GOALS:${s.goals.first().id}")
            tapIn("goal_detail", "Add contribution"); form("contribution")
            tapIn("goal_detail", "Withdraw"); form("withdraw")
            goTo("CALENDAR"); settle { shown("calendar_page") }
            val event = planning.uiState.value.calendarEvents.first()
            tapIn("calendar_page", event.title)
            assertTrue(shown("event_details")); check("event_details"); back(); assertTrue(shown("calendar_page"))
            ious = true; settle { shown("ious_page") && activity.uiState.value.personDebts.isNotEmpty() }; check("ious")
            rule.onNodeWithTag("ious_page").performScrollToNode(hasTestTag("record_lent")); tap("record_lent"); form("record_iou")
            tapIn("ious_page", "Asha"); check("person_details")
            rule.onNodeWithTag("person_details").performScrollToNode(hasTestTag("record_repayment")); tap("record_repayment"); form("record_repayment")
            ious = false; rule.waitForIdle()
        }
        assertEquals(problems.distinct().joinToString("\n"), 0, problems.size)
    }
}
