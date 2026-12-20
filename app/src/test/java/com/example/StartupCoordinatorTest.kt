package com.example

import com.example.util.AppUpdateInfo
import com.example.util.PostBootPrompt
import com.example.util.PostBootPromptInput
import com.example.util.SalaryOnboardingPolicy
import com.example.util.SignInRestoreGateStage
import com.example.util.StartupCoordinator
import com.example.util.StartupCoordinatorInput
import com.example.util.StartupPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupCoordinatorTest {

    private fun forceUpdate(): AppUpdateInfo = AppUpdateInfo(
        isForceUpdate = true,
        minVersionCode = 50L,
        latestVersionCode = 50L
    )

    private fun optionalUpdate(): AppUpdateInfo = AppUpdateInfo(
        isForceUpdate = false,
        minVersionCode = 40L,
        latestVersionCode = 45L
    )

    private fun baseInput() = StartupCoordinatorInput(
        isStealthCoverActive = false,
        isLocalBootstrapComplete = true,
        isUpdateCheckSettled = true,
        updateInfo = null,
        isSilentAuthCheckComplete = true,
        isSilentAuthInFlight = false,
        isAuthLoading = false,
        hasPendingConsentUser = false,
        signInRestoreGateStage = SignInRestoreGateStage.IDLE,
        hasSignedInUser = false,
        isInitialSyncComplete = true,
        isFirstLaunchLanguageConfirmed = false,
        isAwaitingColdStartAuthAttempt = false
    )

    private fun basePromptInput() = PostBootPromptInput(
        phase = StartupPhase.WorkspaceReady,
        isProfileLoaded = true,
        isCloudRestoreReady = true,
        isAuthBusy = false,
        isSigningOut = false,
        hasOptionalUpdate = false,
        hasConsentDialog = false,
        hasQuickOtDeepLink = false,
        isAnyDialogOrSheetOpen = false,
        currentTab = 0,
        isSalaryConfigured = false,
        hasCheckedSalaryThisSession = false,
        hasCheckedOtThisSession = false,
        isRunningMonthCleared = false,
        isAndroid13Plus = true,
        hasNotificationPermission = false,
        hasRequestedNotificationThisSession = false
    )

    @Test
    fun scenario1_stealthCover_blocksEveryOtherPhaseIncludingForceUpdateAndAuth() {
        val phase = StartupCoordinator.resolvePhase(
            baseInput().copy(
                isStealthCoverActive = true,
                updateInfo = forceUpdate(),
                hasPendingConsentUser = true,
                isSilentAuthInFlight = true,
                isFirstLaunchLanguageConfirmed = true
            )
        )
        assertEquals(StartupPhase.StealthLocked, phase)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(phase, isOnline = true))
        assertFalse(
            StartupCoordinator.shouldLaunchColdStartSilentAuth(
                isStealthCoverActive = true,
                isUpdateCheckSettled = true,
                hasForceUpdate = false,
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                hasAttemptedThisSession = false
            )
        )
    }

    @Test
    fun scenario2_parallelBootstrap_waitsForBothLocalAndUpdateCheck_beforeAnyAuthOrLanguage() {
        assertEquals(
            StartupPhase.CheckingEnvironment,
            StartupCoordinator.resolvePhase(
                baseInput().copy(isLocalBootstrapComplete = false, isUpdateCheckSettled = true)
            )
        )
        assertEquals(
            StartupPhase.CheckingEnvironment,
            StartupCoordinator.resolvePhase(
                baseInput().copy(isLocalBootstrapComplete = true, isUpdateCheckSettled = false)
            )
        )
        assertFalse(
            StartupCoordinator.shouldLaunchColdStartSilentAuth(
                isStealthCoverActive = false,
                isUpdateCheckSettled = false,
                hasForceUpdate = false,
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                hasAttemptedThisSession = false
            )
        )
    }

    @Test
    fun scenario3_forceUpdate_blocksAuthLanguageHomeAndAdsCompletely() {
        val update = forceUpdate()
        val phase = StartupCoordinator.resolvePhase(
            baseInput().copy(
                updateInfo = update,
                isSilentAuthCheckComplete = false,
                isAwaitingColdStartAuthAttempt = true,
                isFirstLaunchLanguageConfirmed = false
            )
        )
        assertEquals(StartupPhase.ForceUpdateRequired(update), phase)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(phase, isOnline = true))
        assertFalse(
            StartupCoordinator.shouldLaunchColdStartSilentAuth(
                isStealthCoverActive = false,
                isUpdateCheckSettled = true,
                hasForceUpdate = true,
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                hasAttemptedThisSession = false
            )
        )
    }

    @Test
    fun scenario4_onlineNewUser_runsAccountDiscoveryBeforeWelcomeLanguage_withZeroHomeFlash() {
        // Before picker finishes, stays in AccountDiscovery — never flashes WelcomeLanguage or WorkspaceReady
        val awaiting = StartupCoordinator.resolvePhase(
            baseInput().copy(
                isSilentAuthCheckComplete = false,
                isAwaitingColdStartAuthAttempt = true
            )
        )
        assertEquals(StartupPhase.AccountDiscovery, awaiting)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(awaiting, isOnline = true))

        val inFlight = StartupCoordinator.resolvePhase(
            baseInput().copy(
                isSilentAuthCheckComplete = false,
                isSilentAuthInFlight = true
            )
        )
        assertEquals(StartupPhase.AccountDiscovery, inFlight)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(inFlight, isOnline = true))

        // After NoCredential / Cancel -> glides directly into WelcomeLanguage
        val afterCancelOrNoCred = StartupCoordinator.resolvePhase(baseInput())
        assertEquals(StartupPhase.WelcomeLanguage, afterCancelOrNoCred)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(afterCancelOrNoCred, isOnline = true))
    }

    @Test
    fun scenario5_offlineFreshInstall_skipsNetworkAndOpensWelcomeLanguageImmediately() {
        assertFalse(
            StartupCoordinator.shouldLaunchColdStartSilentAuth(
                isStealthCoverActive = false,
                isUpdateCheckSettled = true,
                hasForceUpdate = false,
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = false,
                hasAttemptedThisSession = false
            )
        )
        val phase = StartupCoordinator.resolvePhase(baseInput())
        assertEquals(StartupPhase.WelcomeLanguage, phase)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(phase, isOnline = false))
    }

    @Test
    fun scenario6_privacyConsentRequired_rendersTopLevelBeforeHomeAndRestoringAccount() {
        val consentPhase = StartupCoordinator.resolvePhase(
            baseInput().copy(
                hasPendingConsentUser = true,
                signInRestoreGateStage = SignInRestoreGateStage.VERIFYING_ACCOUNT
            )
        )
        assertEquals(StartupPhase.PrivacyConsentRequired, consentPhase)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(consentPhase, isOnline = true))

        // Agree -> RestoringAccount
        val restoringPhase = StartupCoordinator.resolvePhase(
            baseInput().copy(
                hasPendingConsentUser = false,
                signInRestoreGateStage = SignInRestoreGateStage.RESTORING_CLOUD_DATA
            )
        )
        assertEquals(
            StartupPhase.RestoringAccount(SignInRestoreGateStage.RESTORING_CLOUD_DATA),
            restoringPhase
        )
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(restoringPhase, isOnline = true))

        // Decline -> WelcomeLanguage
        val declinedPhase = StartupCoordinator.resolvePhase(baseInput())
        assertEquals(StartupPhase.WelcomeLanguage, declinedPhase)
    }

    @Test
    fun scenario7_returningCloudAccount_confirmsAndRestoresSavedLanguage_whileEmptyGmailShowsWelcome() {
        // Returning account with explicit cloud language ("bn") even if empty records -> confirm & restore "bn"
        assertTrue(
            StartupCoordinator.shouldConfirmFirstLaunchLanguageOnRestore(
                cloudSavedLanguage = "bn",
                hasConfiguredAccountData = false
            )
        )
        assertEquals(
            "bn",
            StartupCoordinator.resolvePostRestoreLanguageToApply(
                cloudSavedLanguage = "bn",
                syncedProfileLanguage = "en",
                hasConfiguredAccountData = true
            )
        )

        // Legacy returning account with data but no cloud language key -> confirm silently, keep synced profile tag
        assertTrue(
            StartupCoordinator.shouldConfirmFirstLaunchLanguageOnRestore(
                cloudSavedLanguage = null,
                hasConfiguredAccountData = true
            )
        )
        assertEquals(
            "hi",
            StartupCoordinator.resolvePostRestoreLanguageToApply(
                cloudSavedLanguage = null,
                syncedProfileLanguage = "hi",
                hasConfiguredAccountData = true
            )
        )

        // Brand-new empty Gmail account (NO cloud language key, NO configured data) ->
        // MUST ignore local UserProfile DEFAULT_INSTALL_TAG ("bn") so Welcome Language shows once!
        assertFalse(
            StartupCoordinator.shouldConfirmFirstLaunchLanguageOnRestore(
                cloudSavedLanguage = null,
                hasConfiguredAccountData = false
            )
        )
        assertNull(
            StartupCoordinator.resolvePostRestoreLanguageToApply(
                cloudSavedLanguage = null,
                syncedProfileLanguage = "bn",
                hasConfiguredAccountData = false
            )
        )
    }

    @Test
    fun scenario8_cancelledPickerSuppression_blocksRePromptInSession() {
        assertFalse(
            StartupCoordinator.shouldLaunchColdStartSilentAuth(
                isStealthCoverActive = false,
                isUpdateCheckSettled = true,
                hasForceUpdate = false,
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = true,
                isOnline = true,
                hasAttemptedThisSession = false
            )
        )
    }

    @Test
    fun scenario9_workspaceReady_isOnlyPhaseThatEnablesMobileAds_whenOnline() {
        val ready = StartupCoordinator.resolvePhase(
            baseInput().copy(isFirstLaunchLanguageConfirmed = true)
        )
        assertEquals(StartupPhase.WorkspaceReady, ready)
        assertTrue(StartupCoordinator.shouldInitializeMobileAds(ready, isOnline = true))
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(ready, isOnline = false))
    }

    @Test
    fun scenario10_signedInUser_waitsForInitialSync_beforeWorkspaceReady() {
        val syncing = StartupCoordinator.resolvePhase(
            baseInput().copy(
                hasSignedInUser = true,
                isInitialSyncComplete = false,
                isFirstLaunchLanguageConfirmed = true
            )
        )
        assertEquals(StartupPhase.CheckingEnvironment, syncing)
        assertFalse(StartupCoordinator.shouldInitializeMobileAds(syncing, isOnline = true))

        val settled = StartupCoordinator.resolvePhase(
            baseInput().copy(
                hasSignedInUser = true,
                isInitialSyncComplete = true,
                isFirstLaunchLanguageConfirmed = true
            )
        )
        assertEquals(StartupPhase.WorkspaceReady, settled)
    }

    @Test
    fun scenario11_postBootPromptQueue_strictFifoOrderAndNoCollisionWithDeepLinkOrOverlays() {
        // Blocked outside WorkspaceReady
        assertEquals(
            PostBootPrompt.NONE,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(phase = StartupPhase.WelcomeLanguage)
            )
        )
        // Blocked by Quick OT deep link
        assertEquals(
            PostBootPrompt.NONE,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(hasQuickOtDeepLink = true)
            )
        )
        // Blocked by open dialog/sheet
        assertEquals(
            PostBootPrompt.NONE,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(isAnyDialogOrSheetOpen = true)
            )
        )
        // Priority 1: Optional Update
        assertEquals(
            PostBootPrompt.OPTIONAL_UPDATE,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(hasOptionalUpdate = true)
            )
        )
        // Priority 2: Salary Setup Guide for unconfigured user
        assertEquals(
            PostBootPrompt.SALARY_SETUP_GUIDE,
            StartupCoordinator.resolveNextPostBootPrompt(basePromptInput())
        )
        // After user skips Salary Setup Guide (still unconfigured) -> skips Missing OT, proceeds to Notification Permission
        assertEquals(
            PostBootPrompt.NOTIFICATION_PERMISSION,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(hasCheckedSalaryThisSession = true)
            )
        )
        // Configured user -> Priority 3: Missing OT Reminder before Notification Permission
        assertEquals(
            PostBootPrompt.MISSING_OT_REMINDER,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(isSalaryConfigured = true)
            )
        )
        // Configured user after OT checked -> Priority 4: Notification Permission
        assertEquals(
            PostBootPrompt.NOTIFICATION_PERMISSION,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(
                    isSalaryConfigured = true,
                    hasCheckedOtThisSession = true
                )
            )
        )
        // Once Notification Permission already granted or requested -> NONE
        assertEquals(
            PostBootPrompt.NONE,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(
                    isSalaryConfigured = true,
                    hasCheckedOtThisSession = true,
                    hasNotificationPermission = true
                )
            )
        )
        // Profile tab suppresses Salary Setup Guide and lets Notification Permission run
        assertEquals(
            PostBootPrompt.NOTIFICATION_PERMISSION,
            StartupCoordinator.resolveNextPostBootPrompt(
                basePromptInput().copy(currentTab = SalaryOnboardingPolicy.PROFILE_TAB_INDEX)
            )
        )
    }

    @Test
    fun scenario12_optionalUpdateInfo_isNotTreatedAsForceUpdateBlocker() {
        val phase = StartupCoordinator.resolvePhase(
            baseInput().copy(
                updateInfo = optionalUpdate(),
                isFirstLaunchLanguageConfirmed = true
            )
        )
        assertEquals(StartupPhase.WorkspaceReady, phase)
    }
}
