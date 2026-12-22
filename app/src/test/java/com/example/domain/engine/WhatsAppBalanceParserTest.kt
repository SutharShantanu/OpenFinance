package com.example.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppBalanceParserTest {

    @Test
    fun parsesHdfcBalanceReply() {
        val parsed = WhatsAppBalanceParser.parse(
            title = "HDFC Bank",
            messageText = "Your A/c XX1423 balance is INR 50,000.00 as on 22-Dec-26"
        )
        assertEquals("HDFC Bank", parsed?.bankName)
        assertEquals("1423", parsed?.accountDigits)
        assertEquals(5_000_000L, parsed?.balancePaise)
    }

    @Test
    fun parsesAccountEndingPhrasingAndOfficialSuffix() {
        val parsed = WhatsAppBalanceParser.parse(
            title = "ICICI Bank Official",
            messageText = "Available Balance in your ICICI Bank account ending 4321 is Rs. 20,000.50 as of 22-Dec-26."
        )
        assertEquals("ICICI Bank", parsed?.bankName)
        assertEquals("4321", parsed?.accountDigits)
        assertEquals(2_000_050L, parsed?.balancePaise)

        val sbi = WhatsAppBalanceParser.parse(
            title = "State Bank of India",
            messageText = "Dear Customer, Available Balance in A/c XXXXX5678 is Rs 8,900.00"
        )
        assertEquals("State Bank of India", sbi?.bankName)
        assertEquals("5678", sbi?.accountDigits)
        assertEquals(890_000L, sbi?.balancePaise)

        val plain = WhatsAppBalanceParser.parse(
            title = "SBI",
            messageText = "Your account ending 9876 balance is ₹15,000"
        )
        assertEquals("State Bank of India", plain?.bankName)
        assertEquals("9876", plain?.accountDigits)
        assertEquals(1_500_000L, plain?.balancePaise)

        val colon = WhatsAppBalanceParser.parse(
            title = "HDFC Bank",
            messageText = "A/c XX1423 Balance: INR 50,000.00"
        )
        assertEquals("1423", colon?.accountDigits)
        assertEquals(5_000_000L, colon?.balancePaise)

        val short = WhatsAppBalanceParser.parse(
            title = "ICICI Bank",
            messageText = "Acct XX4321 Bal: Rs 20,000.50"
        )
        assertEquals("4321", short?.accountDigits)
        assertEquals(2_000_050L, short?.balancePaise)
    }

    @Test
    fun rejectsTransactionAlertsEvenWhenBalanceIsMentioned() {
        assertNull(
            WhatsAppBalanceParser.parse(
                "HDFC Bank",
                "Rs.1,250.00 debited from A/c **1234 on 01-12-26 at Swiggy. Avl Bal Rs.45,000.00"
            )
        )
        assertNull(
            WhatsAppBalanceParser.parse(
                "State Bank of India",
                "Dear SBI Customer, Rs.2000 withdrawn at ATM from A/cX5678. Available Balance Rs.1025.06."
            )
        )
        assertNull(
            WhatsAppBalanceParser.parse(
                "ICICI Bank",
                "ICICI Bank Acct XX4321 credited for Rs 500.00. Available Balance is Rs 20,000.00"
            )
        )
    }

    @Test
    fun rejectsNonBankTitlesAndNonDepositProducts() {
        assertNull(
            WhatsAppBalanceParser.parse(
                "Mom",
                "Your A/c XX1423 balance is INR 50,000.00"
            )
        )
        assertNull(
            WhatsAppBalanceParser.parse(
                "HDFC Bank",
                "HDFC Credit Card XX2468 Total Amt Due Rs 12,500.00 Available Balance is INR 1,000"
            )
        )
        assertNull(
            WhatsAppBalanceParser.parse(
                "HDFC Bank",
                "Your loan outstanding balance is INR 50,000.00"
            )
        )
        assertNull(
            WhatsAppBalanceParser.parse(
                "HDFC Bank",
                "Your OTP is 123456. Available Balance is INR 50,000.00"
            )
        )
    }

    @Test
    fun matchesBankAliasesButNotDifferentBanks() {
        assertTrue(WhatsAppBalanceParser.bankNamesMatch("SBI", "State Bank of India"))
        assertTrue(WhatsAppBalanceParser.bankNamesMatch("HDFC Bank", "HDFC Bank Ltd"))
        assertFalse(WhatsAppBalanceParser.bankNamesMatch("HDFC Bank", "ICICI Bank"))
    }
}
