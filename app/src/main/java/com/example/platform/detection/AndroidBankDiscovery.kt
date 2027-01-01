package com.example.platform.detection

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.local.entity.AccountEntity
import com.example.domain.engine.BankDiscoveryEngine
import com.example.domain.engine.DetectedSim
import com.example.domain.engine.DeviceBankDataSource
import com.example.domain.engine.DiscoveredAccount
import com.example.domain.engine.SmsMessage

/** Android platform implementation of [DeviceBankDataSource] backed by telephony APIs and [SmsInbox]. */
class AndroidDeviceBankDataSource(private val context: Context) : DeviceBankDataSource {

    @SuppressLint("MissingPermission")
    override fun detectSimCards(): List<DetectedSim> {
        val detected = mutableListOf<DetectedSim>()
        if (BuildConfig.DIRECT && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            try {
                val subscriptionManager = context.getSystemService(SubscriptionManager::class.java)
                val subList = subscriptionManager?.activeSubscriptionInfoList
                if (!subList.isNullOrEmpty()) {
                    subList.forEach { info ->
                        val carrier = info.carrierName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                            ?: info.displayName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                            ?: "SIM ${info.simSlotIndex + 1}"
                        detected.add(
                            DetectedSim(
                                slotIndex = info.simSlotIndex + 1,
                                carrierName = carrier,
                                displayName = "SIM ${info.simSlotIndex + 1} • $carrier",
                                subscriptionId = info.subscriptionId
                            )
                        )
                    }
                }
            } catch (_: SecurityException) {
                // Fall back to TelephonyManager operator lookup below.
            } catch (_: Exception) {
                // Fall back to TelephonyManager operator lookup below.
            }
        }

        if (detected.isEmpty()) {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val operator = runCatching {
                tm?.simOperatorName?.trim()?.ifBlank { null }
                    ?: tm?.networkOperatorName?.trim()?.ifBlank { null }
            }.getOrNull() ?: "SIM"

            detected.add(
                DetectedSim(
                    slotIndex = 1,
                    carrierName = operator,
                    displayName = "SIM 1 • $operator",
                    subscriptionId = 1
                )
            )
        }

        return detected
    }

    override fun readBankMessages(): List<SmsMessage> = SmsInbox.readBankMessages(context)
}

/** Convenience entry points binding Android context to [BankDiscoveryEngine]. */
object AndroidBankDiscovery {
    fun detectSimCards(context: Context): List<DetectedSim> =
        BankDiscoveryEngine.detectSimCards(AndroidDeviceBankDataSource(context))

    fun scanDeviceSmsForBankAccounts(
        context: Context,
        sim: DetectedSim,
        existingAccounts: List<AccountEntity>
    ): List<DiscoveredAccount> =
        BankDiscoveryEngine.scanDeviceSmsForBankAccounts(AndroidDeviceBankDataSource(context), sim, existingAccounts)
}
