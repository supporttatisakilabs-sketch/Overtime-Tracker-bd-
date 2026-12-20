package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PersonalExpenseRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.TrashItem
import com.example.data.model.UserProfile
import com.example.data.repository.OvertimeRepository
import com.example.receiver.MyFirebaseMessagingService
import com.example.receiver.ReminderScheduler
import com.example.util.AnnualLeaveBalanceSummary
import com.example.util.AppCustomizeManager
import com.example.util.AppToastType
import com.example.util.CloudSyncDiagnosticState
import com.example.util.CloudSyncDiagnostics
import com.example.util.LaborLawCalculator
import com.example.util.LanguageManager
import com.example.util.LeaveBalanceAndHolidayCalculator
import com.example.util.PaydayCountdownCalculator
import com.example.util.PaydayCountdownResult
import com.example.util.SyncFailureCategory
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class UiToastEvent(
    val message: String,
    val type: AppToastType = AppToastType.ERROR
)

class OvertimeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: OvertimeRepository
    private val _pendingConsentUser = MutableStateFlow<FirebaseUser?>(null)
    val pendingConsentUser: StateFlow<FirebaseUser?> = _pendingConsentUser.asStateFlow()

    private val _isInitialSyncComplete = MutableStateFlow(false)
    val isInitialSyncComplete: StateFlow<Boolean> = _isInitialSyncComplete.asStateFlow()

    private val _isUpdateCheckSettled = MutableStateFlow(false)
    val isUpdateCheckSettled: StateFlow<Boolean> = _isUpdateCheckSettled.asStateFlow()

    private val _appUpdateInfo = MutableStateFlow<com.example.util.AppUpdateInfo?>(null)
    val appUpdateInfo: StateFlow<com.example.util.AppUpdateInfo?> = _appUpdateInfo.asStateFlow()

    private val _isFirstLaunchLanguageConfirmed = MutableStateFlow(
        LanguageManager.isFirstLaunchLanguageConfirmed(application)
    )
    val isFirstLaunchLanguageConfirmed: StateFlow<Boolean> = _isFirstLaunchLanguageConfirmed.asStateFlow()

    private val hasStartedColdStartBootstrap = java.util.concurrent.atomic.AtomicBoolean(false)

    private val _isSilentAuthCheckComplete = MutableStateFlow(
        com.example.data.auth.AuthManager.currentUser.value != null ||
            com.example.data.auth.AuthPreferenceStore.isAutoSignInSuppressed(application) ||
            !com.example.util.NetworkMonitor.hasAnyInternetConnection(application)
    )
    val isSilentAuthCheckComplete: StateFlow<Boolean> = _isSilentAuthCheckComplete.asStateFlow()

    private val _isSilentAuthInFlight = MutableStateFlow(false)
    val isSilentAuthInFlight: StateFlow<Boolean> = _isSilentAuthInFlight.asStateFlow()

    private val _pendingReconnectSilentSignIn = MutableStateFlow(false)
    val pendingReconnectSilentSignIn: StateFlow<Boolean> = _pendingReconnectSilentSignIn.asStateFlow()

    private val _isSigningOut = MutableStateFlow(false)
    val isSigningOut: StateFlow<Boolean> = _isSigningOut.asStateFlow()

    private val _signInRestoreGateStage = MutableStateFlow(com.example.util.SignInRestoreGateStage.IDLE)
    val signInRestoreGateStage: StateFlow<com.example.util.SignInRestoreGateStage> = _signInRestoreGateStage.asStateFlow()

    val isPostSignInRestoring: StateFlow<Boolean> = _signInRestoreGateStage
        .map { it != com.example.util.SignInRestoreGateStage.IDLE }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    private val _signInRestoreCompletedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val signInRestoreCompletedEvent: SharedFlow<Unit> = _signInRestoreCompletedEvent.asSharedFlow()

    private val _openSalarySetupForRestoreEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openSalarySetupForRestoreEvent: SharedFlow<Unit> = _openSalarySetupForRestoreEvent.asSharedFlow()

    private val _uiMessage = MutableSharedFlow<UiToastEvent>(extraBufferCapacity = 1)
    val uiMessage: SharedFlow<UiToastEvent> = _uiMessage.asSharedFlow()

    private val _paydayDateKey = MutableStateFlow(
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    )

    @Volatile
    private var isManualSignInActive = false

    @Volatile
    private var isSilentAutoSignInActive = false

    private val hasAttemptedOnlineSilentAuthThisSession = java.util.concurrent.atomic.AtomicBoolean(false)

    @Volatile
    private var lastForegroundProbeAtMs = 0L

    private fun effectiveLang(): String {
        return LanguageManager.getEffectiveLanguageTag(getApplication(), userProfile.value.language)
    }

    private fun localizedStr(@StringRes resId: Int, vararg args: Any): String {
        val lctx = LanguageManager.getLocalizedContext(getApplication(), userProfile.value.language)
        return if (args.isEmpty()) lctx.getString(resId) else lctx.getString(resId, *args)
    }

    private fun lockedMonthMessage(): String {
        return localizedStr(R.string.msg_past_month_locked)
    }

    private fun clearedMonthBlockedMessage(): String {
        return localizedStr(R.string.msg_month_cleared_blocked)
    }

    private suspend fun isYearMonthLocked(ym: String): Boolean {
        val settings = repository.getMonthlySalarySettingsOnce(ym)
        return com.example.util.MonthLockPolicy.resolveIsMonthLocked(ym, settings?.isLocked)
    }

    private suspend fun isYearMonthCleared(ym: String): Boolean {
        return repository.isMonthClearedOnce(ym)
    }

    init {
        val db = AppDatabase.getDatabase(application)
        repository = OvertimeRepository(db, application)
        viewModelScope.launch {
            repository.backfillLegacyFestivalBonusesIfNeeded()
            repository.cleanupDuplicateDates()
            var isFirstEmission = true
            com.example.data.auth.AuthManager.currentUser.collect { user ->
                try {
                    if (user != null) {
                        if (!isManualSignInActive && !isSilentAutoSignInActive) {
                            val localProfile = repository.getProfileOnce()
                            val lastSyncedUid = com.example.data.auth.AuthPreferenceStore.getLastSyncedUid(getApplication())
                            val isCrossAccount = com.example.util.CloudSyncPolicy.isCrossAccountLocalDataIsolationRequired(
                                lastSyncedUid = lastSyncedUid,
                                currentUid = user.uid
                            )
                            val hasLocalConsent = localProfile.hasAcceptedPrivacyPolicy && !isCrossAccount
                            val isOnline = com.example.util.NetworkMonitor.hasAnyInternetConnection(getApplication())
                            val cloudConsent = if (!hasLocalConsent && isOnline) {
                                repository.checkUserConsentDetailsInCloud(user.uid)
                            } else {
                                null
                            }
                            val alreadyConsented = if (hasLocalConsent) true else (cloudConsent?.hasConsent == true)

                            if (alreadyConsented && !hasLocalConsent) {
                                val cloudConsentTime = cloudConsent?.consentTimestamp ?: 0L
                                if (cloudConsentTime > 0L) {
                                    repository.markConsentGivenLocally(cloudConsentTime)
                                } else {
                                    repository.markConsentGivenLocally()
                                }
                            }

                            val startupDecision = com.example.util.CloudSyncPolicy.evaluateStartupSyncDecision(
                                isSignedIn = true,
                                hasPrivacyConsent = alreadyConsented,
                                isOnline = isOnline,
                                hasCompletedInitialRestoreForUid = repository.hasCompletedInitialRestoreForCurrentUser(),
                                hasPendingLocalDirtyData = repository.hasPendingLocalChanges()
                            )

                            if (startupDecision.shouldRunSync) {
                                lastForegroundProbeAtMs = System.currentTimeMillis()
                                repository.fullAutoSyncAndRestore(
                                    forceFullSync = false,
                                    prefetchedRootExists = cloudConsent?.rootExists,
                                    prefetchedRootData = cloudConsent?.rootData
                                )
                                val syncedProfile = repository.getProfileOnce()
                                applyRestoredAccountLanguageAtomically(
                                    profileAfterSync = syncedProfile,
                                    cloudRootData = cloudConsent?.rootData
                                )
                            }
                        }
                    } else {
                        repository.getProfileOnce()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("OvertimeViewModel", "Initial auth/sync observer error: ${e.message}", e)
                } finally {
                    if (isFirstEmission) {
                        isFirstEmission = false
                        delay(50)
                        _isInitialSyncComplete.value = true
                    }
                }
            }
        }
        viewModelScope.launch {
            var wasOnline: Boolean? = null
            com.example.util.NetworkMonitor.observeIsOnline(getApplication()).collect { isOnline ->
                val transitionedToOnline = (wasOnline == false && isOnline)
                wasOnline = isOnline
                if (!isOnline) {
                    _pendingReconnectSilentSignIn.value = false
                    return@collect
                }
                if (isManualSignInActive || isSilentAutoSignInActive) return@collect

                val user = com.example.data.auth.AuthManager.currentUser.value
                if (user == null) {
                    val isSuppressed = com.example.data.auth.AuthPreferenceStore.isAutoSignInSuppressed(getApplication())
                    if (shouldRequestReconnectSilentSignIn(
                            isAlreadySignedIn = false,
                            isAutoSignInSuppressed = isSuppressed,
                            isOnline = true,
                            isManualSignInActive = isManualSignInActive,
                            isSilentAutoSignInActive = isSilentAutoSignInActive,
                            hasAttemptedOnlineSilentAuthThisSession = hasAttemptedOnlineSilentAuthThisSession.get()
                        ) && (transitionedToOnline || _isSilentAuthCheckComplete.value)
                    ) {
                        _pendingReconnectSilentSignIn.value = true
                    }
                    return@collect
                }

                if (!transitionedToOnline) return@collect

                var localProfile = repository.getProfileOnce()
                var prefetchedRootExists: Boolean? = null
                var prefetchedRootData: Map<String, Any?>? = null
                if (!localProfile.hasAcceptedPrivacyPolicy) {
                    val cloudConsent = repository.checkUserConsentDetailsInCloud(user.uid)
                    if (cloudConsent.hasConsent) {
                        val effectiveTime = cloudConsent.consentTimestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
                        repository.markConsentGivenLocally(effectiveTime)
                        localProfile = repository.getProfileOnce()
                        prefetchedRootExists = cloudConsent.rootExists
                        prefetchedRootData = cloudConsent.rootData
                    } else if (cloudConsent.errorCategory == SyncFailureCategory.NONE) {
                        _pendingConsentUser.value = user
                        return@collect
                    }
                }

                val reconnectDecision = com.example.util.CloudSyncPolicy.evaluateReconnectSyncDecision(
                    isSignedIn = true,
                    hasPrivacyConsent = localProfile.hasAcceptedPrivacyPolicy,
                    isOnline = true,
                    hasCompletedInitialRestoreForUid = repository.hasCompletedInitialRestoreForCurrentUser(),
                    hasPendingLocalDirtyData = repository.hasPendingLocalChanges()
                )
                if (!reconnectDecision.shouldRunSync) return@collect

                try {
                    when (reconnectDecision.reason) {
                        com.example.util.StartupSyncReason.NEEDS_INITIAL_RESTORE ->
                            repository.fullAutoSyncAndRestore(
                                forceFullSync = false,
                                prefetchedRootExists = prefetchedRootExists,
                                prefetchedRootData = prefetchedRootData
                            )
                        com.example.util.StartupSyncReason.HAS_PENDING_LOCAL_CHANGES ->
                            repository.syncPendingMutationsIfOnline()
                        else -> Unit
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("OvertimeViewModel", "Reconnect sync error: ${e.message}")
                }
            }
        }
    }

    val trashItems: StateFlow<List<TrashItem>> = repository.allTrashItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val currentMonthStr = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private val _selectedYearMonth = MutableStateFlow(currentMonthStr)
    val selectedYearMonth: StateFlow<String> = _selectedYearMonth.asStateFlow()

    private val _isProfileLoaded = MutableStateFlow(false)
    val isProfileLoaded: StateFlow<Boolean> = _isProfileLoaded.asStateFlow()

    val userProfile: StateFlow<UserProfile> = repository.userProfile
        .onEach { _isProfileLoaded.value = true }
        .map { it ?: UserProfile() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserProfile()
        )

    val allOvertimeRecords: StateFlow<List<OvertimeRecord>> = repository.getAllOvertimeRecords()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val annualEarnedLeave: StateFlow<com.example.util.EarnedLeaveSummary> = combine(
        allOvertimeRecords,
        _selectedYearMonth
    ) { records, yearMonth ->
        val targetYear = com.example.util.EarnedLeaveCalculator.extractTargetYear(yearMonth)
        com.example.util.EarnedLeaveCalculator.calculateAnnualEarnedLeave(
            allRecords = records,
            targetYear = targetYear
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = com.example.util.EarnedLeaveCalculator.calculateAnnualEarnedLeave(
            allRecords = emptyList(),
            targetYear = com.example.util.EarnedLeaveCalculator.extractTargetYear(currentMonthStr)
        )
    )

    val annualLeaveBalance: StateFlow<AnnualLeaveBalanceSummary> = combine(
        allOvertimeRecords,
        _selectedYearMonth,
        annualEarnedLeave
    ) { records, yearMonth, earnedSummary ->
        val targetYear = com.example.util.EarnedLeaveCalculator.extractTargetYear(yearMonth)
        LeaveBalanceAndHolidayCalculator.calculateAnnualLeaveBalance(
            allRecords = records,
            targetYear = targetYear,
            earnedSummary = earnedSummary
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LeaveBalanceAndHolidayCalculator.calculateAnnualLeaveBalance(
            allRecords = emptyList(),
            targetYear = com.example.util.EarnedLeaveCalculator.extractTargetYear(currentMonthStr)
        )
    )

    fun refreshPaydayCalendarDate() {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (_paydayDateKey.value != todayKey) {
            _paydayDateKey.value = todayKey
        }
    }

    val paydayCountdown: StateFlow<PaydayCountdownResult> = combine(
        userProfile,
        AppCustomizeManager.paydayDisplayModeFlow,
        _paydayDateKey
    ) { profile, displayMode, _ ->
        PaydayCountdownCalculator.calculateCountdown(
            customPayDayOfMonth = profile.customPayDayOfMonth,
            displayMode = displayMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PaydayCountdownCalculator.calculateCountdown(
            customPayDayOfMonth = 0,
            displayMode = AppCustomizeManager.getPaydayDisplayMode(application)
        )
    )

    val previousMonthSettings: StateFlow<com.example.data.model.MonthlySalarySettings?> = repository
        .getMonthlySalarySettings(com.example.util.MonthLockPolicy.getPreviousCalendarYearMonth())
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val monthlyOtRecords: StateFlow<List<OvertimeRecord>> = _selectedYearMonth
        .flatMapLatest { ym -> repository.getOvertimeRecords(ym) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val monthlyPieceRecords: StateFlow<List<PieceRateRecord>> = _selectedYearMonth
        .flatMapLatest { ym -> repository.getPieceRateRecords(ym) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentMonthSettings: StateFlow<com.example.data.model.MonthlySalarySettings?> = _selectedYearMonth
        .flatMapLatest { ym -> repository.getMonthlySalarySettings(ym) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val monthlyDeductions: StateFlow<List<com.example.data.model.DeductionRecord>> = _selectedYearMonth
        .flatMapLatest { ym -> repository.getDeductionsForMonth(ym) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val monthlyPersonalExpenses: StateFlow<List<PersonalExpenseRecord>> = _selectedYearMonth
        .flatMapLatest { ym -> repository.getPersonalExpensesForMonth(ym) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allPersonalExpenses: StateFlow<List<PersonalExpenseRecord>> = repository.getAllPersonalExpenses()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allPieceRecords: StateFlow<List<PieceRateRecord>> = repository.getAllPieceRecords()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allDeductions: StateFlow<List<com.example.data.model.DeductionRecord>> = repository.getAllDeductions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allMonthlySalarySettings: StateFlow<List<MonthlySalarySettings>> = repository.getAllMonthlySalarySettings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val syncDiagnostics: StateFlow<CloudSyncDiagnosticState> = repository.syncDiagnostics

    val clearedMonths: StateFlow<Set<String>> = repository.getClearedMonthsFlow()
        .map { list -> list.map { it.yearMonth }.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    private val _hasDismissedModeGuide = MutableStateFlow(repository.hasDismissedModeGuidePref())
    val hasDismissedModeGuide: StateFlow<Boolean> = _hasDismissedModeGuide.asStateFlow()

    val isEffectiveSalaryConfigured: StateFlow<Boolean> = combine(
        userProfile,
        allMonthlySalarySettings
    ) { profile, monthList ->
        val configuredNow = com.example.util.SalaryOnboardingPolicy.isSalaryConfigured(profile, monthList)
        if (configuredNow) {
            if (!repository.isSalaryOnboardingCompletedPref()) {
                repository.setSalaryOnboardingCompletedPref(true)
            }
            if (!_hasDismissedModeGuide.value) {
                repository.setHasDismissedModeGuidePref(true)
                _hasDismissedModeGuide.value = true
            }
        }
        configuredNow || repository.isSalaryOnboardingCompletedPref()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = repository.isSalaryOnboardingCompletedPref()
    )

    fun markModeGuideDismissed() {
        repository.setHasDismissedModeGuidePref(true)
        _hasDismissedModeGuide.value = true
    }

    fun triggerAutoSyncOnForeground() {
        val user = com.example.data.auth.AuthManager.currentUser.value ?: return
        if (isManualSignInActive || isSilentAutoSignInActive || !_isInitialSyncComplete.value) return
        viewModelScope.launch {
            val isOnline = com.example.util.NetworkMonitor.hasAnyInternetConnection(getApplication())
            val localProfile = repository.getProfileOnce()
            val hasCompletedInitial = repository.hasCompletedInitialRestoreForCurrentUser()
            val hasPendingDirty = repository.hasPendingLocalChanges()
            val now = System.currentTimeMillis()

            val action = com.example.util.CloudSyncPolicy.evaluateForegroundSyncAction(
                isSignedIn = true,
                isManualSignInActive = isManualSignInActive,
                hasPrivacyConsent = localProfile.hasAcceptedPrivacyPolicy,
                isOnline = isOnline,
                hasCompletedInitialRestoreForUid = hasCompletedInitial,
                hasPendingLocalDirtyData = hasPendingDirty,
                nowMillis = now,
                lastForegroundProbeMillis = lastForegroundProbeAtMs
            )

            when (action) {
                com.example.util.ForegroundSyncAction.FULL_RESTORE_OR_PROBE -> {
                    lastForegroundProbeAtMs = now
                    repository.fullAutoSyncAndRestore(forceFullSync = false)
                }
                com.example.util.ForegroundSyncAction.FLUSH_PENDING_LOCAL -> {
                    repository.triggerPendingSync()
                }
                com.example.util.ForegroundSyncAction.NONE -> {
                    Log.d("OvertimeViewModel", "Foreground auto-sync skipped/throttled for ${user.uid}")
                }
            }
        }
    }

    val festivalBonusesByMonth: StateFlow<Map<String, com.example.util.FestivalBonusEntry>> =
        repository.getAllFestivalBonuses()
            .map { list -> list.associate { it.yearMonth to it.toFestivalBonusEntry() } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyMap()
            )

    private data class MonthlyFlowBundle(
        val profile: UserProfile,
        val monthSnapshot: MonthlySalarySettings?,
        val otList: List<OvertimeRecord>,
        val pieceList: List<PieceRateRecord>,
        val deductionList: List<DeductionRecord>,
        val bonusMap: Map<String, com.example.util.FestivalBonusEntry>
    )

    // Summary calculation state - Reactively combines selectedYearMonth, userProfile, month snapshot settings, OT, piece, deduction records, festival bonuses, and cleared months
    val monthlySummary = combine(
        _selectedYearMonth,
        combine(
            userProfile,
            currentMonthSettings,
            monthlyOtRecords,
            monthlyPieceRecords,
            monthlyDeductions
        ) { profile, monthSnapshot, otList, pieceList, deductionList ->
            MonthlyFlowBundle(profile, monthSnapshot, otList, pieceList, deductionList, emptyMap())
        },
        festivalBonusesByMonth,
        clearedMonths
    ) { yearMonth, bundle, bonusMap, clearedSet ->
        val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        computeMonthlySummary(
            selectedYearMonth = yearMonth,
            currentCalendarYm = currentCalendarYm,
            profile = bundle.profile,
            monthSnapshot = bundle.monthSnapshot,
            otList = bundle.otList,
            pieceList = bundle.pieceList,
            deductionList = bundle.deductionList,
            festivalBonusEntry = bonusMap[yearMonth],
            isMonthCleared = yearMonth in clearedSet
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MonthlySummaryState()
    )

    val isSelectedMonthCleared: StateFlow<Boolean> = combine(
        _selectedYearMonth,
        clearedMonths
    ) { ym, clearedSet ->
        ym in clearedSet
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    suspend fun getMonthDataCounts(yearMonth: String): com.example.data.repository.MonthDataCounts {
        return repository.getMonthDataCounts(yearMonth)
    }

    fun clearMonthData(yearMonth: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val success = repository.clearMonthData(yearMonth)
                val formattedYm = LanguageManager.formatYearMonth(yearMonth, effectiveLang())
                if (success) {
                    _uiMessage.tryEmit(
                        UiToastEvent(
                            localizedStr(R.string.clear_month_success_toast, formattedYm),
                            AppToastType.SUCCESS
                        )
                    )
                } else {
                    _uiMessage.tryEmit(
                        UiToastEvent(
                            localizedStr(R.string.clear_month_failed_toast),
                            AppToastType.ERROR
                        )
                    )
                }
                onComplete(success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("OvertimeViewModel", "Failed to clear month $yearMonth: ${e.message}", e)
                _uiMessage.tryEmit(UiToastEvent(localizedStr(R.string.clear_month_failed_toast), AppToastType.ERROR))
                onComplete(false)
            }
        }
    }

    fun restoreMonthFromProfile(yearMonth: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                val outcome = repository.restoreMonthFromProfileWithOutcome(yearMonth, currentCalendarYm)
                val formattedYm = LanguageManager.formatYearMonth(yearMonth, effectiveLang())
                if (outcome.unCleared) {
                    if (outcome.needsProfileSetup) {
                        _uiMessage.tryEmit(
                            UiToastEvent(
                                localizedStr(R.string.restore_month_needs_profile_setup_toast, formattedYm),
                                AppToastType.INFO
                            )
                        )
                        _openSalarySetupForRestoreEvent.tryEmit(Unit)
                    } else {
                        _uiMessage.tryEmit(
                            UiToastEvent(
                                localizedStr(R.string.restore_month_success_toast, formattedYm),
                                AppToastType.SUCCESS
                            )
                        )
                    }
                }
                onComplete(outcome.unCleared)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("OvertimeViewModel", "Failed to restore month $yearMonth: ${e.message}", e)
                onComplete(false)
            }
        }
    }

    fun saveFestivalBonus(entry: com.example.util.FestivalBonusEntry) {
        viewModelScope.launch {
            if (isYearMonthCleared(entry.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(entry.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.saveFestivalBonus(entry)
        }
    }

    fun removeFestivalBonus(yearMonth: String) {
        viewModelScope.launch {
            if (isYearMonthCleared(yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.deleteFestivalBonus(yearMonth)
        }
    }

    fun setYearMonth(yearMonth: String) {
        _selectedYearMonth.value = yearMonth
    }

    fun refreshMonthRolloverIfNeeded() {
        viewModelScope.launch {
            val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            repository.autoFinalizePastMonthSnapshots(currentCalendarYm)
        }
    }

    fun addDeduction(type: String, date: String, amount: Double, description: String = "") {
        viewModelScope.launch {
            val ym = if (date.length >= 7) date.substring(0, 7) else _selectedYearMonth.value
            if (isYearMonthCleared(ym)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(ym)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            repository.ensureMonthSnapshotExists(ym, repository.getProfileOnce(), currentCalendarYm)
            val record = com.example.data.model.DeductionRecord(
                type = type,
                date = date,
                yearMonth = ym,
                amount = amount,
                description = description.trim()
            )
            repository.saveDeduction(record)
        }
    }

    fun deleteDeduction(id: Long) {
        viewModelScope.launch {
            val existing = repository.getDeductionById(id)
            if (existing != null && isYearMonthCleared(existing.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (existing != null && isYearMonthLocked(existing.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.deleteDeduction(id)
        }
    }

    fun moveDeductionToTrash(record: com.example.data.model.DeductionRecord) {
        viewModelScope.launch {
            if (isYearMonthCleared(record.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(record.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.moveDeductionToTrash(record)
        }
    }

    fun addOrUpdatePersonalExpense(
        id: Long = 0,
        category: String,
        date: String,
        amount: Double,
        note: String = ""
    ) {
        viewModelScope.launch {
            val safeAmount = if (amount.isFinite() && amount > 0.0) amount else 0.0
            if (safeAmount <= 0.0) return@launch
            val cleanDate = date.trim()
            val ym = if (cleanDate.length >= 7) cleanDate.substring(0, 7) else _selectedYearMonth.value
            if (isYearMonthCleared(ym)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            val existing = if (id > 0L) repository.getPersonalExpenseById(id) else null
            val now = System.currentTimeMillis()
            val record = PersonalExpenseRecord(
                id = id,
                category = CloudSyncDiagnostics.sanitizePersonalExpenseCategory(category),
                date = cleanDate,
                yearMonth = ym,
                amount = safeAmount,
                note = CloudSyncDiagnostics.clampBoundedString(note, 500),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            repository.savePersonalExpense(record)
        }
    }

    fun deletePersonalExpense(id: Long) {
        viewModelScope.launch {
            val existing = repository.getPersonalExpenseById(id)
            if (existing != null && isYearMonthCleared(existing.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.deletePersonalExpense(id)
        }
    }

    fun updateCustomPayDayOfMonth(dayOfMonth: Int) {
        viewModelScope.launch {
            val clamped = dayOfMonth.coerceIn(0, 31)
            val current = repository.getProfileOnce()
            if (current.customPayDayOfMonth != clamped) {
                repository.saveProfile(current.copy(customPayDayOfMonth = clamped))
            }
        }
    }

    fun applyIncrementToCurrentMonth(newBasicSalary: Double, newCustomOtRate: Double? = null) {
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            val updated = buildIncrementUpdatedProfile(
                current = current,
                newBasicSalary = newBasicSalary,
                newCustomOtRate = newCustomOtRate
            )
            updateProfile(updated)
        }
    }

    fun previousMonth() {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance()
        cal.time = sdf.parse(_selectedYearMonth.value) ?: Date()
        cal.add(Calendar.MONTH, -1)
        _selectedYearMonth.value = sdf.format(cal.time)
    }

    fun nextMonth() {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance()
        cal.time = sdf.parse(_selectedYearMonth.value) ?: Date()
        cal.add(Calendar.MONTH, 1)
        _selectedYearMonth.value = sdf.format(cal.time)
    }

    fun setLanguage(tag: String) {
        val normalized = LanguageManager.normalizeProfileLanguage(tag)
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            if (current.language != normalized) {
                repository.saveProfile(current.copy(language = normalized))
            }
            withContext(Dispatchers.Main.immediate) {
                LanguageManager.applyAppLanguage(normalized)
                val ctx = getApplication<Application>()
                ReminderScheduler.createNotificationChannel(ctx)
                MyFirebaseMessagingService.createFcmChannel(ctx)
            }
        }
    }

    fun syncSystemAppLocaleToProfile(settingTag: String) {
        val normalized = LanguageManager.normalizeProfileLanguage(settingTag)
        viewModelScope.launch {
            val current = repository.getProfileOnce()
            if (current.language != normalized) {
                repository.saveProfile(current.copy(language = normalized))
            }
            val ctx = getApplication<Application>()
            ReminderScheduler.createNotificationChannel(ctx)
            MyFirebaseMessagingService.createFcmChannel(ctx)
        }
    }

    fun toggleLanguage() {
        val currentEff = LanguageManager.getEffectiveLanguageTag(getApplication(), userProfile.value.language)
        setLanguage(if (currentEff == "bn") "en" else "bn")
    }

    fun acceptPrivacyPolicy() {
        viewModelScope.launch {
            val current = userProfile.value
            val now = System.currentTimeMillis()
            val updated = current.copy(
                hasAcceptedPrivacyPolicy = true,
                privacyPolicyAcceptedAt = now
            )
            repository.saveProfile(updated)
        }
    }

    fun updateProfile(updated: UserProfile) {
        viewModelScope.launch {
            val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            val prevProfile = repository.getProfileOnce()
            // Freeze past months (and immediate previous month) using previous baseline BEFORE updating UserProfile
            repository.autoFinalizePastMonthSnapshots(currentCalendarYm, autoSync = false)
            val prevYm = com.example.util.MonthLockPolicy.getPreviousCalendarYearMonth()
            if (prevYm < currentCalendarYm && !repository.isMonthClearedOnce(prevYm)) {
                val shouldLockPrev = com.example.util.MonthLockPolicy.resolveIsMonthLocked(prevYm, null)
                repository.freezeMonthSnapshotIfMissing(
                    ym = prevYm,
                    profile = prevProfile,
                    isLocked = shouldLockPrev,
                    autoSync = false
                )
            }

            repository.saveProfile(updated, autoSync = false)
            if (com.example.util.SalaryOnboardingPolicy.isSalaryConfigured(updated)) {
                repository.setSalaryOnboardingCompletedPref(true)
                markModeGuideDismissed()
            }

            // Profile edits apply strictly to the running calendar month (and future default template),
            // leaving all past months, already-customized future months, and cleared months untouched.
            if (!repository.isMonthClearedOnce(currentCalendarYm)) {
                val existingRunningYm = repository.getMonthlySalarySettingsOnce(currentCalendarYm)
                val now = System.currentTimeMillis()
                val otRate = LaborLawCalculator.getHourlyOtRate(updated)
                val snapshot = buildRunningMonthProfileUpdatedSnapshot(
                    currentCalendarYm = currentCalendarYm,
                    updatedProfile = updated,
                    existingRunningSnapshot = existingRunningYm,
                    nowMillis = now
                )
                repository.saveMonthlySalarySettings(snapshot, autoSync = false)
                repository.updateRunningMonthOvertimeRates(currentCalendarYm, otRate, autoSync = false)
            }
            repository.triggerPendingSync()
        }
    }

    fun setMonthLockStatus(yearMonth: String, isLocked: Boolean) {
        viewModelScope.launch {
            if (isYearMonthCleared(yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.setMonthLockStatus(yearMonth, isLocked)
            val msg = if (isLocked) {
                localizedStr(R.string.msg_month_locked_toast)
            } else {
                localizedStr(R.string.msg_month_unlocked_toast)
            }
            _uiMessage.tryEmit(
                UiToastEvent(
                    message = msg,
                    type = if (isLocked) AppToastType.INFO else AppToastType.SUCCESS
                )
            )
        }
    }

    fun addOrUpdateOvertime(
        id: Long = 0,
        date: String,
        otHours: Double,
        hasNightBill: Boolean,
        hasTiffinBill: Boolean,
        isHoliday: Boolean,
        shiftType: String = "REGULAR",
        note: String,
        leaveCategory: String = ""
    ) {
        viewModelScope.launch {
            val ym = if (date.length >= 7) date.substring(0, 7) else _selectedYearMonth.value
            if (isYearMonthCleared(ym)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(ym)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            if (id != 0L) {
                val existingRecord = repository.getOvertimeById(id)
                if (existingRecord != null && isYearMonthCleared(existingRecord.yearMonth)) {
                    _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                    return@launch
                }
                if (existingRecord != null && isYearMonthLocked(existingRecord.yearMonth)) {
                    _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                    return@launch
                }
            }
            val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            val profile = repository.getProfileOnce()

            // Ensure a snapshot for this month exists (including custom/zero-basic profiles)
            val existingMonthSettings = repository.ensureMonthSnapshotExists(ym, profile, currentCalendarYm)

            // Snapshot-first: whenever the month has its own snapshot (past, running, or future), use its rate
            val effectiveRate = resolveEffectiveHourlyOtRate(profile, existingMonthSettings)

            val sanitizedIsHoliday = com.example.util.OtCalendarHelper.normalizeIsHolidayForSave(
                shiftType = shiftType,
                isHoliday = isHoliday
            )
            val sanitizedLeaveCategory = if (shiftType == "LEAVE") {
                CloudSyncDiagnostics.sanitizeLeaveCategory(leaveCategory)
            } else {
                ""
            }

            val record = OvertimeRecord(
                id = id,
                date = date,
                yearMonth = ym,
                otHours = otHours,
                hasNightBill = hasNightBill,
                hasTiffinBill = hasTiffinBill,
                isHoliday = sanitizedIsHoliday,
                shiftType = shiftType,
                note = note,
                hourlyRateSnapshot = effectiveRate,
                calculatedAmount = otHours * effectiveRate,
                leaveCategory = sanitizedLeaveCategory
            )
            repository.insertOrUpdateOvertime(record)
        }
    }

    fun deleteOvertime(id: Long) {
        viewModelScope.launch {
            val existing = repository.getOvertimeById(id)
            if (existing != null && isYearMonthCleared(existing.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (existing != null && isYearMonthLocked(existing.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.deleteOvertime(id)
        }
    }

    fun addPieceRate(
        itemName: String,
        pieceCount: Int,
        ratePerPiece: Double,
        date: String,
        note: String = ""
    ) {
        viewModelScope.launch {
            val ym = if (date.length >= 7) date.substring(0, 7) else _selectedYearMonth.value
            if (isYearMonthCleared(ym)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(ym)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            repository.ensureMonthSnapshotExists(ym, repository.getProfileOnce(), currentCalendarYm)
            val total = pieceCount * ratePerPiece
            val record = PieceRateRecord(
                date = date,
                yearMonth = ym,
                itemName = itemName,
                pieceCount = pieceCount,
                ratePerPiece = ratePerPiece,
                totalAmount = total,
                note = note
            )
            repository.insertPieceRate(record)
        }
    }

    fun deletePieceRate(id: Long) {
        viewModelScope.launch {
            val existing = repository.getPieceRateById(id)
            if (existing != null && isYearMonthCleared(existing.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (existing != null && isYearMonthLocked(existing.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.deletePieceRate(id)
        }
    }

    fun moveOtToTrash(record: OvertimeRecord) {
        viewModelScope.launch {
            if (isYearMonthCleared(record.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(record.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.moveOvertimeToTrash(record)
        }
    }

    fun movePieceToTrash(record: PieceRateRecord) {
        viewModelScope.launch {
            if (isYearMonthCleared(record.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(record.yearMonth)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            repository.movePieceRateToTrash(record)
        }
    }

    fun restoreTrashItem(item: TrashItem) {
        viewModelScope.launch {
            val ym = when (item.itemType) {
                "OT" -> item.toOvertimeRecord()?.yearMonth
                "PIECE" -> item.toPieceRateRecord()?.yearMonth
                "ADVANCE", "APON_BAZAR", "DEDUCTION" -> item.toDeductionRecord()?.yearMonth
                else -> null
            } ?: if (item.date.length >= 7) item.date.substring(0, 7) else null
            if (ym != null && isYearMonthCleared(ym)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (ym != null && isYearMonthLocked(ym)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            if (ym != null) {
                val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                repository.ensureMonthSnapshotExists(ym, repository.getProfileOnce(), currentCalendarYm)
            }
            repository.restoreTrashItem(item)
        }
    }

    fun deleteTrashItemPermanently(item: TrashItem) {
        viewModelScope.launch {
            repository.deleteTrashItemPermanently(item)
        }
    }

    fun clearAllTrash() {
        viewModelScope.launch {
            repository.clearAllTrash()
        }
    }

    fun purgeExpiredTrash() {
        viewModelScope.launch {
            repository.purgeExpiredTrash()
        }
    }

    fun updateTargetHours(target: Double) {
        viewModelScope.launch {
            val targetYm = _selectedYearMonth.value
            if (isYearMonthCleared(targetYm)) {
                _uiMessage.tryEmit(UiToastEvent(clearedMonthBlockedMessage(), AppToastType.ERROR))
                return@launch
            }
            if (isYearMonthLocked(targetYm)) {
                _uiMessage.tryEmit(UiToastEvent(lockedMonthMessage(), AppToastType.ERROR))
                return@launch
            }
            val currentCalendarYm = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
            val currentProfile = repository.getProfileOnce()
            repository.autoFinalizePastMonthSnapshots(currentCalendarYm, autoSync = false)
            if (targetYm != currentCalendarYm) {
                repository.freezeMonthSnapshotIfMissing(
                    ym = currentCalendarYm,
                    profile = currentProfile,
                    isLocked = false,
                    autoSync = false
                )
            }
            val existingYm = repository.getMonthlySalarySettingsOnce(targetYm)
            val now = System.currentTimeMillis()
            val snapshot = buildTargetUpdatedSnapshot(
                targetYm = targetYm,
                currentCalendarYm = currentCalendarYm,
                newTargetHours = target,
                existingSnapshot = existingYm,
                baselineProfile = currentProfile,
                nowMillis = now
            )
            // Store strictly inside the target month's snapshot; never mutate global UserProfile
            repository.saveMonthlySalarySettings(snapshot, autoSync = false)
            repository.triggerPendingSync()
        }
    }

    val currentUser = com.example.data.auth.AuthManager.currentUser
    val isAuthLoading = com.example.data.auth.AuthManager.isLoading

    fun startColdStartBootstrapIfNeeded() {
        if (!hasStartedColdStartBootstrap.compareAndSet(false, true)) return
        val app = getApplication<Application>()
        if (!com.example.util.AppUpdateChecker.isNetworkAvailable(app)) {
            _isUpdateCheckSettled.value = true
            return
        }
        viewModelScope.launch {
            try {
                val update = kotlinx.coroutines.withTimeoutOrNull(
                    com.example.util.StartupCoordinator.UPDATE_CHECK_HARD_CAP_MS
                ) {
                    com.example.util.AppUpdateChecker.checkUpdate(app)
                }
                if (update != null) {
                    _appUpdateInfo.value = update
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OvertimeViewModel", "Cold-start update check skipped: ${e.message}")
            } finally {
                _isUpdateCheckSettled.value = true
            }
        }
    }

    fun refreshUpdateCheckOnResumeIfNeeded() {
        if (!_isUpdateCheckSettled.value || _appUpdateInfo.value != null) return
        val app = getApplication<Application>()
        if (!com.example.util.AppUpdateChecker.isNetworkAvailable(app)) return
        viewModelScope.launch {
            try {
                val update = com.example.util.AppUpdateChecker.checkUpdate(app)
                if (update != null) {
                    _appUpdateInfo.value = update
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OvertimeViewModel", "Resume update check skipped: ${e.message}")
            }
        }
    }

    fun dismissOptionalUpdate() {
        val current = _appUpdateInfo.value ?: return
        if (!current.isForceUpdate) {
            com.example.util.AppUpdateChecker.snoozeOptionalUpdate(
                getApplication(),
                current.latestVersionCode
            )
            _appUpdateInfo.value = null
        }
    }

    fun confirmFirstLaunchLanguageChoice(tag: String) {
        val resolved = LanguageManager.confirmFirstLaunchLanguage(getApplication(), tag)
        _isFirstLaunchLanguageConfirmed.value = true
        if (com.example.data.auth.AuthManager.currentUser.value != null) {
            syncSystemAppLocaleToProfile(resolved)
        }
    }

    fun isColdStartSilentAuthEligibleNow(): Boolean {
        val app = getApplication<Application>()
        val isOnline = com.example.util.NetworkMonitor.hasAnyInternetConnection(app)
        val isSuppressed = com.example.data.auth.AuthPreferenceStore.isAutoSignInSuppressed(app)
        val alreadySignedIn = com.example.data.auth.AuthManager.currentUser.value != null
        return shouldAttemptColdStartSilentSignIn(
            isAlreadySignedIn = alreadySignedIn,
            isAutoSignInSuppressed = isSuppressed,
            isOnline = isOnline,
            isStealthCoverActive = false,
            isRecoveryVerifyInProgress = false,
            hasAttemptedThisSession = hasAttemptedOnlineSilentAuthThisSession.get()
        )
    }

    private suspend fun applyRestoredAccountLanguageAtomically(
        profileAfterSync: UserProfile,
        cloudRootData: Map<String, Any?>?
    ) {
        val app = getApplication<Application>()
        val cloudSavedLang = (cloudRootData?.get("language") as? String)?.trim()?.takeIf { it.isNotBlank() }
        val hasConfiguredData = profileAfterSync.basicSalary > 0.0 ||
            (profileAfterSync.userName.isNotBlank() && profileAfterSync.userName != "মোঃ শ্রমিক ভাই") ||
            profileAfterSync.lastCloudSyncTime > 0L ||
            repository.hasAnyStoredUserRecordsOnce()

        if (com.example.util.StartupCoordinator.shouldConfirmFirstLaunchLanguageOnRestore(
                cloudSavedLanguage = cloudSavedLang,
                hasConfiguredAccountData = hasConfiguredData
            )
        ) {
            val langToApply = com.example.util.StartupCoordinator.resolvePostRestoreLanguageToApply(
                cloudSavedLanguage = cloudSavedLang,
                syncedProfileLanguage = profileAfterSync.language,
                hasConfiguredAccountData = hasConfiguredData
            )
            withContext(Dispatchers.Main.immediate) {
                if (langToApply != null) {
                    LanguageManager.confirmFirstLaunchLanguage(app, langToApply)
                } else {
                    LanguageManager.markFirstLaunchLanguageConfirmedSilently(app, commitSync = true)
                }
            }
            _isFirstLaunchLanguageConfirmed.value = true
        }
    }

    fun runColdStartSilentAutoSignInIfEligible(
        activityContext: android.content.Context,
        isStealthCoverActive: Boolean,
        isRecoveryVerifyInProgress: Boolean,
        isUpdateCheckSettled: Boolean = true,
        hasForceUpdate: Boolean = false
    ) {
        if (!isUpdateCheckSettled || hasForceUpdate || isStealthCoverActive || isRecoveryVerifyInProgress) {
            return
        }
        val isOnline = com.example.util.NetworkMonitor.hasAnyInternetConnection(getApplication())
        val isSuppressed = com.example.data.auth.AuthPreferenceStore.isAutoSignInSuppressed(getApplication())
        val alreadySignedIn = com.example.data.auth.AuthManager.currentUser.value != null

        val eligible = com.example.util.StartupCoordinator.shouldLaunchColdStartSilentAuth(
            isStealthCoverActive = isStealthCoverActive,
            isUpdateCheckSettled = isUpdateCheckSettled,
            hasForceUpdate = hasForceUpdate,
            isAlreadySignedIn = alreadySignedIn,
            isAutoSignInSuppressed = isSuppressed,
            isOnline = isOnline,
            hasAttemptedThisSession = hasAttemptedOnlineSilentAuthThisSession.get(),
            isRecoveryVerifyInProgress = isRecoveryVerifyInProgress
        )
        if (!eligible) {
            _isSilentAuthCheckComplete.value = true
            return
        }
        if (!hasAttemptedOnlineSilentAuthThisSession.compareAndSet(false, true)) {
            return
        }
        launchSilentAutoSignInInternal(activityContext)
    }

    fun runReconnectSilentAutoSignInIfEligible(
        activityContext: android.content.Context,
        isStealthCoverActive: Boolean,
        isRecoveryVerifyInProgress: Boolean,
        isAnyDialogOrSheetOpen: Boolean
    ) {
        val isOnline = com.example.util.NetworkMonitor.hasAnyInternetConnection(getApplication())
        val isSuppressed = com.example.data.auth.AuthPreferenceStore.isAutoSignInSuppressed(getApplication())
        val alreadySignedIn = com.example.data.auth.AuthManager.currentUser.value != null

        val eligible = shouldAttemptReconnectSilentSignIn(
            isAlreadySignedIn = alreadySignedIn,
            isAutoSignInSuppressed = isSuppressed,
            isOnline = isOnline,
            isStealthCoverActive = isStealthCoverActive,
            isRecoveryVerifyInProgress = isRecoveryVerifyInProgress,
            isAnyDialogOrSheetOpen = isAnyDialogOrSheetOpen,
            hasAttemptedOnlineSilentAuthThisSession = hasAttemptedOnlineSilentAuthThisSession.get()
        )
        if (!eligible) {
            if (alreadySignedIn || isSuppressed || hasAttemptedOnlineSilentAuthThisSession.get()) {
                _pendingReconnectSilentSignIn.value = false
            }
            return
        }
        if (!hasAttemptedOnlineSilentAuthThisSession.compareAndSet(false, true)) {
            _pendingReconnectSilentSignIn.value = false
            return
        }
        launchSilentAutoSignInInternal(activityContext)
    }

    private fun launchSilentAutoSignInInternal(activityContext: android.content.Context) {
        viewModelScope.launch {
            _pendingReconnectSilentSignIn.value = false
            isSilentAutoSignInActive = true
            _isSilentAuthInFlight.value = true
            try {
                executeColdStartSilentAutoSignIn(
                    attemptSilentSignIn = {
                        com.example.data.auth.AuthManager.attemptSilentAutoSignIn(
                            context = activityContext,
                            credentialFetchTimeoutMs = null
                        )
                    },
                    checkCloudConsent = { user ->
                        repository.checkUserConsentDetailsInCloud(user.uid)
                    },
                    onSignedInBeforeConsentCheck = {
                        // Prevent guest->uid recomposition flash on online reconnect while checking consent
                        if (_isSilentAuthCheckComplete.value) {
                            _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.VERIFYING_ACCOUNT
                        }
                    },
                    onConsentVerifiedAndSync = { user, cloudConsent ->
                        _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.RESTORING_CLOUD_DATA
                        com.example.data.auth.AuthPreferenceStore.setAutoSignInSuppressed(
                            getApplication(),
                            suppressed = false,
                            commitSync = true
                        )
                        applyConsentAndCompletePostSignIn(user, cloudConsent)
                        _signInRestoreCompletedEvent.tryEmit(Unit)
                    },
                    onSilentRollbackSignOut = {
                        com.example.data.auth.AuthManager.signOutSuspend(getApplication())
                    },
                    onNeedsPrivacyConsent = { user ->
                        _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                        _pendingConsentUser.value = user
                    },
                    onUserCancelledPicker = {
                        com.example.data.auth.AuthPreferenceStore.setAutoSignInSuppressed(
                            getApplication(),
                            suppressed = true,
                            commitSync = true
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OvertimeViewModel", "Silent auto sign-in skipped cleanly: ${e.message}")
            } finally {
                _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                isSilentAutoSignInActive = false
                _isSilentAuthInFlight.value = false
                _isSilentAuthCheckComplete.value = true
                _isInitialSyncComplete.value = true
            }
        }
    }

    private suspend fun applyConsentAndCompletePostSignIn(
        user: FirebaseUser,
        cloudConsent: com.example.data.repository.CloudConsentStatus
    ) {
        val currentLocal = repository.getProfileOnce()
        val effectiveConsentTime = when {
            currentLocal.privacyPolicyAcceptedAt > 0L && cloudConsent.consentTimestamp > 0L ->
                minOf(currentLocal.privacyPolicyAcceptedAt, cloudConsent.consentTimestamp)
            cloudConsent.consentTimestamp > 0L -> cloudConsent.consentTimestamp
            currentLocal.privacyPolicyAcceptedAt > 0L -> currentLocal.privacyPolicyAcceptedAt
            else -> System.currentTimeMillis()
        }
        repository.markConsentGivenLocally(effectiveConsentTime)
        completePostSignIn(user, cloudConsent)
    }

    fun signInWithGoogle(activity: android.app.Activity, onError: (String) -> Unit) {
        isManualSignInActive = true
        _pendingReconnectSilentSignIn.value = false
        com.example.data.auth.AuthManager.signInWithGoogle(
            activity = activity,
            scope = viewModelScope,
            onSuccess = { user ->
                hasAttemptedOnlineSilentAuthThisSession.set(true)
                // Activate full-screen gate synchronously in the same frame currentUser becomes non-null
                _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.VERIFYING_ACCOUNT
                viewModelScope.launch {
                    var awaitingConsentDecision = false
                    try {
                        executePostAuthRestorePipeline(
                            user = user,
                            onStageChange = { stage -> _signInRestoreGateStage.value = stage },
                            checkCloudConsent = { u -> repository.checkUserConsentDetailsInCloud(u.uid) },
                            onClearAutoSignInSuppression = {
                                com.example.data.auth.AuthPreferenceStore.setAutoSignInSuppressed(
                                    getApplication(),
                                    suppressed = false,
                                    commitSync = true
                                )
                            },
                            onRestoreAndSettle = { u, consent ->
                                applyConsentAndCompletePostSignIn(u, consent)
                            },
                            onRestoreSucceeded = {
                                _signInRestoreCompletedEvent.tryEmit(Unit)
                            },
                            onNeedsPrivacyConsent = { u ->
                                awaitingConsentDecision = true
                                _pendingConsentUser.value = u
                            },
                            onError = onError,
                            fallbackErrorMessage = localizedStr(R.string.sync_connection_error_fmt, "Cloud error")
                        )
                    } finally {
                        if (!awaitingConsentDecision) {
                            isManualSignInActive = false
                            _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                        }
                    }
                }
            },
            onError = { err ->
                _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                isManualSignInActive = false
                onError(err)
            },
            onCancel = {
                _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                isManualSignInActive = false
            }
        )
    }

    private suspend fun completePostSignIn(
        user: FirebaseUser,
        cloudConsent: com.example.data.repository.CloudConsentStatus? = null
    ) {
        // Ensure D2D-transferred Room watermarks never bypass full cloud reconciliation
        repository.markRequiresFullReconcileForUid(user.uid)
        // Restore profile, overtime, piece-rate, deduction, monthly, and trash data without double-reading root doc
        lastForegroundProbeAtMs = System.currentTimeMillis()
        repository.fullAutoSyncAndRestore(
            forceFullSync = false,
            prefetchedRootExists = cloudConsent?.rootExists,
            prefetchedRootData = cloudConsent?.rootData
        )

        // Update display name BEFORE language sync & final UI settle so Room profile emits a complete object
        val profileAfterSync = repository.getProfileOnce()
        if (com.example.util.SalaryOnboardingPolicy.isSalaryConfigured(profileAfterSync)) {
            repository.setSalaryOnboardingCompletedPref(true)
            markModeGuideDismissed()
        }
        val newName = user.displayName
        if (!newName.isNullOrBlank() && (profileAfterSync.userName.isBlank() || profileAfterSync.userName == "মোঃ শ্রমিক ভাই")) {
            val updated = profileAfterSync.copy(userName = newName)
            repository.saveProfile(updated)
        }
        applyRestoredAccountLanguageAtomically(
            profileAfterSync = profileAfterSync,
            cloudRootData = cloudConsent?.rootData
        )
        // Allow Room InvalidationTracker flows & any locale configuration update to settle behind the gate
        delay(120L)
    }

    fun confirmPrivacyConsent(user: FirebaseUser) {
        // Synchronously activate restoring gate before closing Consent Dialog so zero bare frames render
        _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.RESTORING_CLOUD_DATA
        viewModelScope.launch {
            try {
                executePrivacyConsentConfirmPipeline(
                    user = user,
                    onStageChange = { stage -> _signInRestoreGateStage.value = stage },
                    onDismissConsentDialog = { _pendingConsentUser.value = null },
                    saveConsentToCloud = { u -> repository.saveConsentToCloud(u.uid) },
                    onClearAutoSignInSuppression = {
                        com.example.data.auth.AuthPreferenceStore.setAutoSignInSuppressed(
                            getApplication(),
                            suppressed = false,
                            commitSync = true
                        )
                    },
                    onRestoreAndSettle = { u -> completePostSignIn(u) },
                    onRestoreSucceeded = {
                        _signInRestoreCompletedEvent.tryEmit(Unit)
                    },
                    onRollbackSignOut = {
                        com.example.data.auth.AuthManager.signOutSuspend(getApplication())
                    },
                    onError = { err ->
                        _uiMessage.tryEmit(UiToastEvent(err, AppToastType.ERROR))
                    },
                    fallbackErrorMessage = localizedStr(R.string.sync_connection_error_fmt, "Cloud error")
                )
            } finally {
                _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                isManualSignInActive = false
            }
        }
    }

    fun declinePrivacyConsent() {
        viewModelScope.launch {
            try {
                _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                _pendingConsentUser.value = null
                com.example.data.auth.AuthManager.signOutSuspend(getApplication())
            } finally {
                _signInRestoreGateStage.value = com.example.util.SignInRestoreGateStage.IDLE
                isManualSignInActive = false
            }
        }
    }

    fun signOut(onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        if (_isSigningOut.value) return
        val offlineMsg = localizedStr(R.string.signout_offline_blocked)
        val lostMsg = localizedStr(R.string.signout_connection_lost)
        val doneMsg = localizedStr(R.string.signout_success)
        val lctx = LanguageManager.getLocalizedContext(getApplication(), userProfile.value.language)
        viewModelScope.launch {
            _isSigningOut.value = true
            try {
                val (success, msg) = executeGuardedSignOutLocalized(
                    offlineMsg = offlineMsg,
                    connectionLostMsg = lostMsg,
                    successMsg = doneMsg,
                    failedMsgBuilder = { err -> lctx.getString(R.string.signout_failed_fmt, err) },
                    isOnline = { com.example.util.NetworkMonitor.isStrictlyOnline(getApplication()) },
                    prepareLocalTeardown = { repository.cancelActiveSyncsAndPrepareSignOut() },
                    performAuthSignOut = {
                        hasAttemptedOnlineSilentAuthThisSession.set(true)
                        _pendingReconnectSilentSignIn.value = false
                        com.example.data.auth.AuthPreferenceStore.setAutoSignInSuppressed(
                            getApplication(),
                            suppressed = true,
                            commitSync = true
                        )
                        com.example.data.auth.AuthPreferenceStore.setLastSyncedUid(
                            getApplication(),
                            uid = "",
                            commitSync = true
                        )
                        com.example.data.auth.AuthManager.signOutSuspend(getApplication())
                    },
                    clearLocalData = { repository.clearAllLocalData() }
                )
                if (success) {
                    _hasDismissedModeGuide.value = repository.hasDismissedModeGuidePref()
                }
                onComplete(success, msg)
            } finally {
                _isSigningOut.value = false
            }
        }
    }

    fun deleteAllData(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                val isCloud = currentUser.value != null
                val success = executeGuardedDeleteAllData(
                    isCloudSignedIn = isCloud,
                    isStrictlyOnline = { com.example.util.NetworkMonitor.isStrictlyOnline(getApplication()) },
                    deleteAllUserData = { cloud -> repository.deleteAllUserData(cloud) },
                    performAuthSignOut = {
                        hasAttemptedOnlineSilentAuthThisSession.set(true)
                        _pendingReconnectSilentSignIn.value = false
                        com.example.data.auth.AuthPreferenceStore.setAutoSignInSuppressed(
                            getApplication(),
                            suppressed = true,
                            commitSync = true
                        )
                        com.example.data.auth.AuthPreferenceStore.setLastSyncedUid(
                            getApplication(),
                            uid = "",
                            commitSync = true
                        )
                        com.example.data.auth.AuthManager.signOutSuspend(getApplication())
                    }
                )
                if (success) {
                    _hasDismissedModeGuide.value = repository.hasDismissedModeGuidePref()
                    val currentCalendarYm = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
                    _selectedYearMonth.value = currentCalendarYm
                }
                onComplete(success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("OvertimeViewModel", "Failed to delete all data: ${e.message}", e)
                onComplete(false)
            }
        }
    }
}

internal fun resolveEffectiveMonthProfile(
    profile: UserProfile,
    monthSnapshot: MonthlySalarySettings?,
    isMonthCleared: Boolean = false
): UserProfile {
    if (isMonthCleared) {
        return profile.copy(
            isCustomSalary = false,
            basicSalary = 0.0,
            houseRent = 0.0,
            medicalAllowance = 0.0,
            conveyanceAllowance = 0.0,
            foodAllowance = 0.0,
            attendanceBonus = 0.0,
            nightBillRate = 0.0,
            tiffinBillRate = 0.0,
            customOtRate = 0.0,
            monthlyOtTargetHours = 0.0
        )
    }
    if (monthSnapshot == null) return profile
    val snapshotHasAnyIdentity = monthSnapshot.userName.isNotBlank() ||
        monthSnapshot.companyName.isNotBlank() ||
        monthSnapshot.designation.isNotBlank() ||
        monthSnapshot.workerId.isNotBlank() ||
        monthSnapshot.grade.isNotBlank()

    return profile.copy(
        userName = if (snapshotHasAnyIdentity) monthSnapshot.userName else profile.userName,
        companyName = if (snapshotHasAnyIdentity) monthSnapshot.companyName else profile.companyName,
        designation = if (snapshotHasAnyIdentity) monthSnapshot.designation else profile.designation,
        workerId = if (snapshotHasAnyIdentity) monthSnapshot.workerId else profile.workerId,
        grade = if (snapshotHasAnyIdentity) monthSnapshot.grade else profile.grade,
        isCustomSalary = monthSnapshot.isCustomSalary,
        basicSalary = if (monthSnapshot.basicSalary > 0.0 || monthSnapshot.updatedAt > 0L) monthSnapshot.basicSalary else profile.basicSalary,
        houseRent = monthSnapshot.houseRent,
        medicalAllowance = monthSnapshot.medicalAllowance,
        conveyanceAllowance = monthSnapshot.conveyanceAllowance,
        foodAllowance = monthSnapshot.foodAllowance,
        attendanceBonus = monthSnapshot.attendanceBonus,
        maxAbsentForBonus = monthSnapshot.maxAbsentForBonus,
        maxLeaveForBonus = monthSnapshot.maxLeaveForBonus,
        nightBillRate = monthSnapshot.nightBillRate,
        tiffinBillRate = monthSnapshot.tiffinBillRate,
        customOtRate = monthSnapshot.customOtRate,
        monthlyOtTargetHours = monthSnapshot.monthlyOtTargetHours
    )
}

internal fun resolveEffectiveHourlyOtRate(
    profile: UserProfile,
    monthSnapshot: MonthlySalarySettings?
): Double {
    return if (monthSnapshot != null && (monthSnapshot.hourlyOtRate > 0.0 || monthSnapshot.isCustomSalary || monthSnapshot.updatedAt > 0L)) {
        monthSnapshot.hourlyOtRate
    } else {
        LaborLawCalculator.getHourlyOtRate(profile)
    }
}

internal fun buildTargetUpdatedSnapshot(
    targetYm: String,
    currentCalendarYm: String,
    newTargetHours: Double,
    existingSnapshot: MonthlySalarySettings?,
    baselineProfile: UserProfile,
    nowMillis: Long = System.currentTimeMillis()
): MonthlySalarySettings {
    if (existingSnapshot != null) {
        return existingSnapshot.copy(
            monthlyOtTargetHours = newTargetHours,
            updatedAt = nowMillis
        )
    }
    val isLocked = com.example.util.MonthLockPolicy.resolveIsMonthLocked(targetYm, null) && targetYm < currentCalendarYm
    val otRate = LaborLawCalculator.getHourlyOtRate(baselineProfile)
    val autoResult = if (!baselineProfile.isCustomSalary && baselineProfile.basicSalary > 0.0) {
        LaborLawCalculator.calculateAutoAllowances(baselineProfile.basicSalary)
    } else null
    val allowances = if (autoResult != null) {
        autoResult.houseRent + autoResult.medicalAllowance + autoResult.conveyanceAllowance + autoResult.foodAllowance
    } else 0.0
    val gross = if (baselineProfile.basicSalary > 0.0) baselineProfile.basicSalary + allowances else 0.0

    return MonthlySalarySettings(
        yearMonth = targetYm,
        basicSalary = baselineProfile.basicSalary,
        houseRent = if (baselineProfile.isCustomSalary || baselineProfile.basicSalary <= 0.0) 0.0 else (autoResult?.houseRent ?: 0.0),
        medicalAllowance = if (baselineProfile.isCustomSalary || baselineProfile.basicSalary <= 0.0) 0.0 else (autoResult?.medicalAllowance ?: 0.0),
        conveyanceAllowance = if (baselineProfile.isCustomSalary || baselineProfile.basicSalary <= 0.0) 0.0 else (autoResult?.conveyanceAllowance ?: 0.0),
        foodAllowance = if (baselineProfile.isCustomSalary || baselineProfile.basicSalary <= 0.0) 0.0 else (autoResult?.foodAllowance ?: 0.0),
        grossSalary = gross,
        hourlyOtRate = otRate,
        customOtRate = baselineProfile.customOtRate,
        monthlyOtTargetHours = newTargetHours,
        attendanceBonus = baselineProfile.attendanceBonus,
        maxAbsentForBonus = baselineProfile.maxAbsentForBonus,
        maxLeaveForBonus = baselineProfile.maxLeaveForBonus,
        nightBillRate = baselineProfile.nightBillRate,
        tiffinBillRate = baselineProfile.tiffinBillRate,
        isCustomSalary = baselineProfile.isCustomSalary,
        userName = baselineProfile.userName,
        companyName = baselineProfile.companyName,
        designation = baselineProfile.designation,
        workerId = baselineProfile.workerId,
        grade = baselineProfile.grade,
        isLocked = isLocked,
        lockedAt = if (isLocked) nowMillis else 0L,
        updatedAt = nowMillis
    )
}

internal fun buildRunningMonthProfileUpdatedSnapshot(
    currentCalendarYm: String,
    updatedProfile: UserProfile,
    existingRunningSnapshot: MonthlySalarySettings?,
    nowMillis: Long = System.currentTimeMillis()
): MonthlySalarySettings {
    val preservedTargetHours = existingRunningSnapshot?.monthlyOtTargetHours ?: updatedProfile.monthlyOtTargetHours
    val otRate = LaborLawCalculator.getHourlyOtRate(updatedProfile)
    val autoResult = if (!updatedProfile.isCustomSalary && updatedProfile.basicSalary > 0.0) {
        LaborLawCalculator.calculateAutoAllowances(updatedProfile.basicSalary)
    } else null
    val allowances = if (autoResult != null) {
        autoResult.houseRent + autoResult.medicalAllowance + autoResult.conveyanceAllowance + autoResult.foodAllowance
    } else 0.0
    val gross = if (updatedProfile.basicSalary > 0.0) updatedProfile.basicSalary + allowances else 0.0

    return MonthlySalarySettings(
        yearMonth = currentCalendarYm,
        basicSalary = updatedProfile.basicSalary,
        houseRent = if (updatedProfile.isCustomSalary || updatedProfile.basicSalary <= 0.0) 0.0 else (autoResult?.houseRent ?: 0.0),
        medicalAllowance = if (updatedProfile.isCustomSalary || updatedProfile.basicSalary <= 0.0) 0.0 else (autoResult?.medicalAllowance ?: 0.0),
        conveyanceAllowance = if (updatedProfile.isCustomSalary || updatedProfile.basicSalary <= 0.0) 0.0 else (autoResult?.conveyanceAllowance ?: 0.0),
        foodAllowance = if (updatedProfile.isCustomSalary || updatedProfile.basicSalary <= 0.0) 0.0 else (autoResult?.foodAllowance ?: 0.0),
        grossSalary = gross,
        hourlyOtRate = otRate,
        customOtRate = updatedProfile.customOtRate,
        monthlyOtTargetHours = preservedTargetHours,
        attendanceBonus = updatedProfile.attendanceBonus,
        maxAbsentForBonus = updatedProfile.maxAbsentForBonus,
        maxLeaveForBonus = updatedProfile.maxLeaveForBonus,
        nightBillRate = updatedProfile.nightBillRate,
        tiffinBillRate = updatedProfile.tiffinBillRate,
        isCustomSalary = updatedProfile.isCustomSalary,
        userName = updatedProfile.userName,
        companyName = updatedProfile.companyName,
        designation = updatedProfile.designation,
        workerId = updatedProfile.workerId,
        grade = updatedProfile.grade,
        isLocked = existingRunningSnapshot?.isLocked ?: false,
        lockedAt = existingRunningSnapshot?.lockedAt ?: 0L,
        updatedAt = nowMillis
    )
}

internal fun computeMonthlySummary(
    selectedYearMonth: String,
    currentCalendarYm: String,
    profile: UserProfile,
    monthSnapshot: MonthlySalarySettings?,
    otList: List<OvertimeRecord>,
    pieceList: List<PieceRateRecord>,
    deductionList: List<DeductionRecord>,
    festivalBonusEntry: com.example.util.FestivalBonusEntry? = null,
    isMonthCleared: Boolean = false
): MonthlySummaryState {
    if (isMonthCleared) {
        val isLocked = com.example.util.MonthLockPolicy.resolveIsMonthLocked(selectedYearMonth, monthSnapshot?.isLocked)
        return MonthlySummaryState(
            isLocked = isLocked,
            isMonthCleared = true
        )
    }
    val isRunningOrFutureMonth = selectedYearMonth >= currentCalendarYm
    val hasSnapshot = monthSnapshot != null

    // Snapshot-first for ALL months (past, running, and future):
    // once a month has its own snapshot, 100% of month-specific settings stay isolated to that month.
    // Only untouched months without a snapshot fall back to the default UserProfile template.
    val isCustom = if (hasSnapshot) monthSnapshot!!.isCustomSalary else profile.isCustomSalary
    val baseBasic = if (hasSnapshot) {
        if (monthSnapshot!!.basicSalary > 0.0 || monthSnapshot.updatedAt > 0L) monthSnapshot.basicSalary else profile.basicSalary
    } else {
        profile.basicSalary
    }
    val otRate = resolveEffectiveHourlyOtRate(profile, monthSnapshot)

    var totalOtHours = 0.0
    var totalOtAmount = 0.0
    var nightBillCount = 0
    var tiffinBillCount = 0

    for (rec in otList) {
        totalOtHours += rec.otHours
        val itemRate = if (isRunningOrFutureMonth) otRate else (if (rec.hourlyRateSnapshot > 0.0) rec.hourlyRateSnapshot else otRate)
        totalOtAmount += rec.otHours * itemRate
        if (rec.hasNightBill) nightBillCount++
        if (rec.hasTiffinBill) tiffinBillCount++
    }

    val effectiveNightRate = if (hasSnapshot) monthSnapshot!!.nightBillRate else profile.nightBillRate
    val effectiveTiffinRate = if (hasSnapshot) monthSnapshot!!.tiffinBillRate else profile.tiffinBillRate

    val nightBillTotal = nightBillCount * effectiveNightRate
    val tiffinBillTotal = tiffinBillCount * effectiveTiffinRate

    var totalPieceAmount = 0.0
    for (p in pieceList) {
        totalPieceAmount += p.totalAmount
    }

    val attendanceCounts = com.example.util.OtCalendarHelper.computeShiftAttendanceCounts(otList)
    val regularDutyDays = attendanceCounts.regularDutyDays
    val dayShiftDays = attendanceCounts.dayShiftDays
    val nightShiftDays = attendanceCounts.nightShiftDays
    val holidayDutyDays = attendanceCounts.holidayDutyDays
    val holidayOffDays = attendanceCounts.holidayOffDays
    val weeklyOffDays = attendanceCounts.weeklyOffDays
    val leaveDays = attendanceCounts.leaveDays
    val absentDays = attendanceCounts.absentDays

    val effHouseRent: Double
    val effMedical: Double
    val effConveyance: Double
    val effFood: Double

    val allowances = if (baseBasic <= 0.0 || isCustom) {
        effHouseRent = 0.0
        effMedical = 0.0
        effConveyance = 0.0
        effFood = 0.0
        0.0
    } else if (hasSnapshot && monthSnapshot!!.houseRent > 0.0) {
        effHouseRent = monthSnapshot.houseRent
        effMedical = monthSnapshot.medicalAllowance
        effConveyance = monthSnapshot.conveyanceAllowance
        effFood = monthSnapshot.foodAllowance
        effHouseRent + effMedical + effConveyance + effFood
    } else {
        val auto = LaborLawCalculator.calculateAutoAllowances(baseBasic)
        effHouseRent = auto.houseRent
        effMedical = auto.medicalAllowance
        effConveyance = auto.conveyanceAllowance
        effFood = auto.foodAllowance
        effHouseRent + effMedical + effConveyance + effFood
    }

    val grossSalary = if (hasSnapshot && monthSnapshot!!.grossSalary > 0.0) {
        monthSnapshot.grossSalary
    } else if (baseBasic > 0.0) {
        baseBasic + allowances
    } else {
        0.0
    }

    val snapshotHasAnyIdentity = hasSnapshot && (
        monthSnapshot!!.userName.isNotBlank() ||
            monthSnapshot.companyName.isNotBlank() ||
            monthSnapshot.designation.isNotBlank() ||
            monthSnapshot.workerId.isNotBlank() ||
            monthSnapshot.grade.isNotBlank()
        )
    val effUserName = if (snapshotHasAnyIdentity) monthSnapshot!!.userName else profile.userName
    val effCompanyName = if (snapshotHasAnyIdentity) monthSnapshot!!.companyName else profile.companyName
    val effDesignation = if (snapshotHasAnyIdentity) monthSnapshot!!.designation else profile.designation
    val effWorkerId = if (snapshotHasAnyIdentity) monthSnapshot!!.workerId else profile.workerId
    val effGrade = if (snapshotHasAnyIdentity) monthSnapshot!!.grade else profile.grade

    val allowedAbsents = if (hasSnapshot) monthSnapshot!!.maxAbsentForBonus else profile.maxAbsentForBonus
    val allowedLeaves = if (hasSnapshot) monthSnapshot!!.maxLeaveForBonus else profile.maxLeaveForBonus
    val bonusRate = if (hasSnapshot) monthSnapshot!!.attendanceBonus else profile.attendanceBonus
    val isAbsentPenalty = absentDays > allowedAbsents
    val isLeavePenalty = allowedLeaves != null && leaveDays > allowedLeaves
    val isBonusCancelledDueToAbsent = (baseBasic > 0.0 && bonusRate > 0.0) && isAbsentPenalty
    val isBonusCancelledDueToLeave = (baseBasic > 0.0 && bonusRate > 0.0) && isLeavePenalty
    val attendanceBonus = if (baseBasic > 0.0 && !isAbsentPenalty && !isLeavePenalty) bonusRate else 0.0

    // Labor law absent deduction: calculated from month's basic salary (Basic / 30)
    val dailyAbsentRate = if (baseBasic > 0.0) baseBasic / 30.0 else 0.0
    val absentDeduction = if (dailyAbsentRate > 0.0 && absentDays > 0) {
        dailyAbsentRate * absentDays
    } else {
        0.0
    }

    val advanceDeduction = deductionList.filter { it.type == "ADVANCE" }.sumOf { it.amount }
    val aponBazarDeduction = deductionList.filter { it.type == "APON_BAZAR" }.sumOf { it.amount }
    val festivalBonus = com.example.util.FestivalBonusCalculator.calculateBonusAmount(
        entry = festivalBonusEntry,
        basicSalary = baseBasic,
        grossSalary = grossSalary
    )
    val festivalBonusTypeCode = if (festivalBonus > 0.0 && festivalBonusEntry != null) {
        festivalBonusEntry.bonusType.code
    } else ""

    val totalEstimatedEarnings = (grossSalary - absentDeduction).coerceAtLeast(0.0) +
        totalOtAmount + nightBillTotal + tiffinBillTotal + totalPieceAmount + attendanceBonus + festivalBonus -
        advanceDeduction - aponBazarDeduction

    val targetHours = if (hasSnapshot) monthSnapshot!!.monthlyOtTargetHours else profile.monthlyOtTargetHours
    val progress = if (targetHours > 0) (totalOtHours / targetHours).coerceIn(0.0, 1.0).toFloat() else 0f
    val targetBreakdown = calculateTargetBreakdown(
        targetHours = targetHours,
        currentOtHours = totalOtHours,
        totalOtAmount = totalOtAmount,
        hourlyOtRate = otRate
    )
    val projectedTotalAtTarget = calculateProjectedTotalAtTarget(
        totalEstimatedEarnings = totalEstimatedEarnings,
        targetHours = targetHours,
        currentOtHours = totalOtHours,
        hourlyOtRate = otRate
    )
    val isLocked = com.example.util.MonthLockPolicy.resolveIsMonthLocked(selectedYearMonth, monthSnapshot?.isLocked)
    val effCustomOtRate = if (hasSnapshot) monthSnapshot!!.customOtRate else profile.customOtRate

    return MonthlySummaryState(
        hourlyOtRate = otRate,
        totalOtHours = totalOtHours,
        totalOtAmount = totalOtAmount,
        nightBillCount = nightBillCount,
        nightBillTotal = nightBillTotal,
        tiffinBillCount = tiffinBillCount,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount,
        basicSalary = baseBasic,
        allowances = allowances,
        grossSalary = grossSalary,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus,
        festivalBonusTypeCode = festivalBonusTypeCode,
        dailyAbsentRate = dailyAbsentRate,
        absentDeduction = absentDeduction,
        advanceDeduction = advanceDeduction,
        aponBazarDeduction = aponBazarDeduction,
        totalEstimatedEarnings = totalEstimatedEarnings,
        targetHours = targetHours,
        targetProgress = progress,
        remainingTargetHours = targetBreakdown.remainingTargetHours,
        isTargetCompleted = targetBreakdown.isTargetCompleted,
        targetAchievedHours = targetBreakdown.targetAchievedHours,
        targetAchievedAmount = targetBreakdown.targetAchievedAmount,
        extraOtHoursBeyondTarget = targetBreakdown.extraOtHoursBeyondTarget,
        extraOtAmountBeyondTarget = targetBreakdown.extraOtAmountBeyondTarget,
        projectedTotalAtTarget = projectedTotalAtTarget,
        regularDutyDays = regularDutyDays,
        dayShiftDays = dayShiftDays,
        nightShiftDays = nightShiftDays,
        holidayDutyDays = holidayDutyDays,
        holidayOffDays = holidayOffDays,
        weeklyOffDays = weeklyOffDays,
        leaveDays = leaveDays,
        absentDays = absentDays,
        isBonusCancelledDueToLeave = isBonusCancelledDueToLeave,
        isBonusCancelledDueToAbsent = isBonusCancelledDueToAbsent,
        maxAllowedLeaveForBonus = allowedLeaves,
        effectiveNightRate = effectiveNightRate,
        effectiveTiffinRate = effectiveTiffinRate,
        userName = effUserName,
        companyName = effCompanyName,
        designation = effDesignation,
        workerId = effWorkerId,
        grade = effGrade,
        houseRent = effHouseRent,
        medicalAllowance = effMedical,
        conveyanceAllowance = effConveyance,
        foodAllowance = effFood,
        isCustomSalary = isCustom,
        customOtRate = effCustomOtRate,
        isLocked = isLocked,
        isMonthCleared = false
    )
}

data class MonthlySummaryState(
    val hourlyOtRate: Double = 0.0,
    val totalOtHours: Double = 0.0,
    val totalOtAmount: Double = 0.0,
    val nightBillCount: Int = 0,
    val nightBillTotal: Double = 0.0,
    val tiffinBillCount: Int = 0,
    val tiffinBillTotal: Double = 0.0,
    val totalPieceAmount: Double = 0.0,
    val basicSalary: Double = 0.0,
    val allowances: Double = 0.0,
    val grossSalary: Double = 0.0,
    val attendanceBonus: Double = 0.0,
    val festivalBonus: Double = 0.0,
    val festivalBonusTypeCode: String = "",
    val dailyAbsentRate: Double = 0.0,
    val absentDeduction: Double = 0.0,
    val advanceDeduction: Double = 0.0,
    val aponBazarDeduction: Double = 0.0,
    val totalEstimatedEarnings: Double = 0.0,
    val targetHours: Double = 0.0,
    val targetProgress: Float = 0f,
    val remainingTargetHours: Double = 0.0,
    val isTargetCompleted: Boolean = false,
    val targetAchievedHours: Double = 0.0,
    val targetAchievedAmount: Double = 0.0,
    val extraOtHoursBeyondTarget: Double = 0.0,
    val extraOtAmountBeyondTarget: Double = 0.0,
    val projectedTotalAtTarget: Double = 0.0,
    val regularDutyDays: Int = 0,
    val dayShiftDays: Int = 0,
    val nightShiftDays: Int = 0,
    val holidayDutyDays: Int = 0,
    val holidayOffDays: Int = 0,
    val weeklyOffDays: Int = 0,
    val leaveDays: Int = 0,
    val absentDays: Int = 0,
    val isBonusCancelledDueToLeave: Boolean = false,
    val isBonusCancelledDueToAbsent: Boolean = false,
    val maxAllowedLeaveForBonus: Int? = null,
    val effectiveNightRate: Double = 0.0,
    val effectiveTiffinRate: Double = 0.0,
    val userName: String = "",
    val companyName: String = "",
    val designation: String = "",
    val workerId: String = "",
    val grade: String = "",
    val houseRent: Double = 0.0,
    val medicalAllowance: Double = 0.0,
    val conveyanceAllowance: Double = 0.0,
    val foodAllowance: Double = 0.0,
    val isCustomSalary: Boolean = false,
    val customOtRate: Double = 0.0,
    val isLocked: Boolean = false,
    val isMonthCleared: Boolean = false
)

data class TargetBreakdown(
    val isTargetCompleted: Boolean = false,
    val remainingTargetHours: Double = 0.0,
    val targetAchievedHours: Double = 0.0,
    val targetAchievedAmount: Double = 0.0,
    val extraOtHoursBeyondTarget: Double = 0.0,
    val extraOtAmountBeyondTarget: Double = 0.0
)

fun calculateTargetBreakdown(
    targetHours: Double,
    currentOtHours: Double,
    totalOtAmount: Double,
    hourlyOtRate: Double
): TargetBreakdown {
    val safeOtHours = currentOtHours.coerceAtLeast(0.0)
    val safeTotalAmount = totalOtAmount.coerceAtLeast(0.0)
    if (targetHours <= 0.0) {
        return TargetBreakdown(
            isTargetCompleted = false,
            remainingTargetHours = 0.0,
            targetAchievedHours = safeOtHours,
            targetAchievedAmount = safeTotalAmount,
            extraOtHoursBeyondTarget = 0.0,
            extraOtAmountBeyondTarget = 0.0
        )
    }
    val eps = 1e-6
    val isCompleted = (targetHours - safeOtHours) <= eps
    if (!isCompleted) {
        val remaining = (targetHours - safeOtHours).coerceAtLeast(0.0)
        return TargetBreakdown(
            isTargetCompleted = false,
            remainingTargetHours = if (remaining <= eps) 0.0 else remaining,
            targetAchievedHours = safeOtHours,
            targetAchievedAmount = safeTotalAmount,
            extraOtHoursBeyondTarget = 0.0,
            extraOtAmountBeyondTarget = 0.0
        )
    }
    val cappedTargetAmount = if (hourlyOtRate > 0.0) {
        minOf(targetHours * hourlyOtRate, safeTotalAmount)
    } else {
        0.0
    }
    val rawExtraHours = (safeOtHours - targetHours).coerceAtLeast(0.0)
    val extraHours = if (rawExtraHours <= eps) 0.0 else rawExtraHours
    val rawExtraAmount = if (extraHours > 0.0) {
        (safeTotalAmount - cappedTargetAmount).coerceAtLeast(0.0)
    } else {
        0.0
    }
    val extraAmount = if (rawExtraAmount <= eps) 0.0 else rawExtraAmount
    return TargetBreakdown(
        isTargetCompleted = true,
        remainingTargetHours = 0.0,
        targetAchievedHours = targetHours,
        targetAchievedAmount = cappedTargetAmount,
        extraOtHoursBeyondTarget = extraHours,
        extraOtAmountBeyondTarget = extraAmount
    )
}

fun calculateProjectedTotalAtTarget(
    totalEstimatedEarnings: Double,
    targetHours: Double,
    currentOtHours: Double,
    hourlyOtRate: Double
): Double {
    if (targetHours <= 0.0) return totalEstimatedEarnings
    val remainingHours = (targetHours - currentOtHours).coerceAtLeast(0.0)
    val remainingOtEarnings = if (hourlyOtRate > 0.0) remainingHours * hourlyOtRate else 0.0
    return totalEstimatedEarnings + remainingOtEarnings
}

suspend fun executeGuardedSignOut(
    isBn: Boolean,
    isOnline: () -> Boolean,
    prepareLocalTeardown: suspend () -> Unit = {},
    performAuthSignOut: suspend () -> Unit,
    clearLocalData: suspend () -> Boolean
): Pair<Boolean, String> {
    val offlineMsg = if (isBn) {
        "অফলাইনে লগআউট করা যাবে না। লগআউট করতে প্রথমে সক্রিয় ইন্টারনেট সংযোগ চালু করুন।"
    } else {
        "Cannot sign out while offline. Please connect to an active internet connection first."
    }
    if (!isOnline()) {
        return Pair(false, offlineMsg)
    }
    return try {
        prepareLocalTeardown()
        if (!isOnline()) {
            val lostMsg = if (isBn) {
                "ইন্টারনেট সংযোগ বিচ্ছিন্ন হয়েছে। লগআউট বাতিল করা হয়েছে।"
            } else {
                "Internet connection lost. Sign-out cancelled."
            }
            return Pair(false, lostMsg)
        }
        performAuthSignOut()
        clearLocalData()
        val doneMsg = if (isBn) {
            "সফলভাবে লগআউট করা হয়েছে"
        } else {
            "Signed out successfully"
        }
        Pair(true, doneMsg)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        val errMsg = if (isBn) {
            "লগআউট ব্যর্থ হয়েছে (${e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি"})।"
        } else {
            "Sign-out failed (${e.localizedMessage ?: "Network error"})."
        }
        Pair(false, errMsg)
    }
}

suspend fun executeGuardedSignOutLocalized(
    offlineMsg: String,
    connectionLostMsg: String,
    successMsg: String,
    failedMsgBuilder: (String) -> String,
    isOnline: () -> Boolean,
    prepareLocalTeardown: suspend () -> Unit = {},
    performAuthSignOut: suspend () -> Unit,
    clearLocalData: suspend () -> Boolean
): Pair<Boolean, String> {
    if (!isOnline()) {
        return Pair(false, offlineMsg)
    }
    return try {
        prepareLocalTeardown()
        if (!isOnline()) {
            return Pair(false, connectionLostMsg)
        }
        performAuthSignOut()
        clearLocalData()
        Pair(true, successMsg)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Pair(false, failedMsgBuilder(e.localizedMessage ?: "Network error"))
    }
}

suspend fun executeGuardedDeleteAllData(
    isCloudSignedIn: Boolean,
    isStrictlyOnline: () -> Boolean,
    deleteAllUserData: suspend (Boolean) -> Boolean,
    performAuthSignOut: suspend () -> Unit
): Boolean {
    if (isCloudSignedIn && !isStrictlyOnline()) {
        return false
    }
    val success = deleteAllUserData(isCloudSignedIn)
    if (isCloudSignedIn && success) {
        performAuthSignOut()
    }
    return success
}

internal fun buildIncrementUpdatedProfile(
    current: UserProfile,
    newBasicSalary: Double,
    newCustomOtRate: Double? = null
): UserProfile {
    val safeBasic = newBasicSalary.coerceAtLeast(0.0)
    return if (current.isCustomSalary) {
        val safeOt = (newCustomOtRate ?: current.customOtRate).coerceAtLeast(0.0)
        current.copy(
            basicSalary = safeBasic,
            houseRent = 0.0,
            medicalAllowance = 0.0,
            conveyanceAllowance = 0.0,
            foodAllowance = 0.0,
            customOtRate = safeOt
        )
    } else {
        val auto = LaborLawCalculator.calculateAutoAllowances(safeBasic)
        current.copy(
            basicSalary = auto.basicSalary,
            houseRent = auto.houseRent,
            medicalAllowance = auto.medicalAllowance,
            conveyanceAllowance = auto.conveyanceAllowance,
            foodAllowance = auto.foodAllowance
        )
    }
}

internal enum class ColdStartSilentAuthResult {
    SKIPPED,
    SIGNED_IN_AND_SYNCED,
    SIGNED_IN_DEFERRED_OFFLINE,
    NEEDS_PRIVACY_CONSENT,
    ROLLED_BACK_NO_CONSENT,
    STAY_GUEST
}

internal fun shouldAttemptColdStartSilentSignIn(
    isAlreadySignedIn: Boolean,
    isAutoSignInSuppressed: Boolean,
    isOnline: Boolean,
    isStealthCoverActive: Boolean,
    isRecoveryVerifyInProgress: Boolean,
    hasAttemptedThisSession: Boolean
): Boolean {
    return !isAlreadySignedIn &&
        !isAutoSignInSuppressed &&
        isOnline &&
        !isStealthCoverActive &&
        !isRecoveryVerifyInProgress &&
        !hasAttemptedThisSession
}

internal fun shouldRequestReconnectSilentSignIn(
    isAlreadySignedIn: Boolean,
    isAutoSignInSuppressed: Boolean,
    isOnline: Boolean,
    isManualSignInActive: Boolean,
    isSilentAutoSignInActive: Boolean,
    hasAttemptedOnlineSilentAuthThisSession: Boolean
): Boolean {
    return !isAlreadySignedIn &&
        !isAutoSignInSuppressed &&
        isOnline &&
        !isManualSignInActive &&
        !isSilentAutoSignInActive &&
        !hasAttemptedOnlineSilentAuthThisSession
}

internal fun shouldAttemptReconnectSilentSignIn(
    isAlreadySignedIn: Boolean,
    isAutoSignInSuppressed: Boolean,
    isOnline: Boolean,
    isStealthCoverActive: Boolean,
    isRecoveryVerifyInProgress: Boolean,
    isAnyDialogOrSheetOpen: Boolean,
    hasAttemptedOnlineSilentAuthThisSession: Boolean
): Boolean {
    return !isAlreadySignedIn &&
        !isAutoSignInSuppressed &&
        isOnline &&
        !isStealthCoverActive &&
        !isRecoveryVerifyInProgress &&
        !isAnyDialogOrSheetOpen &&
        !hasAttemptedOnlineSilentAuthThisSession
}

internal suspend fun <T> handleSilentSignedInUser(
    user: T,
    checkCloudConsent: suspend (T) -> com.example.data.repository.CloudConsentStatus,
    onConsentVerifiedAndSync: suspend (T, com.example.data.repository.CloudConsentStatus) -> Unit,
    onSilentRollbackSignOut: suspend () -> Unit,
    onNeedsPrivacyConsent: (suspend (T) -> Unit)? = null,
    onSignedInBeforeConsentCheck: (suspend () -> Unit)? = null
): ColdStartSilentAuthResult {
    onSignedInBeforeConsentCheck?.invoke()
    val cloudConsent = checkCloudConsent(user)
    return when {
        cloudConsent.hasConsent -> {
            onConsentVerifiedAndSync(user, cloudConsent)
            ColdStartSilentAuthResult.SIGNED_IN_AND_SYNCED
        }
        cloudConsent.errorCategory != SyncFailureCategory.NONE -> {
            // Transient offline/timeout failure while checking consent must NOT log out a valid Google sign-in
            ColdStartSilentAuthResult.SIGNED_IN_DEFERRED_OFFLINE
        }
        onNeedsPrivacyConsent != null -> {
            // User selected an authorized Gmail that hasn't consented yet -> prompt explicitly instead of silent rollback
            onNeedsPrivacyConsent(user)
            ColdStartSilentAuthResult.NEEDS_PRIVACY_CONSENT
        }
        else -> {
            onSilentRollbackSignOut()
            ColdStartSilentAuthResult.ROLLED_BACK_NO_CONSENT
        }
    }
}

internal suspend fun executeColdStartSilentAutoSignIn(
    attemptSilentSignIn: suspend () -> com.example.data.auth.SilentSignInOutcome,
    checkCloudConsent: suspend (FirebaseUser) -> com.example.data.repository.CloudConsentStatus,
    onConsentVerifiedAndSync: suspend (FirebaseUser, com.example.data.repository.CloudConsentStatus) -> Unit,
    onSilentRollbackSignOut: suspend () -> Unit,
    onNeedsPrivacyConsent: (suspend (FirebaseUser) -> Unit)? = null,
    onUserCancelledPicker: suspend () -> Unit = {},
    onSignedInBeforeConsentCheck: (suspend () -> Unit)? = null
): ColdStartSilentAuthResult {
    return when (val outcome = attemptSilentSignIn()) {
        is com.example.data.auth.SilentSignInOutcome.SignedIn -> {
            handleSilentSignedInUser(
                user = outcome.user,
                checkCloudConsent = checkCloudConsent,
                onConsentVerifiedAndSync = onConsentVerifiedAndSync,
                onSilentRollbackSignOut = onSilentRollbackSignOut,
                onNeedsPrivacyConsent = onNeedsPrivacyConsent,
                onSignedInBeforeConsentCheck = onSignedInBeforeConsentCheck
            )
        }
        is com.example.data.auth.SilentSignInOutcome.CancelledOrSkipped -> {
            onUserCancelledPicker()
            ColdStartSilentAuthResult.STAY_GUEST
        }
        is com.example.data.auth.SilentSignInOutcome.NoCredential,
        is com.example.data.auth.SilentSignInOutcome.Failed -> {
            ColdStartSilentAuthResult.STAY_GUEST
        }
    }
}

internal suspend fun <T> executePostAuthRestorePipeline(
    user: T,
    onStageChange: (com.example.util.SignInRestoreGateStage) -> Unit,
    checkCloudConsent: suspend (T) -> com.example.data.repository.CloudConsentStatus,
    onClearAutoSignInSuppression: suspend () -> Unit,
    onRestoreAndSettle: suspend (T, com.example.data.repository.CloudConsentStatus) -> Unit,
    onRestoreSucceeded: () -> Unit,
    onNeedsPrivacyConsent: (T) -> Unit,
    onError: (String) -> Unit,
    fallbackErrorMessage: String
): Boolean {
    onStageChange(com.example.util.SignInRestoreGateStage.VERIFYING_ACCOUNT)
    return try {
        val cloudConsent = checkCloudConsent(user)
        when {
            cloudConsent.hasConsent -> {
                onStageChange(com.example.util.SignInRestoreGateStage.RESTORING_CLOUD_DATA)
                onClearAutoSignInSuppression()
                onRestoreAndSettle(user, cloudConsent)
                onRestoreSucceeded()
                true
            }
            cloudConsent.errorCategory != SyncFailureCategory.NONE -> {
                onError(cloudConsent.errorMessage.ifBlank { fallbackErrorMessage })
                false
            }
            else -> {
                onStageChange(com.example.util.SignInRestoreGateStage.IDLE)
                onNeedsPrivacyConsent(user)
                false
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError(e.localizedMessage ?: fallbackErrorMessage)
        false
    } finally {
        onStageChange(com.example.util.SignInRestoreGateStage.IDLE)
    }
}

internal suspend fun <T> executePrivacyConsentConfirmPipeline(
    user: T,
    onStageChange: (com.example.util.SignInRestoreGateStage) -> Unit,
    onDismissConsentDialog: () -> Unit,
    saveConsentToCloud: suspend (T) -> Pair<Boolean, String>,
    onClearAutoSignInSuppression: suspend () -> Unit,
    onRestoreAndSettle: suspend (T) -> Unit,
    onRestoreSucceeded: () -> Unit,
    onRollbackSignOut: suspend () -> Unit,
    onError: (String) -> Unit,
    fallbackErrorMessage: String
): Boolean {
    onStageChange(com.example.util.SignInRestoreGateStage.RESTORING_CLOUD_DATA)
    onDismissConsentDialog()
    return try {
        val (saved, errorMsg) = saveConsentToCloud(user)
        if (saved) {
            onClearAutoSignInSuppression()
            onRestoreAndSettle(user)
            onRestoreSucceeded()
            true
        } else {
            onRollbackSignOut()
            onError(errorMsg.ifBlank { fallbackErrorMessage })
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onRollbackSignOut()
        onError(e.localizedMessage ?: fallbackErrorMessage)
        false
    } finally {
        onStageChange(com.example.util.SignInRestoreGateStage.IDLE)
    }
}


