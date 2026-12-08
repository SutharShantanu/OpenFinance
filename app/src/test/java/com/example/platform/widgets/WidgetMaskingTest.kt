package com.example.platform.widgets

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class WidgetMaskingTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun shouldMaskWidgetDataFollowsAppLockSetting() {
        assertFalse(shouldMaskWidgetData(UserPreferences(hideBalances = false, appLockEnabled = false)))
        assertTrue(shouldMaskWidgetData(UserPreferences(hideBalances = false, appLockEnabled = true)))
        assertTrue(shouldMaskWidgetData(UserPreferences(hideBalances = true, appLockEnabled = false)))
    }

    @Test
    fun loadWidgetDataMasksWhenAppLockPinIsEnabledAndUnmasksWhenCleared(): Unit = runBlocking {
        val ctx = context()
        val db = OpenFinanceDatabase.buildInMemory(ctx)
        val prefsRepo = UserPreferencesRepository(ctx, isDecoy = true)
        val repo = FinanceRepository(db.dao(), prefsRepo, db)
        try {
            repo.saveAccount(AccountEntity(id = "a1", name = "HDFC Savings", openingBalancePaise = 250_000_00L))
            repo.saveCreditCard(
                CreditCardEntity(
                    id = "c1",
                    bankName = "HDFC",
                    nickname = "Millennia",
                    lastFourDigits = "1234",
                    creditLimitPaise = 100_000_00L,
                    billingDayOfMonth = 15,
                    dueDayOfMonth = 25,
                    statementBalancePaise = 12_000_00L
                )
            )

            prefsRepo.setAppLockPin(null)
            assertFalse(loadWidgetData(repo, prefsRepo).masked)

            prefsRepo.setAppLockPin("1357")
            val lockedData = loadWidgetData(repo, prefsRepo)
            assertTrue(lockedData.masked)

            prefsRepo.setAppLockPin(null)
            assertFalse(loadWidgetData(repo, prefsRepo).masked)
        } finally {
            db.close()
        }
    }
}
