package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "salary_records")
data class SalaryRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val employerName: String,
    val designation: String,
    val effectiveDateMillis: Long,
    val monthlyGrossPaise: Long,
    val fixedCompensationPaise: Long,
    val variableCompensationPaise: Long,
    val annualCtcPaise: Long,
    val actualInHandPaise: Long,
    val deductionsPaise: Long,
    val pfContributionPaise: Long,
    /** Distinct statutory EPF/EPS components (added in DB schema v7). */
    val employeeEpfPaise: Long = 0L,
    val employerEpfPaise: Long = 0L,
    val epsPaise: Long = 0L,
    /** Flexible component-based salary structure & lifecycle metadata (added in DB schema v9). */
    val effectiveToMillis: Long? = null,
    val payFrequency: String = "MONTHLY",
    val payDayOfMonth: Int = 3,
    /** False: paid the month after the one worked, as before schema v11. True: paid within the month worked. */
    @ColumnInfo(defaultValue = "0") val paidInSameMonth: Boolean = false,
    val isArchived: Boolean = false,
    val componentsJson: String = "[]",
    val incrementPercentBps: Int = 0,
    val notes: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

@Serializable
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val categoryId: String? = null,
    val periodType: String = BudgetPeriodType.MONTHLY.name,
    val monthKey: String,
    val limitPaise: Long,
    val rolloverEnabled: Boolean = false,
    val rolloverCarriedPaise: Long = 0L,
    val alert50: Boolean = true,
    val alert75: Boolean = true,
    val alert90: Boolean = true,
    val alert100: Boolean = true,
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

@Serializable
@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String = GoalCategory.GENERAL.name,
    val targetAmountPaise: Long,
    val savedAmountPaise: Long = 0L,
    val deadlineMillis: Long,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val notes: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

@Serializable
@Entity(tableName = "goal_contributions", indices = [Index("goalId")])
data class GoalContributionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val goalId: String,
    val amountPaise: Long,
    val timestampMillis: Long = System.currentTimeMillis(),
    val accountId: String? = null,
    val notes: String = "",
    val isDemoData: Boolean = false
)

@Serializable
@Entity(tableName = "recurring_payments")
data class RecurringPaymentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: String = TransactionType.EXPENSE.name,
    val amountPaise: Long,
    val frequency: String = RecurrenceFrequency.MONTHLY.name,
    val nextDueDateMillis: Long,
    val accountId: String? = null,
    val categoryId: String? = null,
    val reminderDaysBefore: Int = 2,
    val isConfirmed: Boolean = true,
    val isActive: Boolean = true,
    val lastPaidMillis: Long? = null,
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

@Serializable
@Entity(tableName = "detection_records")
data class DetectionRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val rawSource: String = TransactionSource.NOTIFICATION.name,
    val sourceLabel: String,
    val amountPaise: Long,
    val direction: String = DetectionDirection.DEBIT.name,
    val merchant: String,
    val accountHint: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val confidencePercent: Int,
    val suggestedCategoryId: String? = null,
    val matchedDuplicateTxId: String? = null,
    val status: String = DetectionStatus.PENDING.name,
    val notes: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "sync_outbox")
data class SyncOutboxEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val revision: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val syncState: String = SyncState.PENDING.name
)
