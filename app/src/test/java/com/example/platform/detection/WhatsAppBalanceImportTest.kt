package com.example.platform.detection

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppContainer
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class WhatsAppBalanceImportTest {

    private lateinit var ctx: Context
    private lateinit var db: OpenFinanceDatabase
    private lateinit var container: AppContainer
    private val now = 1_796_500_000_000L

    @Before
    fun setUp() = runBlocking {
        ctx = ApplicationProvider.getApplicationContext()
        db = OpenFinanceDatabase.buildInMemory(ctx)
        container = AppContainer(ctx, isDecoy = false, databaseOverride = db)
        container.preferencesRepository.setWhatsAppBalanceImportEnabled(true)
        container.preferencesRepository.preferences.first().pendingWhatsAppBalances.forEach {
            container.preferencesRepository.removePendingWhatsAppBalance(it.accountId)
        }
        container.financeRepository.saveAccount(
            AccountEntity(
                id = "acct-hdfc",
                name = "HDFC Bank ••1423",
                type = AccountType.SAVINGS.name,
                institution = "HDFC Bank",
                createdAt = now - 86_400_000L,
                lastFourDigits = "1423",
                openingBalancePaise = 0L,
                balanceProvenance = BalanceProvenance.CALCULATED.name
            )
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun whatsappBalanceAutoUpdatesAndResistsStaleSmsAndOlderReplies() = runBlocking {
        db.dao().upsertTransaction(
            TransactionEntity(
                amountPaise = 100_000L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = now - 1_000L,
                accountId = "acct-hdfc",
                merchant = "Cafe",
                status = TransactionStatus.CONFIRMED.name
            )
        )
        val captured = OpenFinanceNotificationListener.ingestWhatsAppNotification(
            container = container,
            pkg = "com.whatsapp",
            title = "HDFC Bank",
            messageText = "Your A/c XX1423 balance is INR 50,000.00 as on 22-Dec-26",
            postTimeMillis = now
        )
        assertTrue(captured)
        assertTrue(container.preferencesRepository.preferences.first().pendingWhatsAppBalances.isEmpty())

        // Balance is updated immediately without waiting for manual confirmation.
        val updated = db.dao().getAccountsOnce().single()
        assertEquals(BalanceProvenance.DISCOVERED.name, updated.balanceProvenance)
        assertEquals(
            5_000_000L,
            AccountingEngine.computeAccountBalancePaise(updated, db.dao().getTransactionsOnce())
        )

        // Older WhatsApp notification must not overwrite the newer snapshot.
        assertFalse(
            OpenFinanceNotificationListener.ingestWhatsAppNotification(
                container = container,
                pkg = "com.whatsapp",
                title = "HDFC Bank",
                messageText = "Your A/c XX1423 balance is INR 99,000.00 as on 21-Dec-26",
                postTimeMillis = now - 5_000L
            )
        )
        assertEquals(
            5_000_000L,
            AccountingEngine.computeAccountBalancePaise(db.dao().getAccountsOnce().single(), db.dao().getTransactionsOnce())
        )

        // Later transactions still move the balance from the auto-updated snapshot.
        db.dao().upsertTransaction(
            TransactionEntity(
                amountPaise = 50_000L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = now + 1_000L,
                accountId = "acct-hdfc",
                merchant = "Shop",
                status = TransactionStatus.CONFIRMED.name
            )
        )
        assertEquals(
            4_950_000L,
            AccountingEngine.computeAccountBalancePaise(db.dao().getAccountsOnce().single(), db.dao().getTransactionsOnce())
        )

        // Older SMS sync must not stomp over the fresher WhatsApp balance.
        container.financeRepository.syncFromSms(
            messages = listOf(
                com.example.domain.engine.SmsMessage(
                    sender = "AD-HDFCBK-S",
                    body = "Avl Bal in A/c XX1423 is INR 97,717.48",
                    timestampMillis = now - 10_000L
                )
            ),
            nowMillis = now + 2_000L
        )
        assertEquals(
            4_950_000L,
            AccountingEngine.computeAccountBalancePaise(db.dao().getAccountsOnce().single(), db.dao().getTransactionsOnce())
        )

        // Newer SMS sync still updates the balance normally.
        container.financeRepository.syncFromSms(
            messages = listOf(
                com.example.domain.engine.SmsMessage(
                    sender = "AD-HDFCBK-S",
                    body = "Avl Bal in A/c XX1423 is INR 48,000.00",
                    timestampMillis = now + 10_000L
                )
            ),
            nowMillis = now + 11_000L
        )
        assertEquals(
            4_800_000L,
            AccountingEngine.computeAccountBalancePaise(db.dao().getAccountsOnce().single(), db.dao().getTransactionsOnce())
        )
    }

    @Test
    fun ignoredWhenUntrustedPackageOrDisabledOrNoMatchingAccount() = runBlocking {
        assertFalse(
            OpenFinanceNotificationListener.ingestWhatsAppNotification(
                container, "com.example.untrusted", "HDFC Bank",
                "Your A/c XX1423 balance is INR 50,000.00", now
            )
        )
        assertFalse(
            OpenFinanceNotificationListener.ingestWhatsAppNotification(
                container, "com.whatsapp", "HDFC Bank",
                "Your A/c XX9999 balance is INR 50,000.00", now
            )
        )
        // A different bank's account with the same last digits must not match HDFC Bank.
        container.financeRepository.saveAccount(
            AccountEntity(
                id = "acct-icici",
                name = "ICICI Bank ••1999",
                institution = "ICICI Bank",
                lastFourDigits = "1999"
            )
        )
        assertFalse(
            OpenFinanceNotificationListener.ingestWhatsAppNotification(
                container, "com.whatsapp", "HDFC Bank",
                "Your A/c XX1999 balance is INR 50,000.00", now
            )
        )
        container.preferencesRepository.setWhatsAppBalanceImportEnabled(false)
        assertFalse(
            OpenFinanceNotificationListener.ingestWhatsAppNotification(
                container, "com.whatsapp", "HDFC Bank",
                "Your A/c XX1423 balance is INR 50,000.00", now
            )
        )
        assertTrue(container.preferencesRepository.preferences.first().pendingWhatsAppBalances.isEmpty())
    }

    @Test
    fun decoyProfileNeverQueuesBalances() = runBlocking {
        val decoyDb = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val decoy = AppContainer(ctx, isDecoy = true, databaseOverride = decoyDb)
            decoy.financeRepository.saveAccount(
                AccountEntity(
                    id = "decoy-hdfc",
                    name = "HDFC Bank ••1423",
                    institution = "HDFC Bank",
                    lastFourDigits = "1423"
                )
            )
            assertFalse(
                OpenFinanceNotificationListener.ingestWhatsAppNotification(
                    decoy, "com.whatsapp", "HDFC Bank",
                    "Your A/c XX1423 balance is INR 50,000.00", now
                )
            )
            assertTrue(decoy.preferencesRepository.preferences.first().pendingWhatsAppBalances.isEmpty())
        } finally {
            decoyDb.close()
        }
    }
}
