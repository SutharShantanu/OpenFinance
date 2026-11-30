package com.example

import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsInsightEngineTest {

    private var t = 1_760_000_000_000L
    private fun sms(sender: String, body: String) = SmsMessage(sender, body, t).also { t += 3_600_000L }

    private val inbox = listOf(
        sms("JD-SBICRD-S", "Rs.35,327.66 spent on your SBI Credit Card ending 1554 at SAMPLEMERCHANT on 04/11/26. Trxn. not done by you? Report at https://sbicard.com/Dispute"),
        sms("JM-SBICRD-S", "Dear Cardholder, your request for Flexipay EMI booking on your SBI Credit Card XX1554 (SR. No. 1000000000001) has been processed successfully. Details below: Amount: Rs. 35327 Tenure: 9 months EMI: Rs. 4263.8 TnC: https://sbicard.com/flexipaytnc"),
        sms("AD-MYSBIC-S", "E-statement of SBI Credit Card ending XX54 dated 23/11/2026 has been mailed. If not received, SMS ENRS to 5676791. Total Amt Due Rs 16587; Min Amt Due Rs 16586; Payable by 13/12/2026. Click https://sbicard.com/quickpaynet to pay your bill"),
        sms("JM-ICICIT-S", "ICICI Bank Credit Card XX9999 Statement is sent to u***@example.com. Total of Rs 42,406.32 or minimum of Rs 9,210.00 is due by 09-OCT-26."),
        sms("BP-ICICIT-S", "Payment of Rs 20,685.33 has been received on your ICICI Bank Credit Card XX9999 through Bharat Bill Payment System on 04-NOV-26."),
        sms("BP-ICICIT-S", "INR 994.59 spent using ICICI Bank Card XX9999 on 11-Nov-26 on MAKEMYTRIP INDI. Avl Limit: INR 7,568.99. If not you, call 1800 2662/SMS BLOCK 9999 to 9215676766."),
        sms("AD-HDFCBK-S", "DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 28000.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 1111 ON 11-11-2026.YOUR AVAILABLE LIMIT IS RS. 34423.93"),
        sms("JX-HDFCBK-S", "Txn Rs.1241.00 On HDFC Bank Card 1111 At *cepr@cas  by UPI 100000000004 On 23-11 Not You? Call 18002586161/SMS BLOCK CC 1111 to 7308080808"),
        sms("AX-HDFCBN-P", "Convert Rs.20690 spent on your HDFC Bank Credit Card ending xx1111 to SmartEMI"),
        sms("BP-ICICIT-S", "ICICI Bank Account XX321 credited:Rs. 14,937.00 on 24-Nov-26. Info INF*INFT*000000000001*000001. Available Balance is Rs. 15,076.60."),
        sms("AX-ICICIO-S", "Dear Customer, we have credited your account XXXXXXXX4321 with Rs 14937 through payment reference number 1000000001 - ICICI Bank."),
        sms("AX-ICICIT-S", "ICICI Bank Acct XX321 debited for Rs 2000.00 on 26-Nov-26; ASHA RAO credited. UPI:100000000001. Call 18002662 for dispute."),
        sms("JX-ATMSBI-S", "Dear SBI Customer, Rs.2000 withdrawn at ICI ATM 00000ATM from A/cX5678 on 02Oct26 Transaction Number 100000000002. Available Balance Rs.1025.06."),
        sms("JD-CBSSBI-S", "Your A/C XXXXX925678 has credit for UPI/REVERSAL/100000000003/2010 of Rs 1.00 on 22/10/26. Avl Bal Rs 130.06.-SBI"),
        sms("TX-CREDIN-S", "CRED cash: EMI reminder  EMI of INR 1,874 towards your CRED cash EMI is due tomorrow. Delayed payment will result in late fees."),
        sms("JX-PRPELL-S", "Your payment of Loan EMI Rs.7500 has been received, the same has been updated on Propelld(BBTPRL) dashboard."),
        sms("AD-ICICIT-S", "Your account is not debited with Rs 2500.00 towards CRED WALLET for MerchantMandate due to cbs rejection 0116"),
        sms("AD-HDFCBK-S", "Your OTP for txn of Rs 500 is 123456. Do not share.")
    )

    @Test
    fun detectsAccountsCardsBillsAndEmis() {
        val r = SmsInsightEngine.analyze(inbox)

        val icici = r.accounts.single { it.bankName == "ICICI Bank" }
        assertEquals("4321", icici.digits)
        assertEquals(1_507_660L, icici.balancePaise)
        val sbi = r.accounts.single { it.bankName == "State Bank of India" }
        assertEquals("5678", sbi.digits)
        assertEquals(13_006L, sbi.balancePaise)

        val sbiCard = r.cards.single { it.bankName == "SBI Card" }
        assertEquals("1554", sbiCard.last4)
        assertEquals(1_658_700L, sbiCard.statementTotalDuePaise)
        assertEquals(1_658_600L, sbiCard.statementMinDuePaise)
        assertNotNull(sbiCard.dueDateMillis)

        val iciciCard = r.cards.single { it.last4 == "9999" }
        assertEquals(4_240_632L, iciciCard.statementTotalDuePaise)
        assertEquals(2_068_533L, iciciCard.paymentsSinceStatementPaise)
        assertEquals(756_899L, iciciCard.availableLimitPaise)
        assertEquals(4_240_632L - 2_068_533L + 99_459L, iciciCard.outstandingPaise)
        assertTrue(iciciCard.hasStatement)

        val hdfc = r.cards.single { it.last4 == "1111" }
        assertEquals(3_442_393L, hdfc.availableLimitPaise)
        assertEquals(124_100L, hdfc.outstandingPaise) // no statement: running balance after the payment

        assertEquals(3, r.emis.size)
        val flexi = r.emis.single { it.tenureMonths == 9 }
        assertEquals(426_380L, flexi.emiPaise)
        assertEquals(3_532_700L, flexi.principalPaise)
        assertTrue(r.emis.any { it.lender == "CRED cash" && it.emiPaise == 187_400L })
        assertTrue(r.emis.any { it.lender == "Propelld" && it.emiPaise == 750_000L })
    }

    @Test
    fun onlyRealMoneyMovementsBecomeTransactions() {
        val bodies = SmsInsightEngine.analyze(inbox).transactionMessages.map { it.body }
        assertTrue(bodies.any { it.startsWith("Txn Rs.1241.00") })
        assertTrue(bodies.any { it.contains("ASHA RAO") })
        assertFalse(bodies.any { it.contains("Statement") || it.contains("OTP") || it.contains("not debited") })
        assertFalse(bodies.any { it.contains("PAYMENT OF Rs. 28000") || it.contains("Flexipay") || it.contains("SmartEMI") })
    }

    /** Optional: run against a local inbox dump with SMS_DUMP=/path/to/sms.json (never committed). */
    @Test
    fun printsRealInboxSummaryWhenDumpProvided() {
        val path = System.getenv("SMS_DUMP") ?: return
        val msgs = (Json.parseToJsonElement(File(path).readText()) as JsonArray).map {
            val o = it as JsonObject
            SmsMessage(
                (o["a"] as JsonPrimitive).content,
                (o["b"] as JsonPrimitive).content,
                (o["d"] as JsonPrimitive).content.toLong()
            )
        }
        val r = SmsInsightEngine.analyze(msgs)
        r.accounts.forEach { println("ACCOUNT $it") }
        r.cards.forEach { println("CARD $it outstanding=${it.outstandingPaise}") }
        r.emis.forEach { println("EMI $it") }
        println("TX ${r.transactionMessages.size}")
    }

    @Test
    fun parsesBridgedBalancePhrasingsAndPreservesUnbilledOnReminder() {
        val base = 1_795_000_000_000L
        val msgs = listOf(
            SmsMessage("AD-HDFCBK-S", "Update: Available Balance in HDFC Bank A/c XX1111 as on 27-Nov-26 is INR 12,345.50", base),
            SmsMessage("AD-SBIINB-S", "Dear Customer, A/c XXXXX5678 Updated Bal is 26-11-26 Rs 8,900.00", base + 1_000L),
            SmsMessage("AD-SBIINB-S", "Alert for A/c XX5678 Current Bal is 27-11-2026", base + 2_000L),
            SmsMessage("AD-HDFCBK-S", "HDFC Credit Card XX2468 Total Amt Due Rs 12,500.00; Payable by 10/12/2026", base),
            SmsMessage("JX-HDFCBK-S", "Txn Rs.1800.00 On HDFC Bank Card 2468 At SWIGGY on 22-11-26", base + 2L * 24 * 3_600_000L),
            SmsMessage("AD-HDFCBK-S", "Reminder: HDFC Credit Card XX2468 Total Amt Due Rs 12,500.00; Payable by 10/12/2026", base + 4L * 24 * 3_600_000L)
        )
        val res = SmsInsightEngine.analyze(msgs)
        assertEquals(1_234_550L, res.accounts.single { it.digits == "1111" }.balancePaise)
        assertEquals(890_000L, res.accounts.single { it.digits == "5678" }.balancePaise)
        val hdfcCard = res.cards.single { it.last4 == "2468" }
        assertEquals(1_250_000L + 180_000L, hdfcCard.outstandingPaise)
        assertEquals(180_000L, hdfcCard.unbilledPaise)
    }
}
