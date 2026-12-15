package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.PaydayPickerDialog
import com.example.util.AppCustomizeManager
import com.example.util.AppToastManager
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.OtEntryInputMode
import com.example.util.OtListDisplayMode
import com.example.util.PaydayCountdownCalculator
import com.example.util.PaydayCountdownResult
import com.example.util.PaydayDisplayMode
import java.util.Date

@Composable
fun AppCustomizeScreen(
    effectiveLang: String,
    customPayDayOfMonth: Int = 0,
    paydayCountdown: PaydayCountdownResult? = null,
    onUpdateCustomPayDay: ((Int) -> Unit)? = null,
    onWindowDialogVisibilityChanged: (Boolean) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val localizedCtx = remember(context, effectiveLang) {
        LanguageManager.getLocalizedContext(context, effectiveLang)
    }
    val isBnDigits = LanguageManager.isBengaliDigits(effectiveLang)

    val initialDisplayMode = remember { AppCustomizeManager.getOtDisplayMode(context) }
    val selectedDisplayMode by AppCustomizeManager.otDisplayModeFlow.collectAsStateWithLifecycle(
        initialValue = initialDisplayMode
    )

    val initialEntryMode = remember { AppCustomizeManager.getOtEntryInputMode(context) }
    val selectedEntryMode by AppCustomizeManager.otEntryInputModeFlow.collectAsStateWithLifecycle(
        initialValue = initialEntryMode
    )

    val initialPayday = remember { AppCustomizeManager.getShowPaydayCountdown(context) }
    val showPaydayCountdown by AppCustomizeManager.showPaydayCountdownFlow.collectAsStateWithLifecycle(
        initialValue = initialPayday
    )

    val initialPaydayMode = remember { AppCustomizeManager.getPaydayDisplayMode(context) }
    val selectedPaydayMode by AppCustomizeManager.paydayDisplayModeFlow.collectAsStateWithLifecycle(
        initialValue = initialPaydayMode
    )

    val effectiveCountdown = remember(paydayCountdown, customPayDayOfMonth, selectedPaydayMode) {
        if (
            paydayCountdown != null &&
            paydayCountdown.displayMode == selectedPaydayMode &&
            paydayCountdown.isCustomDay == (customPayDayOfMonth in 1..31)
        ) {
            paydayCountdown
        } else {
            PaydayCountdownCalculator.calculateCountdown(
                customPayDayOfMonth = customPayDayOfMonth,
                todayDate = Date(),
                displayMode = selectedPaydayMode
            )
        }
    }

    var showPaydayScheduleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(showPaydayCountdown) {
        if (!showPaydayCountdown) showPaydayScheduleDialog = false
    }
    LaunchedEffect(showPaydayScheduleDialog) {
        onWindowDialogVisibilityChanged(showPaydayScheduleDialog)
    }
    DisposableEffect(Unit) {
        onDispose { onWindowDialogVisibilityChanged(false) }
    }

    val initialLeaveBalance = remember { AppCustomizeManager.getShowLeaveBalanceCard(context) }
    val showLeaveBalanceCard by AppCustomizeManager.showLeaveBalanceCardFlow.collectAsStateWithLifecycle(
        initialValue = initialLeaveBalance
    )

    val initialPersonalExpense = remember { AppCustomizeManager.getShowPersonalExpenseCard(context) }
    val showPersonalExpenseCard by AppCustomizeManager.showPersonalExpenseCardFlow.collectAsStateWithLifecycle(
        initialValue = initialPersonalExpense
    )

    val initialBdHoliday = remember { AppCustomizeManager.getShowBdHolidayHighlights(context) }
    val showBdHolidayHighlights by AppCustomizeManager.showBdHolidayHighlightsFlow.collectAsStateWithLifecycle(
        initialValue = initialBdHoliday
    )

    fun showInstantToast(label: String) {
        AppToastManager.showSuccess(
            localizedCtx.getString(R.string.app_customize_instant_saved_fmt, label)
        )
    }

    fun showToggleToast(titleResId: Int, enabled: Boolean) {
        val label = localizedCtx.getString(titleResId)
        val msg = if (enabled) {
            localizedCtx.getString(R.string.app_customize_toggle_on_fmt, label)
        } else {
            localizedCtx.getString(R.string.app_customize_toggle_off_fmt, label)
        }
        AppToastManager.showSuccess(msg)
    }

    BackHandler(enabled = !showPaydayScheduleDialog) {
        onBack()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("app_customize_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars
            .union(WindowInsets.ime)
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("app_customize_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            AutoFitSingleLineText(
                                text = stringResource(R.string.settings_app_customize_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 15.sp,
                                minFontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.app_customize_screen_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.5.sp,
                                lineHeight = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Section 1: OT Ledger View Mode (List / Calendar)
                CustomizeSectionCard(
                    icon = Icons.AutoMirrored.Filled.ViewList,
                    title = stringResource(R.string.app_customize_ot_section)
                ) {
                    CustomizeOptionRow(
                        icon = Icons.AutoMirrored.Filled.ViewList,
                        title = stringResource(R.string.ot_view_list),
                        subtitle = stringResource(R.string.app_customize_list_desc),
                        badgeText = stringResource(R.string.app_customize_default_badge),
                        selected = selectedDisplayMode == OtListDisplayMode.LIST,
                        onClick = {
                            if (selectedDisplayMode != OtListDisplayMode.LIST) {
                                AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.LIST)
                                showInstantToast(localizedCtx.getString(R.string.ot_view_list))
                            }
                        },
                        testTag = "app_customize_option_list"
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                    )
                    CustomizeOptionRow(
                        icon = Icons.Default.CalendarMonth,
                        title = stringResource(R.string.ot_view_calendar),
                        subtitle = stringResource(R.string.app_customize_calendar_desc),
                        badgeText = null,
                        selected = selectedDisplayMode == OtListDisplayMode.CALENDAR,
                        onClick = {
                            if (selectedDisplayMode != OtListDisplayMode.CALENDAR) {
                                AppCustomizeManager.setOtDisplayMode(context, OtListDisplayMode.CALENDAR)
                                showInstantToast(localizedCtx.getString(R.string.ot_view_calendar))
                            }
                        },
                        testTag = "app_customize_option_calendar"
                    )
                }

                // Section 2: OT Entry Input Method (Quick Hours / Punch Time)
                CustomizeSectionCard(
                    icon = Icons.Default.EditNote,
                    title = stringResource(R.string.app_customize_ot_entry_section)
                ) {
                    CustomizeOptionRow(
                        icon = Icons.Default.FlashOn,
                        title = stringResource(R.string.ot_mode_quick_hours),
                        subtitle = stringResource(R.string.app_customize_quick_hours_desc),
                        badgeText = stringResource(R.string.app_customize_default_badge),
                        selected = selectedEntryMode == OtEntryInputMode.QUICK_HOURS,
                        onClick = {
                            if (selectedEntryMode != OtEntryInputMode.QUICK_HOURS) {
                                AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.QUICK_HOURS)
                                showInstantToast(localizedCtx.getString(R.string.ot_mode_quick_hours))
                            }
                        },
                        testTag = "app_customize_entry_quick_hours"
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                    )
                    CustomizeOptionRow(
                        icon = Icons.Default.AccessTime,
                        title = stringResource(R.string.ot_mode_punch_time),
                        subtitle = stringResource(R.string.app_customize_punch_time_desc),
                        badgeText = null,
                        selected = selectedEntryMode == OtEntryInputMode.PUNCH_TIME,
                        onClick = {
                            if (selectedEntryMode != OtEntryInputMode.PUNCH_TIME) {
                                AppCustomizeManager.setOtEntryInputMode(context, OtEntryInputMode.PUNCH_TIME)
                                showInstantToast(localizedCtx.getString(R.string.ot_mode_punch_time))
                            }
                        },
                        testTag = "app_customize_entry_punch_time"
                    )
                }

                // Section 3: Home & Display Features (ON/OFF Switches)
                CustomizeSectionCard(
                    icon = Icons.Default.Tune,
                    title = stringResource(R.string.app_customize_features_section)
                ) {
                    CustomizeToggleRow(
                        icon = Icons.Default.Payments,
                        title = stringResource(R.string.app_customize_feature_payday_title),
                        subtitle = stringResource(R.string.app_customize_feature_payday_desc),
                        checked = showPaydayCountdown,
                        onCheckedChange = { enabled ->
                            AppCustomizeManager.setShowPaydayCountdown(context, enabled)
                            showToggleToast(R.string.app_customize_feature_payday_title, enabled)
                        },
                        testTag = "app_customize_toggle_payday"
                    )
                    AnimatedVisibility(visible = showPaydayCountdown) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val formattedTargetDate = remember(effectiveCountdown.targetPayDate, isBnDigits) {
                                if (isBnDigits) {
                                    LaborLawCalculator.toBengaliDigits(effectiveCountdown.targetPayDate)
                                } else {
                                    effectiveCountdown.targetPayDate
                                }
                            }
                            val scheduleSummaryText = if (customPayDayOfMonth in 1..31) {
                                val dayStr = LaborLawCalculator.formatNumber(
                                    customPayDayOfMonth.toDouble(),
                                    isBnDigits,
                                    0
                                )
                                stringResource(
                                    R.string.payday_current_schedule_custom_fmt,
                                    dayStr,
                                    formattedTargetDate
                                )
                            } else {
                                stringResource(
                                    R.string.payday_current_schedule_auto_fmt,
                                    formattedTargetDate
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(
                                    0.7.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = scheduleSummaryText,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (onUpdateCustomPayDay != null) {
                                        TextButton(
                                            onClick = { showPaydayScheduleDialog = true },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("app_customize_payday_change_btn")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.payday_change_btn),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = stringResource(R.string.payday_display_mode_section),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    0.7.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    CustomizeOptionRow(
                                        icon = Icons.Default.Schedule,
                                        title = stringResource(R.string.payday_mode_window_title),
                                        subtitle = stringResource(R.string.payday_mode_window_desc),
                                        badgeText = stringResource(R.string.app_customize_default_badge),
                                        selected = selectedPaydayMode == PaydayDisplayMode.PAYDAY_WINDOW_ONLY,
                                        onClick = {
                                            if (selectedPaydayMode != PaydayDisplayMode.PAYDAY_WINDOW_ONLY) {
                                                AppCustomizeManager.setPaydayDisplayMode(
                                                    context,
                                                    PaydayDisplayMode.PAYDAY_WINDOW_ONLY
                                                )
                                                showInstantToast(
                                                    localizedCtx.getString(R.string.payday_mode_window_title)
                                                )
                                            }
                                        },
                                        testTag = "app_customize_payday_mode_window"
                                    )
                                    HorizontalDivider(
                                        thickness = 0.6.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                                    )
                                    CustomizeOptionRow(
                                        icon = Icons.Default.DateRange,
                                        title = stringResource(R.string.payday_mode_full_title),
                                        subtitle = stringResource(R.string.payday_mode_full_desc),
                                        badgeText = null,
                                        selected = selectedPaydayMode == PaydayDisplayMode.FULL_MONTH,
                                        onClick = {
                                            if (selectedPaydayMode != PaydayDisplayMode.FULL_MONTH) {
                                                AppCustomizeManager.setPaydayDisplayMode(
                                                    context,
                                                    PaydayDisplayMode.FULL_MONTH
                                                )
                                                showInstantToast(
                                                    localizedCtx.getString(R.string.payday_mode_full_title)
                                                )
                                            }
                                        },
                                        testTag = "app_customize_payday_mode_full"
                                    )
                                }
                            }

                            if (
                                !effectiveCountdown.isVisibleOnHome &&
                                selectedPaydayMode == PaydayDisplayMode.PAYDAY_WINDOW_ONLY &&
                                effectiveCountdown.nextResumeYearMonth.isNotBlank()
                            ) {
                                val nextMonthLabel = remember(
                                    effectiveCountdown.nextResumeYearMonth,
                                    effectiveLang
                                ) {
                                    LanguageManager.formatYearMonth(
                                        effectiveCountdown.nextResumeYearMonth,
                                        effectiveLang
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        0.7.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("app_customize_payday_hidden_note")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.payday_hidden_until_next_month_fmt,
                                                nextMonthLabel
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 11.sp,
                                            lineHeight = 14.5.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                    )
                    CustomizeToggleRow(
                        icon = Icons.Default.MedicalServices,
                        title = stringResource(R.string.app_customize_feature_leave_title),
                        subtitle = stringResource(R.string.app_customize_feature_leave_desc),
                        checked = showLeaveBalanceCard,
                        onCheckedChange = { enabled ->
                            AppCustomizeManager.setShowLeaveBalanceCard(context, enabled)
                            showToggleToast(R.string.app_customize_feature_leave_title, enabled)
                        },
                        testTag = "app_customize_toggle_leave"
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                    )
                    CustomizeToggleRow(
                        icon = Icons.Default.AccountBalanceWallet,
                        title = stringResource(R.string.app_customize_feature_expense_title),
                        subtitle = stringResource(R.string.app_customize_feature_expense_desc),
                        checked = showPersonalExpenseCard,
                        onCheckedChange = { enabled ->
                            AppCustomizeManager.setShowPersonalExpenseCard(context, enabled)
                            showToggleToast(R.string.app_customize_feature_expense_title, enabled)
                        },
                        testTag = "app_customize_toggle_expense"
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(start = 52.dp, end = 12.dp)
                    )
                    CustomizeToggleRow(
                        icon = Icons.Default.EventAvailable,
                        title = stringResource(R.string.app_customize_feature_holiday_title),
                        subtitle = stringResource(R.string.app_customize_feature_holiday_desc),
                        checked = showBdHolidayHighlights,
                        onCheckedChange = { enabled ->
                            AppCustomizeManager.setShowBdHolidayHighlights(context, enabled)
                            showToggleToast(R.string.app_customize_feature_holiday_title, enabled)
                        },
                        testTag = "app_customize_toggle_holiday"
                    )
                }

                // Subtle Footer Note reassuring data safety
                Text(
                    text = stringResource(R.string.app_customize_data_safe_note),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }

    if (showPaydayScheduleDialog && onUpdateCustomPayDay != null) {
        PaydayPickerDialog(
            currentCustomDay = customPayDayOfMonth,
            currentDisplayMode = selectedPaydayMode,
            onDismiss = { showPaydayScheduleDialog = false },
            onSaveDay = { day ->
                onUpdateCustomPayDay(day)
                showPaydayScheduleDialog = false
            },
            onSaveSettings = { day, mode ->
                onUpdateCustomPayDay(day)
                AppCustomizeManager.setPaydayDisplayMode(context, mode)
                showPaydayScheduleDialog = false
                AppToastManager.showSuccess(localizedCtx.getString(R.string.payday_settings_saved_toast))
            }
        )
    }
}

@Composable
private fun CustomizeSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun CustomizeOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val rowBg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            },
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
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
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                lineHeight = 14.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun CustomizeToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val rowBg = if (checked) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(rowBg)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = if (checked) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            },
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                lineHeight = 14.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}
