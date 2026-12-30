package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.example.BuildConfig
import com.example.OvertimeApp
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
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

sealed class InterstitialOutcome {
    data object ShownAndDismissed : InterstitialOutcome()
    data object SkippedOffline : InterstitialOutcome()
    data object SkippedConsent : InterstitialOutcome()
    data object SkippedCooldown : InterstitialOutcome()
    data object SkippedColdStartWarmup : InterstitialOutcome()
    data object SkippedRewardedShield : InterstitialOutcome()
    data object SkippedSessionCap : InterstitialOutcome()
    data object SkippedDailyCap : InterstitialOutcome()
    data object SkippedAnotherFormatActive : InterstitialOutcome()
    data object SkippedRemoteDisabled : InterstitialOutcome()
    data object SkippedNotResumed : InterstitialOutcome()
    data class LoadFailed(
        val code: Int,
        val message: String,
        val adUnitSuffix: String = "",
        val responseDetail: String = ""
    ) : InterstitialOutcome()
    data object LoadTimedOut : InterstitialOutcome()
    data class ShowFailed(val code: Int, val message: String) : InterstitialOutcome()
}

/**
 * Pure, testable AdMob + Play Console policy gate for Pay Slip Interstitial ads.
 * Combines Show-Rate-safe intent preloading, 50-minute session cache TTL,
 * 180-second international anti-spam cooldown, and bounded single-retry recovery.
 */
object InterstitialAdGatePolicy {
    const val DEBUG_TEST_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val RELEASE_GENERAL_AD_UNIT_ID = "ca-app-pub-9027708775227838/6430017173"
    const val AD_LOAD_TIMEOUT_MS = 8_000L
    const val INTERSTITIAL_COOLDOWN_MS = 180_000L
    const val PRELOAD_DEBOUNCE_MS = 600L
    const val PRELOAD_FAILURE_BACKOFF_MS = 15_000L
    const val AD_CACHE_MAX_AGE_MS = 50L * 60L * 1000L // 50 minutes (inside AdMob's 60m expiry)
    const val TRANSIENT_RETRY_DELAY_MS = 1_200L

    fun resolveAdUnitId(isDebug: Boolean = BuildConfig.DEBUG): String {
        return if (isDebug) DEBUG_TEST_AD_UNIT_ID else RELEASE_GENERAL_AD_UNIT_ID
    }

    fun shouldRequestInterstitial(
        hasInternet: Boolean,
        nowMs: Long,
        lastShownAtMs: Long,
        cooldownMs: Long = INTERSTITIAL_COOLDOWN_MS
    ): Boolean {
        if (!hasInternet) return false
        if (lastShownAtMs > 0L && (nowMs - lastShownAtMs) in 0 until cooldownMs) return false
        return true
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

    /**
     * Guards intent-scoped preloading on the Pay Slip tab so AdMob Show Rate remains high:
     * - Skips offline devices or active 60s post-show cooldown.
     * - Skips if an unexpired ad is already cached or a request is already in-flight.
     * - Throttles repeated background preloads after a failed preload attempt.
     */
    fun shouldPreloadOnPaySlip(
        hasInternet: Boolean,
        hasValidCache: Boolean,
        isPreloadInFlight: Boolean,
        nowMs: Long,
        lastShownAtMs: Long,
        lastPreloadFailedAtMs: Long = 0L,
        cooldownMs: Long = INTERSTITIAL_COOLDOWN_MS,
        failureBackoffMs: Long = PRELOAD_FAILURE_BACKOFF_MS
    ): Boolean {
        if (!shouldRequestInterstitial(hasInternet, nowMs, lastShownAtMs, cooldownMs)) return false
        if (hasValidCache || isPreloadInFlight) return false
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
        isTimedOutOrCancelled: Boolean
    ): Boolean {
        return isActivityAlive && isActivityResumed && !isTimedOutOrCancelled
    }

    /**
     * Returns developer diagnostic text ONLY in Debug builds so emulator/Play Services
     * restrictions or No-Fill responses are immediately visible during testing.
     */
    fun formatDebugDiagnostic(outcome: InterstitialOutcome, isDebug: Boolean = BuildConfig.DEBUG): String? {
        if (!isDebug) return null
        return when (outcome) {
            InterstitialOutcome.ShownAndDismissed -> null
            InterstitialOutcome.SkippedOffline -> "Debug AdInfo: Offline (no internet capability)"
            InterstitialOutcome.SkippedConsent -> "Debug AdInfo: Blocked until UMP consent allows ads"
            InterstitialOutcome.SkippedCooldown -> "Debug AdInfo: Global full-screen cooldown active (180s)"
            InterstitialOutcome.SkippedColdStartWarmup -> "Debug AdInfo: Cold-start warmup active (90s)"
            InterstitialOutcome.SkippedRewardedShield -> "Debug AdInfo: Rewarded 30m Interstitial shield active"
            InterstitialOutcome.SkippedSessionCap -> "Debug AdInfo: Session Interstitial cap reached"
            InterstitialOutcome.SkippedDailyCap -> "Debug AdInfo: Daily Interstitial cap reached"
            InterstitialOutcome.SkippedAnotherFormatActive -> "Debug AdInfo: Another full-screen ad is active"
            InterstitialOutcome.SkippedRemoteDisabled -> "Debug AdInfo: Disabled by remote config / grace period"
            InterstitialOutcome.SkippedNotResumed -> null
            InterstitialOutcome.LoadTimedOut -> "Debug AdInfo: Ad request timed out (8s) — cached when ready"
            is InterstitialOutcome.LoadFailed -> buildString {
                append("Debug AdInfo: Load failed (code ${outcome.code}) — ${outcome.message}")
                if (outcome.adUnitSuffix.isNotBlank()) {
                    append(" [Unit: ...${outcome.adUnitSuffix}]")
                }
                if (outcome.responseDetail.isNotBlank()) {
                    append(" (${outcome.responseDetail})")
                }
            }
            is InterstitialOutcome.ShowFailed -> "Debug AdInfo: Show failed (code ${outcome.code}) — ${outcome.message}"
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Show-Rate-safe Interstitial Ad coordinator ("General-Interstitial") for Pay Slip PDF downloads.
 * - Zero preload on Piece Rate Ledger tab; debounced intent preload ONLY on Pay Slip tab.
 * - Holds at most 1 cached InterstitialAd (50m TTL) using Application Context to avoid Activity leaks.
 * - Deduplicates in-flight preload requests when user taps Download PDF.
 * - Retries transient network/internal errors once on explicit user tap.
 * - Recovers late-loaded ads into session cache instead of discarding matched impressions.
 */
object GeneralInterstitialAdManager {
    private const val TAG = "GeneralInterstitialAd"

    private sealed class LoadAttempt {
        data class Loaded(val ad: InterstitialAd) : LoadAttempt()
        data class Failed(
            val code: Int,
            val message: String,
            val adUnitSuffix: String = "",
            val responseDetail: String = ""
        ) : LoadAttempt()
    }

    private data class CachedInterstitial(
        val ad: InterstitialAd,
        val loadedAtMs: Long
    )

    private val adScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateLock = Any()

    @Volatile
    private var cachedInterstitial: CachedInterstitial? = null

    @Volatile
    private var inFlightLoad: CompletableDeferred<LoadAttempt>? = null

    @Volatile
    private var lastAdShownAtMs: Long = 0L

    @Volatile
    private var lastPreloadFailedAtMs: Long = 0L

    private fun isActivityAliveAndResumed(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        val lifecycleOwner = activity as? LifecycleOwner ?: return true
        return lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }

    private fun peekValidCachedAdLocked(nowMs: Long): InterstitialAd? {
        val current = cachedInterstitial ?: return null
        return if (InterstitialAdGatePolicy.isCachedAdValid(current.loadedAtMs, nowMs)) {
            current.ad
        } else {
            cachedInterstitial = null
            null
        }
    }

    private fun consumeValidCachedAdLocked(nowMs: Long): InterstitialAd? {
        val valid = peekValidCachedAdLocked(nowMs)
        if (valid != null) {
            cachedInterstitial = null
        }
        return valid
    }

    /**
     * Immediately discards any cached interstitial ad when remote config disables ads
     * or activates the crisis kill switch.
     */
    fun clearCachedAdOnRemoteDisable() {
        synchronized(stateLock) {
            cachedInterstitial = null
        }
    }

    /**
     * Preloads at most one interstitial ad when the user opens the Pay Slip tab.
     * Safe to invoke across re-compositions; deduplicates in-flight work and reuses valid cache.
     */
    suspend fun preloadOnPaySlipIfEligible(context: Context) {
        val appContext = context.applicationContext
        val nowMs = System.currentTimeMillis()
        if (!AdOrchestrator.canPreloadInterstitial(appContext)) {
            if (!UmpConsentManager.canRequestAds.value ||
                RemoteAppConfigManager.remoteFlags.value.adCrisisKillSwitch ||
                !RemoteAppConfigManager.remoteFlags.value.adsEnabled ||
                !RemoteAppConfigManager.remoteFlags.value.interstitialEnabled
            ) {
                clearCachedAdOnRemoteDisable()
            }
            return
        }
        val canPreload = synchronized(stateLock) {
            val validCache = peekValidCachedAdLocked(nowMs) != null
            val activeFlight = inFlightLoad?.isActive == true
            !validCache && !activeFlight
        }
        if (!canPreload) return

        val ready = OvertimeApp.ensureMobileAdsInitialized(appContext, timeoutMs = 4_000L)
        if (!ready) return
        val deferred = getOrStartInFlightLoad(appContext, retryOnTransientError = true)
        val result = deferred.await()
        if (result is LoadAttempt.Failed) {
            lastPreloadFailedAtMs = System.currentTimeMillis()
            AdOrchestrator.recordLoadFailure(appContext, AdFormat.INTERSTITIAL)
        } else if (result is LoadAttempt.Loaded) {
            lastPreloadFailedAtMs = 0L
            AdOrchestrator.recordLoadSuccess(appContext, AdFormat.INTERSTITIAL)
        }
    }

    fun openAdInspector(context: Context, onResult: (String?) -> Unit) {
        if (!BuildConfig.DEBUG) {
            onResult(null)
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            onResult("Activity unavailable for Ad Inspector")
            return
        }
        try {
            com.google.android.gms.ads.MobileAds.openAdInspector(activity) { error ->
                onResult(error?.message)
            }
        } catch (e: Exception) {
            onResult(e.message ?: "Failed to open Ad Inspector")
        }
    }

    private fun mapGateResultToOutcome(result: InterstitialGateResult): InterstitialOutcome? = when (result) {
        InterstitialGateResult.Allowed -> null
        InterstitialGateResult.BlockedConsent -> InterstitialOutcome.SkippedConsent
        InterstitialGateResult.BlockedRemoteDisabled,
        InterstitialGateResult.BlockedNewUserGrace -> InterstitialOutcome.SkippedRemoteDisabled
        InterstitialGateResult.BlockedColdStartWarmup -> InterstitialOutcome.SkippedColdStartWarmup
        InterstitialGateResult.BlockedRewardedShield -> InterstitialOutcome.SkippedRewardedShield
        InterstitialGateResult.BlockedCooldown -> InterstitialOutcome.SkippedCooldown
        InterstitialGateResult.BlockedSessionCap -> InterstitialOutcome.SkippedSessionCap
        InterstitialGateResult.BlockedDailyCap -> InterstitialOutcome.SkippedDailyCap
        InterstitialGateResult.BlockedAnotherFormatActive -> InterstitialOutcome.SkippedAnotherFormatActive
    }

    suspend fun showIfEligibleAndAwaitDismiss(
        context: Context,
        onPreparingChanged: (Boolean) -> Unit
    ): InterstitialOutcome {
        val appContext = context.applicationContext
        val nowMs = System.currentTimeMillis()
        val gateResult = AdOrchestrator.evaluateInterstitial(appContext)
        mapGateResultToOutcome(gateResult)?.let { blocked ->
            if (blocked == InterstitialOutcome.SkippedConsent ||
                blocked == InterstitialOutcome.SkippedRemoteDisabled
            ) {
                clearCachedAdOnRemoteDisable()
            }
            return blocked
        }

        if (!NetworkMonitor.hasAnyInternetConnection(appContext)) {
            return InterstitialOutcome.SkippedOffline
        }

        val activity = context.findActivity() ?: return InterstitialOutcome.SkippedNotResumed
        if (!isActivityAliveAndResumed(activity)) return InterstitialOutcome.SkippedNotResumed

        if (!AdOrchestrator.tryAcquireFullScreenLock(AdFormat.INTERSTITIAL)) {
            return InterstitialOutcome.SkippedAnotherFormatActive
        }

        try {
            // Fast path: show already-preloaded ad immediately with 0ms wait and no loading overlay
            val readyCachedAd = synchronized(stateLock) { consumeValidCachedAdLocked(nowMs) }
            if (readyCachedAd != null) {
                return showAndAwaitDismiss(activity = activity, interstitialAd = readyCachedAd)
            }

            onPreparingChanged(true)
            val loadAttempt: LoadAttempt? = try {
                val ready = OvertimeApp.ensureMobileAdsInitialized(appContext, timeoutMs = 4_000L)
                if (!ready) return InterstitialOutcome.SkippedConsent
                val deferred = getOrStartInFlightLoad(appContext, retryOnTransientError = true)
                withTimeoutOrNull(InterstitialAdGatePolicy.AD_LOAD_TIMEOUT_MS) {
                    deferred.await()
                }
            } finally {
                onPreparingChanged(false)
            }

            val loadedAd = when (loadAttempt) {
                null -> return InterstitialOutcome.LoadTimedOut
                is LoadAttempt.Failed -> {
                    AdOrchestrator.recordLoadFailure(appContext, AdFormat.INTERSTITIAL)
                    return InterstitialOutcome.LoadFailed(
                        code = loadAttempt.code,
                        message = loadAttempt.message,
                        adUnitSuffix = loadAttempt.adUnitSuffix,
                        responseDetail = loadAttempt.responseDetail
                    )
                }
                is LoadAttempt.Loaded -> {
                    AdOrchestrator.recordLoadSuccess(appContext, AdFormat.INTERSTITIAL)
                    loadAttempt.ad
                }
            }

            if (!InterstitialAdGatePolicy.canShowLoadedAd(
                    isActivityAlive = !activity.isFinishing && !activity.isDestroyed,
                    isActivityResumed = isActivityAliveAndResumed(activity),
                    isTimedOutOrCancelled = false
                )
            ) {
                // Keep loadedAd in session cache rather than wasting a matched ad
                return InterstitialOutcome.SkippedNotResumed
            }

            // Re-check policy after async load in case consent or remote kill switch changed mid-flight
            val postLoadGate = AdOrchestrator.evaluateInterstitial(appContext)
            mapGateResultToOutcome(postLoadGate)?.let { blocked ->
                if (blocked == InterstitialOutcome.SkippedConsent ||
                    blocked == InterstitialOutcome.SkippedRemoteDisabled
                ) {
                    clearCachedAdOnRemoteDisable()
                }
                return blocked
            }

            // Consume matching reference from cache so the same single-use ad cannot be shown twice
            synchronized(stateLock) {
                if (cachedInterstitial?.ad === loadedAd) {
                    cachedInterstitial = null
                }
            }
            return showAndAwaitDismiss(activity = activity, interstitialAd = loadedAd)
        } finally {
            AdOrchestrator.releaseFullScreenLock(AdFormat.INTERSTITIAL)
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
                val adUnitId = InterstitialAdGatePolicy.resolveAdUnitId()
                var attempt = loadSingleInterstitial(appContext, adUnitId)
                if (attempt is LoadAttempt.Failed &&
                    retryOnTransientError &&
                    InterstitialAdGatePolicy.shouldRetryTransientLoadError(attempt.code, attemptIndex = 0)
                ) {
                    delay(InterstitialAdGatePolicy.TRANSIENT_RETRY_DELAY_MS)
                    attempt = loadSingleInterstitial(appContext, adUnitId)
                }

                synchronized(stateLock) {
                    if (attempt is LoadAttempt.Loaded) {
                        // Store in cache even if caller already timed out (Zero-Waste Late-Load Recovery)
                        cachedInterstitial = CachedInterstitial(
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

    private suspend fun loadSingleInterstitial(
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
                InterstitialAd.load(
                    appContext,
                    adUnitId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(interstitialAd: InterstitialAd) {
                            if (finished.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(LoadAttempt.Loaded(interstitialAd))
                            }
                        }

                        override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                            val adapterStates = loadAdError.responseInfo?.adapterResponses
                                ?.joinToString(", ") { "${it.adapterClassName.substringAfterLast('.')}:${it.adError?.code ?: "ok"}" }
                                .orEmpty()
                            val initSummary = OvertimeApp.lastAdsInitSummary
                            val detail = listOfNotNull(
                                adapterStates.takeIf { it.isNotBlank() },
                                initSummary.takeIf { it.isNotBlank() }
                            ).joinToString(" | ")
                            Log.w(
                                TAG,
                                "Interstitial failed to load [unit=...$suffix] (${loadAdError.code}): ${loadAdError.message} | responseInfo=${loadAdError.responseInfo}"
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
                Log.w(TAG, "Interstitial load threw exception [unit=...$suffix]: $msg")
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
        interstitialAd: InterstitialAd
    ): InterstitialOutcome = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { cont ->
            val resumed = AtomicBoolean(false)
            fun finishOnce(outcome: InterstitialOutcome) {
                interstitialAd.fullScreenContentCallback = null
                if (resumed.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(outcome)
                }
            }

            cont.invokeOnCancellation {
                interstitialAd.fullScreenContentCallback = null
                resumed.set(true)
            }

            val appContext = activity.applicationContext
            interstitialAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    val shownAt = System.currentTimeMillis()
                    lastAdShownAtMs = shownAt
                    RemoteAppConfigManager.recordInterstitialShown(appContext, shownAt)
                }

                override fun onAdDismissedFullScreenContent() {
                    finishOnce(InterstitialOutcome.ShownAndDismissed)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.w(TAG, "Interstitial failed to show (${adError.code}): ${adError.message}")
                    finishOnce(InterstitialOutcome.ShowFailed(adError.code, adError.message))
                }
            }

            try {
                if (isActivityAliveAndResumed(activity)) {
                    interstitialAd.show(activity)
                } else {
                    finishOnce(InterstitialOutcome.SkippedNotResumed)
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Show exception"
                Log.w(TAG, "Interstitial show threw exception: $msg")
                finishOnce(InterstitialOutcome.ShowFailed(-1, msg))
            }
        }
    }
}
