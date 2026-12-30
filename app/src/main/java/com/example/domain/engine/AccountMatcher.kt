package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType

/**
 * The only rules that decide which account a bank message belongs to, and whether it may change that balance.
 *
 * - Same account means same bank and same digits. All four digits are compared when both sides have them.
 * - A balance set to stay manual is never replaced.
 * - Otherwise the newest balance wins: typed in, corrected, or read from a bank message.
 * - When more than one account fits, nothing is changed.
 */
object AccountMatcher {

    fun sameDigits(a: String, b: String): Boolean {
        val length = minOf(a.length, b.length, 4)
        return length >= 3 && a.takeLast(length) == b.takeLast(length)
    }

    /** Older accounts may carry the bank only in their name. */
    fun sameBank(account: AccountEntity, bank: String): Boolean =
        WhatsAppBalanceParser.bankNamesMatch(account.institution.ifBlank { account.name }, bank)

    fun isSameAccount(account: AccountEntity, bank: String, digits: String): Boolean =
        sameDigits(account.lastFourDigits, digits) && sameBank(account, bank)

    /** Entered by the user and not yet confirmed by a bank message. */
    fun isTyped(account: AccountEntity): Boolean =
        account.balanceProvenance == BalanceProvenance.CALCULATED.name || account.balanceProvenance == BalanceProvenance.MANUAL.name

    fun keepsManualBalance(account: AccountEntity): Boolean = account.balanceProvenance == BalanceProvenance.MANUAL.name

    /** The live account a message is about: null when none fits, or when several do and the message can't tell them apart. */
    fun findUnique(accounts: List<AccountEntity>, bank: String, digits: String): AccountEntity? =
        accounts.filter { !it.isDeleted && !it.isArchived && isSameAccount(it, bank, digits) }.singleOrNull()

    fun correctedAtMillis(account: AccountEntity, transactions: List<TransactionEntity>): Long = transactions
        .filter { !it.isDeleted && it.accountId == account.id && it.type == TransactionType.ADJUSTMENT.name }
        .maxOfOrNull { it.timestampMillis } ?: 0L

    /**
     * When the current balance was last known to be right: typed in, corrected by the user, or read from a bank
     * message ([messageAtMillis]). 0 when never. An older message must not replace it, and older entries found
     * later are already part of it.
     */
    fun balanceKnownAtMillis(account: AccountEntity, transactions: List<TransactionEntity>, messageAtMillis: Long?): Long = maxOf(
        messageAtMillis ?: 0L,
        if (isTyped(account)) account.createdAt else 0L,
        correctedAtMillis(account, transactions)
    )

    /**
     * Account or card for a detected entry, as (accountId, cardId). [source] is the bank or app that reported it.
     * A different known bank never matches an account the user typed in. For accounts found through SMS it still can,
     * because one bank's UPI app reports payments made from another bank's account.
     */
    fun matchEntry(hint: String, source: String, accounts: List<AccountEntity>, cards: List<CreditCardEntity>): Pair<String?, String?> {
        val digits = hint.filter { it.isDigit() }
        val liveCards = cards.filter { !it.isDeleted }
        fun ofSource(card: CreditCardEntity) = source.isNotBlank() && card.bankName.isNotBlank() &&
            (card.bankName.contains(source, ignoreCase = true) || source.contains(card.bankName, ignoreCase = true))
        if (digits.length == 2) {
            val hit = liveCards.filter { ofSource(it) && it.lastFourDigits.endsWith(digits) }
            if (hit.size == 1) return null to hit.first().id
        }
        if (digits.length < 3) return null to null
        val cardHits = liveCards.filter { sameDigits(it.lastFourDigits, digits) }
        (cardHits.firstOrNull(::ofSource) ?: cardHits.singleOrNull())?.let { return null to it.id }

        val live = accounts.filter { !it.isDeleted && !it.isArchived && sameDigits(it.lastFourDigits, digits) }
        val sourceIsBank = WhatsAppBalanceParser.bankForTitle(source) != null
        val match = live.filter { sameBank(it, source) }.let { own ->
            if (own.isNotEmpty()) own.singleOrNull()
            else live.singleOrNull()?.takeIf { !sourceIsBank || !isTyped(it) }
        }
        return match?.id to null
    }
}
