package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.example.BuildConfig
import com.example.OvertimeApp
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

sealed class RewardedOutcome {
    data class RewardEarnedAndDismissed(
        val rewardAmount: Int = 1,
        val rewardType: String = ""
    ) : RewardedOutcome()

    data object ClosedWithoutReward : RewardedOutcome()
    data object SkippedOffline : RewardedOutcome()
    data object SkippedRemoteDisabled : RewardedOutcome()
    data object SkippedNotResumed : RewardedOutcome()
    data object SkippedAlreadyShowing : RewardedOutcome()
    data object LoadTimedOut : RewardedOutcome()
    data class LoadFailed(
        val code: Int,
        val message: String,
        val adUnitSuffix: String = "",
        val responseDetail: String = ""
    ) : RewardedOutcome()

    data class ShowFailed(val code: Int, val message: String) : RewardedOutcome()
}

/**
 * Exact-once reward tracker ensuring rewards are granted ONLY after
 * both `OnUserEarnedRewardListener` fires AND the full-screen ad is dismissed.
 */
class RewardedRewardTracker {
    private val earned = AtomicBoolean(false)

    @Volatile
    private var rewardAmount: Int = 0

    @Volatile
    private var rewardType: String = ""

    fun onUserEarnedReward(amount: Int, type: String): Boolean {
        if (!earned.compareAndSet(false, true)) return false
        rewardAmount = amount.coerceAtLeast(1)
        rewardType = type
        return true
    }

    fun hasEarnedReward(): Boolean = earned.get()

    fun resolveOnDismiss(): RewardedOutcome {
        return if (earned.get()) {
            RewardedOutcome.RewardEarnedAndDismissed(
                rewardAmount = rewardAmount,
                rewardType = rewardType
            )
        } else {
            RewardedOutcome.ClosedWithoutReward
        }
    }

    fun resolveOnShowFailed(code: Int, message: String): RewardedOutcome {
        return if (earned.get()) {
            RewardedOutcome.RewardEarnedAndDismissed(
                rewardAmount = rewardAmount,
                rewardType = rewardType
            )
        } else {
            RewardedOutcome.ShowFailed(code, message)
        }
    }
}

/**
 * Pure, testable AdMob Rewarded Ad policy mirroring [InterstitialAdGatePolicy].
 * Strictly enforces Google's official Rewarded test unit ID in Debug builds and
 * the dedicated production Rewarded unit ID in Release builds.
 */
object RewardedAdGatePolicy {
    const val DEBUG_TEST_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
    const val RELEASE_REWARDED_AD_UNIT_ID = "ca-app-pub-9027708775227838/4222393879"
    const val UNLOCK_PASS_DURATION_MS = UnlockPassPolicy.MAX_PASS_DURATION_MS // 30 minutes
    const val AD_LOAD_TIMEOUT_MS = 10_000L
    const val PRELOAD_FAILURE_BACKOFF_MS = 15_000L
    const val AD_CACHE_MAX_AGE_MS = 50L * 60L * 1000L // 50 minutes (inside AdMob's 60m expiry)
    const val TRANSIENT_RETRY_DELAY_MS = 1_200L

    fun resolveAdUnitId(isDebug: Boolean = BuildConfig.DEBUG): String {
        return if (isDebug) DEBUG_TEST_AD_UNIT_ID else RELEASE_REWARDED_AD_UNIT_ID
    }

    fun isCachedAdValid(
        loadedAtMs: Long,
        nowMs: Long,
        maxAgeMs: Long = AD_CACHE_MAX_AGE_MS
    ): Boolean {
        if (loadedAtMs <= 0L) return false
        val ageMs = nowMs - loadedAtMs
        return ageMs in 0L until maxAgeMs
    }

    fun shouldPreload(
        hasInternet: Boolean,
        hasValidCache: Boolean,
        isPreloadInFlight: Boolean,
        isShowInFlight: Boolean,
        hasActivePass: Boolean,
        nowMs: Long,
        lastPreloadFailedAtMs: Long = 0L,
        failureBackoffMs: Long = PRELOAD_FAILURE_BACKOFF_MS
    ): Boolean {
        if (!hasInternet || hasActivePass) return false
        if (hasValidCache || isPreloadInFlight || isShowInFlight) return false
        if (lastPreloadFailedAtMs > 0L && (nowMs - lastPreloadFailedAtMs) in 0L until failureBackoffMs) {
            return false
        }
        return true
    }

    fun shouldRetryTransientLoadError(errorCode: Int, attemptIndex: Int): Boolean {
        if (attemptIndex != 0) return false
        return errorCode == AdRequest.ERROR_CODE_NETWORK_ERROR ||
            errorCode == AdRequest.ERROR_CODE_INTERNAL_ERROR ||
            errorCode == AdRequest.ERROR_CODE_NO_FILL
    }

    fun canShowLoadedAd(
        isActivityAlive: Boolean,
        isActivityResumed: Boolean,
        isTimedOutOrCancelled: Boolean,
        isShowInFlight: Boolean = false
    ): Boolean {
        return isActivityAlive && isActivityResumed && !isTimedOutOrCancelled && !isShowInFlight
    }

    fun formatDebugDiagnostic(outcome: RewardedOutcome, isDebug: Boolean = BuildConfig.DEBUG): String? {
        if (!isDebug) return null
        return when (outcome) {
            is RewardedOutcome.RewardEarnedAndDismissed,
            RewardedOutcome.ClosedWithoutReward,
            RewardedOutcome.SkippedNotResumed,
            RewardedOutcome.SkippedAlreadyShowing -> null
            RewardedOutcome.SkippedOffline -> "Debug AdInfo: Offline (no internet capability)"
            RewardedOutcome.SkippedRemoteDisabled -> "Debug AdInfo: Rewarded ads disabled by remote config / grace period"
            RewardedOutcome.LoadTimedOut -> "Debug AdInfo: Rewarded load timed out (10s)"
            is RewardedOutcome.LoadFailed -> buildString {
                append("Debug AdInfo: Load failed (code ${outcome.code}) — ${outcome.message}")
                if (outcome.adUnitSuffix.isNotBlank()) {
                    append(" [Unit: ...${outcome.adUnitSuffix}]")
                }
            }
            is RewardedOutcome.ShowFailed -> "Debug AdInfo: Show failed (code ${outcome.code}) — ${outcome.message}"
        }
    }
}

/**
 * Show-Rate-safe AdMob Rewarded Ad manager for unlocking the 3 masked Home cards
 * (`EARNED_LEAVE`, `LEAVE_BALANCE`, `PERSONAL_EXPENSE`) for 30 minutes per completed view.
 *
 * Mirrors [GeneralInterstitialAdManager]:
 * - Intent-based single-slot cache (50m TTL) using Application Context to prevent Activity leaks.
 * - Deduplicates in-flight loads, retries transient errors once, recovers late-loaded ads.
 * - Guards double taps with [showInFlight] lock and exact-once reward with [RewardedRewardTracker].
 * - Always waits for `onAdDismissedFullScreenContent()` before returning success.
 */
object RewardedAdManager {
    private const val TAG = "RewardedAdManager"

    private sealed class LoadAttempt {
        data class Loaded(val ad: RewardedAd) : LoadAttempt()
        data class Failed(
            val code: Int,
            val message: String,
            val adUnitSuffix: String = "",
            val responseDetail: String = ""
        ) : LoadAttempt()
    }

    private data class CachedRewardedAd(
        val ad: RewardedAd,
        val loadedAtMs: Long
    )

    private val adScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateLock = Any()
    private val showInFlight = AtomicBoolean(false)

    @Volatile
    private var cachedAd: CachedRewardedAd? = null

    @Volatile
    private var inFlightLoad: CompletableDeferred<LoadAttempt>? = null

    @Volatile
    private var lastPreloadFailedAtMs: Long = 0L

    private fun isActivityAliveAndResumed(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        val lifecycleOwner = activity as? LifecycleOwner ?: return true
        return lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }

    private fun peekValidCachedAdLocked(nowMs: Long): RewardedAd? {
        val current = cachedAd ?: return null
        return if (RewardedAdGatePolicy.isCachedAdValid(current.loadedAtMs, nowMs)) {
            current.ad
        } else {
            cachedAd = null
            null
        }
    }

    private fun consumeValidCachedAdLocked(nowMs: Long): RewardedAd? {
        val valid = peekValidCachedAdLocked(nowMs)
        if (valid != null) {
            cachedAd = null
        }
        return valid
    }

    fun hasValidCachedAd(nowMs: Long = System.currentTimeMillis()): Boolean {
        return synchronized(stateLock) { peekValidCachedAdLocked(nowMs) != null }
    }

    /**
     * Immediately discards any cached rewarded ad when remote flags disable rewarded ads
     * or trigger the crisis kill switch.
     */
    fun clearCachedAdOnRemoteDisable() {
        synchronized(stateLock) {
            cachedAd = null
        }
    }

    /**
     * Intent-based preload invoked when masked cards are visible, device is online,
     * rewarded ads are remotely enabled, and no 30-minute pass is active.
     */
    suspend fun preloadIfEligible(
        context: Context,
        hasActivePass: Boolean
    ) {
        val appContext = context.applicationContext
        val nowMs = System.currentTimeMillis()
        if (!AdOrchestrator.canPreloadRewarded(appContext, hasActivePass)) {
            if (!UmpConsentManager.canRequestAds.value ||
                !RemoteAppConfigManager.canShowRewardedAdNow(appContext, nowMs)
            ) {
                clearCachedAdOnRemoteDisable()
            }
            return
        }
        val canPreload = synchronized(stateLock) {
            peekValidCachedAdLocked(nowMs) == null &&
                inFlightLoad?.isActive != true &&
                !showInFlight.get()
        }
        if (!canPreload) return

        val ready = OvertimeApp.ensureMobileAdsInitialized(appContext, timeoutMs = 4_000L)
        if (!ready) return
        val deferred = getOrStartInFlightLoad(appContext, retryOnTransientError = true)
        val result = deferred.await()
        if (result is LoadAttempt.Failed) {
            lastPreloadFailedAtMs = System.currentTimeMillis()
            AdOrchestrator.recordLoadFailure(appContext, AdFormat.REWARDED)
        } else if (result is LoadAttempt.Loaded) {
            lastPreloadFailedAtMs = 0L
            AdOrchestrator.recordLoadSuccess(appContext, AdFormat.REWARDED)
        }
    }

    /**
     * Loads (if needed) and shows a Rewarded Ad after explicit user opt-in, suspending
     * until the full-screen ad is dismissed or fails.
     */
    suspend fun showAndAwaitOutcome(
        context: Context,
        onLoadingChanged: (Boolean) -> Unit
    ): RewardedOutcome {
        val appContext = context.applicationContext
        val nowMs = System.currentTimeMillis()
        if (!UmpConsentManager.canRequestAds.value ||
            !RemoteAppConfigManager.canShowRewardedAdNow(appContext, nowMs)
        ) {
            clearCachedAdOnRemoteDisable()
            return RewardedOutcome.SkippedRemoteDisabled
        }

        if (!NetworkMonitor.hasAnyInternetConnection(appContext)) {
            return RewardedOutcome.SkippedOffline
        }

        if (!AdOrchestrator.tryAcquireFullScreenLock(AdFormat.REWARDED)) {
            return RewardedOutcome.SkippedAlreadyShowing
        }
        if (!showInFlight.compareAndSet(false, true)) {
            AdOrchestrator.releaseFullScreenLock(AdFormat.REWARDED)
            return RewardedOutcome.SkippedAlreadyShowing
        }

        try {
            val activity = context.findActivity() ?: return RewardedOutcome.SkippedNotResumed
            if (!isActivityAliveAndResumed(activity)) return RewardedOutcome.SkippedNotResumed

            // Fast path: show already-preloaded ad immediately with 0ms wait
            val readyCachedAd = synchronized(stateLock) { consumeValidCachedAdLocked(nowMs) }
            if (readyCachedAd != null) {
                return showAndAwaitDismiss(activity = activity, rewardedAd = readyCachedAd)
            }

            onLoadingChanged(true)
            val loadAttempt: LoadAttempt? = try {
                val ready = OvertimeApp.ensureMobileAdsInitialized(appContext, timeoutMs = 4_000L)
                if (!ready) return RewardedOutcome.SkippedRemoteDisabled
                val deferred = getOrStartInFlightLoad(appContext, retryOnTransientError = true)
                withTimeoutOrNull(RewardedAdGatePolicy.AD_LOAD_TIMEOUT_MS) {
                    deferred.await()
                }
            } finally {
                onLoadingChanged(false)
            }

            val loadedAd = when (loadAttempt) {
                null -> return RewardedOutcome.LoadTimedOut
                is LoadAttempt.Failed -> {
                    lastPreloadFailedAtMs = System.currentTimeMillis()
                    AdOrchestrator.recordLoadFailure(appContext, AdFormat.REWARDED)
                    return RewardedOutcome.LoadFailed(
                        code = loadAttempt.code,
                        message = loadAttempt.message,
                        adUnitSuffix = loadAttempt.adUnitSuffix,
                        responseDetail = loadAttempt.responseDetail
                    )
                }
                is LoadAttempt.Loaded -> {
                    AdOrchestrator.recordLoadSuccess(appContext, AdFormat.REWARDED)
                    loadAttempt.ad
                }
            }

            if (!RewardedAdGatePolicy.canShowLoadedAd(
                    isActivityAlive = !activity.isFinishing && !activity.isDestroyed,
                    isActivityResumed = isActivityAliveAndResumed(activity),
                    isTimedOutOrCancelled = false,
                    isShowInFlight = false
                )
            ) {
                // Keep loadedAd in session cache rather than wasting a matched ad
                return RewardedOutcome.SkippedNotResumed
            }

            if (!UmpConsentManager.canRequestAds.value ||
                !RemoteAppConfigManager.canShowRewardedAdNow(appContext, System.currentTimeMillis())
            ) {
                clearCachedAdOnRemoteDisable()
                return RewardedOutcome.SkippedRemoteDisabled
            }

            synchronized(stateLock) {
                if (cachedAd?.ad === loadedAd) {
                    cachedAd = null
                }
            }
            return showAndAwaitDismiss(activity = activity, rewardedAd = loadedAd)
        } finally {
            showInFlight.set(false)
            AdOrchestrator.releaseFullScreenLock(AdFormat.REWARDED)
        }
    }

    private fun getOrStartInFlightLoad(
        appContext: Context,
        retryOnTransientError: Boolean
    ): CompletableDeferred<LoadAttempt> {
        synchronized(stateLock) {
            val nowMs = System.currentTimeMillis()
            val validCache = peekValidCachedAdLocked(nowMs)
            if (validCache != null) {
                return CompletableDeferred(LoadAttempt.Loaded(validCache))
            }
            val existing = inFlightLoad
            if (existing != null && existing.isActive) {
                return existing
            }

            val created = CompletableDeferred<LoadAttempt>()
            inFlightLoad = created
            adScope.launch {
                val adUnitId = RewardedAdGatePolicy.resolveAdUnitId()
                var attempt = loadSingleRewardedAd(appContext, adUnitId)
                if (attempt is LoadAttempt.Failed &&
                    retryOnTransientError &&
                    RewardedAdGatePolicy.shouldRetryTransientLoadError(attempt.code, attemptIndex = 0)
                ) {
                    delay(RewardedAdGatePolicy.TRANSIENT_RETRY_DELAY_MS)
                    attempt = loadSingleRewardedAd(appContext, adUnitId)
                }

                synchronized(stateLock) {
                    if (attempt is LoadAttempt.Loaded) {
                        // Zero-waste late-load recovery: retain in session cache even if caller timed out
                        cachedAd = CachedRewardedAd(
                            ad = attempt.ad,
                            loadedAtMs = System.currentTimeMillis()
                        )
                        lastPreloadFailedAtMs = 0L
                    }
                    if (inFlightLoad === created) {
                        inFlightLoad = null
                    }
                }
                created.complete(attempt)
            }
            return created
        }
    }

    private suspend fun loadSingleRewardedAd(
        appContext: Context,
        adUnitId: String
    ): LoadAttempt = withContext(Dispatchers.Main.immediate) {
        val suffix = adUnitId.takeLast(6)
        suspendCancellableCoroutine { cont ->
            val finished = AtomicBoolean(false)
            cont.invokeOnCancellation {
                finished.set(true)
            }

            try {
                RewardedAd.load(
                    appContext,
                    adUnitId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(rewardedAd: RewardedAd) {
                            if (finished.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(LoadAttempt.Loaded(rewardedAd))
                            }
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            val adapterStates = loadAdError.responseInfo?.adapterResponses
                                ?.joinToString(", ") {
                                    "${it.adapterClassName.substringAfterLast('.')}:${it.adError?.code ?: "ok"}"
                                }
                                .orEmpty()
                            val detail = listOfNotNull(
                                adapterStates.takeIf { it.isNotBlank() },
                                OvertimeApp.lastAdsInitSummary.takeIf { it.isNotBlank() }
                            ).joinToString(" | ")
                            Log.w(
                                TAG,
                                "Rewarded ad failed to load [unit=...$suffix] (${loadAdError.code}): ${loadAdError.message}"
                            )
                            if (finished.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(
                                    LoadAttempt.Failed(
                                        code = loadAdError.code,
                                        message = loadAdError.message,
                                        adUnitSuffix = suffix,
                                        responseDetail = detail
                                    )
                                )
                            }
                        }
                    }
                )
            } catch (e: Exception) {
                val msg = e.message ?: "Unknown exception"
                Log.w(TAG, "Rewarded ad load threw exception [unit=...$suffix]: $msg")
                if (finished.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(
                        LoadAttempt.Failed(
                            code = -1,
                            message = msg,
                            adUnitSuffix = suffix,
                            responseDetail = OvertimeApp.lastAdsInitSummary
                        )
                    )
                }
            }
        }
    }

    private suspend fun showAndAwaitDismiss(
        activity: Activity,
        rewardedAd: RewardedAd
    ): RewardedOutcome = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { cont ->
            val resumed = AtomicBoolean(false)
            val tracker = RewardedRewardTracker()

            fun finishOnce(outcome: RewardedOutcome) {
                rewardedAd.fullScreenContentCallback = null
                if (resumed.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(outcome)
                }
            }

            cont.invokeOnCancellation {
                rewardedAd.fullScreenContentCallback = null
                resumed.set(true)
            }

            val appContext = activity.applicationContext
            rewardedAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    AdOrchestrator.recordRewardedShown(appContext)
                }

                override fun onAdDismissedFullScreenContent() {
                    // Always start the 3-minute Interstitial cooldown from ad close (earned or early close)
                    AdOrchestrator.recordFullScreenDismissed(appContext)
                    val outcome = tracker.resolveOnDismiss()
                    finishOnce(outcome)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.w(TAG, "Rewarded ad failed to show (${adError.code}): ${adError.message}")
                    finishOnce(tracker.resolveOnShowFailed(adError.code, adError.message))
                }
            }

            try {
                if (isActivityAliveAndResumed(activity)) {
                    rewardedAd.show(activity) { rewardItem ->
                        tracker.onUserEarnedReward(rewardItem.amount, rewardItem.type)
                    }
                } else {
                    finishOnce(RewardedOutcome.SkippedNotResumed)
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Show exception"
                Log.w(TAG, "Rewarded ad show threw exception: $msg")
                finishOnce(tracker.resolveOnShowFailed(-1, msg))
            }
        }
    }
}
