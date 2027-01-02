package com.example.platform.google

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Base64
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.DefaultWorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import com.example.AppContainer
import com.example.OpenFinanceApp
import com.example.core.security.KeystoreCryptoManager
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.platform.auth.GoogleAccount
import com.example.platform.backup.DriveBackup
import com.example.platform.backup.DriveBackupWorker
import com.example.platform.drive.SalarySlips
import com.example.platform.email.GmailStatements
import com.example.syncEmailStatementsNow
import com.example.ui.screens.security.SecurityScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.theme.OpenFinanceTheme
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Timeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

/**
 * An imitation of the few Google endpoints the app calls. No request leaves the computer: every OkHttp call in
 * these tests ends here, and an address that isn't imitated fails the call. This shows how the app reacts to
 * the answers written below, not that Google really gives them.
 */
internal object FakeGoogle {
    const val TOKEN = "valid-token"
    private const val FOLDER = "application/vnd.google-apps.folder"

    class DriveFile(val id: String, val name: String, val mime: String, val parent: String, var bytes: ByteArray = ByteArray(0), val trashed: Boolean = false)
    class Mail(val id: String, val from: String, val subject: String, val pdf: ByteArray, val receivedMillis: Long)

    enum class Consent { GRANTED, NEEDED, FAILS }

    var consent = Consent.GRANTED
    var token = TOKEN
    var offline = false
    var pageSize = 100
    val drive = mutableListOf<DriveFile>()
    val mails = mutableListOf<Mail>()
    /** Requests whose path contains a key answer with its HTTP code. */
    val failures = mutableMapOf<String, Int>()
    /** "GET /drive/v3/files/x" and so on, in order. */
    val calls = mutableListOf<String>()
    val sentBodies = mutableListOf<String>()

    fun reset() {
        consent = Consent.GRANTED; token = TOKEN; offline = false; pageSize = 100
        drive.clear(); mails.clear(); failures.clear(); calls.clear(); sentBodies.clear()
    }

    fun folder(id: String, name: String, parent: String = "root") { drive += DriveFile(id, name, FOLDER, parent) }
    fun pdf(id: String, name: String, parent: String, bytes: ByteArray) { drive += DriveFile(id, name, "application/pdf", parent, bytes) }
    val backups get() = drive.filter { it.parent == "appDataFolder" }

    fun answer(request: Request): Response {
        val url = request.url
        val path = url.encodedPath
        calls += "${request.method} $path"
        if (offline) throw UnknownHostException("Unable to resolve host \"${url.host}\"")
        val body = request.body?.let { b -> Buffer().also(b::writeTo).readUtf8() }
        body?.let { sentBodies += it }
        failures.entries.firstOrNull { it.key in path }?.let { return response(request, it.value, ByteArray(0)) }
        if (url.host == "oauth2.googleapis.com" && path == "/revoke") return json(request, JSONObject())
        if (request.header("Authorization") != "Bearer $TOKEN") return response(request, 401, ByteArray(0))
        return when {
            path == "/oauth2/v3/userinfo" -> json(request, JSONObject().put("name", "Test Person").put("email", "person@example.test").put("picture", ""))
            path == "/drive/v3/files" -> list(request)
            path.startsWith("/drive/v3/files/") -> {
                check(url.queryParameter("alt") == "media")
                drive.firstOrNull { it.id == path.substringAfterLast('/') }?.let { response(request, 200, it.bytes) } ?: response(request, 404, ByteArray(0))
            }
            path == "/upload/drive/v3/files" && request.method == "POST" -> {
                // Two parts: the file's details, then its content.
                val parts = body!!.split("--" + request.body!!.contentType()!!.parameter("boundary")).map { it.substringAfter("\r\n\r\n", "").trim() }.filter { it.isNotEmpty() }
                val meta = JSONObject(parts[0])
                drive += DriveFile("backup-${drive.size}", meta.getString("name"), "application/json", meta.getJSONArray("parents").getString(0), parts[1].toByteArray())
                json(request, JSONObject().put("modifiedTime", "2027-01-02T03:04:05.000Z"))
            }
            path.startsWith("/upload/drive/v3/files/") && request.method == "PATCH" -> {
                drive.first { it.id == path.substringAfterLast('/') }.bytes = body!!.toByteArray()
                json(request, JSONObject().put("modifiedTime", "2027-01-03T03:04:05.000Z"))
            }
            path == "/gmail/v1/users/me/messages" -> json(request, JSONObject().put("messages", JSONArray(mails.map { JSONObject().put("id", it.id) })))
            "/attachments/" in path -> {
                val mail = mails.first { "/messages/${it.id}/" in path }
                json(request, JSONObject().put("data", Base64.encodeToString(mail.pdf, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
            }
            path.startsWith("/gmail/v1/users/me/messages/") -> {
                val mail = mails.first { it.id == path.substringAfterLast('/') }
                fun header(name: String, value: String) = JSONObject().put("name", name).put("value", value)
                val pdf = JSONObject().put("filename", "statement.pdf").put("mimeType", "application/pdf").put("body", JSONObject().put("attachmentId", "a1"))
                json(
                    request, JSONObject().put("internalDate", mail.receivedMillis.toString()).put(
                        "payload", JSONObject().put("headers", JSONArray(listOf(header("From", mail.from), header("Subject", mail.subject))))
                            .put("parts", JSONArray(listOf(JSONObject().put("mimeType", "text/plain").put("filename", ""), pdf)))
                    )
                )
            }
            else -> throw IOException("Not imitated: ${request.method} $url")
        }
    }

    private fun list(request: Request): Response {
        val q = request.url.queryParameter("q")!!
        val found = drive.filter { f ->
            when {
                request.url.queryParameter("spaces") == "appDataFolder" -> f.parent == "appDataFolder" && q == "name='${f.name}'"
                f.parent == "appDataFolder" || (f.trashed && "trashed=false" in q) -> false
                " in parents" in q -> q.startsWith("'${f.parent}' in parents")
                else -> f.mime == FOLDER && Regex("name contains '([^']+)'").findAll(q).any { it.groupValues[1] in f.name }
            }
        }
        val from = request.url.queryParameter("pageToken")?.toInt() ?: 0
        val answer = JSONObject().put("files", JSONArray(found.drop(from).take(pageSize).map { JSONObject().put("id", it.id).put("name", it.name).put("mimeType", it.mime) }))
        if (from + pageSize < found.size) answer.put("nextPageToken", "${from + pageSize}")
        return json(request, answer)
    }

    private fun json(request: Request, o: JSONObject) = response(request, 200, o.toString().toByteArray())
    private fun response(request: Request, code: Int, bytes: ByteArray) = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
        .code(code).message("").body(bytes.toResponseBody("application/octet-stream".toMediaType())).build()

    fun authorize(): Task<AuthorizationResult> = when (consent) {
        Consent.GRANTED -> Tasks.forResult(AuthorizationResult(null, token, null, emptyList(), null, null))
        Consent.NEEDED -> Tasks.forResult(
            AuthorizationResult(
                null, null, null, emptyList(), null,
                PendingIntent.getActivity(ApplicationProvider.getApplicationContext(), 0, Intent("consent"), PendingIntent.FLAG_IMMUTABLE)
            )
        )
        Consent.FAILS -> Tasks.forException(IOException("No Google services"))
    }
}

@Implements(OkHttpClient::class)
internal class ShadowHttp {
    @Implementation
    fun newCall(request: Request): Call = object : Call {
        override fun execute() = FakeGoogle.answer(request)
        override fun request() = request
        override fun enqueue(responseCallback: Callback) = error("Not used")
        override fun cancel() = Unit
        override fun isExecuted() = false
        override fun isCanceled() = false
        override fun timeout() = Timeout.NONE
        override fun clone() = this
    }
}

@Implements(Identity::class)
internal class ShadowIdentity {
    companion object {
        @JvmStatic
        @Implementation
        fun getAuthorizationClient(context: Context): AuthorizationClient = Proxy.newProxyInstance(
            AuthorizationClient::class.java.classLoader, arrayOf(AuthorizationClient::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "authorize" -> FakeGoogle.authorize()
                "getAuthorizationResultFromIntent" -> AuthorizationResult(null, FakeGoogle.TOKEN, null, emptyList(), null, null)
                else -> error("Not imitated: ${method.name}")
            }
        } as AuthorizationClient
    }
}

/** The Android Keystore doesn't exist here, so its key is an ordinary one. */
@Implements(KeystoreCryptoManager::class)
internal class ShadowKeystore {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")

    @Implementation
    fun encryptBytes(plainBytes: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, key); iv + doFinal(plainBytes) }

    @Implementation
    fun decryptBytes(combined: ByteArray): ByteArray? = runCatching {
        Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, combined, 0, 12)); doFinal(combined, 12, combined.size - 12) }
    }.getOrNull()
}

/** Google sign-in, Drive and Gmail against [FakeGoogle], with made-up documents. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp",
    instrumentedPackages = ["okhttp3", "com.google.android.gms.auth.api.identity", "com.example.core.security"],
    shadows = [ShadowHttp::class, ShadowIdentity::class, ShadowKeystore::class]
)
class GoogleServicesTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var app: AppContainer
    private lateinit var vm: SettingsViewModel
    private val repo get() = app.financeRepository
    private val prefs get() = app.preferencesRepository

    @Before
    fun setUp(): Unit = runBlocking {
        FakeGoogle.reset()
        PDFBoxResourceLoader.init(context)
        db = OpenFinanceDatabase.buildInMemory(context)
        app = AppContainer(context, databaseOverride = db)
        // The preferences file outlives a test, so start from known values.
        prefs.saveDriveBackupPassphrase(PASSPHRASE)
        prefs.setLastDriveBackup(""); prefs.setDriveBackupEnabled(false)
        prefs.setGmailConnected(false); prefs.setGmailStatus(""); prefs.setGmailCardAlertsEnabled(false)
        prefs.saveStatementIdentity("", ""); prefs.clearGoogleProfile()
        GmailStatements.clearCache(context)
        File(context.filesDir, "salary_slips").deleteRecursively()
        vm = viewModel(app)
    }

    @After
    fun tearDown() { vm.viewModelScope.cancel(); db.close(); FakeGoogle.reset() }

    private fun viewModel(c: AppContainer) = SettingsViewModel(
        c.financeRepository, c.preferencesRepository, syncSms = { null }, syncEmail = { c.syncEmailStatementsNow(context) },
        disconnectEmail = { withContext(Dispatchers.IO) { GmailStatements.disconnect(context) } }, isDecoy = c.isDecoy
    )

    private fun pdf(vararg lines: String, password: String? = null): ByteArray = ByteArrayOutputStream().also { out ->
        PDDocument().use { doc ->
            val page = PDPage().also(doc::addPage)
            PDPageContentStream(doc, page).use { c ->
                c.beginText(); c.setFont(PDType1Font.HELVETICA, 12f); c.setLeading(16f); c.newLineAtOffset(50f, 700f)
                lines.forEach { c.showText(it); c.newLine() }
                c.endText()
            }
            password?.let { doc.protect(StandardProtectionPolicy(it, it, AccessPermission())) }
            doc.save(out)
        }
    }.toByteArray()

    private fun october() = pdf("Salary Slip - October 2026", "Gross earnings 70,000.00", "Employee provident fund 5,040.00", "Net pay 64,760.00")
    private fun november() = pdf("Salary Slip - November 2026", "Gross earnings 73,000.00", "Employee provident fund 5,280.00", "Net pay 67,520.00")
    private fun statement(password: String? = null) = pdf(
        "Credit Card Statement", "Card number XXXX-XXXX-XXXX-0042", "Payment due date 15 December 2026", "Credit limit INR 150,000.00",
        "Previous balance 8,450.00", "Total amount due 12,375.50", "Minimum amount due 1,000.00", password = password
    )

    private fun mail(id: String, pdf: ByteArray, from: String = "Demo <statements@hdfcbank.example>") {
        FakeGoogle.mails += FakeGoogle.Mail(id, from, "TEST Credit Card Statement November 2026", pdf, NOV_30)
    }

    private fun twoPayslips() {
        FakeGoogle.folder("f1", "Salary Slips"); FakeGoogle.folder("f2", "2026", parent = "f1")
        FakeGoogle.pdf("oct", "Payslip Oct 2026.pdf", "f1", october())
        FakeGoogle.pdf("nov", "Payslip Nov 2026.pdf", "f2", november())
    }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    /** Does what the page does and returns the message the user then sees. */
    private fun message(model: SettingsViewModel = vm, until: (String) -> Boolean = { true }, action: () -> Unit): String {
        var last: String? = null
        val watch = model.viewModelScope.launch { model.uiState.collect { last = it.statusMessage } }
        model.showStatusMessage("before"); wait("the page") { last == "before" }
        model.clearMessage(); wait("an empty page") { last == null }
        action()
        wait("a message") { last?.let(until) == true }
        watch.cancel()
        return last!!
    }

    private fun wait(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!ok()) { check(System.currentTimeMillis() < end) { "Waited for $what" }; ShadowLooper.idleMainLooper(); Thread.sleep(10) }
    }

    private suspend fun account(id: String, name: String, paise: Long) =
        repo.saveAccount(AccountEntity(id = id, name = name, openingBalancePaise = paise, createdAt = 100L, updatedAt = 200L))

    // Sign-in and permissions

    @Test
    fun `only the documented permissions are asked for`() {
        fun scopes(r: AuthorizationRequest) = r.requestedScopes.map { it.scopeUri.substringAfterLast('/') }
        assertEquals(listOf("openid", "email", "profile"), scopes(GoogleAccount.authorizationRequest()))
        assertEquals(listOf("drive.readonly"), scopes(SalarySlips.authorizationRequest()))
        assertEquals(listOf("drive.appdata"), scopes(DriveBackup.authorizationRequest()))
        assertEquals(listOf("gmail.readonly"), scopes(GmailStatements.authorizationRequest()))
    }

    @Test
    fun `sign-in saves the profile, and a refused or offline one saves nothing`(): Unit = runBlocking {
        val failed = "Google sign-in failed. Check your connection and try again."
        assertEquals(failed, message { vm.onGoogleAuthorized(null) })
        assertEquals(failed, message { vm.onGoogleAuthorized("expired") })
        FakeGoogle.offline = true
        assertEquals(failed, message { vm.onGoogleAuthorized(FakeGoogle.TOKEN) })
        assertEquals("", prefs.preferences.first().googleEmail)
        FakeGoogle.offline = false
        assertEquals("Signed in as person@example.test", message { vm.onGoogleAuthorized(FakeGoogle.TOKEN) })
        assertEquals("person@example.test", prefs.preferences.first().googleEmail)
        message { vm.signOutGoogle() }
        assertEquals("", prefs.preferences.first().googleEmail)
    }

    // Payslips from Drive

    @Test
    fun `payslips are read from salary folders over several pages, without changing Drive`(): Unit = runBlocking {
        twoPayslips()
        FakeGoogle.folder("f9", "Holiday"); FakeGoogle.pdf("trip", "Payslip Sep 2026.pdf", "f9", october())
        FakeGoogle.drive += FakeGoogle.DriveFile("old", "Payslip Aug 2026.pdf", "application/pdf", "f1", october(), trashed = true)
        FakeGoogle.drive += FakeGoogle.DriveFile("note", "Payslip Jul 2026.txt", "text/plain", "f1")
        FakeGoogle.pageSize = 1
        val slips = io { SalarySlips.fetch(context, FakeGoogle.TOKEN, emptyList()) }.slips
        assertEquals(
            listOf(listOf<Any?>("2026-11", 67_520_00L, 73_000_00L, 5_280_00L), listOf<Any?>("2026-10", 64_760_00L, 70_000_00L, 5_040_00L)),
            slips.map { listOf(it.monthKey, it.netPaise, it.grossPaise, it.pfPaise) }
        )
        assertTrue("only reads", FakeGoogle.calls.all { it.startsWith("GET ") })
        assertFalse(FakeGoogle.calls.any { "trip" in it || "old" in it || "note" in it })
        FakeGoogle.calls.clear()
        assertEquals(slips, io { SalarySlips.fetch(context, FakeGoogle.TOKEN, emptyList()) }.slips)
        assertFalse("a slip already read isn't downloaded again", FakeGoogle.calls.any { it.endsWith("/oct") || it.endsWith("/nov") })
    }

    @Test
    fun `saved payslips stay when Drive can't be reached or access has ended`(): Unit = runBlocking {
        twoPayslips()
        assertEquals("Payslips up to date (2).", message { vm.fetchSalarySlips(context, FakeGoogle.TOKEN) })
        val saved = SalarySlips.cached(context)
        fun fetch(token: String?): String { wait("the last fetch") { !vm.slipsLoading.value }; return message { vm.fetchSalarySlips(context, token) } }
        assertEquals("Couldn't read payslips: Drive list failed (401)", fetch("expired"))
        FakeGoogle.failures["/drive/v3/files"] = 403
        assertEquals("Couldn't read payslips: Drive list failed (403)", fetch(FakeGoogle.TOKEN))
        FakeGoogle.failures.clear(); FakeGoogle.offline = true
        assertTrue(fetch(FakeGoogle.TOKEN).startsWith("Couldn't read payslips: Unable to resolve host"))
        assertEquals("Google Drive access wasn't granted.", fetch(null))
        assertEquals(2, saved.size)
        assertEquals(saved, SalarySlips.cached(context))
        assertTrue(saved.all { SalarySlips.pdfFile(context, it.fileId) != null })
    }

    @Test
    fun `quiet payslip sync asks for consent again and never goes online without it`() {
        listOf(FakeGoogle.Consent.NEEDED, FakeGoogle.Consent.FAILS).forEach {
            FakeGoogle.consent = it
            vm.slipsNeedConsent.value = false
            vm.autoSyncSlips(context)
            wait("consent to be asked for") { vm.slipsNeedConsent.value }
        }
        assertEquals(emptyList<String>(), FakeGoogle.calls)
        twoPayslips(); FakeGoogle.consent = FakeGoogle.Consent.GRANTED
        vm.autoSyncSlips(context)
        wait("payslips after access is back") { SalarySlips.cached(context).size == 2 }
        assertFalse(vm.slipsNeedConsent.value)
    }

    @Test
    fun `a locked payslip opens once its password is known`(): Unit = runBlocking {
        FakeGoogle.folder("f1", "Salary Slips")
        FakeGoogle.pdf("nov", "Payslip Nov 2026.pdf", "f1", pdf("Salary Slip - November 2026", "Net pay 67,520.00", password = "secret1"))
        val locked = io { SalarySlips.fetch(context, FakeGoogle.TOKEN, listOf("wrong")) }.slips.single()
        assertTrue(locked.locked && locked.netPaise == null)
        assertEquals(67_520_00L, io { SalarySlips.fetch(context, FakeGoogle.TOKEN, listOf("secret1")) }.slips.single().netPaise)
    }

    @Test
    fun `a sync says how many payslips failed, keeps the others and tries again`(): Unit = runBlocking {
        twoPayslips()
        fun fetch(): String { wait("the last fetch") { !vm.slipsLoading.value }; return message { vm.fetchSalarySlips(context, FakeGoogle.TOKEN) } }
        fun months() = SalarySlips.cached(context).map { it.monthKey }
        FakeGoogle.failures["/files/"] = 500
        assertEquals("2 payslips couldn't be downloaded, 0 available. Sync again to retry.", fetch())
        FakeGoogle.failures.clear(); FakeGoogle.failures["/files/nov"] = 500
        assertEquals("1 payslip couldn't be downloaded, 1 available. Sync again to retry.", fetch())
        assertEquals(listOf("2026-10"), months())
        FakeGoogle.failures.clear()
        assertEquals("Payslips up to date (2).", fetch())
        // A locked slip is downloaded again at each sync. It stays in the list when that fails.
        FakeGoogle.pdf("dec", "Payslip Dec 2026.pdf", "f1", pdf("Net pay 1.00", password = "secret1"))
        assertEquals("Payslips up to date (3).", fetch())
        FakeGoogle.failures["/files/dec"] = 500
        assertEquals("1 payslip couldn't be downloaded, 3 available. Sync again to retry.", fetch())
        assertEquals(listOf("2026-12", "2026-11", "2026-10"), months())
    }

    // Backup to Drive

    @Test
    fun `a Drive backup is one encrypted file that restores without duplicates`(): Unit = runBlocking {
        account("a1", "Secret Savings", 9_876_500L)
        assertTrue(message { vm.backupToDrive(FakeGoogle.TOKEN) }.startsWith("Encrypted backup uploaded"))
        account("a2", "Second", 100L)
        assertTrue(message { vm.backupToDrive(FakeGoogle.TOKEN) }.startsWith("Encrypted backup uploaded"))
        assertEquals("the second one replaces the first", 1, FakeGoogle.backups.size)
        assertFalse(FakeGoogle.sentBodies.any { "Secret Savings" in it || "9876500" in it || PASSPHRASE in it })
        assertEquals("2027-01-03T03:04:05.000Z", prefs.preferences.first().lastDriveBackup)
        assertTrue(prefs.preferences.first().driveBackupEnabled)

        io { db.clearAllTables() }
        repeat(2) { assertTrue(message { vm.restoreFromDrive(FakeGoogle.TOKEN) }.startsWith("Decrypted and merged")) }
        assertEquals(mapOf("Secret Savings" to 9_876_500L, "Second" to 100L), db.dao().getAccountsOnce().associate { it.name to it.openingBalancePaise })
        assertEquals(2, db.dao().getAccountsOnce().size)
    }

    @Test
    fun `a phone with another passphrase asks for the backup's and refuses a wrong one`(): Unit = runBlocking {
        account("a1", "Savings", 500L)
        message { vm.backupToDrive(FakeGoogle.TOKEN) }
        io { db.clearAllTables() }
        prefs.saveDriveBackupPassphrase("another passphrase")
        fun ask() {
            assertEquals("Enter the passphrase for this Google Drive backup.", message { vm.restoreFromDrive(FakeGoogle.TOKEN) })
            assertNotNull(vm.pendingDriveRestoreEnvelope.value)
        }
        ask()
        assertEquals("Drive restore failed: incorrect passphrase or corrupted backup.", message { vm.unlockAndRestoreDriveBackup("wrong one") })
        assertEquals(0, db.dao().getAccountsOnce().size)
        assertNotNull("the form stays open for another try", vm.pendingDriveRestoreEnvelope.value)
        assertEquals("That passphrase doesn't open this backup. Nothing was changed.", vm.driveUnlockProblem.value)
        FakeGoogle.calls.clear()
        assertTrue(message { vm.unlockAndRestoreDriveBackup(PASSPHRASE) }.startsWith("Decrypted and merged"))
        assertEquals("without asking Google again", emptyList<String>(), FakeGoogle.calls)
        assertNull(vm.pendingDriveRestoreEnvelope.value); assertNull(vm.driveUnlockProblem.value)
        io { db.clearAllTables() }
        ask()
        assertTrue(message { vm.unlockAndRestoreDriveBackup(PASSPHRASE) }.startsWith("Decrypted and merged"))
        assertEquals("Savings", db.dao().getAccountsOnce().single().name)
    }

    @Test
    fun `a Drive backup made with an older, shorter passphrase still opens`(): Unit = runBlocking {
        account("a1", "Savings", 500L)
        val json = io { repo.exportJsonBackupString() }
        io { DriveBackup.uploadEncrypted(FakeGoogle.TOKEN, json, "sixsix") }
        io { db.clearAllTables() }
        prefs.saveDriveBackupPassphrase("another passphrase")
        assertEquals("Enter the passphrase for this Google Drive backup.", message { vm.restoreFromDrive(FakeGoogle.TOKEN) })
        assertTrue(message { vm.unlockAndRestoreDriveBackup("sixsix") }.startsWith("Decrypted and merged"))
        assertEquals("Savings" to 500L, db.dao().getAccountsOnce().single().let { it.name to it.openingBalancePaise })
    }

    @Test
    fun `a failed Drive backup or restore leaves both copies as they were`(): Unit = runBlocking {
        account("a1", "Savings", 500L)
        assertEquals("No OpenFinance backup in this Google account yet.", message { vm.restoreFromDrive(FakeGoogle.TOKEN) })
        message { vm.backupToDrive(FakeGoogle.TOKEN) }
        val stored = FakeGoogle.backups.single().bytes
        val stamp = prefs.preferences.first().lastDriveBackup
        account("a2", "Second", 100L)
        suspend fun bothFail(token: String?, backup: String, restore: String) {
            val said = message { vm.backupToDrive(token) } to message { vm.restoreFromDrive(token) }
            assertTrue("$said", said.first.startsWith(backup) && said.second.startsWith(restore))
            assertTrue(stored.contentEquals(FakeGoogle.backups.single().bytes))
            assertEquals(stamp, prefs.preferences.first().lastDriveBackup)
            assertEquals(2, db.dao().getAccountsOnce().size)
        }
        bothFail(null, "Google Drive access was not granted.", "Google Drive access was not granted.")
        bothFail("expired", "Drive backup failed: Drive list failed (401)", "Drive restore failed: Drive list failed (401)")
        FakeGoogle.failures["/drive/v3/files/"] = 500 // the list still works, the transfer doesn't
        bothFail(FakeGoogle.TOKEN, "Drive backup failed: Drive upload failed (500)", "Drive restore failed: Drive download failed (500)")
        FakeGoogle.failures.clear(); FakeGoogle.offline = true
        bothFail(FakeGoogle.TOKEN, "Drive backup failed: Unable to resolve host", "Drive restore failed: Unable to resolve host")
        FakeGoogle.offline = false
        FakeGoogle.backups.single().bytes = "{\"accounts\": [damaged".toByteArray()
        assertTrue(message { vm.restoreFromDrive(FakeGoogle.TOKEN) }.startsWith("Drive restore failed"))
        assertEquals(2, db.dao().getAccountsOnce().size)
    }

    @Test
    fun `the daily Drive backup goes online only with access, and tries again after a failure`(): Unit = runBlocking {
        account("a1", "Savings", 500L)
        prefs.setDriveBackupEnabled(true)
        val host = OpenFinanceApp()
        ReflectionHelpers.callInstanceMethod<Any?>(ContextWrapper::class.java, host, "attachBaseContext", ReflectionHelpers.ClassParameter.from(Context::class.java, context))
        ReflectionHelpers.setField(host, "container", app)
        val executor = Executors.newSingleThreadExecutor()
        val params = WorkerParameters(
            UUID.randomUUID(), Data.EMPTY, emptyList(), WorkerParameters.RuntimeExtras(), 0, 0, executor, Dispatchers.IO,
            WorkManagerTaskExecutor(executor), DefaultWorkerFactory, { _, _, _ -> error("Not used") }, { _, _, _ -> error("Not used") }
        )
        suspend fun run() = io { DriveBackupWorker(host, params).doWork() }
        val retry = ListenableWorker.Result.retry()
        val done = ListenableWorker.Result.success()

        FakeGoogle.consent = FakeGoogle.Consent.NEEDED
        assertEquals(done, run())
        assertEquals("no access, no request", emptyList<String>(), FakeGoogle.calls)
        FakeGoogle.consent = FakeGoogle.Consent.GRANTED; FakeGoogle.offline = true
        assertEquals(retry, run())
        assertEquals("", prefs.preferences.first().lastDriveBackup)
        FakeGoogle.offline = false
        assertEquals(done, run())
        assertEquals(1, FakeGoogle.backups.size)
        assertEquals("2027-01-02T03:04:05.000Z", prefs.preferences.first().lastDriveBackup)
        executor.shutdown()
    }

    /** Android may rebuild the page while Google's permission page is open, for example on rotation. */
    @Test
    fun `a restore stays a restore when the page is rebuilt during consent`(): Unit = runBlocking {
        account("a1", "From Drive", 500L)
        message { vm.backupToDrive(FakeGoogle.TOKEN) }
        io { db.clearAllTables() }
        account("b1", "On this phone", 1L)
        val stored = FakeGoogle.backups.single().bytes
        FakeGoogle.calls.clear(); FakeGoogle.consent = FakeGoogle.Consent.NEEDED

        var asked: Int? = null
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) { asked = requestCode }
        }
        val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { OpenFinanceTheme(darkTheme = false, dynamicColor = false) { SecurityScreen(vm, {}, {}, {}, {}) } }
        }
        fun tap(tag: String) {
            if (rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
            rule.onNodeWithTag(tag).performClick(); rule.waitForIdle()
        }
        tap("security_drive"); tap("drive_restore")
        rule.waitUntil(15_000) { rule.waitForIdle(); asked != null }
        restoration.emulateSavedInstanceStateRestore()
        rule.runOnUiThread { registry.dispatchResult(asked!!, Activity.RESULT_OK, Intent()) }
        rule.waitUntil(15_000) { rule.waitForIdle(); FakeGoogle.calls.any { "upload" in it } || runBlocking { db.dao().getAccountsOnce().size == 2 } }
        assertTrue("nothing is uploaded: ${FakeGoogle.calls}", FakeGoogle.calls.all { it.startsWith("GET ") })
        assertTrue(stored.contentEquals(FakeGoogle.backups.single().bytes))
    }

    // Statements from Gmail

    @Test
    fun `a statement e-mail becomes a card once, without changing the mailbox`(): Unit = runBlocking {
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_SMS)
        mail("m1", statement())
        mail("m2", statement(), from = "hdfcbank <someone@other.example>")
        assertTrue(io { app.syncEmailStatementsNow(context) }.startsWith("1 of 1 statements read"))
        fun card() = runBlocking { db.dao().getCreditCardsOnce().single { !it.isDeleted } }
        val card = card()
        assertEquals(listOf<Any>("0042", 150_000_00L, 12_375_50L, 1_000_00L), listOf(card.lastFourDigits, card.creditLimitPaise, card.statementBalancePaise, card.minimumDuePaise))
        val read = GmailStatements.cardStatements(context, "0042").single()
        assertEquals("15 Dec 2026", java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.US).format(read.dueDateMillis!!))
        FakeGoogle.calls.clear()
        assertTrue(io { app.syncEmailStatementsNow(context) }.startsWith("1 of 1 statements read"))
        assertEquals(card.id, card().id)
        assertFalse("already read", FakeGoogle.calls.any { "/messages/m1" in it })
        assertTrue("only reads", FakeGoogle.calls.all { it.startsWith("GET ") })
        assertFalse("the cache isn't readable", File(context.filesDir, "email_statements_v9.enc").readBytes().toString(Charsets.ISO_8859_1).contains("0042"))
    }

    @Test
    fun `without SMS access the status says the statements were not added`(): Unit = runBlocking {
        suspend fun status() = io { app.syncEmailStatementsNow(context) }.substringBefore(" · ")
        suspend fun cards() = db.dao().getCreditCardsOnce().count { !it.isDeleted }
        assertEquals("0 of 0 statements read", status())
        mail("m1", statement())
        assertEquals("1 of 1 statements read, but not added to your records. Allow SMS access to add them", status())
        assertEquals(0, cards())
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_SMS)
        assertEquals("the saved statement is added once access is there", "1 of 1 statements read", status())
        assertEquals(1, cards())
    }

    @Test
    fun `a locked statement opens after the name and birth date are added`(): Unit = runBlocking {
        mail("m1", statement(password = "ALEX0102"))
        assertTrue(io { app.syncEmailStatementsNow(context) }.startsWith("0 of 1 statements read, 1 locked"))
        assertEquals(setOf("HDFCBK"), prefs.preferences.first().lockedStatementBanks)
        prefs.saveStatementIdentity("Alex Morgan", "01021990")
        assertTrue(io { app.syncEmailStatementsNow(context) }.startsWith("1 of 1 statements read"))
        assertEquals(emptySet<String>(), prefs.preferences.first().lockedStatementBanks)
    }

    @Test
    fun `statements already read stay when Gmail can't be reached or access has ended`(): Unit = runBlocking {
        mail("m1", statement())
        io { app.syncEmailStatementsNow(context) }
        suspend fun fails(text: String) {
            val status = io { app.syncEmailStatementsNow(context) }
            assertTrue(status, status.startsWith(text))
            assertEquals(status, prefs.preferences.first().gmailStatus)
            assertEquals(1, GmailStatements.cardStatements(context, "0042").size)
        }
        FakeGoogle.token = "expired"; fails("Gmail access expired. Tap Connect Gmail.")
        FakeGoogle.consent = FakeGoogle.Consent.NEEDED; fails("Gmail access needs renewing. Tap Connect Gmail.")
        FakeGoogle.consent = FakeGoogle.Consent.FAILS; fails("Email sync failed")
        FakeGoogle.consent = FakeGoogle.Consent.GRANTED; FakeGoogle.token = FakeGoogle.TOKEN
        FakeGoogle.failures["/gmail/"] = 403; fails("Email sync failed: Gmail API 403")
        FakeGoogle.failures.clear(); FakeGoogle.offline = true; fails("Email sync failed: Unable to resolve host")
        FakeGoogle.offline = false
        assertTrue("works again after reconnecting", io { app.syncEmailStatementsNow(context) }.startsWith("1 of 1 statements read"))
    }

    @Test
    fun `disconnecting asks Google to end access and removes the statements, also offline`(): Unit = runBlocking {
        mail("m1", statement())
        listOf(false, true).forEach { offline ->
            FakeGoogle.offline = false
            message(until = { it.startsWith("1 of 1") }) { vm.onGmailAuthorized() }
            assertTrue(prefs.preferences.first().gmailConnected)
            assertEquals(1, GmailStatements.cachedMessages(context).size)
            FakeGoogle.calls.clear(); FakeGoogle.offline = offline
            assertEquals("Gmail disconnected and cached statements removed.", message { vm.disconnectGmail() })
            assertEquals(listOf("POST /revoke"), FakeGoogle.calls)
            assertEquals(emptyList<Any>(), GmailStatements.cachedMessages(context))
            assertFalse(prefs.preferences.first().gmailConnected)
        }
    }

    @Test
    fun `the decoy profile never contacts Google`(): Unit = runBlocking {
        val decoy = AppContainer(context, isDecoy = true, databaseOverride = db)
        val model = viewModel(decoy)
        val refused = "Not available in this profile."
        assertEquals(refused, message(model) { model.backupToDrive(FakeGoogle.TOKEN, PASSPHRASE) })
        assertEquals(refused, message(model) { model.restoreFromDrive(FakeGoogle.TOKEN) })
        assertEquals(refused, message(model) { model.onGmailAuthorized() })
        assertEquals(refused, message(model) { model.syncEmailStatements() })
        assertEquals(refused, decoy.syncEmailStatementsNow(context))
        model.fetchSalarySlips(context, FakeGoogle.TOKEN); model.autoSyncSlips(context); model.loadCachedSlips(context)
        repeat(20) { ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        assertEquals(emptyList<String>(), FakeGoogle.calls)
        assertNull(model.pendingDriveRestoreEnvelope.value)
        model.viewModelScope.cancel()
    }

    private companion object {
        const val PASSPHRASE = "drive test passphrase"
        const val NOV_30 = 1_796_000_000_000L
    }
}
