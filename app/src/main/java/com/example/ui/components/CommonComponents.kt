@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MoneyFontFamily
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.appIconButtonShapes
import com.example.ui.theme.appIconToggleShapes
import com.example.ui.theme.rememberHaptics
import com.example.ui.theme.rememberReducedMotion

@Composable
fun AmountText(
    paise: Long,
    masked: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    compact: Boolean = false,
    showPlusForPositive: Boolean = false
) {
    val finColors = LocalFinancialColors.current
    val resolvedColor = when {
        masked -> MaterialTheme.colorScheme.onSurfaceVariant
        showPlusForPositive && paise > 0L -> finColors.income
        paise < 0L -> finColors.expense
        else -> color
    }
    val formatted = remember(paise, masked, compact, showPlusForPositive) {
        if (masked) {
            "\u20B9 \u2022\u2022\u2022\u2022"
        } else {
            val base = if (compact) {
                MoneyFormatter.formatCompactPaise(paise, masked = false)
            } else {
                MoneyFormatter.formatPaise(paise, masked = false)
            }
            if (showPlusForPositive && paise > 0L && !base.startsWith("+")) "+$base" else base
        }
    }
    val a11yDescription = if (masked) "Amount hidden" else formatted
    Text(
        text = formatted,
        style = style.copy(fontFamily = MoneyFontFamily, fontFeatureSettings = "tnum"),
        color = resolvedColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { contentDescription = a11yDescription }
    )
}

@Composable
fun ProvenanceBadge(
    label: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor
    ) {
        Text(
            text = label,
            style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                shapes = appButtonShapes()
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun MonthSelectorBar(
    monthKey: String,
    hideBalances: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToggleHideBalances: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptics()
    val reduced = rememberReducedMotion()
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                    tooltip = { PlainTooltip { Text("Previous month") } },
                    state = rememberTooltipState()
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic(ExpressiveHaptic.Tick)
                            onPrevMonth()
                        },
                        shapes = appIconButtonShapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("month_prev_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                }

                AnimatedContent(
                    targetState = monthKey,
                    transitionSpec = {
                        val forward = targetState > initialState
                        val dir = if (forward) 1 else -1
                        if (reduced) {
                            fadeIn(effects) togetherWith fadeOut(effects)
                        } else {
                            (slideInHorizontally(spatial) { it / 2 * dir } + fadeIn(effects)) togetherWith
                                (slideOutHorizontally(spatial) { -it / 2 * dir } + fadeOut(effects))
                        } using SizeTransform(clip = true)
                    },
                    label = "month_label_slide"
                ) { mk ->
                    Text(
                        text = DateUtils.formatMonthLabel(mk),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }

                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                    tooltip = { PlainTooltip { Text("Next month") } },
                    state = rememberTooltipState()
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic(ExpressiveHaptic.Tick)
                            onNextMonth()
                        },
                        shapes = appIconButtonShapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("month_next_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
            }

            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                tooltip = { PlainTooltip { Text(if (hideBalances) "Show amounts" else "Hide amounts") } },
                state = rememberTooltipState()
            ) {
                FilledTonalIconToggleButton(
                    checked = hideBalances,
                    onCheckedChange = {
                        haptic(ExpressiveHaptic.Tap)
                        onToggleHideBalances(it)
                    },
                    shapes = appIconToggleShapes(),
                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        checkedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("toggle_hide_balances")
                ) {
                    Icon(
                        imageVector = if (hideBalances) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (hideBalances) "Show balances" else "Hide balances",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptics()
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExpressiveShapeSeat(
                seed = title,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                size = 64.dp
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        haptic(ExpressiveHaptic.Tap)
                        onPrimaryAction()
                    },
                    shapes = appButtonShapes(),
                    modifier = Modifier.testTag("empty_primary_action")
                ) {
                    Text(primaryActionLabel)
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                OutlinedButton(
                    onClick = {
                        haptic(ExpressiveHaptic.Tap)
                        onSecondaryAction()
                    },
                    shapes = appButtonShapes(),
                    modifier = Modifier.testTag("empty_secondary_action")
                ) {
                    Text(secondaryActionLabel)
                }
            }
        }
    }
}

@Composable
fun ConfirmDestructiveDialog(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = rememberHaptics()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        icon = {
            ExpressiveShapeSeat(
                seed = "danger_$title",
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                size = 48.dp
            ) {
                Icon(Icons.Filled.WarningAmber, contentDescription = null)
            }
        },
        title = { Text(title, style = MaterialTheme.typography.titleLargeEmphasized) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = {
                    haptic(ExpressiveHaptic.Reject)
                    onConfirm()
                },
                shapes = appButtonShapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    haptic(ExpressiveHaptic.Tap)
                    onDismiss()
                },
                shapes = appButtonShapes()
            ) {
                Text("Cancel")
            }
        }
    )
}

fun categoryIconForName(iconName: String): ImageVector = when (iconName.lowercase()) {
    "restaurant", "food" -> Icons.Filled.Fastfood
    "volunteer_activism" -> Icons.Filled.VolunteerActivism
    "handshake" -> Icons.Filled.Handshake
    "task_alt" -> Icons.Filled.TaskAlt
    "shopping_bag", "shopping" -> Icons.Filled.ShoppingBag
    "directions_car", "transport" -> Icons.Filled.DirectionsCar
    "receipt_long", "bills" -> Icons.AutoMirrored.Filled.ReceiptLong
    "movie", "entertainment" -> Icons.Filled.Movie
    "favorite", "health" -> Icons.Filled.HealthAndSafety
    "school", "education" -> Icons.Filled.School
    "home", "rent" -> Icons.Filled.Home
    "autorenew", "subscription" -> Icons.Filled.Autorenew
    "payments", "salary" -> Icons.Filled.Payments
    "trending_up", "investment" -> Icons.AutoMirrored.Filled.TrendingUp
    "savings" -> Icons.Filled.Savings
    "credit_card" -> Icons.Filled.CreditCard
    "account_balance" -> Icons.Filled.AccountBalance
    else -> Icons.Filled.Category
}

private class OdometerDirection(var last: Long, var dir: Int)

/**
 * Per-digit odometer / rolling ticker backed by MaterialTheme.motionScheme and JetBrains Mono tnum.
 */
@Composable
fun OdometerAmountText(
    paise: Long,
    masked: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = ExpressiveTextStyles.numeralLarge,
    color: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    showPlusForPositive: Boolean = false
) {
    if (masked) {
        AmountText(paise = paise, masked = true, modifier = modifier, style = style, color = color)
        return
    }
    val dirHolder = remember { OdometerDirection(paise, 1) }
    val dir = remember(paise) {
        dirHolder.dir = if (paise >= dirHolder.last) 1 else -1
        dirHolder.last = paise
        dirHolder.dir
    }
    val text = remember(paise, showPlusForPositive) {
        MoneyFormatter.formatPaise(paise, masked = false, showPlusSign = showPlusForPositive)
    }
    val reduced = rememberReducedMotion()
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val monoStyle = style.copy(fontFamily = MoneyFontFamily, fontFeatureSettings = "tnum", color = color)

    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically
    ) {
        text.forEachIndexed { idx, ch ->
            val fromRight = text.length - 1 - idx
            key(fromRight) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val delay = (fromRight.coerceAtMost(8)) * 22
                        val transform = if (reduced) {
                            fadeIn(effects) togetherWith fadeOut(effects)
                        } else {
                            (slideInVertically(spatial) { h -> h / 2 * dir } + fadeIn(tween(90, delay))) togetherWith
                                (slideOutVertically(tween(150, delay, FastOutSlowInEasing)) { h -> -h / 2 * dir } +
                                    fadeOut(tween(100, delay)))
                        }
                        transform using SizeTransform(clip = true)
                    },
                    label = "odometer_digit"
                ) { digit ->
                    Text(text = digit.toString(), style = monoStyle, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
