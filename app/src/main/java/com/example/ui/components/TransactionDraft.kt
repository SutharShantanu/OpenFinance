package com.example.ui.components

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryAccountingRole
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType

/**
 * The two ends of a transaction as the form shows them. Spending and income use [from] only; a transfer uses both.
 * Values are an account or card key, or one of the constants below.
 */
internal data class MoneyEnds(val from: String, val to: String = UNSET)

/** Nothing chosen yet; can't be saved. */
internal const val UNSET = ""
/** The other side of a transfer is not one of the user's accounts. */
internal const val OUTSIDE = "outside"
/** An existing entry that never had an account. */
internal const val NOT_LINKED = "none"
/** A card bill payment whose card isn't known yet. */
internal const val UNMATCHED_CARD = "card"

internal fun accountKey(id: String) = "a:$id"
internal fun cardKey(id: String) = "c:$id"
private fun String.accountIdOrNull() = if (startsWith("a:")) drop(2) else null
private fun String.cardIdOrNull() = if (startsWith("c:")) drop(2) else null

private fun TransactionType.isMoneyIn() = this == TransactionType.INCOME || this == TransactionType.REFUND

internal fun typeOf(tx: TransactionEntity) = TransactionType.entries.firstOrNull { it.name == tx.type } ?: TransactionType.EXPENSE

/** Types the form lets the user pick. Adjustments and reversals carry ledger meaning a type switch would break. */
internal fun selectableTypes(tx: TransactionEntity?): List<TransactionType> = when {
    tx == null -> listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
    typeOf(tx) == TransactionType.ADJUSTMENT || typeOf(tx) == TransactionType.REVERSAL -> emptyList()
    else -> listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER, TransactionType.REFUND)
}

internal fun endsOf(tx: TransactionEntity): MoneyEnds {
    val account = tx.accountId?.let(::accountKey)
    val card = tx.creditCardId?.let(::cardKey)
    return when {
        typeOf(tx) != TransactionType.TRANSFER -> MoneyEnds(card ?: account ?: NOT_LINKED)
        tx.isCreditCardBillPayment -> MoneyEnds(account ?: OUTSIDE, card ?: UNMATCHED_CARD)
        else -> MoneyEnds(account ?: card ?: OUTSIDE, tx.destinationAccountId?.let(::accountKey) ?: OUTSIDE)
    }
}

/** Carries the chosen account over to the new type, on the side the money moves. The other side must then be chosen. */
internal fun endsAfterTypeChange(ends: MoneyEnds, old: TransactionType, new: TransactionType): MoneyEnds {
    if (old == new) return ends
    fun known(key: String) = key.accountIdOrNull() != null || (key.cardIdOrNull() != null && new != TransactionType.INCOME)
    return when {
        new == TransactionType.TRANSFER -> {
            val side = ends.from.takeIf(::known) ?: UNSET
            if (old.isMoneyIn()) MoneyEnds(from = UNSET, to = side) else MoneyEnds(from = side)
        }
        old == TransactionType.TRANSFER -> {
            val order = if (new.isMoneyIn()) listOf(ends.to, ends.from) else listOf(ends.from, ends.to)
            MoneyEnds(order.firstOrNull(::known) ?: UNSET)
        }
        else -> MoneyEnds(ends.from.takeIf { known(it) || it == NOT_LINKED } ?: UNSET)
    }
}

/** Why these ends can't be saved, or null. An existing entry the user didn't touch is always accepted. */
internal fun endsError(type: TransactionType, ends: MoneyEnds, original: TransactionEntity?): String? = when {
    original != null && typeOf(original) == type && endsOf(original) == ends -> null
    type != TransactionType.TRANSFER -> if (ends.from == UNSET) "Select an account." else null
    ends.from == UNSET -> "Select where the money comes from."
    ends.to == UNSET -> "Select where the money goes."
    ends.from == ends.to && ends.from != OUTSIDE -> "Choose two different accounts for a transfer."
    ends.from.accountIdOrNull() == null && ends.to.accountIdOrNull() == null && ends.to.cardIdOrNull() == null ->
        "At least one side must be one of your accounts."
    ends.from.cardIdOrNull() != null && ends.to != OUTSIDE -> "Pay this from a bank account."
    else -> null
}

/** Writes [type] and [ends] onto the entry. Untouched ends keep every stored link, even ones the form can't show. */
internal fun TransactionEntity.withEnds(type: TransactionType, ends: MoneyEnds, original: TransactionEntity?): TransactionEntity {
    if (original != null && typeOf(original) == type && endsOf(original) == ends) return this
    val transfer = type == TransactionType.TRANSFER
    return copy(
        type = type.name,
        accountId = ends.from.accountIdOrNull(),
        destinationAccountId = if (transfer) ends.to.accountIdOrNull() else null,
        creditCardId = ends.from.cardIdOrNull() ?: if (transfer) ends.to.cardIdOrNull() else null,
        isCreditCardBillPayment = transfer && (ends.to.cardIdOrNull() != null || ends.to == UNMATCHED_CARD)
    )
}

/** Categories offered for [type]. For transfers these are the lending and settlement ones, and picking none is fine. */
internal fun categoriesFor(type: TransactionType, categories: List<CategoryEntity>): List<CategoryEntity> {
    val active = categories.filter { !it.isArchived && !it.isDeleted }
    return when {
        type == TransactionType.TRANSFER -> active.filter { it.accountingRole == CategoryAccountingRole.TRANSFER.name }
        type.isMoneyIn() -> active.filter { it.type == CategoryType.INCOME.name }
        else -> active.filter { it.type == CategoryType.EXPENSE.name }
    }
}

private val ESSENTIALS = setOf("cat_groceries", "cat_housing", "cat_bills", "cat_transport", "cat_health", "cat_education", "cat_insurance")

/** Categories under the headings of the category list, empty headings left out. */
internal fun groupCategories(categories: List<CategoryEntity>): List<Pair<String, List<CategoryEntity>>> {
    fun group(c: CategoryEntity) = when {
        c.accountingRole == CategoryAccountingRole.TRANSFER.name -> "Lending & transfers"
        c.type == CategoryType.INCOME.name -> "Income"
        c.accountingRole != CategoryAccountingRole.EXPENSE.name || c.id == "cat_charges" -> "Financial"
        c.id in ESSENTIALS -> "Essentials"
        else -> "Lifestyle"
    }
    val byGroup = categories.groupBy(::group)
    return listOf("Essentials", "Lifestyle", "Financial", "Income", "Lending & transfers")
        .mapNotNull { name -> byGroup[name]?.let { name to it } }
}

fun AccountEntity.shortLabel(): String =
    if (lastFourDigits.isBlank() || name.contains(lastFourDigits)) name else "$name ••$lastFourDigits"

fun CreditCardEntity.shortLabel(): String =
    listOf(bankName, nickname).filter { it.isNotBlank() }.distinct().joinToString(" ") + if (lastFourDigits.isBlank()) "" else " ••$lastFourDigits"
