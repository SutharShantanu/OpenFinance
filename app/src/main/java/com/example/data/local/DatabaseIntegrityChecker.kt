package com.example.data.local

import androidx.sqlite.db.SupportSQLiteDatabase

sealed interface DatabaseHealthStatus {
    data class Healthy(val tableCount: Int, val schemaVersion: Int) : DatabaseHealthStatus
    data class Corrupted(val details: List<String>) : DatabaseHealthStatus
    data class Unavailable(val reason: String, val cause: Throwable? = null) : DatabaseHealthStatus
}

/**
 * Performs SQLite integrity checks and schema sanity checks on the encrypted database.
 * Never mutates or deletes user data; callers decide how to surface recovery actions.
 */
object DatabaseIntegrityChecker {

    private val REQUIRED_TABLES = setOf(
        "accounts",
        "categories",
        "transactions",
        "credit_cards",
        "loans",
        "salary_records",
        "budgets",
        "savings_goals",
        "goal_contributions",
        "recurring_payments",
        "detection_records",
        "sync_outbox",
        "transaction_splits",
        "investments",
        "person_debts"
    )

    fun check(database: OpenFinanceDatabase): DatabaseHealthStatus {
        return try {
            val db = database.openHelper.readableDatabase
            check(db)
        } catch (t: Throwable) {
            DatabaseHealthStatus.Unavailable(
                reason = t.message ?: "Unable to open encrypted database.",
                cause = t
            )
        }
    }

    fun check(db: SupportSQLiteDatabase): DatabaseHealthStatus {
        return try {
            val integrityIssues = mutableListOf<String>()
            db.query("PRAGMA integrity_check").use { cursor ->
                while (cursor.moveToNext()) {
                    val result = cursor.getString(0).orEmpty()
                    if (!result.equals("ok", ignoreCase = true)) {
                        integrityIssues += result
                    }
                }
            }
            if (integrityIssues.isNotEmpty()) {
                return DatabaseHealthStatus.Corrupted(integrityIssues)
            }

            val tables = mutableSetOf<String>()
            db.query(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    tables += cursor.getString(0)
                }
            }
            val missing = REQUIRED_TABLES - tables
            if (missing.isNotEmpty()) {
                return DatabaseHealthStatus.Corrupted(
                    listOf("Missing required tables: ${missing.sorted().joinToString()}")
                )
            }
            DatabaseHealthStatus.Healthy(tableCount = tables.size, schemaVersion = db.version)
        } catch (t: Throwable) {
            DatabaseHealthStatus.Unavailable(
                reason = t.message ?: "Integrity check failed.",
                cause = t
            )
        }
    }
}
