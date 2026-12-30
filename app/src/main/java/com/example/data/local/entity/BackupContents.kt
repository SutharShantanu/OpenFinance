package com.example.data.local.entity

import kotlinx.serialization.Serializable

/** What the user can include in a backup. [CORE] is always in: other records point to it. */
@Serializable
enum class BackupGroup(val title: String, val detail: String) {
    CORE("Accounts, cards and transactions", "Always included, so balances stay right"),
    PLANS("Loans, budgets, goals and bills", "Plans and payment history"),
    SALARY("Salary, income and PF", "Salary records, payslip figures, EPF and EPS"),
    WEALTH("Investments and IOUs", "Investments, money lent and borrowed"),
    DOCUMENTS("Payslip PDFs and receipts", "The files themselves"),
    SETTINGS("Rules and policies", "Learned payee rules, insurance policies and tax inputs")
}

/** A file carried inside an encrypted backup. [id] is the payslip record or receipt it belongs to. */
@Serializable
data class BackupAttachment(val kind: String, val id: String, val name: String, val mimeType: String, val dataBase64: String) {
    companion object {
        const val PAYSLIP = "PAYSLIP"
        const val RECEIPT = "RECEIPT"
    }
}

/** Kinds of records that can be deleted on their own. */
enum class DeleteGroup(val title: String, val detail: String) {
    TRANSACTIONS("Transactions, splits and receipts", "Account and card balances stay as they are now"),
    ACCOUNTS("Accounts and cards", "Also deletes all transactions"),
    PLANS("Loans, budgets, goals and bills", "Payments you made stay in Activity"),
    SALARY("Salary, payslips, income and PF", "Bank credits stay in Activity"),
    WEALTH("Investments and IOUs", "Money lent or borrowed as a transaction stays in Activity"),
    DOCUMENTS("Payslip PDFs and receipts", "The files only; the figures stay")
}
