package com.example.platform.backup

import android.content.Context
import com.example.core.security.BackupCryptoManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.util.UUID
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Backup to the user's Google Drive "appDataFolder": a hidden folder only this app can read,
 * encrypted client-side with [BackupCryptoManager] so a reinstall / new phone can restore after
 * signing in with the same Google account and entering the backup passphrase.
 */
object DriveBackup {
    private const val FILE_NAME = "openfinance_backup.json"
    private val scope = Scope("https://www.googleapis.com/auth/drive.appdata")
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    fun authorizationRequest(): AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(scope)).build()

    /** Blocking. Token when Drive access is already granted, null when the user must consent in the UI. */
    fun silentToken(context: Context): String? = runCatching {
        val r = Tasks.await(Identity.getAuthorizationClient(context).authorize(authorizationRequest()), 30, TimeUnit.SECONDS)
        if (r.hasResolution()) null else r.accessToken
    }.getOrNull()

    /** Encrypts [plainJson] with [passphrase] and uploads the resulting envelope to Google Drive. */
    fun uploadEncrypted(token: String, plainJson: String, passphrase: String): String =
        upload(token, encryptPayload(plainJson, passphrase))

    internal fun encryptPayload(plainJson: String, passphrase: String): String =
        BackupCryptoManager.encryptBackup(plainJson, passphrase)

    internal fun decryptPayload(payload: String, passphrase: String): String =
        BackupCryptoManager.decryptBackup(payload, passphrase)

    internal fun isEncryptedEnvelopePayload(payload: String): Boolean = runCatching {
        val obj = JSONObject(payload)
        obj.has("ciphertextBase64") && obj.has("saltBase64") && obj.has("ivBase64")
    }.getOrDefault(false)

    /** Blocking. Creates or replaces the single backup file; returns its modified time (RFC 3339). */
    internal fun upload(token: String, json: String): String {
        val existing = findFileId(token)
        val request = if (existing == null) {
            val boundary = "openfinance_${UUID.randomUUID()}"
            val meta = JSONObject().put("name", FILE_NAME).put("parents", org.json.JSONArray().put("appDataFolder")).toString()
            val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
                "--$boundary\r\nContent-Type: application/json\r\n\r\n$json\r\n--$boundary--"
            Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=modifiedTime")
                .header("Authorization", "Bearer $token")
                .post(body.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
                .build()
        } else {
            Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files/$existing?uploadType=media&fields=modifiedTime")
                .header("Authorization", "Bearer $token")
                .patch(json.toRequestBody("application/json".toMediaType()))
                .build()
        }
        http.newCall(request).execute().use { r ->
            check(r.isSuccessful) { "Drive upload failed (${r.code})" }
            return JSONObject(r.body?.string().orEmpty()).optString("modifiedTime")
        }
    }

    /** Blocking. The backup JSON, or null when this Google account has none yet. */
    fun download(token: String): String? {
        val id = findFileId(token) ?: return null
        http.newCall(
            Request.Builder().url("https://www.googleapis.com/drive/v3/files/$id?alt=media")
                .header("Authorization", "Bearer $token").build()
        ).execute().use { r ->
            check(r.isSuccessful) { "Drive download failed (${r.code})" }
            return r.body?.string()
        }
    }

    private fun findFileId(token: String): String? {
        http.newCall(
            Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=name%3D%27$FILE_NAME%27&fields=files(id)")
                .header("Authorization", "Bearer $token").build()
        ).execute().use { r ->
            check(r.isSuccessful) { "Drive list failed (${r.code})" }
            val files = JSONObject(r.body?.string().orEmpty()).optJSONArray("files") ?: return null
            return if (files.length() > 0) files.getJSONObject(0).getString("id") else null
        }
    }
}
