package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.PersonalExpenseRecord
import com.example.ui.screens.ProfessionalDatePickerField
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningOrange
import com.example.util.AnnualLeaveBalanceSummary
import com.example.util.BdHolidayEntry
import com.example.util.BdHolidayType
import com.example.util.CloudSyncDiagnostics
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.LeaveBalanceAndHolidayCalculator
import com.example.util.LeaveCategory
import com.example.util.MaskCardState
import com.example.util.MaskRevealController
import com.example.util.MaskedCardKey
import com.example.util.PaydayCountdownResult
import com.example.util.PaydayDisplayMode
import com.example.util.ResponsiveUtils

enum class PersonalExpenseCategoryOption(
    val code: String,
    @param:StringRes val labelRes: Int
) {
    HOME_REMITTANCE("HOME_REMITTANCE", R.string.expense_cat_remittance),
    HOUSE_RENT("HOUSE_RENT", R.string.expense_cat_rent),
    FOOD_MESS("FOOD_MESS", R.string.expense_cat_food),
    SAVINGS("SAVINGS", R.string.expense_cat_savings),
    OTHER("OTHER", R.string.expense_cat_other);

    companion object {
        fun fromCode(code: String): PersonalExpenseCategoryOption {
            val normalized = CloudSyncDiagnostics.sanitizePersonalExpenseCategory(code)
            return entries.firstOrNull { it.code == normalized } ?: OTHER
        }
    }
}

@StringRes
fun leaveCategoryLabelRes(code: String): Int {
    return when (LeaveCategory.fromCode(code)) {
        LeaveCategory.CASUAL -> R.string.leave_casual_label
        LeaveCategory.SICK -> R.string.leave_sick_label
        LeaveCategory.EARNED -> R.string.leave_earned_label
        LeaveCategory.MATERNITY -> R.string.leave_maternity_label
        LeaveCategory.UNSPECIFIED -> R.string.leave_category_optional_legacy
    }
}

@Composable
fun PaydayCountdownStrip(
    countdown: PaydayCountdownResult,
    effectiveLang: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBnDigits = LanguageManager.isBengaliDigits(effectiveLang)
    val spacing = ResponsiveUtils.rememberAppSpacing()

    val titleText = if (countdown.isCustomDay) {
        val dayStr = LaborLawCalculator.formatNumber(countdown.effectiveDayOfMonth.toDouble(), isBnDigits, 0)
        stringResource(R.string.payday_strip_title_custom_fmt, dayStr)
    } else {
        stringResource(R.string.payday_strip_title_sec123)
    }

    val formattedTargetDate = remember(countdown.targetPayDate, isBnDigits) {
        if (isBnDigits) LaborLawCalculator.toBengaliDigits(countdown.targetPayDate) else countdown.targetPayDate
    }

    val statusText = if (countdown.isPaydayToday) {
        stringResource(R.string.payday_countdown_today)
    } else {
        val daysStr = LaborLawCalculator.formatNumber(countdown.workingDaysRemaining.toDouble(), isBnDigits, 0)
        stringResource(R.string.payday_countdown_days_fmt, daysStr, formattedTargetDate)
    }

    val wageMonthLabel = remember(countdown.targetWageYearMonth, effectiveLang) {
        LanguageManager.formatYearMonth(countdown.targetWageYearMonth, effectiveLang)
    }

    Surface(
        shape = RoundedCornerShape(spacing.cardRadius),
        color = if (countdown.isPaydayToday) {
            SuccessGreen.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (countdown.isPaydayToday) {
                SuccessGreen.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(spacing.cardRadius))
            .clickable(onClick = onClick)
            .testTag("payday_countdown_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.cardPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = titleText,
                    tint = if (countdown.isPaydayToday) SuccessGreen else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(spacing.iconMd)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AutoFitSingleLineText(
                        text = titleText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = spacing.adaptiveSp(13f, 11.5f, 10.5f),
                        minFontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AutoFitSingleLineText(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        maxFontSize = spacing.adaptiveSp(12.5f, 11f, 10f),
                        minFontSize = 8.5.sp,
                        color = if (countdown.isPaydayToday) SuccessGreen else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(spacing.badgeRadius),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AutoFitSingleLineText(
                        text = stringResource(R.string.payday_for_month_fmt, wageMonthLabel),
                        style = MaterialTheme.typography.labelSmall,
                        maxFontSize = 10.5.sp,
                        minFontSize = 8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.cd_edit),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PaydayPickerDialog(
    currentCustomDay: Int,
    currentDisplayMode: PaydayDisplayMode = PaydayDisplayMode.PAYDAY_WINDOW_ONLY,
    onDismiss: () -> Unit,
    onSaveDay: (Int) -> Unit = {},
    onSaveSettings: ((Int, PaydayDisplayMode) -> Unit)? = null
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var useCustom by remember(currentCustomDay) { mutableStateOf(currentCustomDay in 1..31) }
    var customDayText by remember(currentCustomDay) {
        mutableStateOf(if (currentCustomDay in 1..31) currentCustomDay.toString() else "10")
    }
    var selectedMode by remember(currentDisplayMode) { mutableStateOf(currentDisplayMode) }
    var showError by remember { mutableStateOf(false) }

    BackHandler { onDismiss() }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("payday_picker_dialog"),
        shape = RoundedCornerShape(spacing.heroRadius),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                AutoFitSingleLineText(
                    text = stringResource(R.string.payday_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxFontSize = 17.sp,
                    minFontSize = 12.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.payday_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = stringResource(R.string.payday_schedule_section),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = if (!useCustom) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(spacing.subCardRadius))
                        .clickable(role = Role.RadioButton) {
                            useCustom = false
                            showError = false
                        }
                        .testTag("payday_option_statutory")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = !useCustom,
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.payday_option_statutory),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (!useCustom) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = if (useCustom) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(spacing.subCardRadius))
                        .clickable(role = Role.RadioButton) { useCustom = true }
                        .testTag("payday_option_custom")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = useCustom,
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.payday_option_custom),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (useCustom) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }

                if (useCustom) {
                    OutlinedTextField(
                        value = customDayText,
                        onValueChange = {
                            customDayText = LaborLawCalculator.normalizeNumericInput(it, allowDecimal = false).take(2)
                            showError = false
                        },
                        label = { Text(stringResource(R.string.payday_custom_day_label)) },
                        singleLine = true,
                        isError = showError,
                        supportingText = if (showError) {
                            { Text(stringResource(R.string.payday_custom_day_error)) }
                        } else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payday_custom_day_input")
                    )
                }

                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                Text(
                    text = stringResource(R.string.payday_display_mode_section),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                PaydayDisplayModeOptionCard(
                    title = stringResource(R.string.payday_mode_window_title),
                    subtitle = stringResource(R.string.payday_mode_window_desc),
                    badgeText = stringResource(R.string.app_customize_default_badge),
                    selected = selectedMode == PaydayDisplayMode.PAYDAY_WINDOW_ONLY,
                    onClick = { selectedMode = PaydayDisplayMode.PAYDAY_WINDOW_ONLY },
                    modifier = Modifier.testTag("payday_mode_window_only")
                )

                PaydayDisplayModeOptionCard(
                    title = stringResource(R.string.payday_mode_full_title),
                    subtitle = stringResource(R.string.payday_mode_full_desc),
                    badgeText = null,
                    selected = selectedMode == PaydayDisplayMode.FULL_MONTH,
                    onClick = { selectedMode = PaydayDisplayMode.FULL_MONTH },
                    modifier = Modifier.testTag("payday_mode_full_month")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolvedDay = if (!useCustom) 0 else LaborLawCalculator.parseLocalizedDouble(customDayText).toInt()
                    if (!useCustom || resolvedDay in 1..31) {
                        if (onSaveSettings != null) {
                            onSaveSettings(resolvedDay, selectedMode)
                        } else {
                            onSaveDay(resolvedDay)
                        }
                    } else {
                        showError = true
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("payday_save_btn")
            ) {
                Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun PaydayDisplayModeOptionCard(
    title: String,
    subtitle: String,
    badgeText: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Surface(
        shape = RoundedCornerShape(spacing.subCardRadius),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(spacing.subCardRadius))
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = null
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    lineHeight = 14.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AnnualLeaveBalanceCard(
    balance: AnnualLeaveBalanceSummary,
    isBnDigits: Boolean,
    modifier: Modifier = Modifier,
    maskController: MaskRevealController? = null
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val effectiveMaskController = maskController ?: rememberMaskRevealController()
    val maskStates by effectiveMaskController.states.collectAsStateWithLifecycle()
    val maskState = maskStates[MaskedCardKey.LEAVE_BALANCE] ?: MaskCardState()
    val isRevealed = maskState.isRevealed
    val maskShort = stringResource(R.string.mask_short_placeholder)

    val formattedYear = remember(balance.year, isBnDigits) {
        if (isBnDigits) LaborLawCalculator.toBengaliDigits(balance.year) else balance.year
    }

    Card(
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("annual_leave_balance_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.MedicalServices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    AutoFitSingleLineText(
                        text = stringResource(R.string.leave_balance_card_title_fmt, formattedYear),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = spacing.adaptiveSp(14.5f, 13f, 12f),
                        minFontSize = 10.sp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val earnedRemStr = LaborLawCalculator.formatNumber(balance.earnedRemaining.toDouble(), isBnDigits, 0)
                    Surface(
                        shape = RoundedCornerShape(spacing.badgeRadius),
                        color = if (isRevealed) {
                            SuccessGreen.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.maskedAccessibility(isRevealed)
                    ) {
                        MaskedTextTransition(
                            isRevealed = isRevealed,
                            maskedText = "${stringResource(R.string.leave_earned_label)}: $maskShort",
                            revealedText = "${stringResource(R.string.leave_earned_label)}: $earnedRemStr"
                        ) { text, revealed ->
                            AutoFitSingleLineText(
                                text = text,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = if (revealed) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxFontSize = 11.sp,
                                minFontSize = 8.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    MaskRevealEyeButton(
                        state = maskState,
                        isBnDigits = isBnDigits,
                        onToggle = { effectiveMaskController.onToggle(MaskedCardKey.LEAVE_BALANCE) },
                        testTag = "leave_balance_mask_toggle"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
            ) {
                LeaveQuotaMiniTile(
                    label = stringResource(R.string.leave_casual_label),
                    used = balance.casualUsed,
                    limit = balance.casualLimit,
                    remaining = balance.casualRemaining,
                    accentColor = NightBlue,
                    isBnDigits = isBnDigits,
                    isMasked = !isRevealed,
                    modifier = Modifier.weight(1f)
                )
                LeaveQuotaMiniTile(
                    label = stringResource(R.string.leave_sick_label),
                    used = balance.sickUsed,
                    limit = balance.sickLimit,
                    remaining = balance.sickRemaining,
                    accentColor = WarningOrange,
                    isBnDigits = isBnDigits,
                    isMasked = !isRevealed,
                    modifier = Modifier.weight(1f)
                )
            }

            if (balance.maternityUsed > 0) {
                val matStr = if (isRevealed) {
                    LaborLawCalculator.formatNumber(balance.maternityUsed.toDouble(), isBnDigits, 0)
                } else {
                    maskShort
                }
                Text(
                    text = stringResource(R.string.leave_maternity_days_fmt, matStr),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = if (isRevealed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.maskedAccessibility(isRevealed)
                )
            }

            if (balance.unspecifiedUsed > 0) {
                val unspecStr = if (isRevealed) {
                    LaborLawCalculator.formatNumber(balance.unspecifiedUsed.toDouble(), isBnDigits, 0)
                } else {
                    maskShort
                }
                Text(
                    text = stringResource(R.string.leave_legacy_unspecified_fmt, unspecStr),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.maskedAccessibility(isRevealed)
                )
            }
        }
    }
}

@Composable
private fun LeaveQuotaMiniTile(
    label: String,
    used: Int,
    limit: Int,
    remaining: Int,
    accentColor: Color,
    isBnDigits: Boolean,
    isMasked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val maskShort = stringResource(R.string.mask_short_placeholder)
    val usedStr = if (isMasked) maskShort else LaborLawCalculator.formatNumber(used.toDouble(), isBnDigits, 0)
    val limitStr = if (isMasked) maskShort else LaborLawCalculator.formatNumber(limit.toDouble(), isBnDigits, 0)
    val remStr = if (isMasked) maskShort else LaborLawCalculator.formatNumber(remaining.toDouble(), isBnDigits, 0)
    val progress = when {
        isMasked -> 0f
        limit > 0 -> (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    Surface(
        shape = RoundedCornerShape(spacing.subCardRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(spacing.subCardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AutoFitSingleLineText(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxFontSize = 11.5.sp,
                minFontSize = 8.5.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = when {
                    isMasked -> MaterialTheme.colorScheme.surfaceVariant
                    remaining == 0 -> MaterialTheme.colorScheme.error
                    else -> accentColor
                },
                trackColor = if (isMasked) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    accentColor.copy(alpha = 0.16f)
                }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .maskedAccessibility(!isMasked),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AutoFitSingleLineText(
                    text = stringResource(R.string.leave_used_of_limit_fmt, usedStr, limitStr),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    maxFontSize = 10.5.sp,
                    minFontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AutoFitSingleLineText(
                    text = stringResource(R.string.leave_remaining_days_fmt, remStr),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    maxFontSize = 10.5.sp,
                    minFontSize = 8.sp,
                    color = when {
                        isMasked -> MaterialTheme.colorScheme.onSurfaceVariant
                        remaining == 0 -> MaterialTheme.colorScheme.error
                        else -> accentColor
                    }
                )
            }
        }
    }
}

@Composable
fun PersonalExpenseSummaryCard(
    expenses: List<PersonalExpenseRecord>,
    isBnDigits: Boolean,
    onAddClick: () -> Unit,
    onEditClick: (PersonalExpenseRecord) -> Unit,
    onDeleteClick: (PersonalExpenseRecord) -> Unit,
    modifier: Modifier = Modifier,
    maskController: MaskRevealController? = null
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val effectiveMaskController = maskController ?: rememberMaskRevealController()
    val maskStates by effectiveMaskController.states.collectAsStateWithLifecycle()
    val maskState = maskStates[MaskedCardKey.PERSONAL_EXPENSE] ?: MaskCardState()
    val isRevealed = maskState.isRevealed
    val maskedCurrency = stringResource(R.string.mask_currency_placeholder)

    val expenseBreakdown = remember(expenses) {
        com.example.util.calculation.CalculationEngine.calculatePersonalExpenseBreakdown(expenses)
    }
    val totalAmount = expenseBreakdown.totalAmount
    val remittanceTotal = expenseBreakdown.remittanceTotal
    val savingsTotal = expenseBreakdown.savingsTotal

    Card(
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("personal_expense_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.personal_expense_card_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(14.5f, 13f, 12f),
                            minFontSize = 10.sp
                        )
                        Text(
                            text = stringResource(R.string.personal_expense_card_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    MaskRevealEyeButton(
                        state = maskState,
                        isBnDigits = isBnDigits,
                        onToggle = { effectiveMaskController.onToggle(MaskedCardKey.PERSONAL_EXPENSE) },
                        testTag = "personal_expense_mask_toggle"
                    )
                    FilledTonalAddButton(
                        label = stringResource(R.string.personal_expense_add_btn),
                        onClick = onAddClick
                    )
                }
            }

            // Summary KPI pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
            ) {
                ExpenseKpiPill(
                    label = stringResource(R.string.expense_cat_remittance),
                    revealedValue = LaborLawCalculator.formatCurrency(remittanceTotal, isBnDigits),
                    maskedValue = maskedCurrency,
                    isRevealed = isRevealed,
                    color = NightBlue,
                    modifier = Modifier.weight(1f)
                )
                ExpenseKpiPill(
                    label = stringResource(R.string.expense_cat_savings),
                    revealedValue = LaborLawCalculator.formatCurrency(savingsTotal, isBnDigits),
                    maskedValue = maskedCurrency,
                    isRevealed = isRevealed,
                    color = SuccessGreen,
                    modifier = Modifier.weight(1f)
                )
                ExpenseKpiPill(
                    label = stringResource(R.string.personal_expense_total_fmt, "").replace(":", "").trim(),
                    revealedValue = LaborLawCalculator.formatCurrency(totalAmount, isBnDigits),
                    maskedValue = maskedCurrency,
                    isRevealed = isRevealed,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (expenses.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.personal_expense_empty_month),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(spacing.subCardPadding)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    expenses.take(5).forEach { item ->
                        val catOption = PersonalExpenseCategoryOption.fromCode(item.category)
                        Surface(
                            shape = RoundedCornerShape(spacing.subCardRadius),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(spacing.subCardRadius))
                                .clickable { onEditClick(item) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(catOption.labelRes),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isBnDigits) LaborLawCalculator.toBengaliDigits(item.date) else item.date,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (item.note.isNotBlank()) {
                                        Text(
                                            text = item.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AutoFitSingleLineText(
                                        text = if (isRevealed) {
                                            LaborLawCalculator.formatCurrency(item.amount, isBnDigits)
                                        } else {
                                            maskedCurrency
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            !isRevealed -> MaterialTheme.colorScheme.onSurfaceVariant
                                            catOption == PersonalExpenseCategoryOption.SAVINGS -> SuccessGreen
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        maxFontSize = 13.5.sp,
                                        minFontSize = 10.sp,
                                        modifier = Modifier.maskedAccessibility(isRevealed)
                                    )
                                    IconButton(
                                        onClick = { onDeleteClick(item) },
                                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilledTonalAddButton(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("add_personal_expense_btn")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
            AutoFitSingleLineText(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxFontSize = 12.5.sp,
                minFontSize = 9.5.sp
            )
        }
    }
}

@Composable
private fun ExpenseKpiPill(
    label: String,
    revealedValue: String,
    maskedValue: String,
    isRevealed: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Surface(
        shape = RoundedCornerShape(spacing.subCardRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(spacing.pillCardPadding),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 11.sp,
                minFontSize = 7.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MaskedTextTransition(
                isRevealed = isRevealed,
                maskedText = maskedValue,
                revealedText = revealedValue,
                modifier = Modifier.maskedAccessibility(isRevealed)
            ) { text, revealed ->
                AutoFitSingleLineText(
                    text = text,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    maxFontSize = 13.5.sp,
                    minFontSize = 9.sp,
                    color = if (revealed) color else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PersonalExpenseEntrySheet(
    initialRecord: PersonalExpenseRecord?,
    defaultDate: String,
    effectiveLang: String,
    onDismiss: () -> Unit,
    onSave: (id: Long, category: String, date: String, amount: Double, note: String) -> Unit
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var selectedCategory by remember(initialRecord) {
        mutableStateOf(
            initialRecord?.let { PersonalExpenseCategoryOption.fromCode(it.category).code }
                ?: PersonalExpenseCategoryOption.HOME_REMITTANCE.code
        )
    }
    var date by remember(initialRecord, defaultDate) {
        mutableStateOf(initialRecord?.date?.ifBlank { defaultDate } ?: defaultDate)
    }
    var amountText by remember(initialRecord) {
        mutableStateOf(
            if (initialRecord != null && initialRecord.amount > 0.0) {
                LaborLawCalculator.formatEditableNumber(initialRecord.amount)
            } else {
                ""
            }
        )
    }
    var noteText by remember(initialRecord) { mutableStateOf(initialRecord?.note ?: "") }
    var amountError by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hideKeyboard = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    BackHandler {
        hideKeyboard()
        onDismiss()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { hideKeyboard() }
            )
            .testTag("personal_expense_sheet"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.sheetHeaderH, vertical = spacing.sheetHeaderV),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (selectedCategory == "SAVINGS") Icons.Default.Savings else Icons.Default.Payments,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(spacing.iconLg)
                        )
                        Spacer(modifier = Modifier.width(spacing.rowGapMd))
                        AutoFitSingleLineText(
                            text = stringResource(
                                if (initialRecord != null && initialRecord.id > 0L) {
                                    R.string.personal_expense_sheet_edit_title
                                } else {
                                    R.string.personal_expense_sheet_add_title
                                }
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(17f, 15f, 14f),
                            minFontSize = 11.sp
                        )
                    }
                    IconButton(
                        onClick = {
                            hideKeyboard()
                            onDismiss()
                        },
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cancel)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.sheetBodyH, vertical = spacing.sheetBodyV),
                verticalArrangement = Arrangement.spacedBy(spacing.sheetBodyGap)
            ) {
                Text(
                    text = stringResource(R.string.personal_expense_category_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm),
                    verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                ) {
                    PersonalExpenseCategoryOption.entries.forEach { option ->
                        val isSelected = selectedCategory == option.code
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                hideKeyboard()
                                selectedCategory = option.code
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = stringResource(option.labelRes),
                                    maxFontSize = 12.sp,
                                    minFontSize = 9.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("expense_cat_${option.code.lowercase()}")
                        )
                    }
                }

                ProfessionalDatePickerField(
                    selectedDate = date,
                    onDateSelected = { date = it },
                    lang = effectiveLang
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = LaborLawCalculator.normalizeNumericInput(it, allowDecimal = true)
                        amountError = false
                    },
                    label = { Text(stringResource(R.string.amount_currency_label)) },
                    placeholder = { Text("0") },
                    singleLine = true,
                    isError = amountError,
                    supportingText = if (amountError) {
                        { Text(stringResource(R.string.enter_valid_amount)) }
                    } else null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personal_expense_amount_input")
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(stringResource(R.string.note_optional_label)) },
                    placeholder = { Text(stringResource(R.string.personal_expense_note_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { hideKeyboard() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personal_expense_note_input")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.sheetFooterH, vertical = spacing.sheetFooterV),
                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            hideKeyboard()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(spacing.cardRadius),
                        contentPadding = spacing.compactButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.minTouchTarget)
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.cancel),
                            maxFontSize = spacing.adaptiveSp(15f, 14f, 13f),
                            minFontSize = 9.5.sp
                        )
                    }
                    Button(
                        onClick = {
                            hideKeyboard()
                            val amt = LaborLawCalculator.parseLocalizedDouble(amountText)
                            if (amt > 0.0) {
                                onSave(
                                    initialRecord?.id ?: 0L,
                                    selectedCategory,
                                    date.trim().ifBlank { defaultDate },
                                    amt,
                                    noteText.trim()
                                )
                            } else {
                                amountError = true
                            }
                        },
                        shape = RoundedCornerShape(spacing.cardRadius),
                        contentPadding = spacing.compactButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.minTouchTarget)
                            .testTag("save_personal_expense_btn")
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.save),
                            maxFontSize = spacing.adaptiveSp(15f, 14f, 13f),
                            minFontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BdHolidayCalendarDialog(
    selectedMonth: String,
    lang: String,
    onDismiss: () -> Unit
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(lang)
    val year = remember(selectedMonth) {
        selectedMonth.take(4).toIntOrNull() ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    }
    val holidays = remember(year) { LeaveBalanceAndHolidayCalculator.getHolidaysForYear(year) }
    val yearStr = remember(year, isBnDigits) {
        if (isBnDigits) LaborLawCalculator.toBengaliDigits(year.toString()) else year.toString()
    }

    BackHandler { onDismiss() }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("bd_holiday_calendar_dialog"),
        shape = RoundedCornerShape(spacing.heroRadius),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                AutoFitSingleLineText(
                    text = stringResource(R.string.bd_holiday_dialog_title_fmt, yearStr),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxFontSize = 16.5.sp,
                    minFontSize = 11.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.bd_holiday_moon_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(holidays, key = { "${it.date}_${it.titleEn}" }) { entry: BdHolidayEntry ->
                        val isInCurrentMonth = entry.date.startsWith(selectedMonth)
                        val isNational = entry.type == BdHolidayType.NATIONAL
                        val dateDisplay = if (isBnDigits) LaborLawCalculator.toBengaliDigits(entry.date) else entry.date

                        Surface(
                            shape = RoundedCornerShape(spacing.subCardRadius),
                            color = if (isInCurrentMonth) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            border = if (isInCurrentMonth) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                        text = entry.localizedTitle(lang),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(
                                            if (isNational) R.string.bd_holiday_type_national
                                            else R.string.bd_holiday_type_festival
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNational) SuccessGreen else WarningOrange
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EventAvailable,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = dateDisplay,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.close), fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun PaySlipPersonalBudgetCard(
    factoryNetPay: Double,
    personalExpenses: List<PersonalExpenseRecord>,
    isBnDigits: Boolean,
    modifier: Modifier = Modifier,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true
) {
    if (personalExpenses.isEmpty()) return

    val spacing = ResponsiveUtils.rememberAppSpacing()
    var expanded by rememberSaveable(collapsible) {
        mutableStateOf(!collapsible || initiallyExpanded)
    }
    val expenseBreakdown = remember(personalExpenses) {
        com.example.util.calculation.CalculationEngine.calculatePersonalExpenseBreakdown(personalExpenses)
    }
    val remittance = expenseBreakdown.remittanceTotal
    val savings = expenseBreakdown.savingsTotal
    val living = expenseBreakdown.livingTotal
    val remainingCash = com.example.util.calculation.CalculationEngine.calculateRemainingCash(factoryNetPay, expenseBreakdown)

    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    val cardBg = if (isDark) com.example.ui.theme.SlateCardDark else com.example.ui.theme.SlateCardLight
    val subCardBg = if (isDark) com.example.ui.theme.SlateSubCardDark else com.example.ui.theme.SlateSubCardLight
    val borderColor = if (isDark) com.example.ui.theme.SlateBorderDark else com.example.ui.theme.SlateBorderLight

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("payslip_personal_budget_card"),
        shape = RoundedCornerShape(spacing.cardRadius),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
        ) {
            val headerBaseModifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
            val headerModifier = if (collapsible) {
                headerBaseModifier
                    .clip(RoundedCornerShape(spacing.subCardRadius))
                    .clickable { expanded = !expanded }
                    .testTag("payslip_budget_toggle_header")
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
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Savings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.payslip_personal_budget_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = 15.sp,
                            minFontSize = 11.sp
                        )
                        if (collapsible && !expanded) {
                            AutoFitSingleLineText(
                                text = stringResource(
                                    R.string.payslip_budget_collapsed_fmt,
                                    LaborLawCalculator.formatCurrency(remainingCash, isBnDigits)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (remainingCash >= 0.0) SuccessGreen else MaterialTheme.colorScheme.error,
                                maxFontSize = 12.sp,
                                minFontSize = 9.5.sp
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = stringResource(R.string.payslip_personal_budget_badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    if (collapsible) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !collapsible || expanded,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payslip_budget_expanded_body"),
                    verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                ) {
                    Text(
                        text = stringResource(R.string.payslip_personal_budget_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        color = subCardBg,
                        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.subCardPadding),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BudgetMetricRow(
                                label = stringResource(R.string.payslip_budget_net_pay),
                                value = LaborLawCalculator.formatCurrency(factoryNetPay, isBnDigits),
                                valueColor = MaterialTheme.colorScheme.onSurface
                            )
                            if (remittance > 0.0) {
                                BudgetMetricRow(
                                    label = stringResource(R.string.payslip_budget_remittance),
                                    value = "- ${LaborLawCalculator.formatCurrency(remittance, isBnDigits)}",
                                    valueColor = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (savings > 0.0) {
                                BudgetMetricRow(
                                    label = stringResource(R.string.payslip_budget_savings),
                                    value = "- ${LaborLawCalculator.formatCurrency(savings, isBnDigits)}",
                                    valueColor = SuccessGreen
                                )
                            }
                            if (living > 0.0) {
                                BudgetMetricRow(
                                    label = stringResource(R.string.payslip_budget_living),
                                    value = "- ${LaborLawCalculator.formatCurrency(living, isBnDigits)}",
                                    valueColor = WarningOrange
                                )
                            }
                        }
                    }

                    val balanceColor = if (remainingCash >= 0.0) SuccessGreen else MaterialTheme.colorScheme.error
                    Surface(
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        color = balanceColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                        border = BorderStroke(1.dp, balanceColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.subCardPadding, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AutoFitSingleLineText(
                                text = stringResource(R.string.payslip_budget_remaining_cash),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 14.sp,
                                minFontSize = 10.sp,
                                color = balanceColor,
                                modifier = Modifier.weight(1f)
                            )
                            AutoFitSingleLineText(
                                text = LaborLawCalculator.formatCurrency(remainingCash, isBnDigits),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxFontSize = 16.sp,
                                minFontSize = 11.sp,
                                color = balanceColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetMetricRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AutoFitSingleLineText(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxFontSize = 13.sp,
            minFontSize = 9.5.sp,
            modifier = Modifier.weight(1f)
        )
        AutoFitSingleLineText(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxFontSize = 13.5.sp,
            minFontSize = 9.5.sp
        )
    }
}

