@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedToggleButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.IconMotion
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.appIconButtonShapes
import com.example.ui.theme.expressiveSeatShape
import com.example.ui.theme.iconMotion
import com.example.ui.theme.rememberHaptics
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ── 1. M3 Expressive Split Button ─────────────────────────────────────────────
data class SplitButtonDropdownItem(
    val label: String,
    val icon: ImageVector? = null,
    val onClick: () -> Unit
)

@Composable
fun ExpressiveSplitButton(
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    dropdownItems: List<SplitButtonDropdownItem>,
    modifier: Modifier = Modifier,
    tonal: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptic = rememberHaptics()
    val reduced = rememberReducedMotion()
    val arrowRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "split_arrow_rotation"
    )

    val height = SplitButtonDefaults.SmallContainerHeight
    val buttonColors = if (tonal) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors()
    val elevation = if (tonal) ButtonDefaults.filledTonalButtonElevation() else ButtonDefaults.buttonElevation()

    Box(modifier = modifier) {
        SplitButtonLayout(
            leadingButton = {
                if (tonal) {
                    SplitButtonDefaults.TonalLeadingButton(
                        onClick = {
                            haptic(ExpressiveHaptic.Tap)
                            onPrimaryClick()
                        },
                        shapes = SplitButtonDefaults.leadingButtonShapesFor(height)
                    ) {
                        Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    SplitButtonDefaults.LeadingButton(
                        onClick = {
                            haptic(ExpressiveHaptic.Tap)
                            onPrimaryClick()
                        },
                        shapes = SplitButtonDefaults.leadingButtonShapesFor(height),
                        colors = buttonColors,
                        elevation = elevation
                    ) {
                        Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            trailingButton = {
                SplitButtonDefaults.TrailingButton(
                    checked = menuExpanded,
                    onCheckedChange = {
                        haptic(ExpressiveHaptic.Tick)
                        menuExpanded = it
                    },
                    shapes = SplitButtonDefaults.trailingButtonShapesFor(height),
                    colors = buttonColors,
                    elevation = elevation
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "More actions",
                        modifier = Modifier
                            .size(SplitButtonDefaults.SmallTrailingButtonIconSize)
                            .graphicsLayer { rotationZ = if (reduced) (if (menuExpanded) 180f else 0f) else arrowRotation }
                    )
                }
            }
        )

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            shape = ExpressiveShapes.CardMedium
        ) {
            dropdownItems.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = item.icon?.let { icon ->
                        { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    },
                    onClick = {
                        haptic(ExpressiveHaptic.Tap)
                        menuExpanded = false
                        item.onClick()
                    }
                )
            }
        }
    }
}

// ── 2. M3 Expressive Connected Button Group ───────────────────────────────────
data class ConnectedGroupOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val testTag: String? = null
)

@Composable
fun <T> ExpressiveConnectedButtonGroup(
    options: List<ConnectedGroupOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false
) {
    if (options.isEmpty()) return
    val haptic = rememberHaptics()
    val useScrollable = scrollable || options.size > 4

    val rowModifier = if (useScrollable) {
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    } else {
        modifier.fillMaxWidth()
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option.value == selected
            val shapes = when {
                options.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size)
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }

            val itemModifier = (if (useScrollable) Modifier else Modifier.weight(1f))
                .then(option.testTag?.let { Modifier.testTag(it) } ?: Modifier)
                .semantics {
                    role = Role.RadioButton
                    this.selected = isSelected
                    stateDescription = if (isSelected) "Selected" else "Not selected"
                }

            FilledTonalToggleButton(
                checked = isSelected,
                onCheckedChange = {
                    if (!isSelected) haptic(ExpressiveHaptic.Tap)
                    onSelect(option.value)
                },
                shapes = shapes,
                colors = FilledTonalToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                contentPadding = PaddingValues(horizontal = if (useScrollable) 14.dp else 10.dp, vertical = 8.dp),
                modifier = itemModifier
            ) {
                if (option.icon != null) {
                    Icon(option.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ConnectedChoiceGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = emptyList(),
    testTags: List<String?> = emptyList()
) {
    ExpressiveConnectedButtonGroup(
        options = options.mapIndexed { idx, label ->
            ConnectedGroupOption(
                value = idx,
                label = label,
                icon = icons.getOrNull(idx),
                testTag = testTags.getOrNull(idx)
            )
        },
        selected = selectedIndex,
        onSelect = onSelect,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoiceToggleRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = rememberHaptics()
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val checked = idx == selectedIndex
            OutlinedToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (!checked) haptic(ExpressiveHaptic.Tap)
                    onSelect(idx)
                },
                modifier = Modifier.semantics {
                    role = Role.RadioButton
                    selected = checked
                }
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ── 3. Official M3E Progress & Loading Indicators ─────────────────────────────
@Composable
fun ExpressiveProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 8.dp,
    wavy: Boolean = false
) {
    val clamped = progress.coerceIn(0f, 1f)
    val reduced = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "m3e_progress"
    )
    val density = LocalDensity.current
    val stroke = remember(height, density) {
        Stroke(width = with(density) { height.toPx() }, cap = StrokeCap.Round)
    }

    LinearWavyProgressIndicator(
        progress = { animated },
        modifier = modifier
            .fillMaxWidth()
            .height(if (wavy && !reduced) height + 6.dp else height + 4.dp),
        color = activeColor,
        trackColor = trackColor,
        stroke = stroke,
        trackStroke = stroke,
        amplitude = { p -> if (wavy && !reduced && p in 0.02f..0.98f) 0.7f else 0f }
    )
}

@Composable
fun ExpressiveWavyProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 5.dp,
    wavelength: Dp = 24.dp,
    @Suppress("UNUSED_PARAMETER") amplitude: Dp = 3.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    val reduced = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "m3e_wavy_progress"
    )
    val density = LocalDensity.current
    val stroke = remember(height, density) {
        Stroke(width = with(density) { height.toPx() }, cap = StrokeCap.Round)
    }
    val trackStroke = remember(height, density) {
        Stroke(width = with(density) { (height - 1.dp).coerceAtLeast(3.dp).toPx() }, cap = StrokeCap.Round)
    }

    LinearWavyProgressIndicator(
        progress = { animated },
        modifier = modifier
            .fillMaxWidth()
            .height(height + 10.dp),
        color = activeColor,
        trackColor = trackColor,
        stroke = stroke,
        trackStroke = trackStroke,
        wavelength = wavelength,
        amplitude = { p -> if (!reduced && p in 0.02f..0.98f) 0.85f else 0f }
    )
}

@Composable
fun ExpressiveIndeterminateWavyProgressBar(
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 5.dp,
    wavelength: Dp = 24.dp
) {
    val reduced = rememberReducedMotion()
    val density = LocalDensity.current
    val stroke = remember(height, density) {
        Stroke(width = with(density) { height.toPx() }, cap = StrokeCap.Round)
    }
    val trackStroke = remember(height, density) {
        Stroke(width = with(density) { (height - 1.dp).coerceAtLeast(3.dp).toPx() }, cap = StrokeCap.Round)
    }

    LinearWavyProgressIndicator(
        modifier = modifier
            .fillMaxWidth()
            .height(height + 10.dp),
        color = activeColor,
        trackColor = trackColor,
        stroke = stroke,
        trackStroke = trackStroke,
        wavelength = wavelength,
        amplitude = if (reduced) 0f else 0.85f
    )
}

@Composable
fun ExpressiveCircularWavyProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    strokeWidth: Dp = 9.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    val reduced = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "m3e_circular_wavy"
    )
    val density = LocalDensity.current
    val stroke = remember(strokeWidth, density) {
        Stroke(width = with(density) { strokeWidth.toPx() }, cap = StrokeCap.Round)
    }

    CircularWavyProgressIndicator(
        progress = { animated },
        modifier = modifier,
        color = activeColor,
        trackColor = trackColor,
        stroke = stroke,
        trackStroke = stroke,
        amplitude = { p -> if (!reduced && p in 0.04f..0.99f) 0.75f else 0f }
    )
}

@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 44.dp,
    contained: Boolean = false
) {
    if (contained) {
        // Container only when the indicator sits over content; indicator uses onPrimaryContainer.
        ContainedLoadingIndicator(
            modifier = modifier.size(size),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            indicatorColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    } else {
        LoadingIndicator(
            modifier = modifier.size(size),
            color = color
        )
    }
}

// ── 4. Official M3E FAB Menu ──────────────────────────────────────────────────
data class FabMenuAction(
    val label: String,
    val icon: ImageVector,
    val containerColor: Color? = null,
    val contentColor: Color? = null,
    val testTag: String? = null,
    val onClick: () -> Unit
)

@Composable
fun ExpressiveFabMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    actions: List<FabMenuAction>,
    modifier: Modifier = Modifier,
    triggerTestTag: String = "expressive_fab_menu_trigger"
) {
    val haptic = rememberHaptics()
    BackHandler(enabled = expanded) { onExpandedChange(false) }

    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = {
                    haptic(ExpressiveHaptic.Tap)
                    onExpandedChange(it)
                },
                containerColor = ToggleFloatingActionButtonDefaults.containerColor(
                    initialColor = MaterialTheme.colorScheme.primaryContainer,
                    finalColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.testTag(triggerTestTag)
            ) {
                val imageVector by remember {
                    derivedStateOf {
                        if (checkedProgress > 0.5f) Icons.Filled.Close else Icons.Filled.Add
                    }
                }
                Icon(
                    painter = rememberVectorPainter(imageVector),
                    contentDescription = if (expanded) "Close quick actions" else "Quick actions",
                    modifier = Modifier.animateIcon(
                        checkedProgress = { checkedProgress },
                        color = ToggleFloatingActionButtonDefaults.iconColor(
                            initialColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            finalColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                )
            }
        }
    ) {
        actions.forEach { action ->
            val container = action.containerColor ?: MaterialTheme.colorScheme.secondaryContainer
            val contentCol = action.contentColor ?: MaterialTheme.colorScheme.onSecondaryContainer
            FloatingActionButtonMenuItem(
                onClick = {
                    haptic(ExpressiveHaptic.Tap)
                    onExpandedChange(false)
                    action.onClick()
                },
                icon = { Icon(action.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                text = { Text(action.label, style = MaterialTheme.typography.titleSmall) },
                containerColor = container,
                contentColor = contentCol,
                modifier = action.testTag?.let { Modifier.testTag(it) } ?: Modifier
            )
        }
    }
}

// ── 5. M3E Header Action & Connected HeaderButtonGroup ────────────────────────
data class MenuAction(
    val icon: ImageVector,
    val label: String,
    val badgeCount: Int = 0,
    val spinTrigger: Int = 0,
    val testTag: String? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun HeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    badgeCount: Int = 0,
    spinTrigger: Int = 0
) {
    val haptic = rememberHaptics()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(contentDescription) } },
        state = rememberTooltipState()
    ) {
        FilledTonalIconButton(
            onClick = {
                haptic(ExpressiveHaptic.Tap)
                onClick()
            },
            shapes = appIconButtonShapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            modifier = modifier.size(48.dp)
        ) {
            if (badgeCount > 0) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ) {
                            Text(if (badgeCount > 9) "9+" else "$badgeCount")
                        }
                    }
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        modifier = if (spinTrigger > 0) Modifier.iconMotion(spinTrigger, IconMotion.Spin) else Modifier
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    modifier = if (spinTrigger > 0) Modifier.iconMotion(spinTrigger, IconMotion.Spin) else Modifier
                )
            }
        }
    }
}

@Composable
fun HeaderButtonGroup(
    actions: List<MenuAction>,
    modifier: Modifier = Modifier
) {
    if (actions.isEmpty()) return
    val haptic = rememberHaptics()
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        actions.forEachIndexed { index, action ->
            customItem(
                buttonGroupContent = {
                    val shapes: IconButtonShapes = when {
                        actions.size == 1 -> appIconButtonShapes()
                        index == 0 -> IconButtonShapes(
                            shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                            pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape
                        )
                        index == actions.lastIndex -> IconButtonShapes(
                            shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                            pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape
                        )
                        else -> IconButtonShapes(
                            shape = ButtonGroupDefaults.connectedMiddleButtonShapes().shape,
                            pressedShape = ButtonGroupDefaults.connectedMiddleButtonPressShape
                        )
                    }
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        tooltip = { PlainTooltip { Text(action.label) } },
                        state = rememberTooltipState()
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                haptic(ExpressiveHaptic.Tap)
                                action.onClick()
                            },
                            shapes = shapes,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (action.destructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (action.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .size(width = 50.dp, height = 46.dp)
                                .then(action.testTag?.let { Modifier.testTag(it) } ?: Modifier)
                        ) {
                            val iconModifier = if (action.spinTrigger > 0) {
                                Modifier.iconMotion(action.spinTrigger, IconMotion.Spin)
                            } else {
                                Modifier
                            }
                            if (action.badgeCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ) {
                                            Text(if (action.badgeCount > 9) "9+" else "${action.badgeCount}")
                                        }
                                    }
                                ) {
                                    Icon(action.icon, contentDescription = action.label, modifier = iconModifier.size(20.dp))
                                }
                            } else {
                                Icon(action.icon, contentDescription = action.label, modifier = iconModifier.size(20.dp))
                            }
                        }
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        leadingIcon = { Icon(action.icon, contentDescription = null) },
                        onClick = {
                            menuState.dismiss()
                            action.onClick()
                        }
                    )
                }
            )
        }
    }
}

@Composable
fun RoundBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HeaderIconButton(
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = "Back",
        onClick = onClick,
        modifier = modifier
    )
}

// ── 6. Official M3E Contextual Bar & Floating Toolbar ─────────────────────────
@Composable
fun ExpressiveContextualTopBar(
    selectionCount: Int,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit
) {
    val haptic = rememberHaptics()
    // Contextual top bar: flat, straight corners, no shadow (M3 bars).
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                titleContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                navigationIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                actionIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            navigationIcon = {
                FilledTonalIconButton(
                    onClick = {
                        haptic(ExpressiveHaptic.Tap)
                        onClearSelection()
                    },
                    shapes = appIconButtonShapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(
                            text = "$selectionCount",
                            style = ExpressiveTextStyles.dataMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text("selected", style = MaterialTheme.typography.titleMedium)
                }
            },
            actions = actions
        )
    }
}

data class FloatingToolbarAction(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean = false,
    val primary: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun ExpressiveFloatingToolbar(
    actions: List<FloatingToolbarAction>,
    modifier: Modifier = Modifier,
    vibrant: Boolean = false,
    expanded: Boolean = true,
    floatingActionButton: (@Composable () -> Unit)? = null
) {
    val haptic = rememberHaptics()
    val colors = if (vibrant) {
        FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    } else {
        FloatingToolbarDefaults.standardFloatingToolbarColors()
    }

    val barContent: @Composable RowScope.() -> Unit = {
        actions.forEach { action ->
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                tooltip = { PlainTooltip { Text(action.label) } },
                state = rememberTooltipState()
            ) {
                when {
                    action.primary || action.selected -> {
                        FilledIconButton(
                            onClick = {
                                haptic(ExpressiveHaptic.Tap)
                                action.onClick()
                            },
                            shapes = appIconButtonShapes(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(action.icon, contentDescription = action.label, modifier = Modifier.size(20.dp))
                        }
                    }
                    else -> {
                        IconButton(
                            onClick = {
                                haptic(ExpressiveHaptic.Tap)
                                action.onClick()
                            },
                            shapes = appIconButtonShapes()
                        ) {
                            Icon(action.icon, contentDescription = action.label, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }

    if (floatingActionButton != null) {
        HorizontalFloatingToolbar(
            expanded = expanded,
            floatingActionButton = floatingActionButton,
            modifier = modifier,
            colors = colors,
            content = barContent
        )
    } else {
        HorizontalFloatingToolbar(
            expanded = expanded,
            modifier = modifier,
            colors = colors,
            content = barContent
        )
    }
}

/** Title of the list row around a control, so that a switch in it is announced with its name and not only as "On". */
private val LocalRowTitle = androidx.compose.runtime.staticCompositionLocalOf<String?> { null }

// ── 7. Official M3E Switch (Check / Close Icon Thumb) ─────────────────────────
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = rememberHaptics()
    val title = LocalRowTitle.current
    Switch(
        checked = checked,
        onCheckedChange = {
            haptic(if (it) ExpressiveHaptic.Start else ExpressiveHaptic.Stop)
            onCheckedChange(it)
        },
        enabled = enabled,
        modifier = title?.let { modifier.semantics { contentDescription = it } } ?: modifier,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize)
            )
        }
    )
}

// ── 8. Official M3E SegmentedListItem Wrapper ─────────────────────────────────
@Composable
fun ExpressiveSegmentedItem(
    index: Int,
    count: Int,
    headline: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    overline: String? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    supportingMaxLines: Int = 2,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val named: (@Composable () -> Unit)? = trailing?.let { content -> { androidx.compose.runtime.CompositionLocalProvider(LocalRowTitle provides headline) { content() } } }
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val colors: ListItemColors = ListItemDefaults.segmentedColors(
        containerColor = containerColor,
        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )
    val haptic = rememberHaptics()

    when {
        onClick != null && selected != null -> {
            SegmentedListItem(
                selected = selected,
                onClick = {
                    haptic(ExpressiveHaptic.Tap)
                    onClick()
                },
                shapes = shapes,
                modifier = modifier,
                enabled = enabled,
                leadingContent = leading,
                trailingContent = named,
                overlineContent = overline?.let { { Text(it, style = ExpressiveTextStyles.eyebrow) } },
                supportingContent = supporting?.let { { Text(it, maxLines = if (largeText()) Int.MAX_VALUE else supportingMaxLines, overflow = TextOverflow.Ellipsis) } },
                onLongClick = onLongClick,
                colors = colors
            ) {
                Text(headline, style = MaterialTheme.typography.titleMedium, maxLines = if (largeText()) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            }
        }
        onClick != null -> {
            SegmentedListItem(
                onClick = {
                    haptic(ExpressiveHaptic.Tap)
                    onClick()
                },
                shapes = shapes,
                modifier = modifier,
                enabled = enabled,
                leadingContent = leading,
                trailingContent = named,
                overlineContent = overline?.let { { Text(it, style = ExpressiveTextStyles.eyebrow) } },
                supportingContent = supporting?.let { { Text(it, maxLines = if (largeText()) Int.MAX_VALUE else supportingMaxLines, overflow = TextOverflow.Ellipsis) } },
                onLongClick = onLongClick,
                colors = colors
            ) {
                Text(headline, style = MaterialTheme.typography.titleMedium, maxLines = if (largeText()) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            }
        }
        else -> {
            SegmentedListItem(
                shapes = shapes,
                modifier = modifier,
                enabled = enabled,
                leadingContent = leading,
                trailingContent = named,
                overlineContent = overline?.let { { Text(it, style = ExpressiveTextStyles.eyebrow) } },
                supportingContent = supporting?.let { { Text(it, maxLines = if (largeText()) Int.MAX_VALUE else supportingMaxLines, overflow = TextOverflow.Ellipsis) } },
                colors = colors
            ) {
                Text(headline, style = MaterialTheme.typography.titleMedium, maxLines = if (largeText()) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ── 9. Expressive Shape Avatar Seat ───────────────────────────────────────────
@Composable
fun ExpressiveShapeSeat(
    seed: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(expressiveSeatShape(seed))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides contentColor
        ) {
            content()
        }
    }
}

// ── 10. Velocity-Preserving Swipe to Reveal / Delete Row ──────────────────────
@Composable
fun SwipeToRevealRow(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    revealWidth: Dp = 80.dp,
    showHint: Boolean = false,
    onHintShown: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val revealPx = with(density) { revealWidth.toPx() }
    val flingPx = with(density) { 1050.dp.toPx() }
    val offset = remember { Animatable(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val settle = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val exit = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val reduced = rememberReducedMotion()
    val haptic = rememberHaptics()

    LaunchedEffect(showHint) {
        if (!showHint || reduced) return@LaunchedEffect
        delay(350)
        offset.animateTo(-revealPx, settle)
        delay(500)
        offset.animateTo(0f, settle)
        onHintShown()
    }

    // Swipe has a TalkBack alternative: a "Delete" custom action on the row.
    BoxWithConstraints(
        modifier
            .clip(MaterialTheme.shapes.large)
            .semantics {
                customActions = listOf(androidx.compose.ui.semantics.CustomAccessibilityAction("Delete") { onDelete(); true })
            }
    ) {
        val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val x = if (dragging) dragX else offset.value
        if (x < -1f) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(revealWidth)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), 0) }
                .draggable(
                    enabled = !deleting,
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        dragX = (dragX + delta).coerceIn(-width, 0f)
                        val nowArmed = dragX < -width * 0.55f
                        if (nowArmed != armed) {
                            armed = nowArmed
                            haptic(ExpressiveHaptic.Tick)
                        }
                    },
                    onDragStarted = {
                        offset.stop()
                        dragX = offset.value
                        dragging = true
                    },
                    onDragStopped = { velocity ->
                        offset.snapTo(dragX)
                        dragging = false
                        if (armed || (velocity < -flingPx && dragX < -revealPx * 0.3f)) {
                            deleting = true
                            haptic(ExpressiveHaptic.Confirm)
                            offset.animateTo(-width, exit, initialVelocity = velocity)
                            onDelete()
                        } else {
                            val target = if (velocity > flingPx || dragX > -revealPx * 0.35f) 0f else -revealPx
                            offset.animateTo(target, settle, initialVelocity = velocity)
                        }
                        armed = false
                    }
                )
        ) {
            content()
        }
    }
}

// ── 11. Tonal ActionSheet (OpenSplit-style bottom action grid) ────────────────
enum class ActionTone { Primary, Secondary, Tertiary, Neutral, Danger }

data class SheetAction(
    val label: String,
    val icon: ImageVector,
    val tone: ActionTone = ActionTone.Neutral,
    val weight: Float = 1f,
    val onClick: () -> Unit
)

@Composable
fun ActionSheet(
    title: String,
    onDismiss: () -> Unit,
    rows: List<List<SheetAction>>,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null
) {
    val haptic = rememberHaptics()
    val fin = LocalFinancialColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(14.dp))
                }
                Column {
                    Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { action ->
                        val (bg, fg) = when (action.tone) {
                            ActionTone.Primary -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
                            ActionTone.Secondary -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                            ActionTone.Tertiary -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                            ActionTone.Neutral -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
                            ActionTone.Danger -> fin.expenseContainer to fin.onExpenseContainer
                        }
                        Button(
                            onClick = {
                                haptic(ExpressiveHaptic.Tap)
                                onDismiss()
                                action.onClick()
                            },
                            shapes = appButtonShapes(),
                            colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
                            modifier = Modifier
                                .weight(action.weight)
                                .height(60.dp)
                        ) {
                            Icon(action.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(action.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ── 12. Sliding Tab Transition Host ───────────────────────────────────────────
@Composable
fun <T> SlidingTabContent(
    targetState: T,
    order: List<T>,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit
) {
    val reduced = rememberReducedMotion()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            val fromIdx = order.indexOf(initialState)
            val toIdx = order.indexOf(targetState)
            val forward = fromIdx == -1 || toIdx == -1 || toIdx >= fromIdx
            ExpressiveMotion.sharedAxisX(forward = forward, reduced = reduced)
        },
        label = "sliding_tab_content"
    ) { tab ->
        content(tab)
    }
}

@Composable
fun ExpandableSection(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(spatial) + fadeIn(effects),
        exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
    ) {
        content()
    }
}

/** One entry of a row's ⋮ menu. Destructive entries (delete, remove) show in the error colour. */
data class RowAction(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/** Overflow (⋮) button whose menu lists a row's secondary actions, each with an icon. */
@Composable
fun MoreActionsButton(contentDescription: String, actions: List<RowAction>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, shapes = com.example.ui.theme.appIconButtonShapes()) {
            Icon(androidx.compose.material.icons.Icons.Filled.MoreVert, contentDescription = contentDescription)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.forEach { a ->
                val color = if (a.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(a.label, color = color) },
                    leadingIcon = { Icon(a.icon, contentDescription = null, tint = if (a.destructive) color else MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = { open = false; a.onClick() }
                )
            }
        }
    }
}
