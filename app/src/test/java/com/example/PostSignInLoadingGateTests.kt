package com.example

import com.example.data.repository.CloudConsentStatus
import com.example.ui.viewmodel.executePostAuthRestorePipeline
import com.example.ui.viewmodel.executePrivacyConsentConfirmPipeline
import com.example.util.SalaryOnboardingPolicy
import com.example.util.SignInRestoreGateStage
import com.example.util.StartupPopupAction
import com.example.util.StartupPopupGateState
import com.example.util.SyncFailureCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostSignInLoadingGateTests {

    @Test
    fun phase1_postSignInLoadingGate_showsOnlyDuringActiveStages_andYieldsToHigherPriorityGates() {
        assertFalse(
            SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
                stage = SignInRestoreGateStage.IDLE,
                hasPendingConsentUser = false,
                isCoverActive = false,
                hasForceUpdate = false
            )
        )

        assertTrue(
            SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
                stage = SignInRestoreGateStage.VERIFYING_ACCOUNT,
                hasPendingConsentUser = false,
                isCoverActive = false,
                hasForceUpdate = false
            )
        )
        assertTrue(
            SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
                stage = SignInRestoreGateStage.RESTORING_CLOUD_DATA,
                hasPendingConsentUser = false,
                isCoverActive = false,
                hasForceUpdate = false
            )
        )

        // Must step aside immediately when Privacy Consent dialog is waiting for user decision
        assertFalse(
            SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
                stage = SignInRestoreGateStage.VERIFYING_ACCOUNT,
                hasPendingConsentUser = true,
                isCoverActive = false,
                hasForceUpdate = false
            )
        )
        // Must yield to Stealth Privacy Cover and Force Update gate
        assertFalse(
            SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
                stage = SignInRestoreGateStage.RESTORING_CLOUD_DATA,
                hasPendingConsentUser = false,
                isCoverActive = true,
                hasForceUpdate = false
            )
        )
        assertFalse(
            SalaryOnboardingPolicy.shouldShowPostSignInLoadingGate(
                stage = SignInRestoreGateStage.RESTORING_CLOUD_DATA,
                hasPendingConsentUser = false,
                isCoverActive = false,
                hasForceUpdate = true
            )
        )
    }

    @Test
    fun phase1_popupAndNotificationArbiters_blockPrematurePromptsWhilePostSignInRestoring() {
        assertFalse(
            SalaryOnboardingPolicy.isCloudRestoreReadyForPopups(
                isSilentAuthCheckComplete = true,
                isSilentAuthInFlight = false,
                isPostSignInRestoring = true,
                isInitialSyncComplete = true,
                hasSignedInUser = true,
                isSalaryConfigured = false
            )
        )
        assertFalse(
            SalaryOnboardingPolicy.isCloudRestoreReadyForPopups(
                isSilentAuthCheckComplete = true,
                isSilentAuthInFlight = false,
                isPostSignInRestoring = true,
                isInitialSyncComplete = true,
                hasSignedInUser = true,
                isSalaryConfigured = true
            )
        )
        assertTrue(
            SalaryOnboardingPolicy.isCloudRestoreReadyForPopups(
                isSilentAuthCheckComplete = true,
                isSilentAuthInFlight = false,
                isPostSignInRestoring = false,
                isInitialSyncComplete = true,
                hasSignedInUser = true,
                isSalaryConfigured = true
            )
        )

        val restoringState = StartupPopupGateState(
            isAppReady = true,
            isProfileLoaded = true,
            isInitialUpdateCheckSettled = true,
            isAuthLoading = false,
            isSigningOut = false,
            hasUpdateDialog = false,
            hasConsentDialog = false,
            hasQuickOtTrigger = false,
            isAnySheetOrDialogOpen = false,
            currentTab = 0,
            isSalaryConfigured = false,
            hasCheckedMissingSalaryThisSession = false,
            hasCheckedMissingOtThisSession = false,
            isCloudRestoreReady = true,
            isPostSignInRestoring = true
        )
        assertEquals(
            StartupPopupAction.NONE,
            SalaryOnboardingPolicy.evaluateStartupPopupAction(restoringState)
        )

        assertFalse(
            SalaryOnboardingPolicy.shouldRequestNotificationPermission(
                isAppReady = true,
                isInitialUpdateCheckSettled = true,
                isCloudRestoreReady = SalaryOnboardingPolicy.isCloudRestoreReadyForPopups(
                    isSilentAuthCheckComplete = true,
                    isSilentAuthInFlight = false,
                    isPostSignInRestoring = true,
                    isInitialSyncComplete = true,
                    hasSignedInUser = true,
                    isSalaryConfigured = false
                ),
                isCoverActive = false,
                isAuthBusy = true,
                hasBlockingDialogOrSheet = false,
                hasRequestedThisSession = false
            )
        )
    }

    @Test
    fun phase1_externalAuthGuard_remainsActiveDuringPostSignInRestore() {
        assertTrue(
            SalaryOnboardingPolicy.isExternalAuthOrRestoreInProgress(
                isAuthLoading = false,
                isRecoveryVerifyInProgress = false,
                isSilentAuthInFlight = false,
                isPostSignInRestoring = true
            )
        )
        assertFalse(
            SalaryOnboardingPolicy.isExternalAuthOrRestoreInProgress(
                isAuthLoading = false,
                isRecoveryVerifyInProgress = false,
                isSilentAuthInFlight = false,
                isPostSignInRestoring = false
            )
        )
    }

    @Test
    fun phase2_postAuthRestorePipeline_consentedUser_transitionsStagesDeterministicallyAndEmitsSuccess() = runBlocking {
        val trace = mutableListOf<String>()
        val result = executePostAuthRestorePipeline(
            user = "uid_123",
            onStageChange = { trace.add("stage:${it.name}") },
            checkCloudConsent = {
                trace.add("checkConsent")
                CloudConsentStatus(hasConsent = true, consentTimestamp = 5000L)
            },
            onClearAutoSignInSuppression = { trace.add("clearSuppression") },
            onRestoreAndSettle = { _, _ -> trace.add("restoreAndSettle") },
            onRestoreSucceeded = { trace.add("successEvent") },
            onNeedsPrivacyConsent = { trace.add("needsConsent") },
            onError = { trace.add("error:$it") },
            fallbackErrorMessage = "fallback"
        )

        assertTrue(result)
        assertEquals(
            listOf(
                "stage:VERIFYING_ACCOUNT",
                "checkConsent",
                "stage:RESTORING_CLOUD_DATA",
                "clearSuppression",
                "restoreAndSettle",
                "successEvent",
                "stage:IDLE"
            ),
            trace
        )
    }

    @Test
    fun phase2_postAuthRestorePipeline_needsConsentAndErrorBranches_neverDeadlock() = runBlocking {
        val stages = mutableListOf<SignInRestoreGateStage>()
        var consentPromptedFor: String? = null
        var succeededCount = 0

        val needsConsentResult = executePostAuthRestorePipeline(
            user = "uid_new",
            onStageChange = { stages.add(it) },
            checkCloudConsent = { CloudConsentStatus(hasConsent = false) },
            onClearAutoSignInSuppression = {},
            onRestoreAndSettle = { _, _ -> },
            onRestoreSucceeded = { succeededCount++ },
            onNeedsPrivacyConsent = { consentPromptedFor = it },
            onError = {},
            fallbackErrorMessage = "fallback"
        )
        assertFalse(needsConsentResult)
        assertEquals("uid_new", consentPromptedFor)
        assertEquals(0, succeededCount)
        assertEquals(SignInRestoreGateStage.IDLE, stages.last())

        var capturedError: String? = null
        val networkErrStages = mutableListOf<SignInRestoreGateStage>()
        val offlineResult = executePostAuthRestorePipeline(
            user = "uid_offline",
            onStageChange = { networkErrStages.add(it) },
            checkCloudConsent = {
                CloudConsentStatus(
                    hasConsent = false,
                    errorCategory = SyncFailureCategory.OFFLINE,
                    errorMessage = "No internet"
                )
            },
            onClearAutoSignInSuppression = {},
            onRestoreAndSettle = { _, _ -> },
            onRestoreSucceeded = { succeededCount++ },
            onNeedsPrivacyConsent = {},
            onError = { capturedError = it },
            fallbackErrorMessage = "fallback"
        )
        assertFalse(offlineResult)
        assertEquals("No internet", capturedError)
        assertEquals(0, succeededCount)
        assertEquals(SignInRestoreGateStage.IDLE, networkErrStages.last())

        val exceptionStages = mutableListOf<SignInRestoreGateStage>()
        var cancelledPropagated = false
        try {
            executePostAuthRestorePipeline(
                user = "uid_cancel",
                onStageChange = { exceptionStages.add(it) },
                checkCloudConsent = { throw CancellationException("cancelled") },
                onClearAutoSignInSuppression = {},
                onRestoreAndSettle = { _, _ -> },
                onRestoreSucceeded = { succeededCount++ },
                onNeedsPrivacyConsent = {},
                onError = {},
                fallbackErrorMessage = "fallback"
            )
        } catch (_: CancellationException) {
            cancelledPropagated = true
        }
        assertTrue(cancelledPropagated)
        assertEquals(SignInRestoreGateStage.IDLE, exceptionStages.last())
    }

    @Test
    fun phase2_privacyConsentConfirmPipeline_setsRestoringBeforeDismiss_andRollsBackOnFailure() = runBlocking {
        val trace = mutableListOf<String>()
        val ok = executePrivacyConsentConfirmPipeline(
            user = "uid_consent",
            onStageChange = { trace.add("stage:${it.name}") },
            onDismissConsentDialog = { trace.add("dismissDialog") },
            saveConsentToCloud = {
                trace.add("saveConsent")
                true to ""
            },
            onClearAutoSignInSuppression = { trace.add("clearSuppression") },
            onRestoreAndSettle = { trace.add("restoreAndSettle") },
            onRestoreSucceeded = { trace.add("successEvent") },
            onRollbackSignOut = { trace.add("rollbackSignOut") },
            onError = { trace.add("error:$it") },
            fallbackErrorMessage = "fallback"
        )
        assertTrue(ok)
        assertEquals(
            listOf(
                "stage:RESTORING_CLOUD_DATA",
                "dismissDialog",
                "saveConsent",
                "clearSuppression",
                "restoreAndSettle",
                "successEvent",
                "stage:IDLE"
            ),
            trace
        )

        val failTrace = mutableListOf<String>()
        val failed = executePrivacyConsentConfirmPipeline(
            user = "uid_consent_fail",
            onStageChange = { failTrace.add("stage:${it.name}") },
            onDismissConsentDialog = { failTrace.add("dismissDialog") },
            saveConsentToCloud = { false to "Save failed" },
            onClearAutoSignInSuppression = { failTrace.add("clearSuppression") },
            onRestoreAndSettle = { failTrace.add("restoreAndSettle") },
            onRestoreSucceeded = { failTrace.add("successEvent") },
            onRollbackSignOut = { failTrace.add("rollbackSignOut") },
            onError = { failTrace.add("error:$it") },
            fallbackErrorMessage = "fallback"
        )
        assertFalse(failed)
        assertEquals(
            listOf(
                "stage:RESTORING_CLOUD_DATA",
                "dismissDialog",
                "rollbackSignOut",
                "error:Save failed",
                "stage:IDLE"
            ),
            failTrace
        )
    }
}
