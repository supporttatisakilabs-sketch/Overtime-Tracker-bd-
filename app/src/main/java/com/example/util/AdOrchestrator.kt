package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

enum class AdFormat {
    INTERSTITIAL,
    REWARDED
}

interface AdClock {
    fun wallTimeMs(): Long
    fun elapsedRealtimeMs(): Long
}

object SystemAdClock : AdClock {
    override fun wallTimeMs(): Long = System.currentTimeMillis()
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}

data class AdOrchestratorSnapshot(
    val lastFullScreenShownWallMs: Long = 0L,
    val lastFullScreenShownElapsedMs: Long = 0L,
    val sessionStartWallMs: Long = 0L,
    val sessionStartElapsedMs: Long = 0L,
    val sessionInterstitialCount: Int = 0,
    val lastBackgroundWallMs: Long = 0L,
    val lastBackgroundElapsedMs: Long = 0L,
    val dailyKey: String = "",
    val dailyInterstitialCount: Int = 0,
    val rewardedShieldUntilWallMs: Long = 0L,
    val rewardedShieldUntilElapsedMs: Long = 0L,
    val interstitialFailCount: Int = 0,
    val interstitialNextRetryWallMs: Long = 0L,
    val interstitialNextRetryElapsedMs: Long = 0L,
    val rewardedFailCount: Int = 0,
    val rewardedNextRetryWallMs: Long = 0L,
    val rewardedNextRetryElapsedMs: Long = 0L
)

sealed class InterstitialGateResult {
    data object Allowed : InterstitialGateResult()
    data object BlockedConsent : InterstitialGateResult()
    data object BlockedRemoteDisabled : InterstitialGateResult()
    data object BlockedNewUserGrace : InterstitialGateResult()
    data object BlockedColdStartWarmup : InterstitialGateResult()
    data object BlockedRewardedShield : InterstitialGateResult()
    data object BlockedCooldown : InterstitialGateResult()
    data object BlockedSessionCap : InterstitialGateResult()
    data object BlockedDailyCap : InterstitialGateResult()
    data object BlockedAnotherFormatActive : InterstitialGateResult()
}

/**
 * Pure, testable international-standard AdMob pacing & policy engine (Balanced Revenue & Clean UX).
 *
 * Replaces legacy fragmented 60s / 6-per-day RAM-only timers with:
 * - 3-day new-user grace for Interstitials (Banner + opt-in Rewarded stay allowed).
 * - 90-second cold-start session warmup before any Interstitial.
 * - 180-second (3 min) global full-screen cooldown persisted across close/reboot (hard floor >= 120s).
 * - Max 2 Interstitials per session (30-min idle resets session) and max 4 per day (remote clamp 0..10).
 * - 30-minute Rewarded -> Interstitial shield after a completed Rewarded ad.
 * - Persistent exponential preload backoff: 15s -> 60s -> 5m -> 15m.
 */
object AdOrchestratorPolicy {
    const val PREFS_NAME = "ad_orchestrator_prefs"

    const val DEFAULT_NEW_USER_GRACE_DAYS = 3
    const val DEFAULT_COOLDOWN_SEC = 180
    const val MIN_REMOTE_COOLDOWN_SEC = 120
    const val MAX_REMOTE_COOLDOWN_SEC = 3_600

    const val DEFAULT_MAX_INTERSTITIALS_PER_DAY = 4
    const val MAX_REMOTE_INTERSTITIALS_PER_DAY = 10

    const val DEFAULT_MAX_INTERSTITIALS_PER_SESSION = 2
    const val MAX_REMOTE_INTERSTITIALS_PER_SESSION = 5

    const val DEFAULT_COLD_START_WARMUP_SEC = 90
    const val MAX_COLD_START_WARMUP_SEC = 600

    const val DEFAULT_REWARDED_SHIELD_MINUTES = 30
    const val MAX_REWARDED_SHIELD_MINUTES = 180

    const val SESSION_IDLE_RESET_MS = 30L * 60L * 1000L
    const val CLOCK_SKEW_TOLERANCE_MS = 120_000L

    val PRELOAD_BACKOFF_SCHEDULE_MS = longArrayOf(
        15_000L,
        60_000L,
        5L * 60_000L,
        15L * 60_000L
    )

    fun resolveEffectiveCooldownMs(remoteCooldownSec: Int): Long {
        val safeSec = remoteCooldownSec.coerceIn(MIN_REMOTE_COOLDOWN_SEC, MAX_REMOTE_COOLDOWN_SEC)
        return safeSec * 1_000L
    }

    fun resolveEffectiveDailyCap(remoteMaxPerDay: Int): Int {
        return remoteMaxPerDay.coerceIn(0, MAX_REMOTE_INTERSTITIALS_PER_DAY)
    }

    fun resolveEffectiveSessionCap(remoteMaxPerSession: Int): Int {
        return remoteMaxPerSession.coerceIn(0, MAX_REMOTE_INTERSTITIALS_PER_SESSION)
    }

    fun resolveColdStartWarmupMs(remoteWarmupSec: Int): Long {
        return remoteWarmupSec.coerceIn(0, MAX_COLD_START_WARMUP_SEC) * 1_000L
    }

    fun resolveRewardedShieldMs(remoteShieldMinutes: Int): Long {
        return remoteShieldMinutes.coerceIn(0, MAX_REWARDED_SHIELD_MINUTES) * 60_000L
    }

    fun computeBackoffMs(consecutiveFailures: Int): Long {
        if (consecutiveFailures <= 0) return 0L
        val idx = (consecutiveFailures - 1).coerceIn(0, PRELOAD_BACKOFF_SCHEDULE_MS.lastIndex)
        return PRELOAD_BACKOFF_SCHEDULE_MS[idx]
    }

    /**
     * Dual-clock remaining duration calculator resilient to process death, reboot, and clock tampering.
     * - Same boot session (`nowElapsedMs >= anchorElapsedMs`): uses tamper-proof monotonic `elapsedRealtime`.
     * - After reboot (`nowElapsedMs < anchorElapsedMs`): falls back safely to bounded wall-clock difference.
     * - Any suspicious forward jump or negative skew gracefully returns `0L` (never locks forever).
     */
    fun computeRemainingMs(
        expiresAtWallMs: Long,
        expiresAtElapsedMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long,
        maxBoundMs: Long
    ): Long {
        if (maxBoundMs <= 0L) return 0L
        val sameBoot = expiresAtElapsedMs > 0L && nowElapsedMs >= 0L && nowElapsedMs <= expiresAtElapsedMs + maxBoundMs
        val elapsedRem = if (sameBoot && nowElapsedMs >= (expiresAtElapsedMs - maxBoundMs - CLOCK_SKEW_TOLERANCE_MS)) {
            expiresAtElapsedMs - nowElapsedMs
        } else {
            null
        }
        if (elapsedRem != null) {
            return if (elapsedRem in 1L..maxBoundMs) elapsedRem else 0L
        }
        if (expiresAtWallMs <= 0L) return 0L
        val wallRem = expiresAtWallMs - nowWallMs
        return if (wallRem in 1L..(maxBoundMs + CLOCK_SKEW_TOLERANCE_MS)) {
            wallRem.coerceAtMost(maxBoundMs)
        } else {
            0L
        }
    }

    /**
     * Dual-clock elapsed check for cooldown/warmup windows since an anchor event.
     * Returns true if the anchor is invalid, older than `windowMs`, or skewed beyond bounds.
     */
    fun hasWindowElapsed(
        anchorWallMs: Long,
        anchorElapsedMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long,
        windowMs: Long
    ): Boolean {
        if (windowMs <= 0L) return true
        if (anchorWallMs <= 0L && anchorElapsedMs <= 0L) return true

        val sameBoot = anchorElapsedMs > 0L && nowElapsedMs >= anchorElapsedMs
        val elapsed = if (sameBoot) {
            nowElapsedMs - anchorElapsedMs
        } else {
            nowWallMs - anchorWallMs
        }
        if (elapsed < 0L) {
            // Device clock moved backward across reboot: do not stall indefinitely
            return true
        }
        return elapsed >= windowMs
    }

    fun shouldStartNewSession(
        snapshot: AdOrchestratorSnapshot,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Boolean {
        if (snapshot.sessionStartWallMs <= 0L && snapshot.sessionStartElapsedMs <= 0L) return true
        if (snapshot.lastBackgroundWallMs <= 0L && snapshot.lastBackgroundElapsedMs <= 0L) return false
        return hasWindowElapsed(
            anchorWallMs = snapshot.lastBackgroundWallMs,
            anchorElapsedMs = snapshot.lastBackgroundElapsedMs,
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
            windowMs = SESSION_IDLE_RESET_MS
        )
    }

    fun effectiveDailyCount(snapshot: AdOrchestratorSnapshot, nowWallMs: Long): Int {
        val today = RemoteAppConfigPolicy.localDateKey(nowWallMs)
        return if (snapshot.dailyKey == today) snapshot.dailyInterstitialCount.coerceAtLeast(0) else 0
    }

    fun isPreloadInBackoff(
        format: AdFormat,
        snapshot: AdOrchestratorSnapshot,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Boolean {
        val maxBackoff = PRELOAD_BACKOFF_SCHEDULE_MS.last()
        val (wallTarget, elapsedTarget) = when (format) {
            AdFormat.INTERSTITIAL -> snapshot.interstitialNextRetryWallMs to snapshot.interstitialNextRetryElapsedMs
            AdFormat.REWARDED -> snapshot.rewardedNextRetryWallMs to snapshot.rewardedNextRetryElapsedMs
        }
        return computeRemainingMs(
            expiresAtWallMs = wallTarget,
            expiresAtElapsedMs = elapsedTarget,
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
            maxBoundMs = maxBackoff
        ) > 0L
    }

    fun evaluateInterstitial(
        canRequestAds: Boolean,
        flags: RemoteFlagsConfig,
        firstInstallTimeMs: Long,
        snapshot: AdOrchestratorSnapshot,
        activeFormat: AdFormat?,
        nowWallMs: Long,
        nowElapsedMs: Long,
        ignoreWarmup: Boolean = false
    ): InterstitialGateResult {
        if (!canRequestAds) return InterstitialGateResult.BlockedConsent
        if (flags.adCrisisKillSwitch || !flags.adsEnabled || !flags.interstitialEnabled) {
            return InterstitialGateResult.BlockedRemoteDisabled
        }
        val dailyCap = resolveEffectiveDailyCap(flags.maxInterstitialsPerDay)
        val sessionCap = resolveEffectiveSessionCap(flags.maxInterstitialsPerSession)
        if (dailyCap <= 0 || sessionCap <= 0) {
            return InterstitialGateResult.BlockedRemoteDisabled
        }
        if (activeFormat != null && activeFormat != AdFormat.INTERSTITIAL) {
            return InterstitialGateResult.BlockedAnotherFormatActive
        }
        if (RemoteAppConfigPolicy.isInNewUserAdGracePeriod(
                firstInstallTimeMs = firstInstallTimeMs,
                nowMs = nowWallMs,
                graceDays = flags.newUserAdGraceDays
            )
        ) {
            return InterstitialGateResult.BlockedNewUserGrace
        }
        val shieldBoundMs = resolveRewardedShieldMs(flags.rewardedShieldMinutes).coerceAtLeast(
            DEFAULT_REWARDED_SHIELD_MINUTES * 60_000L
        )
        val shieldRemainingMs = computeRemainingMs(
            expiresAtWallMs = snapshot.rewardedShieldUntilWallMs,
            expiresAtElapsedMs = snapshot.rewardedShieldUntilElapsedMs,
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
            maxBoundMs = shieldBoundMs
        )
        if (shieldRemainingMs > 0L) {
            return InterstitialGateResult.BlockedRewardedShield
        }
        val dailyCount = effectiveDailyCount(snapshot, nowWallMs)
        if (dailyCount >= dailyCap) {
            return InterstitialGateResult.BlockedDailyCap
        }
        if (snapshot.sessionInterstitialCount >= sessionCap) {
            return InterstitialGateResult.BlockedSessionCap
        }
        if (!ignoreWarmup) {
            val warmupMs = resolveColdStartWarmupMs(flags.coldStartWarmupSec)
            if (warmupMs > 0L &&
                !hasWindowElapsed(
                    anchorWallMs = snapshot.sessionStartWallMs,
                    anchorElapsedMs = snapshot.sessionStartElapsedMs,
                    nowWallMs = nowWallMs,
                    nowElapsedMs = nowElapsedMs,
                    windowMs = warmupMs
                )
            ) {
                return InterstitialGateResult.BlockedColdStartWarmup
            }
        }
        val cooldownMs = resolveEffectiveCooldownMs(flags.interstitialCooldownSec)
        if (!hasWindowElapsed(
                anchorWallMs = snapshot.lastFullScreenShownWallMs,
                anchorElapsedMs = snapshot.lastFullScreenShownElapsedMs,
                nowWallMs = nowWallMs,
                nowElapsedMs = nowElapsedMs,
                windowMs = cooldownMs
            )
        ) {
            return InterstitialGateResult.BlockedCooldown
        }
        return InterstitialGateResult.Allowed
    }
}

/**
 * Persistent dual-clock store (strictly excluded from Android Cloud Backup & Device Transfer).
 */
class AdOrchestratorStore internal constructor(
    private val prefs: SharedPreferences,
    private val clock: AdClock = SystemAdClock
) {
    private val lock = Any()

    fun readSnapshot(): AdOrchestratorSnapshot = synchronized(lock) {
        AdOrchestratorSnapshot(
            lastFullScreenShownWallMs = prefs.getLong(KEY_LAST_FS_WALL, 0L),
            lastFullScreenShownElapsedMs = prefs.getLong(KEY_LAST_FS_ELAPSED, 0L),
            sessionStartWallMs = prefs.getLong(KEY_SESSION_START_WALL, 0L),
            sessionStartElapsedMs = prefs.getLong(KEY_SESSION_START_ELAPSED, 0L),
            sessionInterstitialCount = prefs.getInt(KEY_SESSION_INT_COUNT, 0).coerceAtLeast(0),
            lastBackgroundWallMs = prefs.getLong(KEY_LAST_BG_WALL, 0L),
            lastBackgroundElapsedMs = prefs.getLong(KEY_LAST_BG_ELAPSED, 0L),
            dailyKey = prefs.getString(KEY_DAILY_KEY, "").orEmpty(),
            dailyInterstitialCount = prefs.getInt(KEY_DAILY_INT_COUNT, 0).coerceAtLeast(0),
            rewardedShieldUntilWallMs = prefs.getLong(KEY_SHIELD_UNTIL_WALL, 0L),
            rewardedShieldUntilElapsedMs = prefs.getLong(KEY_SHIELD_UNTIL_ELAPSED, 0L),
            interstitialFailCount = prefs.getInt(KEY_INT_FAIL_COUNT, 0).coerceAtLeast(0),
            interstitialNextRetryWallMs = prefs.getLong(KEY_INT_NEXT_RETRY_WALL, 0L),
            interstitialNextRetryElapsedMs = prefs.getLong(KEY_INT_NEXT_RETRY_ELAPSED, 0L),
            rewardedFailCount = prefs.getInt(KEY_REW_FAIL_COUNT, 0).coerceAtLeast(0),
            rewardedNextRetryWallMs = prefs.getLong(KEY_REW_NEXT_RETRY_WALL, 0L),
            rewardedNextRetryElapsedMs = prefs.getLong(KEY_REW_NEXT_RETRY_ELAPSED, 0L)
        )
    }

    fun onForeground() = synchronized(lock) {
        val nowWall = clock.wallTimeMs()
        val nowElapsed = clock.elapsedRealtimeMs()
        val snap = readSnapshot()
        if (AdOrchestratorPolicy.shouldStartNewSession(snap, nowWall, nowElapsed)) {
            prefs.edit()
                .putLong(KEY_SESSION_START_WALL, nowWall)
                .putLong(KEY_SESSION_START_ELAPSED, nowElapsed)
                .putInt(KEY_SESSION_INT_COUNT, 0)
                .putLong(KEY_LAST_BG_WALL, 0L)
                .putLong(KEY_LAST_BG_ELAPSED, 0L)
                .apply()
        }
    }

    fun onBackground() = synchronized(lock) {
        prefs.edit()
            .putLong(KEY_LAST_BG_WALL, clock.wallTimeMs())
            .putLong(KEY_LAST_BG_ELAPSED, clock.elapsedRealtimeMs())
            .apply()
    }

    fun recordInterstitialShown() = synchronized(lock) {
        val nowWall = clock.wallTimeMs()
        val nowElapsed = clock.elapsedRealtimeMs()
        val snap = readSnapshot()
        val today = RemoteAppConfigPolicy.localDateKey(nowWall)
        val nextDaily = if (snap.dailyKey == today) snap.dailyInterstitialCount + 1 else 1
        val nextSession = snap.sessionInterstitialCount + 1
        prefs.edit()
            .putLong(KEY_LAST_FS_WALL, nowWall)
            .putLong(KEY_LAST_FS_ELAPSED, nowElapsed)
            .putString(KEY_DAILY_KEY, today)
            .putInt(KEY_DAILY_INT_COUNT, nextDaily)
            .putInt(KEY_SESSION_INT_COUNT, nextSession)
            .putInt(KEY_INT_FAIL_COUNT, 0)
            .putLong(KEY_INT_NEXT_RETRY_WALL, 0L)
            .putLong(KEY_INT_NEXT_RETRY_ELAPSED, 0L)
            .apply()
    }

    fun recordRewardedCompleted(shieldDurationMs: Long) = synchronized(lock) {
        val nowWall = clock.wallTimeMs()
        val nowElapsed = clock.elapsedRealtimeMs()
        val safeShield = shieldDurationMs.coerceIn(0L, AdOrchestratorPolicy.MAX_REWARDED_SHIELD_MINUTES * 60_000L)
        val editor = prefs.edit()
            .putLong(KEY_LAST_FS_WALL, nowWall)
            .putLong(KEY_LAST_FS_ELAPSED, nowElapsed)
            .putInt(KEY_REW_FAIL_COUNT, 0)
            .putLong(KEY_REW_NEXT_RETRY_WALL, 0L)
            .putLong(KEY_REW_NEXT_RETRY_ELAPSED, 0L)
        if (safeShield > 0L) {
            editor
                .putLong(KEY_SHIELD_UNTIL_WALL, nowWall + safeShield)
                .putLong(KEY_SHIELD_UNTIL_ELAPSED, nowElapsed + safeShield)
        }
        editor.apply()
    }

    fun syncShieldIfLonger(remainingPassMs: Long) = synchronized(lock) {
        if (remainingPassMs <= 0L) return@synchronized
        val nowWall = clock.wallTimeMs()
        val nowElapsed = clock.elapsedRealtimeMs()
        val snap = readSnapshot()
        val maxBound = AdOrchestratorPolicy.MAX_REWARDED_SHIELD_MINUTES * 60_000L
        val currentShield = AdOrchestratorPolicy.computeRemainingMs(
            expiresAtWallMs = snap.rewardedShieldUntilWallMs,
            expiresAtElapsedMs = snap.rewardedShieldUntilElapsedMs,
            nowWallMs = nowWall,
            nowElapsedMs = nowElapsed,
            maxBoundMs = maxBound
        )
        if (remainingPassMs > currentShield) {
            val safe = remainingPassMs.coerceAtMost(maxBound)
            prefs.edit()
                .putLong(KEY_SHIELD_UNTIL_WALL, nowWall + safe)
                .putLong(KEY_SHIELD_UNTIL_ELAPSED, nowElapsed + safe)
                .apply()
        }
    }

    fun recordLoadFailure(format: AdFormat) = synchronized(lock) {
        val nowWall = clock.wallTimeMs()
        val nowElapsed = clock.elapsedRealtimeMs()
        val snap = readSnapshot()
        val nextCount = when (format) {
            AdFormat.INTERSTITIAL -> (snap.interstitialFailCount + 1).coerceAtMost(10)
            AdFormat.REWARDED -> (snap.rewardedFailCount + 1).coerceAtMost(10)
        }
        val backoffMs = AdOrchestratorPolicy.computeBackoffMs(nextCount)
        val editor = prefs.edit()
        when (format) {
            AdFormat.INTERSTITIAL -> editor
                .putInt(KEY_INT_FAIL_COUNT, nextCount)
                .putLong(KEY_INT_NEXT_RETRY_WALL, nowWall + backoffMs)
                .putLong(KEY_INT_NEXT_RETRY_ELAPSED, nowElapsed + backoffMs)
            AdFormat.REWARDED -> editor
                .putInt(KEY_REW_FAIL_COUNT, nextCount)
                .putLong(KEY_REW_NEXT_RETRY_WALL, nowWall + backoffMs)
                .putLong(KEY_REW_NEXT_RETRY_ELAPSED, nowElapsed + backoffMs)
        }
        editor.apply()
    }

    fun recordLoadSuccess(format: AdFormat) = synchronized(lock) {
        val editor = prefs.edit()
        when (format) {
            AdFormat.INTERSTITIAL -> editor
                .putInt(KEY_INT_FAIL_COUNT, 0)
                .putLong(KEY_INT_NEXT_RETRY_WALL, 0L)
                .putLong(KEY_INT_NEXT_RETRY_ELAPSED, 0L)
            AdFormat.REWARDED -> editor
                .putInt(KEY_REW_FAIL_COUNT, 0)
                .putLong(KEY_REW_NEXT_RETRY_WALL, 0L)
                .putLong(KEY_REW_NEXT_RETRY_ELAPSED, 0L)
        }
        editor.apply()
    }

    companion object {
        private const val KEY_LAST_FS_WALL = "last_fs_wall_ms"
        private const val KEY_LAST_FS_ELAPSED = "last_fs_elapsed_ms"
        private const val KEY_SESSION_START_WALL = "session_start_wall_ms"
        private const val KEY_SESSION_START_ELAPSED = "session_start_elapsed_ms"
        private const val KEY_SESSION_INT_COUNT = "session_int_count"
        private const val KEY_LAST_BG_WALL = "last_bg_wall_ms"
        private const val KEY_LAST_BG_ELAPSED = "last_bg_elapsed_ms"
        private const val KEY_DAILY_KEY = "daily_key"
        private const val KEY_DAILY_INT_COUNT = "daily_int_count"
        private const val KEY_SHIELD_UNTIL_WALL = "shield_until_wall_ms"
        private const val KEY_SHIELD_UNTIL_ELAPSED = "shield_until_elapsed_ms"
        private const val KEY_INT_FAIL_COUNT = "int_fail_count"
        private const val KEY_INT_NEXT_RETRY_WALL = "int_next_retry_wall_ms"
        private const val KEY_INT_NEXT_RETRY_ELAPSED = "int_next_retry_elapsed_ms"
        private const val KEY_REW_FAIL_COUNT = "rew_fail_count"
        private const val KEY_REW_NEXT_RETRY_WALL = "rew_next_retry_wall_ms"
        private const val KEY_REW_NEXT_RETRY_ELAPSED = "rew_next_retry_elapsed_ms"
    }
}

/**
 * Single centralized coordinator governing Banner, Interstitial, and Rewarded lifecycle,
 * cross-format mutual exclusion, persistent cooldowns, exponential backoff, and UMP consent sync.
 */
object AdOrchestrator {
    private const val TAG = "AdOrchestrator"

    @Volatile
    private var storeRef: AdOrchestratorStore? = null

    private val activeFormat = AtomicReference<AdFormat?>(null)

    private val _isFullScreenAdShowing = MutableStateFlow(false)
    val isFullScreenAdShowing: StateFlow<Boolean> = _isFullScreenAdShowing.asStateFlow()

    private fun store(context: Context): AdOrchestratorStore {
        return storeRef ?: synchronized(this) {
            storeRef ?: AdOrchestratorStore(
                prefs = context.applicationContext.getSharedPreferences(
                    AdOrchestratorPolicy.PREFS_NAME,
                    Context.MODE_PRIVATE
                )
            ).also { storeRef = it }
        }
    }

    fun initialize(context: Context) {
        try {
            val s = store(context)
            s.onForeground()
            // Ensure active Rewarded unlock pass from prior session also enforces the Interstitial shield
            val passRemaining = RewardedUnlockPassStore.get(context).remainingMs.value
            if (passRemaining > 0L) {
                s.syncShieldIfLonger(passRemaining)
            }
        } catch (e: Exception) {
            Log.w(TAG, "AdOrchestrator initialize failed safely: ${e.message}")
        }
    }

    fun onAppForeground(context: Context) {
        try {
            store(context).onForeground()
        } catch (e: Exception) {
            Log.w(TAG, "onAppForeground failed safely: ${e.message}")
        }
    }

    fun onAppBackground(context: Context) {
        try {
            store(context).onBackground()
        } catch (e: Exception) {
            Log.w(TAG, "onAppBackground failed safely: ${e.message}")
        }
    }

    fun tryAcquireFullScreenLock(format: AdFormat): Boolean {
        val acquired = activeFormat.compareAndSet(null, format)
        if (acquired) {
            _isFullScreenAdShowing.value = true
        }
        return acquired
    }

    fun releaseFullScreenLock(format: AdFormat) {
        if (activeFormat.compareAndSet(format, null)) {
            _isFullScreenAdShowing.value = false
        } else if (activeFormat.get() == null) {
            _isFullScreenAdShowing.value = false
        }
    }

    fun currentActiveFormat(): AdFormat? = activeFormat.get()

    fun evaluateInterstitial(
        context: Context,
        nowWallMs: Long = SystemAdClock.wallTimeMs(),
        nowElapsedMs: Long = SystemAdClock.elapsedRealtimeMs(),
        ignoreWarmup: Boolean = false
    ): InterstitialGateResult {
        val appContext = context.applicationContext
        RemoteAppConfigManager.hydrate(appContext)
        return AdOrchestratorPolicy.evaluateInterstitial(
            canRequestAds = UmpConsentManager.canRequestAds.value,
            flags = RemoteAppConfigManager.remoteFlags.value,
            firstInstallTimeMs = RemoteAppConfigManager.getFirstInstallTimeMs(appContext),
            snapshot = store(appContext).readSnapshot(),
            activeFormat = activeFormat.get(),
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
            ignoreWarmup = ignoreWarmup
        )
    }

    fun canPreloadInterstitial(
        context: Context,
        nowWallMs: Long = SystemAdClock.wallTimeMs(),
        nowElapsedMs: Long = SystemAdClock.elapsedRealtimeMs()
    ): Boolean {
        val appContext = context.applicationContext
        if (!NetworkMonitor.hasAnyInternetConnection(appContext)) return false
        val gate = evaluateInterstitial(appContext, nowWallMs, nowElapsedMs, ignoreWarmup = true)
        if (gate != InterstitialGateResult.Allowed) return false
        return !AdOrchestratorPolicy.isPreloadInBackoff(
            format = AdFormat.INTERSTITIAL,
            snapshot = store(appContext).readSnapshot(),
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs
        )
    }

    fun canPreloadRewarded(
        context: Context,
        hasActivePass: Boolean,
        nowWallMs: Long = SystemAdClock.wallTimeMs(),
        nowElapsedMs: Long = SystemAdClock.elapsedRealtimeMs()
    ): Boolean {
        val appContext = context.applicationContext
        if (hasActivePass) return false
        if (!UmpConsentManager.canRequestAds.value) return false
        if (!NetworkMonitor.hasAnyInternetConnection(appContext)) return false
        if (!RemoteAppConfigManager.canShowRewardedAdNow(appContext, nowWallMs)) return false
        return !AdOrchestratorPolicy.isPreloadInBackoff(
            format = AdFormat.REWARDED,
            snapshot = store(appContext).readSnapshot(),
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs
        )
    }

    fun canShowRewarded(context: Context, nowWallMs: Long = SystemAdClock.wallTimeMs()): Boolean {
        val appContext = context.applicationContext
        if (!UmpConsentManager.canRequestAds.value) return false
        if (!RemoteAppConfigManager.canShowRewardedAdNow(appContext, nowWallMs)) return false
        val current = activeFormat.get()
        return current == null || current == AdFormat.REWARDED
    }

    fun recordInterstitialShown(context: Context) {
        try {
            store(context).recordInterstitialShown()
        } catch (e: Exception) {
            Log.w(TAG, "recordInterstitialShown failed safely: ${e.message}")
        }
    }

    fun recordRewardedCompleted(context: Context) {
        try {
            val flags = RemoteAppConfigManager.remoteFlags.value
            val shieldMs = AdOrchestratorPolicy.resolveRewardedShieldMs(flags.rewardedShieldMinutes)
            store(context).recordRewardedCompleted(shieldMs)
        } catch (e: Exception) {
            Log.w(TAG, "recordRewardedCompleted failed safely: ${e.message}")
        }
    }

    fun syncRewardedShield(context: Context, remainingPassMs: Long) {
        try {
            store(context).syncShieldIfLonger(remainingPassMs)
        } catch (e: Exception) {
            Log.w(TAG, "syncRewardedShield failed safely: ${e.message}")
        }
    }

    fun recordLoadFailure(context: Context, format: AdFormat) {
        try {
            store(context).recordLoadFailure(format)
        } catch (e: Exception) {
            Log.w(TAG, "recordLoadFailure failed safely: ${e.message}")
        }
    }

    fun recordLoadSuccess(context: Context, format: AdFormat) {
        try {
            store(context).recordLoadSuccess(format)
        } catch (e: Exception) {
            Log.w(TAG, "recordLoadSuccess failed safely: ${e.message}")
        }
    }

    fun getDailyInterstitialCount(context: Context, nowWallMs: Long = SystemAdClock.wallTimeMs()): Int {
        return try {
            AdOrchestratorPolicy.effectiveDailyCount(store(context).readSnapshot(), nowWallMs)
        } catch (_: Exception) {
            0
        }
    }

    fun clearAllCachedAds() {
        GeneralInterstitialAdManager.clearCachedAdOnRemoteDisable()
        RewardedAdManager.clearCachedAdOnRemoteDisable()
    }

    fun onConsentRevoked() {
        clearAllCachedAds()
    }
}
