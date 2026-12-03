package com.example.core.security

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BackupAndSecurityTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun restoreMergePreservesNewerLocalEditsAndAddsMissingRows(): Unit = runBlocking {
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
                        id = "acc-shared",
                        name = "Old Backup Name",
                        openingBalancePaise = 100_00L,
                        createdAt = 100L,
                        updatedAt = 100L,
                        revision = 1
                    ),
                    AccountEntity(
                        id = "acc-backup-only",
                        name = "Backup Wallet",
                        openingBalancePaise = 500_00L,
                        createdAt = 200L,
                        updatedAt = 200L,
                        revision = 1
                    ),
                    AccountEntity(
                        id = "acc-stale-local",
                        name = "Updated In Backup",
                        openingBalancePaise = 900_00L,
                        createdAt = 100L,
                        updatedAt = 800L,
                        revision = 4
                    )
                )
            )
            sourceDb.dao().upsertTransaction(
                TransactionEntity(
                    id = "tx-backup",
                    amountPaise = 250_00L,
                    accountId = "acc-backup-only",
                    merchant = "Metro",
                    tagsCsv = "travel",
                    updatedAt = 200L,
                    revision = 1
                )
            )
            sourceDb.dao().upsertTransactionSplits(
                listOf(TransactionSplitEntity(id = "sp-1", transactionId = "tx-backup", categoryId = "cat_travel", amountPaise = 250_00L, updatedAt = 200L, revision = 1))
            )
            sourceDb.dao().upsertInvestment(
                InvestmentEntity(id = "inv-1", kind = InvestmentKind.FD.name, name = "Backup FD", principalPaise = 50_000_00L, currentValuePaise = 50_000_00L, updatedAt = 200L, revision = 1)
            )
            sourceDb.dao().upsertPersonDebt(
                PersonDebtEntity(id = "iou-1", personName = "Karan", direction = DebtDirection.LENT.name, amountPaise = 1_500_00L, updatedAt = 200L, revision = 1)
            )
            val backupJson = sourceRepo.exportJsonBackupString()

            targetDb.dao().upsertAccounts(
                listOf(
                    AccountEntity(
                        id = "acc-shared",
                        name = "Newer Local Edit",
                        openingBalancePaise = 300_00L,
                        createdAt = 100L,
                        updatedAt = 500L,
                        revision = 3
                    ),
                    AccountEntity(
                        id = "acc-local-only",
                        name = "Local Only Account",
                        openingBalancePaise = 700_00L,
                        createdAt = 300L,
                        updatedAt = 300L,
                        revision = 1
                    ),
                    AccountEntity(
                        id = "acc-stale-local",
                        name = "Stale Local Name",
                        openingBalancePaise = 100_00L,
                        createdAt = 100L,
                        updatedAt = 150L,
                        revision = 1
                    )
                )
            )

            val summary = targetRepo.restoreFromJsonPayload(backupJson, replaceExisting = false)
            assertFalse(summary.replaced)
            assertTrue(summary.skippedOlder >= 1)
            assertTrue(summary.addedOrUpdated >= 3)

            val mergedAccounts = targetDb.dao().getAccountsOnce().associateBy { it.id }
            assertEquals("Newer Local Edit", mergedAccounts["acc-shared"]?.name)
            assertEquals(300_00L, mergedAccounts["acc-shared"]?.openingBalancePaise)
            assertEquals("Local Only Account", mergedAccounts["acc-local-only"]?.name)
            assertEquals("Backup Wallet", mergedAccounts["acc-backup-only"]?.name)
            assertEquals("Updated In Backup", mergedAccounts["acc-stale-local"]?.name)
            assertNotNull(targetDb.dao().getTransactionById("tx-backup"))
            assertEquals("travel", targetDb.dao().getTransactionById("tx-backup")?.tagsCsv)
            assertEquals(1, targetDb.dao().getTransactionSplitsOnce().size)
            assertEquals(1, targetDb.dao().getInvestmentsOnce().size)
            assertEquals(1, targetDb.dao().getPersonDebtsOnce().size)
        } finally {
            sourceDb.close()
            targetDb.close()
        }
    }

    @Test
    fun decoyPinRejectsDuplicateAndDistinguishesFromPrimary(): Unit = runBlocking {
        val ctx = context()
        val prefsRepo = UserPreferencesRepository(ctx, isDecoy = false)
        prefsRepo.setAppLockPin("1357")

        assertFalse(prefsRepo.setDecoyPin("1357"))
        assertTrue(prefsRepo.setDecoyPin("2468"))

        val prefs = prefsRepo.preferences.first()
        assertTrue(prefs.hasAppPin)
        assertTrue(prefs.hasDecoyPin)

        val primaryResult = prefsRepo.verifyPinDetailed("1357")
        assertTrue(primaryResult is PinVerification.Success && !primaryResult.isDecoy)

        val decoyResult = prefsRepo.verifyPinDetailed("2468")
        assertTrue(decoyResult is PinVerification.Success && decoyResult.isDecoy)

        val wrongResult = prefsRepo.verifyPinDetailed("0000")
        assertTrue(wrongResult is PinVerification.Failure)

        // Screenshot blocking follows App Lock by default until explicitly toggled off.
        assertTrue(prefsRepo.preferences.first().screenshotBlockingEnabled)
        prefsRepo.setScreenshotBlockingEnabled(false)
        val afterDisable = prefsRepo.preferences.first()
        assertTrue(afterDisable.appLockEnabled)
        assertFalse(afterDisable.screenshotBlockingEnabled)

        // Cleanup so subsequent runs stay independent.
        prefsRepo.setAppLockPin(null)
    }

    @Test
    fun decoyWorkspaceStaysIsolatedInMemory(): Unit = runBlocking {
        val ctx = context()
        val realPrefs = UserPreferencesRepository(ctx, isDecoy = false)
        val decoyPrefs = UserPreferencesRepository(ctx, isDecoy = true)
        val realDb = OpenFinanceDatabase.buildInMemory(ctx)
        val decoyDb = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val decoyRepo = FinanceRepository(decoyDb.dao(), decoyPrefs, decoyDb)
            decoyRepo.seedDecoyWorkspace()

            assertTrue(decoyDb.dao().getAccountsOnce().isNotEmpty())
            assertTrue(realDb.dao().getAccountsOnce().isEmpty())

            decoyPrefs.setScreenshotBlockingEnabled(true)
            assertTrue(decoyPrefs.preferences.first().screenshotBlockingEnabled)
            assertNull(realDb.dao().getTransactionById(decoyDb.dao().getTransactionsOnce().first().id))
        } finally {
            decoyPrefs.setScreenshotBlockingEnabled(false)
            decoyDb.close()
            realDb.close()
        }
    }
}
