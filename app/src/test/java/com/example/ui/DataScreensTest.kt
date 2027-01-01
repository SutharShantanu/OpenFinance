package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.platform.backup.BackupConfig
import com.example.platform.backup.LocalBackups
import com.example.platform.files.AppStorage
import com.example.ui.screens.data.DataActions
import com.example.ui.screens.data.DataScreen
import com.example.ui.screens.data.DataViewModel
import com.example.ui.screens.data.ReportsViewModel
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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
class DataScreensTest {
    @get:Rule
    val rule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var vm: DataViewModel

    @Before
    fun setup(): Unit = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        prefs.updateBackupConfig { BackupConfig() }
        repo = FinanceRepository(db.dao(), prefs, db)
        repo.ensureDefaultCategories()
        db.dao().upsertAccounts(listOf(AccountEntity(id = "a", name = "Main", type = "SAVINGS")))
        db.dao().upsertTransactions(listOf(tx("t1", 100)))
        val same = { b: ByteArray -> b }
        val backups = LocalBackups(context, repo, prefs, same, same)
        vm = DataViewModel(repo, prefs, backups, AppStorage(context, repo, db, backups))
        val reports = ReportsViewModel(repo, prefs)
        rule.setContent { OpenFinanceTheme(darkTheme = false, dynamicColor = false) { DataScreen(vm, reports, {}, DataActions()) } }
    }

    @After
    fun tearDown() {
        vm.viewModelScope.cancel()
        db.close()
        context.filesDir.deleteRecursively()
    }

    private fun tx(id: String, paise: Long, at: Long = 1) = TransactionEntity(id = id, type = "EXPENSE", amountPaise = paise, accountId = "a", categoryId = null, merchant = "Shop", timestampMillis = 1_766_000_000_000L, updatedAt = at)
    private suspend fun amounts() = db.dao().getAllTransactionsIncludingDeleted().associate { it.id to it.amountPaise }

    private fun waitFor(tag: String) = rule.waitUntil(20_000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(tag: String, page: String) {
        waitFor(page)
        rule.waitUntil(20_000) { runCatching { rule.onNodeWithTag(page).performScrollToNode(hasTestTag(tag)) }.isSuccess }
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    private fun makeBackup() {
        tap("backup_create", "backup_overview")
        waitFor("backup_create_page")
        rule.waitUntil(20_000) { runCatching { tap("create_continue", "backup_create_page"); rule.onNodeWithTag("backup_password_page").assertExists() }.isSuccess }
        rule.onNodeWithTag("password_first").performTextInput("long enough")
        rule.onNodeWithTag("password_second").performTextInput("different")
        tap("password_start", "backup_password_page")
        waitFor("password_error")
        rule.onNodeWithTag("password_second").performTextReplacement("long enough")
        tap("password_start", "backup_password_page")
        tap("progress_done", "backup_progress_page")
    }

    private fun openPreview() {
        tap("backup_restore", "backup_overview")
        tap("restore_choose", "restore_overview_page")
        tap("select_row", "restore_select_page")
        waitFor("unlock_password")
        rule.onNodeWithTag("unlock_password").performTextInput("wrong password")
        tap("unlock_go", "restore_unlock_page")
        waitFor("unlock_error")
        rule.onNodeWithTag("unlock_password").performTextReplacement("long enough")
        tap("unlock_go", "restore_unlock_page")
        waitFor("restore_preview_page")
    }

    @Test
    fun `a removed entry comes back only after the question is answered, and can go again`(): Unit = runBlocking {
        db.dao().upsertTransactions(listOf(tx("gone", 700).copy(merchant = "Gym", description = "Recurring payment", isDeleted = true)))
        vm.refresh()
        tap("data_personal", "backup_overview")
        tap("personal_removed", "personal_page")
        suspend fun deleted() = db.dao().getAllTransactionsIncludingDeleted().single { it.id == "gone" }.isDeleted
        tap("removed_gone", "removed_page")
        tap("removed_restore", "removed_page")
        rule.onNodeWithTag("removed_cancel").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("removed_confirm").fetchSemanticsNodes().isEmpty() }
        assertTrue("cancelled", deleted())
        tap("removed_restore", "removed_page")
        rule.onNodeWithTag("removed_confirm").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(20_000) { rule.waitForIdle(); runBlocking { !deleted() } }
        rule.waitUntil(20_000) { runCatching { tap("removed_undo", "removed_page") }.isSuccess }
        rule.waitUntil(20_000) { rule.waitForIdle(); runBlocking { deleted() } }
    }

    @Test
    fun `backup, choose per record, merge and undo`(): Unit = runBlocking {
        makeBackup()
        assertEquals(1, prefs.backupConfig.first().history.size)
        db.dao().upsertTransactions(listOf(tx("t1", 200, at = 9), tx("t2", 5)))
        openPreview()
        tap("preview_next", "restore_preview_page")
        waitFor("restore_conflicts_page")
        rule.onNodeWithTag("keep_t1").assertIsSelected()
        rule.onNodeWithTag("use_t1").performClick()
        tap("conflicts_next", "restore_conflicts_page")
        assertEquals("nothing changes before the last step", mapOf("t1" to 200L, "t2" to 5L), amounts())
        tap("confirm_restore", "restore_confirm_page")
        tap("restore_done", "restore_result_page")
        assertEquals(mapOf("t1" to 100L, "t2" to 5L), amounts())
        tap("restore_undo", "backup_overview")
        rule.onNodeWithText("Undo restore").performClick()
        tap("restore_done", "restore_result_page")
        assertEquals(mapOf("t1" to 200L, "t2" to 5L), amounts())
    }

    @Test
    fun `replace makes the phone match the backup, and cancelling changes nothing`(): Unit = runBlocking {
        makeBackup()
        db.dao().upsertTransactions(listOf(tx("t2", 5)))
        openPreview()
        tap("restore_replace", "restore_preview_page")
        tap("preview_next", "restore_preview_page")
        tap("confirm_cancel", "restore_confirm_page")
        assertEquals(2, amounts().size)
        openPreview()
        tap("restore_replace", "restore_preview_page")
        tap("preview_next", "restore_preview_page")
        tap("confirm_restore", "restore_confirm_page")
        tap("restore_done", "restore_result_page")
        assertEquals(mapOf("t1" to 100L), amounts())
    }

    @Test
    fun `leaving out records is remembered, and a schedule needs a passphrase`(): Unit = runBlocking {
        waitFor("backup_overview")
        rule.onNodeWithTag("backup_preferences").performClick()
        tap("prefs_include", "backup_preferences_page")
        rule.onNodeWithTag("include_CORE").assertIsNotEnabled()
        tap("include_WEALTH", "backup_include_page")
        rule.waitUntil(10_000) { rule.waitForIdle(); runBlocking { prefs.backupConfig.first().include.size == 5 } }
        rule.onNodeWithContentDescription("Back").performClick()
        tap("prefs_schedule", "backup_preferences_page")
        rule.onNodeWithTag("cadence_7").assertIsNotEnabled()
        assertTrue(rule.onAllNodesWithTag("schedule_passphrase").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `an export shows its rows before it can be saved`(): Unit = runBlocking {
        tap("data_export", "backup_overview")
        tap("export_records", "export_overview")
        tap("format_next", "export_format_page")
        tap("kind_ACCOUNTS", "export_scope_page")
        tap("scope_next", "export_scope_page")
        waitFor("export_save")
        rule.onNodeWithText("2 rows in 2 CSV files").assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        tap("kind_TRANSACTIONS", "export_scope_page")
        tap("scope_next", "export_scope_page")
        waitFor("export_save")
        rule.onNodeWithText("1 row").assertExists()
    }

    @Test
    fun `nothing is deleted until the word is typed`(): Unit = runBlocking {
        tap("data_personal", "backup_overview")
        tap("personal_delete", "personal_page")
        tap("delete_TRANSACTIONS", "delete_page")
        tap("delete_next", "delete_page")
        waitFor("typed_confirm_page")
        rule.onNodeWithTag("confirm_word").performTextInput("delete it")
        rule.onNodeWithTag("confirm_go").assertIsNotEnabled()
        assertEquals(1, amounts().size)
        rule.onNodeWithTag("confirm_word").performTextReplacement("DELETE")
        tap("confirm_go", "typed_confirm_page")
        tap("deleted_done", "deleted_page")
        assertEquals(0, amounts().size)
        assertEquals("the account stays", 1, db.dao().getAccountsOnce().size)
    }
}
