package com.example.platform.update

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AppUpdaterTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun parseReleasesJsonSelectsReleaseApkAndChecksumsAsset() {
        val raw = """
            [
              {
                "tag_name": "v1.0.37",
                "name": "OpenFinance v1.0.37",
                "body": "### What's new\n- Fix updater",
                "published_at": "2026-12-07T16:30:00Z",
                "html_url": "https://github.com/SutharShantanu/OpenFinance/releases/tag/v1.0.37",
                "assets": [
                  {"name": "checksums.txt", "browser_download_url": "https://example.test/checksums.txt"},
                  {"name": "other.apk", "browser_download_url": "https://example.test/other.apk"},
                  {"name": "OpenFinance-v1.0.37.apk", "browser_download_url": "https://example.test/OpenFinance-v1.0.37.apk"}
                ]
              }
            ]
        """.trimIndent()

        val releases = GitHubReleases.parseReleasesJson(raw)
        assertEquals(1, releases.size)
        val r = releases.single()
        assertEquals("v1.0.37", r.tag)
        assertEquals("https://example.test/OpenFinance-v1.0.37.apk", r.apkUrl)
        assertEquals("https://example.test/checksums.txt", r.checksumUrl)
    }

    @Test
    fun parseExpectedSha256MatchesExactApkAndRejectsMissing() {
        val digestA = "a".repeat(64)
        val digestB = "b".repeat(64)
        val txt = """
            $digestA  OpenFinance-v1.0.37.apk
            $digestB *OpenFinance-v1.0.37.aab
        """.trimIndent()

        assertEquals(digestA, AppUpdater.parseExpectedSha256(txt, "OpenFinance-v1.0.37.apk"))
        assertEquals(digestB, AppUpdater.parseExpectedSha256(txt, "OpenFinance-v1.0.37.aab"))
        assertNull(AppUpdater.parseExpectedSha256(txt, "OpenFinance-v1.0.38.apk"))
        assertNull(AppUpdater.parseExpectedSha256("not-a-hash  file.apk", "file.apk"))
    }

    @Test
    fun isZipHeaderDetectsApkMagicBytesAndRejectsHtml() {
        assertTrue(AppUpdater.isZipHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14)))
        assertFalse(AppUpdater.isZipHeader("<!DOCTYPE html>".toByteArray()))
        assertFalse(AppUpdater.isZipHeader(byteArrayOf(0x50, 0x4B)))
    }

    @Test
    fun checkApkCompatibilityGuardsPackageDowngradeAndSigningMismatch() {
        val certA = "11".repeat(32)
        val certB = "22".repeat(32)

        // Valid upgrade
        AppUpdater.checkApkCompatibility(
            installedPackageName = "com.example.app",
            installedVersionCode = 1L,
            installedSignersSha256 = setOf(certA),
            archivePackageName = "com.example.app",
            archiveVersionCode = 2037L,
            archiveSignersSha256 = setOf(certA)
        )

        // Package ID mismatch
        runCatching {
            AppUpdater.checkApkCompatibility("com.example.app", 1L, setOf(certA), "com.other.app", 2L, setOf(certA))
        }.let { assertTrue(it.isFailure) }

        // Version downgrade
        runCatching {
            AppUpdater.checkApkCompatibility("com.example.app", 2040L, setOf(certA), "com.example.app", 2037L, setOf(certA))
        }.let { assertTrue(it.isFailure) }

        // Unsigned archive
        runCatching {
            AppUpdater.checkApkCompatibility("com.example.app", 1L, setOf(certA), "com.example.app", 2037L, emptySet())
        }.let { assertTrue(it.isFailure) }

        // Signing key mismatch
        val mismatch = runCatching {
            AppUpdater.checkApkCompatibility("com.example.app", 1L, setOf(certA), "com.example.app", 2037L, setOf(certB))
        }
        assertTrue(mismatch.isFailure)
        assertTrue(mismatch.exceptionOrNull()?.message?.contains("Signing key mismatch", ignoreCase = true) == true)
    }

    @Test
    fun downloadRejectsHtmlAndTruncatedPayloadsAndLeavesNoCachedApk() = runBlocking {
        val ctx = context()
        val cacheDir = File(ctx.cacheDir, "updates")

        // 1. HTML error page disguised as .apk
        val htmlBody = "<html>Not APK!</html>"
        serveOnce("HTTP/1.1 200 OK\r\nContent-Length: ${htmlBody.length}\r\nConnection: close\r\n\r\n$htmlBody") { baseUrl ->
            try {
                AppUpdater.download(ctx, "$baseUrl/OpenFinance-v1.0.37.apk") {}
                fail("Expected non-APK payload to be rejected")
            } catch (e: IllegalStateException) {
                assertTrue(e.message.orEmpty().contains("valid APK", ignoreCase = true))
            }
        }
        assertFalse(File(cacheDir, "update.apk").exists())
        assertFalse(File(cacheDir, "update.apk.tmp").exists())

        // 2. Truncated stream (declares 100 bytes, sends 8)
        serveOnceBytes(
            headers = "HTTP/1.1 200 OK\r\nContent-Length: 100\r\nConnection: close\r\n\r\n",
            body = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3, 4)
        ) { baseUrl ->
            try {
                AppUpdater.download(ctx, "$baseUrl/OpenFinance-v1.0.37.apk") {}
                fail("Expected truncated APK payload to be rejected")
            } catch (e: Exception) {
                assertTrue(e is java.io.IOException || e is IllegalStateException)
            }
        }
        assertFalse(File(cacheDir, "update.apk").exists())
        assertFalse(File(cacheDir, "update.apk.tmp").exists())
    }

    @Test
    fun downloadRejectsChecksumMismatchAgainstChecksumsTxt() = runBlocking {
        val ctx = context()
        val zipBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x00, 0x00)
        val wrongHash = "f".repeat(64)
        val actualHash = MessageDigest.getInstance("SHA-256").digest(zipBytes).joinToString("") { "%02x".format(it) }
        check(wrongHash != actualHash)

        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            val t = thread {
                repeat(2) {
                    server.accept().use { sock ->
                        val reqLine = sock.getInputStream().bufferedReader().readLine().orEmpty()
                        val out = sock.getOutputStream()
                        if (reqLine.contains("checksums.txt")) {
                            val txt = "$wrongHash  OpenFinance-v1.0.37.apk\n".toByteArray()
                            out.write("HTTP/1.1 200 OK\r\nContent-Length: ${txt.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(txt)
                        } else {
                            out.write("HTTP/1.1 200 OK\r\nContent-Length: ${zipBytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(zipBytes)
                        }
                        out.flush()
                    }
                }
            }
            val baseUrl = "http://127.0.0.1:${server.localPort}"
            try {
                AppUpdater.download(ctx, "$baseUrl/OpenFinance-v1.0.37.apk", "$baseUrl/checksums.txt") {}
                fail("Expected checksum mismatch error")
            } catch (e: IllegalStateException) {
                assertTrue(e.message.orEmpty().contains("checksum", ignoreCase = true))
            } finally {
                t.join(2000)
            }
        }
    }

    @Test
    fun downloadCancellationAbortsInFlightStreamAndCleansStagingFiles() = runBlocking {
        val ctx = context()
        val cacheDir = File(ctx.cacheDir, "updates")
        val started = CompletableDeferred<Unit>()
        ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).use { server ->
            val serverThread = thread {
                runCatching {
                    server.accept().use { sock ->
                        sock.getInputStream().bufferedReader().readLine()
                        val out = sock.getOutputStream()
                        out.write("HTTP/1.1 200 OK\r\nContent-Length: 1000000\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
                        out.flush()
                        started.complete(Unit)
                        Thread.sleep(5_000)
                    }
                }
            }
            val baseUrl = "http://127.0.0.1:${server.localPort}"
            var caughtCancellation = false
            val job = launch {
                try {
                    AppUpdater.download(ctx, "$baseUrl/OpenFinance-v1.0.37.apk") {}
                } catch (_: CancellationException) {
                    caughtCancellation = true
                }
            }
            started.await()
            job.cancel("User dismissed update sheet")
            job.join()
            serverThread.join(1000)
            assertTrue(caughtCancellation)
            assertFalse(File(cacheDir, "update.apk").exists())
            assertFalse(File(cacheDir, "update.apk.tmp").exists())
        }
    }

    private fun serveOnce(rawResponse: String, block: suspend (String) -> Unit) =
        serveOnceBytes("", rawResponse.toByteArray(), block)

    private fun serveOnceBytes(headers: String, body: ByteArray, block: suspend (String) -> Unit) {
        ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).use { server ->
            val t = thread {
                server.accept().use { sock ->
                    sock.getInputStream().bufferedReader().readLine()
                    val out = sock.getOutputStream()
                    if (headers.isNotEmpty()) out.write(headers.toByteArray())
                    out.write(body)
                    out.flush()
                }
            }
            try {
                runBlocking { block("http://127.0.0.1:${server.localPort}") }
            } finally {
                t.join(2000)
            }
        }
    }
}
