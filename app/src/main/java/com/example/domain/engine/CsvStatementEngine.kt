package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import java.text.SimpleDateFormat
import java.util.Locale

object CsvStatementEngine {

    private val datePatterns = listOf(
        SimpleDateFormat("yyyy-MM-dd", Locale.US),
        SimpleDateFormat("dd/MM/yyyy", Locale.US),
        SimpleDateFormat("dd-MM-yyyy", Locale.US),
        SimpleDateFormat("dd MMM yyyy", Locale.US)
    )

    /**
     * Parses common bank/finance CSV exports:
     * Supports columns like: Date, Description/Merchant, Debit/Withdrawal, Credit/Deposit, Amount, Type
     */
    fun parseCsvToDetections(
        csvContent: String,
        categories: List<CategoryEntity>,
        existingTransactions: List<TransactionEntity>
    ): List<DetectionRecordEntity> {
        val lines = csvContent.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()

        val header = splitCsvRow(lines.first()).map { it.lowercase().trim() }
        val dateIdx = header.indexOfFirst { it.contains("date") }
        val descIdx = header.indexOfFirst {
            it.contains("desc") || it.contains("narration") || it.contains("merchant") || it.contains("particular")
        }
        val debitIdx = header.indexOfFirst { it.contains("debit") || it.contains("withdraw") }
        val creditIdx = header.indexOfFirst { it.contains("credit") || it.contains("deposit") }
        val amountIdx = header.indexOfFirst { it.contains("amount") }
        val typeIdx = header.indexOfFirst { it.contains("type") }

        val detections = mutableListOf<DetectionRecordEntity>()
        for (rowLine in lines.drop(1)) {
            val cols = splitCsvRow(rowLine)
            if (cols.isEmpty()) continue

            val timestamp = dateIdx.takeIf { it in cols.indices }?.let { parseDateMillis(cols[it]) }
                ?: System.currentTimeMillis()
            val merchant = descIdx.takeIf { it in cols.indices }?.let { cols[it].trim() }
                ?.ifBlank { "CSV Entry" } ?: "CSV Entry"

            var direction = DetectionDirection.DEBIT
            var amountPaise: Long? = null

            val debitVal = debitIdx.takeIf { it in cols.indices }?.let { MoneyFormatter.parseRupeesToPaise(cols[it]) }
            val creditVal = creditIdx.takeIf { it in cols.indices }?.let { MoneyFormatter.parseRupeesToPaise(cols[it]) }

            if (debitVal != null && debitVal > 0L) {
                amountPaise = debitVal
                direction = DetectionDirection.DEBIT
            } else if (creditVal != null && creditVal > 0L) {
                amountPaise = creditVal
                direction = DetectionDirection.CREDIT
            } else if (amountIdx in cols.indices) {
                val rawAmt = MoneyFormatter.parseRupeesToPaise(cols[amountIdx])
                if (rawAmt != null && rawAmt != 0L) {
                    val typeStr = typeIdx.takeIf { it in cols.indices }?.let { cols[it].lowercase() }.orEmpty()
                    if (rawAmt < 0L || typeStr.contains("debit") || typeStr.contains("expense")) {
                        amountPaise = kotlin.math.abs(rawAmt)
                        direction = DetectionDirection.DEBIT
                    } else if (typeStr.contains("credit") || typeStr.contains("income")) {
                        amountPaise = kotlin.math.abs(rawAmt)
                        direction = DetectionDirection.CREDIT
                    } else {
                        amountPaise = kotlin.math.abs(rawAmt)
                        direction = DetectionDirection.DEBIT
                    }
                }
            }

            if (amountPaise == null || amountPaise <= 0L) continue

            val parsed = TransactionParserEngine.parseText(
                rawText = "${if (direction == DetectionDirection.CREDIT) "credited" else "debited"} INR ${MoneyFormatter.paiseToEditableString(amountPaise)} at $merchant",
                sourceLabel = "CSV Import",
                categories = categories
            )

            val dupId = parsed?.let {
                TransactionParserEngine.findDuplicateTransactionId(it, timestamp, existingTransactions)
            }

            detections.add(
                DetectionRecordEntity(
                    rawSource = TransactionSource.CSV_IMPORT.name,
                    sourceLabel = "CSV Statement",
                    amountPaise = amountPaise,
                    direction = direction.name,
                    merchant = merchant.take(48),
                    timestampMillis = timestamp,
                    confidencePercent = if (dupId != null) 62 else 88,
                    suggestedCategoryId = parsed?.suggestedCategoryId,
                    matchedDuplicateTxId = dupId,
                    notes = "Imported via CSV"
                )
            )
        }
        return detections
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

    private fun parseDateMillis(raw: String): Long? {
        val trimmed = raw.trim()
        for (fmt in datePatterns) {
            val parsed = runCatching { fmt.parse(trimmed)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun splitCsvRow(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        out.add(cur.toString())
        return out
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
