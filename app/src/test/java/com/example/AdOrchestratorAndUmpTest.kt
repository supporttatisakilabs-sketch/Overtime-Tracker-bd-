package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.AdClock
import com.example.util.AdFormat
import com.example.util.AdOrchestrator
import com.example.util.AdOrchestratorPolicy
import com.example.util.AdOrchestratorSnapshot
import com.example.util.AdOrchestratorStore
import com.example.util.InterstitialGateResult
import com.example.util.RemoteFlagsConfig
import com.example.util.UmpConsentManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdOrchestratorAndUmpTest {

    private class MutableAdClock(
        var wall: Long,
        var elapsed: Long
    ) : AdClock {
        override fun wallTimeMs(): Long = wall
        override fun elapsedRealtimeMs(): Long = elapsed
    }

    @After
    fun tearDown() {
        AdOrchestrator.releaseFullScreenLock(AdFormat.INTERSTITIAL)
        AdOrchestrator.releaseFullScreenLock(AdFormat.REWARDED)
        UmpConsentManager.setStateForTest(canRequestAds = false, privacyOptionsRequired = false)
    }

    @Test
    fun internationalDefaults_andSafeRemoteClamping() {
        val defaults = RemoteFlagsConfig()
        assertEquals(3, defaults.newUserAdGraceDays)
        assertEquals(180, defaults.interstitialCooldownSec)
        assertEquals(4, defaults.maxInterstitialsPerDay)
        assertEquals(2, defaults.maxInterstitialsPerSession)
        assertEquals(0, defaults.coldStartWarmupSec)
        assertEquals(30, defaults.rewardedShieldMinutes)

        assertEquals(120_000L, AdOrchestratorPolicy.resolveEffectiveCooldownMs(0))
        assertEquals(120_000L, AdOrchestratorPolicy.resolveEffectiveCooldownMs(60))
        assertEquals(180_000L, AdOrchestratorPolicy.resolveEffectiveCooldownMs(180))
        assertEquals(3_600_000L, AdOrchestratorPolicy.resolveEffectiveCooldownMs(9_999))
        assertEquals(10, AdOrchestratorPolicy.resolveEffectiveDailyCap(99))
        assertEquals(0, AdOrchestratorPolicy.resolveEffectiveDailyCap(0))
        assertEquals(5, AdOrchestratorPolicy.resolveEffectiveSessionCap(99))
    }

    @Test
    fun interstitialGate_enforcesConsentGraceWarmupCooldownSessionAndDailyCaps() {
        val dayMs = 86_400_000L
        val installWall = 1_700_000_000_000L
        val nowWall = installWall + 5L * dayMs
        val nowElapsed = 600_000L
        val flags = RemoteFlagsConfig(adsEnabled = true, interstitialEnabled = true)
        val baseSnap = AdOrchestratorSnapshot(
            sessionStartWallMs = nowWall - 120_000L,
            sessionStartElapsedMs = nowElapsed - 120_000L
        )

        // 1. Consent blocked
        assertEquals(
            InterstitialGateResult.BlockedConsent,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = false,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = baseSnap,
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 2. Kill switch
        assertEquals(
            InterstitialGateResult.BlockedRemoteDisabled,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags.copy(adCrisisKillSwitch = true),
                firstInstallTimeMs = installWall,
                snapshot = baseSnap,
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 3. Cross-format mutex active
        assertEquals(
            InterstitialGateResult.BlockedAnotherFormatActive,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = baseSnap,
                activeFormat = AdFormat.REWARDED,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 4. 3-day new-user grace period
        assertEquals(
            InterstitialGateResult.BlockedNewUserGrace,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = nowWall - 2L * dayMs,
                snapshot = baseSnap,
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 5. Cold-start warmup when explicitly enabled via Remote Config (default is 0s)
        assertEquals(
            InterstitialGateResult.BlockedColdStartWarmup,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags.copy(coldStartWarmupSec = 90),
                firstInstallTimeMs = installWall,
                snapshot = AdOrchestratorSnapshot(
                    sessionStartWallMs = nowWall - 30_000L,
                    sessionStartElapsedMs = nowElapsed - 30_000L
                ),
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 5b. Default 0s warmup allows Interstitial immediately after cold start (1s, 5s, 10s)
        for (elapsedSinceStartMs in longArrayOf(1_000L, 5_000L, 10_000L)) {
            assertEquals(
                InterstitialGateResult.Allowed,
                AdOrchestratorPolicy.evaluateInterstitial(
                    canRequestAds = true,
                    flags = flags,
                    firstInstallTimeMs = installWall,
                    snapshot = AdOrchestratorSnapshot(
                        sessionStartWallMs = nowWall - elapsedSinceStartMs,
                        sessionStartElapsedMs = nowElapsed - elapsedSinceStartMs
                    ),
                    activeFormat = null,
                    nowWallMs = nowWall,
                    nowElapsedMs = nowElapsed
                )
            )
        }

        // 7. 180-second persistent global cooldown
        assertEquals(
            InterstitialGateResult.BlockedCooldown,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = baseSnap.copy(
                    lastFullScreenShownWallMs = nowWall - 90_000L,
                    lastFullScreenShownElapsedMs = nowElapsed - 90_000L
                ),
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 8. 2-per-session cap
        assertEquals(
            InterstitialGateResult.BlockedSessionCap,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = baseSnap.copy(sessionInterstitialCount = 2),
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 9. 4-per-day cap
        assertEquals(
            InterstitialGateResult.BlockedDailyCap,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = baseSnap.copy(
                    dailyKey = com.example.util.RemoteAppConfigPolicy.localDateKey(nowWall),
                    dailyInterstitialCount = 4
                ),
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )

        // 10. All gates clear -> Allowed
        assertEquals(
            InterstitialGateResult.Allowed,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = baseSnap.copy(
                    lastFullScreenShownWallMs = nowWall - 200_000L,
                    lastFullScreenShownElapsedMs = nowElapsed - 200_000L
                ),
                activeFormat = null,
                nowWallMs = nowWall,
                nowElapsedMs = nowElapsed
            )
        )
    }

    @Test
    fun persistentStore_survivesRebootAndResetsSessionAfterIdle() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("test_ad_orchestrator_reboot", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val clock = MutableAdClock(wall = 1_750_000_000_000L, elapsed = 500_000L)
        val store = AdOrchestratorStore(prefs, clock)
        store.onForeground()
        store.recordInterstitialShown()

        // Simulate phone reboot: elapsedRealtime resets to 10_000L while wall moves +60s
        clock.wall += 60_000L
        clock.elapsed = 10_000L
        val restartedStore = AdOrchestratorStore(prefs, clock)
        val snapAfterReboot = restartedStore.readSnapshot()
        assertEquals(1, snapAfterReboot.dailyInterstitialCount)
        assertEquals(1, snapAfterReboot.sessionInterstitialCount)
        assertFalse(
            "60s after reboot must still be blocked by 180s cooldown",
            AdOrchestratorPolicy.hasWindowElapsed(
                anchorWallMs = snapAfterReboot.lastFullScreenShownWallMs,
                anchorElapsedMs = snapAfterReboot.lastFullScreenShownElapsedMs,
                nowWallMs = clock.wall,
                nowElapsedMs = clock.elapsed,
                windowMs = 180_000L
            )
        )

        // Move past 180s cooldown
        clock.wall += 130_000L
        clock.elapsed += 130_000L
        assertTrue(
            "190s after reboot must clear 180s cooldown",
            AdOrchestratorPolicy.hasWindowElapsed(
                anchorWallMs = snapAfterReboot.lastFullScreenShownWallMs,
                anchorElapsedMs = snapAfterReboot.lastFullScreenShownElapsedMs,
                nowWallMs = clock.wall,
                nowElapsedMs = clock.elapsed,
                windowMs = 180_000L
            )
        )

        // Background for 31 minutes -> fresh session resets session count, preserves daily count
        restartedStore.onBackground()
        clock.wall += 31L * 60_000L
        clock.elapsed += 31L * 60_000L
        restartedStore.onForeground()
        val snapNewSession = restartedStore.readSnapshot()
        assertEquals(0, snapNewSession.sessionInterstitialCount)
        assertEquals(1, snapNewSession.dailyInterstitialCount)
    }

    @Test
    fun persistentStore_exponentialBackoffAndLegacyShieldCleanup() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("test_ad_orchestrator_backoff", Context.MODE_PRIVATE)
        prefs.edit()
            .clear()
            .putLong("shield_until_wall_ms", 1_750_001_800_000L)
            .putLong("shield_until_elapsed_ms", 1_900_000L)
            .commit()

        val clock = MutableAdClock(wall = 1_750_000_000_000L, elapsed = 100_000L)
        val store = AdOrchestratorStore(prefs, clock)

        // Legacy 30m shield keys are removed cleanly on upgrade
        assertTrue(prefs.contains("shield_until_wall_ms"))
        assertTrue(prefs.contains("shield_until_elapsed_ms"))
        store.clearLegacyShieldKeys()
        assertFalse(prefs.contains("shield_until_wall_ms"))
        assertFalse(prefs.contains("shield_until_elapsed_ms"))

        // Fail 1 -> 15s backoff
        store.recordLoadFailure(AdFormat.INTERSTITIAL)
        assertTrue(
            AdOrchestratorPolicy.isPreloadInBackoff(AdFormat.INTERSTITIAL, store.readSnapshot(), clock.wall, clock.elapsed)
        )
        assertEquals(15_000L, AdOrchestratorPolicy.computeBackoffMs(1))
        assertEquals(60_000L, AdOrchestratorPolicy.computeBackoffMs(2))
        assertEquals(300_000L, AdOrchestratorPolicy.computeBackoffMs(3))
        assertEquals(900_000L, AdOrchestratorPolicy.computeBackoffMs(4))
        assertEquals(900_000L, AdOrchestratorPolicy.computeBackoffMs(9))

        // Success clears backoff immediately
        store.recordLoadSuccess(AdFormat.INTERSTITIAL)
        assertFalse(
            AdOrchestratorPolicy.isPreloadInBackoff(AdFormat.INTERSTITIAL, store.readSnapshot(), clock.wall, clock.elapsed)
        )

        // Backward clock jump never locks forever
        val remSkew = AdOrchestratorPolicy.computeRemainingMs(
            expiresAtWallMs = clock.wall + 600_000L,
            expiresAtElapsedMs = 0L,
            nowWallMs = clock.wall - 86_400_000L,
            nowElapsedMs = 1_000L,
            maxBoundMs = 30L * 60_000L
        )
        assertEquals(0L, remSkew)
    }

    @Test
    fun dismissAnchoredCooldown_countsInterstitialOnceAndCountsFromClose() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("test_ad_orchestrator_dismiss_int", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val installWall = 1_700_000_000_000L
        val startWall = installWall + 5L * 86_400_000L
        val clock = MutableAdClock(wall = startWall, elapsed = 200_000L)
        val store = AdOrchestratorStore(prefs, clock)
        val flags = RemoteFlagsConfig(adsEnabled = true, interstitialEnabled = true)

        store.onForeground()
        // Advance past 90s cold-start warmup
        clock.wall += 100_000L
        clock.elapsed += 100_000L

        // Interstitial opens at T=0
        store.recordInterstitialShown()
        assertEquals(1, store.readSnapshot().dailyInterstitialCount)
        assertEquals(1, store.readSnapshot().sessionInterstitialCount)

        // Video plays for 25s, then closes at T=25s
        clock.wall += 25_000L
        clock.elapsed += 25_000L
        store.recordFullScreenDismissed()

        // Impression counts MUST NOT increment again on dismiss
        assertEquals(1, store.readSnapshot().dailyInterstitialCount)
        assertEquals(1, store.readSnapshot().sessionInterstitialCount)

        // 179s after close (204s after open): still blocked by cooldown
        clock.wall += 179_000L
        clock.elapsed += 179_000L
        assertEquals(
            InterstitialGateResult.BlockedCooldown,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = store.readSnapshot(),
                activeFormat = null,
                nowWallMs = clock.wall,
                nowElapsedMs = clock.elapsed
            )
        )

        // 180s after close: allowed
        clock.wall += 1_000L
        clock.elapsed += 1_000L
        assertEquals(
            InterstitialGateResult.Allowed,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = store.readSnapshot(),
                activeFormat = null,
                nowWallMs = clock.wall,
                nowElapsedMs = clock.elapsed
            )
        )
    }

    @Test
    fun rewardedAd_enforces3mInterstitialWaitFromCloseWithout30mShieldOrCountIncrement() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("test_ad_orchestrator_rewarded_decoupled", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val installWall = 1_700_000_000_000L
        val startWall = installWall + 5L * 86_400_000L
        val clock = MutableAdClock(wall = startWall, elapsed = 200_000L)
        val store = AdOrchestratorStore(prefs, clock)
        val flags = RemoteFlagsConfig(adsEnabled = true, interstitialEnabled = true)

        store.onForeground()
        clock.wall += 100_000L
        clock.elapsed += 100_000L

        // Simulate Rewarded load failure then show -> clears Rewarded backoff, leaves Interstitial counts at 0
        store.recordLoadFailure(AdFormat.REWARDED)
        assertTrue(AdOrchestratorPolicy.isPreloadInBackoff(AdFormat.REWARDED, store.readSnapshot(), clock.wall, clock.elapsed))
        store.recordRewardedShown()
        assertFalse(AdOrchestratorPolicy.isPreloadInBackoff(AdFormat.REWARDED, store.readSnapshot(), clock.wall, clock.elapsed))
        assertEquals(0, store.readSnapshot().dailyInterstitialCount)
        assertEquals(0, store.readSnapshot().sessionInterstitialCount)

        // Simulate 30s ad playback followed by dismiss (earned OR early close)
        clock.wall += 30_000L
        clock.elapsed += 30_000L
        store.recordFullScreenDismissed()

        // 179s after close: Interstitial blocked by 3m cooldown
        clock.wall += 179_000L
        clock.elapsed += 179_000L
        assertEquals(
            InterstitialGateResult.BlockedCooldown,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = store.readSnapshot(),
                activeFormat = null,
                nowWallMs = clock.wall,
                nowElapsedMs = clock.elapsed
            )
        )

        // 180s after close: Interstitial allowed immediately (NO 30-minute shield!)
        clock.wall += 1_000L
        clock.elapsed += 1_000L
        assertEquals(
            InterstitialGateResult.Allowed,
            AdOrchestratorPolicy.evaluateInterstitial(
                canRequestAds = true,
                flags = flags,
                firstInstallTimeMs = installWall,
                snapshot = store.readSnapshot(),
                activeFormat = null,
                nowWallMs = clock.wall,
                nowElapsedMs = clock.elapsed
            )
        )
    }

    @Test
    fun crossFormatMutex_preventsOverlappingFullScreenAds() {
        assertNull(AdOrchestrator.currentActiveFormat())
        assertTrue(AdOrchestrator.tryAcquireFullScreenLock(AdFormat.REWARDED))
        assertTrue(AdOrchestrator.isFullScreenAdShowing.value)
        assertFalse(AdOrchestrator.tryAcquireFullScreenLock(AdFormat.INTERSTITIAL))
        // Interstitial cannot release Rewarded lock
        AdOrchestrator.releaseFullScreenLock(AdFormat.INTERSTITIAL)
        assertEquals(AdFormat.REWARDED, AdOrchestrator.currentActiveFormat())
        // Rewarded releases cleanly
        AdOrchestrator.releaseFullScreenLock(AdFormat.REWARDED)
        assertNull(AdOrchestrator.currentActiveFormat())
        assertFalse(AdOrchestrator.isFullScreenAdShowing.value)
    }
}
