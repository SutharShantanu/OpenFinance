package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "transaction_splits", indices = [Index("transactionId")])
data class TransactionSplitEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val transactionId: String,
    val categoryId: String? = null,
    val amountPaise: Long,
    val note: String = "",
    val isDemoData: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

@Serializable
@Entity(tableName = "investments")
data class InvestmentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val kind: String = InvestmentKind.FD.name,
    val name: String,
    val institution: String = "",
    val schemeCode: String = "",
    val principalPaise: Long,
    val currentValuePaise: Long = principalPaise,
    val interestRateBps: Int = 0,
    val compounding: String = CompoundingFrequency.QUARTERLY.name,
    val payoutMode: String = FdPayoutMode.CUMULATIVE.name,
    val startMillis: Long = System.currentTimeMillis(),
    val maturityMillis: Long? = null,
    val units: Double = 0.0,
    val navPaise: Long = 0L,
    val monthlyContributionPaise: Long = 0L,
    val employerContributionPaise: Long = 0L,
    val isTaxSaving: Boolean = false,
    val lastNavUpdatedMillis: Long? = null,
    val notes: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

@Serializable
@Entity(tableName = "person_debts")
data class PersonDebtEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val personName: String,
    val direction: String = DebtDirection.LENT.name,
    val amountPaise: Long,
    val settledPaise: Long = 0L,
    val dueMillis: Long? = null,
    val linkedTransactionId: String? = null,
    val note: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

val PersonDebtEntity.remainingPaise: Long
    get() = (amountPaise - settledPaise).coerceAtLeast(0L)

val PersonDebtEntity.isSettled: Boolean
    get() = remainingPaise <= 0L

fun TransactionEntity.parsedTags(): List<String> =
    tagsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
