package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

object NetworkMonitor {

    const val ACTIVE_INTERNET_LOST_DEBOUNCE_MS = 1_200L
    const val PROBE_TIMEOUT_MS = 3_500
    private const val PROBE_URL = "https://clients3.google.com/generate_204"

    private val monitorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isActiveMonitorStarted = AtomicBoolean(false)
    private val stateLock = Any()

    @Volatile
    private var lostDebounceJob: Job? = null

    @Volatile
    private var activeProbeJob: Job? = null

    private val _isInternetActive = MutableStateFlow(false)
    /**
     * Singleton validated active-internet state used for offline-bypass safety gates
     * (e.g., fullscreen_blocking notices must NEVER lock out users without real internet).
     */
    val isInternetActive: StateFlow<Boolean> = _isInternetActive.asStateFlow()

    fun isHttp204Active(statusCode: Int): Boolean = statusCode == HttpURLConnection.HTTP_NO_CONTENT

    fun shouldRunFallbackProbe(hasInternetCapability: Boolean, hasValidatedCapability: Boolean): Boolean {
        return hasInternetCapability && !hasValidatedCapability
    }

    /**
     * Starts process-wide validated connectivity tracking once (non-blocking, safe in Application.onCreate).
     * Requires NET_CAPABILITY_INTERNET + NET_CAPABILITY_VALIDATED, or a confirmed HTTPS 204 response
     * when OS validation lags behind. Debounces network loss by 1.2s to avoid UI flicker.
     */
    fun startActiveInternetMonitoring(context: Context) {
        val appContext = context.applicationContext
        if (!isActiveMonitorStarted.compareAndSet(false, true)) return

        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        evaluateActiveInternetAsync(appContext, debounceLoss = false)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                evaluateActiveInternetAsync(appContext, debounceLoss = false)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val hasValidated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (hasValidatedInternet(hasInternet, hasValidated)) {
                    setActiveOnlineImmediate()
                } else if (shouldRunFallbackProbe(hasInternet, hasValidated)) {
                    runFallbackProbeAsync(appContext)
                } else {
                    scheduleActiveOfflineDebounced()
                }
            }

            override fun onLost(network: Network) {
                evaluateActiveInternetAsync(appContext, debounceLoss = true)
            }

            override fun onUnavailable() {
                scheduleActiveOfflineDebounced()
            }
        }

        try {
            cm?.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
            // Keep graceful false/current state on restricted devices
        }
    }

    private fun setActiveOnlineImmediate() {
        synchronized(stateLock) {
            lostDebounceJob?.cancel()
            lostDebounceJob = null
            activeProbeJob?.cancel()
            activeProbeJob = null
        }
        _isInternetActive.value = true
    }

    private fun scheduleActiveOfflineDebounced() {
        synchronized(stateLock) {
            activeProbeJob?.cancel()
            activeProbeJob = null
            if (lostDebounceJob?.isActive == true) return
            lostDebounceJob = monitorScope.launch {
                delay(ACTIVE_INTERNET_LOST_DEBOUNCE_MS)
                _isInternetActive.value = false
            }
        }
    }

    private fun evaluateActiveInternetAsync(appContext: Context, debounceLoss: Boolean) {
        val hasInternet = hasAnyInternetConnection(appContext)
        val strictlyOnline = isStrictlyOnline(appContext)
        when {
            strictlyOnline -> setActiveOnlineImmediate()
            shouldRunFallbackProbe(hasInternet, strictlyOnline) -> runFallbackProbeAsync(appContext)
            debounceLoss -> scheduleActiveOfflineDebounced()
            else -> {
                synchronized(stateLock) {
                    lostDebounceJob?.cancel()
                    lostDebounceJob = null
                    activeProbeJob?.cancel()
                    activeProbeJob = null
                }
                _isInternetActive.value = false
            }
        }
    }

    private fun runFallbackProbeAsync(appContext: Context) {
        synchronized(stateLock) {
            if (activeProbeJob?.isActive == true) return
            activeProbeJob = monitorScope.launch {
                val reachable = if (isStrictlyOnline(appContext)) {
                    true
                } else if (hasAnyInternetConnection(appContext)) {
                    executeHttps204Probe()
                } else {
                    false
                }
                if (reachable) {
                    setActiveOnlineImmediate()
                } else {
                    scheduleActiveOfflineDebounced()
                }
            }
        }
    }

    /**
     * One-shot active internet check (OS validated capability or HTTPS 204 fallback probe).
     * Never throws; updates [isInternetActive].
     */
    suspend fun probeActiveInternetNow(context: Context): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val result = when {
            isStrictlyOnline(appContext) -> true
            !hasAnyInternetConnection(appContext) -> false
            else -> executeHttps204Probe()
        }
        if (result) {
            setActiveOnlineImmediate()
        } else {
            synchronized(stateLock) {
                lostDebounceJob?.cancel()
                lostDebounceJob = null
            }
            _isInternetActive.value = false
        }
        result
    }

    private fun executeHttps204Probe(): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(PROBE_URL).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = PROBE_TIMEOUT_MS
                readTimeout = PROBE_TIMEOUT_MS
                requestMethod = "GET"
            }
            val code = conn.responseCode
            isHttp204Active(code)
        } catch (_: Exception) {
            false
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {}
        }
    }

    /**
     * Pure capability evaluation helper: requires both INTERNET and VALIDATED
     * so captive portals or SIM/Wi-Fi connections without actual internet are treated as offline.
     */
    fun hasValidatedInternet(hasInternetCapability: Boolean, hasValidatedCapability: Boolean): Boolean {
        return hasInternetCapability && hasValidatedCapability
    }

    fun hasInternetCapability(hasInternet: Boolean): Boolean = hasInternet

    /**
     * Lightweight internet capability check matching AdmobBanner: allows AdMob requests
     * even when NET_CAPABILITY_VALIDATED lags behind on mobile proxies, VPNs, or emulators.
     */
    fun hasAnyInternetConnection(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            hasInternetCapability(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        } catch (_: Exception) {
            false
        }
    }

    fun isStrictlyOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            hasValidatedInternet(
                hasInternetCapability = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                hasValidatedCapability = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            )
        } catch (_: Exception) {
            false
        }
    }

    fun observeIsOnline(context: Context): Flow<Boolean> = callbackFlow {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(hasAnyInternetConnection(appContext))
            }

            override fun onLost(network: Network) {
                trySend(hasAnyInternetConnection(appContext))
            }

            override fun onUnavailable() {
                trySend(false)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val online = hasInternetCapability(
                    hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                )
                trySend(online)
            }
        }

        trySend(hasAnyInternetConnection(appContext))
        val registered = try {
            cm?.registerDefaultNetworkCallback(callback)
            cm != null
        } catch (_: Exception) {
            false
        }

        awaitClose {
            if (registered) {
                try {
                    cm?.unregisterNetworkCallback(callback)
                } catch (_: Exception) {}
            }
        }
    }.distinctUntilChanged()

    @Composable
    fun rememberIsOnline(context: Context = LocalContext.current): State<Boolean> {
        val isOnlineState = remember(context) { mutableStateOf(isStrictlyOnline(context)) }

        DisposableEffect(context) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val mainHandler = Handler(Looper.getMainLooper())
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    mainHandler.post { isOnlineState.value = isStrictlyOnline(context) }
                }

                override fun onLost(network: Network) {
                    mainHandler.post { isOnlineState.value = isStrictlyOnline(context) }
                }

                override fun onUnavailable() {
                    mainHandler.post { isOnlineState.value = false }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val online = hasValidatedInternet(
                        hasInternetCapability = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                        hasValidatedCapability = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    )
                    mainHandler.post { isOnlineState.value = online }
                }
            }

            isOnlineState.value = isStrictlyOnline(context)
            val registered = try {
                cm?.registerDefaultNetworkCallback(callback)
                cm != null
            } catch (_: Exception) {
                false
            }

            onDispose {
                if (registered) {
                    try {
                        cm?.unregisterNetworkCallback(callback)
                    } catch (_: Exception) {}
                }
            }
        }

        return isOnlineState
    }
}
