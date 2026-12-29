package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Ignore
import androidx.room.Index
import kotlinx.serialization.Transient
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String = AccountType.SAVINGS.name,
    val institution: String = "",
    val lastFourDigits: String = "",
    val openingBalancePaise: Long = 0L,
    val reconciliationOffsetPaise: Long = 0L,
    val balanceProvenance: String = BalanceProvenance.CALCULATED.name,
    val isArchived: Boolean = false,
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false,
    val interestRateBps: Int = 0
)

@Serializable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String = CategoryType.EXPENSE.name,
    val iconName: String = "category",
    val colorHex: Long = 0xFF0D7377,
    val isDefault: Boolean = false,
    val parentId: String? = null,
    val accountingRole: String = CategoryAccountingRole.EXPENSE.name,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)

@Serializable
@Entity(
    tableName = "transactions",
    indices = [
        Index("paymentTarget"),
        Index("accountId"),
        Index("categoryId"),
        Index("creditCardId"),
        Index("timestampMillis"),
        Index("isDeleted")
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val amountPaise: Long,
    val type: String = TransactionType.EXPENSE.name,
    val timestampMillis: Long = System.currentTimeMillis(),
    val accountId: String? = null,
    val destinationAccountId: String? = null,
    val creditCardId: String? = null,
    val categoryId: String? = null,
    val merchant: String = "",
    val description: String = "",
    val paymentMethod: String = PaymentMethod.UPI.name,
    val source: String = TransactionSource.MANUAL.name,
    val status: String = TransactionStatus.CONFIRMED.name,
    val linkedTransactionId: String? = null,
    val receiptUri: String? = null,
    val isReviewed: Boolean = true,
    val notes: String = "",
    val isCreditCardBillPayment: Boolean = false,
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false,
    val tagsCsv: String = "",
    val warrantyUntilMillis: Long? = null,
    /** null = available, empty = explicitly unlinked (manual matching only). */
    val paymentTarget: String? = null,
    /** User-selected installment. Automatic matches use the debit date against the schedule. */
    val paymentInstallment: Int? = null
)

@Serializable
@Entity(tableName = "credit_cards")
data class CreditCardEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val bankName: String,
    val nickname: String,
    val lastFourDigits: String,
    val creditLimitPaise: Long,
    val billingDayOfMonth: Int = 15,
    val dueDayOfMonth: Int = 5,
    val statementBalancePaise: Long = 0L,
    val minimumDuePaise: Long = 0L,
    val manualOutstandingAdjustmentPaise: Long = 0L,
    val lastStatementMillis: Long? = null,
    val isArchived: Boolean = false,
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

@Serializable
@Entity(tableName = "loans")
data class LoanEntity @Ignore constructor(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val lender: String,
    val loanType: String = LoanType.PERSONAL.name,
    val originalPrincipalPaise: Long,
    val verifiedOutstandingPaise: Long? = null,
    val interestRateBps: Int,
    val rateType: String = InterestRateType.FIXED.name,
    val emiAmountPaise: Long,
    val startDateMillis: Long,
    val tenureMonths: Int,
    val paidInstallments: Int = 0,
    val paymentDayOfMonth: Int = 5,
    val linkedAccountId: String? = null,
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false,
    val verifiedAsOfMillis: Long? = null,
    val status: String = "ACTIVE",
    /** Populated from confirmed debits by the DAO; backups carry the links on the transactions. */
    @field:Ignore @Transient val installmentPayments: Map<Int, TransactionEntity>? = null
) {
    // Room reads the stored loan terms before the DAO attaches its payment rows.
    constructor(
        id: String,
        name: String,
        lender: String,
        loanType: String,
        originalPrincipalPaise: Long,
        verifiedOutstandingPaise: Long?,
        interestRateBps: Int,
        rateType: String,
        emiAmountPaise: Long,
        startDateMillis: Long,
        tenureMonths: Int,
        paidInstallments: Int,
        paymentDayOfMonth: Int,
        linkedAccountId: String?,
        isDemoData: Boolean,
        createdAt: Long,
        updatedAt: Long,
        revision: Int,
        isDeleted: Boolean,
        verifiedAsOfMillis: Long?,
        status: String
    ) : this(
        id, name, lender, loanType, originalPrincipalPaise, verifiedOutstandingPaise, interestRateBps,
        rateType, emiAmountPaise, startDateMillis, tenureMonths, paidInstallments, paymentDayOfMonth,
        linkedAccountId, isDemoData, createdAt, updatedAt, revision, isDeleted, verifiedAsOfMillis, status, null
    )

    fun isInstallmentPaid(number: Int): Boolean =
        number in 1..paidInstallments || installmentPayments?.containsKey(number) == true

    val nextUnmatchedInstallment: Int?
        @Ignore get() = (1..tenureMonths).firstOrNull { !isInstallmentPaid(it) }

    val paidAmountPaise: Long
        @Ignore get() {
            val counted = emiAmountPaise * paidInstallments
            val linked = installmentPayments?.values?.sumOf { it.amountPaise } ?: 0L
            return maxOf(counted, linked)
        }
}
