package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.EarnedLeaveStageColorsDark
import com.example.ui.theme.EarnedLeaveStageColorsLight
import com.example.ui.theme.EarnedLeaveStageTextColorsLight
import com.example.util.EarnedLeaveCalculator
import com.example.util.EarnedLeaveProgressVisual
import com.example.util.EarnedLeaveSummary
import com.example.util.LaborLawCalculator
import com.example.util.MaskCardState
import com.example.util.MaskRevealController
import com.example.util.MaskedCardKey
import com.example.util.ResponsiveUtils

@Composable
fun EarnedLeaveCompactCard(
    summary: EarnedLeaveSummary,
    isBnDigits: Boolean,
    modifier: Modifier = Modifier,
    cardTestTag: String = "earned_leave_compact_card",
    maskController: MaskRevealController? = null,
    onOpenServiceBenefit: (() -> Unit)? = null
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var showBreakdownDialog by remember { mutableStateOf(false) }

    val effectiveMaskController = maskController ?: rememberMaskRevealController()
    val maskStates by effectiveMaskController.states.collectAsStateWithLifecycle()
    val maskState = maskStates[MaskedCardKey.EARNED_LEAVE] ?: MaskCardState()
    val isRevealed = maskState.isRevealed

    val visualState = remember(summary) {
        EarnedLeaveCalculator.resolveProgressVisualState(summary)
    }

    val maskShort = stringResource(R.string.mask_short_placeholder)
    val maskMedium = stringResource(R.string.mask_medium_placeholder)

    val formattedYear = remember(summary.year, isBnDigits) {
        if (isBnDigits) LaborLawCalculator.toBengaliDigits(summary.year) else summary.year
    }
    val earnedDaysStr = remember(summary.earnedLeaveDays, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.earnedLeaveDays.toDouble(), isBnDigits, 0)
    }
    val presentDaysStr = remember(summary.presentDays, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.presentDays.toDouble(), isBnDigits, 0)
    }
    val remainingDaysStr = remember(summary.daysUntilNextLeave, isBnDigits) {
        LaborLawCalculator.formatNumber(summary.daysUntilNextLeave.toDouble(), isBnDigits, 0)
    }
    val progressDaysStr = remember(visualState.displayCycleDays, isBnDigits) {
        LaborLawCalculator.formatNumber(visualState.displayCycleDays.toDouble(), isBnDigits, 0)
    }
    val cycleGoalStr = remember(visualState.cycleGoalDays, isBnDigits) {
        LaborLawCalculator.formatNumber(visualState.cycleGoalDays.toDouble(), isBnDigits, 0)
    }

    val displayEarnedDays = if (isRevealed) earnedDaysStr else maskShort
    val displayPresentDays = if (isRevealed) presentDaysStr else maskMedium
    val displayRemainingDays = if (isRevealed) remainingDaysStr else maskShort
    val displayProgressDays = if (isRevealed) progressDaysStr else maskShort
    val displayCycleGoal = if (isRevealed) cycleGoalStr else maskShort

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val barPalette = if (isDark) EarnedLeaveStageColorsDark else EarnedLeaveStageColorsLight
    val textPalette = if (isDark) EarnedLeaveStageColorsDark else EarnedLeaveStageTextColorsLight

    val activeStageColor = if (visualState.stageIndex in 1..barPalette.size) {
        barPalette[visualState.stageIndex - 1]
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val activeStageTextColor = if (visualState.stageIndex in 1..textPalette.size) {
        textPalette[visualState.stageIndex - 1]
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val targetBadgeBg = if (isRevealed && visualState.stageIndex > 0) {
        activeStageColor.copy(alpha = if (isDark) 0.22f else 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val targetBadgeBorder = if (isRevealed && visualState.stageIndex > 0) {
        activeStageColor.copy(alpha = if (isDark) 0.45f else 0.30f)
    } else {
        Color.Transparent
    }
    val targetBadgeFg = if (isRevealed) {
        activeStageTextColor
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val animatedBadgeBg by animateColorAsState(
        targetValue = targetBadgeBg,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "earned_leave_badge_bg"
    )
    val animatedBadgeFg by animateColorAsState(
        targetValue = targetBadgeFg,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "earned_leave_badge_fg"
    )
    val animatedBadgeBorder by animateColorAsState(
        targetValue = targetBadgeBorder,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "earned_leave_badge_border"
    )

    Surface(
        shape = RoundedCornerShape(spacing.cardRadius),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(spacing.cardRadius))
            .clickable { showBreakdownDialog = true }
            .testTag(cardTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.cardPadding, vertical = spacing.subCardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EventAvailable,
                            contentDescription = stringResource(R.string.el_card_title_fmt, formattedYear),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    AutoFitSingleLineText(
                        text = stringResource(R.string.el_card_title_fmt, formattedYear),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxFontSize = spacing.adaptiveSp(14.5f, 13f, 12f),
                        minFontSize = 10.sp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = animatedBadgeBg,
                        border = if (isRevealed && visualState.stageIndex > 0) {
                            BorderStroke(1.dp, animatedBadgeBorder)
                        } else null,
                        modifier = Modifier.testTag("earned_leave_badge")
                    ) {
                        MaskedTextTransition(
                            isRevealed = isRevealed,
                            maskedText = stringResource(R.string.el_card_earned_badge_fmt, maskShort),
                            revealedText = stringResource(R.string.el_card_earned_badge_fmt, earnedDaysStr),
                            modifier = Modifier.maskedAccessibility(isRevealed)
                        ) { text, _ ->
                            AutoFitSingleLineText(
                                text = text,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = animatedBadgeFg,
                                maxFontSize = spacing.adaptiveSp(12.5f, 11.5f, 10.5f),
                                minFontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }

                    MaskRevealEyeButton(
                        state = maskState,
                        isBnDigits = isBnDigits,
                        onToggle = { effectiveMaskController.onToggle(MaskedCardKey.EARNED_LEAVE) },
                        testTag = "earned_leave_mask_toggle"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AutoFitSingleLineText(
                    text = stringResource(R.string.el_card_present_days_fmt, displayPresentDays),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxFontSize = spacing.adaptiveSp(12f, 11f, 10f),
                    minFontSize = 8.5.sp,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .maskedAccessibility(isRevealed)
                )
                AutoFitSingleLineText(
                    text = stringResource(R.string.el_card_next_leave_fmt, displayRemainingDays),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = if (isRevealed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxFontSize = spacing.adaptiveSp(12f, 11f, 10f),
                    minFontSize = 8.5.sp,
                    modifier = Modifier.maskedAccessibility(isRevealed)
                )
            }

            EarnedLeaveNineStageProgressBar(
                visualState = visualState,
                barPalette = barPalette,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                dividerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                isMasked = !isRevealed
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.el_card_cycle_progress_fmt, displayProgressDays, displayCycleGoal),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .maskedAccessibility(isRevealed)
                )
                Text(
                    text = stringResource(R.string.el_card_law_rule_short),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showBreakdownDialog) {
        EarnedLeaveBreakdownDialog(
            summary = summary,
            isBnDigits = isBnDigits,
            formattedYear = formattedYear,
            earnedDaysStr = earnedDaysStr,
            presentDaysStr = presentDaysStr,
            remainingDaysStr = remainingDaysStr,
            maskState = maskState,
            onToggleMask = { effectiveMaskController.onToggle(MaskedCardKey.EARNED_LEAVE) },
            onDismiss = { showBreakdownDialog = false },
            onOpenServiceBenefit = onOpenServiceBenefit?.let { action ->
                {
                    showBreakdownDialog = false
                    action()
                }
            }
        )
    }
}

@Composable
private fun EarnedLeaveNineStageProgressBar(
    visualState: EarnedLeaveProgressVisual,
    barPalette: List<Color>,
    trackColor: Color,
    dividerColor: Color,
    isMasked: Boolean = false
) {
    val animatedFraction by animateFloatAsState(
        targetValue = if (isMasked) 0f else visualState.fillFraction,
        animationSpec = tween(durationMillis = if (isMasked) 200 else 520, easing = FastOutSlowInEasing),
        label = "earned_leave_cycle_fraction"
    )

    val stageIdx = visualState.stageIndex
    val targetStartColor: Color
    val targetMidColor: Color
    val targetEndColor: Color

    when {
        stageIdx <= 0 -> {
            targetStartColor = barPalette.first()
            targetMidColor = barPalette.first()
            targetEndColor = barPalette.first()
        }
        visualState.isCycleCompletedMilestone -> {
            // Day 18 / 36 / 54 milestone: Full bar lights up in rich Jade-to-Vibrant-Emerald Green
            targetStartColor = barPalette[6]
            targetMidColor = barPalette[7]
            targetEndColor = barPalette[8]
        }
        else -> {
            val tipIdx = (stageIdx - 1).coerceIn(0, barPalette.lastIndex)
            val midIdx = (tipIdx / 2).coerceIn(0, tipIdx)
            targetStartColor = barPalette[0]
            targetMidColor = barPalette[midIdx]
            targetEndColor = barPalette[tipIdx]
        }
    }

    val animStartColor by animateColorAsState(
        targetValue = targetStartColor,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "earned_leave_grad_start"
    )
    val animMidColor by animateColorAsState(
        targetValue = targetMidColor,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "earned_leave_grad_mid"
    )
    val animEndColor by animateColorAsState(
        targetValue = targetEndColor,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "earned_leave_grad_end"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "earned_leave_shimmer_transition")
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "earned_leave_shimmer_offset"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .testTag("earned_leave_progress_bar")
    ) {
        val barWidth = size.width
        val barHeight = size.height
        val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

        // Track background
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = radius
        )

        val fillWidth = (barWidth * animatedFraction).coerceIn(0f, barWidth)
        if (fillWidth > 0.5f) {
            val fillClipPath = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = 0f,
                        top = 0f,
                        right = fillWidth,
                        bottom = barHeight,
                        cornerRadius = radius
                    )
                )
            }

            clipPath(fillClipPath) {
                // Multi-stop 9-stage horizontal gradient
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(animStartColor, animMidColor, animEndColor),
                        startX = 0f,
                        endX = fillWidth.coerceAtLeast(1f)
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fillWidth, barHeight)
                )

                // Continuous soft shimmer highlight sweeping across the filled portion
                val shimmerWidth = (barWidth * 0.28f).coerceAtLeast(28f)
                val centerX = shimmerProgress * barWidth
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0f),
                            Color.White.copy(alpha = if (visualState.isCycleCompletedMilestone) 0.50f else 0.36f),
                            Color.White.copy(alpha = 0f)
                        ),
                        start = Offset(centerX - shimmerWidth, 0f),
                        end = Offset(centerX + shimmerWidth, barHeight)
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fillWidth, barHeight)
                )
            }
        }

        // Subtle 9-stage tick marks (8 divisions across 18 days = 2 days per color stage)
        val stageCount = EarnedLeaveCalculator.PROGRESS_STAGE_COUNT
        val tickStroke = 1.dp.toPx()
        for (i in 1 until stageCount) {
            val x = (i.toFloat() / stageCount.toFloat()) * barWidth
            drawLine(
                color = dividerColor,
                start = Offset(x, 0f),
                end = Offset(x, barHeight),
                strokeWidth = tickStroke
            )
        }
    }
}

@Composable
private fun EarnedLeaveBreakdownDialog(
    summary: EarnedLeaveSummary,
    isBnDigits: Boolean,
    formattedYear: String,
    earnedDaysStr: String,
    presentDaysStr: String,
    remainingDaysStr: String,
    maskState: MaskCardState,
    onToggleMask: () -> Unit,
    onDismiss: () -> Unit,
    onOpenServiceBenefit: (() -> Unit)?
) {
    val isRevealed = maskState.isRevealed
    val maskShort = stringResource(R.string.mask_short_placeholder)
    val maskMedium = stringResource(R.string.mask_medium_placeholder)

    val regularStr = LaborLawCalculator.formatNumber(summary.regularAndShiftDays.toDouble(), isBnDigits, 0)
    val holidayWorkedStr = LaborLawCalculator.formatNumber(summary.holidayWorkedDays.toDouble(), isBnDigits, 0)
    val holidayZeroStr = LaborLawCalculator.formatNumber(summary.holidayZeroOtDays.toDouble(), isBnDigits, 0)
    val absentStr = LaborLawCalculator.formatNumber(summary.absentDays.toDouble(), isBnDigits, 0)
    val leaveOffStr = LaborLawCalculator.formatNumber((summary.leaveDays + summary.weeklyOffDays).toDouble(), isBnDigits, 0)

    val displayEarned = if (isRevealed) earnedDaysStr else maskShort
    val displayPresent = if (isRevealed) presentDaysStr else maskMedium
    val displayRemaining = if (isRevealed) remainingDaysStr else maskShort
    val displayRegular = if (isRevealed) regularStr else maskShort
    val displayHolidayWorked = if (isRevealed) holidayWorkedStr else maskShort
    val displayHolidayZero = if (isRevealed) holidayZeroStr else maskShort
    val displayAbsent = if (isRevealed) absentStr else maskShort
    val displayLeaveOff = if (isRevealed) leaveOffStr else maskShort

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("earned_leave_breakdown_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.el_dialog_title_fmt, formattedYear),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                MaskRevealEyeButton(
                    state = maskState,
                    isBnDigits = isBnDigits,
                    onToggle = onToggleMask,
                    testTag = "earned_leave_dialog_mask_toggle"
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .maskedAccessibility(isRevealed)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.el_dialog_earned_summary_fmt, displayEarned, displayPresent),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.el_card_next_leave_fmt, displayRemaining),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_regular_shifts),
                    value = stringResource(R.string.el_days_value_fmt, displayRegular),
                    isRevealed = isRevealed
                )
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_holiday_worked),
                    value = stringResource(R.string.el_days_value_fmt, displayHolidayWorked),
                    isRevealed = isRevealed
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_holiday_zero_ot),
                    value = stringResource(R.string.el_days_value_fmt, displayHolidayZero),
                    isMuted = true,
                    isRevealed = isRevealed
                )
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_absent),
                    value = stringResource(R.string.el_days_value_fmt, displayAbsent),
                    isMuted = true,
                    isRevealed = isRevealed
                )
                BreakdownRow(
                    label = stringResource(R.string.el_dialog_row_leave_off),
                    value = stringResource(R.string.el_days_value_fmt, displayLeaveOff),
                    isMuted = true,
                    isRevealed = isRevealed
                )

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.el_dialog_law_note, formattedYear),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (onOpenServiceBenefit != null) {
                TextButton(
                    onClick = onOpenServiceBenefit,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("earned_leave_go_service_btn")
                ) {
                    Text(stringResource(R.string.el_dialog_open_service_benefit))
                }
            } else {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        },
        dismissButton = if (onOpenServiceBenefit != null) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        } else null
    )
}

@Composable
private fun BreakdownRow(
    label: String,
    value: String,
    isMuted: Boolean = false,
    isRevealed: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = if (isMuted || !isRevealed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            modifier = Modifier.maskedAccessibility(isRevealed)
        )
    }
}
