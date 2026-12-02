package com.example.platform.files

import android.content.Context
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.MonthlyReportData
import com.example.domain.engine.YearInReviewReport
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayOutputStream

/**
 * Renders vector PDF financial reports on-device using PDFBox Type-1 fonts.
 * Standard Type-1 Helvetica uses WinAnsi encoding, so INR currency glyphs are normalized to "Rs. ".
 */
object PdfReportGenerator {

    private fun asciiSafe(text: String): String =
        text.replace("₹", "Rs. ")
            .replace("•", "-")
            .replace("·", "-")
            .replace("—", "--")
            .replace("–", "-")
            .replace(Regex("""[^\x20-\x7E]"""), " ")

    private fun money(paise: Long): String = asciiSafe(MoneyFormatter.formatPaise(paise))

    fun generateMonthlyPdfBytes(context: Context?, report: MonthlyReportData): ByteArray {
        context?.let { PDFBoxResourceLoader.init(it.applicationContext) }
        val lines = buildList {
            add(PdfLine("OPENFINANCE MONTHLY STATEMENT - ${report.monthLabel.uppercase()}", bold = true, size = 14f))
            add(PdfLine("Transactions analyzed: ${report.transactionCount}", bold = false, size = 10f))
            add(PdfLine("", size = 8f))
            add(PdfLine("CASH FLOW SUMMARY", bold = true, size = 11f))
            add(PdfLine("Income:        ${money(report.cashFlow.incomePaise)}"))
            add(PdfLine("Expenses:      ${money(report.cashFlow.expensePaise)}"))
            add(PdfLine("Net Savings:   ${money(report.cashFlow.savingsPaise)} (${report.cashFlow.savingsRatePercent}%)"))
            add(PdfLine("", size = 8f))
            add(PdfLine("NET WORTH SNAPSHOT", bold = true, size = 11f))
            add(PdfLine("Net Worth:     ${money(report.netWorth.netWorthPaise)}"))
            add(PdfLine("Total Assets:  ${money(report.netWorth.totalAssetsPaise)} (Bank/Cash ${money(report.netWorth.liquidBankAndCashPaise)}, FD ${money(report.netWorth.fixedDepositsPaise)}, EPF/PPF ${money(report.netWorth.epfAndPpfPaise)}, Market ${money(report.netWorth.npsAndMarketPaise)})"))
            add(PdfLine("Liabilities:   ${money(report.netWorth.totalLiabilitiesPaise)} (Cards ${money(report.netWorth.cardDebtPaise)}, Loans ${money(report.netWorth.loanDebtPaise)}, IOUs ${money(report.netWorth.borrowedPayablesPaise)})"))
            add(PdfLine("", size = 8f))
            add(PdfLine("TOP SPENDING CATEGORIES", bold = true, size = 11f))
            if (report.topCategories.isEmpty()) {
                add(PdfLine("No categorized expenses this month."))
            } else {
                report.topCategories.forEach { cat ->
                    add(PdfLine("- ${asciiSafe(cat.categoryName)}: ${money(cat.amountPaise)} (${cat.sharePercent}%)"))
                }
            }
            add(PdfLine("", size = 8f))
            add(PdfLine("TOP MERCHANTS", bold = true, size = 11f))
            if (report.topMerchants.isEmpty()) {
                add(PdfLine("No merchant expenses this month."))
            } else {
                report.topMerchants.forEach { m ->
                    add(PdfLine("- ${asciiSafe(m.merchant)}: ${money(m.totalPaise)} (${m.count} tx)"))
                }
            }
        }
        return renderLinesToPdf(lines)
    }

    fun generateAnnualPdfBytes(context: Context?, review: YearInReviewReport): ByteArray {
        context?.let { PDFBoxResourceLoader.init(it.applicationContext) }
        val lines = buildList {
            add(PdfLine("OPENFINANCE ANNUAL REPORT - ${review.year}", bold = true, size = 14f))
            add(PdfLine("Confirmed transactions: ${review.totalTransactions}", bold = false, size = 10f))
            add(PdfLine("", size = 8f))
            add(PdfLine("YEAR IN REVIEW", bold = true, size = 11f))
            add(PdfLine("Total Income:      ${money(review.totalIncomePaise)}"))
            add(PdfLine("Total Expenses:    ${money(review.totalExpensePaise)}"))
            add(PdfLine("Net Saved:         ${money(review.totalSavingsPaise)} (${review.savingsRatePercent}%)"))
            add(PdfLine("Highest Spend Mo:  ${asciiSafe(review.highestSpendMonthLabel)} (${money(review.highestSpendMonthPaise)})"))
            add(PdfLine("Best Savings Mo:   ${asciiSafe(review.bestSavingsMonthLabel)} (${money(review.bestSavingsMonthPaise)})"))
            add(PdfLine("Goals Completed:   ${review.goalsCompletedCount} (Active: ${review.activeGoalsCount})"))
            add(PdfLine("Year-End NetWorth: ${money(review.netWorthPaise)}"))
            add(PdfLine("", size = 8f))
            add(PdfLine("ANNUAL TOP CATEGORIES", bold = true, size = 11f))
            if (review.topCategories.isEmpty()) {
                add(PdfLine("No expenses recorded in ${review.year}."))
            } else {
                review.topCategories.forEach { cat ->
                    add(PdfLine("- ${asciiSafe(cat.categoryName)}: ${money(cat.amountPaise)} (${cat.sharePercent}%)"))
                }
            }
            add(PdfLine("", size = 8f))
            add(PdfLine("TOP MERCHANTS OF ${review.year}", bold = true, size = 11f))
            if (review.topMerchants.isEmpty()) {
                add(PdfLine("No merchants recorded."))
            } else {
                review.topMerchants.forEach { m ->
                    add(PdfLine("- ${asciiSafe(m.merchant)}: ${money(m.totalPaise)} (${m.count} tx)"))
                }
            }
        }
        return renderLinesToPdf(lines)
    }

    private data class PdfLine(val text: String, val bold: Boolean = false, val size: Float = 10f)

    private fun renderLinesToPdf(lines: List<PdfLine>): ByteArray {
        val doc = PDDocument()
        val marginX = 48f
        val startY = PDRectangle.A4.height - 54f
        val bottomY = 54f

        var page = PDPage(PDRectangle.A4).also { doc.addPage(it) }
        var stream = PDPageContentStream(doc, page)
        var y = startY

        fun nextPage() {
            stream.close()
            page = PDPage(PDRectangle.A4).also { doc.addPage(it) }
            stream = PDPageContentStream(doc, page)
            y = startY
        }

        for (line in lines) {
            val wrapped = wrapLine(asciiSafe(line.text), 86)
            for (segment in wrapped) {
                val step = line.size + 5f
                if (y - step < bottomY) nextPage()
                if (segment.isNotEmpty()) {
                    stream.beginText()
                    stream.setFont(if (line.bold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, line.size)
                    stream.newLineAtOffset(marginX, y)
                    stream.showText(segment)
                    stream.endText()
                }
                y -= step
            }
        }
        stream.close()
        return ByteArrayOutputStream().use { baos ->
            doc.save(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    private fun wrapLine(text: String, maxCols: Int): List<String> {
        if (text.length <= maxCols) return listOf(text)
        val out = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxCols) {
            val cut = remaining.lastIndexOf(' ', maxCols).takeIf { it > 10 } ?: maxCols
            out += remaining.substring(0, cut).trimEnd()
            remaining = remaining.substring(cut).trimStart()
        }
        if (remaining.isNotEmpty()) out += remaining
        return out
    }
}
