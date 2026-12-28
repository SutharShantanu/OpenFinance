package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankFeeDetectorTest {

    @Test
    fun classifiesAllMajorBankAndCardChargesWithoutFalsePositives() {
        assertEquals(BankFeeType.ANNUAL_FEE, BankFeeDetector.classifyFee("Annual Membership Fee"))
        assertEquals(BankFeeType.LATE_FEE, BankFeeDetector.classifyFee("Late Payment Fee"))
        assertEquals(BankFeeType.OVERLIMIT, BankFeeDetector.classifyFee("Overlimit Charge"))
        assertEquals(BankFeeType.FOREX_MARKUP, BankFeeDetector.classifyFee("Forex Markup Fee"))
        assertEquals(BankFeeType.GST_ON_FEE, BankFeeDetector.classifyFee("IGST-CI@18%"))
        assertEquals(BankFeeType.INTEREST, BankFeeDetector.classifyFee("Interest Amount Amortization - <2/9>"))
        assertEquals(BankFeeType.SURCHARGE, BankFeeDetector.classifyFee("Fuel Surcharge"))
        assertEquals(BankFeeType.ACCOUNT_PENALTY, BankFeeDetector.classifyFee("SMS Alert Charge"))
        assertEquals(BankFeeType.ACCOUNT_PENALTY, BankFeeDetector.classifyFee("MAB Non-Maintenance Charge"))

        // Normal spends must NOT trigger false alerts
        assertNull(BankFeeDetector.classifyFee("Swiggy Food Delivery"))
        assertNull(BankFeeDetector.classifyFee("Amazon India"))
        assertNull(BankFeeDetector.classifyFee("Zomato Order"))
        assertNull(BankFeeDetector.classifyFee("Starbucks Coffee"))
        assertNull(BankFeeDetector.classifyFee("Cult Gym Membership Fee"))
        assertEquals(BankFeeType.ANNUAL_FEE, BankFeeDetector.classifyFee("MEMBERSHIP FEE"))
        val school = TransactionEntity(id = "s", amountPaise = 100L, type = TransactionType.EXPENSE.name, merchant = "City School Annual Fee", accountId = "a", status = TransactionStatus.CONFIRMED.name)
        assertTrue(BankFeeDetector.detectFees(listOf(school), emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun detectsGroupsFeesByCardAndMonthAndMapsBankBadgeStyles() {
        val dec12 = GregorianCalendar(2026, 11, 12).timeInMillis
        val dec15 = GregorianCalendar(2026, 11, 15).timeInMillis
        val card = CreditCardEntity(
            id = "c1",
            bankName = "SBI",
            nickname = "SBI Cashback",
            lastFourDigits = "1234",
            creditLimitPaise = 100_000_00L
        )
        val acct = AccountEntity(id = "a1", name = "HDFC Savings", institution = "HDFC Bank", lastFourDigits = "4821")
        val txs = listOf(
            TransactionEntity(
                id = "t1", amountPaise = 199_00L, type = TransactionType.EXPENSE.name,
                timestampMillis = dec12, creditCardId = "c1", merchant = "Annual Card Fee",
                status = TransactionStatus.CONFIRMED.name
            ),
            TransactionEntity(
                id = "t2", amountPaise = 35_82L, type = TransactionType.EXPENSE.name,
                timestampMillis = dec15, creditCardId = "c1", merchant = "IGST-CI@18%",
                status = TransactionStatus.CONFIRMED.name
            ),
            TransactionEntity(
                id = "t3", amountPaise = 500_00L, type = TransactionType.EXPENSE.name,
                timestampMillis = dec15, accountId = "a1", merchant = "Swiggy",
                status = TransactionStatus.CONFIRMED.name
            ),
            TransactionEntity(
                id = "t4", amountPaise = 29_50L, type = TransactionType.EXPENSE.name,
                timestampMillis = dec15, accountId = "a1", merchant = "SMS Charges",
                status = TransactionStatus.CONFIRMED.name
            )
        )

        val fees = BankFeeDetector.detectFees(txs, listOf(acct), listOf(card))
        assertEquals(3, fees.size)

        val groups = BankFeeDetector.groupBySourceAndMonth(fees)
        assertEquals(2, groups.size)
        val sbiGroup = groups.first { it.bankName == "SBI" }
        assertEquals(234_82L, sbiGroup.totalPaise)
        assertEquals(2, sbiGroup.fees.size)
        assertEquals("December", sbiGroup.monthName)
        assertEquals("SBI card ••1234", sbiGroup.accountLabel)

        val (sbiLabel, sbiColor) = BankFeeDetector.bankBadgeStyle("SBI Card")
        assertEquals("SBI", sbiLabel)
        assertEquals(0xFF1A73E8.toInt(), sbiColor)
        assertTrue(BankFeeDetector.bankBadgeStyle("HDFC Bank").first == "HDFC")
        assertTrue(BankFeeDetector.bankBadgeStyle("ICICI Bank").first == "ICICI")
    }
}
