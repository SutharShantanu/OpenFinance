package com.example.platform.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.OpenFinanceApp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.preferences.UserPreferences
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.BillPlanner
import com.example.domain.engine.DebtPosition
import kotlinx.coroutines.flow.first

/** What every OpenFinance widget shows, read from the on-device database when the widget updates. */
internal data class WidgetData(
    val masked: Boolean,
    val cashPaise: Long,
    val position: DebtPosition,
    val incomePaise: Long,
    val spentPaise: Long,
    val bills: List<Triple<String, Long, Long>>, // title, amount, due millis
    val nextCard: Triple<String, Long, Long>? // card, amount, due millis
)

internal fun shouldMaskWidgetData(prefs: UserPreferences): Boolean =
    prefs.hideBalances || prefs.appLockEnabled

internal suspend fun loadWidgetData(
    repo: com.example.data.repository.FinanceRepository,
    prefsRepo: com.example.data.preferences.UserPreferencesRepository
): WidgetData {
    val prefs = prefsRepo.preferences.first()
    val accounts = repo.accounts.first()
    val txs = repo.transactions.first()
    val cards = repo.creditCards.first().filter { !it.isDeleted }
    val loans = repo.loans.first()
    val summaries = cards.map { AccountingEngine.computeCreditCardSummary(it, txs) }
    val flow = AccountingEngine.computeMonthlyCashFlow(DateUtils.currentMonthKey(), txs)
    val now = System.currentTimeMillis()
    val bills = BillPlanner.group(repo.recurringPayments.first(), summaries, loans, now).let { it.thisMonth + it.nextMonth }
        .filter { it.dueMillis >= now - 86_400_000L }
        .sortedBy { it.dueMillis }
    val card = summaries.filter { it.currentOutstandingPaise > 0 }.minByOrNull { it.nextDueDateMillis }
    return WidgetData(
        masked = shouldMaskWidgetData(prefs),
        cashPaise = accounts.filter { !it.isDeleted && !it.isArchived }.sumOf { AccountingEngine.computeAccountBalancePaise(it, txs) },
        position = AccountingEngine.debtPosition(accounts, cards, loans, txs, prefs.splitup, repo.personDebts.first()),
        incomePaise = flow.incomePaise,
        spentPaise = flow.expensePaise,
        bills = bills.take(4).map { Triple(it.title, it.amountPaise, it.dueMillis) },
        nextCard = card?.let { Triple("${it.card.bankName} ••${it.card.lastFourDigits}", it.currentOutstandingPaise, it.nextDueDateMillis) }
    )
}

internal suspend fun loadWidgetData(context: Context): WidgetData {
    val container = (context.applicationContext as OpenFinanceApp).container
    return loadWidgetData(container.financeRepository, container.preferencesRepository)
}

private fun money(paise: Long, masked: Boolean, compact: Boolean = true) =
    if (masked) "••••" else if (compact) MoneyFormatter.formatCompactPaise(paise) else MoneyFormatter.formatPaise(paise)

private fun signed(paise: Long, masked: Boolean) =
    if (masked) "••••" else (if (paise < 0) "−" else "+") + MoneyFormatter.formatCompactPaise(kotlin.math.abs(paise))

private fun dueLabel(millis: Long): String {
    val d = DateUtils.daysUntil(millis)
    return when {
        d < 0 -> "Overdue ${-d}d"
        d == 0 -> "Due today"
        d == 1 -> "Due tomorrow"
        else -> "Due in $d days"
    }
}

private val NUMBER = FontFamily.Monospace

/** Shared M3 widget container: large rounded corners, tonal colour, opens the app on tap. */
@Composable
private fun WidgetCard(container: ColorProvider, content: @Composable () -> Unit) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(28.dp)
            .background(container)
            .padding(16.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) { content() }
}

@Composable
private fun Eyebrow(text: String, color: ColorProvider) =
    Text(text.uppercase(), style = TextStyle(color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = NUMBER))

/** 1. Balance and debt: cash, how much of your debt savings cover, and (when tall) net position. */
class BalanceWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(150.dp, 110.dp), DpSize(250.dp, 160.dp)))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = loadWidgetData(context)
        provideContent {
            GlanceTheme {
                val c = GlanceTheme.colors
                WidgetCard(c.primaryContainer) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Eyebrow("Available cash", c.onPrimaryContainer)
                        Spacer(GlanceModifier.defaultWeight())
                        Text(
                            "⟳",
                            style = TextStyle(color = c.onPrimaryContainer, fontSize = 18.sp),
                            modifier = GlanceModifier.clickable(actionRunCallback<SyncAction>())
                        )
                    }
                    Text(money(d.cashPaise, d.masked, compact = false), style = TextStyle(color = c.onPrimaryContainer, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = NUMBER))
                    Spacer(GlanceModifier.height(6.dp))
                    if (d.masked) {
                        Text(
                            "App Lock is on · tap to view",
                            style = TextStyle(color = c.onPrimaryContainer, fontSize = 12.sp)
                        )
                    } else if (d.position.debtPaise > 0) {
                        LinearProgressIndicator(
                            progress = (d.position.coveragePercent / 100f).coerceIn(0f, 1f),
                            modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                            color = c.primary,
                            backgroundColor = c.surface
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            "Savings cover ${d.position.coveragePercent.coerceAtMost(100)}% of ${money(d.position.debtPaise, false)} debt",
                            style = TextStyle(color = c.onPrimaryContainer, fontSize = 12.sp)
                        )
                    }
                    if (LocalSize.current.height >= 160.dp) {
                        Spacer(GlanceModifier.height(6.dp))
                        Text(
                            "Net ${signed(d.position.netPaise, d.masked)} · Cards ${money(d.position.cardDebtPaise, d.masked)} · Loans ${money(d.position.loansLeftPaise, d.masked)}",
                            style = TextStyle(color = c.onPrimaryContainer, fontSize = 12.sp, fontFamily = NUMBER)
                        )
                    }
                }
            }
        }
    }
}

/** 2. Upcoming bills: next card bills, EMIs and recurring payments with days left. */
class BillsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = loadWidgetData(context)
        provideContent {
            GlanceTheme {
                val c = GlanceTheme.colors
                WidgetCard(c.surface) {
                    Eyebrow("Upcoming bills", c.primary)
                    Spacer(GlanceModifier.height(8.dp))
                    if (d.masked) {
                        Text("••••", style = TextStyle(color = c.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = NUMBER))
                        Spacer(GlanceModifier.height(4.dp))
                        Text("App Lock is on · tap to view bills", style = TextStyle(color = c.onSurface, fontSize = 12.sp))
                    } else {
                        if (d.bills.isEmpty()) Text("Nothing due soon", style = TextStyle(color = c.onSurface, fontSize = 14.sp))
                        val rows = if (LocalSize.current.height < 170.dp) d.bills.take(2) else d.bills
                        rows.forEach { (title, amount, due) ->
                            Row(
                                modifier = GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(c.secondaryContainer).padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Text(title, style = TextStyle(color = c.onSecondaryContainer, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                                    Text(dueLabel(due), style = TextStyle(color = c.onSecondaryContainer, fontSize = 12.sp, fontFamily = NUMBER))
                                }
                                Text(money(amount, false), style = TextStyle(color = c.onSecondaryContainer, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = NUMBER))
                            }
                            Spacer(GlanceModifier.height(4.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 3. This month: spent, with spent as a share of income, and the net. */
class MonthWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = loadWidgetData(context)
        provideContent {
            GlanceTheme {
                val c = GlanceTheme.colors
                WidgetCard(c.tertiaryContainer) {
                    Eyebrow("This month", c.onTertiaryContainer)
                    Spacer(GlanceModifier.height(4.dp))
                    Text("Spent ${money(d.spentPaise, d.masked)}", style = TextStyle(color = c.onTertiaryContainer, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = NUMBER))
                    Spacer(GlanceModifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = if (!d.masked && d.incomePaise > 0) (d.spentPaise.toFloat() / d.incomePaise).coerceIn(0f, 1f) else 0f,
                        modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                        color = c.tertiary,
                        backgroundColor = c.surface
                    )
                    Spacer(GlanceModifier.height(6.dp))
                    Text(
                        "Income ${money(d.incomePaise, d.masked)} · Net ${signed(d.incomePaise - d.spentPaise, d.masked)}",
                        style = TextStyle(color = c.onTertiaryContainer, fontSize = 12.sp, fontFamily = NUMBER)
                    )
                }
            }
        }
    }
}

/** 4. Next card bill: the card due soonest, its amount and a days-left badge (red within 3 days). */
class CardDueWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = loadWidgetData(context)
        provideContent {
            GlanceTheme {
                val c = GlanceTheme.colors
                val card = d.nextCard
                val urgent = !d.masked && card != null && DateUtils.daysUntil(card.third) <= 3
                val on = if (urgent) c.onErrorContainer else c.onSecondaryContainer
                WidgetCard(if (urgent) c.errorContainer else c.secondaryContainer) {
                    Eyebrow("Next card bill", on)
                    Spacer(GlanceModifier.height(4.dp))
                    when {
                        d.masked -> {
                            Text("••••", style = TextStyle(color = on, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = NUMBER))
                            Spacer(GlanceModifier.height(4.dp))
                            Text("App Lock is on · tap to view", style = TextStyle(color = on, fontSize = 12.sp))
                        }
                        card == null -> {
                            Text("No card bill due", style = TextStyle(color = on, fontSize = 14.sp))
                        }
                        else -> {
                            Text(money(card.second, false, compact = false), style = TextStyle(color = on, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = NUMBER))
                            Text(card.first, style = TextStyle(color = on, fontSize = 13.sp), maxLines = 1)
                            Spacer(GlanceModifier.height(6.dp))
                            Text(
                                dueLabel(card.third),
                                style = TextStyle(color = c.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = NUMBER),
                                modifier = GlanceModifier.cornerRadius(12.dp).background(c.surface).padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Widget refresh button: re-read bank SMS, then redraw every widget. */
class SyncAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as OpenFinanceApp).container.syncSmsNow()
        OpenFinanceWidgets.updateAll(context)
    }
}

object OpenFinanceWidgets {
    /** Redraws all widgets; call after a sync or any data change worth showing. */
    suspend fun updateAll(context: Context) {
        runCatching {
            BalanceWidget().updateAll(context)
            BillsWidget().updateAll(context)
            MonthWidget().updateAll(context)
            CardDueWidget().updateAll(context)
        }
    }
}

class BalanceWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = BalanceWidget() }
class BillsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = BillsWidget() }
class MonthWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MonthWidget() }
class CardDueWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CardDueWidget() }
