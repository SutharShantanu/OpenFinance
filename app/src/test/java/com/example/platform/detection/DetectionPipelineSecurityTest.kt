package com.example.platform.detection

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.AppContainer
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.preferences.DEFAULT_SUPPORTED_APPS
import com.example.domain.engine.BankDiscoveryEngine
import com.example.domain.engine.DetectedSim
import com.example.domain.engine.DeviceBankDataSource
import com.example.domain.engine.SmsMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
class DetectionPipelineSecurityTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun bankSmsReceiverIgnoresDecoyAndSerializesThroughMutex(): Unit = runBlocking {
        val ctx = context()
        val decoyDb = OpenFinanceDatabase.buildInMemory(ctx)
        val realDb = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val decoyContainer = AppContainer(ctx, isDecoy = true, databaseOverride = decoyDb)
            val decoyRes = BankSmsReceiver.processIncomingSms(
                decoyContainer,
                ctx,
                "AD-HDFCBK",
                "Rs.1,250.00 debited from A/c **1234 on 01-12-26 at Swiggy. Avl Bal Rs.45,000.00"
            )
            assertNull(decoyRes)
            assertTrue(decoyDb.dao().getAccountsOnce().isEmpty())

            val realContainer = AppContainer(ctx, isDecoy = false, databaseOverride = realDb)
            val jobs = listOf(
                async {
                    BankSmsReceiver.processIncomingSms(
                        realContainer,
                        ctx,
                        "AD-HDFCBK",
                        "Rs.1,250.00 debited from A/c **1234 on 01-12-26 at Swiggy. Avl Bal Rs.45,000.00",
                        nowMillis = System.currentTimeMillis() - 10_000L
                    )
                },
                async {
                    BankSmsReceiver.processIncomingSms(
                        realContainer,
                        ctx,
                        "AD-ICICIB",
                        "ICICI Bank Acct XX9876 debited for Rs 500.00 on 01-Dec-26 at Zomato. Avl Bal Rs 20,000.00",
                        nowMillis = System.currentTimeMillis() - 5_000L
                    )
                }
            )
            val results = jobs.awaitAll()
            assertTrue(results.all { it != null })
            assertNotNull(realContainer.smsSyncStatus.value.lastResult)
            val accounts = realDb.dao().getAccountsOnce()
            assertEquals(2, accounts.size)
        } finally {
            decoyDb.close()
            realDb.close()
        }
    }

    @Test
    fun notificationListenerEnforcesDecoyAndPackageWhitelist(): Unit = runBlocking {
        val ctx = context()
        val decoyDb = OpenFinanceDatabase.buildInMemory(ctx)
        val realDb = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val supportedPkg = DEFAULT_SUPPORTED_APPS.first().packageName
            val decoyContainer = AppContainer(ctx, isDecoy = true, databaseOverride = decoyDb)
            assertFalse(
                OpenFinanceNotificationListener.ingestNotification(
                    decoyContainer,
                    supportedPkg,
                    "Paid ₹500 to Cafe Coffee Day via UPI",
                    System.currentTimeMillis()
                )
            )
            assertTrue(decoyDb.dao().getDetectionsOnce().isEmpty())

            val realContainer = AppContainer(ctx, isDecoy = false, databaseOverride = realDb)
            assertFalse(
                OpenFinanceNotificationListener.ingestNotification(
                    realContainer,
                    "com.example.untrusted",
                    "Paid ₹500 to Cafe Coffee Day",
                    System.currentTimeMillis()
                )
            )
            assertTrue(
                OpenFinanceNotificationListener.ingestNotification(
                    realContainer,
                    supportedPkg,
                    "Paid ₹500 to Cafe Coffee Day via UPI",
                    System.currentTimeMillis()
                )
            )
            assertEquals(1, realDb.dao().getDetectionsOnce().size)
        } finally {
            decoyDb.close()
            realDb.close()
        }
    }

    @Test
    fun bankDiscoveryEngineRunsPureDomainWithoutAndroidApis() {
        val fakeSim = DetectedSim(slotIndex = 1, carrierName = "Jio", displayName = "SIM 1 • Jio", subscriptionId = 7)
        val source = object : DeviceBankDataSource {
            override fun detectSimCards(): List<DetectedSim> = listOf(fakeSim)
            override fun readBankMessages(): List<SmsMessage> = listOf(
                SmsMessage(
                    sender = "AD-HDFCBK",
                    body = "Your A/c XX4321 is credited with Rs.25,000.00. Avl Bal Rs.85,000.00",
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }

        val sims = BankDiscoveryEngine.detectSimCards(source)
        assertEquals(listOf(fakeSim), sims)

        val discovered = BankDiscoveryEngine.scanDeviceSmsForBankAccounts(
            dataSource = source,
            sim = fakeSim,
            existingAccounts = listOf(AccountEntity(name = "Existing", institution = "HDFC Bank", lastFourDigits = "4321"))
        )
        assertEquals(1, discovered.size)
        assertEquals("4321", discovered.first().last4)
        assertEquals("Jio", discovered.first().simCarrier)
        assertTrue(discovered.first().isAlreadyLinked)

        val androidSims = AndroidBankDiscovery.detectSimCards(context())
        assertTrue(androidSims.isNotEmpty())
    }
}
