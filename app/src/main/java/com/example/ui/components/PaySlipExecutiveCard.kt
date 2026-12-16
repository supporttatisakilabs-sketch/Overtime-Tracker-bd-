package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.EmeraldHeroEndDark
import com.example.ui.theme.EmeraldHeroEndLight
import com.example.ui.theme.EmeraldHeroStartDark
import com.example.ui.theme.EmeraldHeroStartLight
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SlateBorderDark
import com.example.ui.theme.SlateBorderLight
import com.example.ui.theme.SlateCardDark
import com.example.ui.theme.SlateCardLight
import com.example.ui.theme.SlateSubCardDark
import com.example.ui.theme.SlateSubCardLight
import com.example.ui.theme.StatusAlertRedDark
import com.example.ui.theme.StatusAlertRedLight
import com.example.ui.theme.StatusAmberDark
import com.example.ui.theme.StatusAmberLight
import com.example.ui.theme.StatusEmeraldDark
import com.example.ui.theme.StatusEmeraldLight
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils

data class PaySlipSummaryBreakdown(
    val grossEarnings: Double,
    val effectiveAbsentDeduction: Double,
    val totalDeductions: Double,
    val netPayable: Double,
    val totalDutyDays: Int
)

fun computePaySlipBreakdown(summary: MonthlySummaryState): PaySlipSummaryBreakdown {
    val effectiveAbsentDeduction = summary.absentDeduction
        .coerceAtMost(summary.grossSalary.coerceAtLeast(0.0))
        .coerceAtLeast(0.0)
    val totalDeductions = effectiveAbsentDeduction +
        summary.advanceDeduction.coerceAtLeast(0.0) +
        summary.aponBazarDeduction.coerceAtLeast(0.0)
    val grossEarnings = summary.grossSalary.coerceAtLeast(0.0) +
        summary.totalOtAmount.coerceAtLeast(0.0) +
        summary.nightBillTotal.coerceAtLeast(0.0) +
        summary.tiffinBillTotal.coerceAtLeast(0.0) +
        summary.totalPieceAmount.coerceAtLeast(0.0) +
        summary.attendanceBonus.coerceAtLeast(0.0) +
        summary.festivalBonus.coerceAtLeast(0.0)
    val totalDutyDays = summary.regularDutyDays +
        summary.dayShiftDays +
        summary.nightShiftDays +
        summary.holidayDutyDays
    return PaySlipSummaryBreakdown(
        grossEarnings = grossEarnings,
        effectiveAbsentDeduction = effectiveAbsentDeduction,
        totalDeductions = totalDeductions,
        netPayable = summary.totalEstimatedEarnings,
        totalDutyDays = totalDutyDays
    )
}

enum class PaySlipLedgerLineType {
    CUSTOM_TOTAL_SALARY,
    BASIC_SALARY,
    HOUSE_RENT,
    MEDICAL_ALLOWANCE,
    CONVEYANCE_ALLOWANCE,
    FOOD_ALLOWANCE,
    OVERTIME,
    PIECE_RATE,
    NIGHT_BILL,
    TIFFIN_BILL,
    ATTENDANCE_BONUS,
    FESTIVAL_BONUS,
    ABSENT_DEDUCTION,
    ADVANCE_DEDUCTION,
    APON_BAZAR_DEDUCTION
}

data class PaySlipLedgerLine(
    val type: PaySlipLedgerLineType,
    val amount: Double,
    val isMuted: Boolean = false
)

data class PaySlipLedgerModel(
    val earningLines: List<PaySlipLedgerLine>,
    val deductionLines: List<PaySlipLedgerLine>,
    val breakdown: PaySlipSummaryBreakdown
)

fun computePaySlipLedgerModel(summary: MonthlySummaryState): PaySlipLedgerModel {
    val breakdown = computePaySlipBreakdown(summary)
    val earnings = mutableListOf<PaySlipLedgerLine>()

    if (summary.isCustomSalary) {
        val customBase = if (summary.basicSalary > 0.0) summary.basicSalary else summary.grossSalary
        earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.CUSTOM_TOTAL_SALARY, customBase))
    } else {
        earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.BASIC_SALARY, summary.basicSalary))
        if (summary.houseRent > 0.0) {
            earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.HOUSE_RENT, summary.houseRent))
        }
        if (summary.medicalAllowance > 0.0) {
            earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.MEDICAL_ALLOWANCE, summary.medicalAllowance))
        }
        if (summary.conveyanceAllowance > 0.0) {
            earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.CONVEYANCE_ALLOWANCE, summary.conveyanceAllowance))
        }
        if (summary.foodAllowance > 0.0) {
            earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.FOOD_ALLOWANCE, summary.foodAllowance))
        }
    }

    if (summary.totalOtAmount > 0.0 || summary.totalOtHours > 0.0) {
        earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.OVERTIME, summary.totalOtAmount))
    }
    if (summary.totalPieceAmount > 0.0) {
        earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.PIECE_RATE, summary.totalPieceAmount))
    }
    if (summary.nightBillTotal > 0.0) {
        earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.NIGHT_BILL, summary.nightBillTotal))
    }
    if (summary.tiffinBillTotal > 0.0) {
        earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.TIFFIN_BILL, summary.tiffinBillTotal))
    }
    if (summary.attendanceBonus > 0.0 || summary.isBonusCancelledDueToAbsent || summary.isBonusCancelledDueToLeave) {
        earnings.add(
            PaySlipLedgerLine(
                type = PaySlipLedgerLineType.ATTENDANCE_BONUS,
                amount = summary.attendanceBonus,
                isMuted = summary.attendanceBonus <= 0.0
            )
        )
    }
    if (summary.festivalBonus > 0.0) {
        earnings.add(PaySlipLedgerLine(PaySlipLedgerLineType.FESTIVAL_BONUS, summary.festivalBonus))
    }

    val deductions = mutableListOf<PaySlipLedgerLine>()
    if (breakdown.effectiveAbsentDeduction > 0.0 || summary.absentDays > 0) {
        deductions.add(
            PaySlipLedgerLine(
                type = PaySlipLedgerLineType.ABSENT_DEDUCTION,
                amount = breakdown.effectiveAbsentDeduction
            )
        )
    }
    if (summary.advanceDeduction > 0.0) {
        deductions.add(PaySlipLedgerLine(PaySlipLedgerLineType.ADVANCE_DEDUCTION, summary.advanceDeduction))
    }
    if (summary.aponBazarDeduction > 0.0) {
        deductions.add(PaySlipLedgerLine(PaySlipLedgerLineType.APON_BAZAR_DEDUCTION, summary.aponBazarDeduction))
    }

    return PaySlipLedgerModel(
        earningLines = earnings,
        deductionLines = deductions,
        breakdown = breakdown
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaySlipExecutiveCard(
    selectedMonth: String,
    summary: MonthlySummaryState,
    lang: String,
    isBnDigits: Boolean,
    isPastMonth: Boolean,
    onUnlockClick: () -> Unit,
    onLockClick: () -> Unit,
    modifier: Modifier = Modifier,
    ledgerContent: (@Composable ColumnScope.() -> Unit)? = null,
    actionDockContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isDark = isSystemInDarkTheme()

    val cardBg = if (isDark) SlateCardDark else SlateCardLight
    val subCardBg = if (isDark) SlateSubCardDark else SlateSubCardLight
    val borderColor = if (isDark) SlateBorderDark else SlateBorderLight
    val heroBrush = remember(isDark) {
        Brush.horizontalGradient(
            colors = if (isDark) {
                listOf(EmeraldHeroStartDark, EmeraldHeroEndDark)
            } else {
                listOf(EmeraldHeroStartLight, EmeraldHeroEndLight)
            }
        )
    }

    val breakdown = remember(summary) { computePaySlipBreakdown(summary) }
    val defaultCompanyName = stringResource(R.string.default_company_name)
    val displayCompany = summary.companyName.ifBlank { defaultCompanyName }
    val formattedGrade = remember(summary.grade, lang) {
        LanguageManager.formatDisplayGrade(context, summary.grade, lang)
    }
    val designationLine = if (formattedGrade.isNotBlank()) {
        stringResource(R.string.designation_with_grade_fmt, summary.designation, formattedGrade)
    } else {
        stringResource(R.string.designation_colon_fmt, summary.designation)
    }

    Card(
        shape = RoundedCornerShape(spacing.heroRadius),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("payslip_executive_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Deep Emerald Executive Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(heroBrush)
                    .padding(horizontal = spacing.cardPadding, vertical = spacing.cardPadding)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_app_logo),
                                contentDescription = stringResource(R.string.cd_app_logo),
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AutoFitSingleLineText(
                            text = displayCompany,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(18f, 16.5f, 15f),
                            minFontSize = 11.sp,
                            color = Color.White
                        )
                        AutoFitSingleLineText(
                            text = stringResource(R.string.pay_slip_subtitle_fmt, selectedMonth),
                            style = MaterialTheme.typography.bodySmall,
                            maxFontSize = spacing.adaptiveSp(12.5f, 11.5f, 10.5f),
                            minFontSize = 9.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }

                    PaySlipHeaderStatusChip(
                        isPastMonth = isPastMonth,
                        isLocked = summary.isLocked,
                        onUnlockClick = onUnlockClick,
                        onLockClick = onLockClick
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
            ) {
                // 2. Worker Identity Metadata Strip
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = subCardBg,
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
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
                            AutoFitSingleLineText(
                                text = stringResource(R.string.worker_name_colon_fmt, summary.userName),
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 13.5.sp,
                                minFontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = spacing.rowGapSm)
                            )
                            AutoFitSingleLineText(
                                text = designationLine,
                                maxFontSize = 12.5.sp,
                                minFontSize = 9.sp,
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (summary.workerId.isNotBlank()) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.card_id_colon_fmt, summary.workerId),
                                    maxFontSize = 12.sp,
                                    minFontSize = 8.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = spacing.rowGapSm)
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                AutoFitSingleLineText(
                                    text = stringResource(
                                        R.string.payslip_duty_pill_fmt,
                                        LaborLawCalculator.formatNumber(breakdown.totalDutyDays.toDouble(), isBnDigits, 0),
                                        LaborLawCalculator.formatNumber(summary.nightShiftDays.toDouble(), isBnDigits, 0)
                                    ),
                                    maxFontSize = 12.sp,
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }

                // 3. 3-KPI Highlight Strip (Gross Earnings | Total Deductions | Net Payable)
                val earningsColor = if (isDark) StatusEmeraldDark else StatusEmeraldLight
                val deductionColor = if (breakdown.totalDeductions > 0.0) {
                    if (isDark) StatusAlertRedDark else StatusAlertRedLight
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                val deductionFormatted = if (breakdown.totalDeductions > 0.0) {
                    "- ${LaborLawCalculator.formatCurrency(breakdown.totalDeductions, isBnDigits)}"
                } else {
                    LaborLawCalculator.formatCurrency(0.0, isBnDigits)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaySlipKpiTile(
                        label = stringResource(R.string.pdf_kpi_total_earnings),
                        value = LaborLawCalculator.formatCurrency(breakdown.grossEarnings, isBnDigits),
                        valueColor = earningsColor,
                        containerColor = subCardBg,
                        borderColor = borderColor,
                        isHighlighted = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("payslip_kpi_earnings")
                    )
                    PaySlipKpiTile(
                        label = stringResource(R.string.pdf_kpi_total_deductions),
                        value = deductionFormatted,
                        valueColor = deductionColor,
                        containerColor = subCardBg,
                        borderColor = borderColor,
                        isHighlighted = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("payslip_kpi_deductions")
                    )
                    PaySlipKpiTile(
                        label = stringResource(R.string.pdf_kpi_net_payable),
                        value = LaborLawCalculator.formatCurrency(breakdown.netPayable, isBnDigits),
                        valueColor = SuccessGreen,
                        containerColor = SuccessGreen.copy(alpha = if (isDark) 0.16f else 0.11f),
                        borderColor = SuccessGreen,
                        isHighlighted = true,
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("payslip_kpi_net_payable")
                    )
                }

                // 4. Attendance & Bonus Quick Status Pills
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (summary.totalOtHours > 0.0) {
                        PaySlipQuickStatusChip(
                            icon = Icons.Default.Schedule,
                            label = stringResource(
                                R.string.payslip_ot_pill_fmt,
                                LaborLawCalculator.formatNumber(summary.totalOtHours, isBnDigits)
                            ),
                            containerColor = NightBlue.copy(alpha = if (isDark) 0.18f else 0.10f),
                            contentColor = NightBlue
                        )
                    }

                    PaySlipQuickStatusChip(
                        icon = Icons.Default.WorkOutline,
                        label = stringResource(
                            R.string.payslip_leave_absent_pill_fmt,
                            LaborLawCalculator.formatNumber(summary.leaveDays.toDouble(), isBnDigits, 0),
                            LaborLawCalculator.formatNumber(summary.absentDays.toDouble(), isBnDigits, 0)
                        ),
                        containerColor = subCardBg,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f))
                    )

                    if (summary.attendanceBonus > 0.0) {
                        PaySlipQuickStatusChip(
                            icon = Icons.Default.CheckCircle,
                            label = stringResource(R.string.payslip_bonus_pill_active),
                            containerColor = SuccessGreen.copy(alpha = if (isDark) 0.18f else 0.11f),
                            contentColor = SuccessGreen
                        )
                    } else if (summary.isBonusCancelledDueToAbsent || summary.isBonusCancelledDueToLeave) {
                        val amberTint = if (isDark) StatusAmberDark else StatusAmberLight
                        PaySlipQuickStatusChip(
                            icon = Icons.Default.Cancel,
                            label = stringResource(R.string.payslip_bonus_pill_cancelled),
                            containerColor = amberTint.copy(alpha = if (isDark) 0.18f else 0.11f),
                            contentColor = amberTint
                        )
                    }

                    if (summary.festivalBonus > 0.0) {
                        PaySlipQuickStatusChip(
                            icon = Icons.Default.CardGiftcard,
                            label = "${stringResource(R.string.pdf_festival_bonus_row)}: +${LaborLawCalculator.formatCurrency(summary.festivalBonus, isBnDigits)}",
                            containerColor = SuccessGreen.copy(alpha = if (isDark) 0.18f else 0.11f),
                            contentColor = SuccessGreen
                        )
                    }
                }

                // Phase 2: Expandable Earnings & Deductions Ledger
                HorizontalDivider(color = borderColor.copy(alpha = 0.75f))
                if (ledgerContent != null) {
                    ledgerContent()
                } else {
                    PaySlipExpandableLedger(
                        selectedMonth = selectedMonth,
                        summary = summary,
                        isBnDigits = isBnDigits,
                        isDark = isDark,
                        subCardBg = subCardBg,
                        borderColor = borderColor
                    )
                }

                // Phase 3 Hook: Unified Action Dock (PDF, Share Text, Share Card, Info Toggle)
                if (actionDockContent != null) {
                    HorizontalDivider(color = borderColor.copy(alpha = 0.75f))
                    actionDockContent()
                }
            }
        }
    }
}

@Composable
private fun PaySlipExpandableLedger(
    selectedMonth: String,
    summary: MonthlySummaryState,
    isBnDigits: Boolean,
    isDark: Boolean,
    subCardBg: Color,
    borderColor: Color
) {
    var expandedLedger by rememberSaveable(selectedMonth) { mutableStateOf(false) }
    val ledgerModel = remember(summary) { computePaySlipLedgerModel(summary) }
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val earningsHeaderColor = if (isDark) StatusEmeraldDark else StatusEmeraldLight
    val deductionColor = if (isDark) StatusAlertRedDark else StatusAlertRedLight

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(spacing.subCardRadius),
            color = if (expandedLedger) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.25f else 0.35f)
            } else {
                subCardBg
            },
            border = BorderStroke(1.dp, borderColor.copy(alpha = 0.85f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(spacing.subCardRadius))
                .clickable { expandedLedger = !expandedLedger }
                .testTag("payslip_ledger_toggle_row")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.subCardPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    AutoFitSingleLineText(
                        text = stringResource(
                            if (expandedLedger) R.string.payslip_ledger_toggle_hide
                            else R.string.payslip_ledger_toggle_show
                        ),
                        maxFontSize = 13.5.sp,
                        minFontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (expandedLedger) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = expandedLedger,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
        ) {
            Surface(
                shape = RoundedCornerShape(spacing.subCardRadius),
                color = subCardBg,
                border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payslip_ledger_content")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.subCardPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AutoFitSingleLineText(
                        text = stringResource(R.string.payslip_ledger_earnings_header),
                        maxFontSize = 12.5.sp,
                        minFontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = earningsHeaderColor
                    )

                    ledgerModel.earningLines.forEachIndexed { idx, line ->
                        val label = resolveLedgerLineLabel(line.type, summary, isBnDigits)
                        val rowTint = if (idx % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                        } else {
                            Color.Transparent
                        }
                        PaySlipLedgerItemRow(
                            label = label,
                            formattedValue = LaborLawCalculator.formatCurrency(line.amount, isBnDigits),
                            valueColor = if (line.isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            rowBackground = rowTint
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = borderColor.copy(alpha = 0.7f)
                    )

                    AutoFitSingleLineText(
                        text = stringResource(R.string.payslip_ledger_deductions_header),
                        maxFontSize = 12.5.sp,
                        minFontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = deductionColor
                    )

                    if (ledgerModel.deductionLines.isEmpty()) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.payslip_ledger_no_deductions),
                            maxFontSize = 12.sp,
                            minFontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    } else {
                        ledgerModel.deductionLines.forEachIndexed { idx, line ->
                            val label = resolveLedgerLineLabel(line.type, summary, isBnDigits)
                            val rowTint = if (idx % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                            } else {
                                Color.Transparent
                            }
                            PaySlipLedgerItemRow(
                                label = label,
                                formattedValue = "- ${LaborLawCalculator.formatCurrency(line.amount, isBnDigits)}",
                                valueColor = deductionColor,
                                rowBackground = rowTint
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = borderColor.copy(alpha = 0.85f)
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SuccessGreen.copy(alpha = if (isDark) 0.16f else 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AutoFitSingleLineText(
                                text = stringResource(R.string.payslip_ledger_net_summary_row),
                                maxFontSize = 12.5.sp,
                                minFontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            AutoFitSingleLineText(
                                text = LaborLawCalculator.formatCurrency(ledgerModel.breakdown.netPayable, isBnDigits),
                                maxFontSize = 14.sp,
                                minFontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SuccessGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun resolveLedgerLineLabel(
    type: PaySlipLedgerLineType,
    summary: MonthlySummaryState,
    isBnDigits: Boolean
): String {
    return when (type) {
        PaySlipLedgerLineType.CUSTOM_TOTAL_SALARY -> stringResource(R.string.pdf_total_salary_row)
        PaySlipLedgerLineType.BASIC_SALARY -> stringResource(R.string.pdf_basic_salary_row)
        PaySlipLedgerLineType.HOUSE_RENT -> stringResource(R.string.pdf_house_rent_row)
        PaySlipLedgerLineType.MEDICAL_ALLOWANCE -> stringResource(R.string.pdf_medical_allowance_row)
        PaySlipLedgerLineType.CONVEYANCE_ALLOWANCE -> stringResource(R.string.pdf_conveyance_allowance_row)
        PaySlipLedgerLineType.FOOD_ALLOWANCE -> stringResource(R.string.pdf_food_allowance_row)
        PaySlipLedgerLineType.OVERTIME -> stringResource(
            R.string.payslip_ledger_ot_fmt,
            LaborLawCalculator.formatNumber(summary.totalOtHours, isBnDigits),
            LaborLawCalculator.formatCurrency(summary.hourlyOtRate, isBnDigits)
        )
        PaySlipLedgerLineType.PIECE_RATE -> stringResource(R.string.payslip_ledger_piece_rate_row)
        PaySlipLedgerLineType.NIGHT_BILL -> stringResource(
            R.string.payslip_ledger_night_fmt,
            LaborLawCalculator.formatNumber(summary.nightBillCount.toDouble(), isBnDigits, 0),
            LaborLawCalculator.formatCurrency(summary.effectiveNightRate, isBnDigits)
        )
        PaySlipLedgerLineType.TIFFIN_BILL -> stringResource(
            R.string.payslip_ledger_tiffin_fmt,
            LaborLawCalculator.formatNumber(summary.tiffinBillCount.toDouble(), isBnDigits, 0),
            LaborLawCalculator.formatCurrency(summary.effectiveTiffinRate, isBnDigits)
        )
        PaySlipLedgerLineType.ATTENDANCE_BONUS -> when {
            summary.attendanceBonus > 0.0 && summary.absentDays > 0 ->
                stringResource(R.string.pdf_attendance_bonus_allowed_fmt, summary.absentDays)
            summary.attendanceBonus > 0.0 ->
                stringResource(R.string.pdf_attendance_bonus_regular)
            summary.isBonusCancelledDueToAbsent && summary.isBonusCancelledDueToLeave ->
                stringResource(R.string.pdf_attendance_bonus_cancelled_both)
            summary.isBonusCancelledDueToLeave ->
                stringResource(R.string.pdf_attendance_bonus_cancelled_leave_fmt, summary.leaveDays)
            summary.isBonusCancelledDueToAbsent ->
                stringResource(R.string.pdf_attendance_bonus_cancelled_absent_fmt, summary.absentDays)
            else -> stringResource(R.string.pdf_attendance_bonus_row)
        }
        PaySlipLedgerLineType.FESTIVAL_BONUS -> stringResource(R.string.pdf_festival_bonus_row)
        PaySlipLedgerLineType.ABSENT_DEDUCTION -> stringResource(
            R.string.payslip_ledger_absent_fmt,
            LaborLawCalculator.formatNumber(summary.absentDays.toDouble(), isBnDigits, 0),
            LaborLawCalculator.formatCurrency(summary.dailyAbsentRate, isBnDigits)
        )
        PaySlipLedgerLineType.ADVANCE_DEDUCTION -> stringResource(R.string.pdf_advance_deduction_row)
        PaySlipLedgerLineType.APON_BAZAR_DEDUCTION -> stringResource(R.string.pdf_apon_bazar_deduction_row)
    }
}

@Composable
private fun PaySlipLedgerItemRow(
    label: String,
    formattedValue: String,
    valueColor: Color,
    rowBackground: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(rowBackground)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AutoFitSingleLineText(
            text = label,
            maxFontSize = 12.sp,
            minFontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        AutoFitSingleLineText(
            text = formattedValue,
            maxFontSize = 12.5.sp,
            minFontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun PaySlipHeaderStatusChip(
    isPastMonth: Boolean,
    isLocked: Boolean,
    onUnlockClick: () -> Unit,
    onLockClick: () -> Unit
) {
    val isInteractive = isPastMonth
    val containerColor = when {
        isPastMonth && isLocked -> Color(0xFFF59E0B).copy(alpha = 0.24f)
        isPastMonth && !isLocked -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.18f)
    }
    val borderColor = when {
        isPastMonth && isLocked -> Color(0xFFFCD34D).copy(alpha = 0.7f)
        else -> Color.White.copy(alpha = 0.42f)
    }
    val icon = when {
        isPastMonth && isLocked -> Icons.Default.Lock
        isPastMonth && !isLocked -> Icons.Default.LockOpen
        else -> Icons.Default.Verified
    }
    val label = when {
        isPastMonth && isLocked -> stringResource(R.string.locked)
        isPastMonth && !isLocked -> stringResource(R.string.payslip_header_badge_unlocked)
        else -> stringResource(R.string.payslip_header_badge_active)
    }

    val baseModifier = if (isInteractive) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(
                onClickLabel = stringResource(R.string.payslip_cd_lock_status),
                onClick = { if (isLocked) onUnlockClick() else onLockClick() }
            )
            .testTag("payslip_lock_status_chip")
    } else {
        Modifier.testTag("payslip_lock_status_chip")
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = baseModifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.payslip_cd_lock_status),
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 11.sp,
                minFontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun PaySlipKpiTile(
    label: String,
    value: String,
    valueColor: Color,
    containerColor: Color,
    borderColor: Color,
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (isHighlighted) 1.5.dp else 1.dp, borderColor),
        modifier = modifier.heightIn(min = 66.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 10.5.sp,
                minFontSize = 8.sp,
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                color = if (isHighlighted) valueColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            AutoFitSingleLineText(
                text = value,
                maxFontSize = if (isHighlighted) 15.5.sp else 13.5.sp,
                minFontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PaySlipQuickStatusChip(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke? = null
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = border
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 11.sp,
                minFontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

@Composable
fun PaySlipActionDock(
    isGeneratingPdf: Boolean,
    isPreparingPdfAd: Boolean,
    onDownloadPdfClick: () -> Unit,
    onShareSlipClick: () -> Unit,
    onOpenShareCard: () -> Unit,
    debugAdDiagnostic: String? = null,
    onOpenAdInspector: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var showPdfNote by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("payslip_action_dock"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Primary Action Row: Download PDF + Compact Info Toggle (48dp target)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onDownloadPdfClick,
                enabled = !isGeneratingPdf && !isPreparingPdfAd,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(spacing.subCardRadius),
                contentPadding = spacing.compactButtonContentPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = spacing.minTouchTarget)
                    .testTag("download_pdf_button")
            ) {
                if (isGeneratingPdf) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(spacing.iconMd),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(spacing.iconMd)
                    )
                }
                Spacer(modifier = Modifier.width(spacing.rowGapSm))
                AutoFitSingleLineText(
                    text = stringResource(R.string.download_pdf),
                    fontWeight = FontWeight.Bold,
                    maxFontSize = spacing.adaptiveSp(14.5f, 13.5f, 12.5f),
                    minFontSize = 10.sp
                )
            }

            Surface(
                shape = RoundedCornerShape(spacing.subCardRadius),
                color = if (showPdfNote) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (showPdfNote) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    }
                )
            ) {
                IconButton(
                    onClick = { showPdfNote = !showPdfNote },
                    modifier = Modifier.testTag("payslip_pdf_info_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = stringResource(R.string.payslip_cd_pdf_info),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Compact Expandable PDF Note
        AnimatedVisibility(
            visible = showPdfNote,
            enter = expandVertically(animationSpec = tween(200)) + fadeIn(animationSpec = tween(160)),
            exit = shrinkVertically(animationSpec = tween(160)) + fadeOut(animationSpec = tween(120))
        ) {
            Surface(
                shape = RoundedCornerShape(spacing.subCardRadius),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payslip_pdf_info_note")
            ) {
                Row(
                    modifier = Modifier.padding(spacing.subCardPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.pdf_info_note),
                        fontSize = spacing.adaptiveSp(12f, 11f, 10.5f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = spacing.adaptiveSp(16.5f, 15f, 14f)
                    )
                }
            }
        }

        // Secondary Action Row: Text Share + Visual Share Card
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onShareSlipClick,
                shape = RoundedCornerShape(spacing.subCardRadius),
                contentPadding = spacing.compactButtonContentPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = spacing.minTouchTarget)
                    .testTag("share_slip_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                AutoFitSingleLineText(
                    text = stringResource(R.string.share_pay_slip),
                    maxFontSize = spacing.adaptiveSp(13.5f, 12.5f, 11.5f),
                    minFontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            FilledTonalButton(
                onClick = onOpenShareCard,
                shape = RoundedCornerShape(spacing.subCardRadius),
                contentPadding = spacing.compactButtonContentPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = spacing.minTouchTarget)
                    .testTag("share_summary_card_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Image,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                AutoFitSingleLineText(
                    text = stringResource(R.string.share_summary_card_btn),
                    fontWeight = FontWeight.SemiBold,
                    maxFontSize = spacing.adaptiveSp(13.5f, 12.5f, 11.5f),
                    minFontSize = 9.sp
                )
            }
        }

        if (BuildConfig.DEBUG) {
            if (debugAdDiagnostic != null) {
                Text(
                    text = debugAdDiagnostic,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debug_ad_diagnostic_text")
                )
            }
            OutlinedButton(
                onClick = onOpenAdInspector,
                shape = RoundedCornerShape(spacing.subCardRadius),
                contentPadding = spacing.compactButtonContentPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.compactButtonHeight)
                    .testTag("debug_ad_inspector_button")
            ) {
                Icon(
                    imageVector = Icons.Default.BugReport,
                    contentDescription = null,
                    modifier = Modifier.size(spacing.iconSm)
                )
                Spacer(modifier = Modifier.width(spacing.rowGapSm))
                AutoFitSingleLineText(
                    text = stringResource(R.string.debug_open_ad_inspector),
                    maxFontSize = spacing.adaptiveSp(13f, 12f, 11f),
                    minFontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun PaySlipSectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        AutoFitSingleLineText(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxFontSize = 13.sp,
            minFontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    }
}
