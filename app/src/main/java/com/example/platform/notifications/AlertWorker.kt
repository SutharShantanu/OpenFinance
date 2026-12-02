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
import com.example.domain.engine.RecurringDetectionEngine
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class AlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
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
            budgets.forEachIndexed { idx, budget ->
                val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(budget, monthTx, txById)
                val limit = (budget.limitPaise + budget.rolloverCarriedPaise).coerceAtLeast(1L)
                val pct = ((spent * 100L) / limit).toInt()
                val crossed = (pct >= 100 && budget.alert100) ||
                    (pct >= 90 && budget.alert90) ||
                    (pct >= 75 && budget.alert75) ||
                    (pct >= 50 && budget.alert50)
                if (crossed && pct >= 75) {
                    AlertNotificationHelper.showReminderNotification(
                        applicationContext,
                        1000 + idx,
                        "Budget Alert: ${budget.name} ($pct%)",
                        "Spent ${MoneyFormatter.formatPaise(spent)} of ${MoneyFormatter.formatPaise(limit)}."
                    )
                }
            }
        }

        if (prefs.notifyCardReminders) {
            val cards = repo.creditCards.first().filter { !it.isDeleted }
            cards.forEachIndexed { idx, card ->
                val summary = AccountingEngine.computeCreditCardSummary(card, transactions, now)
                val daysLeft = DateUtils.daysUntil(summary.nextDueDateMillis, now)
                if (daysLeft in 0..3 && summary.currentOutstandingPaise > 0L) {
                    AlertNotificationHelper.showReminderNotification(
                        applicationContext,
                        2000 + idx,
                        "Card Bill Due Soon: ${card.nickname}",
                        "${MoneyFormatter.formatPaise(summary.currentOutstandingPaise)} due in $daysLeft day(s)."
                    )
                }
            }
        }

        if (prefs.notifyEmiReminders) {
            val loans = repo.loans.first().filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
            loans.forEachIndexed { idx, loan ->
                val nextNumber = if (loan.installmentPayments == null) loan.paidInstallments + 1
                    else loan.upcomingInstallments(now).firstOrNull() ?: return@forEachIndexed
                val nextDue = if (loan.installmentPayments == null) DateUtils.nextOccurrenceForDayOfMonth(loan.paymentDayOfMonth, now)
                    else loan.installmentDate(nextNumber)
                val daysLeft = DateUtils.daysUntil(nextDue, now)
                if (daysLeft in 0..3) {
                    AlertNotificationHelper.showReminderNotification(
                        applicationContext,
                        3000 + idx,
                        "Upcoming EMI: ${loan.name}",
                        "${MoneyFormatter.formatPaise(loan.emiAmountPaise)} due in $daysLeft day(s)."
                    )
                }
            }
        }

        if (prefs.notifyRecurringReminders) {
            val bills = repo.recurringPayments.first().filter { !it.isDeleted && it.isActive && it.isConfirmed }
            bills.forEachIndexed { idx, bill ->
                val daysLeft = DateUtils.daysUntil(bill.nextDueDateMillis, now)
                if (daysLeft in 0..bill.reminderDaysBefore) {
                    AlertNotificationHelper.showReminderNotification(
                        applicationContext,
                        4000 + idx,
                        "Recurring Payment Due: ${bill.title}",
                        "${MoneyFormatter.formatPaise(bill.amountPaise)} scheduled on ${DateUtils.formatDayMonth(bill.nextDueDateMillis)}."
                    )
                }
            }
        }

        if (prefs.notifyGoalMilestones) {
            val goals = repo.savingsGoals.first().filter { !it.isDeleted && !it.isCompleted && it.targetAmountPaise > 0L }
            goals.forEachIndexed { idx, goal ->
                val pct = ((goal.savedAmountPaise * 100L) / goal.targetAmountPaise).toInt()
                val daysLeft = DateUtils.daysUntil(goal.deadlineMillis, now)
                if (pct >= 80 || daysLeft in 0..7) {
                    AlertNotificationHelper.showReminderNotification(
                        applicationContext,
                        5000 + idx,
                        "Goal Milestone: ${goal.name}",
                        "$pct% saved (${MoneyFormatter.formatCompactPaise(goal.savedAmountPaise)} of ${MoneyFormatter.formatCompactPaise(goal.targetAmountPaise)})."
                    )
                }
            }
        }

        if (prefs.notifySalaryReminders) {
            val latestSalary = repo.salaryRecords.first().firstOrNull { !it.isDeleted }
            if (latestSalary != null) {
                val salaryDay = DateUtils.dayOfMonth(latestSalary.effectiveDateMillis).coerceIn(1, 28)
                val nextSalaryMillis = DateUtils.nextOccurrenceForDayOfMonth(salaryDay, now)
                val daysLeft = DateUtils.daysUntil(nextSalaryMillis, now)
                if (daysLeft in 0..2) {
                    AlertNotificationHelper.showReminderNotification(
                        applicationContext,
                        6000,
                        "Expected Salary Credit",
                        "${latestSalary.employerName} credit of ~${MoneyFormatter.formatCompactPaise(latestSalary.actualInHandPaise)} expected within $daysLeft day(s)."
                    )
                }
            }
        }

        if (prefs.notifyWarrantyReminders) {
            transactions
                .filter { !it.isDeleted && it.warrantyUntilMillis != null }
                .forEachIndexed { idx, tx ->
                    val until = tx.warrantyUntilMillis ?: return@forEachIndexed
                    val daysLeft = DateUtils.daysUntil(until, now)
                    if (daysLeft in 0..14) {
                        AlertNotificationHelper.showReminderNotification(
                            applicationContext,
                            7000 + idx,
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
            priceAlerts.take(3).forEachIndexed { idx, alert ->
                AlertNotificationHelper.showReminderNotification(
                    applicationContext,
                    7500 + idx,
                    "Subscription Price Hike: ${alert.title}",
                    "Jumped +${alert.percentChange}% from ${MoneyFormatter.formatPaise(alert.previousAmountPaise)} to ${MoneyFormatter.formatPaise(alert.latestAmountPaise)}."
                )
            }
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
