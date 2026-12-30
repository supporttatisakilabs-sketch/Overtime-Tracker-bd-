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
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Spark $0 Free Tier Smart-Read remote configuration manager for OT Admin ↔ Main App.
 *
 * Guarantees:
 * - ZERO realtime Firestore listeners.
 * - Manifest-gated reads via `app_config/sync_manifest` (1 read per 3-minute foreground TTL).
 * - Strict inequality (`!=`) on monotonic Long revision counters (never timestamp diffs).
 * - Lazy `!doc.exists()` fallback with 60-minute cooldown when manifest is absent.
 * - 24-hour full reconciliation + automatic re-fetch of corrupt/missing cached JSON.
 * - Exponential failure backoff: 5 → 15 → 30 min (reset on success).
 * - Single in-flight lock + 3-second manual "Check Again" debounce.
 * - Per-doc rev token saved ONLY AFTER that specific doc succeeds & serializes.
 */
object RemoteAppConfigManager {
    private const val TAG = "RemoteAppConfig"
    private const val PREFS_NAME = "remote_app_config_cache"
    private const val COLLECTION_APP_CONFIG = "app_config"
    private const val DOC_SYNC_MANIFEST = RemoteAppConfigPolicy.DOC_SYNC_MANIFEST
    private const val DOC_VERSION_CONTROL = RemoteAppConfigPolicy.DOC_VERSION_CONTROL
    private const val DOC_REMOTE_FLAGS = RemoteAppConfigPolicy.DOC_REMOTE_FLAGS
    private const val DOC_IN_APP_NOTICES = RemoteAppConfigPolicy.DOC_IN_APP_NOTICES
    private const val DOC_SUPPORT_LINKS = RemoteAppConfigPolicy.DOC_SUPPORT_LINKS
    private const val DOC_DOMAIN_PRESETS = RemoteAppConfigPolicy.DOC_DOMAIN_PRESETS

    private const val KEY_CACHE_VERSION = "cache_version"
    private const val CURRENT_CACHE_VERSION = 2

    private const val KEY_SYNC_MANIFEST_JSON = "sync_manifest_json"
    private const val KEY_REMOTE_FLAGS_JSON = "remote_flags_json"
    private const val KEY_IN_APP_NOTICES_JSON = "in_app_notices_json"
    private const val KEY_SUPPORT_LINKS_JSON = "support_links_json"
    private const val KEY_DOMAIN_PRESETS_JSON = "domain_presets_json"

    private const val KEY_REV_VERSION_CONTROL = "rev_version_control"
    private const val KEY_REV_REMOTE_FLAGS = "rev_remote_flags"
    private const val KEY_REV_IN_APP_NOTICES = "rev_in_app_notices"
    private const val KEY_REV_SUPPORT_LINKS = "rev_support_links"
    private const val KEY_REV_DOMAIN_PRESETS = "rev_domain_presets"

    private const val KEY_LAST_MANIFEST_CHECK_MS = "last_manifest_check_ms"
    private const val KEY_LAST_DIRECT_FALLBACK_MS = "last_direct_fallback_ms"
    private const val KEY_LAST_RECONCILE_MS = "last_reconcile_ms"
    private const val KEY_LAST_FAILED_AT_MS = "last_failed_at_ms"
    private const val KEY_CONSECUTIVE_FAILURES = "consecutive_failures"
    private const val KEY_DISMISSED_NOTICE_IDS = "dismissed_notice_ids"
    private const val KEY_INTERSTITIAL_DAY_KEY = "interstitial_day_key"
    private const val KEY_INTERSTITIAL_DAY_COUNT = "interstitial_day_count"
    private const val FETCH_TIMEOUT_MS = 4_000L

    private val isHydrated = AtomicBoolean(false)
    private val isRefreshInFlight = AtomicBoolean(false)
    private val lastManualCheckAtMs = AtomicLong(0L)

    private val _remoteFlags = MutableStateFlow(RemoteFlagsConfig())
    val remoteFlags: StateFlow<RemoteFlagsConfig> = _remoteFlags.asStateFlow()

    private val _inAppNotices = MutableStateFlow(InAppNoticesConfig())
    val inAppNotices: StateFlow<InAppNoticesConfig> = _inAppNotices.asStateFlow()

    private val _supportLinks = MutableStateFlow(SupportLinksConfig())
    val supportLinks: StateFlow<SupportLinksConfig> = _supportLinks.asStateFlow()

    private val _domainPresets = MutableStateFlow(DomainPresetsConfig())
    val domainPresets: StateFlow<DomainPresetsConfig> = _domainPresets.asStateFlow()

    private val _syncManifest = MutableStateFlow(SyncManifestConfig())
    val syncManifest: StateFlow<SyncManifestConfig> = _syncManifest.asStateFlow()

    private val _dismissedNoticeIds = MutableStateFlow<Set<String>>(emptySet())
    val dismissedNoticeIds: StateFlow<Set<String>> = _dismissedNoticeIds.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    @Volatile
    private var cachedFirstInstallTimeMs: Long = -1L

    /**
     * Loads cached remote config synchronously from SharedPreferences (<1ms, zero network).
     * Migrates v1 caches gracefully while preserving dismissed notice IDs and ad counters.
     */
    fun hydrate(context: Context) {
        if (!isHydrated.compareAndSet(false, true)) return
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val cacheVersion = prefs.getInt(KEY_CACHE_VERSION, 0)
            if (cacheVersion < CURRENT_CACHE_VERSION) {
                prefs.edit().putInt(KEY_CACHE_VERSION, CURRENT_CACHE_VERSION).apply()
            }
            _remoteFlags.value = RemoteAppConfigParser.parseRemoteFlagsJson(prefs.getString(KEY_REMOTE_FLAGS_JSON, null))
            _inAppNotices.value = RemoteAppConfigParser.parseInAppNoticesJson(prefs.getString(KEY_IN_APP_NOTICES_JSON, null))
            _supportLinks.value = RemoteAppConfigParser.parseSupportLinksJson(prefs.getString(KEY_SUPPORT_LINKS_JSON, null))
            _domainPresets.value = RemoteAppConfigParser.parseDomainPresetsJson(prefs.getString(KEY_DOMAIN_PRESETS_JSON, null))
            _syncManifest.value = RemoteAppConfigParser.parseSyncManifestJson(prefs.getString(KEY_SYNC_MANIFEST_JSON, null))
            _dismissedNoticeIds.value = prefs.getStringSet(KEY_DISMISSED_NOTICE_IDS, emptySet())?.toSet().orEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to hydrate cached remote config: ${e.message}")
        }
    }

    /**
     * One-shot manifest-gated Firestore `.get(Source.SERVER)` refresh.
     *
     * @param force True when invoked by the user tapping "Check Again" (applies 3s debounce
     *              and re-probes active internet).
     * @param triggerVersionCheck Optional callback invoked when `version_control_rev` changes;
     *                            must return true ONLY when a server read succeeded.
     */
    suspend fun refreshIfDue(
        context: Context,
        force: Boolean = false,
        triggerVersionCheck: (suspend () -> Boolean)? = null
    ) {
        val appContext = context.applicationContext
        hydrate(appContext)
        if (!NetworkMonitor.hasAnyInternetConnection(appContext)) return

        val nowMs = System.currentTimeMillis()
        if (force) {
            val prevManual = lastManualCheckAtMs.get()
            if (!RemoteAppConfigPolicy.isManualCheckAllowed(nowMs, prevManual)) {
                return
            }
            lastManualCheckAtMs.set(nowMs)
        }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastManifestCheck = prefs.getLong(KEY_LAST_MANIFEST_CHECK_MS, 0L)
        val lastFailed = prefs.getLong(KEY_LAST_FAILED_AT_MS, 0L)
        val consecutiveFailures = prefs.getInt(KEY_CONSECUTIVE_FAILURES, 0)

        if (!RemoteAppConfigPolicy.shouldCheckManifest(
                nowMs = nowMs,
                lastManifestCheckMs = lastManifestCheck,
                lastFailedAtMs = lastFailed,
                consecutiveFailures = consecutiveFailures,
                force = force
            )
        ) {
            return
        }
        if (!isRefreshInFlight.compareAndSet(false, true)) return
        _isChecking.value = true

        withContext(Dispatchers.IO) {
            try {
                if (force) {
                    val active = NetworkMonitor.probeActiveInternetNow(appContext)
                    if (!active) {
                        return@withContext
                    }
                }

                val db = try {
                    FirebaseFirestore.getInstance()
                } catch (e: Exception) {
                    Log.w(TAG, "Firestore unavailable for remote config: ${e.message}")
                    recordFailure(prefs)
                    return@withContext
                }

                val manifestSnap = fetchDocSafely(db, DOC_SYNC_MANIFEST)
                if (!manifestSnap.first) {
                    recordFailure(prefs)
                    return@withContext
                }

                val editor = prefs.edit().putInt(KEY_CACHE_VERSION, CURRENT_CACHE_VERSION)
                val checkFinishedAt = System.currentTimeMillis()

                // Case A: sync_manifest does not exist yet (OT Admin hasn't published once)
                val manifestData = manifestSnap.second
                if (manifestData == null) {
                    val lastDirect = prefs.getLong(KEY_LAST_DIRECT_FALLBACK_MS, 0L)
                    if (RemoteAppConfigPolicy.shouldRunDirectFallback(checkFinishedAt, lastDirect, force)) {
                        var anyDirectSuccess = false
                        for (docId in RemoteAppConfigPolicy.CONFIG_CONTENT_DOCS) {
                            if (fetchAndPersistContentDoc(db, appContext, editor, docId, revToPersist = null)) {
                                anyDirectSuccess = true
                            }
                        }
                        if (anyDirectSuccess) {
                            editor.putLong(KEY_LAST_DIRECT_FALLBACK_MS, checkFinishedAt)
                        }
                    }
                    editor
                        .putLong(KEY_LAST_MANIFEST_CHECK_MS, checkFinishedAt)
                        .putLong(KEY_LAST_FAILED_AT_MS, 0L)
                        .putInt(KEY_CONSECUTIVE_FAILURES, 0)
                        .apply()
                    return@withContext
                }

                // Case B: sync_manifest exists -> strict inequality diffing on Long rev tokens
                val remoteManifest = RemoteAppConfigParser.parseSyncManifest(manifestData)
                _syncManifest.value = remoteManifest
                editor.putString(KEY_SYNC_MANIFEST_JSON, remoteManifest.toJsonString())

                val cachedRevs = readCachedRevs(prefs)
                val jsonValidFlags = mapOf(
                    DOC_VERSION_CONTROL to true,
                    DOC_REMOTE_FLAGS to isValidJsonObject(prefs.getString(KEY_REMOTE_FLAGS_JSON, null)),
                    DOC_IN_APP_NOTICES to isValidJsonObject(prefs.getString(KEY_IN_APP_NOTICES_JSON, null)),
                    DOC_SUPPORT_LINKS to isValidJsonObject(prefs.getString(KEY_SUPPORT_LINKS_JSON, null)),
                    DOC_DOMAIN_PRESETS to isValidJsonObject(prefs.getString(KEY_DOMAIN_PRESETS_JSON, null))
                )
                val lastReconcile = prefs.getLong(KEY_LAST_RECONCILE_MS, 0L)
                val forceReconcile = RemoteAppConfigPolicy.shouldForceReconcile(checkFinishedAt, lastReconcile)

                val docsToFetch = RemoteAppConfigPolicy.resolveDocsToFetch(
                    remoteManifest = remoteManifest,
                    cachedRevs = cachedRevs,
                    jsonValidFlags = jsonValidFlags,
                    forceReconcile = forceReconcile
                )

                var allRequestedSucceeded = true
                for (docId in docsToFetch) {
                    val targetRev = remoteManifest.revForDoc(docId)
                    if (docId == DOC_VERSION_CONTROL) {
                        val versionOk = try {
                            if (triggerVersionCheck != null) {
                                triggerVersionCheck()
                            } else {
                                AppUpdateChecker.checkUpdateWithServerStatus(
                                    context = appContext,
                                    ignoreSnooze = false,
                                    forceCheck = true
                                ).first
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "version_control refresh failed: ${e.message}")
                            false
                        }
                        if (versionOk) {
                            editor.putLong(KEY_REV_VERSION_CONTROL, targetRev)
                        } else {
                            allRequestedSucceeded = false
                        }
                    } else {
                        val ok = fetchAndPersistContentDoc(db, appContext, editor, docId, revToPersist = targetRev)
                        if (!ok) allRequestedSucceeded = false
                    }
                }

                val finishedAt = System.currentTimeMillis()
                if (forceReconcile && allRequestedSucceeded) {
                    editor.putLong(KEY_LAST_RECONCILE_MS, finishedAt)
                }
                editor
                    .putLong(KEY_LAST_MANIFEST_CHECK_MS, finishedAt)
                    .putLong(KEY_LAST_FAILED_AT_MS, 0L)
                    .putInt(KEY_CONSECUTIVE_FAILURES, 0)
                    .apply()
            } catch (e: Exception) {
                Log.w(TAG, "Remote config refresh skipped safely: ${e.message}")
                try {
                    recordFailure(prefs)
                } catch (_: Exception) {
                    // Ignore storage error
                }
            } finally {
                _isChecking.value = false
                isRefreshInFlight.set(false)
            }
        }
    }

    private suspend fun fetchAndPersistContentDoc(
        db: FirebaseFirestore,
        appContext: Context,
        editor: android.content.SharedPreferences.Editor,
        docId: String,
        revToPersist: Long?
    ): Boolean {
        val snap = fetchDocSafely(db, docId)
        if (!snap.first) return false
        val data = snap.second
        try {
            if (data != null) {
                when (docId) {
                    DOC_REMOTE_FLAGS -> {
                        val parsed = RemoteAppConfigParser.parseRemoteFlags(data)
                        val serialized = parsed.toJsonString()
                        _remoteFlags.value = parsed
                        editor.putString(KEY_REMOTE_FLAGS_JSON, serialized)
                        if (!RemoteAppConfigPolicy.canShowInterstitial(
                                parsed,
                                getFirstInstallTimeMs(appContext),
                                System.currentTimeMillis(),
                                getDailyInterstitialCount(appContext)
                            )
                        ) {
                            GeneralInterstitialAdManager.clearCachedAdOnRemoteDisable()
                        }
                        if (!RemoteAppConfigPolicy.canShowRewardedAd(
                                parsed,
                                getFirstInstallTimeMs(appContext),
                                System.currentTimeMillis()
                            )
                        ) {
                            RewardedAdManager.clearCachedAdOnRemoteDisable()
                        }
                    }
                    DOC_IN_APP_NOTICES -> {
                        val parsed = RemoteAppConfigParser.parseInAppNotices(data)
                        val serialized = parsed.toJsonString()
                        _inAppNotices.value = parsed
                        editor.putString(KEY_IN_APP_NOTICES_JSON, serialized)
                    }
                    DOC_SUPPORT_LINKS -> {
                        val parsed = RemoteAppConfigParser.parseSupportLinks(data)
                        val serialized = parsed.toJsonString()
                        _supportLinks.value = parsed
                        editor.putString(KEY_SUPPORT_LINKS_JSON, serialized)
                    }
                    DOC_DOMAIN_PRESETS -> {
                        val parsed = RemoteAppConfigParser.parseDomainPresets(data)
                        val serialized = parsed.toJsonString()
                        _domainPresets.value = parsed
                        editor.putString(KEY_DOMAIN_PRESETS_JSON, serialized)
                    }
                }
            }
            if (revToPersist != null) {
                editor.putLong(revPrefKeyFor(docId), revToPersist)
            }
            return true
        } catch (e: Exception) {
            Log.w(TAG, "Failed persisting app_config/$docId: ${e.message}")
            return false
        }
    }

    private fun readCachedRevs(prefs: android.content.SharedPreferences): Map<String, Long> {
        val out = mutableMapOf<String, Long>()
        for (docId in RemoteAppConfigPolicy.ALL_MANIFEST_TRACKED_DOCS) {
            val key = revPrefKeyFor(docId)
            if (prefs.contains(key)) {
                out[docId] = prefs.getLong(key, -1L)
            }
        }
        return out
    }

    private fun revPrefKeyFor(docId: String): String = when (docId) {
        DOC_VERSION_CONTROL -> KEY_REV_VERSION_CONTROL
        DOC_REMOTE_FLAGS -> KEY_REV_REMOTE_FLAGS
        DOC_IN_APP_NOTICES -> KEY_REV_IN_APP_NOTICES
        DOC_SUPPORT_LINKS -> KEY_REV_SUPPORT_LINKS
        DOC_DOMAIN_PRESETS -> KEY_REV_DOMAIN_PRESETS
        else -> "rev_$docId"
    }

    private fun recordFailure(prefs: android.content.SharedPreferences) {
        val nextFailures = (prefs.getInt(KEY_CONSECUTIVE_FAILURES, 0) + 1).coerceAtMost(10)
        prefs.edit()
            .putLong(KEY_LAST_FAILED_AT_MS, System.currentTimeMillis())
            .putInt(KEY_CONSECUTIVE_FAILURES, nextFailures)
            .apply()
    }

    internal fun isValidJsonObject(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return try {
            JSONObject(raw)
            true
        } catch (_: Exception) {
            false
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

    fun canShowRewardedAdNow(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val appContext = context.applicationContext
        hydrate(appContext)
        return RemoteAppConfigPolicy.canShowRewardedAd(
            flags = _remoteFlags.value,
            firstInstallTimeMs = getFirstInstallTimeMs(appContext),
            nowMs = nowMs
        )
    }

    fun interstitialCooldownMs(): Long {
        return _remoteFlags.value.interstitialCooldownSec.coerceIn(30, 3600) * 1000L
    }
}
