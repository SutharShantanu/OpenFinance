package com.example.platform.email

import android.app.Application
import com.example.domain.engine.ParsedStatement
import com.example.domain.engine.StatementTextParser
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class GmailStatementsCardTest {

    @Test
    fun parseCachedCardStatementRoundTripsStatementTextParserToSms() {
        val parsed = ParsedStatement(
            last4 = "2462",
            totalDuePaise = 3_023_224L,
            minDuePaise = 150_000L,
            dueDate = Triple(9, 1, 2027),
            statementDate = Triple(21, 12, 2026),
            creditLimitPaise = 4_800_000L
        )
        val sms = StatementTextParser.toSms(parsed, "alerts@hdfcbank.net", 1_797_800_000_000L)
        assertNotNull(sms)
        val cached = GmailStatements.parseCachedCardStatement("msg-1", sms!!)
        assertNotNull(cached)
        cached!!
        assertEquals("2462", cached.last4)
        assertEquals(3_023_224L, cached.totalDuePaise)
        assertEquals(150_000L, cached.minDuePaise)
        assertEquals(4_800_000L, cached.creditLimitPaise)

        val stmtCal = Calendar.getInstance().apply { timeInMillis = cached.statementDateMillis }
        assertEquals(21, stmtCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, stmtCal.get(Calendar.MONTH) + 1)
        assertEquals(2026, stmtCal.get(Calendar.YEAR))

        val dueCal = Calendar.getInstance().apply { timeInMillis = cached.dueDateMillis!! }
        assertEquals(9, dueCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(1, dueCal.get(Calendar.MONTH) + 1)
        assertEquals(2027, dueCal.get(Calendar.YEAR))
    }

    @Test
    fun parseCachedCardStatementIgnoresNonCardMessages() {
        val sms = com.example.domain.engine.SmsMessage(
            sender = "AD-HDFCBK-S",
            body = "A/c XX1423 Balance as of 21/12/2026 Rs 50000.00 (from e-mail statement)",
            timestampMillis = 1_797_800_000_000L
        )
        assertNull(GmailStatements.parseCachedCardStatement("msg-acct", sms))
    }
}
