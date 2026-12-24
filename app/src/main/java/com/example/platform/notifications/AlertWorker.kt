package com.example.platform.notifications

import com.example.domain.engine.installmentDate
import com.example.domain.engine.upcomingInstallments
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.OpenFinanceApp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.CareerEngine
import com.example.domain.engine.RecurringDetectionEngine
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class AlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    /** [subject] and [stage] together identify one alert: each is shown once, not on every 12-hour run. */
    private data class Alert(val subject: String, val stage: String, val title: String, val body: String)

    /** Due-date reminders show twice: once ahead of time and once on the day. */
    private fun dueStage(dueMillis: Long, now: Long): String {
        val due = DateUtils.formatShortDate(dueMillis)
        return if (due == DateUtils.formatShortDate(now)) "$due today" else "$due soon"
    }

    override suspend fun doWork(): Result {
        // Without permission nothing would show, so nothing may be recorded as shown either.
        if (!AlertNotificationHelper.canNotify(applicationContext)) return Result.success()
        val alerts = mutableListOf<Alert>()
        val app = applicationContext as? OpenFinanceApp ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesRepository.preferences.first()
        val repo = container.financeRepository
        val now = System.currentTimeMillis()
        val monthKey = DateUtils.currentMonthKey(now)
        val (start, end) = DateUtils.monthBounds(monthKey)

        val transactions = repo.transactions.first()

        if (prefs.notifyBudgetAlerts) {
            val budgets = repo.budgets.first().filter { !it.isDeleted && it.monthKey == monthKey }
            val txById = transactions.filter { !it.isDeleted }.associateBy { it.id }
            val monthTx = transactions.filter { !it.isDeleted && it.timestampMillis in start..end }
            budgets.forEach { budget ->
                val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(budget, monthTx, txById)
                val limit = (budget.limitPaise + budget.rolloverCarriedPaise).coerceAtLeast(1L)
                val pct = ((spent * 100L) / limit).toInt()
                val crossed = (pct >= 100 && budget.alert100) ||
                    (pct >= 90 && budget.alert90) ||
                    (pct >= 75 && budget.alert75) ||
                    (pct >= 50 && budget.alert50)
                if (crossed && pct >= 75) {
                    alerts += Alert(
                        "budget_${budget.id}_$monthKey",
                        (if (pct >= 100) 100 else if (pct >= 90) 90 else 75).toString(),
                        "Budget Alert: ${budget.name} ($pct%)",
                        "Spent ${MoneyFormatter.formatPaise(spent)} of ${MoneyFormatter.formatPaise(limit)}."
                    )
                }
            }
        }

        if (prefs.notifyCardReminders) {
            val cards = repo.creditCards.first().filter { !it.isDeleted }
            cards.forEach { card ->
                val summary = AccountingEngine.computeCreditCardSummary(card, transactions, now)
                val daysLeft = DateUtils.daysUntil(summary.nextDueDateMillis, now)
                if (daysLeft in 0..3 && summary.currentOutstandingPaise > 0L) {
                    alerts += Alert(
                        "card_${card.id}",
                        dueStage(summary.nextDueDateMillis, now),
                        "Card Bill Due Soon: ${card.nickname}",
                        "${MoneyFormatter.formatPaise(summary.currentOutstandingPaise)} due on ${DateUtils.formatDayMonth(summary.nextDueDateMillis)}."
                    )
                }
            }
        }

        if (prefs.notifyEmiReminders) {
            val loans = repo.loans.first().filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
            loans.forEach { loan ->
                val nextNumber = if (loan.installmentPayments == null) loan.paidInstallments + 1
                    else loan.upcomingInstallments(now).firstOrNull() ?: return@forEach
                val nextDue = if (loan.installmentPayments == null) DateUtils.nextOccurrenceForDayOfMonth(loan.paymentDayOfMonth, now)
                    else loan.installmentDate(nextNumber)
                val daysLeft = DateUtils.daysUntil(nextDue, now)
                if (daysLeft in 0..3) {
                    alerts += Alert(
                        "emi_${loan.id}",
                        dueStage(nextDue, now),
                        "Upcoming EMI: ${loan.name}",
                        "${MoneyFormatter.formatPaise(loan.emiAmountPaise)} due on ${DateUtils.formatDayMonth(nextDue)}."
                    )
                }
            }
        }

        if (prefs.notifyRecurringReminders) {
            val bills = repo.recurringPayments.first().filter { !it.isDeleted && it.isActive && it.isConfirmed }
            bills.forEach { bill ->
                val daysLeft = DateUtils.daysUntil(bill.nextDueDateMillis, now)
                if (daysLeft in 0..bill.reminderDaysBefore) {
                    alerts += Alert(
                        "bill_${bill.id}",
                        dueStage(bill.nextDueDateMillis, now),
                        "Recurring Payment Due: ${bill.title}",
                        "${MoneyFormatter.formatPaise(bill.amountPaise)} scheduled on ${DateUtils.formatDayMonth(bill.nextDueDateMillis)}."
                    )
                }
            }
        }

        if (prefs.notifyGoalMilestones) {
            val goals = repo.savingsGoals.first().filter { !it.isDeleted && !it.isCompleted && it.targetAmountPaise > 0L }
            goals.forEach { goal ->
                val pct = ((goal.savedAmountPaise * 100L) / goal.targetAmountPaise).toInt()
                val daysLeft = DateUtils.daysUntil(goal.deadlineMillis, now)
                if (pct >= 80 || daysLeft in 0..7) {
                    alerts += Alert(
                        "goal_${goal.id}",
                        if (daysLeft in 0..7) "deadline" else "80",
                        "Goal Milestone: ${goal.name}",
                        "$pct% saved (${MoneyFormatter.formatCompactPaise(goal.savedAmountPaise)} of ${MoneyFormatter.formatCompactPaise(goal.targetAmountPaise)})."
                    )
                }
            }
        }

        if (prefs.notifySalaryReminders) {
            val latestSalary = repo.salaryRecords.first().firstOrNull { !it.isDeleted }
            if (latestSalary != null) {
                val nextSalaryMillis = CareerEngine.nextSalaryMillis(latestSalary.actualInHandPaise, transactions, now)
                if (nextSalaryMillis != null && DateUtils.daysUntil(nextSalaryMillis, now) in 0..2) {
                    alerts += Alert(
                        "salary",
                        DateUtils.formatShortDate(nextSalaryMillis),
                        "Salary expected ${DateUtils.formatDayMonth(nextSalaryMillis)}",
                        "About ${MoneyFormatter.formatCompactPaise(latestSalary.actualInHandPaise)} from ${latestSalary.employerName}, based on past salary credits."
                    )
                }
            }
        }

        if (prefs.notifyWarrantyReminders) {
            transactions
                .filter { !it.isDeleted && it.warrantyUntilMillis != null }
                .forEach { tx ->
                    val until = tx.warrantyUntilMillis ?: return@forEach
                    val daysLeft = DateUtils.daysUntil(until, now)
                    if (daysLeft in 0..14) {
                        alerts += Alert(
                            "warranty_${tx.id}",
                            DateUtils.formatShortDate(until),
                            "Warranty Expiring Soon: ${tx.merchant}",
                            if (daysLeft == 0) "Warranty expires today." else "Warranty expires in $daysLeft day(s)."
                        )
                    }
                }
        }

        if (prefs.notifyPriceAlerts) {
            val recurring = repo.recurringPayments.first()
            val priceAlerts = RecurringDetectionEngine.detectPriceChanges(
                transactions = transactions,
                existingRecurring = recurring,
                dismissedAlertKeys = prefs.dismissedPriceAlertKeys,
                nowMillis = now
            )
            priceAlerts.take(3).forEach { alert ->
                alerts += Alert(
                    "price_${alert.key}",
                    "up",
                    "${alert.title} now costs more",
                    "This regular payment went from ${MoneyFormatter.formatPaise(alert.previousAmountPaise)} to ${MoneyFormatter.formatPaise(alert.latestAmountPaise)} (+${alert.percentChange}%)."
                )
            }
        }

        val byKey = alerts.associateBy { "${it.subject}|${it.stage}" }
        val fresh = container.preferencesRepository.recordShownAlerts(byKey.keys)
        byKey.filterKeys { it in fresh }.values.forEach {
            AlertNotificationHelper.showReminderNotification(applicationContext, it.subject.hashCode(), it.title, it.body)
        }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "openfinance_daily_alerts"

        fun schedule(context: Context) {
            val manager = runCatching {
                WorkManager.getInstance(context)
            }.getOrElse {
                runCatching {
                    WorkManager.initialize(
                        context,
                        androidx.work.Configuration.Builder().build()
                    )
                    WorkManager.getInstance(context)
                }.getOrNull()
            } ?: return
            val req = PeriodicWorkRequestBuilder<AlertWorker>(12, TimeUnit.HOURS).build()
            manager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
