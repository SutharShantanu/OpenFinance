package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import java.util.UUID

data class IndianBank(
    val code: String,
    val name: String,
    val shortName: String,
    val ifscPrefix: String,
    val brandColorHex: Long,
    val smsKeywords: List<String>,
    val isPopular: Boolean = false
)

data class DetectedSim(
    val slotIndex: Int,
    val carrierName: String,
    val displayName: String,
    val subscriptionId: Int
)

data class DiscoveredAccount(
    val id: String = UUID.randomUUID().toString(),
    val bankName: String,
    val bankCode: String,
    val accountType: AccountType,
    val last4: String,
    val ifscCode: String,
    val balancePaise: Long,
    val simCarrier: String,
    val isAlreadyLinked: Boolean = false
)

/** Platform boundary for SIM slot metadata and SMS inbox messages consumed by [BankDiscoveryEngine]. */
interface DeviceBankDataSource {
    fun detectSimCards(): List<DetectedSim>
    fun readBankMessages(): List<SmsMessage>
}

object BankDiscoveryEngine {

    val SUPPORTED_BANKS = listOf(
        IndianBank(
            code = "HDFC",
            name = "HDFC Bank",
            shortName = "HDFC",
            ifscPrefix = "HDFC000",
            brandColorHex = 0xFF004C8F,
            smsKeywords = listOf("hdfc", "hdfcbk", "hdfcbn"),
            isPopular = true
        ),
        IndianBank(
            code = "SBI",
            name = "State Bank of India",
            shortName = "SBI",
            ifscPrefix = "SBIN000",
            brandColorHex = 0xFF1A3B8B,
            smsKeywords = listOf("sbi", "sbiinb", "sbipsg", "atmsbi"),
            isPopular = true
        ),
        IndianBank(
            code = "ICICI",
            name = "ICICI Bank",
            shortName = "ICICI",
            ifscPrefix = "ICIC000",
            brandColorHex = 0xFFB02A30,
            smsKeywords = listOf("icici", "icicib", "icicit"),
            isPopular = true
        ),
        IndianBank(
            code = "AXIS",
            name = "Axis Bank",
            shortName = "Axis",
            ifscPrefix = "UTIB000",
            brandColorHex = 0xFF800020,
            smsKeywords = listOf("axis", "axisbk", "axisbn", "utib"),
            isPopular = true
        ),
        IndianBank(
            code = "KOTAK",
            name = "Kotak Mahindra Bank",
            shortName = "Kotak",
            ifscPrefix = "KKBK000",
            brandColorHex = 0xFFED1C24,
            smsKeywords = listOf("kotak", "kotakb", "kmblbk"),
            isPopular = true
        ),
        IndianBank(
            code = "PNB",
            name = "Punjab National Bank",
            shortName = "PNB",
            ifscPrefix = "PUNB000",
            brandColorHex = 0xFFA3082C,
            smsKeywords = listOf("pnb", "pnbsms", "punbnb"),
            isPopular = true
        ),
        IndianBank(
            code = "BOB",
            name = "Bank of Baroda",
            shortName = "Baroda",
            ifscPrefix = "BARB000",
            brandColorHex = 0xFFF26522,
            smsKeywords = listOf("baroda", "bobsms", "barbod")
        ),
        IndianBank(
            code = "CANARA",
            name = "Canara Bank",
            shortName = "Canara",
            ifscPrefix = "CNRB000",
            brandColorHex = 0xFF0072BC,
            smsKeywords = listOf("canara", "canbnk", "cnrbms")
        ),
        IndianBank(
            code = "UNION",
            name = "Union Bank of India",
            shortName = "Union",
            ifscPrefix = "UBIN000",
            brandColorHex = 0xFF003366,
            smsKeywords = listOf("union", "unionb", "ubinms")
        ),
        IndianBank(
            code = "INDUSIND",
            name = "IndusInd Bank",
            shortName = "IndusInd",
            ifscPrefix = "INDB000",
            brandColorHex = 0xFF990000,
            smsKeywords = listOf("indusind", "indbnk")
        ),
        IndianBank(
            code = "IDFC",
            name = "IDFC FIRST Bank",
            shortName = "IDFC FIRST",
            ifscPrefix = "IDFB000",
            brandColorHex = 0xFF990033,
            smsKeywords = listOf("idfc", "idfcfb", "idfcsm")
        ),
        IndianBank(
            code = "YES",
            name = "Yes Bank",
            shortName = "Yes Bank",
            ifscPrefix = "YESB000",
            brandColorHex = 0xFF005A9C,
            smsKeywords = listOf("yesbank", "yesbnk")
        ),
        IndianBank(
            code = "FEDERAL",
            name = "Federal Bank",
            shortName = "Federal",
            ifscPrefix = "FDRL000",
            brandColorHex = 0xFF003874,
            smsKeywords = listOf("federal", "fedbnk", "fdrlbn")
        ),
        IndianBank(
            code = "PAYTM",
            name = "Paytm Payments Bank",
            shortName = "Paytm Bank",
            ifscPrefix = "PYTM000",
            brandColorHex = 0xFF00B9F5,
            smsKeywords = listOf("paytm", "paytmb", "pytmms")
        ),
        IndianBank(
            code = "AIRTEL",
            name = "Airtel Payments Bank",
            shortName = "Airtel Bank",
            ifscPrefix = "AIRP000",
            brandColorHex = 0xFFED1C24,
            smsKeywords = listOf("airtel", "airbnk", "apblms")
        )
    )

    /** Detects available SIM cards through the injected platform [dataSource]. */
    fun detectSimCards(dataSource: DeviceBankDataSource): List<DetectedSim> =
        dataSource.detectSimCards()

    /** Maps raw bank [messages] onto known Indian banks and marks accounts already linked by last-3 digits. */
    fun discoverBankAccounts(
        messages: List<SmsMessage>,
        sim: DetectedSim,
        existingAccounts: List<AccountEntity>
    ): List<DiscoveredAccount> {
        val insights = SmsInsightEngine.analyze(messages)
        return insights.accounts.map { acc ->
            val bank = SUPPORTED_BANKS.firstOrNull { acc.bankName.contains(it.shortName, ignoreCase = true) }
            DiscoveredAccount(
                bankName = acc.bankName,
                bankCode = bank?.code ?: "BANK",
                accountType = AccountType.SAVINGS,
                last4 = acc.digits,
                ifscCode = bank?.ifscPrefix.orEmpty(),
                balancePaise = acc.balancePaise ?: 0L,
                simCarrier = sim.carrierName,
                isAlreadyLinked = existingAccounts.any { AccountMatcher.isSameAccount(it, acc.bankName, acc.digits) }
            )
        }
    }

    /** Reads bank SMS through [dataSource] and returns discovered accounts with their latest SMS balances. */
    fun scanDeviceSmsForBankAccounts(
        dataSource: DeviceBankDataSource,
        sim: DetectedSim,
        existingAccounts: List<AccountEntity>
    ): List<DiscoveredAccount> =
        discoverBankAccounts(dataSource.readBankMessages(), sim, existingAccounts)
}
