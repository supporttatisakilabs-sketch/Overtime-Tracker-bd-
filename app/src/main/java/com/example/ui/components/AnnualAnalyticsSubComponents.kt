package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.util.AnnualMonthMetric
import com.example.util.AnnualSummaryInsights
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
internal fun AnnualGoalTrackerCard(
    insights: AnnualSummaryInsights,
    isBnDigits: Boolean,
    onEditGoalClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val hasGoal = insights.goalAmount > 0.0

    Surface(
        shape = RoundedCornerShape(spacing.subCardRadius),
        color = if (insights.isGoalReached) {
            SuccessGreen.copy(alpha = 0.09f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            1.dp,
            if (insights.isGoalReached) {
                SuccessGreen.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("annual_goal_tracker_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = null,
                        tint = if (insights.isGoalReached) SuccessGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    AutoFitSingleLineText(
                        text = stringResource(R.string.annual_goal_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 13.sp,
                        minFontSize = 9.5.sp
                    )
                }

                if (hasGoal) {
                    IconButton(
                        onClick = onEditGoalClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("annual_goal_edit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.annual_goal_edit_btn),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    TextButton(
                        onClick = onEditGoalClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("annual_goal_set_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.annual_goal_set_btn),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (!hasGoal) {
                Text(
                    text = stringResource(R.string.annual_goal_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val pctFormatted = LaborLawCalculator.formatNumber(insights.goalPercent, isBnDigits, 1)
                LinearProgressIndicator(
                    progress = { insights.goalProgressFraction },
                    color = if (insights.isGoalReached) SuccessGreen else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AutoFitSingleLineText(
                        text = stringResource(
                            R.string.annual_goal_progress_fmt,
                            LaborLawCalculator.formatCurrency(insights.totalYearIncome, isBnDigits),
                            LaborLawCalculator.formatCurrency(insights.goalAmount, isBnDigits),
                            pctFormatted
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxFontSize = 12.sp,
                        minFontSize = 9.sp,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    if (insights.isGoalReached) {
                        Surface(
                            shape = RoundedCornerShape(spacing.badgeRadius),
                            color = SuccessGreen.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = stringResource(R.string.annual_goal_achieved_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        AutoFitSingleLineText(
                            text = stringResource(
                                R.string.annual_goal_remaining_fmt,
                                LaborLawCalculator.formatCurrency(insights.goalRemainingAmount, isBnDigits)
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxFontSize = 11.sp,
                            minFontSize = 8.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AnnualGoalEditDialog(
    displayYear: String,
    currentGoal: Double,
    onSaveGoal: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember(currentGoal) {
        mutableStateOf(
            if (currentGoal > 0.0) LaborLawCalculator.formatEditableNumber(currentGoal) else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.annual_goal_dialog_title_fmt, displayYear),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val cleaned = LaborLawCalculator.toEnglishDigits(raw)
                        if (cleaned.all { it.isDigit() || it == '.' }) {
                            amountText = cleaned
                        }
                    },
                    label = { Text(stringResource(R.string.annual_goal_input_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("annual_goal_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = amountText.trim().toDoubleOrNull() ?: 0.0
                    onSaveGoal(parsed.coerceAtLeast(0.0))
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("annual_goal_save_btn")
            ) {
                Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (currentGoal > 0.0) {
                    TextButton(
                        onClick = { onSaveGoal(0.0) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("annual_goal_clear_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.annual_goal_clear_btn),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
internal fun AnnualKpiInsightsRow(
    insights: AnnualSummaryInsights,
    lang: String,
    isBnDigits: Boolean,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val displayLocale = remember(lang) { LanguageManager.localeForTag(LanguageManager.resolveSupportedTag(lang)) }

    fun formatShortMonth(yearMonth: String): String {
        return try {
            val inSdf = SimpleDateFormat("yyyy-MM", Locale.US)
            val outSdf = SimpleDateFormat("MMM", displayLocale)
            val d = inSdf.parse(yearMonth)
            if (d != null) outSdf.format(d) else yearMonth
        } catch (_: Exception) {
            yearMonth
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("annual_kpi_insights_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Monthly Average
        Surface(
            shape = RoundedCornerShape(spacing.subCardRadius),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AutoFitSingleLineText(
                    text = stringResource(R.string.annual_kpi_avg_label),
                    maxFontSize = 10.5.sp,
                    minFontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AutoFitSingleLineText(
                    text = LaborLawCalculator.formatCurrency(insights.averageMonthlyIncome, isBnDigits),
                    maxFontSize = 13.sp,
                    minFontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )
                AutoFitSingleLineText(
                    text = "${LaborLawCalculator.formatNumber(insights.averageMonthlyOtHours, isBnDigits)} ${stringResource(R.string.hours_unit)}",
                    maxFontSize = 10.sp,
                    minFontSize = 8.sp,
                    color = NightBlue,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                )
            }
        }

        // 2. Best Month
        Surface(
            shape = RoundedCornerShape(spacing.subCardRadius),
            color = SuccessGreen.copy(alpha = 0.09f),
            modifier = Modifier.weight(1f)
        ) {
            val best = insights.bestMonth
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = SuccessGreen,
                        modifier = Modifier.size(12.dp)
                    )
                    AutoFitSingleLineText(
                        text = stringResource(R.string.annual_kpi_best_label),
                        maxFontSize = 10.5.sp,
                        minFontSize = 8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AutoFitSingleLineText(
                    text = if (best != null) formatShortMonth(best.yearMonth) else stringResource(R.string.annual_kpi_no_prev),
                    maxFontSize = 13.sp,
                    minFontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = SuccessGreen
                )
                AutoFitSingleLineText(
                    text = if (best != null) {
                        LaborLawCalculator.formatCurrency(best.totalIncome, isBnDigits)
                    } else {
                        stringResource(R.string.annual_kpi_no_prev)
                    },
                    maxFontSize = 10.sp,
                    minFontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                )
            }
        }

        // 3. MoM Change
        val momPct = insights.latestMomChangePercent
        val momPositive = momPct != null && momPct >= 0.0
        val momBg = when {
            momPct == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            momPositive -> SuccessGreen.copy(alpha = 0.09f)
            else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        }
        val momColor = when {
            momPct == null -> MaterialTheme.colorScheme.onSurfaceVariant
            momPositive -> SuccessGreen
            else -> MaterialTheme.colorScheme.error
        }
        Surface(
            shape = RoundedCornerShape(spacing.subCardRadius),
            color = momBg,
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (momPct != null) {
                        Icon(
                            imageVector = if (momPositive) {
                                Icons.AutoMirrored.Filled.TrendingUp
                            } else {
                                Icons.AutoMirrored.Filled.TrendingDown
                            },
                            contentDescription = null,
                            tint = momColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    AutoFitSingleLineText(
                        text = stringResource(R.string.annual_kpi_mom_label),
                        maxFontSize = 10.5.sp,
                        minFontSize = 8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val momText = if (momPct != null) {
                    val sign = if (momPct > 0.0) "+" else ""
                    "$sign${LaborLawCalculator.formatNumber(momPct, isBnDigits, 1)}%"
                } else {
                    stringResource(R.string.annual_kpi_no_prev)
                }
                AutoFitSingleLineText(
                    text = momText,
                    maxFontSize = 13.sp,
                    minFontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = momColor,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )
                AutoFitSingleLineText(
                    text = insights.latestActiveMonth?.let { formatShortMonth(it.yearMonth) }
                        ?: stringResource(R.string.annual_kpi_no_prev),
                    maxFontSize = 10.sp,
                    minFontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun AnnualMonthInspectorCard(
    activeMetric: AnnualMonthMetric,
    momChangePercent: Double?,
    selectedMonth: String,
    lang: String,
    isBnDigits: Boolean,
    onOpenMonth: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val monthTitle = LanguageManager.formatYearMonth(activeMetric.yearMonth, lang)

    Surface(
        shape = RoundedCornerShape(spacing.subCardRadius),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("annual_month_inspector_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.subCardPadding, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AutoFitSingleLineText(
                        text = monthTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 14.sp,
                        minFontSize = 10.5.sp
                    )
                    if (momChangePercent != null) {
                        val isPos = momChangePercent >= 0.0
                        val badgeColor = if (isPos) SuccessGreen else MaterialTheme.colorScheme.error
                        val sign = if (momChangePercent > 0.0) "+" else ""
                        Surface(
                            shape = RoundedCornerShape(spacing.badgeRadius),
                            color = badgeColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$sign${LaborLawCalculator.formatNumber(momChangePercent, isBnDigits, 1)}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (activeMetric.yearMonth != selectedMonth) {
                    TextButton(
                        onClick = { onOpenMonth(activeMetric.yearMonth) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("annual_chart_open_month_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.annual_chart_jump_btn),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            if (activeMetric.hasActivity) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                BreakdownLineRow(
                    label = stringResource(R.string.annual_breakdown_base_salary),
                    value = LaborLawCalculator.formatCurrency(activeMetric.grossSalary, isBnDigits),
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
                BreakdownLineRow(
                    label = "${stringResource(R.string.annual_breakdown_ot_pay)} (${LaborLawCalculator.formatNumber(activeMetric.otHours, isBnDigits)} ${stringResource(R.string.hours_unit)})",
                    value = LaborLawCalculator.formatCurrency(activeMetric.otAmount, isBnDigits),
                    valueColor = NightBlue
                )
                if (activeMetric.pieceAmount > 0.0) {
                    BreakdownLineRow(
                        label = stringResource(R.string.annual_breakdown_piece_rate),
                        value = LaborLawCalculator.formatCurrency(activeMetric.pieceAmount, isBnDigits),
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (activeMetric.allowancesAndBonuses > 0.0) {
                    BreakdownLineRow(
                        label = stringResource(R.string.annual_breakdown_extras_bonus),
                        value = "+ ${LaborLawCalculator.formatCurrency(activeMetric.allowancesAndBonuses, isBnDigits)}",
                        valueColor = SuccessGreen
                    )
                }
                if (activeMetric.deductionAmount > 0.0) {
                    BreakdownLineRow(
                        label = stringResource(R.string.annual_breakdown_deductions),
                        value = "- ${LaborLawCalculator.formatCurrency(activeMetric.deductionAmount, isBnDigits)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                BreakdownLineRow(
                    label = stringResource(R.string.annual_breakdown_net_income),
                    value = LaborLawCalculator.formatCurrency(activeMetric.totalIncome, isBnDigits),
                    valueColor = MaterialTheme.colorScheme.primary,
                    isBold = true
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.annual_chart_month_detail_fmt,
                        monthTitle,
                        LaborLawCalculator.formatCurrency(activeMetric.totalIncome, isBnDigits),
                        LaborLawCalculator.formatNumber(activeMetric.otHours, isBnDigits)
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BreakdownLineRow(
    label: String,
    value: String,
    valueColor: Color,
    isBold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AutoFitSingleLineText(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (isBold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxFontSize = 12.sp,
            minFontSize = 9.sp,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (isBold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}
