package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.RewardedSheetUiState
import com.example.ui.components.RewardedUnlockSheetContent
import com.example.util.MaskRevealController
import com.example.util.MaskedCardKey
import com.example.util.RemoteAppConfigPolicy
import com.example.util.RemoteFlagsConfig
import com.example.util.RewardedAdGatePolicy
import com.example.util.RewardedOutcome
import com.example.util.RewardedRewardTracker
import com.example.util.RewardedUnlockPassStore
import com.example.util.UnlockPassClock
import com.example.util.UnlockPassPolicy
import com.example.util.UnlockPassSnapshot
import com.google.android.gms.ads.AdRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RewardedAdAndUnlockSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakeClock(
        var wallMs: Long,
        var elapsedMs: Long
    ) : UnlockPassClock {
        override fun wallTimeMs(): Long = wallMs
        override fun elapsedRealtimeMs(): Long = elapsedMs
    }

    @Test
    fun adUnitIdResolution_strictlySeparatesDebugTestAndProductionIds() {
        assertEquals(
            "ca-app-pub-3940256099942544/5224354917",
            RewardedAdGatePolicy.resolveAdUnitId(isDebug = true)
        )
        assertEquals(
            "ca-app-pub-9027708775227838/4222393879",
            RewardedAdGatePolicy.resolveAdUnitId(isDebug = false)
        )
    }

    @Test
    fun preloadAndRetryPolicy_respectsOfflineActivePassBackoffAndSingleRetry() {
        val now = 100_000L
        assertTrue(
            RewardedAdGatePolicy.shouldPreload(
                hasInternet = true,
                hasValidCache = false,
                isPreloadInFlight = false,
                isShowInFlight = false,
                hasActivePass = false,
                nowMs = now
            )
        )
        assertFalse(
            "Must not preload when offline",
            RewardedAdGatePolicy.shouldPreload(
                hasInternet = false,
                hasValidCache = false,
                isPreloadInFlight = false,
                isShowInFlight = false,
                hasActivePass = false,
                nowMs = now
            )
        )
        assertFalse(
            "Must not preload when 30m pass is already active",
            RewardedAdGatePolicy.shouldPreload(
                hasInternet = true,
                hasValidCache = false,
                isPreloadInFlight = false,
                isShowInFlight = false,
                hasActivePass = true,
                nowMs = now
            )
        )
        assertFalse(
            "Must respect 15s failure backoff",
            RewardedAdGatePolicy.shouldPreload(
                hasInternet = true,
                hasValidCache = false,
                isPreloadInFlight = false,
                isShowInFlight = false,
                hasActivePass = false,
                nowMs = now,
                lastPreloadFailedAtMs = now - 10_000L
            )
        )
        assertTrue(
            "Only retry transient error on first attempt",
            RewardedAdGatePolicy.shouldRetryTransientLoadError(AdRequest.ERROR_CODE_NO_FILL, 0)
        )
        assertFalse(
            "Never retry more than once",
            RewardedAdGatePolicy.shouldRetryTransientLoadError(AdRequest.ERROR_CODE_NO_FILL, 1)
        )
    }

    @Test
    fun rewardTracker_enforcesExactOnceRewardAndWaitForDismiss() {
        val tracker = RewardedRewardTracker()
        assertFalse(tracker.hasEarnedReward())
        assertEquals(RewardedOutcome.ClosedWithoutReward, tracker.resolveOnDismiss())

        assertTrue(tracker.onUserEarnedReward(amount = 1, type = "unlock_30m"))
        assertFalse("Second reward callback must be ignored", tracker.onUserEarnedReward(amount = 5, type = "dup"))

        val dismissed = tracker.resolveOnDismiss()
        assertTrue(dismissed is RewardedOutcome.RewardEarnedAndDismissed)
        assertEquals(1, (dismissed as RewardedOutcome.RewardEarnedAndDismissed).rewardAmount)
        assertEquals("unlock_30m", dismissed.rewardType)
    }

    @Test
    fun remoteFlagsPolicy_respectsKillSwitchRewardedFlagAndGracePeriod() {
        val installTime = 1_000_000L
        val afterGrace = installTime + 5L * 86_400_000L

        assertFalse(
            "Defaults to disabled",
            RemoteAppConfigPolicy.canShowRewardedAd(RemoteFlagsConfig(), installTime, afterGrace)
        )
        val enabled = RemoteFlagsConfig(adsEnabled = true, rewardedAdsEnabled = true, newUserAdGraceDays = 3)
        assertTrue(RemoteAppConfigPolicy.canShowRewardedAd(enabled, installTime, afterGrace))
        assertTrue(
            "Opt-in Rewarded remains allowed during Interstitial-only new-user grace period",
            RemoteAppConfigPolicy.canShowRewardedAd(enabled, installTime, installTime + 86_400_000L)
        )
        assertFalse(
            "Crisis kill switch must immediately disable rewarded gate",
            RemoteAppConfigPolicy.canShowRewardedAd(
                enabled.copy(adCrisisKillSwitch = true),
                installTime,
                afterGrace
            )
        )
    }

    @Test
    fun dualClockPassStore_blocksClockRollbackAndCorruptedDuration() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_rewarded_pass_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val clock = FakeClock(wallMs = 10_000_000L, elapsedMs = 500_000L)
        val store = RewardedUnlockPassStore(prefs = prefs, clock = clock)
        assertFalse(store.hasActivePass())

        store.grantPass(UnlockPassPolicy.MAX_PASS_DURATION_MS)
        assertEquals(UnlockPassPolicy.MAX_PASS_DURATION_MS, store.getRemainingMs())

        // Advance 10 minutes legitimately -> 20 minutes left
        clock.wallMs += 10L * 60_000L
        clock.elapsedMs += 10L * 60_000L
        assertEquals(20L * 60_000L, store.getRemainingMs())

        // Tamper wall clock backward by 5 minutes while monotonic clock stays ahead -> cleared!
        clock.wallMs -= 5L * 60_000L
        assertEquals(0L, store.getRemainingMs())
        assertFalse(store.hasActivePass())

        // Corrupted persisted duration > 30m -> cleared immediately
        val evalCorrupt = UnlockPassPolicy.evaluate(
            snapshot = UnlockPassSnapshot(
                grantWallMs = 10_000_000L,
                grantElapsedMs = 500_000L,
                durationMs = UnlockPassPolicy.MAX_PASS_DURATION_MS + 60_000L
            ),
            nowWallMs = 10_001_000L,
            nowElapsedMs = 501_000L
        )
        assertTrue(evalCorrupt is UnlockPassPolicy.Evaluation.Expired && evalCorrupt.shouldClear)

        // Reboot fallback (elapsedRealtime reset < grantElapsedMs) still respects wall clock
        val evalReboot = UnlockPassPolicy.evaluate(
            snapshot = UnlockPassSnapshot(
                grantWallMs = 10_000_000L,
                grantElapsedMs = 900_000L,
                durationMs = UnlockPassPolicy.MAX_PASS_DURATION_MS
            ),
            nowWallMs = 10_000_000L + 25L * 60_000L,
            nowElapsedMs = 12_000L
        )
        assertTrue(evalReboot is UnlockPassPolicy.Evaluation.Active)
        assertEquals(5L * 60_000L, (evalReboot as UnlockPassPolicy.Evaluation.Active).remainingMs)
    }

    @Test
    fun strictGateController_blocksFreePeekAndPreservesPassAcrossHideAll() = runTest {
        var remainingPass = 0L
        val unlockPrompts = mutableListOf<MaskedCardKey>()
        val controller = MaskRevealController(
            scope = backgroundScope,
            isStrictGateActive = true,
            activePassRemainingProvider = { remainingPass },
            onUnlockRequired = { unlockPrompts.add(it) }
        )

        // No pass -> eye tap does NOT reveal, triggers unlock prompt instead
        controller.onToggle(MaskedCardKey.EARNED_LEAVE)
        runCurrent()
        assertFalse(controller.isRevealed(MaskedCardKey.EARNED_LEAVE))
        assertEquals(listOf(MaskedCardKey.EARNED_LEAVE), unlockPrompts)

        // Grant 30m pass -> all 3 cards reveal without extra unlock prompts
        remainingPass = UnlockPassPolicy.MAX_PASS_DURATION_MS
        controller.syncPassRemaining(remainingPass)
        controller.onToggle(MaskedCardKey.PERSONAL_EXPENSE)
        runCurrent()
        assertTrue(controller.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        assertEquals(1, unlockPrompts.size)

        // ON_PAUSE hideAll() hides visible values immediately while preserving 30m pass
        controller.hideAll()
        runCurrent()
        assertFalse(controller.isRevealed(MaskedCardKey.PERSONAL_EXPENSE))
        assertTrue(controller.stateFor(MaskedCardKey.PERSONAL_EXPENSE).hasActivePass)
        assertTrue(controller.stateFor(MaskedCardKey.LEAVE_BALANCE).hasActivePass)

        // Re-tap after returning -> reveals instantly with zero ads
        controller.onToggle(MaskedCardKey.LEAVE_BALANCE)
        runCurrent()
        assertTrue(controller.isRevealed(MaskedCardKey.LEAVE_BALANCE))
        assertEquals(1, unlockPrompts.size)
        controller.release()
    }

    @Test
    fun unlockSheetWireframe_rendersReadyLoadingOfflineAndNoFillStatesCleanly() {
        var watchClicks = 0
        var dismissClicks = 0
        val uiState = androidx.compose.runtime.mutableStateOf<RewardedSheetUiState>(RewardedSheetUiState.Ready)

        composeTestRule.setContent {
            MaterialTheme {
                RewardedUnlockSheetContent(
                    uiState = uiState.value,
                    onWatchAdClick = { watchClicks++ },
                    onDismiss = { dismissClicks++ }
                )
            }
        }

        // Ready state matches exact wireframe copy
        composeTestRule.onNodeWithTag("rewarded_sheet_duration_pill").assertIsDisplayed()
        composeTestRule.onNodeWithText("30m").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlock Access").assertIsDisplayed()
        composeTestRule.onNodeWithText("30 minutes of access").assertIsDisplayed()
        composeTestRule.onNodeWithText("Leave Earned").assertIsDisplayed()
        composeTestRule.onNodeWithText("Leave Balance").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sent / Spent").assertIsDisplayed()
        composeTestRule.onNodeWithText("Watch Ad to Unlock").assertIsDisplayed()
        composeTestRule.onNodeWithText("Not now").assertIsDisplayed()
        composeTestRule.onNodeWithText("Access activates after ad completion.").assertIsDisplayed()

        composeTestRule.onNodeWithTag("rewarded_watch_ad_button").performClick()
        assertEquals(1, watchClicks)
        composeTestRule.onNodeWithTag("rewarded_not_now_button").performClick()
        assertEquals(1, dismissClicks)

        // Loading state disables CTA and prevents double-taps
        composeTestRule.runOnUiThread { uiState.value = RewardedSheetUiState.Loading }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Loading ad…").assertIsDisplayed()
        composeTestRule.onNodeWithTag("rewarded_watch_ad_button").assertIsNotEnabled()

        // Offline state switches to Retry + polite offline message
        composeTestRule.runOnUiThread { uiState.value = RewardedSheetUiState.Offline }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Retry").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connect to the internet to watch an ad.").assertIsDisplayed()

        // No-fill state switches to Retry + friendly unavailable message
        composeTestRule.runOnUiThread { uiState.value = RewardedSheetUiState.NoFillError() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Retry").assertIsDisplayed()
        composeTestRule.onNodeWithText("No ad available right now. Please try again shortly.").assertIsDisplayed()
    }
}
