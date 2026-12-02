package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DebugRealSmsSyncTest {

    @Test
    fun dumpRealInboxSync() = runBlocking {
        val path = System.getenv("SMS_DUMP") ?: return@runBlocking
        val msgs = (Json.parseToJsonElement(File(path).readText()) as JsonArray).map {
            val o = it as JsonObject
            SmsMessage(
                (o["a"] as JsonPrimitive).content,
                (o["b"] as JsonPrimitive).content,
                (o["d"] as JsonPrimitive).content.toLong()
            )
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context)
        val repo = FinanceRepository(db.dao(), prefs, db)
        val insights = SmsInsightEngine.analyze(msgs)
        println("INSIGHTS accounts=${insights.accounts.size} cards=${insights.cards.size} emis=${insights.emis.size} txMsgs=${insights.transactionMessages.size}")
        insights.accounts.forEach { println("  IA $it") }
        insights.cards.forEach { println("  IC $it") }
        insights.emis.forEach { println("  IE $it") }

        val now = System.currentTimeMillis()
        val result = repo.syncFromSms(msgs, now)
        println("RESULT $result")
        val txs = db.dao().getTransactionsOnce()
        db.dao().getAllAccountsIncludingDeleted().forEach { a ->
            println(
                "ACCOUNT id=${a.id} name=${a.name} inst=${a.institution} last4=${a.lastFourDigits} " +
                    "opening=${a.openingBalancePaise} offset=${a.reconciliationOffsetPaise} " +
                    "prov=${a.balanceProvenance} archived=${a.isArchived} deleted=${a.isDeleted} " +
                    "balance=${AccountingEngine.computeAccountBalancePaise(a, txs)}"
            )
        }
        db.dao().getCreditCardsOnce().forEach { c ->
            val s = AccountingEngine.computeCreditCardSummary(c, txs, now)
            println(
                "CARD id=${c.id} ${c.bankName} ${c.nickname} last4=${c.lastFourDigits} limit=${c.creditLimitPaise} " +
                    "statement=${c.statementBalancePaise} minDue=${c.minimumDuePaise} dueDay=${c.dueDayOfMonth} " +
                    "billingDay=${c.billingDayOfMonth} lastStmt=${c.lastStatementMillis} adj=${c.manualOutstandingAdjustmentPaise} " +
                    "unbilled=${s.unbilledPaise} outstanding=${s.currentOutstandingPaise} due=${s.nextDueDateMillis}"
            )
        }
        db.dao().getLoansOnce().forEach { l ->
            println("LOAN id=${l.id} name=${l.name} lender=${l.lender} type=${l.loanType} principal=${l.originalPrincipalPaise} emi=${l.emiAmountPaise} tenure=${l.tenureMonths} paid=${l.paidInstallments} start=${l.startDateMillis} dueDay=${l.paymentDayOfMonth}")
        }
        db.dao().getRecurringPaymentsOnce().forEach { r ->
            println("RECURRING id=${r.id} title=${r.title} amount=${r.amountPaise} due=${r.nextDueDateMillis} cat=${r.categoryId} active=${r.isActive} confirmed=${r.isConfirmed}")
        }
        println("TX count=${txs.size} uncategorized=${txs.count { !it.isDeleted && it.status == TransactionStatus.CONFIRMED.name && it.categoryId == null && it.type != TransactionType.TRANSFER.name && it.type != TransactionType.REVERSAL.name }}")
        println("DETECTIONS=${db.dao().getDetectionsOnce().size} pending=${db.dao().getDetectionsOnce().count { it.status == "PENDING" }}")
        txs.sortedByDescending { it.timestampMillis }.take(25).forEach {
            println("  TX ${it.timestampMillis} ${it.type} ${it.amountPaise} acct=${it.accountId} card=${it.creditCardId} cat=${it.categoryId} m=${it.merchant} src=${it.source} status=${it.status}")
        }
        txs.filter { it.merchant == "9215676766" }.forEach { t ->
            println("NUMSMS ${t.timestampMillis} ${t.type} ${t.amountPaise} ${msgs.firstOrNull { it.timestampMillis == t.timestampMillis }?.body}")
        }
        val uncat = txs.filter { !it.isDeleted && it.status == TransactionStatus.CONFIRMED.name && it.categoryId == null && it.type != TransactionType.TRANSFER.name && it.type != TransactionType.REVERSAL.name }
        uncat.groupBy { it.merchant }.entries.sortedByDescending { it.value.size }.take(15).forEach { (m, list) ->
            println("  UNCAT x${list.size} $m")
        }
    }
}
