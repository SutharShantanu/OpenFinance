package com.example.platform.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/** Downloads a release APK into the app cache, verifies its integrity/signature, and opens the installer. */
object AppUpdater {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .build()

    /** True when Android lets this app open the installer; otherwise send the user to [openInstallPermission]. */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /**
     * Downloads [apkUrl], verifies completeness, ZIP/APK header, optional SHA-256 from [checksumUrl],
     * and Android package/signature compatibility before returning the staged APK file.
     */
    suspend fun download(
        context: Context,
        apkUrl: String,
        checksumUrl: String? = null,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only the newest download is kept
        val tmp = File(dir, "update.apk.tmp")
        val out = File(dir, "update.apk")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            val magic = ByteArray(4)
            var magicRead = 0

            val job = currentCoroutineContext().job
            executeCancellable(http.newCall(Request.Builder().url(apkUrl).build()), job) { r ->
                check(r.isSuccessful) { "Download failed (${r.code})" }
                val body = r.body ?: error("Empty download")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    tmp.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            job.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            if (magicRead < 4) {
                                val copy = minOf(4 - magicRead, n)
                                System.arraycopy(buf, 0, magic, magicRead, copy)
                                magicRead += copy
                            }
                            digest.update(buf, 0, n)
                            o.write(buf, 0, n)
                            done += n
                            onProgress(if (total > 0) done.toFloat() / total else -1f)
                        }
                    }
                }
                check(done > 0L) { "Downloaded update is empty." }
                check(total <= 0L || done == total) { "Incomplete download ($done of $total bytes)." }
            }

            check(magicRead == 4 && isZipHeader(magic)) {
                "Downloaded file is not a valid APK package."
            }

            if (checksumUrl != null) {
                val actualSha256 = digest.digest().toHex()
                val expectedSha256 = fetchExpectedSha256(checksumUrl, apkFileNameFromUrl(apkUrl))
                check(expectedSha256.equals(actualSha256, ignoreCase = true)) {
                    "Update checksum verification failed; please retry download."
                }
            }

            verifyInstallableApk(context, tmp)
            if (out.exists()) out.delete()
            check(tmp.renameTo(out)) { "Could not stage downloaded update." }
            out
        } catch (t: Throwable) {
            tmp.delete()
            out.delete()
            throw t
        }
    }

    /** Opens Android's installer for [apk]; it installs over this app when the signing key matches. */
    fun install(context: Context, apk: File) {
        check(apk.isFile && apk.length() > 0L) { "Update file is missing; please download again." }
        verifyInstallableApk(context, apk)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            error("No installer found on this phone")
        }
    }

    private suspend fun fetchExpectedSha256(checksumUrl: String, targetFileName: String?): String {
        val job = currentCoroutineContext().job
        val text = executeCancellable(http.newCall(Request.Builder().url(checksumUrl).build()), job) { r ->
            check(r.isSuccessful) { "Could not verify APK checksum (${r.code})." }
            r.body?.string().orEmpty()
        }
        return parseExpectedSha256(text, targetFileName)
            ?: error("Release checksums.txt has no entry for ${targetFileName ?: "APK"}.")
    }

    private fun <T> executeCancellable(
        call: Call,
        job: kotlinx.coroutines.Job,
        block: (okhttp3.Response) -> T
    ): T {
        val handle = job.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        return try {
            call.execute().use { response -> block(response) }
        } catch (t: Throwable) {
            job.ensureActive()
            throw t
        } finally {
            handle.dispose()
        }
    }

    private fun verifyInstallableApk(context: Context, apk: File) {
        val pm = context.packageManager
        val archiveInfo = getArchivePackageInfo(pm, apk.absolutePath)
            ?: error("Downloaded file could not be parsed as an Android APK.")
        val installedInfo = getInstalledPackageInfo(pm, context.packageName)
            ?: return

        checkApkCompatibility(
            installedPackageName = context.packageName,
            installedVersionCode = longVersionCode(installedInfo),
            installedSignersSha256 = signingDigests(installedInfo),
            archivePackageName = archiveInfo.packageName,
            archiveVersionCode = longVersionCode(archiveInfo),
            archiveSignersSha256 = signingDigests(archiveInfo)
        )
    }

    private fun getArchivePackageInfo(pm: PackageManager, path: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(signingQueryFlag().toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, signingQueryFlag())
        }
    }

    private fun getInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(signingQueryFlag().toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, signingQueryFlag())
        }
    }.getOrNull()

    private fun signingQueryFlag(): Int =
        // Android 9 and 10 read no certificates from a downloaded APK unless the old flag is there too.
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        else PackageManager.GET_SIGNATURES

    private fun longVersionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()

    private fun signingDigests(info: PackageInfo): Set<String> {
        val rawSignatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                if (si.hasMultipleSigners()) si.apkContentsSigners
                else si.signingCertificateHistory?.takeIf { it.isNotEmpty() } ?: si.apkContentsSigners
            }
        } else {
            null
        } ?: legacySignatures(info)

        if (rawSignatures.isNullOrEmpty()) return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return rawSignatures.mapTo(linkedSetOf()) { sig -> md.digest(sig.toByteArray()).toHex() }
    }

    @Suppress("DEPRECATION")
    private fun legacySignatures(info: PackageInfo) = info.signatures

    internal fun isZipHeader(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()

    internal fun apkFileNameFromUrl(apkUrl: String): String? =
        apkUrl.substringBefore('?').substringBefore('#').substringAfterLast('/').takeIf { it.isNotBlank() }

    internal fun parseExpectedSha256(checksumsText: String, targetFileName: String?): String? {
        val entries = checksumsText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val match = Regex("""^([a-fA-F0-9]{64})\s+\*?(.+)$""").matchEntire(line) ?: return@mapNotNull null
                val digest = match.groupValues[1].lowercase()
                val file = match.groupValues[2].trim().substringAfterLast('/')
                file to digest
            }
            .toList()
        if (entries.isEmpty()) return null
        if (targetFileName != null) {
            return entries.firstOrNull { it.first.equals(targetFileName, ignoreCase = true) }?.second
        }
        return entries.singleOrNull { it.first.endsWith(".apk", ignoreCase = true) }?.second
    }

    internal fun checkApkCompatibility(
        installedPackageName: String,
        installedVersionCode: Long,
        installedSignersSha256: Set<String>,
        archivePackageName: String?,
        archiveVersionCode: Long,
        archiveSignersSha256: Set<String>
    ) {
        check(archivePackageName == installedPackageName) {
            "Update package ID ($archivePackageName) doesn't match this app ($installedPackageName)."
        }
        check(archiveVersionCode >= installedVersionCode) {
            "Installed build (code $installedVersionCode) is newer than this release (code $archiveVersionCode)."
        }
        check(archiveSignersSha256.isNotEmpty()) {
            "Downloaded APK has no valid signing certificate."
        }
        if (installedSignersSha256.isNotEmpty()) {
            check(installedSignersSha256.intersect(archiveSignersSha256).isNotEmpty()) {
                "Signing key mismatch with installed build (e.g. a local debug build). Export a .pwbackup first, uninstall this build, then install the GitHub APK directly."
            }
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
