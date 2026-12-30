package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionType
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/** What a column of a statement means. */
enum class CsvField(val label: String) {
    DATE("Date"), DESCRIPTION("Payee or description"), DEBIT("Money out"), CREDIT("Money in"), AMOUNT("Amount"), TYPE("In or out"), CATEGORY("Category"), NOTES("Notes")
}

/** [line] is the line number in the file, so the user can find the row. */
data class CsvRow(val line: Int, val cells: List<String>)

/** [linesAbove] counts the bank's own lines before the column names. */
data class CsvFile(val header: List<String>, val rows: List<CsvRow>, val linesAbove: Int, val ownExport: Boolean)

/** How to read a file. [plusIsIn] settles amounts that carry neither a sign nor a type. */
data class CsvPlan(val columns: Map<CsvField, Int>, val datePattern: String, val plusIsIn: Boolean = false)

/** An entry already in OpenFinance that a row seems to repeat. */
data class CsvDuplicate(val existingId: String, val existing: String, val reason: String)

/** One row as it would be imported, or [error] when it can't be. Nothing is guessed and nothing is dropped. */
data class ImportRow(
    val line: Int,
    val raw: String,
    val timestampMillis: Long = 0L,
    val hasTime: Boolean = false,
    val paise: Long = 0L,
    val moneyIn: Boolean = false,
    val merchant: String = "",
    val category: String = "",
    val notes: String = "",
    val error: String? = null,
    val duplicate: CsvDuplicate? = null
)

object CsvStatementEngine {
    /** Day before month wherever both would work: these are Indian statements. */
    val DATE_PATTERNS = listOf(
        "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "dd.MM.yyyy", "dd MMM yyyy", "dd-MMM-yyyy", "dd/MMM/yyyy", "dd MMM, yyyy", "MMM dd, yyyy", "yyyy/MM/dd",
        "dd/MM/yy", "dd-MM-yy", "dd-MMM-yy", "dd MMM yy", "MM/dd/yyyy", "MM-dd-yyyy", "MM/dd/yy"
    )
    private val TIMES = listOf(" HH:mm:ss", " HH:mm", " hh:mm:ss a", " hh:mm a", ", hh:mm a", "'T'HH:mm:ss")
    private const val DAY = 86_400_000L

    /** Splits a file into rows, honouring quotes, and finds the line with the column names. Null when there are no rows. */
    fun read(text: String): CsvFile? {
        val clean = text.removePrefix("\uFEFF")
        val sample = clean.lineSequence().filter { it.isNotBlank() }.take(40).toList()
        val delimiter = listOf(',', ';', '\t', '|').maxByOrNull { d -> sample.map { l -> l.count { it == d } }.filter { it > 0 }.groupingBy { it }.eachCount().maxOfOrNull { it.key.coerceAtMost(3) * it.value } ?: 0 } ?: ','
        val rows = split(clean, delimiter)
        val at = rows.take(60).indexOfFirst { r -> isHeader(r.cells) }
        val first = rows.firstOrNull { it.cells.size > 1 } ?: return null
        if (at < 0) {
            // No column names: the user says what each column is.
            val body = rows.filter { it.cells.size > 1 }
            return CsvFile(first.cells.indices.map { "Column ${it + 1}" }, body, 0, false)
        }
        val header = rows[at].cells.map { it.trim() }
        return CsvFile(header, rows.drop(at + 1), at, "AmountINR" in header)
    }

    private fun isHeader(cells: List<String>): Boolean {
        val c = cells.map { it.trim().lowercase() }
        return c.any { "date" in it || it == "txn dt" } && c.any { h -> AMOUNT_WORDS.any { it in h } } && cells.none { parseDate(it) != null }
    }

    private val AMOUNT_WORDS = listOf("amount", "debit", "credit", "withdraw", "deposit", "amt", "paid")

    private fun split(text: String, delimiter: Char): List<CsvRow> {
        val out = mutableListOf<CsvRow>()
        var cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var line = 1
        var start = 1
        fun endRow() {
            cells += cell.toString().trim(); cell.clear()
            if (cells.any { it.isNotEmpty() }) out += CsvRow(start, cells)
            cells = mutableListOf()
        }
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' && quoted && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                // A quote only opens at the start of a cell; elsewhere it is part of the text.
                ch == '"' && (quoted || cell.isBlank()) -> quoted = !quoted
                ch == delimiter && !quoted -> { cells += cell.toString().trim(); cell.clear() }
                ch == '\n' -> { line++; if (quoted) cell.append(' ') else { endRow(); start = line } }
                ch == '\r' -> Unit
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || cells.isNotEmpty()) endRow()
        return out
    }

    /** The most likely meaning of each column and the date format that reads the most rows. */
    fun guess(file: CsvFile): CsvPlan {
        val h = file.header.map { it.lowercase() }
        fun find(test: (String) -> Boolean) = h.indexOfFirst(test).takeIf { it >= 0 }
        val both = { s: String -> ("debit" in s && "credit" in s) || Regex("\\b(dr|cr)\\W+(cr|dr)\\b").containsMatchIn(s) }
        val columns = buildMap {
            (find { "date" in it && "value" !in it } ?: find { "date" in it || it == "txn dt" })?.let { put(CsvField.DATE, it) }
            find { s -> listOf("desc", "narration", "merchant", "particular", "details", "remark", "payee").any { it in s } }?.let { put(CsvField.DESCRIPTION, it) }
            find { !both(it) && ("debit" in it || "withdraw" in it || "paid out" in it || it == "dr") }?.let { put(CsvField.DEBIT, it) }
            find { !both(it) && ("credit" in it && "card" !in it || "deposit" in it || "paid in" in it || it == "cr") }?.let { put(CsvField.CREDIT, it) }
            if (CsvField.DEBIT !in this || CsvField.CREDIT !in this) find { ("amount" in it || "amt" in it) && "balance" !in it }?.let { i -> if (i !in values) put(CsvField.AMOUNT, i) }
            find { "type" in it || both(it) && "amount" !in it }?.let { if (it !in values) put(CsvField.TYPE, it) }
            find { "category" in it }?.let { put(CsvField.CATEGORY, it) }
            find { it == "notes" || it == "note" }?.let { put(CsvField.NOTES, it) }
        }
        val dates = columns[CsvField.DATE]?.let { c -> file.rows.take(500).mapNotNull { it.cells.getOrNull(c) } }.orEmpty()
        val pattern = DATE_PATTERNS.maxByOrNull { p -> dates.count { parseDate(it, p) != null } } ?: DATE_PATTERNS.first()
        return CsvPlan(columns, pattern)
    }

    /** What is still missing before [rows] can work, in words. */
    fun missing(plan: CsvPlan): String? = when {
        CsvField.DATE !in plan.columns -> "Choose the column with the date."
        listOf(CsvField.AMOUNT, CsvField.DEBIT, CsvField.CREDIT).none { it in plan.columns } -> "Choose the column with the amount."
        else -> null
    }

    fun rows(file: CsvFile, plan: CsvPlan): List<ImportRow> {
        fun cell(r: CsvRow, f: CsvField) = plan.columns[f]?.let { r.cells.getOrNull(it) }?.trim().orEmpty()
        val signed = file.rows.any { (amount(cell(it, CsvField.AMOUNT))?.first ?: 0L) < 0L }
        return file.rows.map { r ->
            val raw = r.cells.filter { it.isNotEmpty() }.joinToString(" | ")
            fun bad(why: String) = ImportRow(r.line, raw, error = why)
            val date = cell(r, CsvField.DATE)
            val at = parseDate(date, plan.datePattern) ?: parseDate(date)
                ?: return@map bad(if (date.isEmpty()) "No date" else "\"${date.take(24)}\" is not a calendar date")
            val type = cell(r, CsvField.TYPE).lowercase()
            if (file.ownExport && type.uppercase() in setOf(TransactionType.TRANSFER.name, TransactionType.ADJUSTMENT.name, TransactionType.REVERSAL.name))
                return@map bad("${type.replaceFirstChar { it.uppercase() }}: not income or spending. Use an encrypted backup to move these")
            val out = amount(cell(r, CsvField.DEBIT))?.first?.let(::abs) ?: 0L
            val into = amount(cell(r, CsvField.CREDIT))?.first?.let(::abs) ?: 0L
            if (out > 0 && into > 0) return@map bad("Money in and money out are both filled")
            val single = amount(cell(r, CsvField.AMOUNT))
            val (paise, moneyIn) = when {
                out > 0 -> out to false
                into > 0 -> into to true
                single == null || single.first == 0L -> return@map bad("No amount")
                else -> abs(single.first) to when {
                    single.second != null -> single.second!!
                    IN.containsMatchIn(type) -> true
                    OUT.containsMatchIn(type) -> false
                    single.first < 0 -> false
                    else -> signed || plan.plusIsIn
                }
            }
            ImportRow(
                r.line, raw, at.first, at.second, paise, moneyIn, cell(r, CsvField.DESCRIPTION).replace(Regex("\\s+"), " ").ifBlank { "CSV entry" },
                cell(r, CsvField.CATEGORY), cell(r, CsvField.NOTES)
            )
        }
    }

    private val IN = Regex("\\b(cr|credit|income|refund|deposit|in)\\b")
    private val OUT = Regex("\\b(dr|debit|expense|withdrawal|out)\\b")

    /** Whether amounts carry no hint of direction, so the user has to say. */
    fun directionUnknown(file: CsvFile, plan: CsvPlan): Boolean {
        val c = plan.columns[CsvField.AMOUNT] ?: return false
        if (CsvField.DEBIT in plan.columns || CsvField.CREDIT in plan.columns || CsvField.TYPE in plan.columns) return false
        return file.rows.mapNotNull { r -> r.cells.getOrNull(c)?.let(::amount) }.let { all -> all.isNotEmpty() && all.none { it.first < 0 || it.second != null } }
    }

    /** Signed paise and, when the text says Cr or Dr, whether it is money in. */
    private fun amount(raw: String): Pair<Long, Boolean?>? {
        var t = raw.trim().uppercase().replace(Regex("INR|RS\\.?|₹|\\s"), "")
        if (t.isEmpty()) return null
        val mark = when { t.endsWith("CR") -> true; t.endsWith("DR") -> false; else -> null }
        if (mark != null) t = t.dropLast(2)
        if (t.startsWith("(") && t.endsWith(")")) t = "-" + t.drop(1).dropLast(1)
        if (t.endsWith("-")) t = "-" + t.dropLast(1)
        return MoneyFormatter.parseRupeesToPaise(t.removePrefix("+"))?.let { it to mark }
    }

    private fun parseDate(raw: String): Pair<Long, Boolean>? = DATE_PATTERNS.firstNotNullOfOrNull { parseDate(raw, it) }

    /** Millis and whether a time was given. Strict: 31/02 is not a date, and a two-digit year never means the year 26. */
    private fun parseDate(raw: String, pattern: String): Pair<Long, Boolean>? {
        val text = raw.trim().trim('\'').replace(Regex("\\s+"), " ")
        if (text.length < 6 || !text.first().isLetterOrDigit()) return null
        for (time in listOf("") + if (text.length > 11 && ':' in text) TIMES else emptyList()) {
            val at = ParsePosition(0)
            val date = SimpleDateFormat(pattern + time, Locale.ENGLISH).apply { isLenient = false }.parse(text, at) ?: continue
            if (at.index != text.length) continue
            val year = Calendar.getInstance().apply { this.time = date }.get(Calendar.YEAR)
            if (year in 1990..2100) return date.time to time.isNotEmpty()
        }
        return null
    }

    /**
     * Marks rows that repeat an entry already here. Each existing entry answers for one row only, so two equal
     * payments on one day stay two. Bank statements often give just a day, and banks post a day late, so the
     * search is by day: same day and amount first, then a day apart when the payee fits too.
     * [accountId] or [cardId] is where the rows will go; entries known to belong elsewhere don't count.
     */
    fun markDuplicates(
        rows: List<ImportRow>, existing: List<TransactionEntity>, waiting: List<DetectionRecordEntity> = emptyList(), accountId: String? = null, cardId: String? = null
    ): List<ImportRow> {
        class Known(val id: String, val at: Long, val paise: Long, val moneyIn: Boolean, val payee: String, val place: String, val label: String) { var used = false }
        fun here(tx: TransactionEntity): Boolean? { // whether it moves money in, or null when it belongs elsewhere
            val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull() ?: return null
            val unplaced = tx.accountId == null && tx.creditCardId == null && tx.destinationAccountId == null
            val mine = when { unplaced -> true; accountId != null -> tx.creditCardId == null || tx.isCreditCardBillPayment; cardId != null -> tx.creditCardId == cardId; else -> true }
            if (!mine) return null
            val inHere = when (type) {
                TransactionType.INCOME, TransactionType.REFUND -> true
                TransactionType.EXPENSE -> false
                TransactionType.TRANSFER -> if (cardId != null) true else accountId != null && tx.destinationAccountId == accountId
                else -> return null
            }
            if (accountId == null || unplaced) return inHere
            return if ((if (type == TransactionType.TRANSFER && inHere) tx.destinationAccountId else tx.accountId) == accountId) inHere else null
        }
        val known = existing.filter { !it.isDeleted }.mapNotNull { tx -> here(tx)?.let { Known(tx.id, tx.timestampMillis, tx.amountPaise, it, "${tx.merchant} ${tx.notes}", "Already in OpenFinance", tx.merchant) } } +
            waiting.map { Known(it.id, it.timestampMillis, it.amountPaise, it.direction == DetectionDirection.CREDIT.name, it.merchant, "Waiting for review", it.merchant) }
        val byAmount = known.groupBy { it.paise to it.moneyIn }
        val found = arrayOfNulls<CsvDuplicate>(rows.size)
        fun pass(reason: String, fits: (ImportRow, Known) -> Boolean) = rows.forEachIndexed { i, r ->
            if (r.error != null || found[i] != null) return@forEachIndexed
            val hit = byAmount[r.paise to r.moneyIn].orEmpty().filter { !it.used && fits(r, it) }.minByOrNull { abs(it.at - r.timestampMillis) } ?: return@forEachIndexed
            hit.used = true
            found[i] = CsvDuplicate(hit.id, "${hit.place}: ${hit.label.trim().take(40).ifEmpty { "no payee" }}, ${DateUtils.formatShortDate(hit.at)}", reason)
        }
        fun sameDay(a: Long, b: Long) = DateUtils.isoDay(a) == DateUtils.isoDay(b)
        pass("Same day, amount and payee") { r, k -> sameDay(r.timestampMillis, k.at) && samePayee(r.merchant, k.payee) }
        pass("Same day and amount") { r, k -> sameDay(r.timestampMillis, k.at) }
        pass("A day apart, same amount and payee") { r, k -> (sameDay(r.timestampMillis - DAY, k.at) || sameDay(r.timestampMillis + DAY, k.at)) && samePayee(r.merchant, k.payee) }
        return rows.mapIndexed { i, r -> r.copy(duplicate = found[i]) }
    }

    private val FILLER = setOf("upi", "neft", "imps", "rtgs", "payment", "from", "paid", "sent", "bank", "hdfc", "icici", "axis", "okaxis", "okhdfcbank", "okicici", "oksbi", "entry", "transfer", "limited", "india", "private")
    private fun words(s: String) = s.lowercase().split(Regex("[^a-z]+")).filter { it.length >= 4 && it !in FILLER }.toSet()
    private fun samePayee(a: String, b: String): Boolean {
        val x = words(a); val y = words(b)
        return x.any { w -> y.any { it == w || it.length >= 5 && w.length >= 5 && (it in w || w in it) } }
    }

    fun suggestCategoryId(row: ImportRow, categories: List<CategoryEntity>): String? {
        val type = if (row.moneyIn) "INCOME" else "EXPENSE"
        return categories.firstOrNull { row.category.isNotBlank() && it.name.equals(row.category, ignoreCase = true) && it.type == type }?.id
            ?: TransactionParserEngine.suggestCategoryForText(row.merchant, row.merchant.lowercase(), row.moneyIn, categories)?.id
    }

    /** A row as an entry waiting for review. */
    fun toDetection(row: ImportRow, categories: List<CategoryEntity>, id: String = java.util.UUID.randomUUID().toString()) = DetectionRecordEntity(
        id = id, rawSource = TransactionSource.CSV_IMPORT.name, sourceLabel = "CSV Statement", amountPaise = row.paise,
        direction = if (row.moneyIn) DetectionDirection.CREDIT.name else DetectionDirection.DEBIT.name, merchant = row.merchant.take(48), timestampMillis = row.timestampMillis,
        confidencePercent = if (row.duplicate != null) 62 else 88, suggestedCategoryId = suggestCategoryId(row, categories), matchedDuplicateTxId = row.duplicate?.existingId,
        notes = row.notes.ifBlank { "Imported via CSV" }
    )

    /** Reads a statement with the guessed columns. Rows without a date or amount are left out; [rows] lists them. */
    fun parseCsvToDetections(csvContent: String, categories: List<CategoryEntity>, existingTransactions: List<TransactionEntity>): List<DetectionRecordEntity> {
        val file = read(csvContent) ?: return emptyList()
        val plan = guess(file)
        if (missing(plan) != null) return emptyList()
        return markDuplicates(rows(file, plan), existingTransactions).filter { it.error == null }.map { toDetection(it, categories) }
    }

    fun exportTransactionsCsv(
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>
    ): String {
        val accountMap = accounts.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("Date,Type,AmountINR,Account,Category,Merchant,PaymentMethod,Status,Source,Notes")
        for (tx in transactions.filter { !it.isDeleted }) {
            val dateStr = DateUtils.formatShortDate(tx.timestampMillis)
            val amt = MoneyFormatter.paiseToEditableString(tx.amountPaise)
            val acctName = tx.accountId?.let { accountMap[it]?.name }.orEmpty()
            val catName = tx.categoryId?.let { categoryMap[it]?.name }.orEmpty()
            val row = listOf(
                dateStr,
                tx.type,
                amt,
                acctName,
                catName,
                tx.merchant,
                tx.paymentMethod,
                tx.status,
                tx.source,
                tx.notes
            ).joinToString(",") { escapeCsv(it) }
            sb.appendLine(row)
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"$clean\""
        } else {
            clean
        }
    }
}
