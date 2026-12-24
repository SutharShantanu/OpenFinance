package com.example.platform.email

import android.app.Application
import com.example.data.preferences.UserPreferences
import com.example.domain.engine.SmsMessage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PhaseOneAlertsAndCardsTest {

    @Test
    fun deduplicateCardAlertsDropsMatchingSmsWithinTenMinutes() {
        val base = 1_798_000_000_000L
        val existingSms = listOf(
            SmsMessage("AD-HDFCBK-S", "Rs 1,250.00 spent on HDFC Bank Card XX2462 at SWIGGY", base)
        )
        val emailAlerts = listOf(
            // Duplicate within 3 minutes
            SmsMessage("AD-HDFCBK-S", "Alert: INR 1,250 spent using your credit card ending in 2462 at SWIGGY", base + 3 * 60_000L),
            // Different spend missed by SMS
            SmsMessage("AD-ICICIT-S", "Transaction of Rs 499.00 on ICICI Bank Card XX9013 at ZEPTO", base + 60_000L),
            // Same amount & card, but 2 hours later (distinct charge)
            SmsMessage("AD-HDFCBK-S", "Rs 1,250.00 spent on HDFC Bank Card XX2462 at SWIGGY", base + 120 * 60_000L)
        )

        val kept = GmailStatements.deduplicateCardAlerts(emailAlerts, existingSms)
        assertEquals(2, kept.size)
        assertEquals("AD-ICICIT-S", kept[0].sender)
        assertEquals(base + 120 * 60_000L, kept[1].timestampMillis)
    }

    @Test
    fun lowBalanceFloorPrefersAccountOverrideOverGlobalDefault() {
        val prefs = UserPreferences(
            lowBalanceThresholdPaise = 500_000L,
            lowBalanceAccountOverrides = mapOf("acc-1" to 2_000_000L)
        )
        assertEquals(2_000_000L, prefs.lowBalanceFloorFor("acc-1"))
        assertEquals(500_000L, prefs.lowBalanceFloorFor("acc-2"))
    }
}
