package com.example.util

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Spark $0 Free Tier remote configuration manager for OT Admin ↔ Main App integration.
 *
 * Guarantees:
 * - ZERO realtime Firestore snapshot listeners.
 * - Strictly 4-hour TTL cache + 15-minute failure backoff + single in-flight lock.
 * - Non-blocking SharedPreferences hydration on cold start (zero network on splash).
 * - Silent graceful fallback to last cache or safe defaults on offline/timeout/PERMISSION_DENIED.
 */
object RemoteAppConfigManager {
    private const val TAG = "RemoteAppConfig"
    private const val PREFS_NAME = "remote_app_config_cache"
    private const val COLLECTION_APP_CONFIG = "app_config"
    private const val DOC_REMOTE_FLAGS = "remote_flags"
    private const val DOC_IN_APP_NOTICES = "in_app_notices"
    private const val DOC_SUPPORT_LINKS = "support_links"
    private const val DOC_DOMAIN_PRESETS = "domain_presets"

    private const val KEY_CACHE_VERSION = "cache_version"
    private const val CURRENT_CACHE_VERSION = 1
    private const val KEY_REMOTE_FLAGS_JSON = "remote_flags_json"
    private const val KEY_IN_APP_NOTICES_JSON = "in_app_notices_json"
    private const val KEY_SUPPORT_LINKS_JSON = "support_links_json"
    private const val KEY_DOMAIN_PRESETS_JSON = "domain_presets_json"
    private const val KEY_LAST_FETCHED_AT_MS = "last_fetched_at_ms"
    private const val KEY_LAST_FAILED_AT_MS = "last_failed_at_ms"
    private const val KEY_DISMISSED_NOTICE_IDS = "dismissed_notice_ids"
    private const val KEY_INTERSTITIAL_DAY_KEY = "interstitial_day_key"
    private const val KEY_INTERSTITIAL_DAY_COUNT = "interstitial_day_count"
    private const val FETCH_TIMEOUT_MS = 4_000L

    private val isHydrated = AtomicBoolean(false)
    private val isRefreshInFlight = AtomicBoolean(false)

    private val _remoteFlags = MutableStateFlow(RemoteFlagsConfig())
    val remoteFlags: StateFlow<RemoteFlagsConfig> = _remoteFlags.asStateFlow()

    private val _inAppNotices = MutableStateFlow(InAppNoticesConfig())
    val inAppNotices: StateFlow<InAppNoticesConfig> = _inAppNotices.asStateFlow()

    private val _supportLinks = MutableStateFlow(SupportLinksConfig())
    val supportLinks: StateFlow<SupportLinksConfig> = _supportLinks.asStateFlow()

    private val _domainPresets = MutableStateFlow(DomainPresetsConfig())
    val domainPresets: StateFlow<DomainPresetsConfig> = _domainPresets.asStateFlow()

    private val _dismissedNoticeIds = MutableStateFlow<Set<String>>(emptySet())
    val dismissedNoticeIds: StateFlow<Set<String>> = _dismissedNoticeIds.asStateFlow()

    @Volatile
    private var cachedFirstInstallTimeMs: Long = -1L

    /**
     * Loads cached remote config synchronously from SharedPreferences (<1ms, zero network).
     * Safe to invoke from Application.onCreate().
     */
    fun hydrate(context: Context) {
        if (!isHydrated.compareAndSet(false, true)) return
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val cacheVersion = prefs.getInt(KEY_CACHE_VERSION, 0)
            if (cacheVersion != CURRENT_CACHE_VERSION) {
                prefs.edit().putInt(KEY_CACHE_VERSION, CURRENT_CACHE_VERSION).apply()
            } else {
                _remoteFlags.value = RemoteAppConfigParser.parseRemoteFlagsJson(prefs.getString(KEY_REMOTE_FLAGS_JSON, null))
                _inAppNotices.value = RemoteAppConfigParser.parseInAppNoticesJson(prefs.getString(KEY_IN_APP_NOTICES_JSON, null))
                _supportLinks.value = RemoteAppConfigParser.parseSupportLinksJson(prefs.getString(KEY_SUPPORT_LINKS_JSON, null))
                _domainPresets.value = RemoteAppConfigParser.parseDomainPresetsJson(prefs.getString(KEY_DOMAIN_PRESETS_JSON, null))
                _dismissedNoticeIds.value = prefs.getStringSet(KEY_DISMISSED_NOTICE_IDS, emptySet())?.toSet().orEmpty()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to hydrate cached remote config: ${e.message}")
        }
    }

    /**
     * One-shot Firestore `.get(Source.SERVER)` fetch gated by 4-hour TTL and 15-minute backoff.
     * Never throws; silently preserves last cache or safe defaults.
     */
    suspend fun refreshIfDue(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext
        hydrate(appContext)
        if (!NetworkMonitor.hasAnyInternetConnection(appContext)) return

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nowMs = System.currentTimeMillis()
        val lastFetched = prefs.getLong(KEY_LAST_FETCHED_AT_MS, 0L)
        val lastFailed = prefs.getLong(KEY_LAST_FAILED_AT_MS, 0L)

        if (!RemoteAppConfigPolicy.shouldFetchRemoteConfig(nowMs, lastFetched, lastFailed, force)) {
            return
        }
        if (!isRefreshInFlight.compareAndSet(false, true)) return

        withContext(Dispatchers.IO) {
            try {
                val db = try {
                    FirebaseFirestore.getInstance()
                } catch (e: Exception) {
                    Log.w(TAG, "Firestore unavailable for remote config: ${e.message}")
                    prefs.edit().putLong(KEY_LAST_FAILED_AT_MS, System.currentTimeMillis()).apply()
                    return@withContext
                }

                var anyServerSuccess = false
                val editor = prefs.edit().putInt(KEY_CACHE_VERSION, CURRENT_CACHE_VERSION)

                // 1. remote_flags
                val flagsSnap = fetchDocSafely(db, DOC_REMOTE_FLAGS)
                if (flagsSnap.first) {
                    anyServerSuccess = true
                    val data = flagsSnap.second
                    if (data != null) {
                        val parsed = RemoteAppConfigParser.parseRemoteFlags(data)
                        _remoteFlags.value = parsed
                        editor.putString(KEY_REMOTE_FLAGS_JSON, parsed.toJsonString())
                        if (!RemoteAppConfigPolicy.canShowInterstitial(parsed, getFirstInstallTimeMs(appContext), System.currentTimeMillis(), getDailyInterstitialCount(appContext))) {
                            GeneralInterstitialAdManager.clearCachedAdOnRemoteDisable()
                        }
                    }
                }

                // 2. in_app_notices
                val noticesSnap = fetchDocSafely(db, DOC_IN_APP_NOTICES)
                if (noticesSnap.first) {
                    anyServerSuccess = true
                    val data = noticesSnap.second
                    if (data != null) {
                        val parsed = RemoteAppConfigParser.parseInAppNotices(data)
                        _inAppNotices.value = parsed
                        editor.putString(KEY_IN_APP_NOTICES_JSON, parsed.toJsonString())
                    }
                }

                // 3. support_links
                val linksSnap = fetchDocSafely(db, DOC_SUPPORT_LINKS)
                if (linksSnap.first) {
                    anyServerSuccess = true
                    val data = linksSnap.second
                    if (data != null) {
                        val parsed = RemoteAppConfigParser.parseSupportLinks(data)
                        _supportLinks.value = parsed
                        editor.putString(KEY_SUPPORT_LINKS_JSON, parsed.toJsonString())
                    }
                }

                // 4. domain_presets
                val presetsSnap = fetchDocSafely(db, DOC_DOMAIN_PRESETS)
                if (presetsSnap.first) {
                    anyServerSuccess = true
                    val data = presetsSnap.second
                    if (data != null) {
                        val parsed = RemoteAppConfigParser.parseDomainPresets(data)
                        _domainPresets.value = parsed
                        editor.putString(KEY_DOMAIN_PRESETS_JSON, parsed.toJsonString())
                    }
                }

                val finishedAt = System.currentTimeMillis()
                if (anyServerSuccess) {
                    // Mark TTL even when docs do not exist yet so missing docs don't spam Firestore
                    editor.putLong(KEY_LAST_FETCHED_AT_MS, finishedAt)
                    editor.putLong(KEY_LAST_FAILED_AT_MS, 0L)
                } else {
                    editor.putLong(KEY_LAST_FAILED_AT_MS, finishedAt)
                }
                editor.apply()
            } catch (e: Exception) {
                Log.w(TAG, "Remote config refresh skipped safely: ${e.message}")
                try {
                    prefs.edit().putLong(KEY_LAST_FAILED_AT_MS, System.currentTimeMillis()).apply()
                } catch (_: Exception) {
                    // Ignore storage error
                }
            } finally {
                isRefreshInFlight.set(false)
            }
        }
    }

    /**
     * Returns Pair(serverResponded, dataOrNullWhenMissing).
     * `serverResponded == false` indicates network timeout or PERMISSION_DENIED.
     */
    private suspend fun fetchDocSafely(
        db: FirebaseFirestore,
        docId: String
    ): Pair<Boolean, Map<String, Any?>?> {
        return try {
            val snap = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                db.collection(COLLECTION_APP_CONFIG)
                    .document(docId)
                    .get(Source.SERVER)
                    .await()
            } ?: return false to null
            if (snap.exists()) {
                true to snap.data
            } else {
                true to null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching app_config/$docId: ${e.message}")
            false to null
        }
    }

    fun dismissNotice(context: Context, noticeId: String) {
        val clean = noticeId.trim()
        if (clean.isEmpty()) return
        val appContext = context.applicationContext
        val updated = (_dismissedNoticeIds.value + clean).toList().takeLast(50).toSet()
        _dismissedNoticeIds.value = updated
        try {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(KEY_DISMISSED_NOTICE_IDS, updated)
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist dismissed notice id: ${e.message}")
        }
    }

    fun getFirstInstallTimeMs(context: Context): Long {
        val cached = cachedFirstInstallTimeMs
        if (cached >= 0L) return cached
        val resolved = try {
            val pkgInfo = context.applicationContext.packageManager.getPackageInfo(
                context.applicationContext.packageName,
                0
            )
            pkgInfo.firstInstallTime.coerceAtLeast(0L)
        } catch (_: Exception) {
            0L
        }
        cachedFirstInstallTimeMs = resolved
        return resolved
    }

    fun getDailyInterstitialCount(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val today = RemoteAppConfigPolicy.localDateKey(nowMs)
            val savedDay = prefs.getString(KEY_INTERSTITIAL_DAY_KEY, null)
            if (savedDay == today) prefs.getInt(KEY_INTERSTITIAL_DAY_COUNT, 0).coerceAtLeast(0) else 0
        } catch (_: Exception) {
            0
        }
    }

    /**
     * MUST only be invoked inside onAdShowedFullScreenContent() (actual impression).
     */
    fun recordInterstitialShown(context: Context, nowMs: Long = System.currentTimeMillis()) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val today = RemoteAppConfigPolicy.localDateKey(nowMs)
            val savedDay = prefs.getString(KEY_INTERSTITIAL_DAY_KEY, null)
            val nextCount = if (savedDay == today) {
                prefs.getInt(KEY_INTERSTITIAL_DAY_COUNT, 0).coerceAtLeast(0) + 1
            } else {
                1
            }
            prefs.edit()
                .putString(KEY_INTERSTITIAL_DAY_KEY, today)
                .putInt(KEY_INTERSTITIAL_DAY_COUNT, nextCount)
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to record interstitial impression count: ${e.message}")
        }
    }

    fun isBannerAdAllowed(): Boolean = RemoteAppConfigPolicy.isBannerAdAllowed(_remoteFlags.value)

    fun canShowInterstitialNow(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val appContext = context.applicationContext
        hydrate(appContext)
        return RemoteAppConfigPolicy.canShowInterstitial(
            flags = _remoteFlags.value,
            firstInstallTimeMs = getFirstInstallTimeMs(appContext),
            nowMs = nowMs,
            dailyShownCount = getDailyInterstitialCount(appContext, nowMs)
        )
    }

    fun interstitialCooldownMs(): Long {
        return _remoteFlags.value.interstitialCooldownSec.coerceIn(30, 3600) * 1000L
    }
}
