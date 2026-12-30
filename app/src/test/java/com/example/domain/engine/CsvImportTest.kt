package com.example.domain.engine

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.util.DateUtils
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.ui.screens.data.readStatement
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CsvImportTest {
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository

    @Before
    fun setup(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        repo = FinanceRepository(db.dao(), UserPreferencesRepository(context), db)
        repo.ensureDefaultCategories()
    }

    @After
    fun tearDown() = db.close()

    private fun rows(csv: String, change: (CsvPlan) -> CsvPlan = { it }): List<ImportRow> = CsvStatementEngine.read(csv)!!.let { CsvStatementEngine.rows(it, change(CsvStatementEngine.guess(it))) }
    private fun day(iso: String, hour: Int = 0) = DateUtils.isoDayToMillis(iso)!! + hour * 3_600_000L
    private fun tx(id: String, iso: String, paise: Long, merchant: String, hour: Int = 14, type: String = "EXPENSE", account: String? = "a") =
        TransactionEntity(id = id, amountPaise = paise, type = type, timestampMillis = day(iso, hour), accountId = account, merchant = merchant)

    private val statement = """
        HDFC BANK Ltd.,,,,,
        Account No : 50100000004821,,,,,

        Date,Narration,Chq./Ref.No.,Value Dt,Withdrawal Amt.,Deposit Amt.,Closing Balance
        01/12/26,"UPI-SWIGGY LIMITED, BLR-swiggy@axis",0001,01/12/26,640.00,,10000.00
        05/12/26,NEFT CR-ACME SALARY DEC,0002,05/12/26,,"1,28,000.50",138000.50
        31/02/26,BAD DAY,0003,,10.00,,
        06/12/26,NO MONEY,0004,06/12/26,,,
        ,STATEMENT SUMMARY,,,,,
    """.trimIndent()

    @Test
    fun `a bank statement with lines above the table is read, and unreadable rows are listed`() {
        val file = CsvStatementEngine.read(statement)!!
        assertEquals("Narration", file.header[1])
        val r = rows(statement)
        assertEquals(5, r.size)
        assertEquals("2026-12-01", DateUtils.isoDay(r[0].timestampMillis))
        assertEquals(640_00L, r[0].paise); assertTrue(!r[0].moneyIn)
        assertEquals("UPI-SWIGGY LIMITED, BLR-swiggy@axis", r[0].merchant)
        assertEquals(1_28_000_50L, r[1].paise); assertTrue(r[1].moneyIn)
        assertTrue(r[2].error!!.contains("31/02/26"))
        assertEquals("No amount", r[3].error)
        assertEquals("No date", r[4].error)
        assertEquals(7, r[2].line)
    }

    @Test
    fun `signs, Dr and Cr, brackets, quotes and other separators`() {
        val semi = rows("Transaction Date;Details;Amount\n2026-12-01;Tea;-20\n2026-12-02;Gift;500")
        assertEquals(listOf(false, true), semi.map { it.moneyIn })
        val marked = rows("Date\tParticulars\tAmount (INR)\n01-Dec-2026\tA\t1,200.50 Dr\n02-Dec-2026\tB\t₹ 75 Cr\n03-Dec-2026\tC\t(30.00)")
        assertEquals(listOf(1_200_50L to false, 75_00L to true, 30_00L to false), marked.map { it.paise to it.moneyIn })
        val typed = rows("Date,Description,Amount,Dr/Cr\n01/12/2026,\"He said \"\"hi\"\"\",10,CR\n02/12/2026,B,20,DR")
        assertEquals("He said \"hi\"", typed[0].merchant)
        assertEquals(listOf(true, false), typed.map { it.moneyIn })
        val bare = CsvStatementEngine.read("Date,Description,Amount\n01/12/2026,A,10")!!
        assertTrue(CsvStatementEngine.directionUnknown(bare, CsvStatementEngine.guess(bare)))
        assertTrue(rows("Date,Description,Amount\n01/12/2026,A,10") { it.copy(plusIsIn = true) }.single().moneyIn)
        assertNotNull(rows("Date,Description,Debit,Credit\n01/12/2026,A,10,20").single().error)
    }

    @Test
    fun `day comes before month unless the file proves otherwise`() {
        assertEquals("2026-04-03", DateUtils.isoDay(rows("Date,Description,Debit\n03/04/2026,A,1").single().timestampMillis))
        assertEquals(listOf("2026-04-03", "2026-04-23"), rows("Date,Description,Debit\n04/03/2026,A,1\n04/23/2026,B,1").map { DateUtils.isoDay(it.timestampMillis) })
        assertEquals(day("2026-12-01", 9) + 30 * 60_000L, rows("Date,Description,Debit\n01/12/2026 09:30,A,1").single().timestampMillis)
    }

    @Test
    fun `a row with only a day finds the same payment at any time of that day, once`() {
        val existing = listOf(tx("sms", "2026-12-01", 640_00L, "Swiggy"), tx("tea1", "2026-12-02", 20_00L, "Tea"), tx("elsewhere", "2026-12-03", 99_00L, "Metro", account = "b"))
        val csv = "Date,Narration,Withdrawal\n01/12/2026,UPI-SWIGGY-1,640\n02/12/2026,UPI TEA STALL,20\n02/12/2026,UPI TEA STALL,20\n03/12/2026,METRO,99\n02/12/2026,UPI-SWIGGY-2,640\n04/12/2026,RENT,640"
        val r = CsvStatementEngine.markDuplicates(rows(csv), existing, accountId = "a")
        assertEquals("sms", r[0].duplicate?.existingId)
        assertEquals("two teas, one known", 1, listOf(r[1], r[2]).count { it.duplicate != null })
        assertNull("another account's payment", r[3].duplicate)
        assertNull("the entry already answers for the first row", r[4].duplicate)
        assertNull(r[5].duplicate)
        val late = CsvStatementEngine.markDuplicates(rows("Date,Narration,Withdrawal\n02/12/2026,UPI-SWIGGY-1,640"), existing, accountId = "a")
        assertEquals("posted a day later", "sms", late.single().duplicate?.existingId)
        val credit = CsvStatementEngine.markDuplicates(rows("Date,Narration,Deposit\n01/12/2026,SWIGGY REFUND,640"), existing, accountId = "a")
        assertNull("money in never repeats money out", credit.single().duplicate)
    }

    @Test
    fun `importing twice adds nothing, and undo leaves everything as it was`(): Unit = runBlocking {
        val typedAt = day("2026-12-03")
        db.dao().upsertAccounts(listOf(AccountEntity(id = "a", name = "HDFC", type = "SAVINGS", lastFourDigits = "4821", openingBalancePaise = 5_000_00L, createdAt = typedAt)))
        repo.saveTransaction(tx("mine", "2026-12-04", 50_00L, "Books"))
        val balance = repo.accountBalances().getValue("a")
        val fresh = repo.markCsvDuplicates(rows(statement), "a", null)
        assertEquals(2, repo.importCsvRows(fresh, "a", null, "csvtest"))
        val swiggyIsOlderSalaryIsNewer = balance + 1_28_000_50L
        assertEquals("an entry from before the known balance is already in it", swiggyIsOlderSalaryIsNewer, repo.accountBalances().getValue("a"))
        val again = repo.markCsvDuplicates(rows(statement), "a", null)
        assertTrue(again.filter { it.error == null }.all { it.duplicate != null })
        assertEquals(2, repo.undoCsvImport("csvtest"))
        assertEquals(balance, repo.accountBalances().getValue("a"))
        assertEquals(listOf("mine"), db.dao().getTransactionsOnce().map { it.id })
        assertTrue("undone rows can be imported again", repo.markCsvDuplicates(rows(statement), "a", null).none { it.duplicate != null })
    }

    @Test
    fun `card bill payments are transfers on both sides, utility bills are spending`(): Unit = runBlocking {
        db.dao().upsertAccounts(listOf(AccountEntity(id = "a", name = "HDFC", type = "SAVINGS")))
        db.dao().upsertCreditCards(listOf(CreditCardEntity(id = "c", bankName = "ICICI", nickname = "Card", lastFourDigits = "9999", creditLimitPaise = 1)))
        repo.importCsvRows(rows("Date,Narration,Debit,Credit\n01/12/2026,CRED CLUB PAYMENT,900,\n02/12/2026,BESCOM BILLDESK,300,"), "a", null, "csv1")
        repo.importCsvRows(rows("Date,Narration,Debit,Credit\n01/12/2026,PAYMENT RECEIVED THANK YOU,,900\n03/12/2026,AMAZON,250,\n04/12/2026,AMAZON REVERSAL,,250"), null, "c", "csv2")
        val types = db.dao().getTransactionsOnce().associate { it.merchant to it.type }
        assertEquals(mapOf("CRED CLUB PAYMENT" to "TRANSFER", "BESCOM BILLDESK" to "EXPENSE", "PAYMENT RECEIVED THANK YOU" to "TRANSFER", "AMAZON" to "EXPENSE", "AMAZON REVERSAL" to "REFUND"), types)
    }

    @Test
    fun `a bank message about an imported payment is not added again`(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        val today = DateUtils.isoDay(now)
        db.dao().upsertAccounts(listOf(AccountEntity(id = "a", name = "HDFC Bank", type = "SAVINGS", lastFourDigits = "4821")))
        repo.importCsvRows(rows("Date,Narration,Debit\n$today,UPI-0099-SWIGGY,321.45"), "a", null, "csv1")
        fun sms(digits: String) = SmsMessage("AD-HDFCBK", "Rs.321.45 debited from A/c XX$digits on today to VPA food@okaxis (UPI Ref 612345678901).", now)
        repo.syncFromSms(listOf(sms("4821")), now)
        assertEquals(1, db.dao().getTransactionsOnce().count { it.amountPaise == 321_45L })
        repo.syncFromSms(listOf(sms("7777")), now)
        assertEquals("an equal payment from another account is real", 2, db.dao().getTransactionsOnce().count { it.amountPaise == 321_45L })
    }

    @Test
    fun `own export comes back without transfers turning into spending`() {
        val out = CsvStatementEngine.exportTransactionsCsv(
            listOf(tx("1", "2026-12-01", 640_00L, "Swiggy, \"Blr\""), tx("2", "2026-12-02", 10_00L, "Pay", type = "INCOME"), tx("3", "2026-12-03", 5_00L, "Move", type = "TRANSFER")), emptyList(), emptyList()
        )
        val r = rows(out).reversed() // the export lists the newest first
        assertEquals("Swiggy, \"Blr\"", r[0].merchant)
        assertEquals(listOf(false, true), r.take(2).map { it.moneyIn })
        assertNotNull(r[2].error)
    }

    @Test
    fun `files that are not statements say what to do`() {
        fun why(b: ByteArray) = runCatching { readStatement(b) }.exceptionOrNull()!!.message!!
        assertTrue(why(byteArrayOf(0x50, 0x4B, 3, 4)).contains("Excel"))
        assertTrue(why("%PDF-1.7".toByteArray()).contains("PDF"))
        assertTrue(why(ByteArray(0)).contains("No rows"))
        assertEquals("Café", CsvStatementEngine.rows(readStatement("Date,Description,Debit\n01/12/2026,Caf\u00e9,1".toByteArray(Charsets.ISO_8859_1)), CsvPlan(mapOf(CsvField.DATE to 0, CsvField.DESCRIPTION to 1, CsvField.DEBIT to 2), "dd/MM/yyyy")).single().merchant)
        assertEquals(3, readStatement("01/12/2026,Tea,10\n02/12/2026,Bus,20\n03/12/2026,Book,30".toByteArray()).rows.size)
    }
}
