package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.screens.formatUtcMillisToDate
import com.example.ui.screens.parseDateToUtcMillis
import com.example.ui.theme.EmeraldHeroEndLight
import com.example.ui.theme.EmeraldHeroStartLight
import com.example.ui.theme.NightBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.AppToastManager
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.ResponsiveUtils
import com.example.util.ShareCardPeriod
import com.example.util.ShareSummaryCardData
import com.example.util.ShareSummaryCardGenerator
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSummaryCardBottomSheet(
    initialPeriod: ShareCardPeriod,
    selectedMonth: String,
    profile: UserProfile,
    summary: MonthlySummaryState,
    otRecords: List<OvertimeRecord>,
    pieceRecords: List<PieceRateRecord>,
    deductions: List<DeductionRecord>,
    langTag: String,
    onDismiss: () -> Unit,
    allOtRecords: List<OvertimeRecord> = otRecords,
    allPieceRecords: List<PieceRateRecord> = pieceRecords,
    allDeductions: List<DeductionRecord> = deductions,
    allMonthSettings: List<MonthlySalarySettings> = emptyList(),
    clearedMonths: Set<String> = emptySet()
) {
    val context = LocalContext.current
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(langTag)
    val defaultCompanyName = stringResource(R.string.default_company_name)
    var period by remember(initialPeriod) { mutableStateOf(initialPeriod) }
    var isRenderingBitmap by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val defaultWeeklyRange = remember(selectedMonth) {
        ShareSummaryCardGenerator.resolveWeeklyDateRange(selectedMonth)
    }
    var customStartDate by remember(selectedMonth) { mutableStateOf(defaultWeeklyRange.first) }
    var customEndDate by remember(selectedMonth) { mutableStateOf(defaultWeeklyRange.second) }
    var datePickerTarget by remember { mutableStateOf<Int?>(null) } // 0 = Start, 1 = End
    val swappedToastText = stringResource(R.string.share_range_swapped_note)

    val resolvedRange = remember(selectedMonth, customStartDate, customEndDate) {
        ShareSummaryCardGenerator.resolveCustomOrWeeklyDateRange(
            selectedMonth = selectedMonth,
            customStartDate = customStartDate,
            customEndDate = customEndDate
        )
    }
    val selectedDaysCount = remember(resolvedRange.startDate, resolvedRange.endDate) {
        val startMs = parseDateToUtcMillis(resolvedRange.startDate)
        val endMs = parseDateToUtcMillis(resolvedRange.endDate)
        if (startMs != null && endMs != null && endMs >= startMs) {
            (TimeUnit.MILLISECONDS.toDays(endMs - startMs) + 1).toInt().coerceAtLeast(1)
        } else {
            7
        }
    }

    val cardData = remember(
        period,
        selectedMonth,
        profile,
        summary,
        otRecords,
        pieceRecords,
        deductions,
        allOtRecords,
        allPieceRecords,
        allDeductions,
        allMonthSettings,
        resolvedRange.startDate,
        resolvedRange.endDate,
        langTag,
        defaultCompanyName,
        clearedMonths
    ) {
        val activeOt = if (period == ShareCardPeriod.MONTHLY) otRecords else allOtRecords
        val activePiece = if (period == ShareCardPeriod.MONTHLY) pieceRecords else allPieceRecords
        val activeDed = if (period == ShareCardPeriod.MONTHLY) deductions else allDeductions
        ShareSummaryCardGenerator.buildSummaryData(
            period = period,
            selectedMonth = selectedMonth,
            profile = profile,
            summary = summary,
            otRecords = activeOt,
            pieceRecords = activePiece,
            deductions = activeDed,
            langTag = langTag,
            defaultCompanyName = defaultCompanyName,
            customStartDate = resolvedRange.startDate,
            customEndDate = resolvedRange.endDate,
            allMonthSettings = allMonthSettings,
            clearedMonths = clearedMonths
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = spacing.heroRadius, topEnd = spacing.heroRadius),
        contentWindowInsets = { BottomSheetDefaults.windowInsets },
        modifier = Modifier.testTag("share_summary_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.sheetBodyH)
                .padding(bottom = spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AutoFitSingleLineText(
                    text = stringResource(R.string.share_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxFontSize = 18.sp,
                    minFontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
                }
            }

            // Period Switcher: Monthly vs Last 7 Days
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isMonthly = period == ShareCardPeriod.MONTHLY
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isMonthly) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { period = ShareCardPeriod.MONTHLY }
                            .testTag("share_period_monthly_btn")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.DateRange,
                                contentDescription = null,
                                tint = if (isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            AutoFitSingleLineText(
                                text = stringResource(R.string.share_period_monthly),
                                color = if (isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 13.5.sp,
                                minFontSize = 9.5.sp
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (!isMonthly) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { period = ShareCardPeriod.WEEKLY_7_DAYS }
                            .testTag("share_period_weekly_btn")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CalendarViewWeek,
                                contentDescription = null,
                                tint = if (!isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            AutoFitSingleLineText(
                                text = stringResource(R.string.share_period_weekly),
                                color = if (!isMonthly) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 13.5.sp,
                                minFontSize = 9.5.sp
                            )
                        }
                    }
                }
            }

            // Weekly / Custom Date Range Selector (visible in Weekly mode)
            AnimatedVisibility(visible = period == ShareCardPeriod.WEEKLY_7_DAYS) {
                val displayLocale = remember(langTag) { LanguageManager.localeForTag(LanguageManager.resolveSupportedTag(langTag)) }
                val formatShortDate = remember(displayLocale, isBnDigits) {
                    { isoDate: String ->
                        try {
                            val inSdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                            val outSdf = SimpleDateFormat("dd MMM yyyy", displayLocale)
                            val parsed = inSdf.parse(isoDate)
                            val formatted = if (parsed != null) outSdf.format(parsed) else isoDate
                            if (isBnDigits) LaborLawCalculator.toBengaliDigits(formatted) else LaborLawCalculator.toEnglishDigits(formatted)
                        } catch (_: Exception) {
                            isoDate
                        }
                    }
                }
                val isPreset7Days = !resolvedRange.isCustomRange

                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_weekly_range_panel")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AutoFitSingleLineText(
                                text = stringResource(
                                    R.string.share_range_days_count_fmt,
                                    LaborLawCalculator.formatNumber(selectedDaysCount.toDouble(), isBnDigits, 0)
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxFontSize = 12.5.sp,
                                minFontSize = 9.sp,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            FilterChip(
                                selected = isPreset7Days,
                                onClick = {
                                    customStartDate = defaultWeeklyRange.first
                                    customEndDate = defaultWeeklyRange.second
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    AutoFitSingleLineText(
                                        text = stringResource(R.string.share_range_preset_7_days),
                                        fontWeight = FontWeight.SemiBold,
                                        maxFontSize = 11.5.sp,
                                        minFontSize = 9.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("share_range_preset_7_days")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShareRangeDateField(
                                label = stringResource(R.string.share_range_from_label),
                                formattedDate = formatShortDate(resolvedRange.startDate),
                                onClick = { datePickerTarget = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_range_start_btn")
                            )
                            ShareRangeDateField(
                                label = stringResource(R.string.share_range_to_label),
                                formattedDate = formatShortDate(resolvedRange.endDate),
                                onClick = { datePickerTarget = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_range_end_btn")
                            )
                        }
                    }
                }
            }

            // Live Card Visual Preview
            ShareCardPreviewBox(
                data = cardData,
                isBnDigits = isBnDigits
            )

            if (!cardData.hasEntries) {
                Text(
                    text = stringResource(R.string.share_card_no_entries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Share Action Buttons: Share Image (PNG) + Share Text
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.gridGap)
            ) {
                Button(
                    onClick = {
                        if (!isRenderingBitmap) {
                            isRenderingBitmap = true
                            coroutineScope.launch {
                                try {
                                    val uri = ShareSummaryCardGenerator.renderCardBitmapAndGetUri(
                                        context = context,
                                        data = cardData,
                                        langTag = langTag
                                    )
                                    if (uri != null) {
                                        val lctx = LanguageManager.getLocalizedContext(context, langTag)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                ShareSummaryCardGenerator.formatSharePlainText(context, cardData, langTag)
                                            )
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(sendIntent, lctx.getString(R.string.share_slip_chooser))
                                        )
                                    }
                                } finally {
                                    isRenderingBitmap = false
                                }
                            }
                        }
                    },
                    enabled = !isRenderingBitmap,
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("share_as_image_btn")
                ) {
                    if (isRenderingBitmap) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.share_as_image_btn),
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 13.5.sp,
                        minFontSize = 9.5.sp
                    )
                }

                OutlinedButton(
                    onClick = {
                        val lctx = LanguageManager.getLocalizedContext(context, langTag)
                        val txt = ShareSummaryCardGenerator.formatSharePlainText(context, cardData, langTag)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, txt)
                        }
                        context.startActivity(
                            Intent.createChooser(sendIntent, lctx.getString(R.string.share_slip_chooser))
                        )
                    },
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("share_as_text_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.share_as_text_btn),
                        fontWeight = FontWeight.SemiBold,
                        maxFontSize = 13.5.sp,
                        minFontSize = 9.5.sp
                    )
                }
            }
        }
    }

    val activePickerTarget = datePickerTarget
    if (activePickerTarget != null) {
        val currentTargetDate = if (activePickerTarget == 0) resolvedRange.startDate else resolvedRange.endDate
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = parseDateToUtcMillis(currentTargetDate) ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        if (millis != null) {
                            val picked = formatUtcMillisToDate(millis)
                            if (activePickerTarget == 0) {
                                if (picked > resolvedRange.endDate) {
                                    customStartDate = resolvedRange.endDate
                                    customEndDate = picked
                                    AppToastManager.showInfo(swappedToastText)
                                } else {
                                    customStartDate = picked
                                    customEndDate = resolvedRange.endDate
                                }
                            } else {
                                if (picked < resolvedRange.startDate) {
                                    customStartDate = picked
                                    customEndDate = resolvedRange.startDate
                                    AppToastManager.showInfo(swappedToastText)
                                } else {
                                    customStartDate = resolvedRange.startDate
                                    customEndDate = picked
                                }
                            }
                        }
                        datePickerTarget = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.ok), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { datePickerTarget = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = if (activePickerTarget == 0) {
                            stringResource(R.string.share_range_from_label)
                        } else {
                            stringResource(R.string.share_range_to_label)
                        },
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    }
}

@Composable
private fun ShareRangeDateField(
    label: String,
    formattedDate: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                AutoFitSingleLineText(
                    text = label,
                    maxFontSize = 10.5.sp,
                    minFontSize = 8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AutoFitSingleLineText(
                    text = formattedDate,
                    maxFontSize = 12.5.sp,
                    minFontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ShareCardPreviewBox(
    data: ShareSummaryCardData,
    isBnDigits: Boolean
) {
    val spacing = ResponsiveUtils.rememberAppSpacing()
    Surface(
        shape = RoundedCornerShape(spacing.heroRadius),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("share_card_preview")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(EmeraldHeroStartLight, EmeraldHeroEndLight)
                        )
                    )
                    .padding(spacing.cardPadding)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AutoFitSingleLineText(
                        text = data.companyName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 16.sp,
                        minFontSize = 11.sp
                    )
                    val subtitle = when {
                        data.period == ShareCardPeriod.MONTHLY -> stringResource(R.string.share_card_subtitle_monthly)
                        data.isCustomRange -> stringResource(R.string.share_card_subtitle_custom)
                        else -> stringResource(R.string.share_card_subtitle_weekly)
                    }
                    val displayPeriodLabel = if (isBnDigits) {
                        LaborLawCalculator.toBengaliDigits(data.periodLabel)
                    } else {
                        data.periodLabel
                    }
                    Text(
                        text = subtitle,
                        color = Color(0xFFD1FAE5),
                        fontSize = 12.sp
                    )
                    Text(
                        text = stringResource(R.string.share_card_date_range_fmt, displayPeriodLabel),
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (data.workerName.isNotBlank()) {
                    AutoFitSingleLineText(
                        text = if (data.designation.isNotBlank()) "${data.workerName} • ${data.designation}" else data.workerName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxFontSize = 14.sp,
                        minFontSize = 10.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewKpiCell(
                        label = stringResource(R.string.total_days_label),
                        value = "${LaborLawCalculator.formatNumber(data.workDays.toDouble(), isBnDigits, 0)} ${stringResource(R.string.days_unit)}",
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    PreviewKpiCell(
                        label = stringResource(R.string.total_ot_hours),
                        value = "${LaborLawCalculator.formatNumber(data.otHours, isBnDigits)} ${stringResource(R.string.hours_unit)}",
                        valueColor = NightBlue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreviewKpiCell(
                        label = stringResource(R.string.ot_amount_label),
                        value = LaborLawCalculator.formatCurrency(data.otAmount, isBnDigits),
                        valueColor = SuccessGreen,
                        modifier = Modifier.weight(1f)
                    )
                    PreviewKpiCell(
                        label = stringResource(R.string.pdf_kpi_total_deductions),
                        value = if (data.deductionAmount > 0.0) {
                            "- ${LaborLawCalculator.formatCurrency(data.deductionAmount, isBnDigits)}"
                        } else {
                            LaborLawCalculator.formatCurrency(0.0, isBnDigits)
                        },
                        valueColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }

                val extras = com.example.util.calculation.CalculationEngine.calculateShareCardExtrasTotal(
                    allowancesAndExtras = data.allowancesAndExtras,
                    pieceAmount = data.pieceAmount,
                    bonusAmount = data.bonusAmount
                )
                if (extras > 0.0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_section_earnings_allowances),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "+ ${LaborLawCalculator.formatCurrency(extras, isBnDigits)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = SuccessGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (data.period == ShareCardPeriod.MONTHLY) {
                                stringResource(R.string.net_payable_salary)
                            } else {
                                stringResource(R.string.pdf_kpi_total_earnings)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen
                        )
                        AutoFitSingleLineText(
                            text = LaborLawCalculator.formatCurrency(data.headlineAmount, isBnDigits),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SuccessGreen,
                            maxFontSize = 17.sp,
                            minFontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewKpiCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 11.sp,
                minFontSize = 8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(3.dp))
            AutoFitSingleLineText(
                text = value,
                maxFontSize = 14.5.sp,
                minFontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor
            )
        }
    }
}
