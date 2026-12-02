package com.example.data.local.entity

import kotlinx.serialization.Serializable

@Serializable
enum class AccountType(val label: String) {
    SAVINGS("Savings Account"),
    CURRENT("Current Account"),
    CASH("Cash Wallet"),
    DIGITAL_WALLET("Digital Wallet"),
    FIXED_DEPOSIT("Fixed Deposit"),
    INVESTMENT("Investment / MF"),
    OTHER_ASSET("Other Asset")
}

@Serializable
enum class BalanceProvenance(val label: String) {
    CALCULATED("Calculated"),
    MANUAL("Manual"),
    RECONCILED("Reconciled"),
    DISCOVERED("Discovered via SIM/SMS")
}

@Serializable
enum class TransactionType(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
    TRANSFER("Transfer"),
    REFUND("Refund"),
    REVERSAL("Reversal"),
    ADJUSTMENT("Adjustment")
}

@Serializable
enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    UPI_LITE("UPI Lite"),
    CARD("Card"),
    DEBIT_CARD("Debit Card"),
    CREDIT_CARD("Credit Card"),
    NET_BANKING("Net Banking"),
    CASH("Cash"),
    AUTO_DEBIT("Auto Debit"),
    OTHER("Other")
}

@Serializable
enum class TransactionSource(val label: String) {
    MANUAL("Manual"),
    NOTIFICATION("Notification"),
    CSV_IMPORT("CSV Import"),
    SMS_PASTE("SMS Paste"),
    SMS_INBOX("SMS Inbox")
}

@Serializable
enum class TransactionStatus(val label: String) {
    CONFIRMED("Confirmed"),
    PENDING("Pending"),
    REVERSED("Reversed")
}

@Serializable
enum class CategoryType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income")
}

@Serializable
enum class CategoryAccountingRole(val label: String) {
    EXPENSE("Consumption Expense"),
    INCOME("Income"),
    TRANSFER("Transfer"),
    DEBT_SERVICE("Debt Repayment / EMI"),
    INVESTMENT("Investment / Asset")
}

@Serializable
enum class LoanType(val label: String) {
    EDUCATION("Education Loan"),
    PERSONAL("Personal Loan"),
    VEHICLE("Vehicle Loan"),
    HOME("Home Loan"),
    CONSUMER_EMI("Consumer EMI"),
    CREDIT_CARD_EMI("Credit Card EMI"),
    OTHER("Other Liability")
}

@Serializable
enum class InterestRateType(val label: String) {
    FIXED("Fixed Rate"),
    VARIABLE("Variable Rate")
}

@Serializable
enum class BudgetPeriodType(val label: String) {
    MONTHLY("Monthly"),
    WEEKLY("Weekly"),
    CUSTOM("Custom Period")
}

@Serializable
enum class GoalCategory(val label: String) {
    EMERGENCY_FUND("Emergency Fund"),
    VEHICLE("Vehicle"),
    TRAVEL("Travel"),
    EDUCATION("Education"),
    ELECTRONICS("Electronics"),
    GENERAL("General Savings")
}

@Serializable
enum class RecurrenceFrequency(val label: String, val monthsInterval: Int) {
    WEEKLY("Weekly", 0),
    MONTHLY("Monthly", 1),
    QUARTERLY("Quarterly", 3),
    YEARLY("Yearly", 12)
}

@Serializable
enum class DetectionDirection(val label: String) {
    DEBIT("Debit"),
    CREDIT("Credit")
}

@Serializable
enum class DetectionStatus(val label: String) {
    PENDING("Pending Review"),
    APPROVED("Approved"),
    DISMISSED("Dismissed")
}

@Serializable
enum class SyncState(val label: String) {
    PENDING("Pending Sync"),
    SYNCED("Synced"),
    CONFLICT("Conflict")
}

@Serializable
enum class InvestmentKind(val label: String) {
    FD("Fixed Deposit"),
    EPF("EPF / PF"),
    NPS("NPS"),
    MUTUAL_FUND("Mutual Fund"),
    STOCK("Stocks & Equity"),
    PPF("PPF"),
    OTHER("Other Investment")
}

@Serializable
enum class CompoundingFrequency(val label: String, val periodsPerYear: Int) {
    MONTHLY("Monthly", 12),
    QUARTERLY("Quarterly", 4),
    YEARLY("Yearly", 1),
    NONE("Market / NAV", 0)
}

@Serializable
enum class FdPayoutMode(val label: String) {
    CUMULATIVE("Cumulative (Reinvested)"),
    MONTHLY_PAYOUT("Monthly Interest Payout"),
    QUARTERLY_PAYOUT("Quarterly Interest Payout")
}

@Serializable
enum class DebtDirection(val label: String) {
    LENT("Lent (Owed to me)"),
    BORROWED("Borrowed (I owe)")
}

@Serializable
enum class TaxRegime(val label: String) {
    NEW("New Regime"),
    OLD("Old Regime")
}
