package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.platform.backup.BackupConfig
import com.example.ui.screens.guide.GUIDED
import com.example.ui.screens.guide.GuideActions
import com.example.ui.screens.guide.GuideScreen
import com.example.ui.screens.guide.GuideViewModel
import com.example.ui.screens.guide.LESSONS
import com.example.ui.screens.guide.canResume
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp")
class GuideScreensTest {
    @get:Rule
    val rule = createComposeRule()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefs: UserPreferencesRepository
    private var closed = false
    private val models = mutableListOf<GuideViewModel>()
    private val opened = mutableListOf<String>()

    @Before
    fun setup(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        prefs.setOnboardingCompleted(false); prefs.setSetupPage(""); prefs.setSetupReminder(false)
        repo = FinanceRepository(db.dao(), prefs, db)
        repo.ensureDefaultCategories()
    }

    @After
    fun tearDown() { models.forEach { it.viewModelScope.cancel() }; db.close() }

    private fun show(start: String, firstRun: Boolean = false, scale: Float = 1f, dark: Boolean = false) {
        val vm = GuideViewModel(repo, prefs).also { models += it }
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                OpenFinanceTheme(darkTheme = dark, dynamicColor = false) { GuideScreen(vm, BackupConfig(), {}, start, firstRun, GuideActions({ opened += it }, { opened += "security" }), { closed = true }) }
            }
        }
        until { vm.state.value.loaded }
        rule.waitForIdle()
    }

    private fun tap(tag: String) {
        val lists = rule.onAllNodesWithTagOrNone(tag)
        if (!lists) rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
        rule.onNodeWithTag(tag).performClick(); rule.waitForIdle()
    }
    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagOrNone(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    /** waitUntil alone never runs the main looper, which the view model reports on. */
    private fun until(ok: () -> Boolean) = rule.waitUntil(15_000) { rule.waitForIdle(); ok() }
    private fun waitFor(tag: String) = until { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun p() = runBlocking { prefs.preferences.first() }

    @Test
    fun `the introduction leads through setup to real records`(): Unit = runBlocking {
        show("welcome", firstRun = true)
        repeat(4) { tap("guide_next") }
        tap("guide_next"); tap("setup_guided")
        // Everything before the first account only informs or asks; nothing has to be allowed.
        repeat(GUIDED.indexOf("account")) { tap("guide_next") }
        waitFor("guide_account")
        until { p().setupPage == "account" }
        tap("guide_save"); rule.onNodeWithTag("guide_error").assertExists()
        rule.onNodeWithTag("account_name").performTextInput("Main")
        rule.onNodeWithTag("account_balance").performTextInput("1,250.75")
        tap("guide_save"); waitFor("guide_entry")
        rule.onNodeWithTag("entry_amount").performTextInput("0")
        tap("guide_save"); rule.onNodeWithTag("guide_error").assertExists()
        rule.onNodeWithTag("entry_amount").performTextReplacement("50.25")
        tap("guide_save"); waitFor("guide_budget")
        tap("guide_skip"); waitFor("guide_goal")
        rule.onNodeWithTag("goal_name").performTextInput("Reserve")
        rule.onNodeWithTag("goal_amount").performTextInput("5000")
        tap("guide_save"); waitFor("guide_complete")
        tap("guide_next"); tap("guide_next")
        until { closed && p().onboardingCompleted }
        assertEquals(1_200_50L, repo.accountBalances().values.single())
        assertEquals(5_000_00L, db.dao().getSavingsGoalsOnce().single().targetAmountPaise)
        assertEquals(0, db.dao().getBudgetsOnce().size)
        assertTrue("budget and lock are still open", p().setupReminder)
        assertEquals("", p().setupPage)
    }

    @Test
    fun `skipping ends the first run, and an interrupted one continues where it was`(): Unit = runBlocking {
        assertTrue(canResume("permissions")); assertFalse(canResume("lesson:budgets")); assertFalse(canResume(""))
        show("permissions", firstRun = true)
        rule.onNodeWithTag("guide_permissions").assertIsDisplayed()
        tap("guide_next"); waitFor("guide_messages")
        repeat(2) { rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle() }
        waitFor("guide_welcome")
        assertFalse("a resumed run can still be looked at from the start", closed)
        tap("guide_skip")
        assertTrue(closed)
        until { p().onboardingCompleted }
        assertEquals(0, db.dao().getTransactionsOnce().size)
    }

    @Test
    fun `opened from help, nothing is reset and saving returns to the list`(): Unit = runBlocking {
        prefs.setOnboardingCompleted(true)
        show("checklist")
        tap("step_ACCOUNT")
        rule.onNodeWithTag("account_name").performTextInput("Cash")
        tap("guide_save"); waitFor("guide_checklist_page")
        rule.onNodeWithText("Done").assertExists()
        tap("step_GOAL"); rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        assertTrue(closed)
        assertFalse(p().setupReminder)
    }

    @Test
    fun `guides follow each other and only read`(): Unit = runBlocking {
        show("terms")
        tap("lesson_${LESSONS.first().id}")
        LESSONS.drop(1).forEach { tap("lesson_next"); rule.onNodeWithText(it.headline).assertExists() }
        tap("lesson_done"); waitFor("guide_terms")
        assertEquals(0, db.dao().getTransactionsOnce().size + db.dao().getAccountsOnce().size + db.dao().getBudgetsOnce().size)
    }

    private val pages = listOf("welcome", "how", "visibility", "private", "ready", "setup", "personal", "currency", "financial", "summary", "local", "offline", "start", "account", "entry", "budget", "goal", "lock", "complete",
        "dashboard", "checklist", "progress", "resume", "help", "terms", "storage", "privacy", "privacyPrefs", "sensitive", "ownership", "design", "permissions", "messages", "notifications", "files", "optional", "access") + LESSONS.map { "lesson:${it.id}" }

    /** Every page at 100%, 130% and 175%: opens, has a heading, and each control is named and at least 48dp tall. */
    @Test
    fun `every page is usable at each text size`() {
        val vm = GuideViewModel(repo, prefs).also { models += it }
        var page by androidx.compose.runtime.mutableStateOf(pages.first() to 1f)
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, page.second)) {
                OpenFinanceTheme(darkTheme = page.second == 1.3f, dynamicColor = false) { androidx.compose.runtime.key(page) { GuideScreen(vm, BackupConfig(), {}, page.first, true, GuideActions(), {}) } }
            }
        }
        val problems = mutableListOf<String>()
        val clickable = SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
        for (scale in listOf(1f, 1.3f, 1.75f)) for (name in pages) {
            page = name to scale; rule.waitForIdle()
            val nodes = rule.onAllNodes(clickable).fetchSemanticsNodes()
            if (rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().isEmpty()) problems += "$name@$scale has no heading"
            nodes.forEach { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty() + n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty() + n.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
                val minimum = 47.5f * rule.density.density
                if (label.isBlank()) problems += "$name@$scale unnamed control"
                // A control cut by the edge of the list is still tall enough once scrolled in.
                if (n.size.height < minimum) problems += "$name@$scale '$label' is ${n.size.height / rule.density.density}dp"
            }
        }
        assertEquals(problems.distinct().joinToString("\n"), 0, problems.size)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `a tablet shows the same pages without stretching them`() {
        show("welcome", firstRun = true)
        val width = rule.onNodeWithTag("guide_welcome").fetchSemanticsNode().size.width / rule.density.density
        assertTrue("$width", width in 500f..640.5f)
        rule.onNodeWithTag("guide_next").assertIsDisplayed()
    }

    @Test
    fun `leaving for backup or security ends a first run first`() {
        show("start", firstRun = true)
        tap("start_restore")
        assertEquals(listOf("select"), opened)
        assertTrue(closed)
        until { p().onboardingCompleted }
    }
}
