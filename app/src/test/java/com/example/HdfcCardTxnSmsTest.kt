package com.example

import com.example.data.local.entity.TransactionSource
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import com.example.domain.engine.TransactionParserEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// HDFC's newer multi-line card spend alert (fake card digits, merchant and refs).
class HdfcCardTxnSmsTest {
    private val body = "Txn Rs.656.00\nOn HDFC Bank Card 1234\nAt *9999@ptybl \nby UPI 512345678901\nOn 30-11\nNot You?\nCall 18002586161/SMS BLOCK CC 1234 to 7308080808"
    private val msg = SmsMessage("JM-HDFCBK-S", body, 1_796_000_000_000L)

    @Test
    fun isTreatedAsATransactionMessage() {
        val insights = SmsInsightEngine.analyze(listOf(msg))
        assertTrue("not a transaction message", insights.transactionMessages.any { it.body == body })
    }

    @Test
    fun parsesAmountAndCard() {
        val rec = TransactionParserEngine.buildDetectionRecord(
            TransactionSource.SMS_INBOX, "HDFC Bank", body, msg.timestampMillis, emptyList(), emptyList(), emptyList()
        )
        assertNotNull("no detection", rec)
        assertEquals(65_600L, rec!!.amountPaise)
        assertEquals("9999@ptybl", rec.merchant)
        assertTrue("confidence ${rec.confidencePercent}", rec.confidencePercent >= 70)
    }

    @Test
    fun keepsDigitLedUpiIdsAsMerchants() {
        val digitLed = SmsMessage(
            "AD-HDFCBK-S",
            "Txn Rs.414.78\nOn HDFC Bank Card 1234\nAt *2369@icic \nby UPI 575127173551\nOn 01-12\nNot You?",
            1_796_000_100_000L
        )
        val rec = TransactionParserEngine.buildDetectionRecord(
            TransactionSource.SMS_INBOX, "HDFC Bank", digitLed.body, digitLed.timestampMillis, emptyList(), emptyList(), emptyList()
        )
        assertEquals("2369@icic", rec!!.merchant)
    }
}
