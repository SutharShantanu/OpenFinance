package com.example.platform.backup

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.EncryptedReceiptMeta
import com.example.core.security.OfbakArchiveManager
import com.example.core.security.ReceiptCryptoManager
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BackupGroup
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LocalBackupsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val password = "a long passphrase"
    private val all = BackupGroup.entries.toSet()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var backups: LocalBackups
    private val slipBytes = "%PDF-1.4 payslip".toByteArray()
    private val receiptBytes = ByteArray(5_000) { (it % 251).toByte() }

    /** Reversible stand-in for the Keystore, which Robolectric doesn't have. */
    private fun flip(b: ByteArray) = ByteArray(b.size) { (b[it].toInt() xor 0x5A).toByte() }

    @Before
    fun setup(): Unit = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        prefs.updateBackupConfig { BackupConfig() }
        repo = FinanceRepository(db.dao(), prefs, db)
        backups = LocalBackups(context, repo, prefs, ::flip, ::flip)
        repo.ensureDefaultCategories()
        db.dao().upsertAccounts(listOf(AccountEntity(id = "a", name = "Main", type = "SAVINGS", openingBalancePaise = 1_000_01L), AccountEntity(id = "b", name = "Cash", type = "CASH")))
        db.dao().upsertTransactions(listOf(tx("t1", 250_50L), tx("t2", 99L), tx("t3", 10_00L).copy(isDeleted = true)))
        db.dao().upsertInvestments(listOf(InvestmentEntity(id = "i", name = "Fund", principalPaise = 5, currentValuePaise = 7)))
        db.dao().upsertPersonDebts(listOf(PersonDebtEntity(id = "d", personName = "Asha", direction = "LENT", amountPaise = 500)))
        val slip = File(context.filesDir, "payslips_local/p.pdf").apply { parentFile!!.mkdirs(); writeBytes(slipBytes) }
        db.dao().upsertPayslipRecord(PayslipRecordEntity(id = "p", monthKey = "2026-11", employerName = "Acme", netPaise = 12_34L, localFilePath = slip.path, localFileName = "nov.pdf"))
        ReceiptCryptoManager.storeWithId(context, "r1", EncryptedReceiptMeta("bill.jpg", "image/jpeg"), receiptBytes, ::flip)
        db.dao().upsertTransactions(listOf(tx("t1", 250_50L).copy(receiptUri = "encrypted://r1".let { ReceiptCryptoManager.SCHEME_PREFIX + "r1" })))
        prefs.setInsurancePoliciesJson("""[{"id":"x"}]""")
    }

    @After
    fun tearDown() {
        db.close()
        context.filesDir.deleteRecursively()
    }

    private fun tx(id: String, paise: Long) = TransactionEntity(
        id = id, type = "EXPENSE", amountPaise = paise, accountId = "a", categoryId = null, merchant = "Shop $id", timestampMillis = 1_766_000_000_000L, updatedAt = 1_000L
    )

    private suspend fun records() = repo.backupPayload().copy(exportedAtMillis = 0)
    private fun failure(block: suspend () -> Unit): String = runBlocking { runCatching { block() }.exceptionOrNull() }.let { assertNotNull("expected a failure", it); assertTrue("$it", it is BackupProblem); it!!.message!! }

    @Test
    fun `a full backup survives a wiped phone, records files and settings alike`(): Unit = runBlocking {
        val before = records()
        val stages = mutableListOf<BackupStage>()
        val entry = backups.create(password, BackupTarget.App, all) { stages += it }
        assertEquals(BackupStage.entries, stages)
        assertNotNull(entry.verifiedAtMillis)
        assertEquals(before.recordCount, entry.records)
        assertEquals(2, entry.documents)
        val bytes = backups.read(entry.location)
        assertFalse("nothing readable in the file", String(bytes, Charsets.ISO_8859_1).contains("Shop t1"))

        db.clearAllTables()
        File(context.filesDir, "payslips_local").deleteRecursively()
        File(context.filesDir, "encrypted_receipts").deleteRecursively()
        prefs.setInsurancePoliciesJson("")

        val result = backups.restore(backups.open(bytes, password), replace = true)
        assertEquals(before, records())
        assertEquals(2, result.documents)
        assertEquals(0, result.documentsFailed)
        assertArrayEquals(slipBytes, File(repo.payslipRecords.first().single().localFilePath!!).readBytes())
        assertArrayEquals(receiptBytes, ReceiptCryptoManager.unpackEnvelope(flip(File(context.filesDir, "encrypted_receipts/r1.enc").readBytes()))!!.second)
        assertEquals("""[{"id":"x"}]""", prefs.preferences.first().insurancePoliciesJson)
    }

    @Test
    fun `replace can be undone exactly`(): Unit = runBlocking {
        val archive = backups.read(backups.create(password, BackupTarget.App, all).location)
        db.dao().upsertTransactions(listOf(tx("new", 777L), tx("t2", 98L).copy(updatedAt = 5_000)))
        val before = records()
        backups.restore(backups.open(archive, password), replace = true)
        assertNull(db.dao().getAllTransactionsIncludingDeleted().firstOrNull { it.id == "new" })
        assertNotNull(backups.undoAvailableSince())
        backups.undoRestore()
        assertEquals(before, records())
        assertNull(backups.undoAvailableSince())
    }

    @Test
    fun `restoring a backup made before a deletion lets newer bank messages count again`(): Unit = runBlocking {
        val opened = backups.open(backups.read(backups.create(password, BackupTarget.App, all).location), password)
        prefs.setIgnoreMessagesUntil(opened.payload.exportedAtMillis + 5_000)
        backups.restore(opened, replace = true)
        assertEquals(opened.payload.exportedAtMillis, prefs.preferences.first().ignoreMessagesUntilMillis)
        prefs.setIgnoreMessagesUntil(0)
    }

    @Test
    fun `merge keeps newer records and follows the user's choice where both changed`(): Unit = runBlocking {
        db.dao().upsertTransactions(listOf(tx("both", 100L).copy(updatedAt = 3_000)))
        val archive = backups.read(backups.create(password, BackupTarget.App, all).location)
        db.dao().upsertTransactions(listOf(tx("t2", 98L).copy(updatedAt = 5_000), tx("only here", 5L), tx("both", 200L).copy(updatedAt = 2_000)))
        val opened = backups.open(archive, password)
        assertEquals(1, opened.count(DifferenceKind.PHONE_NEWER))
        assertEquals(1, opened.count(DifferenceKind.BACKUP_NEWER))
        assertEquals(1, opened.count(DifferenceKind.ONLY_ON_PHONE))
        val rows = suspend { db.dao().getAllTransactionsIncludingDeleted().associate { it.id to it.amountPaise } }

        backups.restore(opened, replace = false)
        assertEquals(98L, rows()["t2"]); assertEquals(5L, rows()["only here"]); assertEquals(100L, rows()["both"])
        backups.undoRestore()
        backups.restore(backups.open(archive, password), replace = false, useBackupFor = setOf("t2"), keepPhoneFor = setOf("both"))
        assertEquals(99L, rows()["t2"]); assertEquals(200L, rows()["both"])
        assertEquals("a second merge adds nothing", rows().size, run { backups.restore(backups.open(archive, password), false); rows().size })
    }

    @Test
    fun `balances shown before a restore are the ones it leaves behind`(): Unit = runBlocking {
        val opened = backups.open(backups.read(backups.create(password, BackupTarget.App, all).location), password)
        val old = db.dao().getAccountsOnce().first { it.id == "a" }
        // As after importing older entries: they are offset, so the balance didn't move.
        db.dao().upsertTransactions(listOf(tx("older", 400_00L)))
        db.dao().upsertAccounts(listOf(old.copy(reconciliationOffsetPaise = 400_00L, updatedAt = old.updatedAt + 9)))
        assertEquals("nothing moves when the phone's records stay", emptyList<Any>(), repo.balancesAfterRestore(opened.payload, false))
        for ((replace, use) in listOf(false to setOf("a"), true to emptySet(), false to emptySet<String>())) {
            val before = repo.accountBalances()
            val said = repo.balancesAfterRestore(opened.payload, replace, use).associate { it.first to it.third }
            backups.restore(opened, replace, use)
            val names = db.dao().getAccountsOnce().associate { it.id to it.name }
            assertEquals(said, repo.accountBalances().filter { before[it.key] != it.value }.mapKeys { names[it.key] })
            if (use.isNotEmpty()) assertEquals("the warning matters", 1, said.size)
            backups.undoRestore()
            assertEquals(before, repo.accountBalances())
        }
    }

    @Test
    fun `a partial backup never replaces everything`(): Unit = runBlocking {
        val entry = backups.create(password, BackupTarget.App, setOf(BackupGroup.CORE, BackupGroup.SALARY))
        val opened = backups.open(backups.read(entry.location), password)
        assertFalse(opened.canReplace)
        assertEquals("older versions must refuse it", 4, opened.payload.formatVersion)
        assertTrue(opened.payload.investments.isEmpty())
        val before = records()
        failure { backups.restore(opened, replace = true) }
        assertEquals(before, records())
        // Without documents all records are still there.
        assertTrue(backups.open(backups.read(backups.create(password, BackupTarget.App, all - BackupGroup.DOCUMENTS).location), password).canReplace)
    }

    @Test
    fun `wrong password and damaged files change nothing and are told apart`(): Unit = runBlocking {
        val entry = backups.create(password, BackupTarget.App, all)
        val bytes = backups.read(entry.location)
        val before = records()
        failure { backups.open(bytes, "not the password") }
        failure { backups.open(bytes.copyOf(bytes.size / 2), password) }
        failure { backups.open(bytes.copyOf().also { it[it.size - 40] = (it[it.size - 40] + 1).toByte() }, password) }
        failure { backups.open(ByteArray(0), password) }
        failure { backups.open("hello".toByteArray(), password) }
        assertTrue(failure { backups.verify(entry, "not the password") }.contains("password"))
        assertNull("a typo doesn't mark a good file as bad", prefs.backupConfig.first().history.single().problem)
        File(entry.location).appendText("x")
        assertTrue(failure { backups.verify(entry, password) }.contains("changed"))
        assertNotNull(prefs.backupConfig.first().history.single().problem)
        assertEquals(before, records())
    }

    @Test
    fun `older backups without the new fields still restore`(): Unit = runBlocking {
        val before = records()
        val old = repo.backupJson(repo.backupPayload()).replace(Regex(""","leftOut":\[],"attachments":\[],"settings":\{\}"""), "")
        assertFalse(old.contains("attachments"))
        val ofbak = OfbakArchiveManager.createArchive(old, password, payloadSchemaVersion = 3, iterations = 100_000)
        val legacy = com.example.core.security.BackupCryptoManager.encryptBackup(old, password)
        for (file in listOf(ofbak, legacy.toByteArray(), old.toByteArray())) {
            db.clearAllTables()
            backups.restore(backups.open(file, password), replace = true)
            assertEquals(before, records())
        }
    }

    @Test
    fun `a full disk, a withdrawn folder and a cancel leave no half backup`(): Unit = runBlocking {
        val full = LocalBackups(context, repo, prefs, ::flip, ::flip, freeBytes = { 10 })
        assertTrue(failure { full.create(password, BackupTarget.App, all) }.contains("free space"))
        val good = backups.open(repo.backupJson(repo.backupPayload()).toByteArray(), null)
        val before = records()
        assertTrue(failure { full.restore(good, true) }.contains("safety copy"))
        assertEquals(before, records())

        val uri = Uri.parse("content://docs/document/1")
        shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) { throw SecurityException("Permission Denial") }
        assertTrue(failure { backups.create(password, BackupTarget.Document(uri, "x.ofbak"), all) }.contains("withdrawn"))
        shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) { object : OutputStream() { override fun write(b: Int) = throw IOException("write failed: ENOSPC (No space left on device)") } }
        assertTrue(failure { backups.create(password, BackupTarget.Document(uri, "x.ofbak"), all) }.contains("full"))

        for (stage in listOf(BackupStage.ENCRYPTING, BackupStage.WRITING, BackupStage.VERIFYING)) {
            val e = runCatching { backups.create(password, BackupTarget.App, all) { if (it == stage) throw CancellationException("user") } }.exceptionOrNull()
            assertTrue(e is CancellationException)
        }
        assertEquals(emptyList<String>(), File(context.filesDir, "backups").list().orEmpty().toList())
        assertEquals(emptyList<BackupEntry>(), prefs.backupConfig.first().history)
    }

    @Test
    fun `automatic backups run when due, keep the newest five and never touch manual ones`(): Unit = runBlocking {
        assertNull("off by default", backups.runScheduled(password))
        prefs.updateBackupConfig { it.copy(everyDays = 7) }
        failure { backups.runScheduled(null) }
        assertNotNull(prefs.backupConfig.first().automaticProblem)
        val manual = backups.create(password, BackupTarget.App, all)
        assertNull("a fresh backup counts", backups.runScheduled(password))
        prefs.updateBackupConfig { c -> c.copy(history = (1..6).map { manual.copy(id = "$it", location = "/gone/$it", createdAtMillis = it.toLong(), automatic = true) } + manual.copy(createdAtMillis = 0)) }
        assertNotNull(backups.runScheduled(password))
        val after = prefs.backupConfig.first()
        assertNull(after.automaticProblem)
        assertEquals(5, after.history.count { it.automatic })
        assertTrue(after.history.any { it.id == manual.id } && File(manual.location).exists())
    }

    @Test
    fun `a large ledger with documents goes round`(): Unit = runBlocking {
        db.dao().upsertTransactions((1..20_000).map { tx("big$it", it.toLong()) })
        File(context.filesDir, "payslips_local/p.pdf").writeBytes(ByteArray(12_000_000) { it.toByte() })
        val before = records()
        val entry = backups.create(password, BackupTarget.App, all)
        db.clearAllTables()
        backups.restore(backups.open(backups.read(entry.location), password), replace = true)
        assertEquals(before, records())
    }
}
