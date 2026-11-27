package com.example.data.ai

import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.UserPreferences
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AnalyticsEngine
import com.example.domain.engine.LoanEmiCalculator
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

sealed interface AiInsightResult {
    data class Success(val answer: String, val disclaimer: String) : AiInsightResult
    data class Failure(val message: String) : AiInsightResult
}

class ByokAiService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    suspend fun askFinancialQuestion(
        question: String,
        monthKey: String,
        prefs: UserPreferences,
        apiKey: String,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        budgets: List<BudgetEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        goals: List<SavingsGoalEntity>,
        salaryRecords: List<SalaryRecordEntity> = emptyList(),
        recurringPayments: List<RecurringPaymentEntity> = emptyList()
    ): AiInsightResult = withContext(Dispatchers.IO) {
        if (!prefs.aiEnabled || !prefs.aiConsentGranted) {
            return@withContext AiInsightResult.Failure(
                "AI Assistant is disabled or privacy consent has not been granted."
            )
        }
        if (apiKey.isBlank()) {
            return@withContext AiInsightResult.Failure(
                "No API key saved. Configure your BYOK key in Settings > AI Assistant."
            )
        }
        if (question.isBlank()) {
            return@withContext AiInsightResult.Failure("Please enter a financial question.")
        }

        val summaryContext = buildSanitizedAggregateContext(
            monthKey = monthKey,
            prefs = prefs,
            transactions = transactions,
            categories = categories,
            budgets = budgets,
            cards = cards,
            loans = loans,
            goals = goals,
            salaryRecords = salaryRecords,
            recurringPayments = recurringPayments
        )

        val systemInstruction = """
            You are an optional financial assistant inside OpenFinance.
            Analyze ONLY the sanitized numeric summary provided below (Indian Rupees).
            Never invent missing figures. Present projections and suggestions clearly as estimates.
            Keep your response concise, practical, and structured in short bullet points.
        """.trimIndent()

        val userPrompt = """
            Sanitized Financial Summary ($monthKey):
            $summaryContext

            User Question: $question
        """.trimIndent()

        return@withContext when (prefs.aiProvider) {
            AiProviderType.GEMINI -> callGemini(
                baseUrl = prefs.aiBaseUrl,
                model = prefs.aiModelName,
                apiKey = apiKey,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt
            )
            else -> callOpenAiCompatible(
                baseUrl = prefs.aiBaseUrl,
                model = prefs.aiModelName,
                apiKey = apiKey,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt
            )
        }
    }

    private fun buildSanitizedAggregateContext(
        monthKey: String,
        prefs: UserPreferences,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        budgets: List<BudgetEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        goals: List<SavingsGoalEntity>,
        salaryRecords: List<SalaryRecordEntity> = emptyList(),
        recurringPayments: List<RecurringPaymentEntity> = emptyList()
    ): String {
        val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, transactions)
        val latestSalary = salaryRecords.filter { !it.isDeleted }.maxByOrNull { it.effectiveDateMillis }
        val sb = StringBuilder()
        if (latestSalary != null) {
            sb.appendLine(
                "Salary Structure: CTC ${MoneyFormatter.formatPaise(latestSalary.annualCtcPaise)}, " +
                    "Fixed Gross/mo ${MoneyFormatter.formatPaise(latestSalary.monthlyGrossPaise)}, " +
                    "PF/mo ${MoneyFormatter.formatPaise(latestSalary.pfContributionPaise)}, " +
                    "Fixed In-Hand/mo ${MoneyFormatter.formatPaise(latestSalary.actualInHandPaise)}, " +
                    "Annual Variable ${MoneyFormatter.formatPaise(latestSalary.variableCompensationPaise)}"
            )
        }
        sb.appendLine("Monthly Credited Income: ${MoneyFormatter.formatPaise(cashFlow.incomePaise)}")
        sb.appendLine("Monthly Expense: ${MoneyFormatter.formatPaise(cashFlow.expensePaise)}")
        sb.appendLine("Monthly Savings: ${MoneyFormatter.formatPaise(cashFlow.savingsPaise)} (${cashFlow.savingsRatePercent}%)")

        if (prefs.aiShareCategories) {
            val cats = AnalyticsEngine.categoryBreakdown(monthKey, transactions, categories).take(6)
            if (cats.isNotEmpty()) {
                sb.appendLine("Top Categories:")
                cats.forEach {
                    sb.appendLine("- ${it.categoryName}: ${MoneyFormatter.formatPaise(it.amountPaise)} (${it.sharePercent}%)")
                }
            }
        }

        if (prefs.aiShareBudgets) {
            val monthBudgets = budgets.filter { !it.isDeleted && it.monthKey == monthKey }
            if (monthBudgets.isNotEmpty()) {
                sb.appendLine("Active Budgets (${monthBudgets.size}):")
                monthBudgets.take(5).forEach {
                    sb.appendLine("- ${it.name}: Limit ${MoneyFormatter.formatPaise(it.limitPaise)}")
                }
            }
            if (goals.isNotEmpty()) {
                sb.appendLine("Savings Goals:")
                goals.filter { !it.isDeleted && !it.isCompleted }.take(4).forEach {
                    sb.appendLine("- ${it.name}: Saved ${MoneyFormatter.formatPaise(it.savedAmountPaise)} / ${MoneyFormatter.formatPaise(it.targetAmountPaise)}")
                }
            }
        }

        if (prefs.aiShareDebt) {
            val cardDebt = cards.filter { !it.isDeleted }
                .sumOf { AccountingEngine.computeCreditCardSummary(it, transactions).currentOutstandingPaise }
            val loanDebt = loans.filter { !it.isDeleted }
                .sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
            val activeLoans = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
            val loanEmi = activeLoans.sumOf { it.emiAmountPaise }
            val recurringEmi = recurringPayments.filter { rec ->
                !rec.isDeleted && rec.isActive && rec.isConfirmed &&
                    (rec.categoryId == "cat_emi" || rec.title.contains("EMI", ignoreCase = true)) &&
                    activeLoans.none { kotlin.math.abs(it.emiAmountPaise - rec.amountPaise) <= 100L }
            }.sumOf { it.amountPaise }
            sb.appendLine("Credit Card Outstanding: ${MoneyFormatter.formatPaise(cardDebt)}")
            sb.appendLine("Loan Outstanding: ${MoneyFormatter.formatPaise(loanDebt)}")
            sb.appendLine("Monthly EMIs: ${MoneyFormatter.formatPaise(loanEmi + recurringEmi)}")
        }
        return sb.toString()
    }

    private fun callGemini(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemInstruction: String,
        userPrompt: String
    ): AiInsightResult {
        val normalizedBase = baseUrl.trimEnd('/')
        val url = "$normalizedBase/v1beta/models/$model:generateContent"
        val bodyJson = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", userPrompt))
                    )
                )
            )
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return executeAndParse(request) { json ->
            json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemInstruction: String,
        userPrompt: String
    ): AiInsightResult {
        val normalizedBase = baseUrl.trimEnd('/')
        val url = "$normalizedBase/v1/chat/completions"
        val bodyJson = JSONObject().apply {
            put("model", model)
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemInstruction))
                    .put(JSONObject().put("role", "user").put("content", userPrompt))
            )
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return executeAndParse(request) { json ->
            json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
        }
    }

    /**
     * The provider's live model list for this key, newest first (chat models only), so the user
     * always gets the latest model instead of a hard-coded name.
     */
    suspend fun listModels(provider: AiProviderType, baseUrl: String, apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val ids: List<String> = if (provider == AiProviderType.GEMINI) {
            val req = Request.Builder().url("$base/v1beta/models?pageSize=200&key=$apiKey").build()
            client.newCall(req).execute().use { r ->
                check(r.isSuccessful) { "Provider returned ${r.code}: check the key" }
                val arr = JSONObject(r.body?.string().orEmpty()).optJSONArray("models") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it) }
                    .filter { m -> m.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent") == true }
                    .map { it.optString("name").removePrefix("models/") }
            }
        } else {
            val req = Request.Builder().url("$base/v1/models")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("x-api-key", apiKey)
                .addHeader("anthropic-version", "2023-06-01")
                .build()
            client.newCall(req).execute().use { r ->
                check(r.isSuccessful) { "Provider returned ${r.code}: check the key" }
                val arr = JSONObject(r.body?.string().orEmpty()).optJSONArray("data") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it).optString("id") }
            }
        }
        val notChat = Regex("""(?i)embed|tts|whisper|dall-e|moderation|image|audio|realtime|transcribe|search|aqa|imagen|veo|learnlm""")
        // Version = the number right after the model family ("gemini-2.5-flash" 2.5, "claude-opus-5-5" 5.5, "gpt-4o" 4).
        fun version(id: String): Double {
            val m = Regex("""(?i)^[a-z]+-(?:[a-z]+-)?(\d{1,2})(?:[.-](\d)(?!\d))?""").find(id.substringAfterLast('/')) ?: return 0.0
            return "${m.groupValues[1]}.${m.groupValues[2].ifBlank { "0" }}".toDouble()
        }
        val unstable = Regex("""(?i)preview|exp|beta|alpha""")
        ids.filter { it.isNotBlank() && !notChat.containsMatchIn(it) }
            .distinct()
            .sortedWith(
                compareBy<String> { unstable.containsMatchIn(it) } // stable models first
                    .thenByDescending { version(it) }
                    .thenBy { it.length }
            )
    }

    private fun executeAndParse(
        request: Request,
        extractText: (JSONObject) -> String?
    ): AiInsightResult {
        return try {
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    return AiInsightResult.Failure(
                        errMsg ?: "Provider returned HTTP ${resp.code}. Verify your API key, model, and endpoint."
                    )
                }
                val text = extractText(JSONObject(raw))?.trim()
                if (text.isNullOrBlank()) {
                    AiInsightResult.Failure("Provider returned an empty response.")
                } else {
                    AiInsightResult.Success(
                        answer = text,
                        disclaimer = "AI Estimate: Based solely on your selected summary metrics; verify figures before major financial decisions."
                    )
                }
            }
        } catch (e: Exception) {
            AiInsightResult.Failure("Network error reaching AI provider: ${e.localizedMessage ?: "Check connection"}")
        }
    }
}
