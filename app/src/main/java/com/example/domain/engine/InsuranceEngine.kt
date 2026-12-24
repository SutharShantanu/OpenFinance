package com.example.domain.engine

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class InsurancePolicyType(val label: String) {
    HEALTH("Health"),
    TOP_UP("Super Top-up"),
    TERM_LIFE("Term Life"),
    MOTOR("Motor"),
    OTHER("Other")
}

@Serializable
data class InsurancePolicy(
    val id: String = UUID.randomUUID().toString(),
    val type: InsurancePolicyType = InsurancePolicyType.HEALTH,
    val insurerName: String,
    val policyName: String,
    val policyNumber: String = "",
    val sumInsuredPaise: Long = 0L,
    val annualPremiumPaise: Long = 0L,
    val renewalDateMillis: Long? = null,
    val tpaHelpline: String = "",
    val coveredMembers: String = "",
    val exclusions: String = "",
    val notes: String = ""
) {
    fun maskedPolicyNumber(): String {
        val clean = policyNumber.trim()
        if (clean.length <= 4) return clean
        return "••" + clean.takeLast(4)
    }
}

object InsuranceEngine {
    private val json = Json { ignoreUnknownKeys = true }

    private val KNOWN_INSURERS = listOf(
        "Star Health",
        "HDFC ERGO",
        "ICICI Lombard",
        "Niva Bupa",
        "Care Health",
        "Bajaj Allianz",
        "Tata AIG",
        "Acko",
        "Digit",
        "New India Assurance",
        "United India",
        "National Insurance",
        "Oriental Insurance",
        "ManipalCigna",
        "Aditya Birla Health",
        "Reliance General",
        "SBI General",
        "Max Life",
        "HDFC Life",
        "ICICI Prudential",
        "LIC"
    )

    private val DATE_FORMATS = listOf(
        "dd/MM/yyyy", "dd-MM-yyyy", "dd/MM/yy", "dd-MM-yy",
        "dd MMM yyyy", "dd-MMM-yyyy", "dd MMMM yyyy", "d MMM yyyy"
    )

    fun decodePolicies(raw: String): List<InsurancePolicy> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<InsurancePolicy>>(raw) }
            .getOrDefault(emptyList())
            .sortedWith(compareBy<InsurancePolicy> { it.renewalDateMillis ?: Long.MAX_VALUE }.thenBy { it.insurerName })
    }

    fun encodePolicies(policies: List<InsurancePolicy>): String = json.encodeToString(policies)

    fun totalHealthCoverPaise(policies: List<InsurancePolicy>): Long = policies
        .filter { it.type == InsurancePolicyType.HEALTH || it.type == InsurancePolicyType.TOP_UP }
        .sumOf { it.sumInsuredPaise.coerceAtLeast(0L) }

    fun totalCoverPaise(policies: List<InsurancePolicy>): Long =
        policies.sumOf { it.sumInsuredPaise.coerceAtLeast(0L) }

    fun totalAnnualPremiumPaise(policies: List<InsurancePolicy>): Long =
        policies.sumOf { it.annualPremiumPaise.coerceAtLeast(0L) }

    fun upcomingRenewals(policies: List<InsurancePolicy>, nowMillis: Long, withinDays: Int = 30): List<Pair<InsurancePolicy, Int>> {
        val dayMs = 86_400_000L
        return policies.mapNotNull { policy ->
            val renewal = policy.renewalDateMillis ?: return@mapNotNull null
            val daysLeft = ((renewal - nowMillis) / dayMs).toInt()
            if (daysLeft in 0..withinDays) policy to daysLeft else null
        }.sortedBy { it.second }
    }

    /**
     * Best-effort on-device extraction from a policy schedule PDF text layer.
     * Always returns an editable draft so the user can review before saving.
     */
    fun parsePolicyFromPdfText(text: String, fileName: String = "Policy.pdf"): InsurancePolicy {
        val normalized = text.replace('\u00a0', ' ').replace(Regex("[ \t]+"), " ")
        val lower = normalized.lowercase(Locale.ROOT)

        val insurer = KNOWN_INSURERS.firstOrNull { lower.contains(it.lowercase(Locale.ROOT)) }
            ?: fileName.removeSuffix(".pdf").removeSuffix(".PDF").replace('_', ' ').take(32).ifBlank { "Insurance Provider" }

        val type = when {
            lower.contains("super top") || lower.contains("top-up") || lower.contains("top up") -> InsurancePolicyType.TOP_UP
            lower.contains("term life") || lower.contains("life insurance") || lower.contains("sum assured") -> InsurancePolicyType.TERM_LIFE
            lower.contains("motor") || lower.contains("vehicle") || lower.contains("two wheeler") || lower.contains("car insurance") -> InsurancePolicyType.MOTOR
            lower.contains("health") || lower.contains("mediclaim") || lower.contains("hospitaliz") || lower.contains("tpa") -> InsurancePolicyType.HEALTH
            else -> InsurancePolicyType.OTHER
        }

        val policyNumber = Regex(
            """(?i)policy\s*(?:no\.?|number|#)\s*[:\-]?\s*([A-Z0-9][A-Z0-9/\-]{4,28})"""
        ).find(normalized)?.groupValues?.getOrNull(1)?.trim().orEmpty()

        val sumInsuredPaise = extractAmountPaise(
            normalized,
            listOf(
                """(?i)(?:sum\s*insured|sum\s*assured|cover(?:age)?\s*amount|base\s*cover)[^0-9₹]{0,24}(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.\d{1,2})?)(\s*(?:lakh|lac|cr|crore)s?)?"""
            )
        )

        val annualPremiumPaise = extractAmountPaise(
            normalized,
            listOf(
                """(?i)(?:total\s*premium|gross\s*premium|annual\s*premium|net\s*payable|premium\s*paid)[^0-9₹]{0,24}(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.\d{1,2})?)(\s*(?:lakh|lac|cr|crore)s?)?"""
            )
        )

        val renewalDateMillis = extractRenewalDate(normalized)

        val helpline = Regex("""(?<!\d)(1800[\-\s]?\d{3}[\-\s]?\d{3,4}|1860[\-\s]?\d{3}[\-\s]?\d{3,4})(?!\d)""")
            .find(normalized)?.value?.replace(Regex("\\s+"), "").orEmpty()

        val policyName = when (type) {
            InsurancePolicyType.HEALTH -> "$insurer Health Cover"
            InsurancePolicyType.TOP_UP -> "$insurer Super Top-up"
            InsurancePolicyType.TERM_LIFE -> "$insurer Term Plan"
            InsurancePolicyType.MOTOR -> "$insurer Motor Policy"
            InsurancePolicyType.OTHER -> "$insurer Policy"
        }

        val exclusions = extractExclusionsSnippet(normalized)

        return InsurancePolicy(
            type = type,
            insurerName = insurer,
            policyName = policyName,
            policyNumber = policyNumber,
            sumInsuredPaise = sumInsuredPaise,
            annualPremiumPaise = annualPremiumPaise,
            renewalDateMillis = renewalDateMillis,
            tpaHelpline = helpline,
            exclusions = exclusions
        )
    }

    private fun extractAmountPaise(text: String, patterns: List<String>): Long {
        for (p in patterns) {
            val match = Regex(p).find(text) ?: continue
            val rawNum = match.groupValues.getOrNull(1)?.replace(",", "")?.toDoubleOrNull() ?: continue
            val suffix = match.groupValues.getOrNull(2)?.lowercase(Locale.ROOT).orEmpty()
            val rupees = when {
                suffix.contains("cr") -> rawNum * 10_000_000.0
                suffix.contains("lac") || suffix.contains("lakh") -> rawNum * 100_000.0
                else -> rawNum
            }
            if (rupees > 0) return (rupees * 100.0).toLong()
        }
        return 0L
    }

    private fun extractRenewalDate(text: String): Long? {
        val dateToken = """(\d{1,2}[/\-](?:\d{1,2}|[A-Za-z]{3})[/\-]\d{2,4}|\d{1,2}\s+[A-Za-z]{3,9}\s+\d{4})"""
        val labeled = Regex("""(?i)(?:policy\s*end(?:\s*date)?|expiry(?:\s*date)?|expires?\s*on|valid\s*(?:upto|till|to)|renewal(?:\s*date)?|to\s*date)\s*[:\-]?\s*$dateToken""")
            .find(text)?.groupValues?.getOrNull(1)
        if (labeled != null) {
            parseDate(labeled)?.let { return it }
        }
        return null
    }

    private fun parseDate(raw: String): Long? {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        for (fmt in DATE_FORMATS) {
            runCatching {
                val parser = SimpleDateFormat(fmt, Locale.ENGLISH).apply { isLenient = false }
                parser.parse(cleaned)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun extractExclusionsSnippet(text: String): String {
        val hit = Regex("""(?i)(?:waiting\s*period|key\s*exclusions?|exclusions?)\s*[:\-]?\s*([^\n]{12,180})""")
            .find(text)?.groupValues?.getOrNull(1)?.trim()
        return hit?.take(160).orEmpty()
    }
}
