package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import kotlin.math.max

sealed interface LedgerValidationResult {
    data object Valid : LedgerValidationResult
    data class Invalid(val reasons: List<String>) : LedgerValidationResult {
        val message: String get() = reasons.joinToString(" ")
    }
}

data class SalaryReconciliation(
    val grossPaise: Long,
    val otherDeductionsPaise: Long,
    val employeeEpfPaise: Long,
    val employerEpfPaise: Long,
    val epsPaise: Long,
    val expectedNetPaise: Long,
    val actualNetPaise: Long
) {
    /** Positive means net credited > expected net; negative means shortfall. */
    val variancePaise: Long get() = actualNetPaise - expectedNetPaise
    val isReconciled: Boolean get() = variancePaise == 0L
    val totalEmployerRetirementPaise: Long get() = employerEpfPaise + epsPaise
}

data class LoanEmiPosting(
    val outstandingBeforePaise: Long,
    val principalReducedPaise: Long,
    val interestExpensePaise: Long,
    val outstandingAfterPaise: Long
)

/**
 * Pure domain validator enforcing OpenFinance financial ledger invariants.
 * All mutations entering [com.example.data.repository.FinanceRepository] must satisfy these rules.
 */
object LedgerValidator {

    fun validateTransaction(tx: TransactionEntity): LedgerValidationResult {
        val errors = mutableListOf<String>()
        val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull()
        if (type == null) {
            errors += "Unknown transaction type '${tx.type}'."
            return LedgerValidationResult.Invalid(errors)
        }

        if (type == TransactionType.ADJUSTMENT) {
            if (tx.amountPaise == 0L) errors += "Adjustment amount cannot be zero."
        } else {
            if (tx.amountPaise <= 0L) errors += "Transaction amount must be positive."
        }

        if (tx.isCreditCardBillPayment) {
            if (type != TransactionType.TRANSFER) {
                errors += "Credit card bill payments must be recorded as TRANSFER to avoid double-counting expenses."
            }
            // Note: creditCardId may be null transiently for unlinked BharatConnect/CRED repayments awaiting card match.
        }

        if (type == TransactionType.TRANSFER && !tx.isCreditCardBillPayment) {
            if (!tx.accountId.isNullOrBlank() && tx.accountId == tx.destinationAccountId) {
                errors += "Transfer source and destination accounts must be distinct."
            }
        }

        if (type == TransactionType.REVERSAL && tx.linkedTransactionId.isNullOrBlank()) {
            // Reversal without link is allowed in rare imported records, so we do not reject it here.
        }

        return if (errors.isEmpty()) LedgerValidationResult.Valid else LedgerValidationResult.Invalid(errors)
    }

    fun requireValidTransaction(tx: TransactionEntity) {
        val result = validateTransaction(tx)
        if (result is LedgerValidationResult.Invalid) {
            throw IllegalArgumentException(result.message)
        }
    }

    fun validateLoanEmiSplit(
        emiPaise: Long,
        principalComponentPaise: Long,
        interestComponentPaise: Long
    ): LedgerValidationResult {
        val errors = mutableListOf<String>()
        if (emiPaise <= 0L) errors += "EMI amount must be positive."
        if (principalComponentPaise < 0L) errors += "Principal component cannot be negative."
        if (interestComponentPaise < 0L) errors += "Interest component cannot be negative."
        if (principalComponentPaise + interestComponentPaise != emiPaise) {
            errors += "Principal ($principalComponentPaise) + interest ($interestComponentPaise) must equal EMI ($emiPaise)."
        }
        return if (errors.isEmpty()) LedgerValidationResult.Valid else LedgerValidationResult.Invalid(errors)
    }

    /**
     * Applies an EMI split so ONLY the principal component reduces outstanding loan liability.
     * Interest is tracked separately as expense and never reduces principal.
     */
    fun applyLoanEmiPrincipalOnly(
        outstandingBeforePaise: Long,
        principalComponentPaise: Long,
        interestComponentPaise: Long
    ): LoanEmiPosting {
        require(outstandingBeforePaise >= 0L) { "Outstanding loan balance cannot be negative." }
        val emi = principalComponentPaise + interestComponentPaise
        val validation = validateLoanEmiSplit(emi, principalComponentPaise, interestComponentPaise)
        require(validation is LedgerValidationResult.Valid) {
            (validation as LedgerValidationResult.Invalid).message
        }
        val principalApplied = minOf(outstandingBeforePaise, principalComponentPaise)
        val after = max(0L, outstandingBeforePaise - principalApplied)
        return LoanEmiPosting(
            outstandingBeforePaise = outstandingBeforePaise,
            principalReducedPaise = principalApplied,
            interestExpensePaise = interestComponentPaise,
            outstandingAfterPaise = after
        )
    }

    fun validateSalaryRecord(record: SalaryRecordEntity): LedgerValidationResult {
        val errors = mutableListOf<String>()
        if (record.monthlyGrossPaise < 0L) errors += "Monthly gross salary cannot be negative."
        if (record.deductionsPaise < 0L) errors += "Deductions cannot be negative."
        if (record.actualInHandPaise < 0L) errors += "Net credited salary cannot be negative."
        if (record.pfContributionPaise < 0L) errors += "PF contribution cannot be negative."
        if (record.employeeEpfPaise < 0L) errors += "Employee EPF cannot be negative."
        if (record.employerEpfPaise < 0L) errors += "Employer EPF cannot be negative."
        if (record.epsPaise < 0L) errors += "EPS contribution cannot be negative."
        if (record.monthlyGrossPaise > 0L && record.actualInHandPaise > record.monthlyGrossPaise) {
            errors += "Net credited salary cannot exceed monthly gross salary."
        }
        return if (errors.isEmpty()) LedgerValidationResult.Valid else LedgerValidationResult.Invalid(errors)
    }

    fun requireValidSalaryRecord(record: SalaryRecordEntity) {
        val result = validateSalaryRecord(record)
        if (result is LedgerValidationResult.Invalid) {
            throw IllegalArgumentException(result.message)
        }
    }

    /**
     * Reconciles gross salary, deductions, net salary, and separate statutory retirement buckets:
     * employee EPF (deducted from gross), employer EPF (non-cash retirement), and EPS (pension).
     * When [SalaryRecordEntity.employeeEpfPaise] is 0 and legacy [SalaryRecordEntity.pfContributionPaise] > 0,
     * falls back to the legacy field for backward compatibility with older records.
     */
    fun reconcileSalary(record: SalaryRecordEntity): SalaryReconciliation {
        val employeeEpf = if (record.employeeEpfPaise > 0L) record.employeeEpfPaise else record.pfContributionPaise
        val expectedNet = (record.monthlyGrossPaise - record.deductionsPaise - employeeEpf).coerceAtLeast(0L)
        return SalaryReconciliation(
            grossPaise = record.monthlyGrossPaise,
            otherDeductionsPaise = record.deductionsPaise,
            employeeEpfPaise = employeeEpf,
            employerEpfPaise = record.employerEpfPaise,
            epsPaise = record.epsPaise,
            expectedNetPaise = expectedNet,
            actualNetPaise = record.actualInHandPaise
        )
    }

    fun validateGoalContribution(amountPaise: Long): LedgerValidationResult {
        return if (amountPaise > 0L) {
            LedgerValidationResult.Valid
        } else {
            LedgerValidationResult.Invalid(listOf("Goal allocation amount must be positive."))
        }
    }

    fun validateRecurringPayment(payment: RecurringPaymentEntity): LedgerValidationResult {
        val errors = mutableListOf<String>()
        if (payment.amountPaise <= 0L) errors += "Recurring payment amount must be positive."
        if (payment.title.isBlank()) errors += "Recurring payment title is required."
        return if (errors.isEmpty()) LedgerValidationResult.Valid else LedgerValidationResult.Invalid(errors)
    }

    fun validateAccount(account: AccountEntity): LedgerValidationResult {
        val errors = mutableListOf<String>()
        if (account.name.isBlank()) errors += "Account name is required."
        if (runCatching { AccountType.valueOf(account.type) }.isFailure) {
            errors += "Unknown account type '${account.type}'."
        }
        val digits = account.lastFourDigits.trim()
        if (digits.isNotEmpty() && (digits.length > 4 || !digits.all(Char::isDigit))) {
            errors += "Account reference must contain at most 4 digits."
        }
        if (account.interestRateBps < 0) errors += "Account interest rate cannot be negative."
        return if (errors.isEmpty()) LedgerValidationResult.Valid else LedgerValidationResult.Invalid(errors)
    }

    fun requireValidAccount(account: AccountEntity) {
        val result = validateAccount(account)
        if (result is LedgerValidationResult.Invalid) throw IllegalArgumentException(result.message)
    }

    /**
     * Validates credit card metadata and enforces sensitive-data minimization:
     * never permits storing full PAN digits or CVV in card reference fields.
     */
    fun validateCreditCard(card: CreditCardEntity): LedgerValidationResult {
        val errors = mutableListOf<String>()
        if (card.bankName.isBlank()) errors += "Card issuer bank name is required."
        if (card.nickname.isBlank()) errors += "Card name is required."
        val digits = card.lastFourDigits.trim()
        if (digits.length > 4 || (digits.isNotEmpty() && !digits.all(Char::isDigit))) {
            errors += "Only the last 4 card digits may be stored (never full card number or CVV)."
        }
        if (card.creditLimitPaise < 0L) errors += "Credit limit cannot be negative."
        if (card.billingDayOfMonth !in 1..31) errors += "Billing day must be between 1 and 31."
        if (card.dueDayOfMonth !in 1..31) errors += "Due day must be between 1 and 31."
        if (card.statementBalancePaise < 0L) errors += "Statement balance cannot be negative."
        if (card.minimumDuePaise < 0L) errors += "Minimum due cannot be negative."
        return if (errors.isEmpty()) LedgerValidationResult.Valid else LedgerValidationResult.Invalid(errors)
    }

    fun requireValidCreditCard(card: CreditCardEntity) {
        val result = validateCreditCard(card)
        if (result is LedgerValidationResult.Invalid) throw IllegalArgumentException(result.message)
    }

    fun validateLoan(loan: LoanEntity): LedgerValidationResult {
        val errors = mutableListOf<String>()
        if (loan.name.isBlank()) errors += "Loan name is required."
        if (loan.lender.isBlank()) errors += "Lender name is required."
        if (loan.originalPrincipalPaise <= 0L) errors += "Original principal must be positive."
        if (loan.interestRateBps < 0) errors += "Interest rate cannot be negative."
        if (loan.tenureMonths <= 0) errors += "Loan tenure must be at least 1 month."
        if (loan.paidInstallments !in 0..loan.tenureMonths) {
            errors += "Paid installments must be between 0 and tenure (${loan.tenureMonths})."
        }
        if (loan.paymentDayOfMonth !in 1..31) errors += "Payment day must be between 1 and 31."
        if (loan.emiAmountPaise < 0L) errors += "EMI amount cannot be negative."
        return if (errors.isEmpty()) LedgerValidationResult.Valid else LedgerValidationResult.Invalid(errors)
    }

    fun requireValidLoan(loan: LoanEntity) {
        val result = validateLoan(loan)
        if (result is LedgerValidationResult.Invalid) throw IllegalArgumentException(result.message)
    }
}
