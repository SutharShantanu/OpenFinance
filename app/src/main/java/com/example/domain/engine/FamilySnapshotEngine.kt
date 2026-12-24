package com.example.domain.engine

import android.util.Base64
import com.example.core.security.BackupCryptoManager
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Totals-only household snapshot. Never contains individual transactions, merchant names,
 * account numbers, or card digits.
 */
@Serializable
data class FamilySnapshot(
    val id: String = UUID.randomUUID().toString(),
    val schemaVersion: Int = 1,
    val displayName: String,
    val monthKey: String,
    val generatedAtMillis: Long,
    val liquidCashPaise: Long = 0L,
    val cardDebtPaise: Long = 0L,
    val loansLeftPaise: Long = 0L,
    val monthlyIncomePaise: Long = 0L,
    val monthlySpentPaise: Long = 0L,
    val monthlyNetPaise: Long = 0L,
    val investmentsPaise: Long = 0L,
    val insuranceCoverPaise: Long = 0L,
    val includeInvestments: Boolean = true,
    val includeInsurance: Boolean = true
)

data class HouseholdTotals(
    val memberCount: Int,
    val liquidCashPaise: Long,
    val cardDebtPaise: Long,
    val loansLeftPaise: Long,
    val monthlyIncomePaise: Long,
    val monthlySpentPaise: Long,
    val monthlyNetPaise: Long,
    val investmentsPaise: Long,
    val insuranceCoverPaise: Long
) {
    val totalDebtPaise: Long get() = cardDebtPaise + loansLeftPaise
    val netWorthPaise: Long get() = liquidCashPaise + investmentsPaise - totalDebtPaise
}

object FamilySnapshotEngine {
    const val SNAPSHOT_PREFIX = "OFSNAP1:"
    private val json = Json { ignoreUnknownKeys = true }

    fun encryptSnapshot(snapshot: FamilySnapshot, passphrase: String): String {
        val clean = snapshot.copy(
            displayName = snapshot.displayName.trim().take(40).ifBlank { "Member" },
            investmentsPaise = if (snapshot.includeInvestments) snapshot.investmentsPaise else 0L,
            insuranceCoverPaise = if (snapshot.includeInsurance) snapshot.insuranceCoverPaise else 0L
        )
        val plain = json.encodeToString(clean)
        val envelope = BackupCryptoManager.encryptBackup(plain, passphrase)
        val b64 = Base64.encodeToString(envelope.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return SNAPSHOT_PREFIX + b64
    }

    fun decryptSnapshot(encoded: String, passphrase: String): FamilySnapshot {
        val trimmed = encoded.trim()
        require(trimmed.startsWith(SNAPSHOT_PREFIX)) { "That doesn't look like an OpenFinance snapshot (expected OFSNAP1:)." }
        val b64 = trimmed.removePrefix(SNAPSHOT_PREFIX)
        val envelope = String(Base64.decode(b64, Base64.NO_WRAP), Charsets.UTF_8)
        val plain = BackupCryptoManager.decryptBackup(envelope, passphrase)
        val snapshot = json.decodeFromString<FamilySnapshot>(plain)
        require(snapshot.schemaVersion == 1) { "Unsupported snapshot version." }
        return snapshot.copy(
            id = snapshot.id.ifBlank { UUID.randomUUID().toString() },
            displayName = snapshot.displayName.trim().take(40).ifBlank { "Family member" }
        )
    }

    fun computeHouseholdTotals(you: FamilySnapshot, members: List<FamilySnapshot>): HouseholdTotals {
        val all = listOf(you) + members
        return HouseholdTotals(
            memberCount = all.size,
            liquidCashPaise = all.sumOf { it.liquidCashPaise },
            cardDebtPaise = all.sumOf { it.cardDebtPaise },
            loansLeftPaise = all.sumOf { it.loansLeftPaise },
            monthlyIncomePaise = all.sumOf { it.monthlyIncomePaise },
            monthlySpentPaise = all.sumOf { it.monthlySpentPaise },
            monthlyNetPaise = all.sumOf { it.monthlyNetPaise },
            investmentsPaise = all.sumOf { if (it.includeInvestments) it.investmentsPaise else 0L },
            insuranceCoverPaise = all.sumOf { if (it.includeInsurance) it.insuranceCoverPaise else 0L }
        )
    }

    fun decodeSavedMembers(raw: String): List<FamilySnapshot> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<FamilySnapshot>>(raw) }.getOrDefault(emptyList())
    }

    fun encodeSavedMembers(members: List<FamilySnapshot>): String = json.encodeToString(members)
}
