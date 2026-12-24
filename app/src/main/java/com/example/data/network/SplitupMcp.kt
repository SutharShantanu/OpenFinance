package com.example.data.network

import com.example.domain.engine.SplitupTotals
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** [minor] is in the currency's minor unit; positive means others owe the user. */
data class SplitupMoney(val currency: String, val minor: Long, val formatted: String)

data class SplitupBalance(val name: String, val net: List<SplitupMoney>)

data class SplitupSnapshot(
    val owedToYou: List<SplitupMoney>,
    val youOwe: List<SplitupMoney>,
    val people: List<SplitupBalance>,
    val groups: List<SplitupBalance>
) {
    /** Plain-text balances for a question the user asks the AI about them. */
    fun describe(): String = buildString {
        fun section(title: String, rows: List<SplitupBalance>) {
            appendLine("$title (positive = owed to me, negative = I owe):")
            rows.forEach { row -> appendLine("- ${row.name}: ${row.net.filter { it.minor != 0L }.joinToString { it.formatted }.ifEmpty { "settled" }}") }
        }
        section("People", people)
        section("Groups", groups)
    }

    /** Rupee totals only: other currencies have no exchange rate here, so they stay out of app totals. */
    fun inrTotals(nowMillis: Long = System.currentTimeMillis()): SplitupTotals {
        fun List<SplitupMoney>.inr() = filter { it.currency == "INR" }.sumOf { kotlin.math.abs(it.minor) }
        return SplitupTotals(owedToYou.inr(), youOwe.inr(), nowMillis)
    }
}

class SplitupException(message: String) : Exception(message)

/**
 * Reads shared-expense balances from Splitup's MCP server (stateless JSON-RPC over HTTP).
 * Read-only by construction: [ReadTool] lists every tool this app can call, and none of them write.
 */
object SplitupMcp {
    internal const val ENDPOINT = "https://splitup.sunnydx.dev/mcp"

    internal enum class ReadTool(val id: String) { BALANCE("get_balance"), GROUPS("list_groups") }

    // No redirects: the token must never follow one to another host.
    private val http = OkHttpClient.Builder()
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    /** Throws [SplitupException] with a message fit to show the user. */
    suspend fun fetch(token: String): SplitupSnapshot = coroutineScope {
        val balance = async { call(ReadTool.BALANCE, token) }
        val groups = async { call(ReadTool.GROUPS, token) }
        parseSnapshot(balance.await(), groups.await())
    }

    private suspend fun call(tool: ReadTool, token: String): JSONObject = runInterruptible(Dispatchers.IO) {
        val body = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "tools/call")
            .put("params", JSONObject().put("name", tool.id).put("arguments", JSONObject()))
        try {
            val request = Request.Builder().url(ENDPOINT)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", "2025-06-18")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(request).execute().use { parseToolResult(it.code, it.body?.string().orEmpty()) }
        } catch (_: IOException) {
            throw SplitupException("Could not reach Splitup. Check your internet and try again.")
        }
    }

    internal fun parseToolResult(code: Int, body: String): JSONObject {
        when {
            code == 401 || code == 403 -> throw SplitupException("Splitup rejected this token. Create a new one and reconnect.")
            code == 429 -> throw SplitupException("Splitup is busy. Try again in a minute.")
            code !in 200..299 -> throw SplitupException("Splitup returned an error (HTTP $code).")
        }
        // Replies are server-sent events ("data: {json}") or plain JSON.
        val json = body.lineSequence().lastOrNull { it.startsWith("data:") }?.removePrefix("data:") ?: body
        val result = runCatching { JSONObject(json.trim()).getJSONObject("result") }.getOrNull()
        if (result == null || result.optBoolean("isError")) throw SplitupException("Splitup could not answer that request.")
        return runCatching { JSONObject(result.getJSONArray("content").getJSONObject(0).getString("text")) }
            .getOrElse { throw SplitupException("Splitup sent a reply this app can't read.") }
    }

    internal fun parseSnapshot(balance: JSONObject, groups: JSONObject): SplitupSnapshot = try {
        val gross = balance.getJSONArray("gross").objects()
        SplitupSnapshot(
            owedToYou = gross.map { it.getJSONObject("owedToYou").money() }.filter { it.minor != 0L },
            youOwe = gross.map { it.getJSONObject("youOwe").money() }.filter { it.minor != 0L },
            // One row per person and currency; merge so each person appears once.
            people = balance.getJSONArray("perPerson").objects()
                .groupBy { it.getLong("id") }.values
                .map { rows -> SplitupBalance(rows.first().getString("name"), rows.map { it.getJSONObject("net").money() }) },
            groups = groups.getJSONArray("groups").objects().map { g ->
                SplitupBalance(
                    "${g.optString("emoji")} ${g.getString("name")}".trim(),
                    g.getJSONArray("yourBalance").objects().map { it.money() }
                )
            }
        )
    } catch (_: org.json.JSONException) {
        throw SplitupException("Splitup sent a reply this app can't read.")
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.money() = SplitupMoney(getString("currency"), getLong("minor"), getString("formatted"))
}
