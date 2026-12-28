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

    data class TagTransactions(
        val merchantQuery: String,
        val tags: List<String>,
        val monthKey: String? = null,
        override val label: String = "Tag \"$merchantQuery\" as ${tags.joinToString(" ") { "#$it" }}",
        override val summary: String = if (monthKey.isNullOrBlank()) "Adds tags to matching transactions" else "Adds tags for $monthKey"
    ) : AiProposedAction

    data class RenameMerchant(
        val merchantQuery: String,
        val newName: String,
        override val label: String = "Rename \"$merchantQuery\" → \"$newName\"",
        override val summary: String = "Updates matching rows & remembers alias"
    ) : AiProposedAction

    data class RememberUpiRule(
        val key: String,
        val categoryId: String?,
        val categoryName: String?,
        val tags: List<String> = emptyList(),
        val displayName: String? = null,
        override val label: String = "Remember rule for ${key.removePrefix("upi:").removePrefix("stem:")}",
        override val summary: String = listOfNotNull(
            categoryName?.let { "Category: $it" },
            tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" },
            displayName?.takeIf { it.isNotBlank() }?.let { "Name: $it" }
        ).joinToString(" · ").ifBlank { "Saves rule for future SMS" }
    ) : AiProposedAction

    data class SplitLine(
        val categoryId: String,
        val categoryName: String,
        val amountPaise: Long
    )

    data class SplitTransaction(
        val merchantQuery: String,
        val splits: List<SplitLine>,
        override val label: String = "Split \"$merchantQuery\" (${splits.size} parts)",
        override val summary: String = splits.joinToString(" · ") { "${it.categoryName} ₹${it.amountPaise / 100}" }
    ) : AiProposedAction

    data class GroupTransactions(
        val tag: String,
        val startDate: String? = null,
        val endDate: String? = null,
        val merchantQuery: String? = null,
        override val label: String = "Group spends under #$tag",
        override val summary: String = listOfNotNull(
            if (!startDate.isNullOrBlank() && !endDate.isNullOrBlank()) "$startDate to $endDate" else null,
            merchantQuery?.takeIf { it.isNotBlank() }?.let { "Matching \"$it\"" }
        ).joinToString(" · ").ifBlank { "Adds #$tag to matching spends" }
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
                        limitPaise = Math.round(rupees * 100.0)
                    )
                }
                "add_expense" -> {
                    val merchant = o.optString("merchant").trim()
                    val catId = o.optString("categoryId").trim()
                    val rupees = o.optDouble("amountRupees", 0.0)
                    if (merchant.isBlank() || catId !in validCategoryIds || rupees <= 0.0) null
                    else AiProposedAction.AddExpense(
                        merchant = merchant,
                        amountPaise = Math.round(rupees * 100.0),
                        categoryId = catId,
                        note = o.optString("note").trim()
                    )
                }
                "pause_bill" -> {
                    val title = o.optString("billTitle").trim()
                    if (title.isBlank()) null else AiProposedAction.PauseBill(title)
                }
                "tag_transactions" -> {
                    val merchant = o.optString("merchant").trim()
                    val tagsArr = o.optJSONArray("tags")
                    val tags = if (tagsArr != null) {
                        (0 until tagsArr.length()).mapNotNull { idx ->
                            tagsArr.optString(idx).trim().removePrefix("#").lowercase().takeIf { it.length >= 2 }
                        }.distinct().take(6)
                    } else emptyList()
                    val month = o.optString("month").trim().takeIf { it.matches(Regex("""\d{4}-\d{2}""")) }
                    if (merchant.length < 2 || tags.isEmpty()) null
                    else AiProposedAction.TagTransactions(merchant, tags, month)
                }
                "rename_merchant" -> {
                    val merchant = o.optString("merchant").trim()
                    val newName = o.optString("newName").trim()
                    if (merchant.length < 2 || newName.length < 2) null
                    else AiProposedAction.RenameMerchant(merchant, newName.take(48))
                }
                "remember_upi_rule" -> {
                    val rawKey = o.optString("key").trim().lowercase()
                    val catId = o.optString("categoryId").trim().takeIf { it in validCategoryIds }
                    val tagsArr = o.optJSONArray("tags")
                    val tags = if (tagsArr != null) {
                        (0 until tagsArr.length()).mapNotNull { idx ->
                            tagsArr.optString(idx).trim().removePrefix("#").lowercase().takeIf { it.length >= 2 }
                        }.distinct().take(6)
                    } else emptyList()
                    val displayName = o.optString("displayName").trim().takeIf { it.length >= 2 }
                    val normalizedKey = when {
                        rawKey.startsWith("upi:") || rawKey.startsWith("stem:") -> rawKey
                        rawKey.contains("@") -> "upi:$rawKey"
                        rawKey.length >= 3 -> "stem:$rawKey"
                        else -> ""
                    }
                    if (normalizedKey.isBlank() || (catId == null && tags.isEmpty() && displayName == null)) null
                    else AiProposedAction.RememberUpiRule(
                        key = normalizedKey,
                        categoryId = catId,
                        categoryName = catId?.let { categoryNames[it] ?: it },
                        tags = tags,
                        displayName = displayName
                    )
                }
                "split_transaction" -> {
                    val merchant = o.optString("merchant").trim()
                    val splitsArr = o.optJSONArray("splits") ?: return@mapNotNull null
                    val lines = (0 until splitsArr.length()).mapNotNull { idx ->
                        val s = splitsArr.optJSONObject(idx) ?: return@mapNotNull null
                        val catId = s.optString("categoryId").trim()
                        val rupees = s.optDouble("amountRupees", 0.0)
                        if (catId !in validCategoryIds || rupees <= 0.0) null
                        else AiProposedAction.SplitLine(
                            categoryId = catId,
                            categoryName = categoryNames[catId] ?: catId,
                            amountPaise = Math.round(rupees * 100.0)
                        )
                    }
                    if (merchant.length < 2 || lines.size < 2) null
                    else AiProposedAction.SplitTransaction(merchant, lines)
                }
                "group_transactions" -> {
                    val tag = o.optString("tag").trim().removePrefix("#").lowercase()
                    val startDate = o.optString("startDate").trim().takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }
                    val endDate = o.optString("endDate").trim().takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }
                    val merchant = o.optString("merchant").trim().takeIf { it.length >= 2 }
                    if (tag.length < 2 || (startDate == null && endDate == null && merchant == null)) null
                    else AiProposedAction.GroupTransactions(tag, startDate, endDate, merchant)
                }
                else -> null
            }
        }.take(5)
    }.getOrDefault(emptyList())
    return ParsedAiReply(cleanMarkdown = clean, actions = actions)
}
