package com.example.platform.files

import android.net.Uri
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.EncryptedReceiptMeta
import com.example.core.security.ReceiptCryptoManager
import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.ReportEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.util.Calendar
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class P1ReportsAndReceiptsTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun monthlyAndAnnualPdfReportsAndYearInReviewGenerateValidPdf() {
        val ctx = context()
        val cal = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 12, 10, 0, 0) }
        val novMillis = cal.timeInMillis
        val febMillis = Calendar.getInstance().apply { set(2026, Calendar.FEBRUARY, 5, 10, 0, 0) }.timeInMillis

        val acc = AccountEntity(id = "a1", name = "HDFC", openingBalancePaise = 100_000_00L)
        val catFood = CategoryEntity(id = "cat_food", name = "Dining")
        val catGroceries = CategoryEntity(id = "cat_groc", name = "Groceries")
        val txs = listOf(
            TransactionEntity(id = "t1", amountPaise = 80_000_00L, type = TransactionType.INCOME.name, timestampMillis = novMillis, accountId = "a1", merchant = "Employer"),
            TransactionEntity(id = "t2", amountPaise = 2_000_00L, type = TransactionType.EXPENSE.name, timestampMillis = novMillis, accountId = "a1", categoryId = "cat_food", merchant = "Swiggy"),
            TransactionEntity(id = "t3", amountPaise = 1_500_00L, type = TransactionType.EXPENSE.name, timestampMillis = febMillis, accountId = "a1", categoryId = "cat_groc", merchant = "BigBasket")
        )
        val splits = listOf(
            TransactionSplitEntity(transactionId = "t2", categoryId = "cat_food", amountPaise = 1_200_00L),
            TransactionSplitEntity(transactionId = "t2", categoryId = "cat_groc", amountPaise = 800_00L)
        )
        val inv = InvestmentEntity(id = "i1", kind = InvestmentKind.FD.name, name = "SBI FD", principalPaise = 50_000_00L, currentValuePaise = 50_000_00L, interestRateBps = 700, startMillis = febMillis)
        val goal = SavingsGoalEntity(id = "g1", name = "Laptop", targetAmountPaise = 100_000_00L, savedAmountPaise = 100_000_00L, deadlineMillis = novMillis, isCompleted = true, completedAtMillis = novMillis)

        val monthly = ReportEngine.buildMonthlyReport(
            monthKey = "2026-11",
            accounts = listOf(acc),
            cards = emptyList(),
            loans = emptyList(),
            transactions = txs,
            categories = listOf(catFood, catGroceries),
            splits = splits,
            investments = listOf(inv),
            personDebts = emptyList()
        )
        assertEquals(80_000_00L, monthly.cashFlow.incomePaise)
        assertEquals(2_000_00L, monthly.cashFlow.expensePaise)

        val monthlyBytes = PdfReportGenerator.generateMonthlyPdfBytes(ctx, monthly)
        assertTrue(String(monthlyBytes, 0, 5) == "%PDF-")
        val monthlyText = PDDocument.load(monthlyBytes).use { PDFTextStripper().getText(it) }
        assertTrue(monthlyText.contains("OPENFINANCE MONTHLY STATEMENT"))
        assertTrue(monthlyText.contains("Swiggy"))

        val yearly = ReportEngine.buildYearInReview(
            year = 2026,
            accounts = listOf(acc),
            cards = emptyList(),
            loans = emptyList(),
            transactions = txs,
            categories = listOf(catFood, catGroceries),
            splits = splits,
            goals = listOf(goal),
            investments = listOf(inv),
            personDebts = emptyList()
        )
        assertEquals(80_000_00L, yearly.totalIncomePaise)
        assertEquals(3_500_00L, yearly.totalExpensePaise)
        assertEquals(1, yearly.goalsCompletedCount)
        assertEquals("Nov 2026", yearly.highestSpendMonthLabel)

        val annualBytes = PdfReportGenerator.generateAnnualPdfBytes(ctx, yearly)
        assertTrue(String(annualBytes, 0, 5) == "%PDF-")
        val annualText = PDDocument.load(annualBytes).use { PDFTextStripper().getText(it) }
        assertTrue(annualText.contains("OPENFINANCE ANNUAL REPORT - 2026"))
    }

    @Test
    fun receiptEnvelopeRoundTripsMetadataAndPayload() {
        val meta = EncryptedReceiptMeta(displayName = "laptop_invoice.pdf", mimeType = "application/pdf")
        val raw = "%PDF-1.4\n%fake-receipt-bytes".toByteArray()
        val packet = ReceiptCryptoManager.packEnvelope(meta, raw)
        val unpacked = ReceiptCryptoManager.unpackEnvelope(packet)
        assertNotNull(unpacked)
        assertEquals("laptop_invoice.pdf", unpacked!!.first.displayName)
        assertEquals("application/pdf", unpacked.first.mimeType)
        assertArrayEquals(raw, unpacked.second)
    }

    @Test
    fun deleteEncryptedReceiptRemovesPdfAndPngPreviewsAndClearCachePurgesAll() {
        val ctx = context()
        ReceiptCryptoManager.clearPreviewCache(ctx)
        val key = SecretKeySpec(ByteArray(32) { (it + 7).toByte() }, "AES")
        val rng = SecureRandom()
        fun encrypt(bytes: ByteArray): ByteArray {
            val iv = ByteArray(12).also(rng::nextBytes)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            }
            return iv + c.doFinal(bytes)
        }
        fun decrypt(combined: ByteArray): ByteArray? = runCatching {
            val iv = combined.copyOfRange(0, 12)
            val body = combined.copyOfRange(12, combined.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            }
            c.doFinal(body)
        }.getOrNull()

        val pdfSrc = File(ctx.cacheDir, "sample_invoice.pdf").apply { writeBytes("%PDF-1.4\nhello".toByteArray()) }
        val pngSrc = File(ctx.cacheDir, "sample_shot.png").apply { writeBytes("PNGDATA".toByteArray()) }
        try {
            val pdfUri = ReceiptCryptoManager.importFromUri(ctx, Uri.fromFile(pdfSrc), ::encrypt)
            val pngUri = ReceiptCryptoManager.importFromUri(ctx, Uri.fromFile(pngSrc), ::encrypt)

            val pdfPreview = ReceiptCryptoManager.loadDecryptedPreview(ctx, pdfUri, ::decrypt)
            val pngPreview = ReceiptCryptoManager.loadDecryptedPreview(ctx, pngUri, ::decrypt)
            assertNotNull(pdfPreview)
            assertNotNull(pngPreview)
            assertTrue(pdfPreview!!.previewFile.name.endsWith(".pdf"))
            assertTrue(pngPreview!!.previewFile.name.endsWith(".png"))
            assertTrue(pdfPreview.previewFile.exists())
            assertTrue(pngPreview.previewFile.exists())

            ReceiptCryptoManager.deleteEncryptedReceipt(ctx, pdfUri)
            assertFalse(pdfPreview.previewFile.exists())
            assertTrue(pngPreview.previewFile.exists())

            ReceiptCryptoManager.clearPreviewCache(ctx)
            assertFalse(pngPreview.previewFile.exists())
            assertTrue(ReceiptCryptoManager.previewDir(ctx).listFiles().orEmpty().isEmpty())
            ReceiptCryptoManager.deleteEncryptedReceipt(ctx, pngUri)
        } finally {
            pdfSrc.delete()
            pngSrc.delete()
            ReceiptCryptoManager.clearPreviewCache(ctx)
        }
    }
}
