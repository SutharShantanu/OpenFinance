package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.engine.IncomeEntryStatus
import com.example.domain.engine.IncomeSourceKind
import com.example.domain.engine.ReconciliationStatus
import java.util.UUID
import kotlinx.serialization.Serializable

/**
 * Unified income source (salary or non-salary).
 * Financial invariant: schedules/expected amounts never affect account balances until received.
 */
@Serializable
@Entity(tableName = "income_sources")
data class IncomeSourceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: String = IncomeSourceKind.OTHER.name,
    val expectedAmountPaise: Long = 0L,
    val frequency: String = RecurrenceFrequency.MONTHLY.name,
    val expectedDayOfMonth: Int = 1,
    val nextExpectedDateMillis: Long? = null,
    val accountId: String? = null,
    val categoryId: String? = null,
    val isArchived: Boolean = false,
    val notes: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

/**
 * Expected vs received income entry for a specific period (supports partial and delayed payments).
 * Only actual received payments link to an INCOME transaction in the ledger.
 */
@Serializable
@Entity(tableName = "income_entries", indices = [Index("sourceId")])
data class IncomeEntryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sourceId: String,
    val periodKey: String,
    val expectedAmountPaise: Long,
    val receivedAmountPaise: Long = 0L,
    val expectedDateMillis: Long,
    val receivedDateMillis: Long? = null,
    val status: String = IncomeEntryStatus.EXPECTED.name,
    val linkedTransactionId: String? = null,
    val accountId: String? = null,
    val notes: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

/**
 * Persisted payslip record metadata (SAF PDF, Google Drive PDF, or manual entry).
 * Raw PDF text/passwords are never stored here or logged.
 */
@Serializable
@Entity(tableName = "payslip_records", indices = [Index("monthKey")])
data class PayslipRecordEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val salaryRecordId: String? = null,
    val employerName: String = "",
    val monthKey: String,
    val source: String = "MANUAL", // SAF_PDF, DRIVE_PDF, MANUAL
    val localFileName: String = "",
    val localFilePath: String? = null,
    val driveFileId: String? = null,
    val grossPaise: Long? = null,
    val totalDeductionsPaise: Long? = null,
    val netPaise: Long? = null,
    val employeeEpfPaise: Long? = null,
    val employerEpfPaise: Long? = null,
    val epsPaise: Long? = null,
    val variablePaise: Long? = null,
    val bonusPaise: Long? = null,
    val reimbursementPaise: Long? = null,
    val isLocked: Boolean = false,
    val reviewedByUser: Boolean = false,
    val reconciliationStatus: String = ReconciliationStatus.PENDING_CREDIT.name,
    val notes: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)

/**
 * Optional facts about the user's provident fund account. One row, [PfAccountEntity.PRIMARY_ID].
 *
 * The opening balance is a starting point, never a contribution. [openingBalanceDate] is a yyyy-MM-dd day,
 * so it doesn't move between time zones. Only the last four UAN digits are ever stored: they identify the
 * account to its owner, are shown masked, and are left out of plain-text exports and [toString].
 */
@Serializable
@Entity(tableName = "pf_accounts")
data class PfAccountEntity(
    @PrimaryKey val id: String = PRIMARY_ID,
    val establishmentName: String = "",
    val uanLastFour: String? = null,
    val openingBalancePaise: Long? = null,
    val openingBalanceDate: String? = null,
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
) {
    override fun toString(): String =
        "PfAccountEntity(id=$id, hasUan=${uanLastFour != null}, hasOpeningBalance=${openingBalancePaise != null}, revision=$revision)"

    companion object {
        const val PRIMARY_ID = "pf_primary"
    }
}

/**
 * Monthly statutory EPF/EPS contribution record with strictly separated buckets:
 * Employee EPF, Employer EPF, and EPS (pension).
 * Audit trail is recorded in [auditNote] for manual corrections.
 */
@Serializable
@Entity(tableName = "epf_contributions", indices = [Index("monthKey")])
data class EpfContributionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val monthKey: String,
    val employerName: String = "",
    val epfWagePaise: Long = 0L,
    val epsWagePaise: Long = 0L,
    val employeeEpfPaise: Long = 0L,
    val employerEpfPaise: Long = 0L,
    val epsPaise: Long = 0L,
    val source: String = "MANUAL", // PASSBOOK_PDF, EPFO_SMS, MANUAL, SALARY_STRUCTURE
    val isEstimated: Boolean = false,
    val auditNote: String = "",
    val isDemoData: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val isDeleted: Boolean = false
)
