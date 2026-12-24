package com.example.data.network

import android.app.Application
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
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
class McpClientTest {
    private val requests = mutableListOf<Pair<Request, JSONObject>>()
    private val server = McpClient.server("Demo", "https://demo.example/mcp", "Bearer abc")

    /** A server with sessions that answers as an event stream, with an unrelated message first. */
    private fun client(code: Int = 200, answer: (String) -> String) = McpClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            val json = JSONObject(Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8())
            requests += chain.request() to json
            val method = json.getString("method")
            val result = if (method == "initialize") """{"protocolVersion":"2025-03-26"}""" else answer(method)
            val body = if (!json.has("id")) "" else
                "event: message\ndata: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\"}\n\ndata: {\"id\":${json.getInt("id")},\"result\":$result}\n\n"
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                .header("Mcp-Session-Id", "s1").body(body.toResponseBody("text/event-stream".toMediaType())).build()
        }.build()
    )

    @Test
    fun offersOnlyReadOnlyToolsThatNeedNoInput() = runBlocking {
        val list = client {
            """{"tools":[
              {"name":"get_balance","description":"d","annotations":{"readOnlyHint":true},"inputSchema":{"type":"object"}},
              {"name":"find","annotations":{"readOnlyHint":true},"inputSchema":{"required":["q"]}},
              {"name":"delete_all","annotations":{"destructiveHint":true}},
              {"name":"unmarked"}]}"""
        }.listTools(server)
        assertEquals(listOf("get_balance"), list.tools.map { it.id })
        assertEquals("Get balance", list.tools.single().title)
        assertEquals(3, list.skipped)
        assertEquals(listOf("initialize", "notifications/initialized", "tools/list"), requests.map { it.second.getString("method") })
        val last = requests.last().first
        assertEquals("s1", last.header("Mcp-Session-Id"))
        assertEquals("2025-03-26", last.header("MCP-Protocol-Version"))
        assertEquals("Bearer abc", last.header("Authorization"))
    }

    @Test
    fun readsTextAndReportsErrors() {
        val tool = McpTool("t", "T", "")
        assertEquals("hello", runBlocking { client { """{"content":[{"type":"text","text":"hello"}]}""" }.read(server, tool) })
        fun failure(c: McpClient) = assertThrows(McpException::class.java) { runBlocking { c.read(server, tool) } }.message!!
        assertEquals("nope", failure(client { """{"isError":true,"content":[{"type":"text","text":"nope"}]}""" }))
        assertTrue(failure(client(401) { "{}" }).contains("token"))
        assertTrue(failure(client(404) { "{}" }).contains("No MCP server"))
    }

    @Test
    fun onlyCleanHttpsLinksAreAccepted() {
        listOf("http://demo.example/mcp", "demo", "", "https://user:pw@demo.example/mcp").forEach {
            assertThrows(McpException::class.java) { McpClient.server("x", it, "") }
        }
        assertThrows(McpException::class.java) { McpClient.server("x", "https://demo.example", "a b") }
        assertEquals("demo.example", McpClient.server(" ", "https://demo.example/mcp", "").name)
    }
}
