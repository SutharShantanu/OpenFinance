package com.example.core.security

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DatabaseHealthStatus
import com.example.data.local.DatabaseIntegrityChecker
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import java.nio.ByteBuffer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class OfbakAndSecurityTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun ofbakRoundTripPreservesHeaderAndPayloadWithUniqueSaltAndNonce() {
        val plain = """{"formatVersion":2,"accounts":[{"id":"a1"}]}"""
        val archive1 = OfbakArchiveManager.createArchive(plain, "strong-passphrase-2026", iterations = 100_000)
        val archive2 = OfbakArchiveManager.createArchive(plain, "strong-passphrase-2026", iterations = 100_000)

        assertTrue(OfbakArchiveManager.isOfbakArchive(archive1))
        val (h1, out1) = OfbakArchiveManager.openArchive(archive1, "strong-passphrase-2026")
        val (h2, out2) = OfbakArchiveManager.openArchive(archive2, "strong-passphrase-2026")

        assertEquals(plain, out1)
        assertEquals(plain, out2)
        assertEquals(OfbakArchiveManager.KDF_PBKDF2_SHA256, h1.kdf)
        assertEquals(100_000, h1.iterations)
        assertEquals(OfbakArchiveManager.CURRENT_DB_SCHEMA_VERSION, h1.dbSchemaVersion)
        assertNotEquals(h1.saltBase64, h2.saltBase64)
        assertNotEquals(h1.nonceBase64, h2.nonceBase64)
    }

    @Test(expected = OfbakException.WrongPasswordOrTampered::class)
    fun ofbakRejectsWrongPassword() {
        val archive = OfbakArchiveManager.createArchive("{}", "correct-pass-1", iterations = 100_000)
        OfbakArchiveManager.openArchive(archive, "wrong-pass-2")
    }

    @Test(expected = OfbakException.WrongPasswordOrTampered::class)
    fun ofbakDetectsTamperedHeaderViaAad() {
        val archive = OfbakArchiveManager.createArchive("{}", "correct-pass-1", iterations = 100_000)
        val copy = archive.copyOf()
        // Flip a byte inside the JSON header (e.g., createdAtMillis digit)
        val headerLen = ByteBuffer.wrap(copy, 4, 4).int
        val headerStr = String(copy, 8, headerLen, Charsets.UTF_8)
        val idx = headerStr.indexOf("createdAtMillis")
        assertTrue(idx > 0)
        val targetPos = 8 + headerLen - 4
        copy[targetPos] = (copy[targetPos].toInt() xor 0x01).toByte()
        OfbakArchiveManager.openArchive(copy, "correct-pass-1")
    }

    @Test(expected = OfbakException.WrongPasswordOrTampered::class)
    fun ofbakDetectsTamperedCiphertext() {
        val archive = OfbakArchiveManager.createArchive("""{"a":1}""", "correct-pass-1", iterations = 100_000)
        val copy = archive.copyOf()
        copy[copy.lastIndex] = (copy[copy.lastIndex].toInt() xor 0xFF).toByte()
        OfbakArchiveManager.openArchive(copy, "correct-pass-1")
    }

    @Test(expected = OfbakException.UnsupportedSchema::class)
    fun ofbakRejectsUnsupportedSchemaVersion() {
        OfbakArchiveManager.createArchive("{}", "correct-pass-1", payloadSchemaVersion = 99, iterations = 100_000)
    }

    @Test(expected = OfbakException.PasswordMismatch::class)
    fun ofbakPasswordConfirmationMustMatch() {
        OfbakArchiveManager.validatePasswordPair("strong-pass-1", "strong-pass-2")
    }

    @Test(expected = OfbakException.PasswordTooWeak::class)
    fun ofbakRejectsWeakPassword() {
        OfbakArchiveManager.validatePasswordPair("1234", "1234")
    }

    @Test
    fun pbkdf2BenchmarkReturnsBoundedIterationCount() {
        val result = OfbakArchiveManager.benchmarkKdf(sampleIterations = 10_000, targetMillis = 500L)
        assertTrue(result.elapsedMillis >= 1L)
        assertTrue(result.recommendedIterations in OfbakArchiveManager.MIN_ITERATIONS..OfbakArchiveManager.MAX_ITERATIONS)
    }

    @Test
    fun databaseIntegrityCheckerReportsHealthySchemaOnFreshDatabase() {
        val db = OpenFinanceDatabase.buildInMemory(context())
        try {
            val status = DatabaseIntegrityChecker.check(db)
            assertTrue("Expected Healthy, got $status", status is DatabaseHealthStatus.Healthy)
            val healthy = status as DatabaseHealthStatus.Healthy
            assertEquals(OfbakArchiveManager.CURRENT_DB_SCHEMA_VERSION, healthy.schemaVersion)
            assertTrue(healthy.tableCount >= 15)
        } finally {
            db.close()
        }
    }

    @Test
    fun databaseKeyManagerFailsClosedWhenKeystoreUnavailable() {
        val ctx = context()
        val result = runCatching { DatabaseKeyManager.getPassphrase(ctx) }
        // In Robolectric without hardware/software AndroidKeyStore provider, key generation refuses plaintext fallback.
        assertTrue(result.isFailure)
    }

    @Test
    fun restorePreviewAndInterruptedRestoreRollbackPreserveExistingData(): Unit = runBlocking {
        val ctx = context()
        val prefs = UserPreferencesRepository(ctx, isDecoy = true)
        val db = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            repo.saveAccount(AccountEntity(id = "local-1", name = "HDFC", openingBalancePaise = 10_000_00L))
            repo.saveTransaction(
                TransactionEntity(id = "tx-1", amountPaise = 250_00L, type = TransactionType.EXPENSE.name, accountId = "local-1")
            )

            val archive = repo.exportOfbakArchive("vault-pass-2026", "vault-pass-2026")
            val preview = repo.previewOfbakRestore(archive, "vault-pass-2026")
            assertEquals(1, preview.accountCount)
            assertEquals(1, preview.transactionCount)
            assertEquals(1, preview.conflictingAccountCount)
            assertEquals(1, preview.conflictingTransactionCount)

            // Unsupported future schema payload fails cleanly and preserves existing rows (interrupted restore recovery)
            val badSchemaJson = """{"formatVersion":99,"accounts":[],"transactions":[]}"""
            val failure = runCatching { repo.restoreFromJsonPayload(badSchemaJson, replaceExisting = true) }
            assertTrue(failure.isFailure)
            assertEquals(1, db.dao().getAccountsOnce().size)
            assertEquals("HDFC", db.dao().getAccountsOnce().single().name)
            assertEquals(1, db.dao().getTransactionsOnce().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun fourDigitPinVerificationLocksOutAfterFiveFailures(): Unit = runBlocking {
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        prefs.setAppLockPin("4826")
        try {
            val baseWall = 1_750_000_000_000L
            val baseElapsed = 100_000L
            repeat(4) {
                val res = prefs.verifyPinDetailed("0000", { baseWall }, { baseElapsed })
                assertTrue(res is PinVerification.Failure)
                assertEquals(0L, (res as PinVerification.Failure).lockRemainingMillis)
            }
            val locked = prefs.verifyPinDetailed("0000", { baseWall }, { baseElapsed })
            assertTrue(locked is PinVerification.Failure)
            assertTrue((locked as PinVerification.Failure).lockRemainingMillis > 0L)

            val blockedCorrect = prefs.verifyPinDetailed("4826", { baseWall + 5_000L }, { baseElapsed + 5_000L })
            assertTrue(blockedCorrect is PinVerification.Failure)
            assertFalse(blockedCorrect is PinVerification.Success)
        } finally {
            prefs.setAppLockPin(null)
        }
    }
}
