package com.example.platform.backup

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DriveBackupEncryptionTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun encryptAndDecryptPayloadHidesFinancialDataAndRestoresCleanly(): Unit = runBlocking {
        val ctx = context()
        val prefs = UserPreferencesRepository(ctx, isDecoy = false)
        val sourceDb = Room.inMemoryDatabaseBuilder(ctx, OpenFinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val targetDb = Room.inMemoryDatabaseBuilder(ctx, OpenFinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val sourceRepo = FinanceRepository(sourceDb.dao(), prefs, sourceDb)
            val targetRepo = FinanceRepository(targetDb.dao(), prefs, targetDb)
            sourceDb.dao().upsertAccounts(
                listOf(
                    AccountEntity(
                        id = "acc-drive-1",
                        name = "HDFC Secret Account",
                        openingBalancePaise = 9_876_500L,
                        createdAt = 100L,
                        updatedAt = 200L,
                        revision = 1
                    )
                )
            )
            val plain = sourceRepo.exportJsonBackupString()
            assertFalse(DriveBackup.isEncryptedEnvelopePayload(plain))

            val encrypted = DriveBackup.encryptPayload(plain, "strong-drive-pass")
            assertTrue(DriveBackup.isEncryptedEnvelopePayload(encrypted))
            assertFalse(encrypted.contains("HDFC Secret Account"))
            assertFalse(encrypted.contains("9876500"))

            val wrong = runCatching { DriveBackup.decryptPayload(encrypted, "wrong-pass") }
            assertTrue(wrong.isFailure)

            val decrypted = DriveBackup.decryptPayload(encrypted, "strong-drive-pass")
            targetRepo.restoreFromJsonPayload(decrypted, replaceExisting = false)
            val restored = targetDb.dao().getAccountsOnce()
            assertEquals(1, restored.size)
            assertEquals("HDFC Secret Account", restored.single().name)
            assertEquals(9_876_500L, restored.single().openingBalancePaise)
        } finally {
            sourceDb.close()
            targetDb.close()
        }
    }
}
