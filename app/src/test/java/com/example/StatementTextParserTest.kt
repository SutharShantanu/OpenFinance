package com.example

import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import com.example.domain.engine.StatementTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementTextParserTest {

    // Synthetic statement text in the shape PDFBox extracts (labels and values on one line).
    private val text = """
        ICICI Bank Credit Card Statement
        Card Number 4315 XXXX XXXX 9999
        Statement Date November 9, 2026
        Payment Due Date November 27, 2026
        Total Amount due ₹17,162.22
        Minimum Amount due ₹860.00
    """.trimIndent()

    @Test
    fun parsesStatementAndFeedsCardModel() {
        val s = StatementTextParser.parse(text)
        assertNotNull(s)
        assertEquals("9999", s!!.last4)
        assertEquals(1_716_222L, s.totalDuePaise)
        assertEquals(86_000L, s.minDuePaise)
        assertEquals(Triple(27, 11, 2026), s.dueDate)
        assertEquals(Triple(9, 11, 2026), s.statementDate)

        val t0 = 1_794_000_000_000L
        val sms = StatementTextParser.toSms(s, "ICICI Bank <credit_cards@icicibank.com>", t0)!!
        val spend = SmsMessage("BP-ICICIT-S", "INR 500.00 spent using ICICI Bank Card XX9999 on 20-Nov-26 on SHOP. Avl Limit: INR 1,000.00.", t0 + 86_400_000L)
        val card = SmsInsightEngine.analyze(listOf(sms, spend)).cards.single { it.last4 == "9999" }
        assertEquals(1_716_222L, card.statementTotalDuePaise)
        assertEquals(1_716_222L + 50_000L, card.outstandingPaise)
    }

    @Test
    fun passwordCandidatesCoverCommonBankShapes() {
        val p = StatementTextParser.passwordCandidates("Asha Rao", "05031999", listOf("9999"))
        assertTrue("asha0503" in p)       // ICICI style
        assertTrue("ASHA0503" in p)       // HDFC style
        assertTrue("050319999999" in p)   // SBI Card style
        assertTrue("" in p)               // unprotected PDFs
        assertEquals("ASHA9999", StatementTextParser.resolveTemplate("{NAME4}{last4}", "Asha Rao", "05031999", "9999"))
        assertEquals("050319999999", StatementTextParser.resolveTemplate("{DDMMYYYY}{last4}", "Asha Rao", "05031999", "9999"))
        assertEquals("asha0503x", StatementTextParser.resolveTemplate("{name4}{DDMM}x", "Asha Rao", "05031999", ""))
    }

    @Test
    fun parsesAccountStatementClosingBalance() {
        val acct = """
            Account No : 50100000001111
            Statement From : 01/10/2026 To : 31/10/2026
            STATEMENT SUMMARY :-
            Opening Balance Dr Count Cr Count Debits Credits Closing Bal
            708.19 1 0 708.00 0.00 0.19
        """.trimIndent()
        val s = StatementTextParser.parseAccount(acct)!!
        assertEquals("1111", s.last4)
        assertEquals(19L, s.closingBalancePaise)
        assertEquals(Triple(31, 10, 2026), s.periodEnd)
        val sms = StatementTextParser.toSms(s, "HDFC Bank <emailstatements@hdfcbank.bank.in>")!!
        val acc = SmsInsightEngine.analyze(listOf(sms)).accounts.single()
        assertEquals("HDFC Bank", acc.bankName)
        assertEquals(19L, acc.balancePaise)
    }

    @Test
    fun readsTableLayouts() {
        // HDFC-style: total is the last label of its row and the last value of the next.
        val hdfc = """
            SAMPLE NAME Credit Card No. 400000XXXXXX1111
            Statement Date 20 Nov, 2026
            PREVIOUS STATEMENT DUES FINANCE CHARGES TOTAL AMOUNT DUE
            RECEIVED (Current Billing Cycle)
            C1,000.00 C900.00 + C400.00 + C0.00 = C500.00
            (Including Cash) MINIMUM DUE DUE DATE
            C200.00 10 Dec, 2026
            C48,000 C32,818 C0
        """.trimIndent()
        val h = StatementTextParser.parse(hdfc)!!
        assertEquals(50_000L, h.totalDuePaise)
        assertEquals(20_000L, h.minDuePaise)
        assertEquals(Triple(10, 12, 2026), h.dueDate)
        assertEquals(Triple(20, 11, 2026), h.statementDate)

        // SBI-style: masked card shows two digits; dates share a row with amounts.
        val sbi = """
            SAMPLE Credit Card Number
            XXXX XXXX XXXX XX54
            *Total Amount Due ( ` )
            1,234.00 incl. EMI
            **Minimum Amount Due ( ` )
            STMT No. : J000
            CKYC No. : 30000000000000 1,000.00
            Credit Limit ( ` ) (including cash) Cash Limit ( ` )(as part of credit limit) Statement Date
            78,000.00 7,020.00 23 Nov 2026
            Available Credit Limit ( ` ) Available Cash Limit ( ` ) Payment Due Date
            7,842.05 7,020.00 13 Dec 2026
        """.trimIndent()
        val b = StatementTextParser.parse(sbi)!!
        assertEquals("54", b.last4)
        assertEquals(123_400L, b.totalDuePaise)
        assertEquals(100_000L, b.minDuePaise)
        assertEquals(Triple(13, 12, 2026), b.dueDate)
        assertEquals(Triple(23, 11, 2026), b.statementDate)
        assertEquals(7_800_000L, b.creditLimitPaise)
        assertEquals(4_800_000L, h.creditLimitPaise)
    }

    /** Optional: STM_DIR=/path/to/extracted/texts prints what each real statement parses to (never committed). */
    @Test
    fun printsRealStatementsWhenDirProvided() {
        val dir = System.getenv("STM_DIR") ?: return
        java.io.File(dir).listFiles { f -> f.name.endsWith(".txt") }!!.sortedBy { it.name }.forEach { f ->
            val t = f.readText()
            println("${f.name.take(16)} CARD ${StatementTextParser.parse(t)} ACCT ${StatementTextParser.parseAccount(t)}")
        }
    }

    @Test
    fun merchantKeysAreStableAndSkipGenericBankLabels() {
        assertEquals("paans king dlf", com.example.data.repository.merchantKey("PAANS KING Dlf"))
        assertEquals(com.example.data.repository.merchantKey("Paans King DLF "), com.example.data.repository.merchantKey("PAANS  KING-Dlf"))
        assertEquals(null, com.example.data.repository.merchantKey("ICICI Bank"))
    }

    @Test
    fun parsesHdfcSixDigitBinAndDecimalLimits() {
        val hdfcRupay = """
            SAMPLE NAME
            HDFC Bank UPI RuPay Credit Card
            Card No : 6521 80XX XXXX 2462
            Statement Date 20 Nov, 2026
            Payment Due Date   Total Dues (Rs.)   Minimum Amount Due
            10 Dec, 2026       15,182.00          760.00
            C48,000.00 C9,206.86 C19,200.00
        """.trimIndent()
        val parsed = StatementTextParser.parse(hdfcRupay)
        assertNotNull(parsed)
        assertEquals("2462", parsed!!.last4)
        assertEquals(1_518_200L, parsed.totalDuePaise)
        assertEquals(76_000L, parsed.minDuePaise)
        assertEquals(4_800_000L, parsed.creditLimitPaise)
        assertEquals(Triple(20, 11, 2026), parsed.statementDate)
        assertEquals(Triple(10, 12, 2026), parsed.dueDate)
    }

    @Test
    fun parsesIciciGlyphEncodedSummaryAmountsAndFourLineLimitGap() {
        val iciciDec = """
            CREDIT CARD STATEMENT
            STATEMENT DATE
            December 21, 2026
            PAYMENT DUE DATE
            January 8, 2027
            Total Amount due Previous Balance Purchases / Charges Cash Advances Payments / Credits
            = + + -
            `YG,CZB.DA `XD,XCY.YY `YG,CZB.DA `G.GG `XD,XCY.YY
            Minimum Amount due CREDIT SUMMARY
            `F,YAG.GG Credit Limit (Including Available Credit (Including
            Credit Limit (Including cash) Available Credit (Including cash) Cash Limit Available Cash
            cash) cash)
            Interest will be charged if your
            total amount due is not paid
            `DG,GGG.GG `F,AZD.AX `D,GGG.GG `D,GGG.GG
            6528XXXXXXXX9013
            The standing instruction for auto debit is activated for total amount due in your account. Please maintain sufficient funds in your linked savings account XX3926.
        """.trimIndent()

        val parsed = StatementTextParser.parse(iciciDec)
        assertNotNull(parsed)
        assertEquals("9013", parsed!!.last4)
        assertEquals(2_063_574L, parsed.totalDuePaise)
        assertEquals(924_000L, parsed.minDuePaise)
        assertEquals(7_000_000L, parsed.creditLimitPaise)
        assertEquals(Triple(21, 12, 2026), parsed.statementDate)
        assertEquals(Triple(8, 1, 2027), parsed.dueDate)
    }

    @Test
    fun detectsCreditCardStatementToPreventAccountFallback() {
        assertTrue(
            StatementTextParser.isCreditCardStatement(
                from = "ICICI Bank <credit_cards@icici.bank.in>",
                subject = "Statement for period",
                text = "linked savings account XX3926"
            )
        )
        assertTrue(
            StatementTextParser.isCreditCardStatement(
                from = "statements@example.bank.in",
                subject = "ICICI Bank Credit Card Statement for the period November 22 2026",
                text = "some text"
            )
        )
        assertTrue(
            StatementTextParser.isCreditCardStatement(
                from = "alerts@example.bank.in",
                subject = "Monthly e-statement",
                text = "CREDIT CARD STATEMENT\nCard XX9013"
            )
        )
        org.junit.Assert.assertFalse(
            StatementTextParser.isCreditCardStatement(
                from = "estatements@icici.bank.in",
                subject = "Savings Account Statement for November 2026",
                text = "Account No : 000000003926\nClosing Balance 416.50"
            )
        )
    }

    @Test
    fun amountAfterContinuesPastMatchingHeaderWithoutNearbyAmount() {
        val textWithEarlyNotice = """
            Note: Total Amount Due must be paid before expiry.
            Line 2
            Line 3
            Line 4
            Line 5
            Line 6
            Line 7
            Card Number 6528XXXXXXXX9013
            Total Amount due
            ₹20,635.74
        """.trimIndent()
        val parsed = StatementTextParser.parse(textWithEarlyNotice)
        assertNotNull(parsed)
        assertEquals(2_063_574L, parsed!!.totalDuePaise)
    }

    @Test
    fun readsACreditLimitBesideItsLabel() {
        val text = """
            Credit Card Statement
            Card number XXXX-XXXX-XXXX-0042
            Payment due date 15 December 2026
            Credit limit INR 150,000.00
            Previous balance 8,450.00
            Total amount due 12,375.50
            Minimum amount due 1,000.00
        """.trimIndent()
        val st = StatementTextParser.parse(text)!!
        assertEquals(150_000_00L, st.creditLimitPaise)
        assertEquals(12_375_50L, st.totalDuePaise)
        // A row of labels keeps taking the first value of the row below.
        val table = text.replace("Credit limit INR 150,000.00", "Credit Limit Available Credit Limit\n90,000.00 40,000.00")
        assertEquals(90_000_00L, StatementTextParser.parse(table)!!.creditLimitPaise)
    }
}
