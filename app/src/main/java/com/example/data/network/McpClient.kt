package com.example.data.network

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** An MCP server the user added. [token] is empty for servers that need none. */
class McpServer(val id: String, val name: String, val url: String, val token: String) {
    val host: String get() = url.toHttpUrlOrNull()?.host ?: url
}

/** A tool its server marks read-only and that needs no input, so the app can run it with one tap. */
class McpTool internal constructor(val id: String, val title: String, val description: String)

/** [skipped] counts tools left out because they can change data or need input. */
class McpToolList(val tools: List<McpTool>, val skipped: Int)

class McpException(message: String) : Exception(message)

/**
 * Minimal client for remote MCP servers (Streamable HTTP). Each operation opens its own session.
 * ponytail: token auth only; servers that need an OAuth sign-in aren't supported.
 */
class McpClient internal constructor(private val http: OkHttpClient) {
    constructor() : this(
        // No redirects: the token must never follow one to another host.
        OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).followRedirects(false).build()
    )

    suspend fun listTools(server: McpServer): McpToolList = session(server) { call ->
        val tools = mutableListOf<McpTool>()
        var skipped = 0
        var cursor: String? = null
        var page = 0
        do {
            val result = call("tools/list", JSONObject().apply { cursor?.let { put("cursor", it) } })
            result.getJSONArray("tools").objects().forEach { t ->
                val readOnly = t.optJSONObject("annotations")?.optBoolean("readOnlyHint", false) == true
                val needsInput = (t.optJSONObject("inputSchema")?.optJSONArray("required")?.length() ?: 0) > 0
                if (readOnly && !needsInput) {
                    val id = t.getString("name")
                    val title = t.optString("title").ifBlank { t.optJSONObject("annotations")?.optString("title").orEmpty() }
                        .ifBlank { id.replace('_', ' ').replace('-', ' ').replaceFirstChar { it.uppercase() } }
                    tools += McpTool(id, title, t.optString("description"))
                } else skipped++
            }
            cursor = result.optString("nextCursor").ifBlank { null }
        } while (cursor != null && ++page < 10)
        McpToolList(tools, skipped)
    }

    /** Runs a read-only tool and returns its reply as text. */
    suspend fun read(server: McpServer, tool: McpTool): String = session(server) { call ->
        val result = call("tools/call", JSONObject().put("name", tool.id).put("arguments", JSONObject()))
        val text = result.optJSONArray("content")?.objects().orEmpty()
            .filter { it.optString("type") == "text" }.joinToString("\n\n") { readable(it.optString("text")) }
            .ifBlank { result.optJSONObject("structuredContent")?.toString(2).orEmpty() }
        if (result.optBoolean("isError")) throw McpException(text.take(300).ifBlank { "The server could not answer that request." })
        text.take(MAX_TEXT).ifBlank { "The server sent nothing back." }
    }

    private suspend fun <T> session(server: McpServer, block: ((String, JSONObject) -> JSONObject) -> T): T =
        runInterruptible(Dispatchers.IO) {
            var sessionId: String? = null
            var version = PROTOCOL
            var nextId = 0

            fun post(method: String, params: JSONObject?, id: Int?): JSONObject? {
                val body = JSONObject().put("jsonrpc", "2.0").put("method", method)
                params?.let { body.put("params", it) }
                id?.let { body.put("id", it) }
                val request = Request.Builder().url(server.url)
                    .header("Accept", "application/json, text/event-stream")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                if (server.token.isNotEmpty()) request.header("Authorization", "Bearer ${server.token}")
                if (method != "initialize") request.header("MCP-Protocol-Version", version)
                sessionId?.let { request.header("Mcp-Session-Id", it) }
                return http.newCall(request.build()).execute().use { r ->
                    checkStatus(r.code)
                    r.header("Mcp-Session-Id")?.let { sessionId = it }
                    if (id == null) null else reply(r, id)
                }
            }

            try {
                val hello = post(
                    "initialize",
                    JSONObject().put("protocolVersion", PROTOCOL).put("capabilities", JSONObject())
                        .put("clientInfo", JSONObject().put("name", "OpenFinance").put("version", "1")),
                    ++nextId
                )
                hello?.optString("protocolVersion")?.takeIf { it.isNotBlank() }?.let { version = it }
                post("notifications/initialized", null, null)
                block { method, params -> post(method, params, ++nextId) ?: throw McpException(UNREADABLE) }
            } catch (_: IOException) {
                throw McpException("Could not reach ${server.host}. Check the link and your internet.")
            } catch (_: JSONException) {
                throw McpException(UNREADABLE)
            }
        }

    private fun checkStatus(code: Int) {
        when {
            code in 200..299 -> Unit
            code == 401 || code == 403 -> throw McpException("The server refused access. Check the token. Servers that need a sign-in page aren't supported.")
            code == 404 || code == 405 -> throw McpException("No MCP server found at that link.")
            code == 429 -> throw McpException("The server is busy. Try again in a minute.")
            else -> throw McpException("The server returned an error (HTTP $code).")
        }
    }

    /** The result for request [id], from plain JSON or an event stream that may carry other messages first. */
    private fun reply(response: Response, id: Int): JSONObject {
        val source = response.body?.source() ?: throw McpException(UNREADABLE)
        var read = 0
        val data = StringBuilder()
        fun match(text: String): JSONObject? = runCatching { JSONObject(text) }.getOrNull()?.takeIf { it.optInt("id", -1) == id }
        var message: JSONObject? = null
        while (message == null) {
            val line = source.readUtf8Line(MAX_BYTES - read) ?: break
            read += line.length + 1
            if (read >= MAX_BYTES) throw McpException("The server sent too much data.")
            when {
                line.startsWith("data:") -> data.append(line.removePrefix("data:").trimStart()).append('\n')
                line.isEmpty() && data.isNotEmpty() -> { message = match(data.toString()); data.clear() }
                line.startsWith("event:") || line.startsWith("id:") || line.startsWith("retry:") || line.startsWith(":") -> Unit
                else -> data.append(line).append('\n')
            }
        }
        val found = message ?: match(data.toString()) ?: throw McpException(UNREADABLE)
        found.optJSONObject("error")?.let { throw McpException(it.optString("message").take(300).ifBlank { UNREADABLE }) }
        return found.optJSONObject("result") ?: throw McpException(UNREADABLE)
    }

    private fun okio.BufferedSource.readUtf8Line(limit: Int): String? =
        if (exhausted()) null
        else if (indexOf('\n'.code.toByte(), 0, limit.toLong()) >= 0) readUtf8Line()
        else if (request(limit.toLong())) throw McpException("The server sent too much data.")
        else readUtf8()

    companion object {
        private const val PROTOCOL = "2025-06-18"
        private const val MAX_BYTES = 2 * 1024 * 1024
        private const val MAX_TEXT = 20_000
        private const val UNREADABLE = "The server sent a reply this app can't read. Check that the link is an MCP link."

        /** Checks what the user typed; throws [McpException] with a message fit to show. */
        fun server(name: String, url: String, token: String): McpServer {
            val link = url.trim().toHttpUrlOrNull()
            val key = token.trim().removePrefix("Bearer ").trim()
            if (link == null || !link.isHttps) throw McpException("Enter a full link that starts with https://")
            if (link.username.isNotEmpty() || link.password.isNotEmpty()) throw McpException("Put the token in its own box, not in the link.")
            if (key.any { it.code !in 33..126 }) throw McpException("That token has characters a token can't contain.")
            return McpServer(java.util.UUID.randomUUID().toString(), name.trim().ifBlank { link.host }.take(40), link.toString(), key)
        }

        private fun readable(text: String): String = runCatching {
            when (text.trimStart().firstOrNull()) {
                '{' -> JSONObject(text).toString(2)
                '[' -> JSONArray(text).toString(2)
                else -> text
            }
        }.getOrDefault(text)
    }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
