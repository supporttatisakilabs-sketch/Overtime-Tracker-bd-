package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CustomCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.AuthManager
import com.example.data.auth.AuthPreferenceStore
import com.example.data.auth.SilentSignInOutcome
import com.example.data.auth.findActivity
import com.example.util.SalaryOnboardingPolicy
import com.example.util.StartupPopupAction
import com.example.util.StartupPopupGateState
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SilentAutoSignInStepTests {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AuthPreferenceStore.clearAll(context, commitSync = true)
    }

    @Test
    fun step1_authPreferenceStore_defaultsToFalse_andPersistsSuppressionAcrossReads() {
        assertFalse(AuthPreferenceStore.isAutoSignInSuppressed(context))

        AuthPreferenceStore.setAutoSignInSuppressed(context, suppressed = true, commitSync = true)
        assertTrue(AuthPreferenceStore.isAutoSignInSuppressed(context))

        AuthPreferenceStore.setAutoSignInSuppressed(context, suppressed = false, commitSync = true)
        assertFalse(AuthPreferenceStore.isAutoSignInSuppressed(context))

        // Simulate uninstall wipe
        AuthPreferenceStore.setAutoSignInSuppressed(context, suppressed = true, commitSync = true)
        assertTrue(AuthPreferenceStore.isAutoSignInSuppressed(context))
        AuthPreferenceStore.clearAll(context, commitSync = true)
        assertFalse(AuthPreferenceStore.isAutoSignInSuppressed(context))
    }

    @Test
    fun step1_backupXmlAllowlists_neverIncludeAuthSuppressionPrefs() {
        val resXmlDir = listOf(
            File("src/main/res/xml"),
            File("app/src/main/res/xml")
        ).firstOrNull { it.exists() }
        requireNotNull(resXmlDir) { "Expected res/xml directory to exist in workspace" }

        val backupRulesText = File(resXmlDir, "backup_rules.xml").readText()
        val dataExtractionText = File(resXmlDir, "data_extraction_rules.xml").readText()
        val cloudBackupBlock = dataExtractionText.substringAfter("<cloud-backup>").substringBefore("</cloud-backup>")
        val deviceTransferBlock = dataExtractionText.substringAfter("<device-transfer>").substringBefore("</device-transfer>")

        // Cloud backup (Android <= 11 and >= 12) must NEVER include overtime_auth_prefs so uninstall clears it
        assertFalse(
            "overtime_auth_prefs must NOT be in backup_rules.xml allowlist",
            backupRulesText.contains("<include") && backupRulesText.contains(AuthPreferenceStore.PREF_NAME)
        )
        assertFalse(
            "overtime_auth_prefs must NOT be in <cloud-backup> allowlist",
            cloudBackupBlock.contains("<include") && cloudBackupBlock.contains(AuthPreferenceStore.PREF_NAME)
        )

        // Device-to-Device transfer MUST include overtime_auth_prefs so signed-out state & last-synced UID survive phone change
        assertTrue(
            "overtime_auth_prefs must be in <device-transfer> allowlist",
            deviceTransferBlock.contains("""<include domain="sharedpref" path="overtime_auth_prefs.xml" />""")
        )

        // Customization & festival bonus stores stay synced across both backup and D2D
        assertTrue(backupRulesText.contains("""<include domain="sharedpref" path="app_customize_prefs.xml" />"""))
        assertTrue(backupRulesText.contains("""<include domain="sharedpref" path="festival_bonus_store.xml" />"""))
        assertTrue(cloudBackupBlock.contains("""<include domain="sharedpref" path="app_customize_prefs.xml" />"""))
        assertTrue(cloudBackupBlock.contains("""<include domain="sharedpref" path="festival_bonus_store.xml" />"""))
        assertTrue(deviceTransferBlock.contains("""<include domain="sharedpref" path="app_customize_prefs.xml" />"""))
        assertTrue(deviceTransferBlock.contains("""<include domain="sharedpref" path="festival_bonus_store.xml" />"""))

        // Sensitive lock/sync/tombstone prefs must remain excluded everywhere
        val sensitiveIncludes = listOf("privacy_security_prefs.xml", "overtime_tombstones.xml", "overtime_sync_prefs.xml")
        for (sensitive in sensitiveIncludes) {
            assertFalse("$sensitive must stay excluded from backup_rules.xml", backupRulesText.contains("""path="$sensitive""""))
            assertFalse("$sensitive must stay excluded from <cloud-backup>", cloudBackupBlock.contains("""path="$sensitive""""))
            assertFalse("$sensitive must stay excluded from <device-transfer>", deviceTransferBlock.contains("""path="$sensitive""""))
        }

        // Ensure existing Room database backup rule stays intact
        assertTrue(backupRulesText.contains("""<include domain="database" path="." />"""))
        assertTrue(cloudBackupBlock.contains("""<include domain="database" path="." />"""))
        assertTrue(deviceTransferBlock.contains("""<include domain="database" path="." />"""))
    }

    @Test
    fun step2_silentAndInteractiveCredentialRequests_areStrictlySeparated() {
        val serverClientId = "259151216518-test.apps.googleusercontent.com"

        val silentReq = AuthManager.buildSilentAutoSignInRequest(serverClientId)
        assertEquals(1, silentReq.credentialOptions.size)
        assertTrue(silentReq.preferImmediatelyAvailableCredentials)
        val silentOpt = silentReq.credentialOptions.single() as GetGoogleIdOption
        assertTrue(silentOpt.filterByAuthorizedAccounts)
        assertTrue(silentOpt.autoSelectEnabled)
        assertEquals(serverClientId, silentOpt.serverClientId)
        assertFalse(silentReq.credentialOptions.any { it is GetSignInWithGoogleOption })

        val interactiveReq = AuthManager.buildInteractiveSignInRequest(serverClientId)
        assertEquals(1, interactiveReq.credentialOptions.size)
        val interactiveOpt = interactiveReq.credentialOptions.single() as GetSignInWithGoogleOption
        assertEquals(serverClientId, interactiveOpt.serverClientId)
        assertFalse(interactiveReq.credentialOptions.any { it is GetGoogleIdOption })
    }

    @Test
    fun step2_findActivity_unwrapsNestedContextWrappers_andReturnsNullForAppContext() {
        assertNull(context.findActivity())

        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val wrappedOnce = ContextWrapper(activity)
        val wrappedTwice = ContextWrapper(wrappedOnce)

        assertSame(activity, activity.findActivity())
        assertSame(activity, wrappedOnce.findActivity())
        assertSame(activity, wrappedTwice.findActivity())
    }

    @Test
    fun step2_executeSilentSignInWithFetcher_mapsExceptionsSafely_andRethrowsCancellation() = runBlocking {
        val noCred = AuthManager.executeSilentSignInWithFetcher(
            fetchCredential = { throw NoCredentialException("none") },
            exchangeIdTokenForUser = { null }
        )
        assertEquals(SilentSignInOutcome.NoCredential, noCred)

        val cancelled = AuthManager.executeSilentSignInWithFetcher(
            fetchCredential = { throw GetCredentialCancellationException("user dismissed") },
            exchangeIdTokenForUser = { null }
        )
        assertEquals(SilentSignInOutcome.CancelledOrSkipped, cancelled)

        val timedOut = AuthManager.executeSilentSignInWithFetcher(
            credentialFetchTimeoutMs = 40L,
            fetchCredential = {
                delay(250L)
                CustomCredential("unexpected", android.os.Bundle())
            },
            exchangeIdTokenForUser = { null }
        )
        assertEquals(SilentSignInOutcome.CancelledOrSkipped, timedOut)

        val interrupted = AuthManager.executeSilentSignInWithFetcher(
            fetchCredential = { throw GetCredentialInterruptedException("transient") },
            exchangeIdTokenForUser = { null }
        )
        assertTrue(interrupted is SilentSignInOutcome.Failed)

        var rethrewCancellation = false
        try {
            AuthManager.executeSilentSignInWithFetcher(
                fetchCredential = { throw CancellationException("scope cancelled") },
                exchangeIdTokenForUser = { null }
            )
        } catch (_: CancellationException) {
            rethrewCancellation = true
        }
        assertTrue("Coroutine CancellationException must always propagate", rethrewCancellation)
    }

    @Test
    fun phase1_executeSilentSignInWithFetcher_doesNotTimeoutDelayedMultiAccountPicker() = kotlinx.coroutines.test.runTest {
        var exchangedToken: String? = null
        val fakeBundle = android.os.Bundle().apply {
            putString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID", "user@example.com")
            putString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN", "fake-jwt-token")
        }
        val fakeCredential = CustomCredential(
            com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            fakeBundle
        )

        val outcome = AuthManager.executeSilentSignInWithFetcher(
            fetchCredential = {
                // Simulate user taking 4.5s to pick one of 2-3 Gmail accounts (old 2.5s timeout killed this)
                delay(4_500L)
                fakeCredential
            },
            exchangeIdTokenForUser = { token ->
                exchangedToken = token
                // Returning null triggers Failed("Firebase user was null") AFTER token exchange ran;
                // proves fetchCredential + token extraction succeeded without mid-picker timeout!
                null
            }
        )
        assertEquals("fake-jwt-token", exchangedToken)
        assertTrue(outcome is SilentSignInOutcome.Failed)
    }

    @Test
    fun phase1_coldStartSilentSignIn_suppressesOnlyOnUserCancel_neverOnNoCredential() = runBlocking {
        var cancelCalls = 0
        val noCredRes = com.example.ui.viewmodel.executeColdStartSilentAutoSignIn(
            attemptSilentSignIn = { SilentSignInOutcome.NoCredential },
            checkCloudConsent = { com.example.data.repository.CloudConsentStatus(hasConsent = false) },
            onConsentVerifiedAndSync = { _, _ -> },
            onSilentRollbackSignOut = {},
            onUserCancelledPicker = { cancelCalls++ }
        )
        assertEquals(com.example.ui.viewmodel.ColdStartSilentAuthResult.STAY_GUEST, noCredRes)
        assertEquals(0, cancelCalls)

        val cancelledRes = com.example.ui.viewmodel.executeColdStartSilentAutoSignIn(
            attemptSilentSignIn = { SilentSignInOutcome.CancelledOrSkipped },
            checkCloudConsent = { com.example.data.repository.CloudConsentStatus(hasConsent = false) },
            onConsentVerifiedAndSync = { _, _ -> },
            onSilentRollbackSignOut = {},
            onUserCancelledPicker = { cancelCalls++ }
        )
        assertEquals(com.example.ui.viewmodel.ColdStartSilentAuthResult.STAY_GUEST, cancelledRes)
        assertEquals(1, cancelCalls)
    }

    @Test
    fun step3_shouldAttemptColdStartSilentSignIn_enforcesAllGuards_andResetsOnReinstall() {
        // Fresh/reinstall online guest: eligible
        assertTrue(
            com.example.ui.viewmodel.shouldAttemptColdStartSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = AuthPreferenceStore.isAutoSignInSuppressed(context),
                isOnline = true,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                hasAttemptedThisSession = false
            )
        )

        // Offline on cold start: skip without suppressing future online launch
        assertFalse(
            com.example.ui.viewmodel.shouldAttemptColdStartSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = false,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                hasAttemptedThisSession = false
            )
        )

        // Already signed in, stealth locked, or already attempted in session: skip
        assertFalse(
            com.example.ui.viewmodel.shouldAttemptColdStartSilentSignIn(
                isAlreadySignedIn = true,
                isAutoSignInSuppressed = false,
                isOnline = true,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                hasAttemptedThisSession = false
            )
        )
        assertFalse(
            com.example.ui.viewmodel.shouldAttemptColdStartSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                isStealthCoverActive = true,
                isRecoveryVerifyInProgress = false,
                hasAttemptedThisSession = false
            )
        )
        assertFalse(
            com.example.ui.viewmodel.shouldAttemptColdStartSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                hasAttemptedThisSession = true
            )
        )
    }

    @Test
    fun step3_signOutAndDeleteAll_suppressAutoSignIn_untilManualSignInOrReinstall() = runBlocking {
        // Explicit sign-out sets suppression flag before clearing session
        val (signedOut, _) = com.example.ui.viewmodel.executeGuardedSignOutLocalized(
            offlineMsg = "offline",
            connectionLostMsg = "lost",
            successMsg = "done",
            failedMsgBuilder = { it },
            isOnline = { true },
            performAuthSignOut = {
                AuthPreferenceStore.setAutoSignInSuppressed(context, suppressed = true, commitSync = true)
            },
            clearLocalData = { true }
        )
        assertTrue(signedOut)
        assertTrue(AuthPreferenceStore.isAutoSignInSuppressed(context))
        assertFalse(
            com.example.ui.viewmodel.shouldAttemptColdStartSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = AuthPreferenceStore.isAutoSignInSuppressed(context),
                isOnline = true,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                hasAttemptedThisSession = false
            )
        )

        // Manual sign-in clears suppression
        AuthPreferenceStore.setAutoSignInSuppressed(context, suppressed = false, commitSync = true)
        assertFalse(AuthPreferenceStore.isAutoSignInSuppressed(context))

        // Delete All Data in cloud mode also sets suppression
        val deleted = com.example.ui.viewmodel.executeGuardedDeleteAllData(
            isCloudSignedIn = true,
            isStrictlyOnline = { true },
            deleteAllUserData = { true },
            performAuthSignOut = {
                AuthPreferenceStore.setAutoSignInSuppressed(context, suppressed = true, commitSync = true)
            }
        )
        assertTrue(deleted)
        assertTrue(AuthPreferenceStore.isAutoSignInSuppressed(context))

        // Reinstall wipes non-backed-up prefs -> Silent Auto Sign-In is eligible again
        AuthPreferenceStore.clearAll(context, commitSync = true)
        assertTrue(
            com.example.ui.viewmodel.shouldAttemptColdStartSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = AuthPreferenceStore.isAutoSignInSuppressed(context),
                isOnline = true,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                hasAttemptedThisSession = false
            )
        )
    }

    @Test
    fun step3_coldStartSilentSignIn_handlesGuestStayAndConsentRollbackSafely() = runBlocking {
        var consentChecked = false
        var rolledBack = false

        val guestResult = com.example.ui.viewmodel.executeColdStartSilentAutoSignIn(
            attemptSilentSignIn = { SilentSignInOutcome.NoCredential },
            checkCloudConsent = {
                consentChecked = true
                com.example.data.repository.CloudConsentStatus(hasConsent = false)
            },
            onConsentVerifiedAndSync = { _, _ -> },
            onSilentRollbackSignOut = { rolledBack = true }
        )
        assertEquals(com.example.ui.viewmodel.ColdStartSilentAuthResult.STAY_GUEST, guestResult)
        assertFalse(consentChecked)
        assertFalse(rolledBack)

        var syncedUser: String? = null
        val consentedResult = com.example.ui.viewmodel.handleSilentSignedInUser(
            user = "uid-returning-user",
            checkCloudConsent = {
                com.example.data.repository.CloudConsentStatus(hasConsent = true, consentTimestamp = 123456L)
            },
            onConsentVerifiedAndSync = { u, _ -> syncedUser = u },
            onSilentRollbackSignOut = { rolledBack = true }
        )
        assertEquals(com.example.ui.viewmodel.ColdStartSilentAuthResult.SIGNED_IN_AND_SYNCED, consentedResult)
        assertEquals("uid-returning-user", syncedUser)
        assertFalse(rolledBack)

        syncedUser = null
        val noConsentResult = com.example.ui.viewmodel.handleSilentSignedInUser(
            user = "uid-unconsented-user",
            checkCloudConsent = {
                com.example.data.repository.CloudConsentStatus(hasConsent = false)
            },
            onConsentVerifiedAndSync = { u, _ -> syncedUser = u },
            onSilentRollbackSignOut = { rolledBack = true }
        )
        assertEquals(com.example.ui.viewmodel.ColdStartSilentAuthResult.ROLLED_BACK_NO_CONSENT, noConsentResult)
        assertNull(syncedUser)
        assertTrue(rolledBack)
    }

    @Test
    fun phase2_handleSilentSignedInUser_preservesSessionOnNetworkError_andPromptsOnMissingConsent() = runBlocking {
        var rolledBack = false
        var consentPromptUser: String? = null
        var synced = false

        val offlineResult = com.example.ui.viewmodel.handleSilentSignedInUser(
            user = "uid-slow-net",
            checkCloudConsent = {
                com.example.data.repository.CloudConsentStatus(
                    hasConsent = false,
                    errorCategory = com.example.util.SyncFailureCategory.NETWORK_OR_TIMEOUT,
                    errorMessage = "Timed out"
                )
            },
            onConsentVerifiedAndSync = { _, _ -> synced = true },
            onSilentRollbackSignOut = { rolledBack = true },
            onNeedsPrivacyConsent = { u -> consentPromptUser = u }
        )
        assertEquals(com.example.ui.viewmodel.ColdStartSilentAuthResult.SIGNED_IN_DEFERRED_OFFLINE, offlineResult)
        assertFalse(rolledBack)
        assertFalse(synced)
        assertNull(consentPromptUser)

        val needsConsentResult = com.example.ui.viewmodel.handleSilentSignedInUser(
            user = "uid-second-gmail-no-consent",
            checkCloudConsent = {
                com.example.data.repository.CloudConsentStatus(
                    hasConsent = false,
                    errorCategory = com.example.util.SyncFailureCategory.NONE
                )
            },
            onConsentVerifiedAndSync = { _, _ -> synced = true },
            onSilentRollbackSignOut = { rolledBack = true },
            onNeedsPrivacyConsent = { u -> consentPromptUser = u }
        )
        assertEquals(com.example.ui.viewmodel.ColdStartSilentAuthResult.NEEDS_PRIVACY_CONSENT, needsConsentResult)
        assertFalse(rolledBack)
        assertFalse(synced)
        assertEquals("uid-second-gmail-no-consent", consentPromptUser)
    }

    @Test
    fun step4_startupPopupPolicy_waitsUntilSilentAuthAndCloudRestoreReady() {
        val baseState = StartupPopupGateState(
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
            isCloudRestoreReady = true
        )

        // While silent sign-in or cloud restore is pending (isCloudRestoreReady == false), never flash Salary Guide
        assertEquals(
            StartupPopupAction.NONE,
            SalaryOnboardingPolicy.evaluateStartupPopupAction(
                baseState.copy(isCloudRestoreReady = false)
            )
        )

        // While cold-start app gate is still waiting (isAppReady == false), never show startup popups
        assertEquals(
            StartupPopupAction.NONE,
            SalaryOnboardingPolicy.evaluateStartupPopupAction(
                baseState.copy(isAppReady = false)
            )
        )

        // Fresh guest user after silent check completes with no salary configured -> show salary guide once
        assertEquals(
            StartupPopupAction.SHOW_SALARY_GUIDE,
            SalaryOnboardingPolicy.evaluateStartupPopupAction(baseState)
        )

        // Returning reinstalled user after silent sign-in & cloud restore with salary configured -> check missing OT
        assertEquals(
            StartupPopupAction.CHECK_MISSING_OT,
            SalaryOnboardingPolicy.evaluateStartupPopupAction(
                baseState.copy(isSalaryConfigured = true)
            )
        )
    }

    @Test
    fun phase4_startupGate_neverUnlocksBehindSilentAuthPicker_orTriggersNotificationEarly() {
        // While Google account chooser is open (isSilentAuthInFlight = true), gate MUST stay locked
        assertFalse(
            SalaryOnboardingPolicy.shouldUnlockStartupAppGate(
                isInitialSyncComplete = true,
                isSilentAuthCheckComplete = true,
                isSilentAuthInFlight = true,
                isAuthLoading = false
            )
        )
        // Fallback 2-second timer MUST NOT forcibly unlock behind an active picker or ongoing cloud sync
        assertFalse(
            SalaryOnboardingPolicy.shouldAllowFallbackStartupUnlock(
                isAppReady = false,
                isSilentAuthInFlight = true,
                isAuthLoading = false,
                hasPendingConsentUser = false,
                hasSignedInUser = false,
                isInitialSyncComplete = false
            )
        )
        assertFalse(
            SalaryOnboardingPolicy.shouldAllowFallbackStartupUnlock(
                isAppReady = false,
                isSilentAuthInFlight = false,
                isAuthLoading = false,
                hasPendingConsentUser = false,
                hasSignedInUser = true,
                isInitialSyncComplete = false
            )
        )
        // Once picker completes/cancels and sync settles -> immediately unlocks
        assertTrue(
            SalaryOnboardingPolicy.shouldUnlockStartupAppGate(
                isInitialSyncComplete = true,
                isSilentAuthCheckComplete = true,
                isSilentAuthInFlight = false,
                isAuthLoading = false
            )
        )

        // Notification permission NEVER fires while gate closed, auth busy, stealth locked, or blocker dialog open
        assertFalse(
            SalaryOnboardingPolicy.shouldRequestNotificationPermission(
                isAppReady = false,
                isInitialUpdateCheckSettled = true,
                isCloudRestoreReady = true,
                isCoverActive = false,
                isAuthBusy = false,
                hasBlockingDialogOrSheet = false,
                hasRequestedThisSession = false
            )
        )
        assertFalse(
            SalaryOnboardingPolicy.shouldRequestNotificationPermission(
                isAppReady = true,
                isInitialUpdateCheckSettled = true,
                isCloudRestoreReady = true,
                isCoverActive = false,
                isAuthBusy = true,
                hasBlockingDialogOrSheet = false,
                hasRequestedThisSession = false
            )
        )
        assertFalse(
            SalaryOnboardingPolicy.shouldRequestNotificationPermission(
                isAppReady = true,
                isInitialUpdateCheckSettled = true,
                isCloudRestoreReady = true,
                isCoverActive = false,
                isAuthBusy = false,
                hasBlockingDialogOrSheet = true,
                hasRequestedThisSession = false
            )
        )
        // Fires ONLY once all gates, auth, cover, and dialogs are clear
        assertTrue(
            SalaryOnboardingPolicy.shouldRequestNotificationPermission(
                isAppReady = true,
                isInitialUpdateCheckSettled = true,
                isCloudRestoreReady = true,
                isCoverActive = false,
                isAuthBusy = false,
                hasBlockingDialogOrSheet = false,
                hasRequestedThisSession = false
            )
        )
    }

    @Test
    fun step4_proguardRules_retainCredentialManagerAndGoogleIdKeepRules() {
        val proguardFile = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro")
        ).firstOrNull { it.exists() }
        requireNotNull(proguardFile) { "Expected app/proguard-rules.pro to exist in workspace" }

        val rulesText = proguardFile.readText()
        assertTrue(rulesText.contains("-keep class androidx.credentials.CredentialManager"))
        assertTrue(rulesText.contains("-keep class androidx.credentials.GetCredentialRequest"))
        assertTrue(rulesText.contains("-keep class androidx.credentials.exceptions.**"))
        assertTrue(rulesText.contains("-keep class androidx.credentials.playservices.**"))
        assertTrue(rulesText.contains("-keep class com.google.android.libraries.identity.googleid.**"))
    }

    @Test
    fun step2_d2dLastSyncedUid_andWatermarkPoisoningGuards() {
        // Persist and clear lastSyncedUid in AuthPreferenceStore
        assertEquals("", AuthPreferenceStore.getLastSyncedUid(context))
        AuthPreferenceStore.setLastSyncedUid(context, "uid_old_phone", commitSync = true)
        assertEquals("uid_old_phone", AuthPreferenceStore.getLastSyncedUid(context))

        // Cross-account switch after D2D: never seed watermark from old account's lastCloudSyncTime
        assertFalse(
            com.example.util.CloudSyncPolicy.shouldSeedLegacyUpgradeWatermark(
                hasInitialRestoreKeyRecorded = false,
                localLastCloudSyncTime = 1_760_000_000_000L,
                currentUid = "uid_new_account",
                lastSyncedUid = AuthPreferenceStore.getLastSyncedUid(context),
                requiresFullReconcile = false,
                isFreshAuthSessionFromD2dOrReinstall = false
            )
        )

        // Fresh D2D or reinstall session (even same UID): must run full reconcile instead of seeding
        assertFalse(
            com.example.util.CloudSyncPolicy.shouldSeedLegacyUpgradeWatermark(
                hasInitialRestoreKeyRecorded = false,
                localLastCloudSyncTime = 1_760_000_000_000L,
                currentUid = "uid_old_phone",
                lastSyncedUid = "uid_old_phone",
                requiresFullReconcile = false,
                isFreshAuthSessionFromD2dOrReinstall = true
            )
        )

        // Pending requiresFullReconcile flag: blocks seeding across offline restarts until sync completes
        assertFalse(
            com.example.util.CloudSyncPolicy.shouldSeedLegacyUpgradeWatermark(
                hasInitialRestoreKeyRecorded = false,
                localLastCloudSyncTime = 1_760_000_000_000L,
                currentUid = "uid_old_phone",
                lastSyncedUid = "uid_old_phone",
                requiresFullReconcile = true,
                isFreshAuthSessionFromD2dOrReinstall = false
            )
        )

        // Genuine same-device in-place upgrade keeps seeding optimization intact
        assertTrue(
            com.example.util.CloudSyncPolicy.shouldSeedLegacyUpgradeWatermark(
                hasInitialRestoreKeyRecorded = false,
                localLastCloudSyncTime = 1_760_000_000_000L,
                currentUid = "uid_old_phone",
                lastSyncedUid = "uid_old_phone",
                requiresFullReconcile = false,
                isFreshAuthSessionFromD2dOrReinstall = false
            )
        )

        // Sign-out clears lastSyncedUid cleanly
        AuthPreferenceStore.setLastSyncedUid(context, "", commitSync = true)
        assertEquals("", AuthPreferenceStore.getLastSyncedUid(context))
    }

    @Test
    fun phase3_crossAccountIsolation_requiresWipeOnlyOnUidMismatch() {
        // Never-signed-in guest logging into first account -> merge local guest records, do NOT isolate/wipe
        assertFalse(
            com.example.util.CloudSyncPolicy.isCrossAccountLocalDataIsolationRequired(
                lastSyncedUid = "",
                currentUid = "uid_first_login"
            )
        )
        // Same-account D2D / reinstall -> allow full reconcile, do NOT isolate/wipe
        assertFalse(
            com.example.util.CloudSyncPolicy.isCrossAccountLocalDataIsolationRequired(
                lastSyncedUid = "uid_same",
                currentUid = "uid_same"
            )
        )
        // D2D carried UID-A while user switched to UID-B -> MUST isolate UID-A data before syncing UID-B
        assertTrue(
            com.example.util.CloudSyncPolicy.isCrossAccountLocalDataIsolationRequired(
                lastSyncedUid = "uid_old_phone",
                currentUid = "uid_new_account"
            )
        )
    }

    @Test
    fun step3_reconnectSilentSignIn_triggersOnConnectivityReturn_andDefersWhileDialogOpen() {
        // Reconnect requests silent sign-in only for eligible guest who hasn't tried online this session
        assertTrue(
            com.example.ui.viewmodel.shouldRequestReconnectSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                isManualSignInActive = false,
                isSilentAutoSignInActive = false,
                hasAttemptedOnlineSilentAuthThisSession = false
            )
        )

        // Signed-out D2D user (suppressed = true) or already tried online -> blocked
        assertFalse(
            com.example.ui.viewmodel.shouldRequestReconnectSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = true,
                isOnline = true,
                isManualSignInActive = false,
                isSilentAutoSignInActive = false,
                hasAttemptedOnlineSilentAuthThisSession = false
            )
        )
        assertFalse(
            com.example.ui.viewmodel.shouldRequestReconnectSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                isManualSignInActive = false,
                isSilentAutoSignInActive = false,
                hasAttemptedOnlineSilentAuthThisSession = true
            )
        )

        // While user is typing/editing in an open dialog/sheet -> defer silent sign-in
        assertFalse(
            com.example.ui.viewmodel.shouldAttemptReconnectSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                isAnyDialogOrSheetOpen = true,
                hasAttemptedOnlineSilentAuthThisSession = false
            )
        )

        // Once dialog closes -> immediately eligible without losing entered data
        assertTrue(
            com.example.ui.viewmodel.shouldAttemptReconnectSilentSignIn(
                isAlreadySignedIn = false,
                isAutoSignInSuppressed = false,
                isOnline = true,
                isStealthCoverActive = false,
                isRecoveryVerifyInProgress = false,
                isAnyDialogOrSheetOpen = false,
                hasAttemptedOnlineSilentAuthThisSession = false
            )
        )
    }

    @Test
    fun releaseStep1_proguardRules_coverFullModeCredentialManagerIdentityAndViewModel() {
        val proguardFile = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro")
        ).firstOrNull { it.exists() }
        requireNotNull(proguardFile) { "Expected app/proguard-rules.pro to exist in workspace" }

        val rulesText = proguardFile.readText()
        val requiredFragments = listOf(
            "-keep class androidx.credentials.CredentialProvider { public *; }",
            "-keep class androidx.credentials.CredentialProviderFactory { *; }",
            "-keep class androidx.credentials.CredentialOption { *; }",
            "-keep class androidx.credentials.GetCustomCredentialOption { *; }",
            "-keep class androidx.credentials.GetCredentialResponse\$* { *; }",
            "-keep class androidx.credentials.internal.** { *; }",
            "-keep class androidx.credentials.exceptions.** { *; }",
            "-keep class androidx.credentials.playservices.** { *; }",
            "-keep class com.google.android.gms.auth.api.identity.** { *; }",
            "-keepclassmembers,allowobfuscation class * extends androidx.lifecycle.AndroidViewModel",
            "-keep class com.example.data.auth.SilentSignInOutcome { *; }",
            "-keep class com.example.data.auth.SilentSignInOutcome\$* { *; }",
            "-keep class com.example.OvertimeApp { <init>(); public *; }",
            "-keep class com.example.AppCheckInstaller { public *; }"
        )
        for (fragment in requiredFragments) {
            assertTrue("Missing ProGuard rule fragment: $fragment", rulesText.contains(fragment))
        }
    }

    @Test
    fun releaseStep2_keepXmlSafeMode_andNoUidInReconnectWarningLog() {
        val keepFile = listOf(
            File("src/main/res/raw/keep.xml"),
            File("app/src/main/res/raw/keep.xml")
        ).firstOrNull { it.exists() }
        requireNotNull(keepFile) { "Expected res/raw/keep.xml to exist in workspace" }

        val keepText = keepFile.readText()
        assertTrue(keepText.contains("""tools:shrinkMode="safe""""))
        val expectedTokens = listOf(
            "@drawable/ic_notification",
            "@mipmap/ic_launcher",
            "@mipmap/ic_launcher_round",
            "@xml/backup_rules",
            "@xml/data_extraction_rules",
            "@xml/file_paths",
            "@string/default_web_client_id",
            "@string/gcm_defaultSenderId",
            "@string/google_api_key",
            "@string/google_app_id",
            "@string/google_crash_reporting_api_key",
            "@string/google_storage_bucket",
            "@string/project_id"
        )
        for (token in expectedTokens) {
            assertTrue("Missing keep.xml resource token: $token", keepText.contains(token))
        }

        val vmFile = listOf(
            File("src/main/java/com/example/ui/viewmodel/OvertimeViewModel.kt"),
            File("app/src/main/java/com/example/ui/viewmodel/OvertimeViewModel.kt")
        ).firstOrNull { it.exists() }
        requireNotNull(vmFile) { "Expected OvertimeViewModel.kt to exist in workspace" }
        val vmText = vmFile.readText()
        assertFalse(
            "Reconnect sync Log.w must not log user.uid",
            vmText.contains("Reconnect sync error (\${user.uid})")
        )
        assertTrue(
            "Reconnect sync Log.w should log sanitized error",
            vmText.contains("Log.w(\"OvertimeViewModel\", \"Reconnect sync error: \${e.message}\")")
        )
    }
}
