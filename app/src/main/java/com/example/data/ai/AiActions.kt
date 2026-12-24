package com.example.data.ai

import org.json.JSONArray
import org.json.JSONObject

/** A safe, user-confirmed action proposed by OpenFinance Bot inside a chat reply. */
sealed interface AiProposedAction {
    val label: String
    val summary: String

    data class CategorizeMerchant(
        val merchantQuery: String,
        val categoryId: String,
        val categoryName: String,
        override val label: String = "Categorize \"$merchantQuery\" → $categoryName",
        override val summary: String = "Updates matching transactions to $categoryName"
    ) : AiProposedAction

    data class CreateOrUpdateBudget(
        val name: String,
        val categoryId: String,
        val limitPaise: Long,
        override val label: String = "Set $name budget to ₹${limitPaise / 100}",
        override val summary: String = "Applies to the selected month"
    ) : AiProposedAction

    data class AddExpense(
        val merchant: String,
        val amountPaise: Long,
        val categoryId: String,
        val note: String = "",
        override val label: String = "Add ₹${amountPaise / 100} expense at $merchant",
        override val summary: String = "Logs a confirmed manual expense"
    ) : AiProposedAction

    data class PauseBill(
        val billTitle: String,
        override val label: String = "Pause bill \"$billTitle\"",
        override val summary: String = "Keeps history; stops reminders"
    ) : AiProposedAction
}

data class ParsedAiReply(
    val cleanMarkdown: String,
    val actions: List<AiProposedAction>
)

private val actionBlockRegex = Regex("""(?s)```openfinance-actions\s*(\[.*?])\s*```""")

/**
 * Strips any `openfinance-actions` fenced JSON block from an AI reply and parses validated,
 * user-confirmable actions. Unknown types or invalid IDs/amounts are safely ignored.
 */
fun parseAiReplyWithActions(
    rawReply: String,
    validCategoryIds: Set<String>,
    categoryNames: Map<String, String> = emptyMap()
): ParsedAiReply {
    val match = actionBlockRegex.find(rawReply) ?: return ParsedAiReply(rawReply.trim(), emptyList())
    val clean = rawReply.replace(actionBlockRegex, "").trim()
    val actions = runCatching {
        val arr = JSONArray(match.groupValues[1])
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            when (o.optString("type")) {
                "categorize_merchant" -> {
                    val merchant = o.optString("merchant").trim()
                    val catId = o.optString("categoryId").trim()
                    if (merchant.length < 2 || catId !in validCategoryIds) null
                    else AiProposedAction.CategorizeMerchant(
                        merchantQuery = merchant,
                        categoryId = catId,
                        categoryName = categoryNames[catId] ?: catId
                    )
                }
                "set_budget" -> {
                    val name = o.optString("name").trim()
                    val catId = o.optString("categoryId").trim()
                    val rupees = o.optDouble("amountRupees", 0.0)
                    if (name.isBlank() || catId !in validCategoryIds || rupees <= 0.0) null
                    else AiProposedAction.CreateOrUpdateBudget(
                        name = name,
                        categoryId = catId,
                        limitPaise = (rupees * 100.0).toLong()
                    )
                }
                "add_expense" -> {
                    val merchant = o.optString("merchant").trim()
                    val catId = o.optString("categoryId").trim()
                    val rupees = o.optDouble("amountRupees", 0.0)
                    if (merchant.isBlank() || catId !in validCategoryIds || rupees <= 0.0) null
                    else AiProposedAction.AddExpense(
                        merchant = merchant,
                        amountPaise = (rupees * 100.0).toLong(),
                        categoryId = catId,
                        note = o.optString("note").trim()
                    )
                }
                "pause_bill" -> {
                    val title = o.optString("billTitle").trim()
                    if (title.isBlank()) null else AiProposedAction.PauseBill(title)
                }
                else -> null
            }
        }.take(5)
    }.getOrDefault(emptyList())
    return ParsedAiReply(cleanMarkdown = clean, actions = actions)
}

fun encodeAiActions(actions: List<AiProposedAction>): String = JSONArray().apply {
    actions.forEach { a ->
        put(
            when (a) {
                is AiProposedAction.CategorizeMerchant -> JSONObject()
                    .put("type", "categorize_merchant")
                    .put("merchant", a.merchantQuery)
                    .put("categoryId", a.categoryId)
                    .put("categoryName", a.categoryName)
                is AiProposedAction.CreateOrUpdateBudget -> JSONObject()
                    .put("type", "set_budget")
                    .put("name", a.name)
                    .put("categoryId", a.categoryId)
                    .put("limitPaise", a.limitPaise)
                is AiProposedAction.AddExpense -> JSONObject()
                    .put("type", "add_expense")
                    .put("merchant", a.merchant)
                    .put("amountPaise", a.amountPaise)
                    .put("categoryId", a.categoryId)
                    .put("note", a.note)
                is AiProposedAction.PauseBill -> JSONObject()
                    .put("type", "pause_bill")
                    .put("billTitle", a.billTitle)
            }
        )
    }
}.toString()
