package com.example.ui.components

import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.OvertimeApp
import com.example.util.AdOrchestrator
import com.example.util.NetworkMonitor
import com.example.util.UmpConsentManager
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import kotlinx.coroutines.delay

/**
 * AdMob Persistent Anchored Adaptive Banner Composable.
 * Features:
 * 1. Exact pixel-matched Anchored Adaptive Banner sizing + requestLayout() on load so Compose
 *    never clips or measures 0px during async WebView inflation.
 * 2. Gated behind Google UMP consent (`UmpConsentManager.canRequestAds`), MobileAds initialization,
 *    non-occluded banner space, and shared `NetworkMonitor.observeIsOnline`.
 * 3. Automatically pauses when occluded by dialogs/sheets/IME, when a UMP form is open,
 *    when a full-screen Interstitial/Rewarded ad is active, or when the Activity pauses.
 * 4. Exponential backoff (15s -> 30s -> 60s, max 3 retries) on transient errors only; avoids NO_FILL spam.
 */
@Composable
fun AdmobBanner(
    modifier: Modifier = Modifier,
    isOccluded: Boolean = false,
    canLoadAd: Boolean = true,
    adUnitId: String = if (com.example.BuildConfig.DEBUG) {
        "ca-app-pub-3940256099942544/6300978111"
    } else {
        "ca-app-pub-9027708775227838/5740981993"
    }
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    val isMobileAdsInitialized by OvertimeApp.isMobileAdsInitialized.collectAsStateWithLifecycle()
    val canRequestAds by UmpConsentManager.canRequestAds.collectAsStateWithLifecycle()
    val isUmpFormShowing by UmpConsentManager.isConsentFormShowing.collectAsStateWithLifecycle()
    val isFullScreenAdShowing by AdOrchestrator.isFullScreenAdShowing.collectAsStateWithLifecycle()
    val isOnline by remember(context) {
        NetworkMonitor.observeIsOnline(context)
    }.collectAsStateWithLifecycle(initialValue = NetworkMonitor.hasAnyInternetConnection(context))

    val effectiveCanLoad = canLoadAd && canRequestAds
    val effectiveOccluded = isOccluded || isUmpFormShowing || isFullScreenAdShowing
    val isBannerVisible = effectiveCanLoad && !effectiveOccluded

    val screenWidthDp = configuration.screenWidthDp.coerceAtLeast(320)
    val adSize = remember(screenWidthDp) {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, screenWidthDp)
    }
    val adHeightPx = remember(adSize) {
        adSize.getHeightInPixels(context)
    }
    val adHeightDp = remember(adHeightPx, adSize, density) {
        if (adHeightPx > 0) {
            with(density) { adHeightPx.toDp() }
        } else {
            val h = adSize.height
            if (h > 0) h.dp else 50.dp
        }
    }

    var isAdLoaded by remember(screenWidthDp) { mutableStateOf(false) }
    var hasRequestedAd by remember(screenWidthDp) { mutableStateOf(false) }
    var failedRetryCount by remember(screenWidthDp) { mutableIntStateOf(0) }
    var pendingRetryAttempt by remember(screenWidthDp) { mutableIntStateOf(0) }
    var adViewRef by remember(screenWidthDp) { mutableStateOf<AdView?>(null) }
    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val latestIsBannerVisible by rememberUpdatedState(isBannerVisible)

    // Initial ad request: only fire once UI is ready, UMP consent permits ads, SDK initialized, visible & online
    LaunchedEffect(adViewRef, isMobileAdsInitialized, isBannerVisible, isOnline, effectiveCanLoad, isLifecycleResumed) {
        val adView = adViewRef ?: return@LaunchedEffect
        if (!hasRequestedAd && effectiveCanLoad && isMobileAdsInitialized && isBannerVisible && isOnline && isLifecycleResumed) {
            hasRequestedAd = true
            adView.loadAd(AdRequest.Builder().build())
        }
    }

    // Rate-limited exponential backoff retry for transient network/internal errors only
    LaunchedEffect(adViewRef, pendingRetryAttempt, isMobileAdsInitialized, isBannerVisible, isOnline, effectiveCanLoad, isLifecycleResumed) {
        val adView = adViewRef ?: return@LaunchedEffect
        if (pendingRetryAttempt > 0 && effectiveCanLoad && isMobileAdsInitialized && isBannerVisible && isOnline && isLifecycleResumed) {
            val backoffMs = when (pendingRetryAttempt) {
                1 -> 15_000L
                2 -> 30_000L
                else -> 60_000L
            }
            delay(backoffMs)
            pendingRetryAttempt = 0
            adView.loadAd(AdRequest.Builder().build())
        }
    }

    // Pause banner timers/refresh whenever occluded, consent form opens, full-screen ad shows, or backgrounded
    LaunchedEffect(adViewRef, isBannerVisible, isLifecycleResumed) {
        val adView = adViewRef ?: return@LaunchedEffect
        if (isBannerVisible && isLifecycleResumed) {
            adView.resume()
        } else {
            adView.pause()
        }
    }

    // Lifecycle observer synced cleanly with Activity ON_RESUME / ON_PAUSE / ON_DESTROY
    DisposableEffect(lifecycleOwner, adViewRef) {
        val adView = adViewRef
        if (adView == null) {
            onDispose {}
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> {
                        isLifecycleResumed = false
                        adView.pause()
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        isLifecycleResumed = true
                        if (latestIsBannerVisible) {
                            adView.resume()
                        }
                    }
                    Lifecycle.Event.ON_DESTROY -> {
                        isLifecycleResumed = false
                        adView.destroy()
                    }
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    // Hide container cleanly if consent is denied/withdrawn so no empty ad slot reserves screen height
    if (!canRequestAds) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admob_banner_card"),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isAdLoaded) 1.dp else 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(adHeightDp),
                contentAlignment = Alignment.Center
            ) {
                key(screenWidthDp) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(adHeightDp),
                        factory = { ctx ->
                            AdView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    if (adHeightPx > 0) adHeightPx else ViewGroup.LayoutParams.WRAP_CONTENT
                                )
                                setAdSize(adSize)
                                this.adUnitId = adUnitId
                                adListener = object : AdListener() {
                                    override fun onAdLoaded() {
                                        isAdLoaded = true
                                        failedRetryCount = 0
                                        pendingRetryAttempt = 0
                                        post { requestLayout() }
                                    }

                                    override fun onAdFailedToLoad(error: LoadAdError) {
                                        isAdLoaded = false
                                        val isTransientError =
                                            error.code == AdRequest.ERROR_CODE_NETWORK_ERROR ||
                                                error.code == AdRequest.ERROR_CODE_INTERNAL_ERROR
                                        if (isTransientError && failedRetryCount < 3) {
                                            failedRetryCount += 1
                                            pendingRetryAttempt = failedRetryCount
                                        }
                                    }
                                }
                                adViewRef = this
                            }
                        },
                        onRelease = { adView ->
                            adView.destroy()
                            adViewRef = null
                        }
                    )
                }
            }
        }
    }
}
