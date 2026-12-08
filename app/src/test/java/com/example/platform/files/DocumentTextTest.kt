package com.example.platform.files

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DocumentTextTest {

    @Test
    fun enforcesLimitOnStreamWithoutSizeMetadata() {
        val atLimit = ByteArray(DocumentText.MAX_BYTES)
        assertArrayEquals(atLimit, DocumentText.readLimited(atLimit.inputStream()))
        assertThrows(IllegalArgumentException::class.java) {
            DocumentText.readLimited((atLimit + 0.toByte()).inputStream())
        }
    }

    @Test
    fun rejectBinaryNonPdfBytes() {
        assertEquals("hello,world", DocumentText.decodePlainTextBytes("hello,world".toByteArray(), "notes.csv"))
        assertThrows(IllegalArgumentException::class.java) {
            DocumentText.decodePlainTextBytes(byteArrayOf(0x41, 0x00, 0x42), "photo.png")
        }
    }

    @Test
    fun pdfExtractionCapsPagesCharsAndSupportsPasswords() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
        val multiPageBytes = ByteArrayOutputStream().also { out ->
            PDDocument().use { doc ->
                for (i in 1..55) {
                    val page = PDPage()
                    doc.addPage(page)
                    PDPageContentStream(doc, page).use { cs ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 12f)
                        cs.newLineAtOffset(50f, 700f)
                        cs.showText("PAGE_MARKER_$i")
                        cs.endText()
                    }
                }
                doc.save(out)
            }
        }.toByteArray()

        val extracted = DocumentText.extractPdfText(multiPageBytes)!!
        assertTrue(extracted.contains("PAGE_MARKER_50"))
        assertFalse(extracted.contains("PAGE_MARKER_51"))
        assertTrue(extracted.length <= DocumentText.MAX_CHARS)

        val lockedBytes = ByteArrayOutputStream().also { out ->
            PDDocument().use { doc ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText("SECRET_STATEMENT")
                    cs.endText()
                }
                doc.protect(StandardProtectionPolicy("owner", "pass123", AccessPermission()))
                doc.save(out)
            }
        }.toByteArray()

        assertNull(DocumentText.extractPdfText(lockedBytes))
        assertTrue(DocumentText.extractPdfText(lockedBytes, passwords = listOf("pass123"))!!.contains("SECRET_STATEMENT"))
    }
}
