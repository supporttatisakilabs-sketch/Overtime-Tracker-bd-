package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.example.util.LanguageManager
import com.example.util.PdfDataAvailabilityChecker
import com.example.util.PdfMultiScopeGenerator
import com.example.util.PdfReportAggregator
import com.example.util.PdfSlipGenerator
import com.example.util.RemoteAppConfigManager
import com.example.util.ResponsiveUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated full-screen destination housing PDF Download, Festival Bonus,
 * Personal Budget, and Annual Analytics cards previously nested inside PieceRateScreen.
 * Uses the exact same data models, item keys, testTags, and ad/download lifecycle safety.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfDownloadHubScreen(
    selectedMonth: String,
    profile: UserProfile,
    summary: MonthlySummaryState,
    lang: String,
    otRecords: List<OvertimeRecord> = emptyList(),
    pieceRecords: List<PieceRateRecord> = emptyList(),
    deductions: List<DeductionRecord> = emptyList(),
    allOtRecords: List<OvertimeRecord> = emptyList(),
    allPieceRecords: List<PieceRateRecord> = emptyList(),
    allDeductions: List<DeductionRecord> = emptyList(),
    allMonthSettings: List<MonthlySalarySettings> = emptyList(),
    festivalBonusesByMonth: Map<String, FestivalBonusEntry> = emptyMap(),
    onSaveFestivalBonus: (FestivalBonusEntry) -> Unit = {},
    onRemoveFestivalBonus: (String) -> Unit = {},
    onSelectMonth: (String) -> Unit = {},
    onSetMonthLock: (Boolean) -> Unit = {},
    onOpenShareCard: () -> Unit = {},
    personalExpenses: List<PersonalExpenseRecord> = emptyList(),
    clearedMonths: Set<String> = emptySet(),
    onRestoreMonthFromProfile: () -> Unit = {},
    onBackClick: () -> Unit = {},
    applyTopStatusBarInsets: Boolean = true,
    applyBottomNavInsets: Boolean = true
) {
    val context = LocalContext.current
    val spacing = ResponsiveUtils.rememberAppSpacing()
    val isBnDigits = LanguageManager.isBengaliDigits(lang)
    val initialShowPersonalExpense = remember { AppCustomizeManager.getShowPersonalExpenseCard(context) }
    val showPersonalExpenseCard by AppCustomizeManager.showPersonalExpenseCardFlow.collectAsStateWithLifecycle(
        initialValue = initialShowPersonalExpense
    )

    var showLockedInfoDialog by remember { mutableStateOf(false) }
    var showUnlockConfirmDialog by remember { mutableStateOf(false) }
    val currentCalendarYm = remember {
        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
    }
    val isPastMonth = selectedMonth < currentCalendarYm
    val isCurrentSelectionCleared = summary.isMonthCleared || (selectedMonth in clearedMonths)

    val coroutineScope = rememberCoroutineScope()
    var isGeneratingPdf by remember { mutableStateOf(false) }
    var isPreparingPdfAd by remember { mutableStateOf(false) }
    var activePdfDownloadJob by remember { mutableStateOf<Job?>(null) }
    var debugAdDiagnostic by remember { mutableStateOf<String?>(null) }

    val selectedMonthHasExportableData = remember(
        selectedMonth,
        clearedMonths,
        summary,
        otRecords,
        pieceRecords,
        deductions,
        allOtRecords,
        allPieceRecords,
        allDeductions,
        festivalBonusesByMonth
    ) {
        val monthOt = allOtRecords.filter { it.date.startsWith(selectedMonth) }
            .ifEmpty { if (selectedMonth !in clearedMonths) otRecords else emptyList() }
        val monthPiece = allPieceRecords.filter { it.date.startsWith(selectedMonth) }
            .ifEmpty { if (selectedMonth !in clearedMonths) pieceRecords else emptyList() }
        val monthDed = allDeductions.filter { it.date.startsWith(selectedMonth) }
            .ifEmpty { if (selectedMonth !in clearedMonths) deductions else emptyList() }
        val bonusEntry = festivalBonusesByMonth[selectedMonth]
        val bonusAmount = when {
            bonusEntry != null && bonusEntry.isEnabled && bonusEntry.customAmount > 0.0 -> bonusEntry.customAmount
            bonusEntry != null && bonusEntry.isEnabled -> maxOf(summary.festivalBonus, 1.0)
            else -> summary.festivalBonus
        }
        PdfDataAvailabilityChecker.hasMonthlyData(
            isMonthCleared = (selectedMonth in clearedMonths) || summary.isMonthCleared,
            otRecords = monthOt,
            pieceRecords = monthPiece,
            deductions = monthDed,
            festivalBonusAmount = bonusAmount
        )
    }

    LaunchedEffect(selectedMonth, selectedMonthHasExportableData) {
        if (!selectedMonthHasExportableData) return@LaunchedEffect
        delay(InterstitialAdGatePolicy.PRELOAD_DEBOUNCE_MS)
        GeneralInterstitialAdManager.preloadOnPaySlipIfEligible(context)
    }

    DisposableEffect(Unit) {
        onDispose { activePdfDownloadJob?.cancel() }
    }

    BackHandler(enabled = isPreparingPdfAd) {
        activePdfDownloadJob?.cancel()
        isPreparingPdfAd = false
    }

    BackHandler(enabled = !isPreparingPdfAd) {
        onBackClick()
    }

    val topBarInsets = if (applyTopStatusBarInsets) {
        WindowInsets.statusBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    } else {
        WindowInsets(0, 0, 0, 0)
    }

    val contentInsets = if (applyBottomNavInsets) {
        WindowInsets.navigationBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    } else {
        WindowInsets(0, 0, 0, 0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("pdf_download_hub_screen")
    ) {
        Scaffold(
            contentWindowInsets = contentInsets,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(topBarInsets)
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (isPreparingPdfAd) {
                                    activePdfDownloadJob?.cancel()
                                    isPreparingPdfAd = false
                                } else {
                                    onBackClick()
                                }
                            },
                            modifier = Modifier.testTag("pdf_hub_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        AutoFitSingleLineText(
                            text = stringResource(R.string.tab_pay_slip),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxFontSize = spacing.adaptiveSp(20f, 18f, 16f),
                            minFontSize = 13.sp,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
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
                            if (!RemoteAppConfigManager.remoteFlags.value.featurePdfExportEnabled) {
                                val lctx = LanguageManager.getLocalizedContext(context, lang)
                                AppToastManager.showInfo(lctx.getString(R.string.remote_feature_pdf_paused_toast))
                                return@PdfDownloadHubCard
                            }
                            if (!isGeneratingPdf && !isPreparingPdfAd) {
                                activePdfDownloadJob = coroutineScope.launch {
                                    try {
                                        val useLiveSummary = targetMonth == selectedMonth &&
                                            targetMonth !in clearedMonths &&
                                            allOtRecords.isEmpty() &&
                                            allPieceRecords.isEmpty() &&
                                            allDeductions.isEmpty()
                                        val isTargetMonthCleared = targetMonth in clearedMonths ||
                                            (targetMonth == selectedMonth && summary.isMonthCleared)

                                        if (useLiveSummary) {
                                            val hasData = PdfDataAvailabilityChecker.hasMonthlyData(
                                                isMonthCleared = isTargetMonthCleared,
                                                otRecords = otRecords,
                                                pieceRecords = pieceRecords,
                                                deductions = deductions,
                                                festivalBonusAmount = summary.festivalBonus
                                            )
                                            if (!hasData) {
                                                val lctx = LanguageManager.getLocalizedContext(context, lang)
                                                AppToastManager.showInfo(lctx.getString(R.string.pdf_no_data_found_toast))
                                                return@launch
                                            }
                                            val outcome = GeneralInterstitialAdManager.showIfEligibleAndAwaitDismiss(
                                                context = context,
                                                onPreparingChanged = { preparing -> isPreparingPdfAd = preparing }
                                            )
                                            val diagMsg = InterstitialAdGatePolicy.formatDebugDiagnostic(outcome)
                                            debugAdDiagnostic = diagMsg
                                            diagMsg?.let { AppToastManager.showInfo(it) }
                                            isGeneratingPdf = true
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
                                            val hasData = PdfDataAvailabilityChecker.hasMonthlyData(
                                                isMonthCleared = isTargetMonthCleared || payload.summary.isMonthCleared,
                                                otRecords = payload.otRecords,
                                                pieceRecords = payload.pieceRecords,
                                                deductions = payload.deductions,
                                                festivalBonusAmount = payload.summary.festivalBonus
                                            )
                                            if (!hasData) {
                                                val lctx = LanguageManager.getLocalizedContext(context, lang)
                                                AppToastManager.showInfo(lctx.getString(R.string.pdf_no_data_found_toast))
                                                return@launch
                                            }
                                            val outcome = GeneralInterstitialAdManager.showIfEligibleAndAwaitDismiss(
                                                context = context,
                                                onPreparingChanged = { preparing -> isPreparingPdfAd = preparing }
                                            )
                                            val diagMsg = InterstitialAdGatePolicy.formatDebugDiagnostic(outcome)
                                            debugAdDiagnostic = diagMsg
                                            diagMsg?.let { AppToastManager.showInfo(it) }
                                            isGeneratingPdf = true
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
                            if (!RemoteAppConfigManager.remoteFlags.value.featurePdfExportEnabled) {
                                val lctx = LanguageManager.getLocalizedContext(context, lang)
                                AppToastManager.showInfo(lctx.getString(R.string.remote_feature_pdf_paused_toast))
                                return@PdfDownloadHubCard
                            }
                            if (!isGeneratingPdf && !isPreparingPdfAd) {
                                activePdfDownloadJob = coroutineScope.launch {
                                    try {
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
                                        if (!PdfDataAvailabilityChecker.hasDateRangeData(payload)) {
                                            val lctx = LanguageManager.getLocalizedContext(context, lang)
                                            AppToastManager.showInfo(lctx.getString(R.string.pdf_no_data_found_toast))
                                            return@launch
                                        }
                                        val outcome = GeneralInterstitialAdManager.showIfEligibleAndAwaitDismiss(
                                            context = context,
                                            onPreparingChanged = { preparing -> isPreparingPdfAd = preparing }
                                        )
                                        val diagMsg = InterstitialAdGatePolicy.formatDebugDiagnostic(outcome)
                                        debugAdDiagnostic = diagMsg
                                        diagMsg?.let { AppToastManager.showInfo(it) }
                                        isGeneratingPdf = true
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
                            if (!RemoteAppConfigManager.remoteFlags.value.featurePdfExportEnabled) {
                                val lctx = LanguageManager.getLocalizedContext(context, lang)
                                AppToastManager.showInfo(lctx.getString(R.string.remote_feature_pdf_paused_toast))
                                return@PdfDownloadHubCard
                            }
                            if (!isGeneratingPdf && !isPreparingPdfAd) {
                                activePdfDownloadJob = coroutineScope.launch {
                                    try {
                                        val effectiveAllOt = allOtRecords.ifEmpty { otRecords }
                                        val effectiveAllPiece = allPieceRecords.ifEmpty { pieceRecords }
                                        val effectiveAllDed = allDeductions.ifEmpty { deductions }
                                        val goalAmount = AppCustomizeManager.getAnnualIncomeGoal(context, targetYear)
                                        val metrics = AnnualAnalyticsAggregator.aggregateYear(
                                            targetYear = targetYear,
                                            currentCalendarYm = currentCalendarYm,
                                            profile = profile,
                                            allMonthSettings = allMonthSettings,
                                            allOtRecords = effectiveAllOt,
                                            allPieceRecords = effectiveAllPiece,
                                            allDeductions = effectiveAllDed,
                                            festivalBonusesByMonth = festivalBonusesByMonth,
                                            clearedMonths = clearedMonths
                                        )
                                        if (!PdfDataAvailabilityChecker.hasAnnualData(
                                                targetYear = targetYear,
                                                allOtRecords = effectiveAllOt,
                                                allPieceRecords = effectiveAllPiece,
                                                allDeductions = effectiveAllDed,
                                                annualMetrics = metrics,
                                                clearedMonths = clearedMonths
                                            )
                                        ) {
                                            val lctx = LanguageManager.getLocalizedContext(context, lang)
                                            AppToastManager.showInfo(lctx.getString(R.string.pdf_no_data_found_toast))
                                            return@launch
                                        }
                                        val outcome = GeneralInterstitialAdManager.showIfEligibleAndAwaitDismiss(
                                            context = context,
                                            onPreparingChanged = { preparing -> isPreparingPdfAd = preparing }
                                        )
                                        val diagMsg = InterstitialAdGatePolicy.formatDebugDiagnostic(outcome)
                                        debugAdDiagnostic = diagMsg
                                        diagMsg?.let { AppToastManager.showInfo(it) }
                                        isGeneratingPdf = true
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
