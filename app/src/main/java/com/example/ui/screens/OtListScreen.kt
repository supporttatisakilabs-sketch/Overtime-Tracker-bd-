package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.OvertimeRecord
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.BdHolidayCalendarDialog
import com.example.ui.components.ClearedMonthWarningBanner
import com.example.ui.components.OtCalendarGridCard
import com.example.ui.components.OtFilterChipsRow
import com.example.ui.components.leaveCategoryLabelRes
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningOrange
import com.example.util.AppCustomizeManager
import com.example.util.AppToastManager
import com.example.util.BdHolidayType
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.LeaveBalanceAndHolidayCalculator
import com.example.util.OtCalendarHelper
import com.example.util.OtFilterCategory
import com.example.util.OtListDisplayMode
import com.example.util.ResponsiveUtils

@Composable
fun OtListScreen(
    selectedMonth: String,
    records: List<OvertimeRecord>,
    hourlyRate: Double,
    dailyAbsentRate: Double = 0.0,
    attendanceBonus: Double = 0.0,
    isBonusCancelled: Boolean = false,
    isLocked: Boolean = false,
    isMonthCleared: Boolean = false,
    lang: String,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (OvertimeRecord) -> Unit,
    onDeleteClick: (Long) -> Unit,
    onSetMonthLock: (Boolean) -> Unit = {},
    onAddForDate: (String) -> Unit = { _ -> onAddClick() },
    onRestoreMonthFromProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val localizedCtx = remember(context, lang) {
        LanguageManager.getLocalizedContext(context, lang)
    }
    val isBnDigits = LanguageManager.isBengaliDigits(lang)
    val spacing = ResponsiveUtils.rememberAppSpacing()
    var recordToDelete by remember { mutableStateOf<Long?>(null) }
    var showLockedInfoDialog by remember { mutableStateOf(false) }
    var showUnlockConfirmDialog by remember { mutableStateOf(false) }
    var showBdHolidayDialog by remember { mutableStateOf(false) }
    val monthHolidaysMap = remember(selectedMonth) {
        LeaveBalanceAndHolidayCalculator.getHolidaysForMonth(selectedMonth)
    }
    val monthHolidaysCount = monthHolidaysMap.size
    val initialDisplayMode = remember { AppCustomizeManager.getOtDisplayMode(context) }
    val displayMode by AppCustomizeManager.otDisplayModeFlow.collectAsStateWithLifecycle(initialValue = initialDisplayMode)
    val initialShowBdHolidays = remember { AppCustomizeManager.getShowBdHolidayHighlights(context) }
    val showBdHolidayHighlights by AppCustomizeManager.showBdHolidayHighlightsFlow.collectAsStateWithLifecycle(
        initialValue = initialShowBdHolidays
    )
    LaunchedEffect(showBdHolidayHighlights) {
        if (!showBdHolidayHighlights) showBdHolidayDialog = false
    }
    var selectedFilter by rememberSaveable { mutableStateOf(OtFilterCategory.ALL) }
    val filteredRecords = remember(records, selectedFilter) {
        OtCalendarHelper.filterRecords(records, selectedFilter)
    }

    val currentCalendarYm = remember {
        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
    }
    val isRunningMonth = selectedMonth >= currentCalendarYm

    val totalHours = records.sumOf { it.otHours }
    val totalAmount = records.sumOf { record ->
        val itemRate = com.example.util.calculation.CalculationEngine.resolveRecordHourlyOtRate(
            isRunningOrFutureMonth = isRunningMonth,
            monthHourlyOtRate = hourlyRate,
            recordHourlyRateSnapshot = record.hourlyRateSnapshot
        )
        com.example.util.calculation.CalculationEngine.calculateOtAmount(record.otHours, itemRate)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (!isLocked && !isMonthCleared) {
                FloatingActionButton(
                    onClick = onAddClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_ot_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_ot))
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("ot_list_screen"),
            contentPadding = spacing.screenContentWithFab,
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
        ) {
            // Month Switcher Header
            item {
                Card(
                    shape = RoundedCornerShape(spacing.cardRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(spacing.cardPadding)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onPreviousMonth,
                                modifier = Modifier.size(spacing.compactButtonHeight)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_previous_month),
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            }
                            val formattedMonth = LanguageManager.formatYearMonth(selectedMonth, lang)
                            AutoFitSingleLineText(
                                text = stringResource(R.string.ot_records_header_fmt, formattedMonth),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = spacing.adaptiveSp(17f, 15f, 13.5f),
                                minFontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = spacing.rowGapSm)
                            )
                            IconButton(
                                onClick = onNextMonth,
                                modifier = Modifier.size(spacing.compactButtonHeight)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_next_month),
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            }
                        }

                        if (!isRunningMonth && !isMonthCleared) {
                            Spacer(modifier = Modifier.height(spacing.rowGapSm))
                            PastMonthLockBanner(
                                selectedMonth = selectedMonth,
                                isLocked = isLocked,
                                onUnlockClick = { showUnlockConfirmDialog = true },
                                onLockClick = { onSetMonthLock(true) },
                                modifier = Modifier.testTag("ot_list_locked_banner")
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = spacing.rowGapSm))

                        val daysUnit = stringResource(R.string.days_unit)
                        val hoursUnit = stringResource(R.string.hours_unit)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.total_days_label),
                                    maxFontSize = spacing.adaptiveSp(11.5f, 10.5f, 9.5f),
                                    minFontSize = 7.5.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AutoFitSingleLineText(
                                    text = "${LaborLawCalculator.formatNumber(records.size.toDouble(), isBnDigits, 0)} $daysUnit",
                                    maxFontSize = spacing.adaptiveSp(13.5f, 12f, 11f),
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.total_ot_hours),
                                    maxFontSize = spacing.adaptiveSp(11.5f, 10.5f, 9.5f),
                                    minFontSize = 7.5.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AutoFitSingleLineText(
                                    text = "${LaborLawCalculator.formatNumber(totalHours, isBnDigits)} $hoursUnit",
                                    maxFontSize = spacing.adaptiveSp(13.5f, 12f, 11f),
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.ot_amount_label),
                                    maxFontSize = spacing.adaptiveSp(11.5f, 10.5f, 9.5f),
                                    minFontSize = 7.5.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AutoFitSingleLineText(
                                    text = LaborLawCalculator.formatCurrency(totalAmount, isBnDigits),
                                    maxFontSize = spacing.adaptiveSp(13.5f, 12f, 11f),
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.attendance_bonus),
                                    maxFontSize = spacing.adaptiveSp(11.5f, 10.5f, 9.5f),
                                    minFontSize = 7.5.sp,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val isBonusEarned = attendanceBonus > 0
                                val isBonusLost = isBonusCancelled
                                AutoFitSingleLineText(
                                    text = when {
                                        isBonusEarned -> stringResource(R.string.bonus_earned_check)
                                        isBonusLost -> stringResource(R.string.bonus_deducted_cross)
                                        else -> "0"
                                    },
                                    maxFontSize = spacing.adaptiveSp(13.5f, 12f, 11f),
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = if (isBonusEarned) SuccessGreen else if (isBonusLost) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (isMonthCleared) {
                item(key = "ot_list_cleared_month_banner") {
                    ClearedMonthWarningBanner(
                        onRestoreMonthFromProfile = onRestoreMonthFromProfile,
                        bannerTestTag = "ot_list_cleared_month_banner",
                        restoreButtonTestTag = "ot_list_restore_month_button"
                    )
                }
            }

            item(key = "ot_list_filter_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OtFilterChipsRow(
                                selectedFilter = selectedFilter,
                                onSelectFilter = { selectedFilter = it }
                            )
                        }
                        if (showBdHolidayHighlights) {
                            FilledTonalButton(
                                onClick = { showBdHolidayDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("open_bd_holiday_calendar_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EventAvailable,
                                    contentDescription = stringResource(R.string.bd_holiday_calendar_btn),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                AutoFitSingleLineText(
                                    text = if (monthHolidaysCount > 0) {
                                        "${stringResource(R.string.bd_holiday_calendar_btn)} (${LaborLawCalculator.formatNumber(monthHolidaysCount.toDouble(), isBnDigits, 0)})"
                                    } else {
                                        stringResource(R.string.bd_holiday_calendar_btn)
                                    },
                                    maxFontSize = 11.5.sp,
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (selectedFilter != OtFilterCategory.ALL) {
                        val filteredHours = filteredRecords.sumOf { it.otHours }
                        Text(
                            text = stringResource(
                                R.string.filter_summary_fmt,
                                LaborLawCalculator.formatNumber(filteredRecords.size.toDouble(), isBnDigits, 0),
                                LaborLawCalculator.formatNumber(filteredHours, isBnDigits)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            if (displayMode == OtListDisplayMode.CALENDAR) {
                item(key = "ot_list_calendar_grid") {
                    OtCalendarGridCard(
                        yearMonth = selectedMonth,
                        records = records,
                        selectedFilter = selectedFilter,
                        isBnDigits = isBnDigits,
                        showBdHolidays = showBdHolidayHighlights,
                        onDayCellClick = { cell ->
                            if (isMonthCleared) {
                                AppToastManager.showError(localizedCtx.getString(R.string.msg_month_cleared_blocked))
                            } else if (isLocked) {
                                showLockedInfoDialog = true
                            } else if (cell.record != null) {
                                onEditClick(cell.record)
                            } else {
                                onAddForDate(cell.dateStr)
                            }
                        }
                    )
                }
            } else if (records.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.emptyStateVertical),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(spacing.avatarSize),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                            Spacer(modifier = Modifier.height(spacing.rowGapSm))
                            AutoFitSingleLineText(
                                text = stringResource(R.string.no_ot_records_title),
                                style = MaterialTheme.typography.titleSmall,
                                maxFontSize = spacing.adaptiveSp(16f, 14f, 13f),
                                minFontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(spacing.rowGapSm))
                            Text(
                                text = stringResource(R.string.no_ot_records_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = spacing.adaptiveSp(12.5f, 11f, 10.5f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            } else if (filteredRecords.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.emptyStateVertical),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                        ) {
                            Icon(
                                Icons.Default.FilterListOff,
                                contentDescription = null,
                                modifier = Modifier.size(spacing.avatarSize),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                            AutoFitSingleLineText(
                                text = stringResource(R.string.filter_empty_msg),
                                style = MaterialTheme.typography.titleSmall,
                                maxFontSize = spacing.adaptiveSp(15f, 13.5f, 12.5f),
                                minFontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { selectedFilter = OtFilterCategory.ALL },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.filter_all))
                            }
                        }
                    }
                }
            } else {
                items(filteredRecords, key = { it.id }) { record ->
                    Card(
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!isLocked) {
                                    onEditClick(record)
                                } else {
                                    showLockedInfoDialog = true
                                }
                            }
                    ) {
                        val bdHolidayOnRecordDate = remember(record.date, record.shiftType, showBdHolidayHighlights, monthHolidaysMap) {
                            OtCalendarHelper.resolveBdHolidayForOtListRecord(
                                record = record,
                                showBdHolidayHighlights = showBdHolidayHighlights,
                                monthHolidays = monthHolidaysMap
                            )
                        }

                        Column(modifier = Modifier.padding(spacing.listItemPadding)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = spacing.rowGapSm)
                                ) {
                                    val isAbsent = record.shiftType == "ABSENT"
                                    val isLeave = record.shiftType == "LEAVE"
                                    val isWeeklyOff = record.shiftType == "WEEKLY_OFF"

                                    val badgeBg = when {
                                        isAbsent -> MaterialTheme.colorScheme.errorContainer
                                        isLeave || isWeeklyOff -> MaterialTheme.colorScheme.secondaryContainer
                                        record.isHoliday -> MaterialTheme.colorScheme.tertiaryContainer
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    }
                                    val badgeTextColor = when {
                                        isAbsent -> MaterialTheme.colorScheme.onErrorContainer
                                        isLeave || isWeeklyOff -> MaterialTheme.colorScheme.onSecondaryContainer
                                        record.isHoliday -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                    val hoursUnit = stringResource(R.string.hours_unit)
                                    val badgeText = when {
                                        isAbsent -> stringResource(R.string.badge_absent)
                                        isLeave -> stringResource(R.string.badge_leave)
                                        isWeeklyOff -> stringResource(R.string.badge_off_day)
                                        else -> "${LaborLawCalculator.formatNumber(record.otHours, isBnDigits)} $hoursUnit"
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(spacing.badgeRadius),
                                        color = badgeBg,
                                        modifier = Modifier.padding(end = spacing.rowGapMd)
                                    ) {
                                        AutoFitSingleLineText(
                                            text = badgeText,
                                            fontWeight = FontWeight.Bold,
                                            maxFontSize = if (isAbsent || isLeave || isWeeklyOff) spacing.adaptiveSp(12.5f, 11f, 10f) else spacing.adaptiveSp(14f, 12.5f, 11.5f),
                                            minFontSize = 8.5.sp,
                                            color = badgeTextColor,
                                            modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV)
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        AutoFitSingleLineText(
                                            text = record.date,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxFontSize = spacing.adaptiveSp(15f, 13.5f, 12.5f),
                                            minFontSize = 10.sp
                                        )
                                        if (record.note.isNotBlank()) {
                                            Text(
                                                text = if (record.shiftType == "LEAVE") stringResource(R.string.leave_reason_fmt, record.note) else record.note,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontSize = spacing.adaptiveSp(12f, 10.5f, 10f),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                if (record.shiftType == "ABSENT") {
                                    val deductionText = if (dailyAbsentRate > 0.0) {
                                        "- " + LaborLawCalculator.formatCurrency(dailyAbsentRate, isBnDigits)
                                    } else {
                                        stringResource(R.string.badge_salary_deduction)
                                    }
                                    AutoFitSingleLineText(
                                        text = deductionText,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxFontSize = spacing.adaptiveSp(16f, 14f, 13f),
                                        minFontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    val itemRate = com.example.util.calculation.CalculationEngine.resolveRecordHourlyOtRate(
                                        isRunningOrFutureMonth = isRunningMonth,
                                        monthHourlyOtRate = hourlyRate,
                                        recordHourlyRateSnapshot = record.hourlyRateSnapshot
                                    )
                                    AutoFitSingleLineText(
                                        text = LaborLawCalculator.formatCurrency(
                                            com.example.util.calculation.CalculationEngine.calculateOtAmount(record.otHours, itemRate),
                                            isBnDigits
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxFontSize = spacing.adaptiveSp(16f, 14f, 13f),
                                        minFontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(spacing.rowGapSm))

                            if (bdHolidayOnRecordDate != null) {
                                val isNationalHoliday = bdHolidayOnRecordDate.type == BdHolidayType.NATIONAL
                                val chipAccentColor = if (isNationalHoliday) SuccessGreen else WarningOrange
                                Surface(
                                    shape = RoundedCornerShape(spacing.badgeRadius),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics(mergeDescendants = true) {}
                                        .testTag("ot_list_bd_holiday_badge_${record.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = spacing.badgeH,
                                                vertical = 6.dp
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EventAvailable,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.bd_holiday_badge_fmt,
                                                bdHolidayOnRecordDate.localizedTitle(lang)
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontSize = spacing.adaptiveSp(11.5f, 10.5f, 9.5f),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = chipAccentColor.copy(alpha = 0.16f),
                                            border = BorderStroke(0.8.dp, chipAccentColor.copy(alpha = 0.42f))
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (isNationalHoliday) R.string.bd_holiday_chip_national
                                                    else R.string.bd_holiday_chip_festival
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = spacing.adaptiveSp(10f, 9f, 8.5f),
                                                fontWeight = FontWeight.Bold,
                                                color = chipAccentColor,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(spacing.rowGapSm))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f).padding(end = spacing.rowGapSm)) {
                                    @OptIn(ExperimentalLayoutApi::class)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(spacing.rowGapSm),
                                        verticalArrangement = Arrangement.spacedBy(spacing.rowGapSm)
                                    ) {
                                        val shiftType = ShiftType.fromCode(record.shiftType)
                                        Surface(
                                            shape = RoundedCornerShape(spacing.badgeRadius),
                                            color = shiftType.color.copy(alpha = 0.15f)
                                        ) {
                                            AutoFitSingleLineText(
                                                text = shiftType.getLabel(),
                                                maxFontSize = spacing.adaptiveSp(11.5f, 10f, 9f),
                                                minFontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = shiftType.color,
                                                modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV)
                                            )
                                        }

                                        if (record.hasNightBill) {
                                            Surface(
                                                shape = RoundedCornerShape(spacing.badgeRadius),
                                                color = NightBlue.copy(alpha = 0.15f)
                                            ) {
                                                AutoFitSingleLineText(
                                                    text = stringResource(R.string.badge_night_bill),
                                                    maxFontSize = spacing.adaptiveSp(11.5f, 10f, 9f),
                                                    minFontSize = 8.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = NightBlue,
                                                    modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV)
                                                )
                                            }
                                        }
                                        if (record.hasTiffinBill) {
                                            Surface(
                                                shape = RoundedCornerShape(spacing.badgeRadius),
                                                color = WarningOrange.copy(alpha = 0.15f)
                                            ) {
                                                AutoFitSingleLineText(
                                                    text = stringResource(R.string.badge_tiffin_bill),
                                                    maxFontSize = spacing.adaptiveSp(11.5f, 10f, 9f),
                                                    minFontSize = 8.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = WarningOrange,
                                                    modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV)
                                                )
                                            }
                                        }
                                        if (record.shiftType == "LEAVE" && record.leaveCategory.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(spacing.badgeRadius),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                AutoFitSingleLineText(
                                                    text = stringResource(leaveCategoryLabelRes(record.leaveCategory)),
                                                    maxFontSize = spacing.adaptiveSp(11.5f, 10f, 9f),
                                                    minFontSize = 8.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV)
                                                )
                                            }
                                        }
                                        if (com.example.util.OtCalendarHelper.shouldShowExtraHolidayBadge(record)) {
                                            Surface(
                                                shape = RoundedCornerShape(spacing.badgeRadius),
                                                color = MaterialTheme.colorScheme.tertiaryContainer
                                            ) {
                                                AutoFitSingleLineText(
                                                    text = stringResource(R.string.badge_holiday),
                                                    maxFontSize = spacing.adaptiveSp(11.5f, 10f, 9f),
                                                    minFontSize = 8.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (!isLocked) {
                                    Row {
                                        IconButton(
                                            onClick = { onEditClick(record) },
                                            modifier = Modifier.size(spacing.compactButtonHeight)
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = stringResource(R.string.cd_edit),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(spacing.iconMd)
                                            )
                                        }
                                        IconButton(
                                            onClick = { recordToDelete = record.id },
                                            modifier = Modifier.size(spacing.compactButtonHeight)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = stringResource(R.string.cd_delete),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(spacing.iconMd)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(spacing.badgeRadius),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.clickable { showLockedInfoDialog = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = spacing.badgeH, vertical = spacing.badgeV),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(spacing.iconSm)
                                            )
                                            Spacer(modifier = Modifier.width(spacing.rowGapSm))
                                            AutoFitSingleLineText(
                                                text = stringResource(R.string.locked),
                                                maxFontSize = 10.sp,
                                                minFontSize = 8.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Medium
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

    if (recordToDelete != null) {
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            shape = RoundedCornerShape(spacing.heroRadius),
            title = {
                AutoFitSingleLineText(
                    text = stringResource(R.string.delete_ot_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxFontSize = spacing.adaptiveSp(17f, 15.5f, 14f),
                    minFontSize = 11.sp
                )
            },
            text = { Text(stringResource(R.string.delete_ot_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        recordToDelete?.let { onDeleteClick(it) }
                        recordToDelete = null
                    },
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    contentPadding = spacing.compactButtonContentPadding,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    AutoFitSingleLineText(
                        text = stringResource(R.string.delete),
                        maxFontSize = spacing.adaptiveSp(14.5f, 13.5f, 12.5f),
                        minFontSize = 9.5.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { recordToDelete = null },
                    contentPadding = spacing.compactButtonContentPadding
                ) {
                    AutoFitSingleLineText(
                        text = stringResource(R.string.cancel),
                        maxFontSize = spacing.adaptiveSp(14.5f, 13.5f, 12.5f),
                        minFontSize = 9.5.sp
                    )
                }
            }
        )
    }

    if (showBdHolidayHighlights && showBdHolidayDialog) {
        BdHolidayCalendarDialog(
            selectedMonth = selectedMonth,
            lang = lang,
            onDismiss = { showBdHolidayDialog = false }
        )
    }

    MonthLockedInfoAndUnlockDialogs(
        showLockedInfo = showLockedInfoDialog,
        showUnlockConfirm = showUnlockConfirmDialog,
        onDismissLockedInfo = { showLockedInfoDialog = false },
        onRequestUnlock = {
            showLockedInfoDialog = false
            showUnlockConfirmDialog = true
        },
        onDismissUnlockConfirm = { showUnlockConfirmDialog = false },
        onConfirmUnlock = {
            showUnlockConfirmDialog = false
            onSetMonthLock(false)
        }
    )
}
