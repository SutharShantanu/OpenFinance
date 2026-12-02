package com.example.data.local

import androidx.sqlite.db.SupportSQLiteDatabase

/** Recover old links only when the saved note identifies one loan. Never turn a bare counter into a payment. */
internal fun migratePaymentNotes(db: SupportSQLiteDatabase) {
    data class LegacyLoan(val id: String, val name: String, val tenure: Int)
    val loans = db.query("SELECT id, name, tenureMonths FROM loans WHERE isDeleted = 0").use { rows ->
        buildList { while (rows.moveToNext()) add(LegacyLoan(rows.getString(0), rows.getString(1), rows.getInt(2))) }
    }
    val installmentSuffix = Regex("""^(.+) EMI #(\d+)$""")
    val changes = mutableListOf<Triple<String, String, Int?>>()
    db.query("SELECT id, notes FROM transactions WHERE paymentTarget IS NULL AND notes LIKE '%Paid: %'").use { rows ->
        while (rows.moveToNext()) {
            val tags = rows.getString(1).split(" · ").map { it.trim() }
                .filter { it.startsWith("Paid: ") }.map { it.removePrefix("Paid: ") }
            if (tags.isEmpty()) continue
            val matches = tags.map { installmentSuffix.matchEntire(it) }
            val match = matches.first()
            val loan = match?.let { m -> loans.singleOrNull { it.name == m.groupValues[1] } }
            val number = match?.groupValues?.get(2)?.toIntOrNull()
            val target = when {
                matches.all { it == null } -> "legacy:bill"
                loan != null && number != null && number in 1..loan.tenure &&
                    matches.all { it?.groupValues?.get(1) == loan.name } -> "loan:${loan.id}"
                else -> "" // Multiple owners or a renamed loan: keep the debit available for an explicit choice.
            }
            changes += Triple(rows.getString(0), target, number.takeIf { target.startsWith("loan:") })
        }
    }
    for ((id, target, number) in changes) {
        db.execSQL("UPDATE transactions SET paymentTarget = ?, paymentInstallment = ? WHERE id = ?", arrayOf(target, number, id))
    }
}
