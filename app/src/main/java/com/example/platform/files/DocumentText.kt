package com.example.platform.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper

/** A document the user attached to an AI question: its name and the text read from it on-device. */
data class AttachedDocument(val name: String, val text: String)

/**
 * Reads the text of a picked PDF or text/CSV file on the phone, for the AI chat.
 * ponytail: text only (PDF text layer, plain text, CSV); scanned images and locked PDFs aren't read.
 */
object DocumentText {
    /** The AI gets at most this many characters of a document. */
    const val MAX_CHARS = 15_000

    /** Blocking; call off the main thread. Throws with a readable message when the file can't be read. */
    fun read(context: Context, uri: Uri, passwords: List<String> = emptyList()): AttachedDocument {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't open $name")
        val isPdf = name.endsWith(".pdf", true) || resolver.getType(uri) == "application/pdf" ||
            (bytes.size > 4 && String(bytes, 0, 4) == "%PDF")
        val text = if (isPdf) {
            PDFBoxResourceLoader.init(context.applicationContext)
            (listOf("") + passwords).firstNotNullOfOrNull { pw ->
                runCatching { PDDocument.load(bytes, pw).use { PDFTextStripper().apply { sortByPosition = true }.getText(it) } }.getOrNull()
            } ?: error("$name is password-protected or can't be read")
        } else {
            bytes.toString(Charsets.UTF_8)
        }
        val clean = text.replace(Regex("""[ \t]+"""), " ").replace(Regex("""\n{3,}"""), "\n\n").trim()
        if (clean.isBlank()) error("No text found in $name (scanned images aren't supported)")
        return AttachedDocument(name, clean.take(MAX_CHARS))
    }
}
