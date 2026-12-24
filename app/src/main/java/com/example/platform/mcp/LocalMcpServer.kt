package com.example.platform.mcp

import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.TransactionStatus
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.CreditScoreEngine
import com.example.domain.engine.InsuranceEngine
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class LocalMcpScopes(
    val allowBalances: Boolean = true,
    val allowTransactions: Boolean = true,
    val allowBills: Boolean = true
)

data class LocalMcpStatus(
    val running: Boolean = false,
    val port: Int = 8765,
    val hostIp: String = "127.0.0.1",
    val requestCount: Int = 0,
    val lastError: String? = null
) {
    val endpointUrl: String get() = "http://$hostIp:$port/mcp"
}

/**
 * Lightweight, read-only local Wi-Fi MCP server (JSON-RPC 2.0 over HTTP/1.1).
 * - Off by default; user starts/stops explicitly.
 * - Requires a Keystore-backed Bearer token on every `/mcp` call (constant-time comparison).
 * - Rejects non-local client IPs for defense-in-depth.
 * - Exposes zero write tools.
 */
object LocalMcpServerProtocol {
    const val PROTOCOL_VERSION = "2024-11-05"
    private const val MAX_TX_LIMIT = 100

    fun isLocalClient(address: InetAddress?): Boolean =
        address != null && (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress)

    fun isAuthorized(authHeader: String?, expectedToken: String): Boolean {
        if (expectedToken.length < 16 || authHeader.isNullOrBlank()) return false
        val prefix = "Bearer "
        if (!authHeader.startsWith(prefix, ignoreCase = true)) return false
        val provided = authHeader.substring(prefix.length).trim()
        return MessageDigest.isEqual(
            provided.toByteArray(Charsets.UTF_8),
            expectedToken.toByteArray(Charsets.UTF_8)
        )
    }

    fun buildToolsList(scopes: LocalMcpScopes): JSONArray {
        val tools = JSONArray()
        fun add(name: String, description: String, properties: JSONObject = JSONObject()) {
            tools.put(
                JSONObject()
                    .put("name", name)
                    .put("description", description)
                    .put(
                        "inputSchema",
                        JSONObject()
                            .put("type", "object")
                            .put("properties", properties)
                    )
            )
        }
        if (scopes.allowBalances) {
            add("get_summary", "Monthly income, spending, net cash flow, liquid cash, card debt, and loan balance (read-only).")
            add("list_accounts", "Bank, cash, and wallet accounts with masked last 4 digits and current balances.")
            add("list_cards", "Credit cards with masked last 4 digits, limits, current outstanding, due dates, and utilization.")
            add("get_credit_health", "Latest logged credit score and live utilization/factor summary.")
        }
        if (scopes.allowTransactions) {
            add(
                "list_transactions",
                "Recent confirmed transactions with merchant, category, date, and amount.",
                JSONObject()
                    .put("limit", JSONObject().put("type", "integer").put("description", "Max rows (1..100, default 25)."))
                    .put("month", JSONObject().put("type", "string").put("description", "Optional YYYY-MM filter."))
                    .put("query", JSONObject().put("type", "string").put("description", "Optional merchant or note search."))
                    .put("type", JSONObject().put("type", "string").put("description", "Optional EXPENSE, INCOME, REFUND, or TRANSFER."))
            )
        }
        if (scopes.allowBills) {
            add(
                "list_budgets",
                "Monthly budget envelopes with spent, cap, and utilization percent.",
                JSONObject().put("month", JSONObject().put("type", "string").put("description", "Optional YYYY-MM filter."))
            )
            add("list_recurring_bills", "Tracked recurring bills and subscriptions with next due date and active/paused status.")
            add("list_insurance_policies", "Stored insurance policies with masked policy numbers, cover, premiums, and renewal dates.")
        }
        return tools
    }

    /** Returns null for JSON-RPC notifications (no response body expected). */
    suspend fun handleJsonRpc(
        body: String,
        scopes: LocalMcpScopes,
        callTool: suspend (name: String, args: JSONObject) -> JSONObject
    ): String? {
        val req = runCatching { JSONObject(body) }.getOrNull()
            ?: return errorJson(JSONObject.NULL, -32700, "Invalid JSON").toString()
        val id = req.opt("id")
        val method = req.optString("method", "")
        if (method.startsWith("notifications/") || id == null || id === JSONObject.NULL) {
            return null
        }
        return when (method) {
            "initialize" -> resultJson(
                id,
                JSONObject()
                    .put("protocolVersion", PROTOCOL_VERSION)
                    .put("capabilities", JSONObject().put("tools", JSONObject()))
                    .put("serverInfo", JSONObject().put("name", "OpenFinance").put("version", BuildConfig.VERSION_NAME))
            ).toString()

            "ping" -> resultJson(id, JSONObject()).toString()

            "tools/list" -> resultJson(id, JSONObject().put("tools", buildToolsList(scopes))).toString()

            "tools/call" -> {
                val params = req.optJSONObject("params") ?: JSONObject()
                val toolName = params.optString("name", "")
                val args = params.optJSONObject("arguments") ?: JSONObject()
                val allowedNames = buildToolsList(scopes).let { arr ->
                    (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }.toSet()
                }
                if (toolName !in allowedNames) {
                    return errorJson(id, -32601, "Tool '$toolName' is disabled or does not exist.").toString()
                }
                val payload = runCatching { callTool(toolName, args) }.getOrElse { e ->
                    return resultJson(
                        id,
                        JSONObject()
                            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "Error: ${e.message}")))
                            .put("isError", true)
                    ).toString()
                }
                resultJson(
                    id,
                    JSONObject()
                        .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", payload.toString())))
                        .put("isError", false)
                ).toString()
            }

            else -> errorJson(id, -32601, "Method '$method' not supported.").toString()
        }
    }

    fun buildClientConfigJson(endpointUrl: String, token: String): String = JSONObject()
        .put(
            "mcpServers",
            JSONObject().put(
                "openfinance",
                JSONObject()
                    .put("url", endpointUrl)
                    .put("headers", JSONObject().put("Authorization", "Bearer $token"))
            )
        ).toString(2)

    fun clampTxLimit(raw: Int): Int = raw.coerceIn(1, MAX_TX_LIMIT)

    private fun resultJson(id: Any, result: JSONObject): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result)

    private fun errorJson(id: Any, code: Int, message: String): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id).put("error", JSONObject().put("code", code).put("message", message))

    fun findLocalWifiIp(): String = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching "127.0.0.1"
        val candidates = mutableListOf<String>()
        while (interfaces.hasMoreElements()) {
            val nif = interfaces.nextElement()
            if (!nif.isUp || nif.isLoopback) continue
            val addrs = nif.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val ip = addr.hostAddress ?: continue
                    if (nif.name.startsWith("wlan", ignoreCase = true) || nif.name.startsWith("eth", ignoreCase = true)) {
                        return@runCatching ip
                    }
                    candidates += ip
                }
            }
        }
        candidates.firstOrNull() ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")
}

class LocalMcpServerController(
    private val financeRepo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _status = MutableStateFlow(LocalMcpStatus())
    val status: StateFlow<LocalMcpStatus> = _status

    @Synchronized
    fun start(): Result<LocalMcpStatus> = runCatching {
        if (acceptJob?.isActive == true && serverSocket?.isClosed == false) return@runCatching _status.value
        val ip = LocalMcpServerProtocol.findLocalWifiIp()
        val port = kotlinx.coroutines.runBlocking { prefsRepo.preferences.first().localMcpPort }
        kotlinx.coroutines.runBlocking { prefsRepo.getOrCreateLocalMcpToken() }
        val socket = ServerSocket(port, 16)
        serverSocket = socket
        val runningState = LocalMcpStatus(running = true, port = port, hostIp = ip, requestCount = 0, lastError = null)
        _status.value = runningState
        acceptJob = scope.launch {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (e: Exception) {
                    _status.value = _status.value.copy(lastError = e.message)
                    break
                }
                launch { handleConnection(client) }
            }
            _status.value = _status.value.copy(running = false)
        }
        runningState
    }.onFailure { e ->
        _status.value = _status.value.copy(running = false, lastError = e.message ?: "Failed to start local server.")
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        _status.value = _status.value.copy(running = false)
    }

    private suspend fun handleConnection(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 10_000
            if (!LocalMcpServerProtocol.isLocalClient(s.inetAddress)) {
                writeHttp(s, 403, "Forbidden", """{"error":"Local network only"}""")
                return
            }
            val input = BufferedInputStream(s.getInputStream())
            val req = readHttpRequest(input) ?: return
            val path = req.path.substringBefore('?')
            if (req.method == "GET" && path == "/health") {
                writeHttp(s, 200, "OK", """{"ok":true,"app":"OpenFinance","readOnly":true}""")
                return
            }
            if (req.method == "POST" && (path == "/mcp" || path == "/")) {
                val token = prefsRepo.getLocalMcpToken().orEmpty()
                if (!LocalMcpServerProtocol.isAuthorized(req.headers["authorization"], token)) {
                    writeHttp(s, 401, "Unauthorized", """{"error":"Invalid or missing Bearer token"}""")
                    return
                }
                val prefs = prefsRepo.preferences.first()
                val scopes = LocalMcpScopes(
                    allowBalances = prefs.localMcpAllowBalances,
                    allowTransactions = prefs.localMcpAllowTransactions,
                    allowBills = prefs.localMcpAllowBills
                )
                val response = LocalMcpServerProtocol.handleJsonRpc(req.body, scopes) { tool, args ->
                    executeReadOnlyTool(tool, args)
                }
                _status.value = _status.value.copy(requestCount = _status.value.requestCount + 1, lastError = null)
                if (response == null) {
                    writeHttp(s, 202, "Accepted", "")
                } else {
                    writeHttp(s, 200, "OK", response)
                }
                return
            }
            writeHttp(s, 404, "Not Found", """{"error":"Use GET /health or POST /mcp"}""")
        }
    }

    private suspend fun executeReadOnlyTool(name: String, args: JSONObject): JSONObject {
        val now = System.currentTimeMillis()
        val prefs = prefsRepo.preferences.first()
        val accounts = financeRepo.accounts.first().filter { !it.isDeleted && !it.isArchived }
        val cards = financeRepo.creditCards.first().filter { !it.isDeleted }
        val loans = financeRepo.loans.first().filter { !it.isDeleted }
        val transactions = financeRepo.transactions.first().filter { !it.isDeleted }
        val categories = financeRepo.categories.first().associateBy { it.id }

        return when (name) {
            "get_summary" -> {
                val monthKey = DateUtils.currentMonthKey(now)
                val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, transactions)
                val debt = AccountingEngine.debtPosition(accounts, cards, loans, transactions, prefs.splitup)
                JSONObject()
                    .put("month", monthKey)
                    .put("liquidCash", MoneyFormatter.formatPaise(debt.cashPaise))
                    .put("cardDebt", MoneyFormatter.formatPaise(debt.cardDebtPaise))
                    .put("loansLeft", MoneyFormatter.formatPaise(debt.loansLeftPaise))
                    .put("income", MoneyFormatter.formatPaise(cashFlow.incomePaise))
                    .put("spent", MoneyFormatter.formatPaise(cashFlow.expensePaise))
                    .put("net", MoneyFormatter.formatPaise(cashFlow.savingsPaise))
                    .put("savingsRatePercent", cashFlow.savingsRatePercent)
            }

            "list_accounts" -> JSONObject().put(
                "accounts",
                JSONArray().apply {
                    accounts.forEach { a ->
                        val bal = AccountingEngine.computeAccountBalancePaise(a, transactions)
                        put(
                            JSONObject()
                                .put("name", a.name)
                                .put("bank", a.institution)
                                .put("last4", a.lastFourDigits.takeLast(4))
                                .put("type", a.type)
                                .put("balance", MoneyFormatter.formatPaise(bal))
                                .put("balancePaise", bal)
                        )
                    }
                }
            )

            "list_cards" -> JSONObject().put(
                "cards",
                JSONArray().apply {
                    cards.forEach { c ->
                        val s = AccountingEngine.computeCreditCardSummary(c, transactions, now)
                        put(
                            JSONObject()
                                .put("name", c.nickname)
                                .put("bank", c.bankName)
                                .put("last4", c.lastFourDigits.takeLast(4))
                                .put("limit", MoneyFormatter.formatPaise(c.creditLimitPaise))
                                .put("outstanding", MoneyFormatter.formatPaise(s.currentOutstandingPaise))
                                .put("statementDue", MoneyFormatter.formatPaise(s.statementDuePaise))
                                .put("minDue", MoneyFormatter.formatPaise(c.minimumDuePaise))
                                .put("utilizationPercent", s.utilizationPercent)
                                .put("nextDueDate", DateUtils.formatShortDate(s.nextDueDateMillis))
                        )
                    }
                }
            )

            "get_credit_health" -> {
                val entries = CreditScoreEngine.decodeEntries(prefs.creditScoreJson)
                val latest = entries.firstOrNull()
                val snap = CreditScoreEngine.evaluateFactors(cards, loans, transactions, now)
                JSONObject()
                    .put("latestScore", latest?.score ?: JSONObject.NULL)
                    .put("latestBand", latest?.let { CreditScoreEngine.bandFor(it.score) } ?: JSONObject.NULL)
                    .put("utilizationPercent", snap.utilizationPercent)
                    .put("totalUsed", MoneyFormatter.formatPaise(snap.totalUsedPaise))
                    .put("totalLimit", MoneyFormatter.formatPaise(snap.totalLimitPaise))
                    .put(
                        "factors",
                        JSONArray().apply {
                            snap.factors.forEach { f ->
                                put(JSONObject().put("name", f.label).put("value", f.value).put("status", f.status).put("detail", f.weightHint))
                            }
                        }
                    )
            }

            "list_transactions" -> {
                val limit = LocalMcpServerProtocol.clampTxLimit(args.optInt("limit", 25))
                val month = args.optString("month", "").trim()
                val query = args.optString("query", "").trim()
                val typeFilter = args.optString("type", "").trim().uppercase()
                val bounds = if (month.matches(Regex("""\d{4}-\d{2}"""))) DateUtils.monthBounds(month) else null
                val filtered = transactions.asSequence()
                    .filter { it.status == TransactionStatus.CONFIRMED.name }
                    .filter { bounds == null || it.timestampMillis in bounds.first..bounds.second }
                    .filter { typeFilter.isEmpty() || it.type.equals(typeFilter, ignoreCase = true) }
                    .filter {
                        query.isEmpty() ||
                            it.merchant.contains(query, ignoreCase = true) ||
                            it.notes.contains(query, ignoreCase = true)
                    }
                    .sortedByDescending { it.timestampMillis }
                    .take(limit)
                    .toList()
                JSONObject()
                    .put("count", filtered.size)
                    .put(
                        "transactions",
                        JSONArray().apply {
                            filtered.forEach { tx ->
                                put(
                                    JSONObject()
                                        .put("date", DateUtils.formatShortDate(tx.timestampMillis))
                                        .put("merchant", tx.merchant)
                                        .put("type", tx.type)
                                        .put("amount", MoneyFormatter.formatPaise(tx.amountPaise))
                                        .put("amountPaise", tx.amountPaise)
                                        .put("category", categories[tx.categoryId]?.name ?: tx.categoryId)
                                        .put("note", tx.notes)
                                )
                            }
                        }
                    )
            }

            "list_budgets" -> {
                val monthKey = args.optString("month", "").takeIf { it.matches(Regex("""\d{4}-\d{2}""")) }
                    ?: DateUtils.currentMonthKey(now)
                val (start, end) = DateUtils.monthBounds(monthKey)
                val monthTx = transactions.filter { it.timestampMillis in start..end }
                val txById = transactions.associateBy { it.id }
                val budgets = financeRepo.budgets.first().filter { !it.isDeleted && it.monthKey == monthKey }
                JSONObject()
                    .put("month", monthKey)
                    .put(
                        "budgets",
                        JSONArray().apply {
                            budgets.forEach { b ->
                                val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(b, monthTx, txById)
                                val cap = (b.limitPaise + b.rolloverCarriedPaise).coerceAtLeast(1L)
                                put(
                                    JSONObject()
                                        .put("name", b.name)
                                        .put("spent", MoneyFormatter.formatPaise(spent))
                                        .put("cap", MoneyFormatter.formatPaise(cap))
                                        .put("percentUsed", ((spent * 100L) / cap).toInt())
                                )
                            }
                        }
                    )
            }

            "list_recurring_bills" -> {
                val bills = financeRepo.recurringPayments.first().filter { !it.isDeleted }
                JSONObject().put(
                    "bills",
                    JSONArray().apply {
                        bills.forEach { b ->
                            put(
                                JSONObject()
                                    .put("title", b.title)
                                    .put("amount", MoneyFormatter.formatPaise(b.amountPaise))
                                    .put("frequency", b.frequency)
                                    .put("active", b.isActive)
                                    .put("nextDueDate", DateUtils.formatShortDate(b.nextDueDateMillis))
                            )
                        }
                    }
                )
            }

            "list_insurance_policies" -> {
                val policies = InsuranceEngine.decodePolicies(prefs.insurancePoliciesJson)
                JSONObject()
                    .put("totalHealthCover", MoneyFormatter.formatPaise(InsuranceEngine.totalHealthCoverPaise(policies)))
                    .put(
                        "policies",
                        JSONArray().apply {
                            policies.forEach { p ->
                                put(
                                    JSONObject()
                                        .put("type", p.type.label)
                                        .put("insurer", p.insurerName)
                                        .put("name", p.policyName)
                                        .put("policyNumber", p.maskedPolicyNumber())
                                        .put("sumInsured", MoneyFormatter.formatPaise(p.sumInsuredPaise))
                                        .put("annualPremium", MoneyFormatter.formatPaise(p.annualPremiumPaise))
                                        .put("renewalDate", p.renewalDateMillis?.let(DateUtils::formatShortDate) ?: JSONObject.NULL)
                                        .put("tpaHelpline", p.tpaHelpline)
                                )
                            }
                        }
                    )
            }

            else -> JSONObject().put("error", "Unknown tool")
        }
    }

    private data class HttpRequest(val method: String, val path: String, val headers: Map<String, String>, val body: String)

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val headerBuf = ByteArrayOutputStream()
        var matched = 0
        while (headerBuf.size() < 16_384) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        val lines = String(headerBuf.toByteArray(), Charsets.UTF_8).split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val startParts = lines.first().split(' ')
        if (startParts.size < 2) return null
        val method = startParts[0].uppercase()
        val path = startParts[1]
        val headers = mutableMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        val contentLength = (headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, 128 * 1024)
        val bodyBytes = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val n = input.read(bodyBytes, read, contentLength - read)
            if (n <= 0) break
            read += n
        }
        return HttpRequest(method, path, headers, String(bodyBytes, 0, read, Charsets.UTF_8))
    }

    private fun writeHttp(socket: Socket, code: Int, reason: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(Charsets.UTF_8)
        runCatching {
            val out = socket.getOutputStream()
            out.write(headers)
            if (bytes.isNotEmpty()) out.write(bytes)
            out.flush()
        }
    }
}
