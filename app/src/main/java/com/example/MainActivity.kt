package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTimeFilled
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.auth.AuthManager
import com.example.data.auth.findActivity
import com.example.data.model.OvertimeRecord
import com.example.receiver.MyFirebaseMessagingService
import com.example.receiver.ReminderScheduler
import com.example.ui.components.AdmobBanner
import com.example.ui.components.AppToastHost
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.FullscreenBlockingNoticeOverlay
import com.example.ui.components.FullscreenMaintenanceOverlay
import com.example.ui.components.InAppNoticeModalDialog
import com.example.util.AdOrchestrator
import com.example.util.AppToastManager
import com.example.util.NoticePriorityResolver
import com.example.util.RemoteAppConfigManager
import com.example.util.RemoteAppConfigPolicy
import com.example.util.UmpConsentManager
import com.example.ui.screens.AddPieceRateDialog
import com.example.ui.screens.FirstLaunchLanguageScreen
import com.example.ui.screens.ForceUpdateDialog
import com.example.ui.screens.GlobalSearchOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InfoHubScreen
import com.example.ui.screens.InitialPrivacyConsentDialog
import com.example.ui.screens.LanguagePickerBottomSheet
import com.example.ui.screens.MissingOtDetector
import com.example.ui.screens.MissingOtReminderDialog
import com.example.ui.screens.OtListScreen
import com.example.ui.screens.PdfDownloadHubScreen
import com.example.ui.screens.PieceRateScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QuickOtEntryDialog
import com.example.ui.screens.SalarySetupGuideDialog
import com.example.ui.screens.StealthCoverHost
import com.example.ui.screens.TargetGoalDialog
import com.example.ui.screens.launchSafeDialer
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.OvertimeViewModel
import com.example.util.AppUpdateChecker
import com.example.util.AppUpdateInfo
import com.example.util.GlobalSearchDestination
import com.example.util.GlobalSearchEngine
import com.example.util.InfoHubWorkspace
import com.example.util.LanguageManager
import com.example.util.MonthLockPolicy
import com.example.util.NetworkMonitor
import com.example.util.PostBootPrompt
import com.example.util.PostBootPromptInput
import com.example.util.PrivacySecurityManager
import com.example.util.ResponsiveUtils
import com.example.util.SalaryOnboardingPolicy
import com.example.util.ScreenDensityTier
import com.example.ui.components.ShareSummaryCardBottomSheet
import com.example.util.ShareCardPeriod
import com.example.util.SignInRestoreGateStage
import com.example.util.StartupCoordinator
import com.example.util.StartupCoordinatorInput
import com.example.util.StartupPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val openQuickOtTrigger = mutableStateOf(false)
    private val userLeaveTrigger = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ensure FLAG_SECURE is never kept from prior versions (prevents black screens)
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (intent?.getBooleanExtra("OPEN_QUICK_OT", false) == true) {
            openQuickOtTrigger.value = true
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = AndroidColor.TRANSPARENT,
                darkScrim = AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = AndroidColor.TRANSPARENT,
                darkScrim = AndroidColor.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            MyApplicationTheme {
                OvertimeApp(
                    openQuickOtTrigger = openQuickOtTrigger.value,
                    onResetQuickOtTrigger = { openQuickOtTrigger.value = false },
                    userLeaveTrigger = userLeaveTrigger.intValue
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("OPEN_QUICK_OT", false)) {
            openQuickOtTrigger.value = true
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        userLeaveTrigger.intValue += 1
    }
}

@Composable
fun OvertimeApp(
    viewModel: OvertimeViewModel = viewModel(),
    openQuickOtTrigger: Boolean = false,
    onResetQuickOtTrigger: () -> Unit = {},
    userLeaveTrigger: Int = 0
) {
    val isInitialSyncComplete by viewModel.isInitialSyncComplete.collectAsStateWithLifecycle()
    val isSilentAuthCheckComplete by viewModel.isSilentAuthCheckComplete.collectAsStateWithLifecycle()
    val isProfileLoaded by viewModel.isProfileLoaded.collectAsStateWithLifecycle()
    val isUpdateCheckSettled by viewModel.isUpdateCheckSettled.collectAsStateWithLifecycle()
    val appUpdateInfoState by viewModel.appUpdateInfo.collectAsStateWithLifecycle()
    val currentUpdate = appUpdateInfoState
    val isFirstLaunchLanguageConfirmed by viewModel.isFirstLaunchLanguageConfirmed.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableIntStateOf(0) } // 0: Home, 1: OT List, 2: Piece & Slip, 3: Info, 4: Profile

    val selectedMonth by viewModel.selectedYearMonth.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isSalaryConfigured by viewModel.isEffectiveSalaryConfigured.collectAsStateWithLifecycle()
    val hasDismissedModeGuide by viewModel.hasDismissedModeGuide.collectAsStateWithLifecycle()
    val syncDiagnostics by viewModel.syncDiagnostics.collectAsStateWithLifecycle()
    val otRecords by viewModel.monthlyOtRecords.collectAsStateWithLifecycle()
    val allOtRecords by viewModel.allOvertimeRecords.collectAsStateWithLifecycle()
    val previousMonthSettings by viewModel.previousMonthSettings.collectAsStateWithLifecycle()
    val currentMonthSettings by viewModel.currentMonthSettings.collectAsStateWithLifecycle()
    val allMonthSettings by viewModel.allMonthlySalarySettings.collectAsStateWithLifecycle()
    val festivalBonusesByMonth by viewModel.festivalBonusesByMonth.collectAsStateWithLifecycle()
    val clearedMonths by viewModel.clearedMonths.collectAsStateWithLifecycle()
    val pieceRecords by viewModel.monthlyPieceRecords.collectAsStateWithLifecycle()
    val allPieceRecords by viewModel.allPieceRecords.collectAsStateWithLifecycle()
    val summary by viewModel.monthlySummary.collectAsStateWithLifecycle()
    val effectiveMonthProfile = remember(profile, currentMonthSettings, summary.isMonthCleared) {
        com.example.ui.viewmodel.resolveEffectiveMonthProfile(profile, currentMonthSettings, summary.isMonthCleared)
    }
    val annualEarnedLeave by viewModel.annualEarnedLeave.collectAsStateWithLifecycle()
    val annualLeaveBalance by viewModel.annualLeaveBalance.collectAsStateWithLifecycle()
    val paydayCountdown by viewModel.paydayCountdown.collectAsStateWithLifecycle()
    val monthlyPersonalExpenses by viewModel.monthlyPersonalExpenses.collectAsStateWithLifecycle()
    val deductions by viewModel.monthlyDeductions.collectAsStateWithLifecycle()
    val allDeductions by viewModel.allDeductions.collectAsStateWithLifecycle()
    val trashItems by viewModel.trashItems.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
    val isSilentAuthInFlight by viewModel.isSilentAuthInFlight.collectAsStateWithLifecycle()
    val pendingReconnectSilentSignIn by viewModel.pendingReconnectSilentSignIn.collectAsStateWithLifecycle()
    val isSigningOut by viewModel.isSigningOut.collectAsStateWithLifecycle()
    val pendingConsentUser by viewModel.pendingConsentUser.collectAsStateWithLifecycle()
    val signInRestoreGateStage by viewModel.signInRestoreGateStage.collectAsStateWithLifecycle()
    val isPostSignInRestoring by viewModel.isPostSignInRestoring.collectAsStateWithLifecycle()
    var signInRestoreCompletedTick by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        viewModel.signInRestoreCompletedEvent.collect {
            signInRestoreCompletedTick += 1
        }
    }

    val context = LocalContext.current
    val activity = context.findActivity()
    val configuration = LocalConfiguration.current
    val isOnline by NetworkMonitor.observeIsOnline(context).collectAsStateWithLifecycle(
        initialValue = NetworkMonitor.hasAnyInternetConnection(context)
    )
    val remoteFlags by RemoteAppConfigManager.remoteFlags.collectAsStateWithLifecycle()
    val isBannerAdAllowed = RemoteAppConfigPolicy.isBannerAdAllowed(remoteFlags)
    val canRequestAds by UmpConsentManager.canRequestAds.collectAsStateWithLifecycle()
    val isUmpFormShowing by UmpConsentManager.isConsentFormShowing.collectAsStateWithLifecycle()
    val isFullScreenAdShowing by AdOrchestrator.isFullScreenAdShowing.collectAsStateWithLifecycle()

    val initialPrivacyConfig = remember { PrivacySecurityManager.getConfig(context) }
    val privacyConfig by PrivacySecurityManager.configFlow.collectAsStateWithLifecycle(initialValue = initialPrivacyConfig)
    var isStealthSessionUnlocked by rememberSaveable { mutableStateOf(false) }
    var isRecoveryGoogleVerifyInProgress by remember { mutableStateOf(false) }
    var hasEnteredWorkspaceOnce by rememberSaveable { mutableStateOf(false) }
    val isCoverActive = privacyConfig.isEnabled && !isStealthSessionUnlocked
    val hasForceUpdate = currentUpdate != null && currentUpdate.isForceUpdate
    val isExternalAuthFlowInProgress = SalaryOnboardingPolicy.isExternalAuthOrRestoreInProgress(
        isAuthLoading = isAuthLoading,
        isRecoveryVerifyInProgress = isRecoveryGoogleVerifyInProgress,
        isSilentAuthInFlight = isSilentAuthInFlight,
        isPostSignInRestoring = isPostSignInRestoring
    )
    val latestPrivacyEnabled by rememberUpdatedState(privacyConfig.isEnabled)
    val latestAutoSwitchRecents by rememberUpdatedState(privacyConfig.autoSwitchCoverInRecents)
    val latestIsExternalAuthFlow by rememberUpdatedState(isExternalAuthFlowInProgress)

    // Lane B (Online-only, hard-capped) + parallel local Room bootstrap hosted in ViewModel.
    // Never starts while Stealth Cover is locked so nothing leaks ahead of unlock.
    LaunchedEffect(isCoverActive) {
        if (!isCoverActive) {
            viewModel.startColdStartBootstrapIfNeeded()
        }
    }

    // Silent Google account discovery runs AFTER Stealth Cover & Force Update, BEFORE Welcome Language.
    LaunchedEffect(
        activity,
        isCoverActive,
        isRecoveryGoogleVerifyInProgress,
        isUpdateCheckSettled,
        hasForceUpdate
    ) {
        if (isCoverActive || !isUpdateCheckSettled || hasForceUpdate) return@LaunchedEffect
        val act = activity ?: return@LaunchedEffect
        viewModel.runColdStartSilentAutoSignInIfEligible(
            activityContext = act,
            isStealthCoverActive = isCoverActive,
            isRecoveryVerifyInProgress = isRecoveryGoogleVerifyInProgress,
            isUpdateCheckSettled = isUpdateCheckSettled,
            hasForceUpdate = hasForceUpdate
        )
    }

    val isAwaitingColdStartAuthAttempt = remember(
        isCoverActive,
        isUpdateCheckSettled,
        hasForceUpdate,
        isSilentAuthCheckComplete,
        currentUser,
        isOnline
    ) {
        !isCoverActive &&
            isUpdateCheckSettled &&
            !hasForceUpdate &&
            !isSilentAuthCheckComplete &&
            currentUser == null &&
            viewModel.isColdStartSilentAuthEligibleNow()
    }

    val startupPhase = StartupCoordinator.resolvePhase(
        StartupCoordinatorInput(
            isStealthCoverActive = isCoverActive,
            isLocalBootstrapComplete = isProfileLoaded,
            isUpdateCheckSettled = isUpdateCheckSettled,
            updateInfo = currentUpdate,
            isSilentAuthCheckComplete = isSilentAuthCheckComplete,
            isSilentAuthInFlight = isSilentAuthInFlight,
            isAuthLoading = isAuthLoading,
            hasPendingConsentUser = pendingConsentUser != null,
            signInRestoreGateStage = signInRestoreGateStage,
            hasSignedInUser = currentUser != null,
            isInitialSyncComplete = isInitialSyncComplete,
            isFirstLaunchLanguageConfirmed = isFirstLaunchLanguageConfirmed,
            isAwaitingColdStartAuthAttempt = isAwaitingColdStartAuthAttempt
        )
    )

    val isInternetActive by NetworkMonitor.isInternetActive.collectAsStateWithLifecycle()
    val remoteNoticesConfig by RemoteAppConfigManager.inAppNotices.collectAsStateWithLifecycle()
    val dismissedNoticeIds by RemoteAppConfigManager.dismissedNoticeIds.collectAsStateWithLifecycle()
    val isCheckingRemoteConfig by RemoteAppConfigManager.isChecking.collectAsStateWithLifecycle()
    var remoteWindowClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val resolvedRemoteNotices = remember(remoteNoticesConfig, dismissedNoticeIds, isInternetActive, remoteWindowClockMs) {
        NoticePriorityResolver.resolve(
            notices = remoteNoticesConfig.notices,
            versionCode = BuildConfig.VERSION_CODE,
            nowMs = remoteWindowClockMs,
            dismissedIds = dismissedNoticeIds,
            isInternetActive = isInternetActive
        )
    }
    val activeMaintenanceLock = isInternetActive && remember(remoteFlags, remoteWindowClockMs) {
        remoteFlags.isMaintenanceLockActive(remoteWindowClockMs)
    }
    var wasInternetActiveForConfig by remember { mutableStateOf(isInternetActive) }

    // One-shot Spark $0 manifest-gated remote config fetch once workspace is ready (zero network on splash).
    LaunchedEffect(startupPhase) {
        if (startupPhase is StartupPhase.WorkspaceReady) {
            RemoteAppConfigManager.refreshIfDue(
                context = context,
                triggerVersionCheck = { viewModel.refreshUpdateCheckFromManifest() }
            )
        }
    }
    // Re-check manifest when device transitions offline -> online after entering workspace.
    LaunchedEffect(isInternetActive, hasEnteredWorkspaceOnce) {
        val transitionedOnline = !wasInternetActiveForConfig && isInternetActive
        wasInternetActiveForConfig = isInternetActive
        if (transitionedOnline && hasEnteredWorkspaceOnce) {
            RemoteAppConfigManager.refreshIfDue(
                context = context,
                triggerVersionCheck = { viewModel.refreshUpdateCheckFromManifest() }
            )
        }
    }
    LaunchedEffect(startupPhase) {
        if (startupPhase is StartupPhase.WorkspaceReady && !hasEnteredWorkspaceOnce) {
            hasEnteredWorkspaceOnce = true
        }
    }

    // Deferred Google UMP consent check + AdMob SDK init strictly after WorkspaceReady (zero premature traffic/impressions)
    LaunchedEffect(activity, startupPhase, isOnline) {
        if (StartupCoordinator.shouldInitializeMobileAds(startupPhase, isOnline)) {
            val act = activity
            if (act != null) {
                UmpConsentManager.gatherConsentIfRequired(act)
            } else {
                UmpConsentManager.syncCachedState(context)
            }
        }
    }
    LaunchedEffect(startupPhase, isOnline, canRequestAds) {
        if (StartupCoordinator.shouldInitializeMobileAds(startupPhase, isOnline) && canRequestAds) {
            com.example.OvertimeApp.ensureMobileAdsInitialized(context)
        }
    }

    LaunchedEffect(privacyConfig.isEnabled) {
        if (!privacyConfig.isEnabled) {
            isStealthSessionUnlocked = true
        }
    }

    LaunchedEffect(activity, privacyConfig.isEnabled, privacyConfig.autoSwitchCoverInRecents) {
        val act = activity ?: return@LaunchedEffect
        // Never use FLAG_SECURE (prevents black screen on virtual displays/streamers)
        act.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                act.setRecentsScreenshotEnabled(!(privacyConfig.isEnabled && privacyConfig.autoSwitchCoverInRecents))
            } catch (e: Exception) {
                Log.w("MainActivity", "setRecentsScreenshotEnabled skipped: ${e.message}")
            }
        }
    }

    LaunchedEffect(userLeaveTrigger) {
        if (userLeaveTrigger > 0 &&
            latestPrivacyEnabled &&
            latestAutoSwitchRecents &&
            !latestIsExternalAuthFlow
        ) {
            isStealthSessionUnlocked = false
        }
    }

    // One-time legacy locale handoff once Room/initial sync finishes
    var hasRunLocaleMigration by remember { mutableStateOf(false) }
    LaunchedEffect(isInitialSyncComplete, profile, allOtRecords.size, isFirstLaunchLanguageConfirmed) {
        if (!isFirstLaunchLanguageConfirmed) return@LaunchedEffect
        if (isInitialSyncComplete && !hasRunLocaleMigration) {
            hasRunLocaleMigration = true
            val hasConfiguredData = profile.basicSalary > 0.0 ||
                profile.userName.isNotBlank() ||
                profile.lastCloudSyncTime > 0L ||
                allOtRecords.isNotEmpty()
            val migrated = LanguageManager.migrateLegacyLocaleIfNeeded(
                context = context,
                legacyProfileLanguage = profile.language,
                hasConfiguredData = hasConfiguredData
            )
            if (migrated != profile.language) {
                viewModel.syncSystemAppLocaleToProfile(migrated)
            }
        }
    }

    val selectedSettingTag = remember(configuration, profile.language) {
        LanguageManager.getSelectedSettingTag(context)
    }
    val effectiveLangTag = remember(configuration, selectedSettingTag) {
        LanguageManager.getEffectiveLanguageTag(context, fallbackProfileLang = null)
    }
    val latestEffectiveLang by rememberUpdatedState(effectiveLangTag)
    val latestProfileLanguage by rememberUpdatedState(profile.language)

    // Notification permission launcher for Android 13+ (API 33+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            ReminderScheduler.scheduleDailyReminders(context, langTag = latestEffectiveLang)
        }
    }

    var hasRequestedNotificationPermissionThisSession by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.uiMessage.collect { event ->
            AppToastManager.show(message = event.message, type = event.type, isLong = false)
        }
    }

    LaunchedEffect(effectiveLangTag) {
        ReminderScheduler.scheduleDailyReminders(context, langTag = effectiveLangTag)
        try {
            MyFirebaseMessagingService.createFcmChannel(context, langTag = effectiveLangTag)
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed to create FCM notification channel: ${e.message}")
        }
    }

    // Dialog States
    var showQuickOtDialog by rememberSaveable { mutableStateOf(false) }
    var hasCheckedMissingSalaryThisSession by rememberSaveable { mutableStateOf(false) }
    var showMissingSalaryDialog by remember { mutableStateOf(false) }
    var hasCheckedMissingOtThisSession by rememberSaveable { mutableStateOf(false) }
    var showMissingOtDialog by remember { mutableStateOf(false) }
    var missingOtDates by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingProfileHighlightField by rememberSaveable { mutableStateOf<String?>(null) }
    var profileHighlightTriggerId by rememberSaveable { mutableIntStateOf(0) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showGlobalSearch by rememberSaveable { mutableStateOf(false) }
    var showPdfHubScreen by rememberSaveable { mutableStateOf(false) }
    var infoRequestedWorkspace by rememberSaveable { mutableStateOf<InfoHubWorkspace?>(null) }
    var infoRequestedLawTopicId by rememberSaveable { mutableStateOf<String?>(null) }
    var infoRequestedSlipSubTab by rememberSaveable { mutableStateOf<Int?>(null) }
    var infoRequestedCalcSubTab by rememberSaveable { mutableStateOf<Int?>(null) }
    var infoNavTriggerId by rememberSaveable { mutableIntStateOf(0) }
    var profileNavAction by rememberSaveable { mutableStateOf<String?>(null) }
    var profileNavTriggerId by rememberSaveable { mutableIntStateOf(0) }

    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                AdOrchestrator.onAppBackground(context)
                if (latestPrivacyEnabled && !latestIsExternalAuthFlow) {
                    isStealthSessionUnlocked = false
                    showPdfHubScreen = false
                }
            }
            if (event == Lifecycle.Event.ON_START) {
                AdOrchestrator.onAppForeground(context)
                viewModel.triggerAutoSyncOnForeground()
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                remoteWindowClockMs = System.currentTimeMillis()
                viewModel.refreshMonthRolloverIfNeeded()
                viewModel.refreshPaydayCalendarDate()
                // Keep Android 13+ system App Language changes synced into UserProfile
                val currentSystemAppSetting = LanguageManager.getSelectedSettingTag(context)
                if (hasRunLocaleMigration && currentSystemAppSetting != latestProfileLanguage) {
                    viewModel.syncSystemAppLocaleToProfile(currentSystemAppSetting)
                }
                viewModel.refreshUpdateCheckOnResumeIfNeeded()
                if (hasEnteredWorkspaceOnce) {
                    coroutineScope.launch {
                        RemoteAppConfigManager.refreshIfDue(
                            context = context,
                            triggerVersionCheck = { viewModel.refreshUpdateCheckFromManifest() }
                        )
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(openQuickOtTrigger, startupPhase) {
        if (openQuickOtTrigger && startupPhase is StartupPhase.WorkspaceReady) {
            currentTab = 0
            showMissingSalaryDialog = false
            showQuickOtDialog = true
            hasCheckedMissingOtThisSession = true
            onResetQuickOtTrigger()
        }
    }

    LaunchedEffect(isSalaryConfigured, currentTab) {
        if (isSalaryConfigured) {
            showMissingSalaryDialog = false
            hasCheckedMissingSalaryThisSession = true
        } else {
            showMissingOtDialog = false
            if (currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX) {
                showMissingSalaryDialog = false
            }
        }
    }

    var editingRecordId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingRecordDate by rememberSaveable { mutableStateOf<String?>(null) }
    val recordToEdit = remember(editingRecordId, editingRecordDate, otRecords, allOtRecords) {
        val id = editingRecordId
        val date = editingRecordDate
        when {
            id != null -> allOtRecords.find { it.id == id } ?: otRecords.find { it.id == id }
            date != null -> OvertimeRecord(
                date = date,
                yearMonth = if (date.length >= 7) date.substring(0, 7) else "",
                otHours = 0.0
            )
            else -> null
        }
    }
    var showPieceDialog by rememberSaveable { mutableStateOf(false) }
    var showTargetDialog by rememberSaveable { mutableStateOf(false) }
    var showSearchPaydayDialog by rememberSaveable { mutableStateOf(false) }
    var showShareCardSheet by rememberSaveable { mutableStateOf(false) }
    var shareCardInitialPeriod by rememberSaveable { mutableStateOf(ShareCardPeriod.MONTHLY) }
    var isHomeSheetOpen by remember { mutableStateOf(false) }
    var isProfileSheetOpen by remember { mutableStateOf(false) }

    val shouldShowPostSignInGate = SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
        stage = signInRestoreGateStage,
        hasPendingConsentUser = pendingConsentUser != null,
        isCoverActive = isCoverActive,
        hasForceUpdate = hasForceUpdate
    )

    LaunchedEffect(currentUser?.uid) {
        showPdfHubScreen = false
    }
    LaunchedEffect(showGlobalSearch) {
        if (showGlobalSearch) showPdfHubScreen = false
    }

    // Consume back press while post-sign-in cloud restore loading gate is visible
    BackHandler(enabled = shouldShowPostSignInGate) {}

    // Back handling: Return to Home if on secondary tab when no in-screen sheet/panel/hub is open
    BackHandler(enabled = startupPhase is StartupPhase.WorkspaceReady && !shouldShowPostSignInGate && currentTab != 0 && !showPdfHubScreen && !showGlobalSearch && !showQuickOtDialog && !showMissingOtDialog && !showMissingSalaryDialog && !showPieceDialog && !showTargetDialog && !showSearchPaydayDialog && !showLanguagePicker && !showShareCardSheet) {
        currentTab = 0
    }
    val isAnyStartupBlockerOrOverlayOpen = showGlobalSearch ||
        showPdfHubScreen ||
        showQuickOtDialog ||
        showMissingOtDialog ||
        showMissingSalaryDialog ||
        showPieceDialog ||
        showTargetDialog ||
        showSearchPaydayDialog ||
        showLanguagePicker ||
        showShareCardSheet ||
        isHomeSheetOpen ||
        isProfileSheetOpen

    val isAnyEditOverlayOpenForSilentReconnect = isAnyStartupBlockerOrOverlayOpen ||
        editingRecordId != null ||
        editingRecordDate != null ||
        pendingConsentUser != null ||
        isPostSignInRestoring ||
        currentUpdate != null

    LaunchedEffect(
        activity,
        pendingReconnectSilentSignIn,
        isCoverActive,
        isRecoveryGoogleVerifyInProgress,
        isAnyEditOverlayOpenForSilentReconnect,
        isFirstLaunchLanguageConfirmed
    ) {
        if (!isFirstLaunchLanguageConfirmed || !pendingReconnectSilentSignIn) return@LaunchedEffect
        val act = activity ?: return@LaunchedEffect
        viewModel.runReconnectSilentAutoSignInIfEligible(
            activityContext = act,
            isStealthCoverActive = isCoverActive,
            isRecoveryVerifyInProgress = isRecoveryGoogleVerifyInProgress,
            isAnyDialogOrSheetOpen = isAnyEditOverlayOpenForSilentReconnect
        )
    }

    var lastScopedUid by rememberSaveable { mutableStateOf<String?>(currentUser?.uid) }
    LaunchedEffect(currentUser?.uid) {
        val newUid = currentUser?.uid
        if (lastScopedUid != newUid) {
            lastScopedUid = newUid
            showQuickOtDialog = false
            editingRecordId = null
            editingRecordDate = null
            showPieceDialog = false
            showTargetDialog = false
            showGlobalSearch = false
            showShareCardSheet = false
            showMissingOtDialog = false
            showMissingSalaryDialog = false
            pendingProfileHighlightField = null
            hasCheckedMissingSalaryThisSession = false
            hasCheckedMissingOtThisSession = false
        }
    }

    val currentCalendarYm = remember {
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }
    val isRunningMonthCleared = currentCalendarYm in clearedMonths

    LaunchedEffect(isRunningMonthCleared) {
        if (isRunningMonthCleared) {
            showMissingOtDialog = false
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.openSalarySetupForRestoreEvent.collect {
            pendingProfileHighlightField = "SALARY"
            profileHighlightTriggerId += 1
            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
        }
    }

    val isCloudRestoreReady = SalaryOnboardingPolicy.isCloudRestoreReadyForPopups(
        isSilentAuthCheckComplete = isSilentAuthCheckComplete,
        isSilentAuthInFlight = isSilentAuthInFlight,
        isPostSignInRestoring = isPostSignInRestoring,
        isInitialSyncComplete = isInitialSyncComplete,
        hasSignedInUser = currentUser != null,
        isSalaryConfigured = isSalaryConfigured
    )

    val hasNotificationPermissionNow = remember(
        hasRequestedNotificationPermissionThisSession,
        startupPhase
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) true
        else ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    // Single FIFO Post-Boot Prompt Queue (Optional Update -> Salary Guide -> Missing OT -> Notification Permission)
    val nextPostBootPrompt = StartupCoordinator.resolveNextPostBootPrompt(
        PostBootPromptInput(
            phase = startupPhase,
            isProfileLoaded = isProfileLoaded,
            isCloudRestoreReady = isCloudRestoreReady,
            isAuthBusy = isAuthLoading || isSilentAuthInFlight || isPostSignInRestoring,
            isSigningOut = isSigningOut,
            hasOptionalUpdate = currentUpdate != null && !currentUpdate.isForceUpdate,
            hasConsentDialog = pendingConsentUser != null,
            hasQuickOtDeepLink = openQuickOtTrigger,
            isAnyDialogOrSheetOpen = isAnyStartupBlockerOrOverlayOpen,
            currentTab = currentTab,
            isSalaryConfigured = isSalaryConfigured,
            hasCheckedSalaryThisSession = hasCheckedMissingSalaryThisSession,
            hasCheckedOtThisSession = hasCheckedMissingOtThisSession,
            isRunningMonthCleared = isRunningMonthCleared,
            isAndroid13Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            hasNotificationPermission = hasNotificationPermissionNow,
            hasRequestedNotificationThisSession = hasRequestedNotificationPermissionThisSession
        )
    )

    LaunchedEffect(nextPostBootPrompt, otRecords, allOtRecords, previousMonthSettings, clearedMonths, isRunningMonthCleared) {
        when (nextPostBootPrompt) {
            PostBootPrompt.SALARY_SETUP_GUIDE -> {
                delay(200L)
                hasCheckedMissingSalaryThisSession = true
                // Never ambush fresh-install users with Missing OT right after salary setup
                hasCheckedMissingOtThisSession = true
                showMissingOtDialog = false
                showMissingSalaryDialog = true
            }
            PostBootPrompt.MISSING_OT_REMINDER -> {
                delay(250L)
                if (!isRunningMonthCleared) {
                    val prevYm = MonthLockPolicy.getPreviousCalendarYearMonth()
                    val isPrevCleared = prevYm in clearedMonths
                    val isPrevUnlocked = !isPrevCleared &&
                        !MonthLockPolicy.resolveIsMonthLocked(prevYm, previousMonthSettings?.isLocked)
                    val missing = MissingOtDetector.getMissingDatesForReminder(
                        currentMonthRecords = otRecords,
                        allRecords = allOtRecords,
                        isPreviousMonthUnlocked = isPrevUnlocked
                    )
                    if (missing.isNotEmpty()) {
                        missingOtDates = missing
                        showMissingOtDialog = true
                    }
                    hasCheckedMissingOtThisSession = true
                }
            }
            PostBootPrompt.NOTIFICATION_PERMISSION -> {
                delay(300L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val hasPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    hasRequestedNotificationPermissionThisSession = true
                    if (!hasPermission) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            PostBootPrompt.OPTIONAL_UPDATE,
            PostBootPrompt.NONE -> Unit
        }
    }

    // Only true window-level dialogs and modal bottom sheets cover the bottom banner;
    // in-screen content panels (Salary Guide, Quick OT, Missing OT, Piece, Target) stay above bottomBar.
    val isAnyOverlayOccludingBanner = showLanguagePicker ||
        showSearchPaydayDialog ||
        isHomeSheetOpen ||
        isProfileSheetOpen ||
        pendingConsentUser != null ||
        shouldShowPostSignInGate ||
        currentUpdate != null ||
        activeMaintenanceLock ||
        resolvedRemoteNotices.blockingNotice != null ||
        resolvedRemoteNotices.dialogNotice != null ||
        isUmpFormShowing ||
        isFullScreenAdShowing

    // Strict Top-Level Gate Host: Home Scaffold & AdmobBanner NEVER mount before WorkspaceReady
    // (once entered, manual Profile sign-in keeps tab/scroll mounted underneath the restore gate overlay).
    val topLevelGateKey = when {
        startupPhase is StartupPhase.StealthLocked -> "stealth"
        startupPhase is StartupPhase.ForceUpdateRequired -> "force_update"
        !hasEnteredWorkspaceOnce -> when (startupPhase) {
            StartupPhase.PrivacyConsentRequired -> "privacy_consent"
            StartupPhase.WelcomeLanguage -> "welcome_language"
            StartupPhase.CheckingEnvironment,
            StartupPhase.AccountDiscovery,
            is StartupPhase.RestoringAccount -> "loading_gate"
            StartupPhase.WorkspaceReady -> "workspace"
            StartupPhase.StealthLocked,
            is StartupPhase.ForceUpdateRequired -> "loading_gate"
        }
        else -> "workspace"
    }

    Box(modifier = Modifier.fillMaxSize()) {
    AnimatedContent(
        targetState = topLevelGateKey,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
        label = "startup_gate_transition"
    ) { gateKey ->
    if (gateKey == "stealth") {
        StealthCoverHost(
            config = privacyConfig,
            effectiveLang = effectiveLangTag,
            currentUser = currentUser,
            onVerifyGoogleAccount = { onVerified, onError, onCancel ->
                val act = activity
                val user = currentUser
                if (act == null || user == null) {
                    val lctx = LanguageManager.getLocalizedContext(context, latestEffectiveLang)
                    onError(lctx.getString(R.string.recovery_google_not_signed_in))
                } else {
                    isRecoveryGoogleVerifyInProgress = true
                    val lctx = LanguageManager.getLocalizedContext(context, latestEffectiveLang)
                    AuthManager.verifyActiveGoogleAccount(
                        activity = act,
                        scope = coroutineScope,
                        expectedUser = user,
                        mismatchMessage = lctx.getString(R.string.recovery_google_mismatch),
                        onVerified = {
                            isRecoveryGoogleVerifyInProgress = false
                            onVerified()
                        },
                        onError = { err ->
                            isRecoveryGoogleVerifyInProgress = false
                            onError(err)
                        },
                        onCancel = {
                            isRecoveryGoogleVerifyInProgress = false
                            onCancel()
                        }
                    )
                }
            },
            onUnlockSuccess = { isStealthSessionUnlocked = true },
            onRecoverySetNewCodeAndUnlock = { newHash ->
                PrivacySecurityManager.resetSecretCode(context, newHash)
                isStealthSessionUnlocked = true
            },
            onRecoveryDisableAndUnlock = {
                PrivacySecurityManager.disablePrivacySecurity(context)
                isStealthSessionUnlocked = true
            }
        )
    } else if (gateKey == "force_update" && currentUpdate != null) {
        // Startup Update Gate: Barrier prevents auth, language, home screen, and ads from rendering
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("force_update_startup_gate"),
            contentAlignment = Alignment.Center
        ) {
            ForceUpdateDialog(
                updateInfo = currentUpdate,
                lang = effectiveLangTag
            )
        }
    } else if (gateKey == "privacy_consent") {
        // Top-level Privacy Consent Gate: branded backdrop with zero Home/AdMob mounted underneath
        val pendingUser = pendingConsentUser
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("privacy_consent_startup_gate"),
            contentAlignment = Alignment.Center
        ) {
            if (pendingUser != null) {
                InitialPrivacyConsentDialog(
                    titleText = stringResource(R.string.privacy_consent_title),
                    confirmButtonText = stringResource(R.string.privacy_consent_confirm_signin),
                    dismissButtonText = stringResource(R.string.privacy_consent_decline_offline),
                    onAgree = {
                        viewModel.confirmPrivacyConsent(pendingUser)
                    },
                    onDecline = {
                        viewModel.declinePrivacyConsent()
                    },
                    onViewFullPolicy = {
                        val privacyUrl = RemoteAppConfigManager.supportLinks.value.effectivePrivacyPolicyUrl(
                            "https://mahmudappsofficial-072.github.io/overtime-tracker-privacy-policy/"
                        )
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Log.w("MainActivity", "Unable to open privacy policy link: ${e.message}")
                        }
                    }
                )
            }
        }
    } else if (gateKey == "welcome_language") {
        FirstLaunchLanguageScreen(
            onConfirmLanguage = { chosenTag ->
                viewModel.confirmFirstLaunchLanguageChoice(chosenTag)
            }
        )
    } else if (gateKey == "loading_gate") {
        StartupLoadingGateScreen(
            isSilentAuthInFlight = startupPhase is StartupPhase.AccountDiscovery || isSilentAuthInFlight,
            postSignInStage = (startupPhase as? StartupPhase.RestoringAccount)?.stage ?: signInRestoreGateStage
        )
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val imeBottomPx = WindowInsets.ime.getBottom(density)
            val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
            val isImeVisible = imeBottomPx > navBarBottomPx
            val imeBottomDp = with(density) { imeBottomPx.toDp() }
            val remainingAboveImeDp = maxHeight - imeBottomDp
            val hideBannerForTightIme = isImeVisible && remainingAboveImeDp < 240.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
                snackbarHost = {
                    AppToastHost(modifier = Modifier.testTag("main_app_toast_host"))
                },
                topBar = {
                    if (privacyConfig.isEnabled && isStealthSessionUnlocked) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stealth_active_top_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(
                                        WindowInsets.statusBars
                                            .union(WindowInsets.displayCutout)
                                            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    AutoFitSingleLineText(
                                        text = stringResource(R.string.privacy_active_bar_label),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        minFontSize = 10.sp
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        showPdfHubScreen = false
                                        isStealthSessionUnlocked = false
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stealth_quick_hide_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.privacy_quick_hide_btn),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = if (!isImeVisible) NavigationBarDefaults.Elevation else 1.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(
                                    WindowInsets.ime
                                        .union(WindowInsets.navigationBars)
                                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                                )
                        ) {
                            if (!hideBannerForTightIme && isBannerAdAllowed && canRequestAds) {
                                AdmobBanner(
                                    modifier = Modifier.fillMaxWidth(),
                                    isOccluded = isAnyOverlayOccludingBanner,
                                    canLoadAd = startupPhase is StartupPhase.WorkspaceReady && isBannerAdAllowed && canRequestAds
                                )
                            }
                            val spacing = ResponsiveUtils.rememberAppSpacing()
                            val navBarHeight = when (spacing.tier) {
                                ScreenDensityTier.MICRO_COMPACT -> 58.dp
                                ScreenDensityTier.EXTRA_COMPACT -> 64.dp
                                ScreenDensityTier.STANDARD_COMPACT -> 72.dp
                            }
                            val navLabelMaxSp = spacing.adaptiveSp(
                                standard = 12f,
                                compact = 11f,
                                micro = 10f
                            )

                            AnimatedVisibility(
                                visible = !isImeVisible && !showPdfHubScreen,
                                enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                                exit = fadeOut(tween(120)) + shrinkVertically(tween(150))
                            ) {
                                NavigationBar(
                                    modifier = Modifier
                                        .height(navBarHeight)
                                        .testTag("bottom_navigation_bar"),
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets(0, 0, 0, 0)
                                ) {
                        // Tab 0: Home
                        val tabHomeLabel = stringResource(R.string.tab_home)
                        NavigationBarItem(
                            selected = currentTab == 0,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = 0
                            },
                            icon = {
                                Icon(
                                    if (currentTab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                                    contentDescription = tabHomeLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabHomeLabel,
                                    fontWeight = if (currentTab == 0) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_home_item")
                        )

                        // Tab 1: OT List
                        val tabOtLabel = stringResource(R.string.tab_ot_list)
                        NavigationBarItem(
                            selected = currentTab == 1,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = 1
                            },
                            icon = {
                                Icon(
                                    if (currentTab == 1) Icons.Filled.AccessTimeFilled else Icons.Outlined.AccessTime,
                                    contentDescription = tabOtLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabOtLabel,
                                    fontWeight = if (currentTab == 1) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_ot_list_item")
                        )

                        // Tab 2: Piece Rate
                        val tabPieceLabel = stringResource(R.string.tab_piece_rate)
                        NavigationBarItem(
                            selected = currentTab == 2,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = 2
                            },
                            icon = {
                                Icon(
                                    if (currentTab == 2) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2,
                                    contentDescription = tabPieceLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabPieceLabel,
                                    fontWeight = if (currentTab == 2) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_piece_item")
                        )

                        // Tab 3: Info ("তথ্য")
                        val tabInfoLabel = stringResource(R.string.tab_info)
                        NavigationBarItem(
                            selected = currentTab == SalaryOnboardingPolicy.INFO_TAB_INDEX,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = SalaryOnboardingPolicy.INFO_TAB_INDEX
                            },
                            icon = {
                                Icon(
                                    if (currentTab == SalaryOnboardingPolicy.INFO_TAB_INDEX) Icons.Filled.Info else Icons.Outlined.Info,
                                    contentDescription = tabInfoLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabInfoLabel,
                                    fontWeight = if (currentTab == SalaryOnboardingPolicy.INFO_TAB_INDEX) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                            modifier = Modifier.testTag("tab_info_item")
                        )

                        // Tab 4: Profile & Settings
                        val tabProfileLabel = stringResource(R.string.tab_profile)
                        NavigationBarItem(
                            selected = currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX,
                            onClick = {
                                showQuickOtDialog = false
                                editingRecordId = null
                                editingRecordDate = null
                                showMissingOtDialog = false
                                showMissingSalaryDialog = false
                                showPieceDialog = false
                                showTargetDialog = false
                                currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                            },
                            icon = {
                                Icon(
                                    if (currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX) Icons.Filled.Person else Icons.Outlined.Person,
                                    contentDescription = tabProfileLabel,
                                    modifier = Modifier.size(spacing.iconLg)
                                )
                            },
                            label = {
                                AutoFitSingleLineText(
                                    text = tabProfileLabel,
                                    fontWeight = if (currentTab == SalaryOnboardingPolicy.PROFILE_TAB_INDEX) FontWeight.Bold else FontWeight.Normal,
                                    maxFontSize = navLabelMaxSp,
                                    minFontSize = 7.5.sp
                                )
                            },
                                modifier = Modifier.testTag("tab_profile_item")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
                color = MaterialTheme.colorScheme.background
            ) {
                androidx.compose.runtime.key(currentUser?.uid ?: "guest") {
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (currentTab) {
                            0 -> HomeScreen(
                                selectedMonth = selectedMonth,
                                summary = summary,
                                profile = profile,
                                recentRecords = otRecords,
                                deductions = deductions,
                                effectiveLang = effectiveLangTag,
                                selectedSettingTag = selectedSettingTag,
                                onPreviousMonth = { viewModel.previousMonth() },
                                onNextMonth = { viewModel.nextMonth() },
                                onOpenLanguagePicker = { showLanguagePicker = true },
                                onQuickAddOtClick = {
                                    editingRecordId = null
                                    val currentCalYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                                    editingRecordDate = if (selectedMonth < currentCalYm) {
                                        MonthLockPolicy.getDefaultDateForMonth(selectedMonth)
                                    } else null
                                    showQuickOtDialog = true
                                },
                                onAddDeduction = { type, date, amount, desc ->
                                    viewModel.addDeduction(type, date, amount, desc)
                                },
                                onDeleteDeduction = { record ->
                                    viewModel.moveDeductionToTrash(record)
                                },
                                onEditTargetClick = { showTargetDialog = true },
                                onRecordClick = { rec ->
                                    editingRecordId = rec.id
                                    editingRecordDate = null
                                    showQuickOtDialog = true
                                },
                                onViewAllClick = { currentTab = 1 },
                                onSetMonthLock = { locked -> viewModel.setMonthLockStatus(selectedMonth, locked) },
                                onModalSheetVisibilityChanged = { isHomeSheetOpen = it },
                                onOpenGlobalSearch = { showGlobalSearch = true },
                                onOpenPdfHub = { showPdfHubScreen = true },
                                annualEarnedLeave = annualEarnedLeave,
                                onOpenServiceBenefit = {
                                    infoRequestedWorkspace = InfoHubWorkspace.SLIP_AND_SERVICE
                                    infoRequestedLawTopicId = null
                                    infoRequestedSlipSubTab = 1
                                    infoRequestedCalcSubTab = null
                                    infoNavTriggerId += 1
                                    currentTab = 3
                                },
                                paydayCountdown = paydayCountdown,
                                annualLeaveBalance = annualLeaveBalance,
                                personalExpenses = monthlyPersonalExpenses,
                                onUpdateCustomPayDay = { day -> viewModel.updateCustomPayDayOfMonth(day) },
                                onSavePersonalExpense = { id, category, date, amount, note ->
                                    viewModel.addOrUpdatePersonalExpense(
                                        id = id,
                                        category = category,
                                        date = date,
                                        amount = amount,
                                        note = note
                                    )
                                },
                                onDeletePersonalExpense = { id -> viewModel.deletePersonalExpense(id) },
                                onRestoreMonthFromProfile = { viewModel.restoreMonthFromProfile(selectedMonth) }
                            )

                            1 -> OtListScreen(
                                selectedMonth = selectedMonth,
                                records = otRecords,
                                hourlyRate = summary.hourlyOtRate,
                                dailyAbsentRate = summary.dailyAbsentRate,
                                attendanceBonus = summary.attendanceBonus,
                                isBonusCancelled = summary.isBonusCancelledDueToAbsent || summary.isBonusCancelledDueToLeave,
                                isLocked = summary.isLocked,
                                isMonthCleared = summary.isMonthCleared,
                                lang = effectiveLangTag,
                                onPreviousMonth = { viewModel.previousMonth() },
                                onNextMonth = { viewModel.nextMonth() },
                                onAddClick = {
                                    editingRecordId = null
                                    val currentCalYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                                    editingRecordDate = if (selectedMonth < currentCalYm) {
                                        MonthLockPolicy.getDefaultDateForMonth(selectedMonth)
                                    } else null
                                    showQuickOtDialog = true
                                },
                                onEditClick = { rec ->
                                    editingRecordId = rec.id
                                    editingRecordDate = null
                                    showQuickOtDialog = true
                                },
                                onDeleteClick = { id ->
                                    otRecords.find { it.id == id }?.let { rec ->
                                        viewModel.moveOtToTrash(rec)
                                    } ?: viewModel.deleteOvertime(id)
                                },
                                onSetMonthLock = { locked -> viewModel.setMonthLockStatus(selectedMonth, locked) },
                                onAddForDate = { clickedDate ->
                                    editingRecordId = null
                                    editingRecordDate = clickedDate
                                    showQuickOtDialog = true
                                },
                                onRestoreMonthFromProfile = { viewModel.restoreMonthFromProfile(selectedMonth) }
                            )

                            2 -> PieceRateScreen(
                                selectedMonth = selectedMonth,
                                pieceRecords = pieceRecords,
                                profile = profile,
                                summary = summary,
                                lang = effectiveLangTag,
                                onAddPieceClick = {
                                    if (!remoteFlags.featurePieceRateEnabled) {
                                        val lctx = LanguageManager.getLocalizedContext(context, effectiveLangTag)
                                        AppToastManager.showInfo(lctx.getString(R.string.remote_feature_piece_paused_toast))
                                    } else {
                                        showPieceDialog = true
                                    }
                                },
                                onDeletePieceClick = { id ->
                                    pieceRecords.find { it.id == id }?.let { rec ->
                                        viewModel.movePieceToTrash(rec)
                                    } ?: viewModel.deletePieceRate(id)
                                },
                                onSetMonthLock = { locked -> viewModel.setMonthLockStatus(selectedMonth, locked) },
                                clearedMonths = clearedMonths,
                                onRestoreMonthFromProfile = { viewModel.restoreMonthFromProfile(selectedMonth) }
                            )

                            3 -> InfoHubScreen(
                                profile = effectiveMonthProfile,
                                summary = summary,
                                effectiveLang = effectiveLangTag,
                                earnedLeaveSummary = annualEarnedLeave,
                                requestedWorkspace = infoRequestedWorkspace,
                                requestedLawTopicId = infoRequestedLawTopicId,
                                requestedSlipSubTab = infoRequestedSlipSubTab,
                                requestedCalcSubTab = infoRequestedCalcSubTab,
                                navigationTriggerId = infoNavTriggerId,
                                onConsumeNavigation = {
                                    infoRequestedWorkspace = null
                                    infoRequestedLawTopicId = null
                                    infoRequestedSlipSubTab = null
                                    infoRequestedCalcSubTab = null
                                },
                                onApplyIncrementToCurrentMonth = { newBasic, newCustomOt ->
                                    viewModel.applyIncrementToCurrentMonth(newBasic, newCustomOt)
                                }
                            )

                            4 -> ProfileScreen(
                                profile = profile,
                                effectiveLang = effectiveLangTag,
                                selectedSettingTag = selectedSettingTag,
                                currentUser = currentUser,
                                isAuthLoading = isAuthLoading,
                                isSigningOut = isSigningOut,
                                syncDiagnostics = syncDiagnostics,
                                isEffectiveSalaryConfigured = isSalaryConfigured,
                                hasDismissedModeGuide = hasDismissedModeGuide,
                                onDismissModeGuide = { viewModel.markModeGuideDismissed() },
                                onSignInWithGoogle = {
                                    activity?.let { act ->
                                        viewModel.signInWithGoogle(act) { err ->
                                            AppToastManager.showError(err, isLong = true)
                                        }
                                    }
                                },
                                onSignOut = { onResult ->
                                    viewModel.signOut { success, msg ->
                                        onResult(success, msg)
                                        if (success) {
                                            AppToastManager.showSuccess(msg, isLong = true)
                                        } else {
                                            AppToastManager.showError(msg, isLong = true)
                                        }
                                    }
                                },
                                onSaveProfile = { updated -> viewModel.updateProfile(updated) },
                                onOpenLanguagePicker = { showLanguagePicker = true },
                                trashItems = trashItems,
                                onRestoreTrash = { viewModel.restoreTrashItem(it) },
                                onDeleteTrashPermanently = { viewModel.deleteTrashItemPermanently(it) },
                                onClearAllTrash = { viewModel.clearAllTrash() },
                                onPurgeExpiredTrash = { viewModel.purgeExpiredTrash() },
                                onDeleteAllData = { onResult ->
                                    viewModel.deleteAllData { success ->
                                        onResult(success)
                                        val lctx = LanguageManager.getLocalizedContext(context, latestEffectiveLang)
                                        val msg = if (success) {
                                            lctx.getString(R.string.delete_all_success_toast)
                                        } else {
                                            lctx.getString(R.string.delete_all_failed_toast)
                                        }
                                        if (success) {
                                            AppToastManager.showSuccess(msg, isLong = true)
                                        } else {
                                            AppToastManager.showError(msg, isLong = true)
                                        }
                                    }
                                },
                                highlightField = pendingProfileHighlightField,
                                highlightTriggerId = profileHighlightTriggerId,
                                onConsumeHighlight = { pendingProfileHighlightField = null },
                                onModalSheetVisibilityChanged = { isProfileSheetOpen = it },
                                navigationAction = profileNavAction,
                                navigationTriggerId = profileNavTriggerId,
                                onConsumeNavigationAction = { profileNavAction = null },
                                paydayCountdown = paydayCountdown,
                                onStealthTestCover = {
                                    showPdfHubScreen = false
                                    isStealthSessionUnlocked = false
                                },
                                signInRestoreCompletedTick = signInRestoreCompletedTick,
                                selectedYearMonth = selectedMonth,
                                clearedMonths = clearedMonths,
                                onLoadMonthDataCounts = { ym -> viewModel.getMonthDataCounts(ym) },
                                onClearMonthData = { ym, cb -> viewModel.clearMonthData(ym, cb) },
                                onRestoreMonthFromProfile = { ym, cb -> viewModel.restoreMonthFromProfile(ym, cb) }
                            )
                        }

                        // Missing Salary Onboarding Guide In-Screen Panel (Above bottomBar so AdmobBanner stays active)
                        AnimatedVisibility(
                            visible = showMissingSalaryDialog && !isSalaryConfigured && currentUpdate == null && pendingConsentUser == null,
                            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)),
                            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.95f, animationSpec = tween(160))
                        ) {
                            SalarySetupGuideDialog(
                                lang = effectiveLangTag,
                                onDismiss = { showMissingSalaryDialog = false },
                                onStartSetup = {
                                    showMissingSalaryDialog = false
                                    hasCheckedMissingSalaryThisSession = true
                                    pendingProfileHighlightField = "SALARY"
                                    profileHighlightTriggerId += 1
                                    currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                }
                            )
                        }

                        // Missing Overtime Entry Reminder In-Screen Panel (Strictly suppressed when salary not configured or running month cleared)
                        if (showMissingOtDialog && !showQuickOtDialog && !showMissingSalaryDialog && isSalaryConfigured && !isRunningMonthCleared) {
                            MissingOtReminderDialog(
                                missingDates = missingOtDates,
                                lang = effectiveLangTag,
                                onDismiss = { showMissingOtDialog = false },
                                onAddOtForDate = { targetDate ->
                                    showMissingOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = targetDate
                                    showQuickOtDialog = true
                                }
                            )
                        }

                        // Quick/Edit OT In-Screen Sheet
                        if (showQuickOtDialog) {
                            QuickOtEntryDialog(
                                initialRecord = recordToEdit,
                                existingRecords = allOtRecords.ifEmpty { otRecords },
                                hourlyRate = summary.hourlyOtRate,
                                profile = effectiveMonthProfile,
                                lang = effectiveLangTag,
                                onDismiss = {
                                    showQuickOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = null
                                },
                                onNavigateToProfile = { targetField ->
                                    showQuickOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = null
                                    pendingProfileHighlightField = targetField
                                    profileHighlightTriggerId += 1
                                    currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                },
                                onSaveWithCategory = { date, hours, nightBill, tiffinBill, isHoliday, shiftType, note, leaveCategory ->
                                    viewModel.addOrUpdateOvertime(
                                        id = recordToEdit?.id ?: 0,
                                        date = date,
                                        otHours = hours,
                                        hasNightBill = nightBill,
                                        hasTiffinBill = tiffinBill,
                                        isHoliday = isHoliday,
                                        shiftType = shiftType,
                                        note = note,
                                        leaveCategory = leaveCategory
                                    )
                                    showQuickOtDialog = false
                                    editingRecordId = null
                                    editingRecordDate = null
                                }
                            )
                        }

                        // Add Piece Work In-Screen Sheet
                        if (showPieceDialog) {
                            AddPieceRateDialog(
                                lang = effectiveLangTag,
                                defaultDate = MonthLockPolicy.getDefaultDateForMonth(selectedMonth),
                                onDismiss = { showPieceDialog = false },
                                onSave = { item, count, rate, date, note ->
                                    viewModel.addPieceRate(
                                        itemName = item,
                                        pieceCount = count,
                                        ratePerPiece = rate,
                                        date = date,
                                        note = note
                                    )
                                    showPieceDialog = false
                                }
                            )
                        }

                        // Monthly Target In-Screen Sheet
                        if (showTargetDialog) {
                            TargetGoalDialog(
                                currentTarget = summary.targetHours,
                                lang = effectiveLangTag,
                                hourlyRate = summary.hourlyOtRate,
                                currentTotalEarnings = summary.totalEstimatedEarnings,
                                currentOtHours = summary.totalOtHours,
                                grossSalary = summary.grossSalary,
                                totalDeductions = com.example.util.calculation.CalculationEngine.calculateCappedTotalDeductions(
                                    grossSalary = summary.grossSalary,
                                    absentDeduction = summary.absentDeduction,
                                    advanceDeduction = summary.advanceDeduction,
                                    aponBazarDeduction = summary.aponBazarDeduction,
                                    otherDeduction = summary.otherDeduction
                                ),
                                isBonusCancelled = summary.isBonusCancelledDueToAbsent || summary.isBonusCancelledDueToLeave,
                                onDismiss = { showTargetDialog = false },
                                onSave = { newTarget ->
                                    viewModel.updateTargetHours(newTarget)
                                    showTargetDialog = false
                                }
                            )
                        }

                        // Dedicated PDF Download & Reports Hub hosted above shared AdmobBanner
                        AnimatedVisibility(
                            visible = showPdfHubScreen,
                            enter = slideInHorizontally(initialOffsetX = { it / 4 }, animationSpec = tween(240)) + fadeIn(tween(200)),
                            exit = slideOutHorizontally(targetOffsetX = { it / 4 }, animationSpec = tween(200)) + fadeOut(tween(160))
                        ) {
                            PdfDownloadHubScreen(
                                selectedMonth = selectedMonth,
                                profile = profile,
                                summary = summary,
                                lang = effectiveLangTag,
                                otRecords = otRecords,
                                pieceRecords = pieceRecords,
                                deductions = deductions,
                                allOtRecords = allOtRecords,
                                allPieceRecords = allPieceRecords,
                                allDeductions = allDeductions,
                                allMonthSettings = allMonthSettings,
                                festivalBonusesByMonth = festivalBonusesByMonth,
                                onSaveFestivalBonus = { viewModel.saveFestivalBonus(it) },
                                onRemoveFestivalBonus = { viewModel.removeFestivalBonus(it) },
                                onSelectMonth = { viewModel.setYearMonth(it) },
                                onSetMonthLock = { locked -> viewModel.setMonthLockStatus(selectedMonth, locked) },
                                onOpenShareCard = {
                                    shareCardInitialPeriod = ShareCardPeriod.MONTHLY
                                    showShareCardSheet = true
                                },
                                personalExpenses = monthlyPersonalExpenses,
                                clearedMonths = clearedMonths,
                                onRestoreMonthFromProfile = { viewModel.restoreMonthFromProfile(selectedMonth) },
                                onBackClick = { showPdfHubScreen = false },
                                applyTopStatusBarInsets = false,
                                applyBottomNavInsets = false
                            )
                        }

                        // Android 13-Style Universal Global App Search Overlay
                        AnimatedVisibility(
                            visible = showGlobalSearch,
                            enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                        ) {
                            val showPaydaySearch by com.example.util.AppCustomizeManager.showPaydayCountdownFlow.collectAsStateWithLifecycle(
                                initialValue = com.example.util.AppCustomizeManager.getShowPaydayCountdown(context)
                            )
                            val showLeaveSearch by com.example.util.AppCustomizeManager.showLeaveBalanceCardFlow.collectAsStateWithLifecycle(
                                initialValue = com.example.util.AppCustomizeManager.getShowLeaveBalanceCard(context)
                            )
                            val showExpenseSearch by com.example.util.AppCustomizeManager.showPersonalExpenseCardFlow.collectAsStateWithLifecycle(
                                initialValue = com.example.util.AppCustomizeManager.getShowPersonalExpenseCard(context)
                            )
                            val showHolidaySearch by com.example.util.AppCustomizeManager.showBdHolidayHighlightsFlow.collectAsStateWithLifecycle(
                                initialValue = com.example.util.AppCustomizeManager.getShowBdHolidayHighlights(context)
                            )
                            val searchCatalog = remember(
                                context,
                                effectiveLangTag,
                                effectiveMonthProfile,
                                allOtRecords,
                                allPieceRecords,
                                allDeductions,
                                summary.hourlyOtRate,
                                showPaydaySearch,
                                showLeaveSearch,
                                showExpenseSearch,
                                showHolidaySearch
                            ) {
                                GlobalSearchEngine.buildCatalog(
                                    context = context,
                                    effectiveLang = effectiveLangTag,
                                    profile = effectiveMonthProfile,
                                    otRecords = allOtRecords,
                                    pieceRecords = allPieceRecords,
                                    deductions = allDeductions,
                                    hourlyRateFallback = summary.hourlyOtRate,
                                    showPaydayCountdown = showPaydaySearch,
                                    showLeaveBalanceCard = showLeaveSearch,
                                    showPersonalExpenseCard = showExpenseSearch,
                                    showBdHolidayHighlights = showHolidaySearch
                                )
                            }
                            GlobalSearchOverlay(
                                catalogItems = searchCatalog,
                                effectiveLang = effectiveLangTag,
                                onDismiss = { showGlobalSearch = false },
                                onResultClick = { item ->
                                    showGlobalSearch = false
                                    when (val dest = item.destination) {
                                        is GlobalSearchDestination.OpenTab -> {
                                            dest.yearMonth?.let { viewModel.setYearMonth(it) }
                                            currentTab = dest.tabIndex
                                        }
                                        is GlobalSearchDestination.OpenPieceOrSlipTab -> {
                                            dest.yearMonth?.let { viewModel.setYearMonth(it) }
                                            if (dest.subTab == 1) {
                                                showPdfHubScreen = true
                                            } else {
                                                currentTab = 2
                                            }
                                        }
                                        is GlobalSearchDestination.OpenPdfHub -> {
                                            dest.yearMonth?.let { viewModel.setYearMonth(it) }
                                            showPdfHubScreen = true
                                        }
                                        is GlobalSearchDestination.OpenInfoWorkspace -> {
                                            infoRequestedWorkspace = dest.workspace
                                            infoRequestedLawTopicId = dest.lawTopicId
                                            infoRequestedCalcSubTab = dest.calcSubTab
                                            infoRequestedSlipSubTab = dest.slipSubTab
                                            infoNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.INFO_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.DialHelpline -> {
                                            launchSafeDialer(context, dest.phoneNumber)
                                        }
                                        is GlobalSearchDestination.OpenLanguagePicker -> {
                                            showLanguagePicker = true
                                        }
                                        is GlobalSearchDestination.OpenEditIdentity -> {
                                            profileNavAction = "EDIT_IDENTITY"
                                            profileNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenSalarySetup -> {
                                            pendingProfileHighlightField = dest.highlightField
                                            profileHighlightTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenSettingsHub -> {
                                            profileNavAction = "SETTINGS_HUB"
                                            profileNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenTrashBin -> {
                                            profileNavAction = "TRASH_BIN"
                                            profileNavTriggerId += 1
                                            currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX
                                        }
                                        is GlobalSearchDestination.OpenQuickOtAdd -> {
                                            editingRecordId = null
                                            val currentCalYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                                            editingRecordDate = if (selectedMonth < currentCalYm) {
                                                MonthLockPolicy.getDefaultDateForMonth(selectedMonth)
                                            } else null
                                            showQuickOtDialog = true
                                        }
                                        is GlobalSearchDestination.EditOtRecord -> {
                                            viewModel.setYearMonth(dest.yearMonth)
                                            currentTab = 1
                                            editingRecordId = dest.recordId
                                            editingRecordDate = null
                                            showQuickOtDialog = true
                                        }
                                        is GlobalSearchDestination.OpenTargetGoal -> {
                                            showTargetDialog = true
                                        }
                                        is GlobalSearchDestination.OpenAddPieceWork -> {
                                            currentTab = 2
                                            if (!remoteFlags.featurePieceRateEnabled) {
                                                val lctx = LanguageManager.getLocalizedContext(context, effectiveLangTag)
                                                AppToastManager.showInfo(lctx.getString(R.string.remote_feature_piece_paused_toast))
                                            } else {
                                                showPieceDialog = true
                                            }
                                        }
                                        is GlobalSearchDestination.OpenPaydayDialog -> {
                                            showSearchPaydayDialog = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        }

        // Language Selection Bottom Sheet (System Default + EN/BN/HI/TA/AR)
        if (showLanguagePicker) {
            LanguagePickerBottomSheet(
                selectedSettingTag = selectedSettingTag,
                onSelectLanguage = { tag -> viewModel.setLanguage(tag) },
                onDismiss = { showLanguagePicker = false }
            )
        }

        // Payday Schedule & Display Mode Dialog opened from Global Search
        if (showSearchPaydayDialog) {
            val paydayDisplayMode by com.example.util.AppCustomizeManager.paydayDisplayModeFlow.collectAsStateWithLifecycle(
                initialValue = com.example.util.AppCustomizeManager.getPaydayDisplayMode(context)
            )
            com.example.ui.components.PaydayPickerDialog(
                currentCustomDay = profile.customPayDayOfMonth,
                currentDisplayMode = paydayDisplayMode,
                onDismiss = { showSearchPaydayDialog = false },
                onSaveDay = { day ->
                    viewModel.updateCustomPayDayOfMonth(day)
                    showSearchPaydayDialog = false
                },
                onSaveSettings = { day, mode ->
                    viewModel.updateCustomPayDayOfMonth(day)
                    com.example.util.AppCustomizeManager.setPaydayDisplayMode(context, mode)
                    showSearchPaydayDialog = false
                    val lctx = LanguageManager.getLocalizedContext(context, latestEffectiveLang)
                    AppToastManager.showSuccess(lctx.getString(R.string.payday_settings_saved_toast))
                }
            )
        }

        if (showShareCardSheet) {
            ShareSummaryCardBottomSheet(
                initialPeriod = shareCardInitialPeriod,
                selectedMonth = selectedMonth,
                profile = effectiveMonthProfile,
                summary = summary,
                otRecords = otRecords,
                pieceRecords = pieceRecords,
                deductions = deductions,
                langTag = effectiveLangTag,
                allOtRecords = allOtRecords,
                allPieceRecords = allPieceRecords,
                allDeductions = allDeductions,
                allMonthSettings = allMonthSettings,
                clearedMonths = clearedMonths,
                onDismiss = { showShareCardSheet = false }
            )
        }

        // Google Sign-In Privacy Consent Dialog
        val pendingUser = pendingConsentUser
        if (pendingUser != null) {
            InitialPrivacyConsentDialog(
                titleText = stringResource(R.string.privacy_consent_title),
                confirmButtonText = stringResource(R.string.privacy_consent_confirm_signin),
                dismissButtonText = stringResource(R.string.privacy_consent_decline_offline),
                onAgree = {
                    viewModel.confirmPrivacyConsent(pendingUser)
                },
                onDecline = {
                    viewModel.declinePrivacyConsent()
                },
                onViewFullPolicy = {
                    val privacyUrl = RemoteAppConfigManager.supportLinks.value.effectivePrivacyPolicyUrl(
                        "https://mahmudappsofficial-072.github.io/overtime-tracker-privacy-policy/"
                    )
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl))
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Log.w("MainActivity", "Unable to open privacy policy link: ${e.message}")
                    }
                }
            )
        }

        // Optional / Flexible Update Dialog
        if (currentUpdate != null && !currentUpdate.isForceUpdate) {
            ForceUpdateDialog(
                updateInfo = currentUpdate,
                lang = effectiveLangTag,
                onDismissOptional = {
                    viewModel.dismissOptionalUpdate()
                }
            )
        }

        // Full-screen Post-Sign-In / Consent Restore Loading Gate overlay preserves tab & scroll position
        AnimatedVisibility(
            visible = shouldShowPostSignInGate,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(240))
        ) {
            StartupLoadingGateScreen(
                isSilentAuthInFlight = false,
                postSignInStage = signInRestoreGateStage
            )
        }
        }
    }
    }

    // Priority 1a: Online-only Fullscreen Maintenance Lock (bypassed 100% offline).
    // Strictly ordered AFTER StealthLocked & ForceUpdateRequired; preserves workspace underneath.
    val canHostRemoteOverlays = topLevelGateKey != "stealth" && topLevelGateKey != "force_update"
    val activeBlockingNotice = resolvedRemoteNotices.blockingNotice
    val activeDialogNotice = resolvedRemoteNotices.dialogNotice
    if (canHostRemoteOverlays && activeMaintenanceLock) {
        FullscreenMaintenanceOverlay(
            flags = remoteFlags,
            effectiveLang = effectiveLangTag,
            isChecking = isCheckingRemoteConfig,
            onCheckAgain = {
                remoteWindowClockMs = System.currentTimeMillis()
                coroutineScope.launch {
                    RemoteAppConfigManager.refreshIfDue(
                        context = context,
                        force = true,
                        triggerVersionCheck = { viewModel.refreshUpdateCheckFromManifest() }
                    )
                }
            }
        )
    } else if (canHostRemoteOverlays && isInternetActive && activeBlockingNotice != null) {
        FullscreenBlockingNoticeOverlay(
            notice = activeBlockingNotice,
            effectiveLang = effectiveLangTag,
            isChecking = isCheckingRemoteConfig,
            onCheckAgain = {
                remoteWindowClockMs = System.currentTimeMillis()
                coroutineScope.launch {
                    RemoteAppConfigManager.refreshIfDue(
                        context = context,
                        force = true,
                        triggerVersionCheck = { viewModel.refreshUpdateCheckFromManifest() }
                    )
                }
            }
        )
    } else if (canHostRemoteOverlays && !shouldShowPostSignInGate && activeDialogNotice != null) {
        // Priority 2: Always-dismissible Modal Dialog Notice (max 1 at a time, highest severity first).
        InAppNoticeModalDialog(
            notice = activeDialogNotice,
            effectiveLang = effectiveLangTag,
            onDismiss = { id -> RemoteAppConfigManager.dismissNotice(context, id) }
        )
    }
    }
}

@Composable
internal fun StartupLoadingGateScreen(
    isSilentAuthInFlight: Boolean = false,
    postSignInStage: SignInRestoreGateStage = SignInRestoreGateStage.IDLE
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_initial_loading_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
            Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.5.dp,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("app_initial_loading_indicator")
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            val statusHintResId = when (postSignInStage) {
                SignInRestoreGateStage.VERIFYING_ACCOUNT -> R.string.verifying_account_label
                SignInRestoreGateStage.RESTORING_CLOUD_DATA -> R.string.restoring_cloud_data_label
                SignInRestoreGateStage.IDLE -> if (isSilentAuthInFlight) R.string.signing_in_label else null
            }
            if (statusHintResId != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val hintTag = if (postSignInStage == SignInRestoreGateStage.RESTORING_CLOUD_DATA) {
                    "app_post_signin_restoring_hint"
                } else {
                    "app_initial_loading_auth_hint"
                }
                Text(
                    text = stringResource(statusHintResId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(hintTag)
                )
            }
        }
        }
    }
}
