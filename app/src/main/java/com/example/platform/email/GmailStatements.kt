package com.example.platform.email

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.core.security.KeystoreCryptoManager
import com.example.domain.engine.SmsMessage
import com.example.domain.engine.StatementTextParser
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

internal interface StatementCacheCipher {
    fun encrypt(plainBytes: ByteArray): ByteArray
    fun decrypt(cipherBytes: ByteArray): ByteArray?
}

data class StatementFetchResult(
    val found: Int,
    val parsed: Int,
    val locked: Int,
    val unreadable: Int,
    /** SMS-header codes (e.g. "SBICRD") of banks whose PDFs no candidate password opened. */
    val lockedBanks: Set<String>,
    val seenBanks: Set<String>
)

/** One credit-card statement summary cached locally from Gmail (or built from the live card bill). */
data class CachedCardStatement(
    val id: String,
    val last4: String,
    val statementDateMillis: Long,
    val totalDuePaise: Long,
    val minDuePaise: Long?,
    val dueDateMillis: Long?,
    val creditLimitPaise: Long?,
    val emis: com.example.domain.engine.StatementEmis? = null,
    val sourceLabel: String = "E-mailed statement"
)

/**
 * Pulls credit-card statement PDFs from Gmail (read-only scope), unlocks them on-device with
 * name/DOB/card based passwords and stores each extracted summary Keystore-encrypted on disk.
 * Nothing leaves the phone except the Gmail API calls themselves.
 */
object GmailStatements {
    private const val TAG = "OpenFinance"
    private const val API = "https://gmail.googleapis.com/gmail/v1/users/me"
    private const val LEGACY_CACHE = "email_statements_v7.json"
    private const val LEGACY_EMI_CACHE = "card_emis_v3.json"
    internal const val CACHE_ENC = "email_statements_v9.enc" // Keystore AES-GCM encrypted
    internal const val EMI_CACHE_ENC = "card_emis_v5.enc" // Keystore AES-GCM encrypted
    private const val CARD_ALERTS_CACHE_ENC = "email_card_alerts_v1.enc"
    private const val CARD_ALERTS_QUERY =
        "(from:alerts OR from:credit_cards OR from:hdfcbank OR from:icici OR from:sbicard OR from:axisbank OR from:kotak) " +
            "(spent OR debited OR transaction OR purchase OR \"alert\" OR \"used at\") -subject:statement -has:attachment newer_than:7d"
    private const val PREV_CACHE_ENC = "email_statements_v8.enc"
    private const val PREV_EMI_CACHE_ENC = "card_emis_v4.enc"

    private val keystoreCipher = object : StatementCacheCipher {
        override fun encrypt(plainBytes: ByteArray): ByteArray = KeystoreCryptoManager.encryptBytes(plainBytes)
        override fun decrypt(cipherBytes: ByteArray): ByteArray? = KeystoreCryptoManager.decryptBytes(cipherBytes)
    }

    // Match standard statement PDF subjects across banks, plus ICICI's exact credit-card sender
    // with has:attachment in case Gmail doesn't match filename:pdf or the subject lacks "statement".
    private const val QUERY =
        "((subject:statement OR subject:e-statement OR subject:estatement OR subject:smartstatement " +
            "OR (subject:bill (from:icici OR from:hdfc OR from:sbicard OR from:axis OR from:kotak))) filename:pdf " +
            "OR (from:credit_cards@icici.bank.in has:attachment)) newer_than:100d"

    private val scope = Scope("https://www.googleapis.com/auth/gmail.readonly")

    fun authorizationRequest(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(scope)).build()

    /** Blocking. Token when access is already granted, null when the user must (re)consent in the UI. */
    fun silentToken(context: Context): String? {
        val result: AuthorizationResult = Tasks.await(
            Identity.getAuthorizationClient(context).authorize(authorizationRequest()), 30, TimeUnit.SECONDS
        )
        return if (result.hasResolution()) null else result.accessToken
    }

    /** Blocking. Revokes the grant and forgets cached statements. */
    fun disconnect(context: Context) {
        runCatching { silentToken(context) }.getOrNull()?.let { token ->
            runCatching {
                http.newCall(
                    Request.Builder().url("https://oauth2.googleapis.com/revoke")
                        .post(FormBody.Builder().add("token", token).build()).build()
                ).execute().close()
            }
        }
        clearCache(context)
    }

    /** Forgets statements already read. New ones are read again if Gmail stays connected. */
    fun clearCache(context: Context) {
        File(context.filesDir, CACHE_ENC).delete()
        File(context.filesDir, EMI_CACHE_ENC).delete()
        File(context.filesDir, CARD_ALERTS_CACHE_ENC).delete()
        File(context.filesDir, PREV_CACHE_ENC).delete()
        File(context.filesDir, PREV_EMI_CACHE_ENC).delete()
        File(context.filesDir, LEGACY_CACHE).delete()
        File(context.filesDir, LEGACY_EMI_CACHE).delete()
        File(context.filesDir, "debug_statements").deleteRecursively()
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Cached statements as messages; merged into every SMS sync. */
    fun cachedMessages(context: Context): List<SmsMessage> = loadCache(context).values.toList()

    /** EMI plans still running on each card, from the cached statements. */
    fun cardEmis(context: Context): List<com.example.domain.engine.CardEmi> =
        com.example.domain.engine.CardEmiParser.active(loadEmis(context).values.toList())

    private val cachedCardRegex = Regex(
        """^Credit Card XX(\d{4}) Statement(?: dated (\d{2}/\d{2}/\d{4}))?\. Total Amt Due Rs ([0-9][0-9,]*(?:\.[0-9]+)?)(?:; Min Amt Due Rs ([0-9][0-9,]*(?:\.[0-9]+)?))?(?:; Payable by (\d{2}/\d{2}/\d{4}))?(?:\. Credit limit set to Rs ([0-9][0-9,]*(?:\.[0-9]+)?))?"""
    )

    private fun parseDdMmYyyy(token: String?): Long? {
        if (token.isNullOrBlank()) return null
        val parts = token.split("/")
        if (parts.size != 3) return null
        val d = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val y = parts[2].toIntOrNull() ?: return null
        return java.util.Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d, 12, 0, 0)
        }.timeInMillis
    }

    internal fun parseCachedCardStatement(
        id: String,
        sms: SmsMessage,
        emis: com.example.domain.engine.StatementEmis? = null
    ): CachedCardStatement? {
        val m = cachedCardRegex.find(sms.body) ?: return null
        val total = com.example.core.util.MoneyFormatter.parseNonNegativeRupeesToPaise(m.groupValues[3]) ?: return null
        val min = m.groupValues[4].takeIf { it.isNotBlank() }?.let(com.example.core.util.MoneyFormatter::parseNonNegativeRupeesToPaise)
        val stmtMillis = parseDdMmYyyy(m.groupValues[2]) ?: sms.timestampMillis
        val dueMillis = parseDdMmYyyy(m.groupValues[5])
        val limit = m.groupValues[6].takeIf { it.isNotBlank() }?.let(com.example.core.util.MoneyFormatter::parseNonNegativeRupeesToPaise)
        return CachedCardStatement(
            id = id,
            last4 = m.groupValues[1],
            statementDateMillis = stmtMillis,
            totalDuePaise = total,
            minDuePaise = min,
            dueDateMillis = dueMillis,
            creditLimitPaise = limit,
            emis = emis,
            sourceLabel = "E-mailed statement"
        )
    }

    /** All cached credit-card statements for [last4], sorted newest statement first. */
    fun cardStatements(context: Context, last4: String): List<CachedCardStatement> {
        if (last4.isBlank()) return emptyList()
        val cache = loadCache(context)
        val emis = loadEmis(context)
        return cache.entries.mapNotNull { (id, sms) ->
            parseCachedCardStatement(id, sms, emis[id])?.takeIf { it.last4.endsWith(last4.takeLast(4)) }
        }.sortedByDescending { it.statementDateMillis }
    }

    /** Blocking network + PDF work; call from Dispatchers.IO. */
    fun fetch(
        context: Context,
        token: String,
        name: String,
        dob: String,
        cardLast4s: Collection<String>,
        accountLast4s: Collection<String> = emptyList(),
        bankTemplates: Map<String, List<String>> = emptyMap()
    ): StatementFetchResult {
        PDFBoxResourceLoader.init(context.applicationContext)
        val cache = loadCache(context).toMutableMap()
        val emis = loadEmis(context).toMutableMap()
        val candidates = StatementTextParser.passwordCandidates(name, dob, cardLast4s)
        // Older debug builds kept unlocked statement text on disk; it holds personal data, so drop it.
        File(context.filesDir, "debug_statements").deleteRecursively()
        var found = 0
        var parsed = 0
        var locked = 0
        var unreadable = 0
        val lockedBanks = mutableSetOf<String>()
        val seenBanks = mutableSetOf<String>()
        val digits = (cardLast4s + accountLast4s).filter { it.isNotBlank() }.distinct().ifEmpty { listOf("") }

        val list = get(token, "$API/messages?maxResults=60&q=" + URLEncoder.encode(QUERY, "UTF-8"))
        val ids = list.optJSONArray("messages") ?: JSONArray()
        Log.i(TAG, "Gmail statement query returned ${ids.length()} message(s)")
        for (i in 0 until ids.length()) {
            val id = ids.getJSONObject(i).getString("id")
            if (id in cache) {
                found++; parsed++
                cache[id]?.let { m -> m.sender.split("-").getOrNull(1)?.let(seenBanks::add) }
                continue
            }
            val msg = get(token, "$API/messages/$id?format=full")
            val received = msg.optString("internalDate").toLongOrNull() ?: continue
            val from = header(msg, "From")
            val subject = header(msg, "Subject")
            val bankCode = StatementTextParser.headerForSender(from)?.split("-")?.get(1)
            if (bankCode == null) { // not a card issuer we know
                Log.i(TAG, "Statement $id skipped: sender ${from.substringAfter('@').substringBefore('>')}")
                continue
            }
            seenBanks += bankCode
            val custom = bankTemplates[bankCode].orEmpty().flatMap { tpl -> digits.map { StatementTextParser.resolveTemplate(tpl, name, dob, it) } }
            val tries = (custom + candidates).distinct()
            found++

            var outcome = "no pdf"
            for ((filename, attachmentId) in pdfParts(msg.optJSONObject("payload"))) {
                val data = get(token, "$API/messages/$id/attachments/$attachmentId").optString("data")
                val bytes = Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                val text = unlock(bytes, tries)
                if (text == null) { outcome = "locked"; continue }
                StatementTextParser.parse(text)?.let { st ->
                    emis[id] = com.example.domain.engine.StatementEmis(
                        st.last4, received, com.example.domain.engine.CardEmiParser.parse(text), com.example.domain.engine.CardEmiParser.purchases(text)
                    )
                }
                val parsedCard = StatementTextParser.parse(text)
                val isCardEmail = StatementTextParser.isCreditCardStatement(from, subject, text)
                val parsedAccount = if (parsedCard == null && !isCardEmail) StatementTextParser.parseAccount(text) else null
                val sms = parsedCard?.let { StatementTextParser.toSms(it, from, received) }
                    ?: parsedAccount?.let { StatementTextParser.toSms(it, from) }
                if (sms == null) {
                    val diag = StatementTextParser.diagnose(text)
                    Log.i(TAG, "Statement $id PDF unreadable: file=$filename chars=${text.length} isCard=$isCardEmail $diag")
                    outcome = "unreadable"
                    continue
                }
                cache[id] = sms
                outcome = "ok"
                break
            }
            when (outcome) {
                "ok" -> parsed++
                "locked" -> { locked++; lockedBanks += bankCode }
                else -> unreadable++
            }
            Log.i(TAG, "Statement $id from ${from.substringAfter('@').substringBefore('>')}: $outcome")
        }
        saveCache(context, cache)
        saveEmis(context, emis.filterKeys { it in cache })
        File(context.filesDir, PREV_CACHE_ENC).delete()
        File(context.filesDir, PREV_EMI_CACHE_ENC).delete()
        Log.i(TAG, "Gmail statement sync done: found=$found parsed=$parsed locked=$locked unreadable=$unreadable")
        return StatementFetchResult(found, parsed, locked, unreadable, lockedBanks, seenBanks)
    }

    private class DeduplicatingTextStripper : PDFTextStripper() {
        private data class SeenGlyph(val x: Float, val y: Float)
        private val seenByChar = HashMap<String, MutableList<SeenGlyph>>(64)

        init {
            sortByPosition = true
        }

        override fun startPage(page: com.tom_roush.pdfbox.pdmodel.PDPage?) {
            seenByChar.clear()
            super.startPage(page)
        }

        override fun processTextPosition(tp: com.tom_roush.pdfbox.text.TextPosition) {
            val ch = tp.unicode
            if (ch.isNotEmpty() && !ch.isBlank()) {
                val x = tp.xDirAdj
                val y = tp.yDirAdj
                val w = tp.widthDirAdj
                val h = tp.heightDir
                val xTol = maxOf(w * 0.45f, 0.9f)
                val yTol = maxOf(h * 0.45f, 0.9f)
                val boldXMax = maxOf(w * 2.0f, 5.0f)
                // Drop faux-bold duplicate glyphs: either directly overlapping, or a second pass slightly
                // shifted off-baseline (e.g. ICICI layers VartaSet1_Bold,Bold over another weight at dy≈0.36pt, dx≈3.5–3.9pt).
                val list = seenByChar.getOrPut(ch) { ArrayList(16) }
                for (i in list.lastIndex downTo 0) {
                    val prev = list[i]
                    val dx = kotlin.math.abs(prev.x - x)
                    val dy = kotlin.math.abs(prev.y - y)
                    val isExactOverlap = dx < xTol && dy < yTol
                    val isShiftedBoldPass = dy in 0.02f..1.0f && dx < boldXMax
                    if (isExactOverlap || isShiftedBoldPass) {
                        return
                    }
                }
                list.add(SeenGlyph(x, y))
            }
            super.processTextPosition(tp)
        }
    }

    private fun unlock(bytes: ByteArray, candidates: List<String>): String? {
        for (pw in candidates) {
            try {
                PDDocument.load(bytes, pw).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    return DeduplicatingTextStripper().getText(doc)
                }
            } catch (_: InvalidPasswordException) {
                // try next candidate
            } catch (e: Exception) {
                Log.w(TAG, "PDF read failed", e)
                return null
            }
        }
        return null
    }

    private fun pdfParts(part: JSONObject?): List<Pair<String, String>> {
        if (part == null) return emptyList()
        val out = mutableListOf<Pair<String, String>>()
        val filename = part.optString("filename")
        val mimeType = part.optString("mimeType")
        val attId = part.optJSONObject("body")?.optString("attachmentId").orEmpty()
        if ((filename.endsWith(".pdf", ignoreCase = true) || mimeType.equals("application/pdf", ignoreCase = true)) && attId.isNotEmpty()) {
            out += filename to attId
        }
        part.optJSONArray("parts")?.let { arr -> for (i in 0 until arr.length()) out += pdfParts(arr.getJSONObject(i)) }
        return out
    }

    private fun header(msg: JSONObject, name: String): String {
        val headers = msg.optJSONObject("payload")?.optJSONArray("headers") ?: return ""
        for (i in 0 until headers.length()) {
            val h = headers.getJSONObject(i)
            if (h.optString("name").equals(name, ignoreCase = true)) return h.optString("value")
        }
        return ""
    }

    private fun get(token: String, url: String): JSONObject {
        http.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").build()).execute().use { r ->
            if (r.code == 401) throw GmailAuthException()
            if (!r.isSuccessful) throw IllegalStateException("Gmail API ${r.code}")
            return JSONObject(r.body?.string().orEmpty())
        }
    }

    internal fun loadCache(context: Context, cipher: StatementCacheCipher = keystoreCipher): Map<String, SmsMessage> {
        val raw = readEncryptedCacheText(context, CACHE_ENC, LEGACY_CACHE, cipher) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).associate { i ->
                val o = arr.getJSONObject(i)
                o.getString("id") to SmsMessage(o.getString("a"), o.getString("b"), o.getLong("d"))
            }
        }.getOrDefault(emptyMap())
    }

    internal fun loadEmis(context: Context, cipher: StatementCacheCipher = keystoreCipher): Map<String, com.example.domain.engine.StatementEmis> = runCatching {
        val raw = readEncryptedCacheText(context, EMI_CACHE_ENC, LEGACY_EMI_CACHE, cipher) ?: return emptyMap()
        val o = JSONObject(raw)
        o.keys().asSequence().associateWith { id ->
            val e = o.getJSONObject(id)
            val plans = e.getJSONArray("plans").let { a ->
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { p ->
                        com.example.domain.engine.CardEmiPlan(
                            p.getString("product"), p.getInt("tenure"), p.getString("booked"), p.getInt("pending"),
                            p.getLong("emi"), p.getLong("outstanding"), p.optLong("principal", -1).takeIf { it >= 0 },
                            p.optInt("day", 0).takeIf { it > 0 },
                            p.optLong("billedPrincipal", -1).takeIf { it >= 0 }
                        )
                    }
                }
            }
            val buys = e.getJSONArray("purchases").let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { com.example.domain.engine.EmiPurchase(it.getString("name"), it.getLong("amount")) } }
            }
            com.example.domain.engine.StatementEmis(e.getString("last4"), e.getLong("millis"), plans, buys)
        }
    }.getOrDefault(emptyMap())

    internal fun saveEmis(
        context: Context,
        emis: Map<String, com.example.domain.engine.StatementEmis>,
        cipher: StatementCacheCipher = keystoreCipher
    ) {
        val o = JSONObject()
        emis.forEach { (id, e) ->
            o.put(id, JSONObject()
                .put("last4", e.last4).put("millis", e.millis)
                .put("plans", JSONArray().apply {
                    e.plans.forEach { p ->
                        put(JSONObject().put("product", p.product).put("tenure", p.tenure).put("booked", p.bookedMonthKey)
                            .put("pending", p.pending).put("emi", p.emiPaise).put("outstanding", p.outstandingPaise)
                            .apply { p.principalPaise?.let { put("principal", it) }; p.bookedDay?.let { put("day", it) }; p.billedPrincipalPaise?.let { put("billedPrincipal", it) } })
                    }
                })
                .put("purchases", JSONArray().apply { e.purchases.forEach { put(JSONObject().put("name", it.name).put("amount", it.amountPaise)) } }))
        }
        writeEncryptedCacheText(context, EMI_CACHE_ENC, LEGACY_EMI_CACHE, o.toString(), cipher)
    }

    internal fun saveCache(
        context: Context,
        cache: Map<String, SmsMessage>,
        cipher: StatementCacheCipher = keystoreCipher
    ) {
        val arr = JSONArray()
        cache.forEach { (id, m) -> arr.put(JSONObject().put("id", id).put("a", m.sender).put("b", m.body).put("d", m.timestampMillis)) }
        writeEncryptedCacheText(context, CACHE_ENC, LEGACY_CACHE, arr.toString(), cipher)
    }

    /** Cached card-spend alert emails as messages; merged into SMS sync when enabled. */
    fun cachedCardAlerts(context: Context): List<SmsMessage> =
        loadEncryptedSmsMap(context, CARD_ALERTS_CACHE_ENC, keystoreCipher).values.toList()

    /**
     * Fetches recent credit-card transaction alert emails (no PDFs/statements) as synthetic SMS messages.
     * Blocking network work; call from Dispatchers.IO.
     */
    fun fetchCardAlertMessages(context: Context, token: String): Int {
        val cache = loadEncryptedSmsMap(context, CARD_ALERTS_CACHE_ENC, keystoreCipher).toMutableMap()
        val list = get(token, "$API/messages?maxResults=30&q=" + URLEncoder.encode(CARD_ALERTS_QUERY, "UTF-8"))
        val ids = list.optJSONArray("messages") ?: JSONArray()
        var added = 0
        for (i in 0 until ids.length()) {
            val id = ids.getJSONObject(i).getString("id")
            if (id in cache) continue
            val msg = get(token, "$API/messages/$id?format=full")
            val from = header(msg, "From")
            val sender = StatementTextParser.headerForSender(from) ?: continue
            val received = msg.optString("internalDate").toLongOrNull() ?: continue
            val body = extractPlainBody(msg.optJSONObject("payload"))
                .replace(Regex("""\s+"""), " ")
                .trim()
                .take(800)
            if (body.isBlank()) continue
            val looksLikeCardAlert = Regex("""(?i)\b(?:card|credit)\b""").containsMatchIn(body) &&
                Regex("""(?i)\b(?:rs\.?|inr|₹)\s*[0-9]""").containsMatchIn(body) &&
                Regex("""(?i)\b(?:spent|debited|used|transaction|purchase|charged)\b""").containsMatchIn(body)
            if (!looksLikeCardAlert) continue
            cache[id] = SmsMessage(sender, body, received)
            added++
        }
        // Keep only the latest 100 email alerts so the cache stays tiny.
        val trimmed = cache.entries.sortedByDescending { it.value.timestampMillis }.take(100).associate { it.key to it.value }
        saveEncryptedSmsMap(context, CARD_ALERTS_CACHE_ENC, trimmed, keystoreCipher)
        Log.i(TAG, "Gmail card alerts sync done: added=$added total=${trimmed.size}")
        return added
    }

    /** Drops email alerts matching an existing SMS with the same amount & card last 4 within ±10 minutes. */
    internal fun deduplicateCardAlerts(emailAlerts: List<SmsMessage>, existingSms: List<SmsMessage>): List<SmsMessage> {
        if (emailAlerts.isEmpty() || existingSms.isEmpty()) return emailAlerts
        val amtRe = Regex("""(?i)(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
        val last4Re = Regex("""(?i)(?:xx+|ending\s*(?:in)?\s*|card\s*(?:no\.?)?\s*[\dxX*]*?)([0-9]{4})\b""")
        fun sig(m: SmsMessage): Pair<String, String>? {
            val a = amtRe.find(m.body)?.groupValues?.get(1)?.replace(",", "") ?: return null
            val normA = a.toDoubleOrNull()?.let { "%.2f".format(java.util.Locale.US, it) } ?: return null
            val d = last4Re.find(m.body)?.groupValues?.get(1) ?: return null
            return normA to d
        }
        val existingSigs = existingSms.mapNotNull { m -> sig(m)?.let { it to m.timestampMillis } }
        return emailAlerts.filter { em ->
            val es = sig(em) ?: return@filter true
            existingSigs.none { (s, ts) -> s == es && kotlin.math.abs(ts - em.timestampMillis) <= 10 * 60_000L }
        }
    }

    private fun extractPlainBody(part: JSONObject?): String {
        if (part == null) return ""
        val mime = part.optString("mimeType")
        val data = part.optJSONObject("body")?.optString("data").orEmpty()
        if (mime.equals("text/plain", ignoreCase = true) && data.isNotEmpty()) {
            return runCatching { String(Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8) }.getOrDefault("")
        }
        val parts = part.optJSONArray("parts")
        if (parts != null) {
            val plain = (0 until parts.length()).map { extractPlainBody(parts.getJSONObject(it)) }.firstOrNull { it.isNotBlank() }
            if (!plain.isNullOrBlank()) return plain
        }
        if (mime.equals("text/html", ignoreCase = true) && data.isNotEmpty()) {
            val html = runCatching { String(Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8) }.getOrDefault("")
            return html.replace(Regex("""(?is)<style.*?</style>|<script.*?</script>"""), " ")
                .replace(Regex("""<[^>]+>"""), " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
        }
        return ""
    }

    private fun loadEncryptedSmsMap(context: Context, encName: String, cipher: StatementCacheCipher): Map<String, SmsMessage> {
        val raw = readEncryptedCacheText(context, encName, encName + ".none", cipher) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).associate { i ->
                val o = arr.getJSONObject(i)
                o.getString("id") to SmsMessage(o.getString("a"), o.getString("b"), o.getLong("d"))
            }
        }.getOrDefault(emptyMap())
    }

    private fun saveEncryptedSmsMap(context: Context, encName: String, map: Map<String, SmsMessage>, cipher: StatementCacheCipher) {
        val arr = JSONArray()
        map.forEach { (id, m) -> arr.put(JSONObject().put("id", id).put("a", m.sender).put("b", m.body).put("d", m.timestampMillis)) }
        writeEncryptedCacheText(context, encName, encName + ".none", arr.toString(), cipher)
    }

    private fun readEncryptedCacheText(
        context: Context,
        encName: String,
        legacyName: String,
        cipher: StatementCacheCipher
    ): String? {
        val encFile = File(context.filesDir, encName)
        val legacyFile = File(context.filesDir, legacyName)
        if (encFile.exists()) {
            val decrypted = runCatching { cipher.decrypt(encFile.readBytes()) }.getOrNull() ?: return null
            if (legacyFile.exists()) legacyFile.delete()
            return String(decrypted, Charsets.UTF_8)
        }
        if (legacyFile.exists()) {
            val plain = runCatching { legacyFile.readText() }.getOrNull() ?: return null
            runCatching { writeEncryptedCacheText(context, encName, legacyName, plain, cipher) }
            return plain
        }
        return null
    }

    private fun writeEncryptedCacheText(
        context: Context,
        encName: String,
        legacyName: String,
        plainText: String,
        cipher: StatementCacheCipher
    ) {
        val encrypted = cipher.encrypt(plainText.toByteArray(Charsets.UTF_8))
        val target = File(context.filesDir, encName)
        val tmp = File(context.filesDir, "$encName.tmp")
        tmp.writeBytes(encrypted)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        val legacyFile = File(context.filesDir, legacyName)
        if (legacyFile.exists()) legacyFile.delete()
    }
}

class GmailAuthException : Exception("Gmail access expired; reconnect in Settings")
