package com.example.domain.engine

import android.app.Application
import com.example.platform.mcp.LocalMcpScopes
import com.example.platform.mcp.LocalMcpServerProtocol
import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PhaseThreeEnginesTest {

    @Test
    fun localMcpAuthAndIpChecksEnforceLocalBearerSecurity() {
        val secret = "ofm_abcdefghijklmnop123456"
        assertTrue(LocalMcpServerProtocol.isAuthorized("Bearer $secret", secret))
        assertFalse(LocalMcpServerProtocol.isAuthorized("Bearer wrong", secret))
        assertFalse(LocalMcpServerProtocol.isAuthorized(null, secret))
        assertFalse(LocalMcpServerProtocol.isAuthorized("Basic $secret", secret))

        assertTrue(LocalMcpServerProtocol.isLocalClient(InetAddress.getByName("127.0.0.1")))
        assertTrue(LocalMcpServerProtocol.isLocalClient(InetAddress.getByName("192.168.1.42")))
        assertFalse(LocalMcpServerProtocol.isLocalClient(InetAddress.getByName("8.8.8.8")))
    }

    @Test
    fun localMcpJsonRpcHonorsScopesAndReadOnlyProtocol() = runBlocking {
        val initResp = LocalMcpServerProtocol.handleJsonRpc(
            """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{}}""",
            LocalMcpScopes()
        ) { _, _ -> JSONObject() }
        assertNotNull(initResp)
        assertEquals("OpenFinance", JSONObject(initResp!!).getJSONObject("result").getJSONObject("serverInfo").getString("name"))

        val notifResp = LocalMcpServerProtocol.handleJsonRpc(
            """{"jsonrpc":"2.0","method":"notifications/initialized"}""",
            LocalMcpScopes()
        ) { _, _ -> JSONObject() }
        assertNull(notifResp)

        val scoped = LocalMcpScopes(allowBalances = true, allowTransactions = false, allowBills = false)
        val listResp = JSONObject(
            LocalMcpServerProtocol.handleJsonRpc(
                """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""",
                scoped
            ) { _, _ -> JSONObject() }!!
        )
        val toolNames = listResp.getJSONObject("result").getJSONArray("tools").let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }.toSet()
        }
        assertTrue("get_summary" in toolNames)
        assertFalse("list_transactions" in toolNames)
        assertFalse("list_insurance_policies" in toolNames)

        val blockedCall = JSONObject(
            LocalMcpServerProtocol.handleJsonRpc(
                """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"list_transactions"}}""",
                scoped
            ) { _, _ -> JSONObject().put("leak", true) }!!
        )
        assertTrue(blockedCall.has("error"))

        val okCall = JSONObject(
            LocalMcpServerProtocol.handleJsonRpc(
                """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"get_summary"}}""",
                scoped
            ) { _, _ -> JSONObject().put("ok", true) }!!
        )
        assertFalse(okCall.getJSONObject("result").getBoolean("isError"))
    }

    @Test
    fun insuranceParserExtractsPolicyFieldsAndUpcomingRenewals() {
        val text = """
            HDFC ERGO General Insurance - Health Optima Restore
            Policy No: 2856201928374600
            Sum Insured: Rs. 10 Lakh
            Total Premium: ₹18,450.00
            Policy End Date: 15/01/2027
            Cashless TPA Helpline: 1800-270-0700
            Waiting Period: 36 months for pre-existing conditions
        """.trimIndent()

        val parsed = InsuranceEngine.parsePolicyFromPdfText(text, "hdfc_ergo.pdf")
        assertEquals("HDFC ERGO", parsed.insurerName)
        assertEquals(InsurancePolicyType.HEALTH, parsed.type)
        assertEquals("2856201928374600", parsed.policyNumber)
        assertEquals(100_000_000L, parsed.sumInsuredPaise)
        assertEquals(1_845_000L, parsed.annualPremiumPaise)
        assertEquals("1800-270-0700", parsed.tpaHelpline)
        assertNotNull(parsed.renewalDateMillis)
        assertTrue(parsed.exclusions.contains("36 months"))
        assertEquals("••4600", parsed.maskedPolicyNumber())

        val roundTrip = InsuranceEngine.decodePolicies(InsuranceEngine.encodePolicies(listOf(parsed)))
        assertEquals(1, roundTrip.size)
        assertEquals(parsed.policyNumber, roundTrip.first().policyNumber)

        val now = parsed.renewalDateMillis!! - (10L * 86_400_000L)
        val renewals = InsuranceEngine.upcomingRenewals(roundTrip, now, withinDays = 30)
        assertEquals(1, renewals.size)
        assertEquals(10, renewals.first().second)
    }

    @Test
    fun familySnapshotEncryptsDecryptsAndAggregatesTotalsOnly() {
        val mine = FamilySnapshot(
            displayName = "Shantanu",
            monthKey = "2026-12",
            generatedAtMillis = 1_700_000_000_000L,
            liquidCashPaise = 50_000_00L,
            cardDebtPaise = 2_000_00L,
            loansLeftPaise = 10_000_00L,
            monthlyIncomePaise = 100_000_00L,
            monthlySpentPaise = 40_000_00L,
            monthlyNetPaise = 60_000_00L,
            investmentsPaise = 30_000_00L,
            insuranceCoverPaise = 100_000_00L,
            includeInvestments = true,
            includeInsurance = true
        )
        val partner = FamilySnapshot(
            displayName = "Partner",
            monthKey = "2026-12",
            generatedAtMillis = 1_700_000_000_000L,
            liquidCashPaise = 25_000_00L,
            cardDebtPaise = 1_000_00L,
            loansLeftPaise = 0L,
            monthlyIncomePaise = 80_000_00L,
            monthlySpentPaise = 30_000_00L,
            monthlyNetPaise = 50_000_00L,
            investmentsPaise = 50_000_00L,
            insuranceCoverPaise = 50_000_00L,
            includeInvestments = false,
            includeInsurance = true
        )

        val encoded = FamilySnapshotEngine.encryptSnapshot(partner, "family-secret-123")
        assertTrue(encoded.startsWith(FamilySnapshotEngine.SNAPSHOT_PREFIX))

        val decoded = FamilySnapshotEngine.decryptSnapshot(encoded, "family-secret-123")
        assertEquals("Partner", decoded.displayName)
        assertEquals(0L, decoded.investmentsPaise)
        assertEquals(50_000_00L, decoded.insuranceCoverPaise)

        val badPass = runCatching { FamilySnapshotEngine.decryptSnapshot(encoded, "wrong-pass") }
        assertTrue(badPass.isFailure)

        val totals = FamilySnapshotEngine.computeHouseholdTotals(mine, listOf(decoded))
        assertEquals(2, totals.memberCount)
        assertEquals(75_000_00L, totals.liquidCashPaise)
        assertEquals(13_000_00L, totals.totalDebtPaise)
        assertEquals(30_000_00L, totals.investmentsPaise)
        assertEquals(150_000_00L, totals.insuranceCoverPaise)
        assertEquals(92_000_00L, totals.netWorthPaise)
    }
}
