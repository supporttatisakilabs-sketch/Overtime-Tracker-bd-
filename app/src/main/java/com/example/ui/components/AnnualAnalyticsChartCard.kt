package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.AppCustomizeManager
import com.example.util.FestivalBonusEntry
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils

private enum class AnnualChartMetricMode {
    INCOME,
    OT_HOURS,
    COMBINED
}

@Composable
fun AnnualAnalyticsChartCard(
    selectedMonth: String,
    currentCalendarYm: String,
    profile: UserProfile,
    allMonthSettings: List<MonthlySalarySettings>,
    allOtRecords: List<OvertimeRecord>,
    allPieceRecords: List<PieceRateRecord>,
    allDeductions: List<DeductionRecord>,
    festivalBonusesByMonth: Map<String, FestivalBonusEntry>,
    lang: String,
    isBnDigits: Boolean,
    onOpenMonth: (String) -> Unit,
    modifier: Modifier = Modifier,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    clearedMonths: Set<String> = emptySet()
) {
    val context = LocalContext.current
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val initialYear = remember(selectedMonth) {
        selectedMonth.take(4).toIntOrNull() ?: 2026
    }
    var chartYear by remember(initialYear) { mutableIntStateOf(initialYear) }
    var chartMode by remember { mutableStateOf(AnnualChartMetricMode.INCOME) }
    var inspectedMonthNum by remember(selectedMonth, chartYear) {
        val m = if (selectedMonth.startsWith("$chartYear-")) {
            selectedMonth.drop(5).toIntOrNull()
        } else null
        mutableStateOf(m)
    }
    var showGoalDialog by remember { mutableStateOf(false) }
    var expanded by rememberSaveable(collapsible) {
        mutableStateOf(!collapsible || initiallyExpanded)
    }

    val yearStr = chartYear.toString()
    val annualGoalsMap by AppCustomizeManager.annualGoalsByYearFlow.collectAsStateWithLifecycle()
    val annualGoalAmount = remember(yearStr, annualGoalsMap, context) {
        annualGoalsMap[yearStr] ?: AppCustomizeManager.getAnnualIncomeGoal(context, yearStr)
    }

    val metrics = remember(
        yearStr,
        currentCalendarYm,
        profile,
        allMonthSettings,
        allOtRecords,
        allPieceRecords,
        allDeductions,
        festivalBonusesByMonth,
        clearedMonths
    ) {
        AnnualAnalyticsAggregator.aggregateYear(
            targetYear = yearStr,
            currentCalendarYm = currentCalendarYm,
            profile = profile,
            allMonthSettings = allMonthSettings,
            allOtRecords = allOtRecords,
            allPieceRecords = allPieceRecords,
            allDeductions = allDeductions,
            festivalBonusesByMonth = festivalBonusesByMonth,
            clearedMonths = clearedMonths
        )
    }

    val insights = remember(metrics, annualGoalAmount) {
        AnnualAnalyticsAggregator.computeInsights(
            metrics = metrics,
            annualGoalAmount = annualGoalAmount
        )
    }

    val hasAnyActivity = remember(metrics) {
        metrics.any { it.hasActivity && (it.totalIncome > 0.0 || it.otHours > 0.0) }
    }
    val yearTotalText = remember(insights, chartMode, isBnDigits) {
        when (chartMode) {
            AnnualChartMetricMode.INCOME -> LaborLawCalculator.formatCurrency(insights.totalYearIncome, isBnDigits)
            AnnualChartMetricMode.OT_HOURS -> "${LaborLawCalculator.formatNumber(insights.totalOtHours, isBnDigits)} hrs"
            AnnualChartMetricMode.COMBINED -> "${LaborLawCalculator.formatCurrency(insights.totalYearIncome, isBnDigits)} • ${LaborLawCalculator.formatNumber(insights.totalOtHours, isBnDigits)}h"
        }
    }
    val formattedYearLabel = remember(yearStr, isBnDigits) {
        if (isBnDigits) LaborLawCalculator.toBengaliDigits(yearStr) else yearStr
    }

    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    val cardBg = if (isDark) com.example.ui.theme.SlateCardDark else com.example.ui.theme.SlateCardLight
    val borderColor = if (isDark) com.example.ui.theme.SlateBorderDark else com.example.ui.theme.SlateBorderLight

    Card(
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("annual_analytics_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
        ) {
            // Header + Year Stepper / Collapsible Trigger
            val headerBaseModifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
            val headerModifier = if (collapsible) {
                headerBaseModifier
                    .clip(RoundedCornerShape(spacing.subCardRadius))
                    .clickable { expanded = !expanded }
                    .testTag("annual_analytics_toggle_header")
            } else {
                headerBaseModifier
            }

            Row(
                modifier = headerModifier,
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NightBlue.copy(alpha = if (isDark) 0.22f else 0.12f),
                        border = BorderStroke(1.dp, NightBlue.copy(alpha = 0.28f)),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.BarChart,
                                contentDescription = stringResource(R.string.annual_chart_title),
                                tint = NightBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.annual_chart_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(15f, 13.5f, 12.5f),
                            minFontSize = 10.sp
                        )
                        if (collapsible && !expanded) {
                            AutoFitSingleLineText(
                                text = stringResource(
                                    R.string.payslip_annual_collapsed_fmt,
                                    formattedYearLabel,
                                    LaborLawCalculator.formatCurrency(insights.totalYearIncome, isBnDigits)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                maxFontSize = 12.sp,
                                minFontSize = 9.5.sp
                            )
                        }
                    }
                }

                if (!collapsible || expanded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { chartYear -= 1 },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("annual_chart_prev_year")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_previous_month)
                            )
                        }
                        Text(
                            text = formattedYearLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = { chartYear += 1 },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("annual_chart_next_year")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_month)
                            )
                        }
                        if (collapsible) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (insights.goalAmount > 0.0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = SuccessGreen.copy(alpha = if (isDark) 0.2f else 0.12f)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.payslip_annual_goal_badge_fmt,
                                        LaborLawCalculator.formatNumber(insights.goalPercent, isBnDigits, 0)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !collapsible || expanded,
                enter = expandVertically(animationSpec = tween(240)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(140))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                ) {
                    // Annual Income Goal & Progress Tracker
                    AnnualGoalTrackerCard(
                        insights = insights,
                        isBnDigits = isBnDigits,
                        onEditGoalClick = { showGoalDialog = true }
                    )

            if (!hasAnyActivity) {
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.annual_chart_empty, formattedYearLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 24.dp, horizontal = 12.dp)
                    )
                }
            } else {
                // KPI Strip: Monthly Avg | Best Month | MoM %
                AnnualKpiInsightsRow(
                    insights = insights,
                    lang = lang,
                    isBnDigits = isBnDigits
                )

                // 3-Way Segmented Metric Toggle + Year Total Pill
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AnnualModeChip(
                                label = stringResource(R.string.annual_chart_income_tab),
                                selected = chartMode == AnnualChartMetricMode.INCOME,
                                selectedBg = MaterialTheme.colorScheme.primary,
                                selectedContent = MaterialTheme.colorScheme.onPrimary,
                                onClick = { chartMode = AnnualChartMetricMode.INCOME },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("annual_chart_mode_income")
                            )
                            AnnualModeChip(
                                label = stringResource(R.string.annual_chart_ot_tab),
                                selected = chartMode == AnnualChartMetricMode.OT_HOURS,
                                selectedBg = NightBlue,
                                selectedContent = Color.White,
                                onClick = { chartMode = AnnualChartMetricMode.OT_HOURS },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("annual_chart_mode_ot")
                            )
                            AnnualModeChip(
                                label = stringResource(R.string.annual_chart_combined_tab),
                                selected = chartMode == AnnualChartMetricMode.COMBINED,
                                selectedBg = MaterialTheme.colorScheme.tertiary,
                                selectedContent = MaterialTheme.colorScheme.onTertiary,
                                onClick = { chartMode = AnnualChartMetricMode.COMBINED },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("annual_chart_mode_combined")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (chartMode == AnnualChartMetricMode.COMBINED) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.testTag("annual_combined_legend")
                            ) {
                                LegendDotItem(
                                    color = MaterialTheme.colorScheme.primary,
                                    label = stringResource(R.string.annual_legend_income)
                                )
                                LegendDotItem(
                                    color = NightBlue,
                                    label = stringResource(R.string.annual_legend_ot_hours)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        Surface(
                            shape = RoundedCornerShape(spacing.badgeRadius),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            AutoFitSingleLineText(
                                text = stringResource(R.string.annual_chart_total_fmt, yearTotalText),
                                maxFontSize = 11.5.sp,
                                minFontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                val incomeValues = remember(metrics) {
                    metrics.map { it.totalIncome.coerceAtLeast(0.0).toFloat() }
                }
                val otValues = remember(metrics) {
                    metrics.map { it.otHours.coerceAtLeast(0.0).toFloat() }
                }
                val maxIncome = remember(incomeValues) { (incomeValues.maxOrNull() ?: 1f).coerceAtLeast(1f) }
                val maxOt = remember(otValues) { (otValues.maxOrNull() ?: 1f).coerceAtLeast(1f) }

                val progressAnim by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                    label = "annual_chart_bars_anim"
                )

                val primaryColor = MaterialTheme.colorScheme.primary
                val mutedBarColor = MaterialTheme.colorScheme.surfaceVariant
                val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

                // Interactive 12-Month Canvas Bar Chart (Single or Paired Dual)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .pointerInput(metrics.size) {
                            detectTapGestures { offset ->
                                val colW = size.width / 12f
                                val idx = (offset.x / colW).toInt().coerceIn(0, 11)
                                inspectedMonthNum = idx + 1
                            }
                        }
                        .testTag("annual_analytics_canvas")
                ) {
                    val chartH = size.height - 8.dp.toPx()
                    val topPad = 8.dp.toPx()
                    val usableH = (chartH - topPad).coerceAtLeast(10f)
                    val colW = size.width / 12f

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, topPad + usableH * 0.5f),
                        end = Offset(size.width, topPad + usableH * 0.5f),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, chartH),
                        end = Offset(size.width, chartH),
                        strokeWidth = 1.dp.toPx()
                    )

                    metrics.forEachIndexed { index, metric ->
                        val isInspected = inspectedMonthNum == metric.monthNumber
                        if (chartMode == AnnualChartMetricMode.COMBINED) {
                            val pairGap = 2.dp.toPx()
                            val subBarW = ((colW * 0.68f - pairGap) / 2f).coerceAtLeast(4f)
                            val groupLeft = index * colW + (colW - (subBarW * 2 + pairGap)) / 2f

                            val incFrac = (incomeValues[index] / maxIncome).coerceIn(0f, 1f) * progressAnim
                            val incH = if (incomeValues[index] > 0f) (usableH * incFrac).coerceAtLeast(6.dp.toPx()) else 3.dp.toPx()
                            val incColor = when {
                                incomeValues[index] <= 0f -> mutedBarColor
                                isInspected -> primaryColor
                                else -> primaryColor.copy(alpha = 0.68f)
                            }
                            drawRoundRect(
                                color = incColor,
                                topLeft = Offset(groupLeft, chartH - incH),
                                size = Size(subBarW, incH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )

                            val otFrac = (otValues[index] / maxOt).coerceIn(0f, 1f) * progressAnim
                            val otH = if (otValues[index] > 0f) (usableH * otFrac).coerceAtLeast(6.dp.toPx()) else 3.dp.toPx()
                            val otColor = when {
                                otValues[index] <= 0f -> mutedBarColor
                                isInspected -> NightBlue
                                else -> NightBlue.copy(alpha = 0.68f)
                            }
                            drawRoundRect(
                                color = otColor,
                                topLeft = Offset(groupLeft + subBarW + pairGap, chartH - otH),
                                size = Size(subBarW, otH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        } else {
                            val activeValues = if (chartMode == AnnualChartMetricMode.INCOME) incomeValues else otValues
                            val maxVal = if (chartMode == AnnualChartMetricMode.INCOME) maxIncome else maxOt
                            val activeColor = if (chartMode == AnnualChartMetricMode.INCOME) primaryColor else NightBlue
                            val barW = (colW * 0.56f).coerceAtLeast(8f)

                            val rawFrac = (activeValues[index] / maxVal).coerceIn(0f, 1f) * progressAnim
                            val barHeight = if (activeValues[index] > 0f) (usableH * rawFrac).coerceAtLeast(6.dp.toPx()) else 3.dp.toPx()
                            val left = index * colW + (colW - barW) / 2f
                            val top = chartH - barHeight
                            val barColor = when {
                                activeValues[index] <= 0f -> mutedBarColor
                                isInspected -> activeColor
                                else -> activeColor.copy(alpha = 0.62f)
                            }

                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, top),
                                size = Size(barW, barHeight),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )

                            if (chartMode == AnnualChartMetricMode.INCOME && metric.festivalBonus > 0.0) {
                                drawCircle(
                                    color = SuccessGreen,
                                    radius = 3.5.dp.toPx(),
                                    center = Offset(left + barW / 2f, (top - 5.dp.toPx()).coerceAtLeast(3.dp.toPx()))
                                )
                            }
                        }
                    }
                }

                // 12 Month Labels (1..12)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    (1..12).forEach { m ->
                        val isSelected = inspectedMonthNum == m
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { inspectedMonthNum = m }
                        ) {
                            AutoFitSingleLineText(
                                text = LaborLawCalculator.formatNumber(m.toDouble(), isBnDigits, 0),
                                maxFontSize = 10.5.sp,
                                minFontSize = 7.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Selected Month Inspector Panel (Source Breakdown + MoM %)
                val activeMetric = metrics.firstOrNull { it.monthNumber == inspectedMonthNum }
                if (activeMetric != null) {
                    val monthMom = remember(metrics, activeMetric.monthNumber) {
                        AnnualAnalyticsAggregator.getMomChangeForMonth(metrics, activeMetric.monthNumber)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    AnnualMonthInspectorCard(
                        activeMetric = activeMetric,
                        momChangePercent = monthMom,
                        selectedMonth = selectedMonth,
                        lang = lang,
                        isBnDigits = isBnDigits,
                        onOpenMonth = onOpenMonth
                    )
                } else {
                    Text(
                        text = stringResource(R.string.annual_chart_tap_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Share Annual Report Action Button
                FilledTonalButton(
                    onClick = {
                        val lctx = LanguageManager.getLocalizedContext(context, lang)
                        val reportText = AnnualAnalyticsAggregator.formatAnnualReportPlainText(
                            context = context,
                            targetYear = yearStr,
                            profile = profile,
                            insights = insights,
                            langTag = lang
                        )
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, reportText)
                        }
                        context.startActivity(
                            Intent.createChooser(sendIntent, lctx.getString(R.string.annual_share_report_chooser))
                        )
                    },
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("annual_analytics_share_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.annual_share_btn_cd),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.annual_share_btn_cd),
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 13.5.sp,
                        minFontSize = 10.sp
                    )
                }
            }
                }
            }
        }
    }

    if (showGoalDialog) {
        AnnualGoalEditDialog(
            displayYear = formattedYearLabel,
            currentGoal = annualGoalAmount,
            onSaveGoal = { newGoal ->
                AppCustomizeManager.setAnnualIncomeGoal(context, yearStr, newGoal)
                showGoalDialog = false
            },
            onDismiss = { showGoalDialog = false }
        )
    }
}

@Composable
private fun AnnualModeChip(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) selectedBg else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            AutoFitSingleLineText(
                text = label,
                color = if (selected) selectedContent else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                maxFontSize = 12.sp,
                minFontSize = 8.5.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LegendDotItem(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}
