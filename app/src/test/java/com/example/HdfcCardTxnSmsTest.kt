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

    @Test
    fun hdfcSharedCardsPreservePostStatementUnbilledAcrossLateEmailAndReminders() {
        fun ts(day: Int, month: Int, hour: Int = 12): Long = java.util.Calendar.getInstance().apply {
            clear()
            set(2026, month - 1, day, hour, 0, 0)
        }.timeInMillis

        val msgs = listOf(
            // Unbilled spends between Nov 20 cycle close (23:59) and Nov 22 email receipt
            SmsMessage(
                "JM-HDFCBK-S",
                "Txn Rs.10000.00\nOn HDFC Bank Card 2462\nAt *shop@okaxis \nby UPI 512345678902\nOn 21-11\nNot You?\nCall 18002586161/SMS BLOCK CC 2462 to 7308080808",
                ts(21, 11, 15)
            ),
            SmsMessage(
                "AD-HDFCBK-S",
                "Credit Card XX2462 Statement dated 20/11/2026. Total Amt Due Rs 15182.00; Min Amt Due Rs 760.00; Payable by 10/12/2026. (from e-mail statement)",
                ts(22, 11, 10)
            ),
            SmsMessage(
                "AD-HDFCBK-S",
                "Credit Card XX8510 Statement dated 20/11/2026. Total Amt Due Rs 595.00; Min Amt Due Rs 200.00; Payable by 10/12/2026. Credit limit set to Rs 48000.00. (from e-mail statement)",
                ts(22, 11, 10)
            ),
            SmsMessage(
                "JM-HDFCBK-S",
                "Thank you for using your HDFC Bank Credit Card ending 2462 for Rs. 13386.64 at AMAZON on 28-11-26. Avl Limit: Rs. 24613.36",
                ts(28, 11, 18)
            ),
            SmsMessage(
                "JM-HDFCBK-S",
                "Txn Rs.15406.50\nOn HDFC Bank Card 8510\nAt FLIPKART\nOn 30-11\nNot You?\nCall 18002586161/SMS BLOCK CC 8510 to 7308080808",
                ts(30, 11, 19)
            ),
            // Payment SMS received on 03 Dec with "UPI RuPay Credit Card" (>30 chars after "your")
            SmsMessage(
                "AD-HDFCBK-S",
                "Payment of Rs. 15,182.00 has been credited to your HDFC Bank UPI RuPay Credit Card XX2462 on 03-12-2026. YOUR AVAILABLE LIMIT IS RS. 9206.86",
                ts(3, 12, 14)
            ),
            SmsMessage(
                "AD-HDFCBK-S",
                "DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 595.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 8510 ON 03-12-2026.YOUR AVAILABLE LIMIT IS RS. 9206.86",
                ts(3, 12, 14)
            ),
            // Reminder 14 days after statement: must NOT wipe payment or unbilled spends!
            SmsMessage(
                "AD-HDFCBK-S",
                "Reminder: HDFC Credit Card XX2462 Total Amt Due Rs 15182.00; Payable by 10/12/2026",
                ts(4, 12, 9)
            ),
            // Amountless companion SMS: must NOT overwrite exact email statement!
            SmsMessage(
                "AD-HDFCBK-S",
                "Statement Generated: For HDFC Bank Credit Card XX2462",
                ts(5, 12, 9)
            )
        )

        val insights = SmsInsightEngine.analyze(msgs)
        val rupay = insights.cards.single { it.last4 == "2462" }
        val mb = insights.cards.single { it.last4 == "8510" }

        assertEquals(1_518_200L, rupay.statementTotalDuePaise)
        assertEquals(1_518_200L, rupay.paymentsSinceStatementPaise)
        assertEquals(2_338_664L, rupay.unbilledPaise)
        assertEquals(2_338_664L, rupay.outstandingPaise)

        assertEquals(59_500L, mb.statementTotalDuePaise)
        assertEquals(59_500L, mb.paymentsSinceStatementPaise)
        assertEquals(1_540_650L, mb.unbilledPaise)
        assertEquals(1_540_650L, mb.outstandingPaise)
    }
}
