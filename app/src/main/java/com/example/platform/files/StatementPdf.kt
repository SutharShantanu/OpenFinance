package com.example.platform.files

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.ReportRow
import com.example.domain.engine.Statement
import java.io.ByteArrayOutputStream

/** Draws a [Statement] on A4 pages. Uses the system fonts, so ₹ and names in any script print correctly. */
object StatementPdf {
    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val MARGIN = 48f
    private const val BOTTOM = HEIGHT - 60f
    private val INK = Color.rgb(27, 28, 26)
    private val MUTED = Color.rgb(92, 96, 90)
    private val GREEN = Color.rgb(16, 61, 46)

    fun render(s: Statement, generated: String): ByteArray {
        val doc = PdfDocument()
        fun paint(size: Float, bold: Boolean = false, ink: Int = INK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = ink; typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL) }
        val small = paint(8.5f, ink = MUTED); val body = paint(10f); val strong = paint(10f, true); val head = paint(12.5f, true, GREEN); val title = paint(20f, true); val figure = paint(24f, true, GREEN)
        val rule = Paint().apply { color = Color.rgb(222, 224, 216); strokeWidth = 0.7f }
        var number = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun finish() {
            page?.let {
                it.canvas.drawText("OpenFinance · made on this phone on $generated", MARGIN, HEIGHT - 32f, small)
                val n = "Page $number"
                it.canvas.drawText(n, WIDTH - MARGIN - small.measureText(n), HEIGHT - 32f, small)
                doc.finishPage(it)
            }
        }
        fun next() { finish(); number++; page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create()); y = MARGIN }
        fun layout(text: String, p: TextPaint, width: Float) = StaticLayout.Builder.obtain(text, 0, text.length, p, width.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        fun text(text: String, p: TextPaint, gap: Float) {
            val l = layout(text, p, WIDTH - 2 * MARGIN)
            if (y + l.height > BOTTOM) next()
            page!!.canvas.save(); page!!.canvas.translate(MARGIN, y); l.draw(page!!.canvas); page!!.canvas.restore()
            y += l.height + gap
        }
        fun line() { page!!.canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, rule) }
        fun row(r: ReportRow) {
            val p = if (r.strong) strong else body
            val value = r.paise?.let { MoneyFormatter.formatPaise(it, includeDecimalWhenWhole = true) }.orEmpty()
            val valueWidth = p.measureText(value)
            val left = layout(r.label, p, WIDTH - 2 * MARGIN - valueWidth - 16)
            val detail = r.detail.takeIf { it.isNotEmpty() }?.let { layout(it, small, WIDTH - 2 * MARGIN - valueWidth - 16) }
            val height = left.height + (detail?.height ?: 0) + 10f
            if (y + height > BOTTOM) { next(); line() }
            val c = page!!.canvas
            c.save(); c.translate(MARGIN, y + 5); left.draw(c); detail?.let { c.translate(0f, left.height.toFloat()); it.draw(c) }; c.restore()
            c.drawText(value, WIDTH - MARGIN - valueWidth, y + 5 - p.ascent(), p)
            y += height
            line()
        }
        next()
        text("OPENFINANCE", small, 6f); text(s.title, title, 2f); text(s.period, body, 18f)
        text(s.headline, small, 2f); text(MoneyFormatter.formatPaise(s.headlinePaise, includeDecimalWhenWhole = true), figure, 8f)
        s.notes.forEach { text(it, small, 4f) }
        s.sections.forEach { sec ->
            y += 14f
            if (y + 60 > BOTTOM) next() // never a heading alone at the foot of a page
            text(sec.title, head, 5f); line()
            if (sec.rows.isEmpty()) { y += 5; text(sec.empty, small, 4f) } else sec.rows.forEach(::row)
        }
        finish()
        return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
    }
}
