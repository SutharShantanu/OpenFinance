package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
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
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.PinVerification
import com.example.data.local.OpenFinanceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.ui.screens.security.SecurityScreen
import com.example.ui.screens.settings.SettingsViewModel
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
class SecurityScreensTest {
    @get:Rule
    val rule = createComposeRule()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var vm: SettingsViewModel
    private var chosen = 0
    private val opened = mutableListOf<String>()
    private var look by mutableStateOf(1f to 0)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        runBlocking { prefs.setAppLockPin(null); prefs.setAutoLockSeconds(30); prefs.setHideNotificationAmounts(false) }
        vm = SettingsViewModel(FinanceRepository(db.dao(), prefs, db), prefs)
    }

    @After
    fun tearDown() { vm.viewModelScope.cancel(); db.close(); runBlocking { prefs.setAppLockPin(null) } }

    private fun show() {
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, look.first)) { OpenFinanceTheme(darkTheme = look.first > 1f, dynamicColor = false) { key(look.second) { SecurityScreen(vm, {}, { chosen++ }, { opened += it }, {}) } } }
        }
        rule.waitForIdle()
    }

    private fun tap(tag: String) {
        if (rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
        rule.onNodeWithTag(tag).performClick(); rule.waitForIdle()
    }
    private fun pin(digits: String) { digits.forEach { tap("pin_$it") }; tap("pin_next") }
    private fun back() { rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle() }
    private fun until(ok: suspend () -> Boolean) = rule.waitUntil(15_000) { rule.waitForIdle(); runBlocking { ok() } }
    private suspend fun p() = prefs.preferences.first()

    @Test
    fun `a PIN is chosen twice, changed and turned off with its decoy`(): Unit = runBlocking {
        show()
        tap("security_lock"); tap("lock_require")
        rule.onNodeWithTag("pin_next").assertIsNotEnabled()
        tap("pin_1"); tap("pin_delete"); rule.onNodeWithContentDescription("0 of 4 digits entered").assertExists()
        pin("2468"); pin("1357")
        rule.onNodeWithTag("pin_note").assertTextContains("different", substring = true)
        assertFalse(p().hasAppPin)
        pin("2468"); pin("2468")
        until { p().hasAppPin }
        assertEquals("the app is told first, so it stays open", 1, chosen)
        assertTrue(prefs.verifyPinDetailed("2468") is PinVerification.Success)
        until { rule.onAllNodesWithTag("lock_decoy").fetchSemanticsNodes().isNotEmpty() }
        tap("lock_decoy"); tap("decoy_set"); pin("2468"); pin("2468")
        assertFalse("the same PIN is refused", p().hasDecoyPin)
        tap("decoy_set"); pin("9999"); pin("9999")
        until { p().hasDecoyPin }
        assertTrue((prefs.verifyPinDetailed("9999") as PinVerification.Success).isDecoy)
        back(); tap("lock_require")
        rule.onNodeWithText("Turn off").performClick()
        until { !p().hasAppPin && !p().hasDecoyPin }
    }

    @Test
    fun `lock timing and notification privacy are stored`(): Unit = runBlocking {
        prefs.setAppLockPin("2468")
        show()
        until { vm.uiState.value.prefs.hasAppPin }
        tap("security_lock"); tap("lock_timing"); tap("timing_300")
        until { p().autoLockSeconds == 300 }
        back(); back(); tap("security_notifications"); tap("notify_hide")
        until { p().hideNotificationAmounts }
        back(); tap("security_passphrase")
        assertEquals("recovery", opened.last())
    }

    @Test
    fun `every security page is usable at normal and large text`() {
        runBlocking { prefs.setAppLockPin("2468") }
        show(); until { vm.uiState.value.prefs.hasAppPin }
        val problems = mutableListOf<String>()
        for (scale in listOf(1f, 1.75f)) {
            look = scale to look.second + 1; rule.waitForIdle()
            fun visit(tag: String, more: () -> Unit = {}) { tap(tag); problems += rule.pageProblems("$tag@$scale", needsHeading = true); more(); back() }
            visit("security_lock") { visit("lock_timing"); visit("lock_change"); visit("lock_decoy"); visit("lock_recovery") }
            visit("security_notifications"); visit("security_drive")
        }
        assertEquals(problems.distinct().joinToString("\n"), 0, problems.size)
    }

    @Test
    fun `the lock screen says how many tries are left, and recovery needs Android's check`() {
        runBlocking { prefs.setAppLockPin("2468") }
        var verified = 0; var unlocked = false
        rule.setContent {
            OpenFinanceTheme(darkTheme = false, dynamicColor = false) {
                AppLockOverlay({ entered, done -> runBlocking { prefs.verifyPinDetailed(entered, { 1_000_000 }, { 1_000_000 }) }.let { if (it is PinVerification.Success) { unlocked = true; done(true, null) } else done(false, (it as PinVerification.Failure).message()) } }, onRecoverWithDeviceCredential = { verified++ })
            }
        }
        repeat(4) { i -> rule.onNodeWithTag("app_lock_pin_input").performTextInput("1111"); rule.waitForIdle(); rule.onNodeWithTag("app_lock_message").assertTextContains("${4 - i} attempt", substring = true) }
        rule.onNodeWithTag("app_lock_pin_input").performTextInput("1111"); rule.waitForIdle()
        rule.onNodeWithTag("app_lock_message").assertTextContains("Too many attempts", substring = true)
        rule.onNodeWithTag("app_lock_pin_input").performTextInput("2468"); rule.waitForIdle()
        assertFalse("the right PIN waits too", unlocked)
        assertEquals(emptyList<String>(), rule.pageProblems("lock"))
        rule.onNodeWithTag("app_lock_forgot").performClick(); rule.waitForIdle()
        assertEquals(emptyList<String>(), rule.pageProblems("recovery"))
        tap("recovery_device")
        assertEquals(1, verified)
    }
}
