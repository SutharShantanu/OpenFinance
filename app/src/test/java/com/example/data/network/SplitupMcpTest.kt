package com.example.data.network

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.engine.SplitupTotals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SplitupMcpTest {
    private fun money(minor: Long, cur: String = "INR") = """{"currency":"$cur","minor":$minor,"amount":"x","formatted":"f$minor"}"""

    private fun sse(payload: String) = "event: message\ndata: " +
        JSONObject("""{"result":{"content":[{"type":"text"}]}}""").apply {
            getJSONObject("result").getJSONArray("content").getJSONObject(0).put("text", payload)
        } + "\n\n"

    @Test
    fun readsBalancesFromEventStream() {
        val balance = SplitupMcp.parseToolResult(200, sse(
            """{"net":[],"gross":[{"currency":"INR","owedToYou":${money(5000)},"youOwe":${money(0)}}],
               "perPerson":[{"id":1,"name":"Asha","net":${money(5000)}},{"id":1,"name":"Asha","net":${money(-200, "USD")}}]}"""
        ))
        val groups = SplitupMcp.parseToolResult(200, sse("""{"groups":[{"name":"Trip","emoji":"X","yourBalance":[]}]}"""))
        val s = SplitupMcp.parseSnapshot(balance, groups)
        assertEquals(5000L, s.owedToYou.single().minor)
        assertTrue(s.youOwe.isEmpty())
        assertEquals(listOf(5000L, -200L), s.people.single().net.map { it.minor })
        assertEquals("X Trip", s.groups.single().name)
    }

    @Test
    fun appTotalsUseRupeesOnly() {
        val s = SplitupSnapshot(
            owedToYou = listOf(SplitupMoney("INR", 5000, ""), SplitupMoney("USD", 900, "")),
            youOwe = listOf(SplitupMoney("INR", 200, "")), people = emptyList(), groups = emptyList()
        )
        assertEquals(SplitupTotals(5000, 200, 7), s.inrTotals(nowMillis = 7))
    }

    @Test
    fun balancesAreIgnoredWithoutAToken() = runBlocking {
        val prefs = UserPreferencesRepository(ApplicationProvider.getApplicationContext())
        prefs.saveSplitupTotals(SplitupTotals(5000, 200, 7)) // no token saved: must be ignored
        assertEquals(SplitupTotals(), prefs.preferences.first().splitup)
    }

    @Test
    fun eachAlertIsShownOnce() = runBlocking {
        val prefs = UserPreferencesRepository(ApplicationProvider.getApplicationContext())
        assertEquals(setOf("a", "b"), prefs.recordShownAlerts(setOf("a", "b")))
        assertEquals(setOf("c"), prefs.recordShownAlerts(setOf("a", "c")))
        assertEquals(emptySet<String>(), prefs.recordShownAlerts(setOf("a", "c")))
    }

    @Test
    fun badRepliesBecomeReadableErrors() {
        assertTrue(assertThrows(SplitupException::class.java) { SplitupMcp.parseToolResult(401, "") }.message!!.contains("token"))
        assertThrows(SplitupException::class.java) { SplitupMcp.parseToolResult(200, "<html>") }
        assertThrows(SplitupException::class.java) { SplitupMcp.parseToolResult(200, """{"result":{"isError":true}}""") }
        assertThrows(SplitupException::class.java) { SplitupMcp.parseSnapshot(JSONObject(), JSONObject()) }
    }

    @Test
    fun onlyReadToolsAreCallable() {
        assertTrue(SplitupMcp.ReadTool.entries.all { it.id.startsWith("get_") || it.id.startsWith("list_") })
    }
}
