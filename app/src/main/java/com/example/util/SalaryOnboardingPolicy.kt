package com.example.util

import com.example.data.model.MonthlySalarySettings
import com.example.data.model.UserProfile

enum class StartupPopupAction {
    NONE,
    SHOW_SALARY_GUIDE,
    CHECK_MISSING_OT
}

enum class SignInRestoreGateStage {
    IDLE,
    VERIFYING_ACCOUNT,
    RESTORING_CLOUD_DATA
}

data class StartupPopupGateState(
    val isAppReady: Boolean,
    val isProfileLoaded: Boolean,
    val isInitialUpdateCheckSettled: Boolean,
    val isAuthLoading: Boolean,
    val isSigningOut: Boolean,
    val hasUpdateDialog: Boolean,
    val hasConsentDialog: Boolean,
    val hasQuickOtTrigger: Boolean,
    val isAnySheetOrDialogOpen: Boolean,
    val currentTab: Int,
    val isSalaryConfigured: Boolean,
    val hasCheckedMissingSalaryThisSession: Boolean,
    val hasCheckedMissingOtThisSession: Boolean,
    val isCloudRestoreReady: Boolean = true,
    val isPostSignInRestoring: Boolean = false,
    val isRunningMonthCleared: Boolean = false,
    val isFirstLaunchLanguageConfirmed: Boolean = true
)

object SalaryOnboardingPolicy {

    const val INFO_TAB_INDEX = 3
    const val PROFILE_TAB_INDEX = 4

    /**
     * Single source of truth for whether a user's salary & OT structure has been configured.
     * Matches ProfileScreen calculation so Home, Profile, and Startup Gate stay strictly consistent.
     */
    fun isSalaryConfigured(profile: UserProfile): Boolean {
        val displayGross = if (profile.isCustomSalary) {
            profile.basicSalary
        } else if (profile.basicSalary > 0.0) {
            LaborLawCalculator.calculateAutoAllowances(profile.basicSalary).grossSalary
        } else {
            0.0
        }

        val effectiveHourlyOtRate = if (profile.isCustomSalary) {
            profile.customOtRate
        } else if (profile.basicSalary > 0.0) {
            LaborLawCalculator.calculateFromGrossSalary(displayGross).otHourlyRate
        } else {
            0.0
        }

        return displayGross > 0.0 || effectiveHourlyOtRate > 0.0
    }

    /**
     * Overload checking both the root UserProfile and all saved MonthlySalarySettings snapshots
     * so configured months prevent false "Setup Pending" popups on launch.
     */
    fun isSalaryConfigured(
        profile: UserProfile,
        monthSettings: List<MonthlySalarySettings>
    ): Boolean {
        if (isSalaryConfigured(profile)) return true
        return monthSettings.any { ms ->
            ms.basicSalary > 0.0 || ms.hourlyOtRate > 0.0 || ms.customOtRate > 0.0
        }
    }

    /**
     * Auto-opens the Auto vs Custom Mode Guide popup whenever a user enters SalaryStructureSheet
     * without an existing salary configuration. Once configured, users can still open it manually via (?).
     */
    fun shouldAutoShowModeGuide(profile: UserProfile): Boolean {
        return !isSalaryConfigured(profile)
    }

    fun shouldAutoShowModeGuide(
        isSalaryConfigured: Boolean,
        hasDismissedOrCompletedGuide: Boolean
    ): Boolean {
        return !isSalaryConfigured && !hasDismissedOrCompletedGuide
    }

    /**
     * Strict priority arbiter for startup in-app popups:
     * Tier 0: Wait for Room first profile load, initial cloud sync/readiness, and initial update check.
     * Tier 1: Update dialogs (Force or Optional), Privacy Consent, Quick-OT deep-link, or active overlays
     *         hold higher priority without consuming lower-tier session flags—so dismissing an Optional Update
     *         immediately unlocks the Salary Setup Guide or Missing OT Reminder.
     * Tier 2: Missing Salary Guide (once per session when !isSalaryConfigured and not on Profile tab).
     *         HARD RULE: Missing OT Reminder NEVER triggers when !isSalaryConfigured.
     * Tier 3: Missing OT Reminder (only eligible when isSalaryConfigured == true).
     */
    fun evaluateStartupPopupAction(state: StartupPopupGateState): StartupPopupAction {
        if (!state.isFirstLaunchLanguageConfirmed ||
            !state.isAppReady ||
            !state.isProfileLoaded ||
            !state.isInitialUpdateCheckSettled ||
            !state.isCloudRestoreReady ||
            state.isPostSignInRestoring
        ) {
            return StartupPopupAction.NONE
        }
        if (state.isAuthLoading || state.isSigningOut) {
            return StartupPopupAction.NONE
        }
        if (state.hasUpdateDialog || state.hasConsentDialog || state.hasQuickOtTrigger || state.isAnySheetOrDialogOpen) {
            return StartupPopupAction.NONE
        }

        if (!state.isSalaryConfigured) {
            return if (!state.hasCheckedMissingSalaryThisSession && state.currentTab != PROFILE_TAB_INDEX) {
                StartupPopupAction.SHOW_SALARY_GUIDE
            } else {
                StartupPopupAction.NONE
            }
        }

        return if (!state.hasCheckedMissingOtThisSession && !state.isRunningMonthCleared) {
            StartupPopupAction.CHECK_MISSING_OT
        } else {
            StartupPopupAction.NONE
        }
    }

    /**
     * Unlocks the full-screen Startup Gate only once silent credential check and initial sync
     * are complete and no sign-in picker/exchange is currently in flight.
     */
    fun shouldUnlockStartupAppGate(
        isInitialSyncComplete: Boolean,
        isSilentAuthCheckComplete: Boolean,
        isSilentAuthInFlight: Boolean,
        isAuthLoading: Boolean
    ): Boolean {
        return isInitialSyncComplete &&
            isSilentAuthCheckComplete &&
            !isSilentAuthInFlight &&
            !isAuthLoading
    }

    /**
     * Prevents any cold-start safety timer from forcibly opening the main app behind an active
     * Google Credential Manager account chooser or ongoing initial cloud sync.
     */
    fun shouldAllowFallbackStartupUnlock(
        isAppReady: Boolean,
        isSilentAuthInFlight: Boolean,
        isAuthLoading: Boolean,
        hasPendingConsentUser: Boolean,
        hasSignedInUser: Boolean,
        isInitialSyncComplete: Boolean
    ): Boolean {
        return !isAppReady &&
            !isSilentAuthInFlight &&
            !isAuthLoading &&
            !hasPendingConsentUser &&
            (!hasSignedInUser || isInitialSyncComplete)
    }

    /**
     * Controls when the full-screen Post-Sign-In Restore Loading Gate covers the main UI.
     * Steps aside immediately when Stealth Cover, Force Update, or Privacy Consent Dialog needs priority.
     */
    fun shouldShowPostSignInLoadingGate(
        stage: SignInRestoreGateStage,
        hasPendingConsentUser: Boolean,
        isCoverActive: Boolean,
        hasForceUpdate: Boolean
    ): Boolean {
        return !isCoverActive &&
            !hasForceUpdate &&
            !hasPendingConsentUser &&
            stage != SignInRestoreGateStage.IDLE
    }

    /**
     * Evaluates whether cloud data restore has settled enough to allow onboarding/notification prompts.
     */
    fun isCloudRestoreReadyForPopups(
        isSilentAuthCheckComplete: Boolean,
        isSilentAuthInFlight: Boolean,
        isPostSignInRestoring: Boolean,
        isInitialSyncComplete: Boolean,
        hasSignedInUser: Boolean,
        isSalaryConfigured: Boolean
    ): Boolean {
        return isSilentAuthCheckComplete &&
            !isSilentAuthInFlight &&
            !isPostSignInRestoring &&
            (isInitialSyncComplete || !hasSignedInUser || isSalaryConfigured)
    }

    /**
     * Keeps the external auth flow guard active across sign-in, silent auth, recovery verify,
     * and post-sign-in cloud restoration (including locale Activity recreation).
     */
    fun isExternalAuthOrRestoreInProgress(
        isAuthLoading: Boolean,
        isRecoveryVerifyInProgress: Boolean,
        isSilentAuthInFlight: Boolean,
        isPostSignInRestoring: Boolean
    ): Boolean {
        return isAuthLoading ||
            isRecoveryVerifyInProgress ||
            isSilentAuthInFlight ||
            isPostSignInRestoring
    }

    /**
     * Ensures Android 13+ notification permission prompt never collides with Google account chooser,
     * post-sign-in restore gate, Stealth Privacy Cover, Privacy Consent dialog, Update dialog,
     * or Salary Setup Guide.
     */
    fun shouldRequestNotificationPermission(
        isAppReady: Boolean,
        isInitialUpdateCheckSettled: Boolean,
        isCloudRestoreReady: Boolean,
        isCoverActive: Boolean,
        isAuthBusy: Boolean,
        hasBlockingDialogOrSheet: Boolean,
        hasRequestedThisSession: Boolean,
        isFirstLaunchLanguageConfirmed: Boolean = true
    ): Boolean {
        return isFirstLaunchLanguageConfirmed &&
            isAppReady &&
            isInitialUpdateCheckSettled &&
            isCloudRestoreReady &&
            !isCoverActive &&
            !isAuthBusy &&
            !hasBlockingDialogOrSheet &&
            !hasRequestedThisSession
    }
}
