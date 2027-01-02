package com.example.platform.drive

import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.common.api.Scope
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** One payslip: [monthKey] is the pay month (yyyy-MM); amounts null when the slip didn't show them. */
data class SalarySlip(
    val fileId: String,
    val fileName: String,
    val monthKey: String,
    val netPaise: Long?,
    val grossPaise: Long?,
    val pfPaise: Long?,
    val locked: Boolean = false
)

/** What a sync ended with: every payslip now on the phone, and how many PDFs could not be downloaded this time. */
data class SlipSync(val slips: List<SalarySlip>, val failed: Int)

/**
 * Payslip PDFs from Google Drive, including folders other accounts shared with this one
 * ("Shared with me" > Salary Slips > 2026). Read-only scope.
 */
object SalarySlips {
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private const val FOLDER = "application/vnd.google-apps.folder"

    /** Blocking. Token when Drive read access was granted before, null when the user must consent. */
    fun silentToken(context: Context): String? = runCatching {
        val r = com.google.android.gms.tasks.Tasks.await(
            com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context).authorize(authorizationRequest()),
            30, TimeUnit.SECONDS
        )
        if (r.hasResolution()) null else r.accessToken
    }.getOrNull()

    fun authorizationRequest(): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.readonly")))
        .build()

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val monthYear = Regex("""(?i)\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?\s*['’`\-_ ]?\s*(\d{4}|\d{2})\b""")

    /** "Sept'26 Asha.pdf" / "Asha Feb'26.pdf" / "Payslip March 2026.pdf" to "2026-09" etc. */
    fun monthKeyFromName(name: String): String? {
        val m = monthYear.find(name) ?: return null
        val month = months.indexOf(m.groupValues[1].lowercase().take(3)) + 1
        val y = m.groupValues[2].let { if (it.length == 2) "20$it" else it }
        return "%s-%02d".format(y, month)
    }

    private val amount = """(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d{1,2})?)"""
    private val netRx = Regex("""(?i)net\s*(?:pay(?:able)?|salary|amount|take\s*home)[^\d\n]{0,40}$amount""")
    private val grossRx = Regex("""(?i)(?:gross\s*(?:earnings|salary|pay|total)?|total\s*earnings?)[^\d\n]{0,40}$amount""")
    private val pfRx = Regex("""(?i)(?:provident\s*fund|\bepf\b|\bp\.?f\.?\b)(?:\s*contribution)?[^\d\n]{0,40}$amount""")

    private fun paise(s: String): Long? = com.example.core.util.MoneyFormatter.parsePositiveRupeesToPaise(s)

    fun parse(fileId: String, fileName: String, text: String): SalarySlip? {
        val key = monthKeyFromName(fileName) ?: monthKeyFromName(text.take(600)) ?: return null
        return SalarySlip(
            fileId, fileName, key,
            netPaise = netRx.find(text)?.groupValues?.get(1)?.let(::paise),
            grossPaise = grossRx.find(text)?.groupValues?.get(1)?.let(::paise),
            pfPaise = pfRx.find(text)?.groupValues?.get(1)?.let(::paise)
        )
    }

    /** Blocking. Every payslip PDF under folders named like "salary"/"payslip", newest month first. */
    fun fetch(context: Context, token: String, passwords: List<String>): SlipSync {
        PDFBoxResourceLoader.init(context.applicationContext)
        val roots = list(token, "mimeType='$FOLDER' and trashed=false and (name contains 'salary' or name contains 'Salary' or name contains 'payslip' or name contains 'Payslip' or name contains 'pay slip')")
        val pdfs = mutableListOf<JSONObject>()
        val queue = ArrayDeque(roots.map { it.getString("id") to 0 })
        val seen = mutableSetOf<String>()
        while (queue.isNotEmpty()) {
            val (id, depth) = queue.removeFirst()
            if (!seen.add(id)) continue
            for (f in list(token, "'$id' in parents and trashed=false")) {
                when (f.optString("mimeType")) {
                    FOLDER -> if (depth < 3) queue += f.getString("id") to depth + 1
                    "application/pdf" -> pdfs += f
                }
            }
        }
        val dir = dir(context)
        val known = cached(context).associateBy { it.fileId }
        var failed = 0
        val slips = pdfs.distinctBy { it.getString("id") }.mapNotNull { f ->
            val id = f.getString("id")
            val name = f.getString("name")
            // Already read and saved: skip the download.
            known[id]?.takeIf { !it.locked && pdfFile(context, id) != null }?.let { return@mapNotNull it }
            val bytes = runCatching { download(token, id) }.getOrNull() ?: run { failed++; return@mapNotNull known[id] } // tried again next time
            File(dir, "$id.pdf").writeBytes(bytes) // kept on the phone so slips open offline
            val text = runCatching { unlock(bytes, passwords) }.getOrNull()
            if (text == null) monthKeyFromName(name)?.let { SalarySlip(id, name, it, null, null, null, locked = true) }
            else parse(id, name, text)
        }.sortedByDescending { it.monthKey }
        File(dir, "index.json").writeText(JSONArray(slips.map { it.toJson() }).toString())
        return SlipSync(slips, failed)
    }

    private fun dir(context: Context) = File(context.filesDir, "salary_slips").apply { mkdirs() }

    /** The PDF saved by the last [fetch], or null. */
    fun pdfFile(context: Context, fileId: String): File? = File(dir(context), "$fileId.pdf").takeIf { it.exists() }

    /** Slips read last time, without touching the network. */
    fun cached(context: Context): List<SalarySlip> = runCatching {
        val arr = JSONArray(File(dir(context), "index.json").readText())
        (0 until arr.length()).map { arr.getJSONObject(it).toSlip() }
    }.getOrDefault(emptyList())

    private fun SalarySlip.toJson() = JSONObject().put("id", fileId).put("name", fileName).put("month", monthKey)
        .put("net", netPaise ?: -1).put("gross", grossPaise ?: -1).put("pf", pfPaise ?: -1).put("locked", locked)

    private fun JSONObject.toSlip() = SalarySlip(
        getString("id"), getString("name"), getString("month"),
        optLong("net", -1).takeIf { it >= 0 }, optLong("gross", -1).takeIf { it >= 0 },
        optLong("pf", -1).takeIf { it >= 0 }, optBoolean("locked")
    )

    private fun unlock(bytes: ByteArray, passwords: List<String>): String? {
        for (pw in listOf("") + passwords) {
            try {
                PDDocument.load(bytes, pw).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    return PDFTextStripper().apply { sortByPosition = true }.getText(doc)
                }
            } catch (_: InvalidPasswordException) {
            }
        }
        return null
    }

    private fun list(token: String, q: String): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        var page: String? = null
        do {
            val url = "https://www.googleapis.com/drive/v3/files?pageSize=200&supportsAllDrives=true&includeItemsFromAllDrives=true" +
                "&fields=nextPageToken,files(id,name,mimeType)&q=" + URLEncoder.encode(q, "UTF-8") +
                (page?.let { "&pageToken=$it" } ?: "")
            http.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").build()).execute().use { r ->
                check(r.isSuccessful) { "Drive list failed (${r.code})" }
                val o = JSONObject(r.body?.string().orEmpty())
                val arr = o.optJSONArray("files") ?: JSONArray()
                for (i in 0 until arr.length()) out += arr.getJSONObject(i)
                page = o.optString("nextPageToken").ifBlank { null }
            }
        } while (page != null)
        return out
    }

    private fun download(token: String, id: String): ByteArray =
        http.newCall(
            Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id?alt=media&supportsAllDrives=true")
                .header("Authorization", "Bearer $token").build()
        ).execute().use { r ->
            check(r.isSuccessful) { "Drive download failed (${r.code})" }
            r.body?.bytes() ?: error("Empty Drive download body")
        }
}
