package com.example.ui.screens.activity

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchTextStyles
import com.example.ui.theme.LocalFinancialColors

/** Amount as the ledger shows it: spending negative, everything else as stored. */
internal fun TransactionEntity.signedPaise(): Long = if (type == TransactionType.EXPENSE.name) -amountPaise else amountPaise

internal fun TransactionEntity.needsCategory(): Boolean =
    categoryId == null && type !in setOf(TransactionType.TRANSFER.name, TransactionType.REVERSAL.name, TransactionType.ADJUSTMENT.name)

/** Income minus spending for one day. Transfers, corrections, pending and reversed entries don't count. */
internal fun dayNetPaise(txs: List<TransactionEntity>): Long = txs.filter { it.status == TransactionStatus.CONFIRMED.name }.sumOf {
    when (it.type) {
        TransactionType.EXPENSE.name -> -it.amountPaise
        TransactionType.INCOME.name, TransactionType.REFUND.name -> it.amountPaise
        else -> 0L
    }
}

internal fun sourceLabel(source: String): String = TransactionSource.entries.firstOrNull { it.name == source }?.label ?: source

internal fun dayLabel(millis: Long, now: Long = System.currentTimeMillis()): String {
    val day = DateUtils.formatDayMonth(millis)
    return when (((DateUtils.localDayToUtc(now) - DateUtils.localDayToUtc(millis)) / 86_400_000L).toInt()) {
        0 -> "Today · $day"
        1 -> "Yesterday · $day"
        else -> day
    }
}

@Composable
internal fun DayHeader(label: String, netPaise: Long, masked: Boolean, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (netPaise != 0L) Text(
                MoneyFormatter.formatPaise(netPaise, masked, showPlusSign = true),
                style = StitchTextStyles.monoSm,
                color = if (netPaise > 0 && !masked) LocalFinancialColors.current.income else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StitchHairline()
    }
}
