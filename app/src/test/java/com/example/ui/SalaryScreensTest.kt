package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.IncomeEntryStatus
import com.example.domain.engine.IncomeSourceKind
import com.example.domain.engine.SalaryEngine
import com.example.ui.screens.salary.SalaryScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.theme.OpenFinanceTheme
import kotlinx.coroutines.runBlocking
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
class SalaryScreensTest {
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
        runBlocking { repo.ensureDefaultCategories() }
    }

    private fun show() {
        // Decoy: no Drive or SMS access from a test.
        val vm = SettingsViewModel(repo, prefs, syncSms = { null }, isDecoy = true)
        rule.setContent { OpenFinanceTheme(darkTheme = false, dynamicColor = false) { SalaryScreen(vm, onBack = {}) } }
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("salary_overview").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun open(tag: String, list: String = "salary_overview") {
        rule.waitUntil(15_000) { runCatching { rule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag)) }.isSuccess }
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    private fun type(tag: String, text: String) = rule.onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
    private fun save() = rule.onAllNodesWithTag("form_save").let { it[it.fetchSemanticsNodes().size - 1].performScrollTo().performSemanticsAction(SemanticsActions.OnClick) }
    private fun back() = rule.onNodeWithContentDescription("Back").performClick()
    private val record = SalaryRecordEntity(
        id = "r", employerName = "Acme", designation = "Dev", effectiveDateMillis = 1_700_000_000_000L, monthlyGrossPaise = 100_000_50L, fixedCompensationPaise = 1, variableCompensationPaise = 0,
        annualCtcPaise = 1_300_000_00L, actualInHandPaise = 90_000_25L, deductionsPaise = 5_000_25L, pfContributionPaise = 5_000_00L
    )

    @Test
    fun `salary is built from components, edited, and a revision keeps the old one`(): Unit = runBlocking {
        show()
        rule.onNodeWithTag("btn_add_salary").performClick()
        save()
        rule.onNodeWithTag("form_error").assertExists()
        type("salary_employer", "Acme Labs")
        rule.onNodeWithTag("component_add").performScrollTo().performClick()
        rule.onNodeWithTag("component_amount").performTextInput("60000.75")
        save()
        rule.waitForIdle()
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getSalaryRecordsOnce().size == 1 } }
        val first = db.dao().getSalaryRecordsOnce().single()
        assertEquals(60_000_75L, first.monthlyGrossPaise)
        assertEquals("Basic Salary", SalaryEngine.decodeComponents(first.componentsJson).single().name)
        assertEquals("a salary setup is not income", 0, db.dao().getTransactionsOnce().size)

        open("salary_structure")
        rule.onNodeWithTag("salary_structure_page").performScrollToNode(hasTestTag("salary_revise"))
        rule.onNodeWithTag("salary_revise").performClick()
        rule.onNodeWithTag("salary_component").performScrollTo().performClick()
        type("component_amount", "70000.10")
        save()
        rule.waitForIdle()
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getSalaryRecordsOnce().size == 2 } }
        assertEquals(first, db.dao().getSalaryRecordsOnce().first { it.id == first.id })
        assertEquals(setOf(60_000_75L, 70_000_10L), db.dao().getSalaryRecordsOnce().map { it.monthlyGrossPaise }.toSet())
    }

    @Test
    fun `renaming the employer changes no amount`(): Unit = runBlocking {
        repo.saveSalaryRecord(record)
        val before = db.dao().getSalaryRecordsOnce().single()
        show()
        rule.waitUntil(15_000) { rule.onAllNodesWithText("Configure").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("btn_add_salary").performClick()
        type("salary_employer", "Acme India")
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getSalaryRecordsOnce().single().employerName == "Acme India" } }
        val after = db.dao().getSalaryRecordsOnce().single()
        assertEquals(before.copy(employerName = "Acme India", employeeEpfPaise = before.pfContributionPaise, updatedAt = after.updatedAt, revision = after.revision), after)
    }

    @Test
    fun `payslip paise survive an edit of another field`(): Unit = runBlocking {
        val slip = PayslipRecordEntity(id = "p", monthKey = "2026-11", employerName = "Acme", grossPaise = 154_200_29L, totalDeductionsPaise = 26_200_22L, netPaise = 128_000_07L, employeeEpfPaise = 7_200_58L, bonusPaise = 1L, reviewedByUser = true)
        repo.savePayslipRecord(slip)
        show()
        open("salary_payslips")
        rule.onNodeWithTag("payslips_page").performScrollToNode(hasText("Full library"))
        rule.onNodeWithText("Full library").performClick()
        rule.onNodeWithText("November 2026").performClick()
        rule.onNodeWithTag("payslip_page").performScrollToNode(hasTestTag("payslip_edit"))
        rule.onNodeWithTag("payslip_edit").performClick()
        type("payslip_field_5", "1250.05")
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getPayslipRecordsOnce().single().epsPaise == 1_250_05L } }
        val saved = db.dao().getPayslipRecordsOnce().single()
        assertEquals(slip.copy(epsPaise = 1_250_05L, updatedAt = saved.updatedAt, revision = saved.revision), saved)
    }

    @Test
    fun `money received part by part, and a bank credit is linked instead of added`(): Unit = runBlocking {
        repo.saveAccount(AccountEntity(id = "a", name = "HDFC"))
        repo.saveIncomeSource(IncomeSourceEntity(id = "s", name = "Tenant", kind = IncomeSourceKind.RENTAL.name, expectedAmountPaise = 20_000_50L, accountId = "a", categoryId = IncomeSourceKind.RENTAL.defaultCategoryId))
        repo.saveIncomeEntry(IncomeEntryEntity(id = "e", sourceId = "s", periodKey = "2026-12", expectedAmountPaise = 20_000_50L, expectedDateMillis = 1L, accountId = "a"))
        show()
        open("salary_income")
        rule.onNodeWithTag("income_page").performScrollToNode(hasText("Tenant · December 2026"))
        rule.onNodeWithText("Tenant · December 2026").performClick()
        type("receipt_amount", "5000.25")
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getIncomeEntriesOnce().single().receivedAmountPaise == 5_000_25L } }
        assertEquals(IncomeEntryStatus.PARTIAL.name, db.dao().getIncomeEntriesOnce().single().status)
        val posted = db.dao().getTransactionsOnce().single()
        assertTrue("filed under a real category", db.dao().getCategoriesOnce().any { it.id == posted.categoryId })

        // The rest arrives by bank SMS before the user records it.
        repo.saveTransaction(TransactionEntity(id = "bank", amountPaise = 15_000_25L, type = TransactionType.INCOME.name, accountId = "a", merchant = "Tenant NEFT"))
        rule.waitForIdle()
        rule.onNodeWithTag("income_page").performScrollToNode(hasText("Tenant · December 2026"))
        rule.onNodeWithText("Tenant · December 2026").performClick()
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("receipt_duplicate").fetchSemanticsNodes().isNotEmpty() }
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getIncomeEntriesOnce().single().status == IncomeEntryStatus.RECEIVED.name } }
        assertEquals("nothing is added twice", 2, db.dao().getTransactionsOnce().size)
        assertTrue(runCatching { repo.recordIncomeReceipt(db.dao().getIncomeEntriesOnce().single().copy(id = "x"), db.dao().getIncomeSourcesOnce().single(), 15_000_25L, "a", existingTransactionId = "bank") }.isFailure)
    }

    @Test
    fun `PF details stay masked and contributions stay apart`(): Unit = runBlocking {
        repo.saveEpfContribution(EpfContributionEntity(id = "c", monthKey = "2026-11", employeeEpfPaise = 7_200_50L, employerEpfPaise = 5_950_00L, epsPaise = 1_250_00L))
        show()
        open("salary_epf")
        rule.onNodeWithText("Balance unavailable").assertIsDisplayed()
        rule.onNodeWithTag("pf_edit").performClick()
        type("pf_opening", "722600.75")
        type("pf_uan", "73")
        save()
        rule.onNodeWithTag("form_error").assertExists()
        type("pf_uan", "7391")
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getAllPfAccountsIncludingDeleted().isNotEmpty() } }
        val pf = db.dao().getAllPfAccountsIncludingDeleted().single()
        assertEquals("7391" to 722_600_75L, pf.uanLastFour to pf.openingBalancePaise)
        rule.waitUntil(15_000) { rule.onAllNodesWithText("UAN •••• •••• ••91", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodesWithText("7391", substring = true).fetchSemanticsNodes().isEmpty())
        // Reopening the form doesn't reveal the digits either, and saving keeps them.
        rule.onNodeWithTag("pf_edit").performClick()
        assertTrue(rule.onAllNodesWithText("7391", substring = true).fetchSemanticsNodes().isEmpty())
        save()
        rule.waitUntil(15_000) { runBlocking { db.dao().getAllPfAccountsIncludingDeleted().single().revision > pf.revision } }
        assertEquals("7391", db.dao().getAllPfAccountsIncludingDeleted().single().uanLastFour)
        rule.onNodeWithTag("epf_page").performScrollToNode(hasTestTag("epf_history"))
        rule.onNodeWithTag("epf_history").performClick()
        rule.onNodeWithText("Employee EPF ₹7,200.50 · Employer EPF ₹5,950 · EPS ₹1,250", substring = true).assertIsDisplayed()
    }

    @Test
    fun `every page opens with sample data and goes back`(): Unit = runBlocking {
        repo.loadDemoData()
        repo.savePayslipRecord(PayslipRecordEntity(monthKey = "2026-11", netPaise = 112_500_00L, grossPaise = 136_000_00L))
        repo.savePayslipRecord(PayslipRecordEntity(monthKey = "2026-10", netPaise = 100_00L, grossPaise = 200_00L))
        repo.saveEpfContribution(EpfContributionEntity(monthKey = "2026-10", employeeEpfPaise = 1, employerEpfPaise = 2, epsPaise = 3))
        show()
        listOf(
            "salary_month" to "salary_month_page", "salary_payslips" to "payslips_page", "salary_reconcile" to "reconciliation_page", "salary_epf" to "epf_page", "salary_income" to "income_page",
            "salary_history" to "salary_history_page", "salary_structure" to "salary_structure_page", "salary_revisions" to "salary_revisions_page", "salary_annual" to "annual_page"
        ).forEach { (row, page) ->
            open(row)
            rule.onNodeWithTag(page).assertIsDisplayed()
            back()
        }
        open("salary_reconcile")
        rule.onAllNodesWithText("October 2026").onFirst().performClick()
        rule.onNodeWithTag("match_reason").assertIsDisplayed()
    }

    @Test
    fun `PF details travel in encrypted backups, not in plain exports`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        repo.savePfAccount(PfAccountEntity(uanLastFour = "7391", openingBalancePaise = 722_600_75L, openingBalanceDate = "2026-04-01", establishmentName = "Acme"))
        repo.savePayslipRecord(PayslipRecordEntity(id = "p", monthKey = "2026-11", netPaise = 128_000_07L))
        val saved = db.dao().getAllPfAccountsIncludingDeleted().single()
        val plain = repo.exportJsonBackupString(plainText = true)
        assertFalse(plain.contains("7391"))
        val archive = repo.exportOfbakArchive("vault-pass-2026", "vault-pass-2026")
        assertTrue(repo.previewOfbakRestore(archive, "vault-pass-2026").hasPfAccount)

        fun fresh() = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build().let { it to FinanceRepository(it.dao(), prefs, it) }
        listOf(true, false).forEach { replace ->
            val (other, target) = fresh()
            target.restoreFromOfbakArchive(archive, "vault-pass-2026", replaceExisting = replace)
            assertEquals("replace=$replace", saved, other.dao().getAllPfAccountsIncludingDeleted().single())
            assertEquals(128_000_07L, other.dao().getPayslipRecordsOnce().single().netPaise)
        }
        // A newer plain export must not wipe the digits stored here.
        val (other, target) = fresh()
        target.savePfAccount(saved.copy(openingBalancePaise = 800_000_00L))
        repo.restoreFromJsonPayload(target.exportJsonBackupString(plainText = true))
        db.dao().getAllPfAccountsIncludingDeleted().single().let { assertEquals("7391" to 800_000_00L, it.uanLastFour to it.openingBalancePaise) }
        // Backups from before this field restore, and leave local details alone when merging.
        repo.restoreFromJsonPayload("""{"formatVersion":3,"transactions":[{"id":"old","amountPaise":5,"type":"INCOME","categoryId":"cat_refunds"}]}""")
        assertEquals("7391", db.dao().getAllPfAccountsIncludingDeleted().single().uanLastFour)
        assertEquals("cat_refund", db.dao().getTransactionById("old")!!.categoryId)
        assertTrue(other.isOpen)
    }

    @Test
    fun `payslip import reads paise, and refuses what it can't read`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
        fun pdf(password: String?) = java.io.ByteArrayOutputStream().also { out ->
            com.tom_roush.pdfbox.pdmodel.PDDocument().use { doc ->
                val page = com.tom_roush.pdfbox.pdmodel.PDPage().also(doc::addPage)
                com.tom_roush.pdfbox.pdmodel.PDPageContentStream(doc, page).use { c ->
                    c.beginText(); c.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 12f); c.setLeading(16f); c.newLineAtOffset(50f, 700f)
                    listOf("Payslip November 2026", "Gross Earnings 1,36,000.50", "Provident Fund 9,000.25", "Net Pay 1,12,500.29").forEach { c.showText(it); c.newLine() }
                    c.endText()
                }
                if (password != null) doc.protect(com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy(password, password, com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission()))
                doc.save(out)
            }
        }.toByteArray()
        fun uri(name: String, bytes: ByteArray) = android.net.Uri.fromFile(java.io.File(context.cacheDir, name).apply { writeBytes(bytes) })
        val vm = SettingsViewModel(repo, prefs, syncSms = { null }, isDecoy = true)
        val folder = java.io.File(context.filesDir, "payslips_local")

        val read = vm.importLocalPayslipDraft(context, uri("nov.pdf", pdf(null))).getOrThrow()
        assertEquals(listOf("2026-11", 136_000_50L, 112_500_29L, 9_000_25L), listOf(read.monthKey, read.grossPaise, read.netPaise, read.employeeEpfPaise))
        assertTrue(java.io.File(read.localFilePath!!).exists())
        assertEquals("nothing is saved until the user confirms", 0, db.dao().getPayslipRecordsOnce().size)
        vm.discardPayslipDraft(read)
        assertFalse(java.io.File(read.localFilePath!!).exists())

        val locked = pdf("secret1")
        assertTrue(vm.importLocalPayslipDraft(context, uri("a.pdf", locked)).getOrThrow().let { it.isLocked && it.netPaise == null })
        assertTrue(vm.importLocalPayslipDraft(context, uri("b.pdf", locked), "wrong").getOrThrow().isLocked)
        assertEquals(112_500_29L, vm.importLocalPayslipDraft(context, uri("c.pdf", locked), "secret1").getOrThrow().netPaise)

        val files = folder.list()!!.size
        listOf(uri("empty.pdf", ByteArray(0)), uri("text.pdf", "hello".toByteArray()), android.net.Uri.fromFile(java.io.File("/nowhere/x.pdf")))
            .forEach { assertTrue(vm.importLocalPayslipDraft(context, it).isFailure) }
        assertEquals("a refused file leaves nothing behind", files, folder.list()!!.size)
    }
}
