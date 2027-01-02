package com.example.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.domain.engine.DebtPosition
import com.example.domain.engine.SplitupTotals
import com.example.ui.screens.home.SavingsAndDebt
import com.example.ui.screens.settings.PassphraseDialog
import com.example.ui.theme.OpenFinanceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp")
class SavingsAndDebtTest {
    @get:Rule
    val rule = createComposeRule()

    private data class Case(val p: DebtPosition, val splitup: SplitupTotals = SplitupTotals(), val accounts: Boolean = true, val masked: Boolean = false)
    private fun texts(part: String) = rule.onAllNodesWithText(part, substring = true).fetchSemanticsNodes().size

    @Test
    fun `coverage, what is left and the Splitup note tell the truth in every state`() {
        val day = 86_400_000L
        val debt = DebtPosition(10_000_00, 2_000_00, 20_000_00, 100_000_00, 0)
        var case by mutableStateOf(Case(debt))
        rule.setContent { OpenFinanceTheme(darkTheme = false, dynamicColor = false) { SavingsAndDebt(case.p, case.splitup, case.accounts, case.masked, nowMillis = 30 * day) } }
        rule.onNodeWithText("Savings cover 10% of your debt", substring = true).assertIsDisplayed()
        assertEquals(1, texts("Left after all debt")); assertEquals(1, texts("1,08,000")); assertEquals(0, texts("Splitup"))

        case = Case(debt.copy(cashPaise = 1_00, lentPaise = 0)); rule.waitForIdle()
        assertEquals(1, texts("less than 1%"))
        case = Case(debt.copy(cashPaise = 500_000_00)); rule.waitForIdle()
        assertEquals(1, texts("cover all of your debt"))
        case = Case(DebtPosition(5_000_00, 0, 0, 0, 0)); rule.waitForIdle()
        assertEquals(1, texts("No debt recorded")); assertEquals(0, texts("cover"))

        // Without an account the savings aren't zero, they are unknown.
        case = Case(debt.copy(cashPaise = 0, lentPaise = 0), accounts = false); rule.waitForIdle()
        assertEquals(1, texts("Savings not known yet")); assertEquals(0, texts("Left after all debt")); assertEquals(0, texts("%"))

        case = Case(debt, SplitupTotals(500_00, 200_00, 30 * day - 1)); rule.waitForIdle()
        assertEquals(1, texts("Includes Splitup: ")); assertEquals(0, texts("1970"))
        case = Case(debt, SplitupTotals(500_00, 200_00, 10 * day)); rule.waitForIdle()
        assertEquals("old balances carry their date", 1, texts("1970"))

        case = Case(debt, SplitupTotals(500_00, 200_00, 30 * day), masked = true); rule.waitForIdle()
        assertEquals(1, texts("Includes Splitup")); listOf("1,08", "500", "200", "%").forEach { assertEquals(it, 0, texts(it)) }
    }

    @Test
    fun `a new passphrase needs eight characters twice, an existing one is only tried`() {
        var new by mutableStateOf(true)
        var problem by mutableStateOf<String?>(null)
        var busy by mutableStateOf(false)
        val got = mutableListOf<String>()
        rule.setContent { OpenFinanceTheme(darkTheme = true, dynamicColor = false) { PassphraseDialog("T", "W", "Go", new, problem, busy, { got += it }, {}) } }
        fun type(tag: String, text: String) { rule.onNodeWithTag(tag).performTextClearance(); rule.onNodeWithTag(tag).performTextInput(text) }
        fun go() { rule.onNodeWithTag("passphrase_confirm").performClick(); rule.waitForIdle() }
        rule.onNodeWithTag("passphrase_confirm").assertIsNotEnabled()
        type("passphrase_first", "seven77"); type("passphrase_second", "seven77"); go()
        assertEquals(1, texts("at least 8"))
        type("passphrase_first", "eight888"); go()
        assertEquals(1, texts("are different")); assertEquals(emptyList<String>(), got)
        type("passphrase_second", "eight888"); go()
        assertEquals(listOf("eight888"), got)

        // Backups made before could have six characters.
        new = false; rule.waitForIdle(); type("passphrase_first", "sixsix"); go()
        assertEquals("sixsix", got.last())
        problem = "No match"; rule.waitForIdle()
        assertEquals(1, texts("No match"))
        busy = true; rule.waitForIdle(); rule.onNodeWithTag("passphrase_confirm").assertIsNotEnabled()
    }
}
