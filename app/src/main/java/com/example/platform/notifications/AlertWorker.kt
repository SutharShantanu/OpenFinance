package com.example.platform.notifications

import com.example.domain.engine.installmentDate
import com.example.domain.engine.upcomingInstallments
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.OpenFinanceApp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.CareerEngine
import com.example.domain.engine.RecurringDetectionEngine
import com.example.platform.backup.BackupReminder
import com.example.platform.schedule.ScheduledTask
import com.example.platform.schedule.finishTask
import kotlinx.coroutines.flow.first

class AlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    /** [subject] and [stage] together identify one alert: each is shown once, not on every daily run. */
    private data class Alert(
        val subject: String,
        val stage: String,
        val title: String,
        val body: String,
        val bankBadgeName: String? = null,
        val openRoute: String? = null
    )

    /** Due-date reminders show twice: once ahead of time and once on the day. */
    private fun dueStage(dueMillis: Long, now: Long): String {
        val due = DateUtils.formatShortDate(dueMillis)
        return if (due == DateUtils.formatShortDate(now)) "$due today" else "$due soon"
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? OpenFinanceApp ?: return Result.success()
        val container = app.container
        // Without permission nothing would show, so nothing may be recorded as shown either.
        if (!AlertNotificationHelper.canNotify(applicationContext)) {
            finishTask(ScheduledTask.REMINDERS, container.preferencesRepository, "needs notification permission")
            return Result.success()
        }
        val alerts = mutableListOf<Alert>()
        val prefs = container.preferencesRepository.preferences.first()
        val repo = container.financeRepository
        val now = System.currentTimeMillis()
        val monthKey = DateUtils.currentMonthKey(now)
        val (start, end) = DateUtils.monthBounds(monthKey)

        val transactions = repo.transactions.first()

        if (prefs.notifyBudgetAlerts) {
            val budgets = repo.budgets.first().filter { !it.isDeleted && it.monthKey == monthKey }
            val txById = transactions.filter { !it.isDeleted }.associateBy { it.id }
            // The same rule as the budget screens, so a split payment gives the same percentage in both.
            val splits = repo.transactionSplits.first()
            val monthTx = transactions.filter { !it.isDeleted && it.timestampMillis in start..end }
            budgets.forEach { budget ->
                val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(budget, monthTx, txById, splits)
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
                if (card.creditLimitPaise > 0L && summary.utilizationPercent >= 50) {
                    val band = if (summary.utilizationPercent >= 80) 80 else 50
                    alerts += Alert(
                        "card_util_${card.id}_$monthKey",
                        band.toString(),
                        "High Card Usage: ${card.nickname} (${summary.utilizationPercent}%)",
                        "${MoneyFormatter.formatPaise(summary.currentOutstandingPaise)} used of ${MoneyFormatter.formatPaise(card.creditLimitPaise)} limit."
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

        if (prefs.notifyLowBalanceAlerts) {
            val accounts = repo.accounts.first().filter { !it.isArchived }
            val bankAccounts = accounts.filter {
                it.type == com.example.data.local.entity.AccountType.SAVINGS.name ||
                    it.type == com.example.data.local.entity.AccountType.CURRENT.name ||
                    it.type == com.example.data.local.entity.AccountType.CASH.name ||
                    it.type == com.example.data.local.entity.AccountType.DIGITAL_WALLET.name
            }
            var liquidPaise = 0L
            bankAccounts.forEach { acct ->
                val balance = AccountingEngine.computeAccountBalancePaise(acct, transactions)
                liquidPaise += balance.coerceAtLeast(0L)
                val floor = prefs.lowBalanceFloorFor(acct.id)
                val isBank = acct.type == com.example.data.local.entity.AccountType.SAVINGS.name ||
                    acct.type == com.example.data.local.entity.AccountType.CURRENT.name
                if (isBank && floor > 0L && balance < floor) {
                    alerts += Alert(
                        "low_bal_${acct.id}",
                        "below_${floor / 100L}",
                        "Low Balance: ${acct.name}",
                        "Balance is ${MoneyFormatter.formatPaise(balance)}, below your ${MoneyFormatter.formatCompactPaise(floor)} floor."
                    )
                }
            }
            val dueSoonCards = repo.creditCards.first().filter { !it.isDeleted }
                .map { it to AccountingEngine.computeCreditCardSummary(it, transactions, now) }
                .filter { (_, s) -> DateUtils.daysUntil(s.nextDueDateMillis, now) in 0..7 && s.currentOutstandingPaise > 0L }
            val dueSoonLoans = repo.loans.first().filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
                .filter { loan ->
                    val nextNum = if (loan.installmentPayments == null) loan.paidInstallments + 1
                        else loan.upcomingInstallments(now).firstOrNull() ?: return@filter false
                    val due = if (loan.installmentPayments == null) DateUtils.nextOccurrenceForDayOfMonth(loan.paymentDayOfMonth, now)
                        else loan.installmentDate(nextNum)
                    DateUtils.daysUntil(due, now) in 0..7
                }
            val dueSoonBills = repo.recurringPayments.first()
                .filter { !it.isDeleted && it.isActive && it.isConfirmed && DateUtils.daysUntil(it.nextDueDateMillis, now) in 0..7 }
            val upcomingTotal = dueSoonCards.sumOf { it.second.currentOutstandingPaise } +
                dueSoonLoans.sumOf { it.emiAmountPaise } +
                dueSoonBills.sumOf { it.amountPaise }
            if (upcomingTotal > liquidPaise && upcomingTotal > 0L) {
                val shortfall = upcomingTotal - liquidPaise
                val items = buildList {
                    dueSoonCards.forEach { (c, _) -> add("${c.nickname} card") }
                    dueSoonLoans.forEach { add("${it.name} EMI") }
                    dueSoonBills.forEach { add(it.title) }
                }
                val label = items.take(2).joinToString(" + ").let { if (items.size > 2) "$it + ${items.size - 2} more" else it }
                alerts += Alert(
                    "shortfall_7d",
                    DateUtils.formatShortDate(now),
                    "Short for upcoming bills (${MoneyFormatter.formatCompactPaise(shortfall)})",
                    "Need ${MoneyFormatter.formatCompactPaise(upcomingTotal)} for $label in the next 7 days (available: ${MoneyFormatter.formatCompactPaise(liquidPaise)})."
                )
            }
        }

        if (prefs.notifyInsuranceReminders) {
            val policies = com.example.domain.engine.InsuranceEngine.decodePolicies(prefs.insurancePoliciesJson)
            com.example.domain.engine.InsuranceEngine.upcomingRenewals(policies, now, withinDays = 30).forEach { (policy, daysLeft) ->
                val band = when {
                    daysLeft == 0 -> "today"
                    daysLeft <= 7 -> "7d"
                    else -> "30d"
                }
                val whenText = if (daysLeft == 0) "renews today" else "renews in $daysLeft day(s)"
                alerts += Alert(
                    "insurance_${policy.id}",
                    band,
                    "Insurance Renewal: ${policy.policyName}",
                    "${policy.insurerName} $whenText${if (policy.annualPremiumPaise > 0L) " (${MoneyFormatter.formatCompactPaise(policy.annualPremiumPaise)})" else ""}."
                )
            }
        }

        if (prefs.notifyBankFeeAlerts) {
            val accounts = repo.accounts.first().filter { !it.isDeleted }
            val cards = repo.creditCards.first().filter { !it.isDeleted }
            // Whole months, so a total doesn't shrink day by day and alert again.
            val lookbackMillis = DateUtils.monthBounds(DateUtils.shiftMonthKey(monthKey, -1)).first
            val detected = com.example.domain.engine.BankFeeDetector.detectFees(
                transactions = transactions,
                accounts = accounts,
                cards = cards,
                sinceMillis = lookbackMillis
            )
            com.example.domain.engine.BankFeeDetector.groupBySourceAndMonth(detected).take(5).forEach { group ->
                val countSuffix = if (group.fees.size > 1) " (${group.fees.size} items)" else ""
                alerts += Alert(
                    subject = "bank_fee_${group.groupKey}",
                    stage = "${group.totalPaise}_${group.fees.size}",
                    title = "Bank charges of ${MoneyFormatter.formatPaise(group.totalPaise)} detected",
                    body = "Review ${group.monthName} statement for your ${group.accountLabel} · ${group.topReason}$countSuffix",
                    bankBadgeName = group.bankName,
                    openRoute = "activity"
                )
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

        val backups = container.preferencesRepository.backupConfig.first()
        BackupReminder.reason(backups, prefs.lastDriveBackup, transactions, repo.payslipRecords.first(), now)?.let { why ->
            if (container.preferencesRepository.claimBackupReminder(now) { BackupReminder.mayRemindAgain(it, BackupReminder.lastGood(backups, prefs.lastDriveBackup), now) }) {
                alerts += Alert("backup", "$now", "Time for a backup", "$why Open Backup & data to make one.", openRoute = "backup")
            }
        }

        val byKey = alerts.associateBy { "${it.subject}|${it.stage}" }
        val fresh = container.preferencesRepository.recordShownAlerts(byKey.keys)
        byKey.filterKeys { it in fresh }.values.forEach {
            AlertNotificationHelper.showReminderNotification(
                context = applicationContext,
                notificationId = it.subject.hashCode(),
                title = it.title,
                body = it.body,
                bankBadgeName = it.bankBadgeName,
                openRoute = it.openRoute,
                hideAmounts = prefs.hideNotificationAmounts
            )
        }
        finishTask(ScheduledTask.REMINDERS, container.preferencesRepository, if (fresh.isEmpty()) "nothing new" else "${fresh.size} sent")

        return Result.success()
    }
}
