package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PersonalExpenseRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.components.AnnualAnalyticsChartCard
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.ClearedMonthWarningBanner
import com.example.ui.components.FestivalBonusPaySlipCard
import com.example.ui.components.PaySlipPersonalBudgetCard
import com.example.ui.components.PaySlipSectionHeader
import com.example.ui.components.PdfDownloadHubCard
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.AppCustomizeManager
import com.example.util.AppToastManager
import com.example.util.FestivalBonusEntry
import com.example.util.GeneralInterstitialAdManager
import com.example.util.InterstitialAdGatePolicy
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.PdfMultiScopeGenerator
import com.example.util.PdfReportAggregator
import com.example.util.PdfSlipGenerator
import com.example.util.ResponsiveUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PieceRateScreen(
    selectedMonth: String,
    pieceRecords: List<PieceRateRecord>,
    profile: UserProfile,
    summary: MonthlySummaryState,
    lang: String,
    onAddPieceClick: () -> Unit,
    onDeletePieceClick: (Long) -> Unit,
    onSetMonthLock: (Boolean) -> Unit = {},
    requestedSubTab: Int? = null,
    requestedSubTabTriggerId: Int = 0,
    onConsumeRequestedSubTab: () -> Unit = {},
    otRecords: List<OvertimeRecord> = emptyList(),
    deductions: List<DeductionRecord> = emptyList(),
    allOtRecords: List<OvertimeRecord> = emptyList(),
    allPieceRecords: List<PieceRateRecord> = emptyList(),
    allDeductions: List<DeductionRecord> = emptyList(),
    allMonthSettings: List<MonthlySalarySettings> = emptyList(),
    festivalBonusesByMonth: Map<String, FestivalBonusEntry> = emptyMap(),
    onSaveFestivalBonus: (FestivalBonusEntry) -> Unit = {},
    onRemoveFestivalBonus: (String) -> Unit = {},
    onSelectMonth: (String) -> Unit = {},
    onOpenShareCard: () -> Unit = {},
    personalExpenses: List<PersonalExpenseRecord> = emptyList(),
    clearedMonths: Set<String> = emptySet(),
    onRestoreMonthFromProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(lang)
    val initialShowPersonalExpense = remember { AppCustomizeManager.getShowPersonalExpenseCard(context) }
    val showPersonalExpenseCard by AppCustomizeManager.showPersonalExpenseCardFlow.collectAsStateWithLifecycle(
        initialValue = initialShowPersonalExpense
    )
    var selectedTab by remember { mutableStateOf(0) } // 0: Piece Rate, 1: Pay Slip
    var lastHandledSubTabTriggerId by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedSubTabTriggerId) {
        if (requestedSubTabTriggerId > 0 && requestedSubTabTriggerId != lastHandledSubTabTriggerId) {
            lastHandledSubTabTriggerId = requestedSubTabTriggerId
            if (requestedSubTab != null) {
                selectedTab = requestedSubTab.coerceIn(0, 1)
            }
            onConsumeRequestedSubTab()
        }
    }
    var showLockedInfoDialog by remember { mutableStateOf(false) }
    var showUnlockConfirmDialog by remember { mutableStateOf(false) }
    val currentCalendarYm = remember {
        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
    }
    val isPastMonth = selectedMonth < currentCalendarYm
    val isCurrentSelectionCleared = summary.isMonthCleared || (selectedMonth in clearedMonths)

    val pieceTotals = com.example.util.calculation.CalculationEngine.summarizePieceRateTotals(pieceRecords)
    val totalPieces = pieceTotals.totalPieces
    val totalPieceAmount = pieceTotals.totalAmount
    var itemToDelete by remember { mutableStateOf<PieceRateRecord?>(null) }
    val coroutineScope = rememberCoroutineScope()
    var isGeneratingPdf by remember { mutableStateOf(false) }
    var isPreparingPdfAd by remember { mutableStateOf(false) }
    var activePdfDownloadJob by remember { mutableStateOf<Job?>(null) }
    var debugAdDiagnostic by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedTab, selectedMonth) {
        if (selectedTab == 1) {
            delay(InterstitialAdGatePolicy.PRELOAD_DEBOUNCE_MS)
            GeneralInterstitialAdManager.preloadOnPaySlipIfEligible(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose { activePdfDownloadJob?.cancel() }
    }

    BackHandler(enabled = isPreparingPdfAd) {
        activePdfDownloadJob?.cancel()
        isPreparingPdfAd = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (selectedTab == 0 && !summary.isLocked && !isCurrentSelectionCleared) {
                FloatingActionButton(
                    onClick = onAddPieceClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_piece_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_piece))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("piece_rate_screen")
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.tab_piece_rate_ledger),
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(14.5f, 13f, 11.5f),
                            minFontSize = 8.5.sp
                        )
                    },
                    icon = { Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(spacing.iconLg)) },
                    modifier = Modifier.testTag("piece_tab_button")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.tab_pay_slip),
                            fontWeight = FontWeight.Bold,
                            maxFontSize = spacing.adaptiveSp(14.5f, 13f, 11.5f),
                            minFontSize = 8.5.sp
                        )
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(spacing.iconLg)) },
                    modifier = Modifier.testTag("slip_tab_button")
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = spacing.screenContentWithFab,
                    verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
                ) {
                    if (isCurrentSelectionCleared) {
                        item(key = "piece_cleared_month_banner") {
                            ClearedMonthWarningBanner(
                                onRestoreMonthFromProfile = onRestoreMonthFromProfile,
                                bannerTestTag = "piece_cleared_month_banner",
                                restoreButtonTestTag = "piece_restore_month_button"
                            )
                        }
                    } else if (isPastMonth) {
                        item {
                            PastMonthLockBanner(
                                selectedMonth = selectedMonth,
                                isLocked = summary.isLocked,
                                onUnlockClick = { showUnlockConfirmDialog = true },
                                onLockClick = { onSetMonthLock(true) },
                                modifier = Modifier.testTag("piece_locked_banner")
                            )
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(spacing.heroRadius),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(spacing.cardPadding)) {
                                AutoFitSingleLineText(
                                    text = stringResource(R.string.piece_rate_summary_fmt, selectedMonth),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxFontSize = spacing.adaptiveSp(17f, 15f, 13.5f),
                                    minFontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.height(spacing.rowGapSm))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.rowGapMd)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        AutoFitSingleLineText(
                                            text = stringResource(R.string.total_produced_pieces),
                                            maxFontSize = spacing.adaptiveSp(12.5f, 11f, 10f),
                                            minFontSize = 8.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                        AutoFitSingleLineText(
                                            text = "${LaborLawCalculator.formatNumber(totalPieces.toDouble(), isBnDigits, 0)} ${stringResource(R.string.pieces_unit)}",
                                            fontWeight = FontWeight.Bold,
                                            maxFontSize = spacing.adaptiveSp(18f, 16f, 14.5f),
                                            minFontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        AutoFitSingleLineText(
                                            text = stringResource(R.string.total_piece_income),
                                            maxFontSize = spacing.adaptiveSp(12.5f, 11f, 10f),
                                            minFontSize = 8.sp,
                                            textAlign = TextAlign.End,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                        AutoFitSingleLineText(
                                            text = LaborLawCalculator.formatCurrency(totalPieceAmount, isBnDigits),
                                            fontWeight = FontWeight.Bold,
                                            maxFontSize = spacing.adaptiveSp(18f, 16f, 14.5f),
                                            minFontSize = 10.sp,
                                            textAlign = TextAlign.End,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (pieceRecords.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = spacing.emptyStateVertical),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.Layers,
                                        contentDescription = null,
                                        modifier = Modifier.size(spacing.avatarSize),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    )
                                    Spacer(modifier = Modifier.height(spacing.rowGapMd))
                                    Text(
                                        text = stringResource(R.string.no_piece_records_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(spacing.rowGapSm))
                                    Text(
                                        text = stringResource(R.string.no_piece_records_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(pieceRecords, key = { it.id }) { item ->
                            Card(
                                shape = RoundedCornerShape(spacing.cardRadius),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(spacing.listItemPadding),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = spacing.rowGapSm)) {
                                        AutoFitSingleLineText(
                                            text = item.itemName,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxFontSize = spacing.adaptiveSp(16.5f, 14.5f, 13.5f),
                                            minFontSize = 10.sp
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.piece_item_meta_fmt,
                                                item.date,
                                                LaborLawCalculator.formatNumber(item.pieceCount.toDouble(), isBnDigits, 0),
                                                LaborLawCalculator.formatCurrency(item.ratePerPiece, isBnDigits)
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (item.note.isNotBlank()) {
                                            Text(
                                                text = item.note,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AutoFitSingleLineText(
                                            text = LaborLawCalculator.formatCurrency(item.totalAmount, isBnDigits),
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxFontSize = spacing.adaptiveSp(16.5f, 14.5f, 13.5f),
                                            minFontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (!summary.isLocked) {
                                            IconButton(onClick = { itemToDelete = item }) {
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = stringResource(R.string.cd_delete),
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(spacing.iconLg)
                                                )
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.width(spacing.rowGapSm))
                                            Surface(
                                                shape = RoundedCornerShape(spacing.badgeRadius),
                                                color = MaterialTheme.colorScheme.surfaceVariant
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
                                                    Spacer(modifier = Modifier.width(2.dp))
                                                    AutoFitSingleLineText(
                                                        text = stringResource(R.string.locked),
                                                        maxFontSize = 10.sp,
                                                        minFontSize = 7.5.sp,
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
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("payslip_lazy_column"),
                    contentPadding = spacing.screenContentNoFab,
                    verticalArrangement = Arrangement.spacedBy(spacing.sectionGap)
                ) {
                    if (isCurrentSelectionCleared) {
                        item(key = "payslip_cleared_month_banner") {
                            ClearedMonthWarningBanner(
                                onRestoreMonthFromProfile = onRestoreMonthFromProfile,
                                bannerTestTag = "payslip_cleared_month_banner",
                                restoreButtonTestTag = "payslip_restore_month_button"
                            )
                        }
                    }

                    item(key = "pay_slip_executive_hero") {
                        PdfDownloadHubCard(
                            selectedMonth = selectedMonth,
                            isMonthLocked = summary.isLocked,
                            isPastMonth = isPastMonth,
                            isMonthCleared = isCurrentSelectionCleared,
                            lang = lang,
                            isBnDigits = isBnDigits,
                            isGeneratingPdf = isGeneratingPdf,
                            isPreparingPdfAd = isPreparingPdfAd,
                            onSelectMonth = onSelectMonth,
                            onUnlockClick = { showUnlockConfirmDialog = true },
                            onLockClick = { onSetMonthLock(true) },
                            onRestoreMonthClick = onRestoreMonthFromProfile,
                            onDownloadMonthlyPdf = { targetMonth ->
                                if (!isGeneratingPdf && !isPreparingPdfAd) {
                                    activePdfDownloadJob = coroutineScope.launch {
                                        try {
                                            val outcome = GeneralInterstitialAdManager.showIfEligibleAndAwaitDismiss(
                                                context = context,
                                                onPreparingChanged = { preparing -> isPreparingPdfAd = preparing }
                                            )
                                            val diagMsg = InterstitialAdGatePolicy.formatDebugDiagnostic(outcome)
                                            debugAdDiagnostic = diagMsg
                                            diagMsg?.let { AppToastManager.showInfo(it) }

                                             isGeneratingPdf = true
                                            val useLiveSummary = targetMonth == selectedMonth &&
                                                targetMonth !in clearedMonths &&
                                                allOtRecords.isEmpty() &&
                                                allPieceRecords.isEmpty() &&
                                                allDeductions.isEmpty()
                                            if (useLiveSummary) {
                                                PdfSlipGenerator.generateAndDownloadPdf(
                                                    context = context,
                                                    profile = profile,
                                                    summary = summary,
                                                    selectedMonth = targetMonth,
                                                    langTag = lang,
                                                    otRecords = otRecords,
                                                    pieceRecords = pieceRecords,
                                                    deductions = deductions
                                                )
                                            } else {
                                                val payload = PdfReportAggregator.buildMonthlyPayload(
                                                    targetYearMonth = targetMonth,
                                                    currentCalendarYm = currentCalendarYm,
                                                    profile = profile,
                                                    allMonthSettings = allMonthSettings,
                                                    allOtRecords = allOtRecords.ifEmpty { if (targetMonth == selectedMonth) otRecords else emptyList() },
                                                    allPieceRecords = allPieceRecords.ifEmpty { if (targetMonth == selectedMonth) pieceRecords else emptyList() },
                                                    allDeductions = allDeductions.ifEmpty { if (targetMonth == selectedMonth) deductions else emptyList() },
                                                    festivalBonusesByMonth = festivalBonusesByMonth,
                                                    clearedMonths = clearedMonths
                                                )
                                                PdfSlipGenerator.generateAndDownloadPdf(
                                                    context = context,
                                                    profile = profile,
                                                    summary = payload.summary,
                                                    selectedMonth = payload.yearMonth,
                                                    langTag = lang,
                                                    otRecords = payload.otRecords,
                                                    pieceRecords = payload.pieceRecords,
                                                    deductions = payload.deductions
                                                )
                                            }
                                        } catch (_: CancellationException) {
                                            // Cancelled via Back press or navigation while loading ad
                                        } finally {
                                            isPreparingPdfAd = false
                                            isGeneratingPdf = false
                                            activePdfDownloadJob = null
                                        }
                                    }
                                }
                            },
                            onDownloadDateRangePdf = { startDate, endDate ->
                                if (!isGeneratingPdf && !isPreparingPdfAd) {
                                    activePdfDownloadJob = coroutineScope.launch {
                                        try {
                                            val outcome = GeneralInterstitialAdManager.showIfEligibleAndAwaitDismiss(
                                                context = context,
                                                onPreparingChanged = { preparing -> isPreparingPdfAd = preparing }
                                            )
                                            val diagMsg = InterstitialAdGatePolicy.formatDebugDiagnostic(outcome)
                                            debugAdDiagnostic = diagMsg
                                            diagMsg?.let { AppToastManager.showInfo(it) }

                                            isGeneratingPdf = true
                                            val payload = PdfReportAggregator.buildDateRangeStatementPayload(
                                                startDate = startDate,
                                                endDate = endDate,
                                                selectedMonthFallback = selectedMonth,
                                                profile = profile,
                                                fallbackSummary = summary,
                                                allMonthSettings = allMonthSettings,
                                                allOtRecords = allOtRecords.ifEmpty { otRecords },
                                                allPieceRecords = allPieceRecords.ifEmpty { pieceRecords },
                                                allDeductions = allDeductions.ifEmpty { deductions },
                                                clearedMonths = clearedMonths
                                            )
                                            PdfMultiScopeGenerator.generateDateRangeStatementPdf(
                                                context = context,
                                                profile = profile,
                                                payload = payload,
                                                langTag = lang
                                            )
                                        } catch (_: CancellationException) {
                                            // Cancelled cleanly
                                        } finally {
                                            isPreparingPdfAd = false
                                            isGeneratingPdf = false
                                            activePdfDownloadJob = null
                                        }
                                    }
                                }
                            },
                            onDownloadAnnualPdf = { targetYear ->
                                if (!isGeneratingPdf && !isPreparingPdfAd) {
                                    activePdfDownloadJob = coroutineScope.launch {
                                        try {
                                            val outcome = GeneralInterstitialAdManager.showIfEligibleAndAwaitDismiss(
                                                context = context,
                                                onPreparingChanged = { preparing -> isPreparingPdfAd = preparing }
                                            )
                                            val diagMsg = InterstitialAdGatePolicy.formatDebugDiagnostic(outcome)
                                            debugAdDiagnostic = diagMsg
                                            diagMsg?.let { AppToastManager.showInfo(it) }

                                            isGeneratingPdf = true
                                            val goalAmount = AppCustomizeManager.getAnnualIncomeGoal(context, targetYear)
                                            val metrics = AnnualAnalyticsAggregator.aggregateYear(
                                                targetYear = targetYear,
                                                currentCalendarYm = currentCalendarYm,
                                                profile = profile,
                                                allMonthSettings = allMonthSettings,
                                                allOtRecords = allOtRecords.ifEmpty { otRecords },
                                                allPieceRecords = allPieceRecords.ifEmpty { pieceRecords },
                                                allDeductions = allDeductions.ifEmpty { deductions },
                                                festivalBonusesByMonth = festivalBonusesByMonth,
                                                clearedMonths = clearedMonths
                                            )
                                            val insights = AnnualAnalyticsAggregator.computeInsights(
                                                metrics = metrics,
                                                annualGoalAmount = goalAmount
                                            )
                                            PdfMultiScopeGenerator.generateAnnualReportPdf(
                                                context = context,
                                                targetYear = targetYear,
                                                profile = profile,
                                                metrics = metrics,
                                                insights = insights,
                                                langTag = lang
                                            )
                                        } catch (_: CancellationException) {
                                            // Cancelled cleanly
                                        } finally {
                                            isPreparingPdfAd = false
                                            isGeneratingPdf = false
                                            activePdfDownloadJob = null
                                        }
                                    }
                                }
                            },
                            onOpenShareCard = onOpenShareCard,
                            debugAdDiagnostic = debugAdDiagnostic,
                            onOpenAdInspector = {
                                GeneralInterstitialAdManager.openAdInspector(context) { errorMsg ->
                                    if (!errorMsg.isNullOrBlank()) {
                                        debugAdDiagnostic = "Debug AdInspector: $errorMsg"
                                    }
                                }
                            }
                        )
                    }

                    item(key = "pay_slip_section_addons_header") {
                        PaySlipSectionHeader(
                            title = stringResource(R.string.payslip_dashboard_addons_title),
                            icon = Icons.Default.DashboardCustomize,
                            modifier = Modifier.testTag("payslip_section_addons_header")
                        )
                    }

                    item(key = "pay_slip_festival_bonus") {
                        FestivalBonusPaySlipCard(
                            yearMonth = selectedMonth,
                            existingEntry = festivalBonusesByMonth[selectedMonth],
                            basicSalary = summary.basicSalary,
                            grossSalary = summary.grossSalary,
                            isLocked = summary.isLocked,
                            isBnDigits = isBnDigits,
                            onLockedAttempt = { showLockedInfoDialog = true },
                            onSaveBonus = onSaveFestivalBonus,
                            onRemoveBonus = onRemoveFestivalBonus,
                            collapsible = true,
                            initiallyExpanded = false,
                            isMonthCleared = isCurrentSelectionCleared,
                            onRestoreMonthClick = onRestoreMonthFromProfile
                        )
                    }

                    if (showPersonalExpenseCard && personalExpenses.isNotEmpty()) {
                        item(key = "pay_slip_personal_budget") {
                            PaySlipPersonalBudgetCard(
                                factoryNetPay = summary.totalEstimatedEarnings,
                                personalExpenses = personalExpenses,
                                isBnDigits = isBnDigits,
                                collapsible = true,
                                initiallyExpanded = false
                            )
                        }
                    }

                    item(key = "pay_slip_section_annual_header") {
                        PaySlipSectionHeader(
                            title = stringResource(R.string.payslip_section_annual_analytics),
                            icon = Icons.Default.BarChart,
                            modifier = Modifier.testTag("payslip_section_annual_header")
                        )
                    }

                    item(key = "pay_slip_annual_analytics") {
                        AnnualAnalyticsChartCard(
                            selectedMonth = selectedMonth,
                            currentCalendarYm = currentCalendarYm,
                            profile = profile,
                            allMonthSettings = allMonthSettings,
                            allOtRecords = allOtRecords,
                            allPieceRecords = allPieceRecords,
                            allDeductions = allDeductions,
                            festivalBonusesByMonth = festivalBonusesByMonth,
                            lang = lang,
                            isBnDigits = isBnDigits,
                            onOpenMonth = onSelectMonth,
                            collapsible = true,
                            initiallyExpanded = false,
                            clearedMonths = clearedMonths
                        )
                    }
                }
            }
        }
    }

        AnimatedVisibility(
            visible = isPreparingPdfAd,
            enter = fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(120))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(spacing.dialogOuterPadding)
                    .testTag("pdf_ad_loading_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(spacing.heroRadius),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.dialogCardPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing.dialogInnerGap)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(spacing.avatarSize),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        AutoFitSingleLineText(
                            text = stringResource(R.string.pdf_preparing_ad_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxFontSize = 16.sp,
                            minFontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.pdf_preparing_ad_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    if (itemToDelete != null) {
        val deleting = itemToDelete!!
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text(stringResource(R.string.delete_piece_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.delete_piece_message_fmt,
                        deleting.itemName,
                        deleting.date
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePieceClick(deleting.id)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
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
