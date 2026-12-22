package com.example.platform.files

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class EpfoPassbookParserTest {

    @Test
    fun parsesSyntheticEpfoPassbookWithWithdrawalsAndWageJump() {
        val sampleText = """
            EMPLOYEES' PROVIDENT FUND ORGANISATION
            Establishment ID/Name DLCPM0000001000 / EXAMPLE TECH PRIVATE LIMITED
            Member ID/Name DLCPM00000010000000001 / SAMPLE USER
            Date of Birth 01-01-1998
            UAN 100000000001
            EPF Passbook [ Financial Year - 2026-2027 ]
            OB Int. Updated upto 31/03/2026 5,000 10,000 8,000
            Apr-2026 02-04-2026 CR Cont. for the Due-Month
            202604 15,000 15,000 1,800 550 1,250
            Oct-2026 10-10-2026 CR Cont. for the Due-Month
            202610 20,000 20,000 2,400 733 1,667
            Nov-2026 05-11-2026 DR CLAIM AGAINST - PARA 46(2)
            (a) 0 0 6,000 4,000 0
            Dec-2026 08-12-2026 CR Cont. for the Due-Month
            202612 25,000 25,000 3,000 917 2,083
            Total Contributions for the year [ 2026 ] 7,200 2,200 5,000
            Total Withdrawals for the year [ 2026 ] 6,000 4,000 0
            Closing Balance as on 31/03/2027 6,200 8,200 13,000
        """.trimIndent()

        val parsed = EpfoPassbookParser.parse(sampleText)
        assertNotNull(parsed)
        parsed!!
        assertEquals("EXAMPLE TECH PRIVATE LIMITED", parsed.employerName)
        assertEquals("2026-2027", parsed.financialYear)
        assertEquals(6_200_00L, parsed.employeeBalancePaise)
        assertEquals(8_200_00L, parsed.employerBalancePaise)
        assertEquals(13_000_00L, parsed.pensionBalancePaise)
        assertEquals(14_400_00L, parsed.epfCorpusPaise)
        assertEquals(27_400_00L, parsed.totalWithPensionPaise)
        assertEquals(10_000_00L, parsed.totalWithdrawalsPaise)
        assertEquals(4, parsed.entries.size)
        assertEquals(3, parsed.contributions.size)
        assertEquals(1, parsed.entries.count { it.isWithdrawal })
        assertEquals(25_000_00L, parsed.latestEpfWagePaise)
        assertEquals(15_000_00L, parsed.earliestEpfWagePaise)
        assertEquals(3_000_00L, parsed.latestMonthlyEmployeePaise)
        assertEquals(917_00L, parsed.latestMonthlyEmployerPaise)
        assertEquals(2_083_00L, parsed.latestMonthlyPensionPaise)

        // Ensure round-trip JSON serialization excludes PII fields completely.
        val json = EpfoPassbookParser.toJson(parsed)
        assertTrue(!json.contains("100000000001"))
        assertTrue(!json.contains("SAMPLE USER"))
        assertTrue(!json.contains("01-01-1998"))
        val decoded = EpfoPassbookParser.fromJson(json)
        assertEquals(parsed.epfCorpusPaise, decoded?.epfCorpusPaise)
        assertEquals(parsed.entries.size, decoded?.entries?.size)
    }

    @Test
    fun parsesPdfBoxLayoutModeRowsWithLeadingSpaces() {
        val layoutText = """
            Establishment ID/Name   DLCPM0000001000 / EXAMPLE TECH PRIVATE LIMITED
            EPF Passbook [ Financial Year - 2026-2027 ]
             OB Int. Updated upto 31/03/2026                    3,000    6,000    4,000
                     Apr-2026 01-04-2026  CR                  15,000   15,000    1,800      550    1,250
                     Nov-2026 07-11-2026  DR                       0        0    4,000    2,000        0
                     Dec-2026 08-12-2026  CR                  25,000   25,000    3,000      917    2,083
             Total Contributions for the year [ 2026 ]          4,800    1,467    3,333
             Total Withdrawals for the year [ 2026 ]            4,000    2,000        0
             Closing Balance as on 31/03/2027                   3,800    5,467    7,333
        """.trimIndent()

        val parsed = EpfoPassbookParser.parse(layoutText)
        assertNotNull(parsed)
        parsed!!
        assertEquals(3, parsed.entries.size)
        assertEquals(9_267_00L, parsed.epfCorpusPaise)
        assertEquals(7_333_00L, parsed.pensionBalancePaise)
        assertEquals(6_000_00L, parsed.totalWithdrawalsPaise)
        assertEquals(25_000_00L, parsed.latestEpfWagePaise)
    }

    @Test
    fun returnsNullForUnrelatedDocument() {
        assertNull(EpfoPassbookParser.parse("Random invoice total Rs 500.00"))
    }
}
