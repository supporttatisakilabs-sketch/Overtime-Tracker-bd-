package com.example.util

/**
 * Mutually exclusive startup states for the entire application lifecycle.
 * Strictly guarantees that Main Scaffold, Home Screen, AdMob SDK, and
 * in-app popups never mount or fire before all higher-priority gates clear.
 */
sealed class StartupPhase {
    /** Local Privacy Stealth Cover is enabled and locked for this session. */
    data object StealthLocked : StartupPhase()

    /** Two-lane parallel bootstrap (local Room/prefs + online-only capped update check). */
    data object CheckingEnvironment : StartupPhase()

    /** Mandatory remote update blocks auth, language selection, home, and ads. */
    data class ForceUpdateRequired(val updateInfo: AppUpdateInfo) : StartupPhase()

    /** Silent Credential Manager account discovery over branded canvas (zero home flash). */
    data object AccountDiscovery : StartupPhase()

    /** Top-level Privacy Consent decision for a selected Google account without home behind it. */
    data object PrivacyConsentRequired : StartupPhase()

    /** Account verification and cloud data/language restoration over branded canvas. */
    data class RestoringAccount(val stage: SignInRestoreGateStage) : StartupPhase()

    /** First-launch full-screen language selection (only for new/guest/cancelled/empty users). */
    data object WelcomeLanguage : StartupPhase()

    /** All startup gates settled: workspace, AdMob SDK, and FIFO prompt queue may activate. */
    data object WorkspaceReady : StartupPhase()
}

data class StartupCoordinatorInput(
    val isStealthCoverActive: Boolean,
    val isLocalBootstrapComplete: Boolean,
    val isUpdateCheckSettled: Boolean,
    val updateInfo: AppUpdateInfo?,
    val isSilentAuthCheckComplete: Boolean,
    val isSilentAuthInFlight: Boolean,
    val isAuthLoading: Boolean,
    val hasPendingConsentUser: Boolean,
    val signInRestoreGateStage: SignInRestoreGateStage,
    val hasSignedInUser: Boolean,
    val isInitialSyncComplete: Boolean,
    val isFirstLaunchLanguageConfirmed: Boolean,
    val isAwaitingColdStartAuthAttempt: Boolean
)

enum class PostBootPrompt {
    NONE,
    OPTIONAL_UPDATE,
    SALARY_SETUP_GUIDE,
    MISSING_OT_REMINDER,
    NOTIFICATION_PERMISSION
}

data class PostBootPromptInput(
    val phase: StartupPhase,
    val isProfileLoaded: Boolean,
    val isCloudRestoreReady: Boolean,
    val isAuthBusy: Boolean,
    val isSigningOut: Boolean,
    val hasOptionalUpdate: Boolean,
    val hasConsentDialog: Boolean,
    val hasQuickOtDeepLink: Boolean,
    val isAnyDialogOrSheetOpen: Boolean,
    val currentTab: Int,
    val isSalaryConfigured: Boolean,
    val hasCheckedSalaryThisSession: Boolean,
    val hasCheckedOtThisSession: Boolean,
    val isRunningMonthCleared: Boolean,
    val isAndroid13Plus: Boolean,
    val hasNotificationPermission: Boolean,
    val hasRequestedNotificationThisSession: Boolean
)

object StartupCoordinator {

    /** Hard cap for online cold-start update checks so flaky 2G/3G never stalls boot. */
    const val UPDATE_CHECK_HARD_CAP_MS = 2_500L

    /**
     * Pure deterministic transition table for cold-start and active-session gating.
     */
    fun resolvePhase(input: StartupCoordinatorInput): StartupPhase {
        if (input.isStealthCoverActive) {
            return StartupPhase.StealthLocked
        }
        if (!input.isLocalBootstrapComplete || !input.isUpdateCheckSettled) {
            return StartupPhase.CheckingEnvironment
        }
        val forceUpdate = input.updateInfo
        if (forceUpdate != null && forceUpdate.isForceUpdate) {
            return StartupPhase.ForceUpdateRequired(forceUpdate)
        }
        if (input.hasPendingConsentUser) {
            return StartupPhase.PrivacyConsentRequired
        }
        if (input.signInRestoreGateStage != SignInRestoreGateStage.IDLE) {
            return StartupPhase.RestoringAccount(input.signInRestoreGateStage)
        }
        if (input.isSilentAuthInFlight ||
            input.isAuthLoading ||
            (!input.isSilentAuthCheckComplete && input.isAwaitingColdStartAuthAttempt)
        ) {
            return StartupPhase.AccountDiscovery
        }
        if (!input.isSilentAuthCheckComplete) {
            return StartupPhase.CheckingEnvironment
        }
        if (input.hasSignedInUser && !input.isInitialSyncComplete) {
            return StartupPhase.CheckingEnvironment
        }
        if (!input.isFirstLaunchLanguageConfirmed) {
            return StartupPhase.WelcomeLanguage
        }
        return StartupPhase.WorkspaceReady
    }

    /**
     * Determines whether cold-start silent Google account discovery may launch now.
     * Strictly runs AFTER Stealth Cover and Force Update settle, and BEFORE Welcome Language.
     */
    fun shouldLaunchColdStartSilentAuth(
        isStealthCoverActive: Boolean,
        isUpdateCheckSettled: Boolean,
        hasForceUpdate: Boolean,
        isAlreadySignedIn: Boolean,
        isAutoSignInSuppressed: Boolean,
        isOnline: Boolean,
        hasAttemptedThisSession: Boolean,
        isRecoveryVerifyInProgress: Boolean = false
    ): Boolean {
        return !isStealthCoverActive &&
            isUpdateCheckSettled &&
            !hasForceUpdate &&
            !isAlreadySignedIn &&
            !isAutoSignInSuppressed &&
            isOnline &&
            !hasAttemptedThisSession &&
            !isRecoveryVerifyInProgress
    }

    /**
     * Returns the explicit supported cloud language tag saved on a restored profile, or null.
     */
    fun resolveExplicitCloudLanguageTag(profileLanguage: String?): String? {
        val normalized = LanguageManager.normalizeProfileLanguage(profileLanguage)
        return normalized.takeIf { it in LanguageManager.SUPPORTED_LANG_TAGS }
    }

    /**
     * Returning cloud accounts that carry either an explicit cloud-persisted language OR
     * configured account data confirm first-launch language atomically during restore so
     * Welcome Language never flashes. Local UserProfile defaults must NOT count as cloud language.
     */
    fun shouldConfirmFirstLaunchLanguageOnRestore(
        cloudSavedLanguage: String?,
        hasConfiguredAccountData: Boolean
    ): Boolean {
        return resolveExplicitCloudLanguageTag(cloudSavedLanguage) != null || hasConfiguredAccountData
    }

    /**
     * Picks the language tag to apply after restoring an account:
     * prefers explicit cloud-saved language, else falls back to the synced Room profile language
     * ONLY when the account actually has configured data.
     */
    fun resolvePostRestoreLanguageToApply(
        cloudSavedLanguage: String?,
        syncedProfileLanguage: String?,
        hasConfiguredAccountData: Boolean
    ): String? {
        val explicitCloud = resolveExplicitCloudLanguageTag(cloudSavedLanguage)
        if (explicitCloud != null) return explicitCloud
        return if (hasConfiguredAccountData) {
            resolveExplicitCloudLanguageTag(syncedProfileLanguage)
        } else {
            null
        }
    }

    /**
     * AdMob SDK initialization and ad loading are strictly deferred until WorkspaceReady & online.
     */
    fun shouldInitializeMobileAds(phase: StartupPhase, isOnline: Boolean): Boolean {
        return phase is StartupPhase.WorkspaceReady && isOnline
    }

    /**
     * Single FIFO post-boot prompt arbiter. Guarantees at most one prompt renders at a time
     * and never collides with deep-links, overlays, or ongoing auth/cloud restore.
     */
    fun resolveNextPostBootPrompt(input: PostBootPromptInput): PostBootPrompt {
        if (input.phase !is StartupPhase.WorkspaceReady ||
            !input.isProfileLoaded ||
            !input.isCloudRestoreReady ||
            input.isAuthBusy ||
            input.isSigningOut ||
            input.hasConsentDialog ||
            input.hasQuickOtDeepLink ||
            input.isAnyDialogOrSheetOpen
        ) {
            return PostBootPrompt.NONE
        }
        if (input.hasOptionalUpdate) {
            return PostBootPrompt.OPTIONAL_UPDATE
        }
        if (!input.isSalaryConfigured) {
            if (!input.hasCheckedSalaryThisSession &&
                input.currentTab != SalaryOnboardingPolicy.PROFILE_TAB_INDEX
            ) {
                return PostBootPrompt.SALARY_SETUP_GUIDE
            }
        } else if (!input.hasCheckedOtThisSession && !input.isRunningMonthCleared) {
            return PostBootPrompt.MISSING_OT_REMINDER
        }
        if (input.isAndroid13Plus &&
            !input.hasNotificationPermission &&
            !input.hasRequestedNotificationThisSession
        ) {
            return PostBootPrompt.NOTIFICATION_PERMISSION
        }
        return PostBootPrompt.NONE
    }
}
