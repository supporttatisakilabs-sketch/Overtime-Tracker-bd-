package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.UserProfile
import com.example.ui.screens.InfoHubPalette
import com.example.ui.screens.InfoSectionHeader
import com.example.ui.screens.ProfessionalDatePickerField
import com.example.ui.screens.SummaryCopyShareRow
import com.example.ui.screens.copySummaryToClipboard
import com.example.ui.screens.shareSummaryText
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.AppSpacing
import com.example.util.AppToastManager
import com.example.util.IncrementCalculationResult
import com.example.util.IncrementCalculator
import com.example.util.LaborLawCalculator
import com.example.util.MaternityBenefitCalculator
import com.example.util.MaternityBenefitResult
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnualIncrementCalculatorCard(
    profile: UserProfile,
    summary: MonthlySummaryState,
    isBengali: Boolean,
    spacing: AppSpacing,
    palette: InfoHubPalette,
    onApplyToCurrentMonth: (newBasicSalary: Double, newCustomOtRate: Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val initialBasic = remember(summary.basicSalary, profile.basicSalary) {
        (summary.basicSalary.takeIf { it > 0.0 } ?: profile.basicSalary.takeIf { it > 0.0 } ?: 11180.0)
    }
    var basicInput by rememberSaveable {
        mutableStateOf(LaborLawCalculator.formatEditableNumber(initialBasic))
    }
    var percentInput by rememberSaveable { mutableStateOf("9") }
    var showApplyConfirmDialog by remember { mutableStateOf(false) }

    val parsedBasic = remember(basicInput) { LaborLawCalculator.parseLocalizedDouble(basicInput, 0.0) }
    val parsedPct = remember(percentInput) { LaborLawCalculator.parseLocalizedDouble(percentInput, 0.0) }

    val result = remember(parsedBasic, parsedPct, profile.isCustomSalary, profile.customOtRate) {
        IncrementCalculator.calculate(
            currentBasicSalary = parsedBasic,
            incrementPercent = parsedPct,
            isCustomSalary = profile.isCustomSalary,
            currentCustomOtRate = profile.customOtRate
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("info_increment_calculator_card"),
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.cardInnerGap)
        ) {
            InfoSectionHeader(
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                title = stringResource(R.string.info_increment_title),
                subtitle = stringResource(R.string.info_increment_subtitle),
                palette = palette,
                spacing = spacing,
                accentColor = palette.brandEmerald
            )

            OutlinedButton(
                onClick = {
                    val currentProfileBasic = summary.basicSalary.takeIf { it > 0.0 } ?: profile.basicSalary
                    if (currentProfileBasic > 0.0) {
                        basicInput = LaborLawCalculator.formatEditableNumber(currentProfileBasic)
                    } else {
                        AppToastManager.showError(context.getString(R.string.info_calc_no_profile_salary))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("info_increment_load_profile_btn"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.border),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.slateAccent),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(spacing.iconSm))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.info_calc_fill_profile_btn),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
            ) {
                OutlinedTextField(
                    value = basicInput,
                    onValueChange = { basicInput = LaborLawCalculator.normalizeNumericInput(it, allowDecimal = true) },
                    label = {
                        Text(
                            stringResource(
                                if (profile.isCustomSalary) R.string.info_increment_current_custom_label
                                else R.string.info_increment_current_basic_label
                            )
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("info_increment_basic_input")
                )
                OutlinedTextField(
                    value = percentInput,
                    onValueChange = { percentInput = LaborLawCalculator.normalizeNumericInput(it, allowDecimal = true) },
                    label = { Text(stringResource(R.string.info_increment_percent_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("info_increment_percent_input")
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val normalizedPct = LaborLawCalculator.toEnglishDigits(percentInput)
                FilterChip(
                    selected = normalizedPct == "5",
                    onClick = { percentInput = "5" },
                    label = { Text(stringResource(R.string.info_increment_preset_5)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("info_increment_chip_5"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.chipBg,
                        selectedLabelColor = palette.brandEmerald
                    )
                )
                FilterChip(
                    selected = normalizedPct == "9",
                    onClick = { percentInput = "9" },
                    label = { Text(stringResource(R.string.info_increment_preset_9)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("info_increment_chip_9"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.chipBg,
                        selectedLabelColor = palette.brandEmerald
                    )
                )
            }

            if (profile.isCustomSalary) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.subCard,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.info_increment_custom_mode_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.slateAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            val emeraldBrush = Brush.linearGradient(listOf(palette.heroStart, palette.heroEnd))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(spacing.subCardRadius),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(emeraldBrush)
                        .padding(spacing.subCardPadding)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Spacer(modifier = Modifier.weight(1.1f))
                            Text(
                                text = stringResource(R.string.info_increment_before_col),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.heroSubtext,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.info_increment_after_col),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.info_increment_diff_col),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA7F3D0),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.95f)
                            )
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                        IncrementComparisonRow(
                            label = stringResource(R.string.info_increment_row_basic),
                            before = LaborLawCalculator.formatCurrency(result.currentBasic, isBengali),
                            after = LaborLawCalculator.formatCurrency(result.newBasic, isBengali),
                            diff = "+${LaborLawCalculator.formatCurrency(result.basicIncrease, isBengali)}",
                            subTextColor = palette.heroSubtext
                        )
                        if (!result.isCustomSalary) {
                            IncrementComparisonRow(
                                label = stringResource(R.string.info_increment_row_rent),
                                before = LaborLawCalculator.formatCurrency(result.currentHouseRent, isBengali),
                                after = LaborLawCalculator.formatCurrency(result.newHouseRent, isBengali),
                                diff = "+${LaborLawCalculator.formatCurrency((result.newHouseRent - result.currentHouseRent).coerceAtLeast(0.0), isBengali)}",
                                subTextColor = palette.heroSubtext
                            )
                            IncrementComparisonRow(
                                label = stringResource(R.string.info_increment_row_gross),
                                before = LaborLawCalculator.formatCurrency(result.currentGross, isBengali),
                                after = LaborLawCalculator.formatCurrency(result.newGross, isBengali),
                                diff = "+${LaborLawCalculator.formatCurrency(result.grossIncrease, isBengali)}",
                                subTextColor = palette.heroSubtext
                            )
                        }
                        if (!result.isCustomSalary || result.currentOtRate > 0.0) {
                            IncrementComparisonRow(
                                label = stringResource(R.string.info_increment_row_ot_rate),
                                before = LaborLawCalculator.formatCurrency(result.currentOtRate, isBengali),
                                after = LaborLawCalculator.formatCurrency(result.newOtRate, isBengali),
                                diff = "+${LaborLawCalculator.formatCurrency(result.otRateIncrease, isBengali)}",
                                subTextColor = palette.heroSubtext
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (result.newBasic > 0.0 && result.incrementPercent > 0.0) {
                        showApplyConfirmDialog = true
                    } else {
                        AppToastManager.showError(context.getString(R.string.enter_valid_amount))
                    }
                },
                enabled = result.newBasic > 0.0,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.brandEmerald,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("info_increment_apply_btn")
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.info_increment_apply_btn),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            SummaryCopyShareRow(
                palette = palette,
                copyTestTag = "info_increment_copy_btn",
                shareTestTag = "info_increment_share_btn",
                onCopyClick = {
                    copySummaryToClipboard(context, "increment", formatIncrementSummary(isBengali, result))
                },
                onShareClick = {
                    shareSummaryText(context, formatIncrementSummary(isBengali, result))
                }
            )
        }
    }

    if (showApplyConfirmDialog) {
        BackHandler { showApplyConfirmDialog = false }
        val currentFormatted = LaborLawCalculator.formatCurrency(result.currentBasic, isBengali)
        val newBasicFormatted = LaborLawCalculator.formatCurrency(result.newBasic, isBengali)
        val newGrossFormatted = LaborLawCalculator.formatCurrency(result.newGross, isBengali)

        AlertDialog(
            onDismissRequest = { showApplyConfirmDialog = false },
            modifier = Modifier.testTag("info_increment_confirm_dialog"),
            title = { Text(stringResource(R.string.info_increment_confirm_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (result.isCustomSalary) {
                        stringResource(
                            R.string.info_increment_confirm_custom_msg_fmt,
                            currentFormatted,
                            newBasicFormatted
                        )
                    } else {
                        stringResource(
                            R.string.info_increment_confirm_msg_fmt,
                            currentFormatted,
                            newBasicFormatted,
                            newGrossFormatted
                        )
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showApplyConfirmDialog = false
                        val newCustomOt = if (profile.isCustomSalary && result.newOtRate > 0.0) {
                            result.newOtRate
                        } else null
                        onApplyToCurrentMonth(result.newBasic, newCustomOt)
                        basicInput = LaborLawCalculator.formatEditableNumber(result.newBasic)
                        AppToastManager.showSuccess(context.getString(R.string.info_increment_applied_toast))
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("info_increment_confirm_apply_btn")
                ) {
                    Text(stringResource(R.string.info_increment_apply_confirm_btn), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showApplyConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun IncrementComparisonRow(
    label: String,
    before: String,
    after: String,
    diff: String,
    subTextColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AutoFitSingleLineText(
            text = label,
            maxFontSize = 12.sp,
            minFontSize = 8.sp,
            color = subTextColor,
            modifier = Modifier.weight(1.1f)
        )
        AutoFitSingleLineText(
            text = before,
            maxFontSize = 12.sp,
            minFontSize = 8.sp,
            color = subTextColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
        AutoFitSingleLineText(
            text = after,
            maxFontSize = 12.5.sp,
            minFontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
        AutoFitSingleLineText(
            text = diff,
            maxFontSize = 11.5.sp,
            minFontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFA7F3D0),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.95f)
        )
    }
}

@Composable
fun MaternityBenefitCalculatorCard(
    profile: UserProfile,
    summary: MonthlySummaryState,
    isBengali: Boolean,
    effectiveLang: String,
    spacing: AppSpacing,
    palette: InfoHubPalette,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val defaultEdd = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_MONTH, 90)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    val defaultGross = remember(summary.grossSalary, profile.basicSalary) {
        summary.grossSalary.takeIf { it > 0.0 }
            ?: if (profile.basicSalary > 0.0) {
                LaborLawCalculator.calculateAutoAllowances(profile.basicSalary).grossSalary
            } else 17000.0
    }

    var eddDate by rememberSaveable { mutableStateOf(defaultEdd) }
    var threeMonthsWagesInput by rememberSaveable {
        mutableStateOf(LaborLawCalculator.formatEditableNumber(defaultGross * 3.0))
    }
    var workedDaysInput by rememberSaveable { mutableStateOf("78") }
    var hasSixMonthsService by rememberSaveable { mutableStateOf(true) }

    val parsedWages = remember(threeMonthsWagesInput) {
        LaborLawCalculator.parseLocalizedDouble(threeMonthsWagesInput, 0.0)
    }
    val parsedWorkedDays = remember(workedDaysInput) {
        LaborLawCalculator.parseLocalizedInt(workedDaysInput, 0).coerceIn(0, 93)
    }

    val result = remember(eddDate, parsedWages, parsedWorkedDays, hasSixMonthsService) {
        MaternityBenefitCalculator.calculate(
            expectedDeliveryDate = eddDate,
            threeMonthsTotalWages = parsedWages,
            threeMonthsActualWorkedDays = parsedWorkedDays,
            hasSixMonthsService = hasSixMonthsService
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("info_maternity_calculator_section"),
        verticalArrangement = Arrangement.spacedBy(spacing.cardInnerGap)
    ) {
        InfoSectionHeader(
            icon = Icons.Filled.ChildCare,
            title = stringResource(R.string.info_maternity_title),
            subtitle = stringResource(R.string.info_maternity_subtitle),
            palette = palette,
            spacing = spacing,
            accentColor = palette.brandEmerald
        )

        Text(
            text = stringResource(R.string.info_maternity_edd_label),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ProfessionalDatePickerField(
            selectedDate = eddDate,
            onDateSelected = { eddDate = it },
            lang = effectiveLang
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
        ) {
            OutlinedTextField(
                value = threeMonthsWagesInput,
                onValueChange = { threeMonthsWagesInput = LaborLawCalculator.normalizeNumericInput(it, allowDecimal = true) },
                label = { Text(stringResource(R.string.info_maternity_3m_wages_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1.3f)
                    .testTag("info_maternity_3m_wages_input")
            )
            OutlinedTextField(
                value = workedDaysInput,
                onValueChange = { raw ->
                    val clean = LaborLawCalculator.normalizeNumericInput(raw, allowDecimal = false)
                    val num = clean.toIntOrNull()
                    workedDaysInput = if (num != null && num > 93) "93" else clean
                },
                label = { Text(stringResource(R.string.info_maternity_3m_days_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("info_maternity_worked_days_input")
            )
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.subCard,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { hasSixMonthsService = !hasSixMonthsService }
                .testTag("info_maternity_6m_toggle")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.info_maternity_6m_service_label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.info_maternity_6m_service_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = hasSixMonthsService,
                    onCheckedChange = { hasSixMonthsService = it }
                )
            }
        }

        if (result == null) {
            Text(
                text = stringResource(R.string.info_maternity_invalid_edd),
                style = MaterialTheme.typography.bodySmall,
                color = palette.statusAlertRed
            )
        } else {
            val startDisplay = if (isBengali) LaborLawCalculator.toBengaliDigits(result.leaveStartDate) else result.leaveStartDate
            val rejoinDisplay = if (isBengali) LaborLawCalculator.toBengaliDigits(result.rejoinDate) else result.rejoinDate

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(spacing.subCardRadius),
                color = palette.subCard,
                border = BorderStroke(
                    1.dp,
                    if (result.isEligibleForPaidBenefit) palette.brandEmerald.copy(alpha = 0.45f)
                    else palette.statusAmber.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.subCardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                    ) {
                        MaternityDateBadge(
                            label = stringResource(R.string.info_maternity_leave_start_label),
                            dateText = startDisplay,
                            tint = palette.brandEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        MaternityDateBadge(
                            label = stringResource(R.string.info_maternity_rejoin_label),
                            dateText = rejoinDisplay,
                            tint = palette.slateAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = palette.border)

                    if (!result.isEligibleForPaidBenefit) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = palette.statusAmber,
                                modifier = Modifier.size(spacing.iconMd)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.info_maternity_ineligible_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.statusAmber
                                )
                                Text(
                                    text = stringResource(R.string.info_maternity_ineligible_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.info_maternity_daily_wage_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = LaborLawCalculator.formatCurrency(result.dailyAverageWage, isBengali),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.info_maternity_total_benefit_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End
                                )
                                Text(
                                    text = LaborLawCalculator.formatCurrency(result.totalBenefitAmount, isBengali),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.statusEmerald,
                                    textAlign = TextAlign.End
                                )
                            }
                        }

                        HorizontalDivider(color = palette.border)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.info_maternity_first_inst_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = LaborLawCalculator.formatCurrency(result.firstInstallmentAmount, isBengali),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = palette.brandEmerald
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.info_maternity_second_inst_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End
                                )
                                Text(
                                    text = LaborLawCalculator.formatCurrency(result.secondInstallmentAmount, isBengali),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = palette.brandEmerald,
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }
            }

            SummaryCopyShareRow(
                palette = palette,
                copyTestTag = "info_maternity_copy_btn",
                shareTestTag = "info_maternity_share_btn",
                onCopyClick = {
                    copySummaryToClipboard(context, "maternity_benefit", formatMaternitySummary(isBengali, result))
                },
                onShareClick = {
                    shareSummaryText(context, formatMaternitySummary(isBengali, result))
                }
            )
        }
    }
}

@Composable
private fun MaternityDateBadge(
    label: String,
    dateText: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.EventAvailable,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(13.dp)
                )
                AutoFitSingleLineText(
                    text = label,
                    maxFontSize = 10.5.sp,
                    minFontSize = 7.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = dateText,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = tint
            )
        }
    }
}

fun formatIncrementSummary(
    isBengali: Boolean,
    result: IncrementCalculationResult
): String {
    val pctStr = LaborLawCalculator.formatNumber(result.incrementPercent, isBengali, 1)
    return if (isBengali) {
        buildString {
            appendLine("বার্ষিক ইনক্রিমেন্ট হিসাব ($pctStr%)")
            appendLine("--------------------")
            appendLine("বর্তমান মূল বেতন: ${LaborLawCalculator.formatCurrency(result.currentBasic, true)}")
            appendLine("নতুন মূল বেতন: ${LaborLawCalculator.formatCurrency(result.newBasic, true)}")
            if (!result.isCustomSalary) {
                appendLine("বর্তমান গ্রস: ${LaborLawCalculator.formatCurrency(result.currentGross, true)}")
                appendLine("নতুন গ্রস বেতন: ${LaborLawCalculator.formatCurrency(result.newGross, true)}")
            }
            append("নতুন ওটি রেট/ঘণ্টা: ${LaborLawCalculator.formatCurrency(result.newOtRate, true)}")
        }
    } else {
        buildString {
            appendLine("Annual Increment Summary ($pctStr%)")
            appendLine("--------------------")
            appendLine("Current Basic: ${LaborLawCalculator.formatCurrency(result.currentBasic, false)}")
            appendLine("New Basic: ${LaborLawCalculator.formatCurrency(result.newBasic, false)}")
            if (!result.isCustomSalary) {
                appendLine("Current Gross: ${LaborLawCalculator.formatCurrency(result.currentGross, false)}")
                appendLine("New Gross: ${LaborLawCalculator.formatCurrency(result.newGross, false)}")
            }
            append("New OT Rate/hr: ${LaborLawCalculator.formatCurrency(result.newOtRate, false)}")
        }
    }
}

fun formatMaternitySummary(
    isBengali: Boolean,
    result: MaternityBenefitResult
): String {
    val startDate = if (isBengali) LaborLawCalculator.toBengaliDigits(result.leaveStartDate) else result.leaveStartDate
    val edd = if (isBengali) LaborLawCalculator.toBengaliDigits(result.expectedDeliveryDate) else result.expectedDeliveryDate
    val rejoinDate = if (isBengali) LaborLawCalculator.toBengaliDigits(result.rejoinDate) else result.rejoinDate
    return if (isBengali) {
        buildString {
            appendLine("মাতৃত্বকালীন সুবিধা হিসাব (ধারা ৪৫–৫০)")
            appendLine("--------------------")
            appendLine("ছুটি শুরু: $startDate")
            appendLine("সম্ভাব্য প্রসব (EDD): $edd")
            appendLine("কাজে যোগদান: $rejoinDate")
            if (result.isEligibleForPaidBenefit) {
                appendLine("দৈনিক গড় মজুরি: ${LaborLawCalculator.formatCurrency(result.dailyAverageWage, true)}")
                appendLine("১ম কিস্তি (৫৬ দিন): ${LaborLawCalculator.formatCurrency(result.firstInstallmentAmount, true)}")
                appendLine("২য় কিস্তি (৫৬ দিন): ${LaborLawCalculator.formatCurrency(result.secondInstallmentAmount, true)}")
                append("মোট ভাতা (১১২ দিন): ${LaborLawCalculator.formatCurrency(result.totalBenefitAmount, true)}")
            } else {
                append("যোগ্যতা: ৬ মাসের কম চাকরি — ১৬ সপ্তাহ অবৈতনিক ছুটি প্রাপ্য")
            }
        }
    } else {
        buildString {
            appendLine("Maternity Benefit Summary (Sec 45–50)")
            appendLine("--------------------")
            appendLine("Leave Starts: $startDate")
            appendLine("Expected Delivery (EDD): $edd")
            appendLine("Rejoin Date: $rejoinDate")
            if (result.isEligibleForPaidBenefit) {
                appendLine("Daily Avg Wage: ${LaborLawCalculator.formatCurrency(result.dailyAverageWage, false)}")
                appendLine("1st Installment (56d): ${LaborLawCalculator.formatCurrency(result.firstInstallmentAmount, false)}")
                appendLine("2nd Installment (56d): ${LaborLawCalculator.formatCurrency(result.secondInstallmentAmount, false)}")
                append("Total Paid Benefit (112d): ${LaborLawCalculator.formatCurrency(result.totalBenefitAmount, false)}")
            } else {
                append("Eligibility: Under 6 months service — 16 weeks unpaid protected leave")
            }
        }
    }
}
