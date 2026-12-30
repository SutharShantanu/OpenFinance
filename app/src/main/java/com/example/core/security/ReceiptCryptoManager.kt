package com.example.core.security

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class EncryptedReceiptMeta(
    val displayName: String,
    val mimeType: String
)

data class DecryptedReceipt(
    val meta: EncryptedReceiptMeta,
    val previewFile: File
)

/**
 * Encrypts receipt images and PDFs locally using the AndroidKeyStore AES-256-GCM key before storing
 * them inside private app storage under `openfinance-receipt:///<id>`.
 */
object ReceiptCryptoManager {

    const val SCHEME_PREFIX = "openfinance-receipt:///"
    private const val DIR_NAME = "encrypted_receipts"
    private const val PREVIEW_DIR_NAME = "receipt_preview"
    private const val MAX_ATTACHMENT_BYTES = 15 * 1024 * 1024 // 15 MiB safety cap

    private val json = Json { ignoreUnknownKeys = true }

    fun isEncryptedReceiptUri(uri: String?): Boolean =
        uri != null && uri.startsWith(SCHEME_PREFIX)

    fun extractAttachmentId(receiptUri: String): String =
        receiptUri.removePrefix(SCHEME_PREFIX).trim()

    fun packEnvelope(meta: EncryptedReceiptMeta, payloadBytes: ByteArray): ByteArray {
        val metaBytes = json.encodeToString(meta).toByteArray(Charsets.UTF_8)
        val baos = ByteArrayOutputStream(4 + metaBytes.size + payloadBytes.size)
        DataOutputStream(baos).use { out ->
            out.writeInt(metaBytes.size)
            out.write(metaBytes)
            out.write(payloadBytes)
        }
        return baos.toByteArray()
    }

    fun unpackEnvelope(packetBytes: ByteArray): Pair<EncryptedReceiptMeta, ByteArray>? = runCatching {
        DataInputStream(packetBytes.inputStream()).use { inp ->
            val metaLen = inp.readInt()
            if (metaLen <= 0 || metaLen > 32_768) return@runCatching null
            val metaBytes = ByteArray(metaLen)
            inp.readFully(metaBytes)
            val payload = inp.readBytes()
            val meta = json.decodeFromString<EncryptedReceiptMeta>(String(metaBytes, Charsets.UTF_8))
            meta to payload
        }
    }.getOrNull()

    /** The encrypted file behind [receiptUri], when it exists on this phone. */
    fun storedFile(context: Context, receiptUri: String): File? {
        val id = extractAttachmentId(receiptUri)
        return if (isSafeId(id)) File(File(context.filesDir, DIR_NAME), "$id.enc").takeIf { it.exists() } else null
    }

    /** Stores a receipt from a backup under its old id, encrypted with this phone's key. */
    fun storeWithId(context: Context, id: String, meta: EncryptedReceiptMeta, bytes: ByteArray, encryptBytes: (ByteArray) -> ByteArray) {
        require(isSafeId(id))
        File(File(context.filesDir, DIR_NAME).apply { mkdirs() }, "$id.enc").writeBytes(encryptBytes(packEnvelope(meta, bytes)))
    }

    private fun isSafeId(id: String): Boolean = id.matches(Regex("[A-Za-z0-9\\-_]+"))

    internal fun previewDir(context: Context): File = File(context.cacheDir, PREVIEW_DIR_NAME)

    fun importFromUri(context: Context, sourceUri: Uri): String =
        importFromUri(context, sourceUri, KeystoreCryptoManager::encryptBytes)

    internal fun importFromUri(
        context: Context,
        sourceUri: Uri,
        encryptBytes: (ByteArray) -> ByteArray
    ): String {
        val resolver = context.contentResolver
        val displayName = resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }?.takeIf { it.isNotBlank() } ?: sourceUri.lastPathSegment ?: "receipt"
        val mimeType = resolver.getType(sourceUri) ?: if (displayName.endsWith(".pdf", ignoreCase = true)) {
            "application/pdf"
        } else {
            "image/jpeg"
        }

        val rawBytes = resolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: error("Could not read receipt attachment.")
        require(rawBytes.size <= MAX_ATTACHMENT_BYTES) {
            "Attachment is larger than 15 MB."
        }

        val packet = packEnvelope(EncryptedReceiptMeta(displayName, mimeType), rawBytes)
        val encrypted = encryptBytes(packet)

        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        File(dir, "$id.enc").writeBytes(encrypted)
        return "$SCHEME_PREFIX$id"
    }

    fun loadDecryptedPreview(context: Context, receiptUri: String): DecryptedReceipt? =
        loadDecryptedPreview(context, receiptUri, KeystoreCryptoManager::decryptBytes)

    internal fun loadDecryptedPreview(
        context: Context,
        receiptUri: String,
        decryptBytes: (ByteArray) -> ByteArray?
    ): DecryptedReceipt? {
        if (!isEncryptedReceiptUri(receiptUri)) return null
        val id = extractAttachmentId(receiptUri)
        if (!isSafeId(id)) return null
        val encFile = File(File(context.filesDir, DIR_NAME), "$id.enc")
        if (!encFile.exists()) return null

        val plainPacket = decryptBytes(encFile.readBytes()) ?: return null
        val (meta, payload) = unpackEnvelope(plainPacket) ?: return null
        val ext = when {
            meta.mimeType.contains("pdf", ignoreCase = true) || meta.displayName.endsWith(".pdf", true) -> ".pdf"
            meta.mimeType.contains("png", ignoreCase = true) || meta.displayName.endsWith(".png", true) -> ".png"
            meta.mimeType.contains("webp", ignoreCase = true) || meta.displayName.endsWith(".webp", true) -> ".webp"
            else -> ".jpg"
        }
        val dir = previewDir(context).apply { mkdirs() }
        deletePreviewFilesForId(context, id)
        val previewFile = File(dir, "$id$ext")
        previewFile.writeBytes(payload)
        return DecryptedReceipt(meta = meta, previewFile = previewFile)
    }

    fun shareableUriForPreviewFile(context: Context, previewFile: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.updates", previewFile)

    fun deleteEncryptedReceipt(context: Context, receiptUri: String?) {
        val id = receiptUri?.takeIf(::isEncryptedReceiptUri)?.let(::extractAttachmentId) ?: return
        if (!isSafeId(id)) return
        File(File(context.filesDir, DIR_NAME), "$id.enc").delete()
        deletePreviewFilesForId(context, id)
    }

    /** Removes all decrypted temporary receipt previews from app cache. */
    fun clearPreviewCache(context: Context) {
        val dir = previewDir(context)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) file.deleteRecursively() else file.delete()
        }
    }

    private fun deletePreviewFilesForId(context: Context, id: String) {
        val dir = previewDir(context)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.name == id || file.name.startsWith("$id.")) {
                file.delete()
            }
        }
    }
}
