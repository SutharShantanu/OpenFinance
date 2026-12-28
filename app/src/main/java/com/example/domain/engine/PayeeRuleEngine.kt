package com.example.domain.engine

import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Learned rule for a UPI address or normalized merchant stem.
 * User-created rules (`source = "user"`) always take precedence over AI rules (`source = "ai"`).
 */
@Serializable
data class PayeeRule(
    val key: String,
    val categoryId: String? = null,
    val tags: List<String> = emptyList(),
    val displayName: String? = null,
    val defaultType: String? = null,
    val source: String = SOURCE_USER,
    val hitCount: Int = 1,
    val lastUsedAt: Long = System.currentTimeMillis()
) {
    val isUpiRule: Boolean get() = key.startsWith(UPI_PREFIX)
    val isStemRule: Boolean get() = key.startsWith(STEM_PREFIX)
    val isUserRule: Boolean get() = source == SOURCE_USER

    fun displayKey(): String = key.removePrefix(UPI_PREFIX).removePrefix(STEM_PREFIX)

    companion object {
        const val UPI_PREFIX = "upi:"
        const val STEM_PREFIX = "stem:"
        const val SOURCE_USER = "user"
        const val SOURCE_AI = "ai"
    }
}

object PayeeRuleEngine {
    private val json = Json { ignoreUnknownKeys = true }
    private val vpaRegex = Regex("""(?i)\b([a-z0-9][a-z0-9._-]{1,}@[a-z][a-z0-9.-]{1,})\b""")
    private val genericStopWords = Regex("""(?i)^(your|you|bank|upi|transaction|txn|payment|transfer|neft|imps|rtgs|atm|pos|card)$""")
    private val upiPrefixStrip = Regex("""(?i)^upi[\s/\-_:]+(?:(?:dr|cr|p2m|p2a|p2p|pay|collect)[\s/\-_:]+)?(?:\d{4,}[\s/\-_:]+)?""")
    private val trailingCodeStrip = Regex("""(?i)(?:\s*[*#/\-]\s*[a-z0-9]*\d[a-z0-9]*|\s+\d{2,}|\s+(?:order|ord|ref|txn|inv|store|pos|id)\b.*)$""")
    private val orderDigitsStrip = Regex("""\b\d{4,}\b""")

    /** Tags about one purchase, not about the payee, so they are never carried to the next payment. */
    private val oneOffTags = setOf("warranty")

    /** UPI handles have no dot (`@okaxis`); e-mail domains do (`alerts@bank.com`). */
    fun isVpa(text: String): Boolean = text.contains('@') && '.' !in text.substringAfterLast('@')

    fun learnableTags(tags: Iterable<String>): List<String> = normalizeTags(tags).filterNot { it in oneOffTags }

    /** Payee name as the AI may see it: a UPI ID keeps only its wordy part, and a phone number gives null. */
    fun aiLabel(merchant: String): String? {
        val name = merchant.trim()
        if (!name.contains('@')) return name.ifBlank { null }
        return name.substringBefore('@').replace(Regex("""\d{4,}"""), "").trim('.', '-', '_', ' ').takeIf { p -> p.count(Char::isLetter) >= 3 }
    }

    /** Whether a payee's name or UPI ID contains [query]. Notes also hold bank names, so they aren't searched. */
    fun matchesPayee(merchant: String, notes: String, query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        return q.length >= 2 && (merchant.lowercase(Locale.ROOT).contains(q) || extractVpas(merchant, notes).any { it.contains(q) })
    }

    /**
     * Extracts UPI VPA(s) from merchant + notes. Prefers explicit `UPI ID: <vpa>` markers.
     */
    fun extractVpas(merchant: String, notes: String): List<String> {
        val explicit = Regex("""(?i)UPI\s*ID\s*:\s*([a-z0-9][a-z0-9._-]{1,}@[a-z][a-z0-9.-]{1,})""")
            .findAll("$merchant $notes")
            .map { it.groupValues[1].lowercase(Locale.ROOT) }
            .filter(::isVpa)
            .distinct()
            .toList()
        if (explicit.isNotEmpty()) return explicit
        return vpaRegex.findAll("$merchant $notes")
            .map { it.groupValues[1].lowercase(Locale.ROOT) }
            .filter(::isVpa)
            .distinct()
            .toList()
    }

    /** Returns the UPI handle suffix (e.g. `@okbizaxis`) for anonymized AI context hints. */
    fun upiHandleHint(merchant: String, notes: String): String? {
        val vpa = extractVpas(merchant, notes).firstOrNull() ?: return null
        val at = vpa.indexOf('@')
        return if (at >= 0 && at < vpa.lastIndex) vpa.substring(at) else null
    }

    /**
     * Cleans raw SMS merchant labels like `UPI-123456-SWIGGY INSTAMART 482` or `ZOMATO*ORDER912`
     * into a stable stem like `swiggy instamart` or `zomato`.
     */
    fun merchantStem(merchant: String): String? {
        var s = merchant.trim()
        if (s.isEmpty() || s.contains('@')) return null
        s = upiPrefixStrip.replace(s, "")
        s = s.replace(Regex("""\*.*$"""), " ")
        s = trailingCodeStrip.replace(s, "")
        s = orderDigitsStrip.replace(s, " ")
        s = s.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9 ]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (s.length < 3 || genericStopWords.matches(s) || Regex("""\bbank\b|^transaction$""").containsMatchIn(s)) {
            return null
        }
        return s
    }

    fun rawMerchantKey(merchant: String): String? {
        val k = merchant.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9 ]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (k.length < 3 || Regex("""\bbank\b|^upi\b|^transaction$""").containsMatchIn(k)) return null
        return k
    }

    /**
     * Returns lookup keys in strict priority order:
     * 1. Exact UPI VPA (`upi:name@bank`)
     * 2. Normalized merchant stem (`stem:swiggy instamart`)
     * 3. Exact raw merchant key (`swiggy instamart 482`)
     */
    fun keysFor(merchant: String, notes: String): List<String> = buildList {
        extractVpas(merchant, notes).forEach { add("${PayeeRule.UPI_PREFIX}$it") }
        merchantStem(merchant)?.let { stem ->
            val key = "${PayeeRule.STEM_PREFIX}$stem"
            if (key !in this) add(key)
        }
        rawMerchantKey(merchant)?.let { raw ->
            if (raw !in this) add(raw)
        }
    }

    /**
     * Rules for a transaction, best first: the user's own rules before AI ones, then UPI ID,
     * merchant stem and raw name.
     */
    fun rulesFor(merchant: String, notes: String, rules: Map<String, PayeeRule>): List<PayeeRule> =
        keysFor(merchant, notes).mapNotNull { rules[it] }.sortedBy { !it.isUserRule }

    /** True when the merchant name looks like a raw UPI handle or coded SMS string safe to prettify. */
    fun looksRawMerchantName(merchant: String): Boolean {
        val m = merchant.trim()
        if (m.contains('@')) return true
        if (Regex("""(?i)^upi[\s/\-_:]+""").containsMatchIn(m)) return true
        val digits = m.count { it.isDigit() }
        return digits >= 4 && digits * 2 >= m.length
    }

    fun normalizeTags(tags: Iterable<String>): List<String> = tags
        .map { it.trim().removePrefix("#").replace(Regex("""\s+"""), "-").lowercase(Locale.ROOT) }
        .filter { it.length >= 2 }
        .distinct()
        .take(8)

    fun mergeTagsCsv(existingCsv: String, newTags: Iterable<String>): String {
        val existing = existingCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val seen = existing.map { it.lowercase(Locale.ROOT) }.toMutableSet()
        val merged = existing.toMutableList()
        normalizeTags(newTags).forEach { tag ->
            if (seen.add(tag.lowercase(Locale.ROOT))) {
                merged += tag
            }
        }
        return merged.joinToString(",")
    }

    fun mergeRule(existing: PayeeRule?, incoming: PayeeRule): PayeeRule {
        if (existing == null) return incoming.copy(tags = normalizeTags(incoming.tags))
        // Never let an AI rule overwrite a user rule.
        if (existing.isUserRule && !incoming.isUserRule) return existing
        val mergedTags = if (incoming.tags.isNotEmpty()) normalizeTags(incoming.tags) else existing.tags
        return existing.copy(
            categoryId = incoming.categoryId ?: existing.categoryId,
            tags = mergedTags,
            displayName = incoming.displayName?.takeIf { it.isNotBlank() } ?: existing.displayName,
            defaultType = incoming.defaultType ?: existing.defaultType,
            source = if (incoming.isUserRule) PayeeRule.SOURCE_USER else existing.source,
            hitCount = existing.hitCount + 1,
            lastUsedAt = maxOf(existing.lastUsedAt, incoming.lastUsedAt)
        )
    }

    fun encodeRules(rules: Map<String, PayeeRule>): String = json.encodeToString(rules.values.toList())

    fun decodeRules(raw: String, legacyMap: Map<String, String> = emptyMap()): Map<String, PayeeRule> {
        val result = mutableMapOf<String, PayeeRule>()
        legacyMap.forEach { (k, catId) ->
            if (k.isNotBlank() && catId.isNotBlank()) {
                result[k] = PayeeRule(
                    key = k,
                    categoryId = catId,
                    source = PayeeRule.SOURCE_USER,
                    hitCount = 1,
                    lastUsedAt = 0L
                )
            }
        }
        if (raw.isNotBlank()) {
            runCatching { json.decodeFromString<List<PayeeRule>>(raw) }
                .getOrDefault(emptyList())
                .forEach { r ->
                    if (r.key.isNotBlank()) result[r.key] = r
                }
        }
        return result
    }
}
