package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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
import com.example.ui.theme.SlateBorderDark
import com.example.ui.theme.SlateBorderLight
import com.example.ui.theme.SlateCardDark
import com.example.ui.theme.SlateCardLight
import com.example.ui.theme.SlateSubCardDark
import com.example.ui.theme.SlateSubCardLight
import com.example.util.AppToastManager
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.PdfReportAggregator
import com.example.util.PdfReportScope
import com.example.util.ResponsiveUtils
import com.example.util.ShareSummaryCardGenerator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PdfDownloadHubCard(
    selectedMonth: String,
    isMonthLocked: Boolean,
    isPastMonth: Boolean,
    isMonthCleared: Boolean = false,
    lang: String,
    isBnDigits: Boolean,
    isGeneratingPdf: Boolean,
    isPreparingPdfAd: Boolean,
    onSelectMonth: (String) -> Unit,
    onUnlockClick: () -> Unit,
    onLockClick: () -> Unit,
    onRestoreMonthClick: () -> Unit = {},
    onDownloadMonthlyPdf: (String) -> Unit,
    onDownloadDateRangePdf: (startDate: String, endDate: String) -> Unit,
    onDownloadAnnualPdf: (targetYear: String) -> Unit,
    onOpenShareCard: () -> Unit,
    debugAdDiagnostic: String? = null,
    onOpenAdInspector: () -> Unit = {},
    modifier: Modifier = Modifier
) {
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

    var activeScope by rememberSaveable { mutableStateOf(PdfReportScope.MONTHLY) }
    var showPdfNote by rememberSaveable { mutableStateOf(false) }

    // Date range state (auto-defaults to last 7 days anchored cleanly)
    val defaultWeeklyRange = remember(selectedMonth) {
        ShareSummaryCardGenerator.resolveWeeklyDateRange(selectedMonth)
    }
    var customStartDate by rememberSaveable(selectedMonth) { mutableStateOf(defaultWeeklyRange.first) }
    var customEndDate by rememberSaveable(selectedMonth) { mutableStateOf(defaultWeeklyRange.second) }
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
        PdfReportAggregator.countInclusiveDays(resolvedRange.startDate, resolvedRange.endDate)
    }

    // Annual report year state
    val initialYear = remember(selectedMonth) {
        selectedMonth.take(4).toIntOrNull() ?: 2026
    }
    var selectedYearInt by rememberSaveable(initialYear) { mutableIntStateOf(initialYear) }
    val selectedYearStr = selectedYearInt.toString()
    val formattedYearLabel = if (isBnDigits) LaborLawCalculator.toBengaliDigits(selectedYearStr) else selectedYearStr
    val formattedSelectedMonth = remember(selectedMonth, lang) {
        LanguageManager.formatYearMonth(selectedMonth, lang)
    }

    Card(
        shape = RoundedCornerShape(spacing.heroRadius),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pdf_download_hub_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Deep Emerald Executive PDF Header (Zero Salary / Zero Profile Numbers)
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
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = stringResource(R.string.pdf_hub_title),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.pdf_hub_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(17.5f, 16f, 14.5f),
                            minFontSize = 11.sp,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.pdf_hub_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = spacing.adaptiveSp(12f, 11f, 10.5f),
                            lineHeight = spacing.adaptiveSp(16f, 14.5f, 13.5f),
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.38f))
                    ) {
                        Text(
                            text = "A4 PDF",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // 2. Scope Selection + Period Config + Primary Download CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
            ) {
                AutoFitSingleLineText(
                    text = stringResource(R.string.pdf_scope_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxFontSize = 13.sp,
                    minFontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 3-Mode Segmented Scope Selector
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = subCardBg,
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PdfScopeChip(
                            label = stringResource(R.string.pdf_scope_monthly),
                            selected = activeScope == PdfReportScope.MONTHLY,
                            onClick = { activeScope = PdfReportScope.MONTHLY },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pdf_scope_monthly")
                        )
                        PdfScopeChip(
                            label = stringResource(R.string.pdf_scope_date_range),
                            selected = activeScope == PdfReportScope.DATE_RANGE,
                            onClick = { activeScope = PdfReportScope.DATE_RANGE },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pdf_scope_date_range")
                        )
                        PdfScopeChip(
                            label = stringResource(R.string.pdf_scope_full_year),
                            selected = activeScope == PdfReportScope.FULL_YEAR,
                            onClick = { activeScope = PdfReportScope.FULL_YEAR },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pdf_scope_full_year")
                        )
                    }
                }

                // Dynamic Selector Card for Chosen Scope
                Surface(
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    color = subCardBg,
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_scope_config_panel")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.subCardPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeScope) {
                            PdfReportScope.MONTHLY -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(
                                        onClick = {
                                            onSelectMonth(PdfReportAggregator.stepYearMonth(selectedMonth, -1))
                                        },
                                        modifier = Modifier.testTag("pdf_month_prev")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.cd_previous_month),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Spacer(modifier = Modifier.weight(1f))
                                        Icon(
                                            imageVector = Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        AutoFitSingleLineText(
                                            text = formattedSelectedMonth,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxFontSize = 15.5.sp,
                                            minFontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                    }

                                    IconButton(
                                        onClick = {
                                            onSelectMonth(PdfReportAggregator.stepYearMonth(selectedMonth, 1))
                                        },
                                        modifier = Modifier.testTag("pdf_month_next")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.cd_next_month),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.pdf_month_select_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    )
                                    if (isMonthCleared) {
                                        PdfMonthClearedChip(onRestoreClick = onRestoreMonthClick)
                                    } else {
                                        PdfMonthLockChip(
                                            isPastMonth = isPastMonth,
                                            isLocked = isMonthLocked,
                                            onUnlockClick = onUnlockClick,
                                            onLockClick = onLockClick
                                        )
                                    }
                                }
                            }

                            PdfReportScope.DATE_RANGE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PdfDatePickerButton(
                                        label = stringResource(R.string.share_range_from_label),
                                        dateText = formatHubShortDate(resolvedRange.startDate, lang),
                                        onClick = { datePickerTarget = 0 },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pdf_range_start_btn")
                                    )
                                    PdfDatePickerButton(
                                        label = stringResource(R.string.share_range_to_label),
                                        dateText = formatHubShortDate(resolvedRange.endDate, lang),
                                        onClick = { datePickerTarget = 1 },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pdf_range_end_btn")
                                    )
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val isDefault7Days = !resolvedRange.isCustomRange
                                    PdfRangePresetChip(
                                        label = stringResource(R.string.share_range_preset_7_days),
                                        selected = isDefault7Days,
                                        onClick = {
                                            customStartDate = defaultWeeklyRange.first
                                            customEndDate = defaultWeeklyRange.second
                                        },
                                        modifier = Modifier.testTag("pdf_preset_7_days")
                                    )
                                    val monthToTodayRange = remember(selectedMonth) {
                                        PdfReportAggregator.resolveMonthToTodayRange(selectedMonth)
                                    }
                                    val isMonthToToday = resolvedRange.startDate == monthToTodayRange.first &&
                                        resolvedRange.endDate == monthToTodayRange.second
                                    PdfRangePresetChip(
                                        label = stringResource(R.string.pdf_preset_this_month),
                                        selected = isMonthToToday,
                                        onClick = {
                                            customStartDate = monthToTodayRange.first
                                            customEndDate = monthToTodayRange.second
                                        },
                                        modifier = Modifier.testTag("pdf_preset_this_month")
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.share_range_days_count_fmt,
                                                LaborLawCalculator.formatNumber(selectedDaysCount.toDouble(), isBnDigits, 0)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = stringResource(R.string.pdf_range_select_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            PdfReportScope.FULL_YEAR -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(
                                        onClick = { selectedYearInt -= 1 },
                                        modifier = Modifier.testTag("pdf_year_prev")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.cd_previous_month),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Spacer(modifier = Modifier.weight(1f))
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        AutoFitSingleLineText(
                                            text = formattedYearLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxFontSize = 17.sp,
                                            minFontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                    }

                                    IconButton(
                                        onClick = { selectedYearInt += 1 },
                                        modifier = Modifier.testTag("pdf_year_next")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.cd_next_month),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Text(
                                    text = stringResource(R.string.pdf_year_select_hint, formattedYearLabel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = borderColor.copy(alpha = 0.7f))

                // Primary Action: Download PDF + Info Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            when (activeScope) {
                                PdfReportScope.MONTHLY -> onDownloadMonthlyPdf(selectedMonth)
                                PdfReportScope.DATE_RANGE -> onDownloadDateRangePdf(
                                    resolvedRange.startDate,
                                    resolvedRange.endDate
                                )
                                PdfReportScope.FULL_YEAR -> onDownloadAnnualPdf(selectedYearStr)
                            }
                        },
                        enabled = !isGeneratingPdf && !isPreparingPdfAd,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        contentPadding = spacing.compactButtonContentPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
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
                            maxFontSize = spacing.adaptiveSp(15f, 14f, 13f),
                            minFontSize = 10.sp
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        color = if (showPdfNote) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            subCardBg
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (showPdfNote) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else {
                                borderColor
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

                AnimatedVisibility(
                    visible = showPdfNote,
                    enter = expandVertically(animationSpec = tween(200)) + fadeIn(animationSpec = tween(160)),
                    exit = shrinkVertically(animationSpec = tween(160)) + fadeOut(animationSpec = tween(120))
                ) {
                    Surface(
                        shape = RoundedCornerShape(spacing.subCardRadius),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payslip_pdf_info_note")
                    ) {
                        Row(
                            modifier = Modifier.padding(spacing.subCardPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.pdf_info_note_v2),
                                fontSize = spacing.adaptiveSp(12f, 11f, 10.5f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = spacing.adaptiveSp(16.5f, 15f, 14f)
                            )
                        }
                    }
                }

                // Secondary Action: Visual Share Card (Retained per user preference)
                FilledTonalButton(
                    onClick = onOpenShareCard,
                    shape = RoundedCornerShape(spacing.subCardRadius),
                    contentPadding = spacing.compactButtonContentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.minTouchTarget)
                        .testTag("share_summary_card_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    AutoFitSingleLineText(
                        text = stringResource(R.string.share_summary_card_btn),
                        fontWeight = FontWeight.SemiBold,
                        maxFontSize = spacing.adaptiveSp(14f, 13f, 12f),
                        minFontSize = 9.5.sp
                    )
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
    }

    if (datePickerTarget != null) {
        val editingStart = datePickerTarget == 0
        val initialIso = if (editingStart) resolvedRange.startDate else resolvedRange.endDate
        val initialUtcMillis = parseHubDateToUtcMillis(initialIso)
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedMs = datePickerState.selectedDateMillis
                        if (pickedMs != null) {
                            val picked = formatHubUtcMillisToDate(pickedMs)
                            if (editingStart) {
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
                    }
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun PdfScopeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 12.5.sp,
                minFontSize = 9.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PdfDatePickerButton(
    label: String,
    dateText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 10.5.sp,
                minFontSize = 8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                AutoFitSingleLineText(
                    text = dateText,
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
private fun PdfRangePresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        AutoFitSingleLineText(
            text = label,
            maxFontSize = 11.5.sp,
            minFontSize = 8.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun PdfMonthClearedChip(
    onRestoreClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(
                onClickLabel = stringResource(R.string.home_cleared_restore_btn),
                onClick = onRestoreClick
            )
            .testTag("payslip_cleared_status_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.EventBusy,
                contentDescription = stringResource(R.string.pdf_cleared_month_badge),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(13.dp)
            )
            AutoFitSingleLineText(
                text = stringResource(R.string.pdf_cleared_month_badge),
                maxFontSize = 10.5.sp,
                minFontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun PdfMonthLockChip(
    isPastMonth: Boolean,
    isLocked: Boolean,
    onUnlockClick: () -> Unit,
    onLockClick: () -> Unit
) {
    val containerColor = when {
        isPastMonth && isLocked -> Color(0xFFF59E0B).copy(alpha = 0.16f)
        isPastMonth && !isLocked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    }
    val contentColor = when {
        isPastMonth && isLocked -> Color(0xFFB45309)
        else -> MaterialTheme.colorScheme.primary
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

    val mod = if (isPastMonth) {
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
        modifier = mod
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.payslip_cd_lock_status),
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            AutoFitSingleLineText(
                text = label,
                maxFontSize = 10.5.sp,
                minFontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

private fun formatHubShortDate(dateIso: String, langTag: String): String {
    return try {
        val resolvedTag = LanguageManager.resolveSupportedTag(langTag)
        val inSdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = inSdf.parse(dateIso) ?: return dateIso
        val outSdf = SimpleDateFormat("dd MMM yy", LanguageManager.localeForTag(resolvedTag))
        val formatted = outSdf.format(date)
        if (LanguageManager.isBengaliDigits(resolvedTag)) {
            LaborLawCalculator.toBengaliDigits(formatted)
        } else {
            LaborLawCalculator.toEnglishDigits(formatted)
        }
    } catch (_: Exception) {
        dateIso
    }
}

private fun parseHubDateToUtcMillis(dateIso: String): Long? {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        sdf.parse(dateIso)?.time
    } catch (_: Exception) {
        null
    }
}

private fun formatHubUtcMillisToDate(utcMillis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(utcMillis))
}
