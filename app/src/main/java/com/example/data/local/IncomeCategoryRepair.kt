package com.example.data.local

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema v9 builds filed income under two category ids that no category had.
 *
 * - `cat_other_income` is now a built-in category, so those entries become valid without being touched.
 *   Databases that never used it get it with the other built-in categories.
 * - `cat_refunds` was a misspelling of the built-in `cat_refund`; entries are pointed at it.
 *
 * Interest and dividend sources get their matching category for future receipts. Entries already recorded
 * keep the category they were filed under. Safe to run again, and also run after restoring an older backup.
 */
internal fun repairIncomeCategories(db: SupportSQLiteDatabase) {
    db.execSQL(
        """INSERT OR IGNORE INTO categories (id, name, type, iconName, colorHex, isDefault, parentId, accountingRole, sortOrder, isArchived, updatedAt, isDeleted)
           SELECT 'cat_other_income', 'Other Income', 'INCOME', 'payments', 4283723379, 1, NULL, 'INCOME', 0, 0, 0, 0
           WHERE EXISTS (SELECT 1 FROM transactions WHERE categoryId = 'cat_other_income')
              OR EXISTS (SELECT 1 FROM income_sources WHERE categoryId = 'cat_other_income')"""
    )
    val ownCategory = db.query("SELECT 1 FROM categories WHERE id = 'cat_refunds'").use { it.moveToFirst() }
    if (!ownCategory) {
        listOf("transactions", "transaction_splits", "income_sources").forEach {
            db.execSQL("UPDATE $it SET categoryId = 'cat_refund' WHERE categoryId = 'cat_refunds'")
        }
    }
    db.execSQL("UPDATE income_sources SET categoryId = 'cat_interest' WHERE categoryId = 'cat_other_income' AND kind IN ('INTEREST', 'DIVIDENDS')")
}
