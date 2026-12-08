package com.example.platform.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.Writer

/** A document the user attached to an AI question: its name and the text read from it on-device. */
data class AttachedDocument(val name: String, val text: String)

/**
 * Reads the text of a picked PDF or text/CSV file on the phone, for the AI chat.
 * ponytail: text only (PDF text layer, plain text, CSV); scanned images and locked PDFs aren't read.
 */
object DocumentText {
    /** The AI gets at most this many characters of a document. */
    const val MAX_CHARS = 15_000

    internal const val MAX_BYTES = 8 * 1024 * 1024
    private const val MAX_PDF_PAGES = 50

    private class TextLimitReached : IOException()

    internal fun readLimited(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(count <= MAX_BYTES - output.size()) { "Attachment exceeds the 8 MiB limit." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    internal fun extractPdfText(
        bytes: ByteArray,
        passwords: List<String> = emptyList(),
        maxPages: Int = MAX_PDF_PAGES,
        maxChars: Int = MAX_CHARS
    ): String? {
        return (listOf("") + passwords).firstNotNullOfOrNull { pw ->
            try {
                PDDocument.load(bytes, pw)
            } catch (_: InvalidPasswordException) {
                null
            }
        }?.use { document ->
            val result = StringBuilder()
            val writer = object : Writer() {
                override fun write(chars: CharArray, offset: Int, length: Int) {
                    val count = minOf(length, maxChars - result.length)
                    result.append(chars, offset, count)
                    if (result.length == maxChars) throw TextLimitReached()
                }
                override fun flush() = Unit
                override fun close() = Unit
            }
            try {
                PDFTextStripper().apply {
                    sortByPosition = true
                    endPage = maxPages
                }.writeText(document, writer)
            } catch (_: TextLimitReached) {
                // The prefix is complete, so remaining pages can be skipped.
            }
            result.toString()
        }
    }

    internal fun decodePlainTextBytes(bytes: ByteArray, name: String): String {
        require(bytes.none { it == 0.toByte() }) {
            "$name is not a plain text, CSV, or PDF document."
        }
        return bytes.toString(Charsets.UTF_8)
    }

    /** Blocking; call off the main thread. Throws with a readable message when the file can't be read. */
    fun read(context: Context, uri: Uri, passwords: List<String> = emptyList()): AttachedDocument {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
        val bytes = resolver.openInputStream(uri)?.use(::readLimited) ?: error("Couldn't open $name")
        val isPdf = name.endsWith(".pdf", true) || resolver.getType(uri) == "application/pdf" ||
            (bytes.size > 4 && String(bytes, 0, 4) == "%PDF")
        val text = if (isPdf) {
            PDFBoxResourceLoader.init(context.applicationContext)
            extractPdfText(bytes, passwords) ?: error("$name is password-protected or can't be read")
        } else {
            decodePlainTextBytes(bytes, name)
        }
        val clean = text.replace(Regex("""[ \t]+"""), " ").replace(Regex("""\n{3,}"""), "\n\n").trim()
        if (clean.isBlank()) error("No text found in $name (scanned images aren't supported)")
        return AttachedDocument(name, clean.take(MAX_CHARS))
    }
}
