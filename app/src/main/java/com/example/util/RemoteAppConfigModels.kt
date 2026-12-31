package com.example.util

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * R8-safe remote config models matching OT Admin (`com.overtime.bd.admin`)
 * exact Firestore document names, field names, and data types.
 *
 * Uses strictly manual parsing (zero reflection / zero Firestore object deserialization).
 */
data class RemoteFlagsConfig(
    val adsEnabled: Boolean = true,
    val bannerAdsEnabled: Boolean = true,
    val interstitialEnabled: Boolean = true,
    val nativeAdsEnabled: Boolean = false,
    val appOpenAdsEnabled: Boolean = false,
    val rewardedAdsEnabled: Boolean = false,
    val adCrisisKillSwitch: Boolean = false,
    val interstitialCooldownSec: Int = AdOrchestratorPolicy.DEFAULT_COOLDOWN_SEC,
    val maxInterstitialsPerDay: Int = AdOrchestratorPolicy.DEFAULT_MAX_INTERSTITIALS_PER_DAY,
    val maxInterstitialsPerSession: Int = AdOrchestratorPolicy.DEFAULT_MAX_INTERSTITIALS_PER_SESSION,
    val coldStartWarmupSec: Int = AdOrchestratorPolicy.DEFAULT_COLD_START_WARMUP_SEC,
    val rewardedShieldMinutes: Int = AdOrchestratorPolicy.DEFAULT_REWARDED_SHIELD_MINUTES,
    val appOpenCooldownHours: Int = 4,
    val newUserAdGraceDays: Int = AdOrchestratorPolicy.DEFAULT_NEW_USER_GRACE_DAYS,
    val maintenanceModeEnabled: Boolean = false,
    val maintenanceBannerEnabled: Boolean = false,
    val maintenanceStartUtc: String = "",
    val maintenanceEndUtc: String = "",
    val maintenanceBannerTexts: Map<String, String> = emptyMap(),
    val featureCloudSyncEnabled: Boolean = true,
    val featurePdfExportEnabled: Boolean = true,
    val featurePieceRateEnabled: Boolean = true
) {
    fun resolveMaintenanceBannerTextWithLang(langTag: String): Pair<String, String> {
        val tag = LanguageManager.resolveSupportedTag(langTag)
        val localized = maintenanceBannerTexts[tag]?.trim().orEmpty()
        if (localized.isNotEmpty()) return tag to localized
        val english = maintenanceBannerTexts["en"]?.trim().orEmpty()
        if (english.isNotEmpty()) return "en" to english
        val firstAvailable = maintenanceBannerTexts.entries.firstOrNull { it.value.isNotBlank() }
        return if (firstAvailable != null) {
            firstAvailable.key to firstAvailable.value.trim()
        } else {
            tag to ""
        }
    }

    fun resolveMaintenanceBannerText(langTag: String): String =
        resolveMaintenanceBannerTextWithLang(langTag).second

    fun isMaintenanceLockActive(nowMs: Long): Boolean {
        if (!maintenanceModeEnabled) return false
        return RemoteAppConfigParser.isWithinUtcWindow(
            nowMs = nowMs,
            startUtc = maintenanceStartUtc,
            endUtc = maintenanceEndUtc
        )
    }

    fun isMaintenanceSoftBannerActive(nowMs: Long): Boolean {
        if (maintenanceModeEnabled || !maintenanceBannerEnabled) return false
        return RemoteAppConfigParser.isWithinUtcWindow(
            nowMs = nowMs,
            startUtc = maintenanceStartUtc,
            endUtc = maintenanceEndUtc
        )
    }

    fun isMaintenanceBannerActive(nowMs: Long): Boolean {
        if (!maintenanceBannerEnabled && !maintenanceModeEnabled) return false
        return RemoteAppConfigParser.isWithinUtcWindow(
            nowMs = nowMs,
            startUtc = maintenanceStartUtc,
            endUtc = maintenanceEndUtc
        )
    }

    fun toJsonString(): String {
        return JSONObject().apply {
            put("ads_enabled", adsEnabled)
            put("banner_ads_enabled", bannerAdsEnabled)
            put("interstitial_enabled", interstitialEnabled)
            put("native_ads_enabled", nativeAdsEnabled)
            put("app_open_ads_enabled", appOpenAdsEnabled)
            put("rewarded_ads_enabled", rewardedAdsEnabled)
            put("ad_crisis_kill_switch", adCrisisKillSwitch)
            put("interstitial_cooldown_sec", interstitialCooldownSec)
            put("max_interstitials_per_day", maxInterstitialsPerDay)
            put("max_interstitials_per_session", maxInterstitialsPerSession)
            put("cold_start_warmup_sec", coldStartWarmupSec)
            put("rewarded_shield_minutes", rewardedShieldMinutes)
            put("app_open_cooldown_hours", appOpenCooldownHours)
            put("new_user_ad_grace_days", newUserAdGraceDays)
            put("maintenance_mode_enabled", maintenanceModeEnabled)
            put("maintenance_banner_enabled", maintenanceBannerEnabled)
            put("maintenance_start_utc", maintenanceStartUtc)
            put("maintenance_end_utc", maintenanceEndUtc)
            for (tag in LanguageManager.SUPPORTED_LANG_TAGS) {
                val txt = maintenanceBannerTexts[tag]
                if (!txt.isNullOrBlank()) {
                    put("maintenance_banner_text_$tag", txt)
                }
            }
            put("feature_cloud_sync_enabled", featureCloudSyncEnabled)
            put("feature_pdf_export_enabled", featurePdfExportEnabled)
            put("feature_piece_rate_enabled", featurePieceRateEnabled)
        }.toString()
    }
}

enum class NoticeDisplayMode(val wireValue: String) {
    BANNER("banner"),
    DIALOG("dialog"),
    FULLSCREEN_BLOCKING("fullscreen_blocking");

    companion object {
        fun resolveDisplayMode(rawMode: String?, rawDismissible: Boolean): NoticeDisplayMode {
            return when (rawMode?.trim()?.lowercase(Locale.US)) {
                "fullscreen_blocking" -> FULLSCREEN_BLOCKING
                "dialog" -> DIALOG
                "banner" -> BANNER
                else -> if (!rawDismissible) DIALOG else BANNER
            }
        }
    }
}

data class SyncManifestConfig(
    val versionControlRev: Long = 0L,
    val remoteFlagsRev: Long = 0L,
    val inAppNoticesRev: Long = 0L,
    val supportLinksRev: Long = 0L,
    val domainPresetsRev: Long = 0L,
    val globalRev: Long = 0L,
    val updatedAtMs: Long = 0L,
    val updatedBy: String = ""
) {
    fun revForDoc(docId: String): Long = when (docId) {
        RemoteAppConfigPolicy.DOC_VERSION_CONTROL -> versionControlRev
        RemoteAppConfigPolicy.DOC_REMOTE_FLAGS -> remoteFlagsRev
        RemoteAppConfigPolicy.DOC_IN_APP_NOTICES -> inAppNoticesRev
        RemoteAppConfigPolicy.DOC_SUPPORT_LINKS -> supportLinksRev
        RemoteAppConfigPolicy.DOC_DOMAIN_PRESETS -> domainPresetsRev
        else -> 0L
    }

    fun toJsonString(): String {
        return JSONObject().apply {
            put("version_control_rev", versionControlRev)
            put("remote_flags_rev", remoteFlagsRev)
            put("in_app_notices_rev", inAppNoticesRev)
            put("support_links_rev", supportLinksRev)
            put("domain_presets_rev", domainPresetsRev)
            put("global_rev", globalRev)
            put("updated_at_ms", updatedAtMs)
            put("updated_by", updatedBy)
        }.toString()
    }
}

data class InAppNoticeItem(
    val id: String,
    val severity: String = "info",
    val displayMode: NoticeDisplayMode = NoticeDisplayMode.BANNER,
    val enabled: Boolean = true,
    val dismissible: Boolean = true,
    val targetMinVersion: Int = 1,
    val targetMaxVersion: Int = 999_999,
    val startUtc: String = "",
    val endUtc: String = "",
    val titles: Map<String, String> = emptyMap(),
    val bodies: Map<String, String> = emptyMap(),
    val ctaLabel: String = "",
    val ctaUrl: String = ""
) {
    /**
     * Enforces non-dismissible behavior for fullscreen blocking notices regardless of
     * what the raw `dismissible` flag carries.
     */
    val effectiveDismissible: Boolean
        get() = if (displayMode == NoticeDisplayMode.FULLSCREEN_BLOCKING) false else dismissible

    fun resolveTitleWithLang(langTag: String): Pair<String, String> {
        return resolveLocalizedEntry(titles, langTag)
    }

    fun resolveBodyWithLang(langTag: String): Pair<String, String> {
        return resolveLocalizedEntry(bodies, langTag)
    }

    fun resolveTitle(langTag: String): String = resolveTitleWithLang(langTag).second

    fun resolveBody(langTag: String): String = resolveBodyWithLang(langTag).second

    fun resolvedContentLanguage(langTag: String): String {
        val (titleLang, titleText) = resolveTitleWithLang(langTag)
        val (bodyLang, bodyText) = resolveBodyWithLang(langTag)
        return when {
            titleText.isNotEmpty() -> titleLang
            bodyText.isNotEmpty() -> bodyLang
            else -> LanguageManager.resolveSupportedTag(langTag)
        }
    }

    fun safeCtaUrl(): String? = RemoteAppConfigParser.sanitizeHttpsUrl(ctaUrl)

    fun isVisibleFor(
        versionCode: Int,
        nowMs: Long,
        dismissedIds: Set<String>,
        isInternetActive: Boolean = true
    ): Boolean {
        if (!enabled) return false
        if (displayMode == NoticeDisplayMode.FULLSCREEN_BLOCKING) {
            // Mandatory offline bypass: never block offline users.
            if (!isInternetActive) return false
            // Fullscreen blocking notices are never suppressed by dismissedIds.
        } else if (effectiveDismissible && id in dismissedIds) {
            return false
        }
        if (versionCode < targetMinVersion || versionCode > targetMaxVersion) return false
        if (!RemoteAppConfigParser.isWithinUtcWindow(nowMs, startUtc, endUtc)) return false
        return titles.values.any { it.isNotBlank() } || bodies.values.any { it.isNotBlank() }
    }

    private fun resolveLocalizedEntry(map: Map<String, String>, langTag: String): Pair<String, String> {
        val tag = LanguageManager.resolveSupportedTag(langTag)
        val localized = map[tag]?.trim().orEmpty()
        if (localized.isNotEmpty()) return tag to localized
        val english = map["en"]?.trim().orEmpty()
        if (english.isNotEmpty()) return "en" to english
        val firstAvailable = map.entries.firstOrNull { it.value.isNotBlank() }
        return if (firstAvailable != null) {
            firstAvailable.key to firstAvailable.value.trim()
        } else {
            tag to ""
        }
    }
}

data class ResolvedInAppNotices(
    val blockingNotice: InAppNoticeItem? = null,
    val dialogNotice: InAppNoticeItem? = null,
    val bannerNotices: List<InAppNoticeItem> = emptyList()
)

object NoticePriorityResolver {
    private fun severityRank(severity: String): Int = when (severity.lowercase(Locale.US)) {
        "critical" -> 3
        "warning" -> 2
        else -> 1
    }

    fun resolve(
        notices: List<InAppNoticeItem>,
        versionCode: Int,
        nowMs: Long,
        dismissedIds: Set<String>,
        isInternetActive: Boolean
    ): ResolvedInAppNotices {
        val visible = notices.filter {
            it.isVisibleFor(
                versionCode = versionCode,
                nowMs = nowMs,
                dismissedIds = dismissedIds,
                isInternetActive = isInternetActive
            )
        }
        val blockingNotice = visible
            .filter { it.displayMode == NoticeDisplayMode.FULLSCREEN_BLOCKING }
            .maxByOrNull { severityRank(it.severity) }

        val dialogNotice = visible
            .filter { it.displayMode == NoticeDisplayMode.DIALOG }
            .maxByOrNull { severityRank(it.severity) }

        val bannerNotices = visible
            .filter { it.displayMode == NoticeDisplayMode.BANNER }
            .sortedByDescending { severityRank(it.severity) }

        return ResolvedInAppNotices(
            blockingNotice = blockingNotice,
            dialogNotice = dialogNotice,
            bannerNotices = bannerNotices
        )
    }
}

data class InAppNoticesConfig(
    val notices: List<InAppNoticeItem> = emptyList(),
    val activeCount: Int = 0
) {
    fun toJsonString(): String {
        val arr = JSONArray()
        notices.take(RemoteAppConfigParser.MAX_IN_APP_NOTICES).forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("severity", item.severity)
                put("display_mode", item.displayMode.wireValue)
                put("enabled", item.enabled)
                put("dismissible", item.effectiveDismissible)
                put("target_min_version", item.targetMinVersion)
                put("target_max_version", item.targetMaxVersion)
                put("start_utc", item.startUtc)
                put("end_utc", item.endUtc)
                put("titles", JSONObject().apply {
                    item.titles.forEach { (k, v) -> put(k, v) }
                })
                put("bodies", JSONObject().apply {
                    item.bodies.forEach { (k, v) -> put(k, v) }
                })
                put("cta_label", item.ctaLabel)
                put("cta_url", item.ctaUrl)
            }
            arr.put(obj)
        }
        return JSONObject().apply {
            put("notices_json", arr.toString())
            put("active_count", activeCount)
        }.toString()
    }
}

data class InAppNoticesParseResult(
    val config: InAppNoticesConfig,
    val isValid: Boolean
)

data class SupportLinksConfig(
    val supportWhatsappUrl: String = "",
    val supportTelegramUrl: String = "",
    val facebookPageUrl: String = "",
    val youtubeTutorialUrl: String = "",
    val privacyPolicyUrl: String = "",
    val termsUrl: String = "",
    val faqUrl: String = "",
    val supportEmail: String = ""
) {
    fun effectiveWhatsappUrl(fallback: String): String =
        RemoteAppConfigParser.sanitizeHttpsUrl(supportWhatsappUrl) ?: fallback

    fun effectivePrivacyPolicyUrl(fallback: String): String =
        RemoteAppConfigParser.sanitizeHttpsUrl(privacyPolicyUrl) ?: fallback

    fun safeTelegramUrl(): String? = RemoteAppConfigParser.sanitizeHttpsUrl(supportTelegramUrl)
    fun safeFacebookUrl(): String? = RemoteAppConfigParser.sanitizeHttpsUrl(facebookPageUrl)
    fun safeYoutubeUrl(): String? = RemoteAppConfigParser.sanitizeHttpsUrl(youtubeTutorialUrl)
    fun safeTermsUrl(): String? = RemoteAppConfigParser.sanitizeHttpsUrl(termsUrl)
    fun safeFaqUrl(): String? = RemoteAppConfigParser.sanitizeHttpsUrl(faqUrl)
    fun safeSupportEmail(): String? = RemoteAppConfigParser.sanitizeEmail(supportEmail)

    fun toJsonString(): String {
        return JSONObject().apply {
            put("support_whatsapp_url", supportWhatsappUrl)
            put("support_telegram_url", supportTelegramUrl)
            put("facebook_page_url", facebookPageUrl)
            put("youtube_tutorial_url", youtubeTutorialUrl)
            put("privacy_policy_url", privacyPolicyUrl)
            put("terms_url", termsUrl)
            put("faq_url", faqUrl)
            put("support_email", supportEmail)
        }.toString()
    }
}

data class DomainPresetsConfig(
    val defaultOvertimeMultipliersCsv: String = "1.5, 2.0, 2.5",
    val defaultBackupReminderDays: Int = 7,
    val currencyDefaultsCsv: String = "BDT, INR, SAR, AED, MYR",
    val holidayNotesJson: String = "{}"
) {
    fun toJsonString(): String {
        return JSONObject().apply {
            put("default_overtime_multipliers_csv", defaultOvertimeMultipliersCsv)
            put("default_backup_reminder_days", defaultBackupReminderDays)
            put("currency_defaults_csv", currencyDefaultsCsv)
            put("holiday_notes_json", holidayNotesJson)
        }.toString()
    }
}

object RemoteAppConfigParser {
    const val MAX_IN_APP_NOTICES = 10
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

    private fun readBool(map: Map<String, Any?>, key: String, default: Boolean): Boolean {
        return when (val v = map[key]) {
            is Boolean -> v
            is Number -> v.toInt() == 1
            is String -> when (v.trim().lowercase(Locale.US)) {
                "true", "1" -> true
                "false", "0" -> false
                else -> default
            }
            else -> default
        }
    }

    private fun readInt(
        map: Map<String, Any?>,
        key: String,
        default: Int,
        min: Int = Int.MIN_VALUE,
        max: Int = Int.MAX_VALUE
    ): Int {
        val raw = when (val v = map[key]) {
            is Number -> v.toLong()
            is String -> v.trim().toLongOrNull() ?: default.toLong()
            else -> default.toLong()
        }
        return raw.coerceIn(min.toLong(), max.toLong()).toInt()
    }

    private fun readLong(
        map: Map<String, Any?>,
        key: String,
        default: Long = 0L,
        min: Long = 0L
    ): Long {
        val raw = when (val v = map[key]) {
            is Number -> v.toLong()
            is String -> v.trim().toLongOrNull() ?: default
            else -> default
        }
        return raw.coerceAtLeast(min)
    }

    private fun readString(map: Map<String, Any?>, key: String, default: String = ""): String {
        val raw = (map[key] as? String)?.trim() ?: return default
        return stripControlChars(raw)
    }

    private fun stripControlChars(input: String): String {
        return input.filter { ch -> ch == '\n' || ch == '\t' || ch.code >= 0x20 }.trim()
    }

    fun sanitizeHttpsUrl(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return try {
            val uri = URI(clean)
            val scheme = uri.scheme?.lowercase(Locale.US)
            val host = uri.host
            if (scheme == "https" && !host.isNullOrBlank()) clean else null
        } catch (_: Exception) {
            null
        }
    }

    fun sanitizeEmail(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > 254) return null
        return if (EMAIL_REGEX.matches(clean)) clean else null
    }

    /**
     * API 24+-safe ISO-8601 UTC timestamp parser (no java.time required).
     */
    fun parseIsoUtcMillis(raw: String?): Long? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = sdf.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        return null
    }

    fun isWithinUtcWindow(nowMs: Long, startUtc: String, endUtc: String): Boolean {
        val cleanStart = startUtc.trim()
        val cleanEnd = endUtc.trim()
        val startMs = parseIsoUtcMillis(cleanStart)
        val endMs = parseIsoUtcMillis(cleanEnd)
        // Malformed non-blank timestamp fails closed so broken windows never lock/linger indefinitely.
        if (cleanStart.isNotEmpty() && startMs == null) return false
        if (cleanEnd.isNotEmpty() && endMs == null) return false
        if (startMs != null && endMs != null && startMs > endMs) {
            // Inverted window: treat safely as inactive rather than locking indefinitely
            return false
        }
        if (startMs != null && nowMs < startMs) return false
        if (endMs != null && nowMs > endMs) return false
        return true
    }

    fun parseRemoteFlags(data: Map<String, Any?>): RemoteFlagsConfig {
        val texts = mutableMapOf<String, String>()
        for (tag in LanguageManager.SUPPORTED_LANG_TAGS) {
            val txt = readString(data, "maintenance_banner_text_$tag")
            if (txt.isNotEmpty()) texts[tag] = txt
        }
        return RemoteFlagsConfig(
            adsEnabled = readBool(data, "ads_enabled", true),
            bannerAdsEnabled = readBool(data, "banner_ads_enabled", true),
            interstitialEnabled = readBool(data, "interstitial_enabled", true),
            nativeAdsEnabled = readBool(data, "native_ads_enabled", false),
            appOpenAdsEnabled = readBool(data, "app_open_ads_enabled", false),
            rewardedAdsEnabled = readBool(data, "rewarded_ads_enabled", false),
            adCrisisKillSwitch = readBool(data, "ad_crisis_kill_switch", false),
            interstitialCooldownSec = readInt(
                data,
                "interstitial_cooldown_sec",
                AdOrchestratorPolicy.DEFAULT_COOLDOWN_SEC,
                min = AdOrchestratorPolicy.MIN_REMOTE_COOLDOWN_SEC,
                max = AdOrchestratorPolicy.MAX_REMOTE_COOLDOWN_SEC
            ),
            maxInterstitialsPerDay = readInt(
                data,
                "max_interstitials_per_day",
                AdOrchestratorPolicy.DEFAULT_MAX_INTERSTITIALS_PER_DAY,
                min = 0,
                max = AdOrchestratorPolicy.MAX_REMOTE_INTERSTITIALS_PER_DAY
            ),
            maxInterstitialsPerSession = readInt(
                data,
                "max_interstitials_per_session",
                AdOrchestratorPolicy.DEFAULT_MAX_INTERSTITIALS_PER_SESSION,
                min = 0,
                max = AdOrchestratorPolicy.MAX_REMOTE_INTERSTITIALS_PER_SESSION
            ),
            coldStartWarmupSec = readInt(
                data,
                "cold_start_warmup_sec",
                AdOrchestratorPolicy.DEFAULT_COLD_START_WARMUP_SEC,
                min = 0,
                max = AdOrchestratorPolicy.MAX_COLD_START_WARMUP_SEC
            ),
            rewardedShieldMinutes = readInt(
                data,
                "rewarded_shield_minutes",
                AdOrchestratorPolicy.DEFAULT_REWARDED_SHIELD_MINUTES,
                min = 0,
                max = AdOrchestratorPolicy.MAX_REWARDED_SHIELD_MINUTES
            ),
            appOpenCooldownHours = readInt(data, "app_open_cooldown_hours", 4, min = 1, max = 72),
            newUserAdGraceDays = readInt(
                data,
                "new_user_ad_grace_days",
                AdOrchestratorPolicy.DEFAULT_NEW_USER_GRACE_DAYS,
                min = 0,
                max = 30
            ),
            maintenanceModeEnabled = readBool(data, "maintenance_mode_enabled", false),
            maintenanceBannerEnabled = readBool(data, "maintenance_banner_enabled", false),
            maintenanceStartUtc = readString(data, "maintenance_start_utc"),
            maintenanceEndUtc = readString(data, "maintenance_end_utc"),
            maintenanceBannerTexts = texts,
            featureCloudSyncEnabled = readBool(data, "feature_cloud_sync_enabled", true),
            featurePdfExportEnabled = readBool(data, "feature_pdf_export_enabled", true),
            featurePieceRateEnabled = readBool(data, "feature_piece_rate_enabled", true)
        )
    }

    fun parseRemoteFlagsJson(rawJson: String?): RemoteFlagsConfig {
        if (rawJson.isNullOrBlank()) return RemoteFlagsConfig()
        return try {
            parseRemoteFlags(jsonObjectToMap(JSONObject(rawJson)))
        } catch (_: Exception) {
            RemoteFlagsConfig()
        }
    }

    fun parseInAppNoticesResult(data: Map<String, Any?>): InAppNoticesParseResult {
        val rawValue = data["notices_json"]
        if (rawValue == null) {
            return InAppNoticesParseResult(
                config = InAppNoticesConfig(notices = emptyList(), activeCount = 0),
                isValid = true
            )
        }
        if (rawValue !is String) {
            return InAppNoticesParseResult(
                config = InAppNoticesConfig(),
                isValid = false
            )
        }
        val clean = stripControlChars(rawValue)
        if (clean.isEmpty()) {
            return InAppNoticesParseResult(
                config = InAppNoticesConfig(notices = emptyList(), activeCount = 0),
                isValid = true
            )
        }
        return try {
            // Validate strictly that notices_json is a JSON array before accepting.
            JSONArray(clean)
            val items = parseNoticesJsonArray(clean)
            val activeCount = readInt(data, "active_count", items.count { it.enabled }, min = 0, max = MAX_IN_APP_NOTICES)
            InAppNoticesParseResult(
                config = InAppNoticesConfig(notices = items, activeCount = activeCount),
                isValid = true
            )
        } catch (_: Exception) {
            InAppNoticesParseResult(
                config = InAppNoticesConfig(),
                isValid = false
            )
        }
    }

    fun parseInAppNotices(data: Map<String, Any?>): InAppNoticesConfig {
        return parseInAppNoticesResult(data).config
    }

    fun parseInAppNoticesJson(rawJson: String?): InAppNoticesConfig {
        if (rawJson.isNullOrBlank()) return InAppNoticesConfig()
        return try {
            parseInAppNotices(jsonObjectToMap(JSONObject(rawJson)))
        } catch (_: Exception) {
            InAppNoticesConfig()
        }
    }

    fun parseNoticesJsonArray(rawArrayJson: String?): List<InAppNoticeItem> {
        if (rawArrayJson.isNullOrBlank()) return emptyList()
        val arr = try {
            JSONArray(rawArrayJson)
        } catch (_: Exception) {
            return emptyList()
        }
        val result = mutableListOf<InAppNoticeItem>()
        val seenIds = mutableSetOf<String>()
        val limit = arr.length()
        for (i in 0 until limit) {
            if (result.size >= MAX_IN_APP_NOTICES) break
            try {
                val obj = arr.optJSONObject(i) ?: continue
                val id = stripControlChars(obj.optString("id", ""))
                if (id.isEmpty() || !seenIds.add(id)) continue

                val rawSeverity = obj.optString("severity", "info").trim().lowercase(Locale.US)
                val severity = if (rawSeverity in setOf("info", "warning", "critical")) rawSeverity else "info"
                val rawDismissible = obj.optBoolean("dismissible", true)
                val rawDisplayMode = obj.optString("display_mode", "")
                val displayMode = NoticeDisplayMode.resolveDisplayMode(rawDisplayMode, rawDismissible)

                val minVer = obj.optInt("target_min_version", 1).coerceAtLeast(1)
                val maxVer = obj.optInt("target_max_version", 999_999).let { if (it < minVer) minVer else it }

                val titles = readLangMap(obj.optJSONObject("titles"))
                val bodies = readLangMap(obj.optJSONObject("bodies"))

                result.add(
                    InAppNoticeItem(
                        id = id,
                        severity = severity,
                        displayMode = displayMode,
                        enabled = obj.optBoolean("enabled", true),
                        dismissible = rawDismissible,
                        targetMinVersion = minVer,
                        targetMaxVersion = maxVer,
                        startUtc = stripControlChars(obj.optString("start_utc", "")),
                        endUtc = stripControlChars(obj.optString("end_utc", "")),
                        titles = titles,
                        bodies = bodies,
                        ctaLabel = stripControlChars(obj.optString("cta_label", "")),
                        ctaUrl = stripControlChars(obj.optString("cta_url", ""))
                    )
                )
            } catch (_: Exception) {
                // Skip malformed entry individually so valid notices continue working
            }
        }
        return result
    }

    private fun readLangMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = mutableMapOf<String, String>()
        for (tag in LanguageManager.SUPPORTED_LANG_TAGS) {
            val value = stripControlChars(obj.optString(tag, ""))
            if (value.isNotEmpty()) out[tag] = value
        }
        return out
    }

    fun parseSupportLinks(data: Map<String, Any?>): SupportLinksConfig {
        return SupportLinksConfig(
            supportWhatsappUrl = readString(data, "support_whatsapp_url"),
            supportTelegramUrl = readString(data, "support_telegram_url"),
            facebookPageUrl = readString(data, "facebook_page_url"),
            youtubeTutorialUrl = readString(data, "youtube_tutorial_url"),
            privacyPolicyUrl = readString(data, "privacy_policy_url"),
            termsUrl = readString(data, "terms_url"),
            faqUrl = readString(data, "faq_url"),
            supportEmail = readString(data, "support_email")
        )
    }

    fun parseSupportLinksJson(rawJson: String?): SupportLinksConfig {
        if (rawJson.isNullOrBlank()) return SupportLinksConfig()
        return try {
            parseSupportLinks(jsonObjectToMap(JSONObject(rawJson)))
        } catch (_: Exception) {
            SupportLinksConfig()
        }
    }

    fun parseDomainPresets(data: Map<String, Any?>): DomainPresetsConfig {
        val rawHoliday = readString(data, "holiday_notes_json", "{}").ifEmpty { "{}" }
        val safeHoliday = try {
            JSONObject(rawHoliday).toString()
        } catch (_: Exception) {
            "{}"
        }
        val multipliersCsv = readString(data, "default_overtime_multipliers_csv")
            .ifEmpty { readString(data, "overtime_multipliers_csv") }
            .ifEmpty { "1.5, 2.0, 2.5" }
        return DomainPresetsConfig(
            defaultOvertimeMultipliersCsv = multipliersCsv,
            defaultBackupReminderDays = readInt(data, "default_backup_reminder_days", 7, min = 1, max = 90),
            currencyDefaultsCsv = readString(data, "currency_defaults_csv", "BDT, INR, SAR, AED, MYR")
                .ifEmpty { "BDT, INR, SAR, AED, MYR" },
            holidayNotesJson = safeHoliday
        )
    }

    fun parseDomainPresetsJson(rawJson: String?): DomainPresetsConfig {
        if (rawJson.isNullOrBlank()) return DomainPresetsConfig()
        return try {
            parseDomainPresets(jsonObjectToMap(JSONObject(rawJson)))
        } catch (_: Exception) {
            DomainPresetsConfig()
        }
    }

    fun parseSyncManifest(data: Map<String, Any?>): SyncManifestConfig {
        return SyncManifestConfig(
            versionControlRev = readLong(data, "version_control_rev", 0L),
            remoteFlagsRev = readLong(data, "remote_flags_rev", 0L),
            inAppNoticesRev = readLong(data, "in_app_notices_rev", 0L),
            supportLinksRev = readLong(data, "support_links_rev", 0L),
            domainPresetsRev = readLong(data, "domain_presets_rev", 0L),
            globalRev = readLong(data, "global_rev", 0L),
            updatedAtMs = readLong(data, "updated_at_ms", 0L),
            updatedBy = readString(data, "updated_by")
        )
    }

    fun parseSyncManifestJson(rawJson: String?): SyncManifestConfig {
        if (rawJson.isNullOrBlank()) return SyncManifestConfig()
        return try {
            parseSyncManifest(jsonObjectToMap(JSONObject(rawJson)))
        } catch (_: Exception) {
            SyncManifestConfig()
        }
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            map[k] = if (v == JSONObject.NULL) null else v
        }
        return map
    }
}

object RemoteAppConfigPolicy {
    const val DOC_SYNC_MANIFEST = "sync_manifest"
    const val DOC_VERSION_CONTROL = "version_control"
    const val DOC_REMOTE_FLAGS = "remote_flags"
    const val DOC_IN_APP_NOTICES = "in_app_notices"
    const val DOC_SUPPORT_LINKS = "support_links"
    const val DOC_DOMAIN_PRESETS = "domain_presets"

    val CONFIG_CONTENT_DOCS = listOf(
        DOC_REMOTE_FLAGS,
        DOC_IN_APP_NOTICES,
        DOC_SUPPORT_LINKS,
        DOC_DOMAIN_PRESETS
    )

    val ALL_MANIFEST_TRACKED_DOCS = listOf(
        DOC_VERSION_CONTROL,
        DOC_REMOTE_FLAGS,
        DOC_IN_APP_NOTICES,
        DOC_SUPPORT_LINKS,
        DOC_DOMAIN_PRESETS
    )

    const val CACHE_TTL_MS = 4L * 60L * 60L * 1000L // Legacy 4-hour full fallback TTL
    const val FAILURE_BACKOFF_MS = 15L * 60L * 1000L // Legacy 15-minute backoff reference
    const val FOREGROUND_MANIFEST_TTL_MS = 3L * 60L * 1000L // 3 minutes (Smart Read manifest check)
    const val DIRECT_FALLBACK_COOLDOWN_MS = 60L * 60L * 1000L // 60 minutes when manifest does not exist
    const val RECONCILE_INTERVAL_MS = 24L * 60L * 60L * 1000L // 24 hours reconciliation
    const val CHECK_AGAIN_DEBOUNCE_MS = 3_000L // 3-second manual button debounce
    val FAILURE_BACKOFF_SCHEDULE_MS = longArrayOf(
        5L * 60L * 1000L,
        15L * 60L * 1000L,
        30L * 60L * 1000L
    )
    private const val MS_PER_DAY = 24L * 60L * 60L * 1000L

    fun shouldFetchRemoteConfig(
        nowMs: Long,
        lastFetchedAtMs: Long,
        lastFailedAtMs: Long,
        force: Boolean = false
    ): Boolean {
        if (force) return true
        if (lastFailedAtMs > 0L && (nowMs - lastFailedAtMs) in 0L until FAILURE_BACKOFF_MS) {
            return false
        }
        if (lastFetchedAtMs <= 0L) return true
        val ageMs = nowMs - lastFetchedAtMs
        return ageMs < 0L || ageMs >= CACHE_TTL_MS
    }

    fun computeFailureBackoffMs(consecutiveFailures: Int): Long {
        if (consecutiveFailures <= 0) return 0L
        val idx = (consecutiveFailures - 1).coerceIn(0, FAILURE_BACKOFF_SCHEDULE_MS.lastIndex)
        return FAILURE_BACKOFF_SCHEDULE_MS[idx]
    }

    fun shouldCheckManifest(
        nowMs: Long,
        lastManifestCheckMs: Long,
        lastFailedAtMs: Long,
        consecutiveFailures: Int,
        force: Boolean = false
    ): Boolean {
        if (force) return true
        val backoffMs = computeFailureBackoffMs(consecutiveFailures)
        if (backoffMs > 0L && lastFailedAtMs > 0L) {
            val failElapsed = nowMs - lastFailedAtMs
            if (failElapsed in 0L until backoffMs) return false
        }
        if (lastManifestCheckMs <= 0L) return true
        val ageMs = nowMs - lastManifestCheckMs
        return ageMs < 0L || ageMs >= FOREGROUND_MANIFEST_TTL_MS
    }

    fun shouldRunDirectFallback(
        nowMs: Long,
        lastDirectFallbackMs: Long,
        force: Boolean = false
    ): Boolean {
        if (force) return true
        if (lastDirectFallbackMs <= 0L) return true
        val ageMs = nowMs - lastDirectFallbackMs
        return ageMs < 0L || ageMs >= DIRECT_FALLBACK_COOLDOWN_MS
    }

    fun shouldForceReconcile(nowMs: Long, lastReconcileMs: Long): Boolean {
        if (lastReconcileMs <= 0L) return true
        val ageMs = nowMs - lastReconcileMs
        return ageMs < 0L || ageMs >= RECONCILE_INTERVAL_MS
    }

    fun isManualCheckAllowed(nowMs: Long, lastManualCheckMs: Long): Boolean {
        if (lastManualCheckMs <= 0L) return true
        val elapsed = nowMs - lastManualCheckMs
        return elapsed < 0L || elapsed >= CHECK_AGAIN_DEBOUNCE_MS
    }

    /**
     * Resolves which documents must be fetched from Firestore using strict inequality
     * (`remoteRev != cachedRev`) on monotonic Long counters, never timestamps.
     * Also forces re-fetch if a cached JSON payload is missing/corrupt or 24h reconcile is due.
     */
    fun resolveDocsToFetch(
        remoteManifest: SyncManifestConfig,
        cachedRevs: Map<String, Long>,
        jsonValidFlags: Map<String, Boolean>,
        forceReconcile: Boolean
    ): Set<String> {
        val toFetch = linkedSetOf<String>()
        for (docId in ALL_MANIFEST_TRACKED_DOCS) {
            val remoteRev = remoteManifest.revForDoc(docId)
            val cachedRev = cachedRevs[docId]
            val jsonValid = jsonValidFlags[docId] ?: true
            when {
                forceReconcile -> toFetch.add(docId)
                !jsonValid -> toFetch.add(docId)
                cachedRev == null -> toFetch.add(docId)
                remoteRev != cachedRev -> toFetch.add(docId)
            }
        }
        return toFetch
    }

    fun isBannerAdAllowed(flags: RemoteFlagsConfig): Boolean {
        return !flags.adCrisisKillSwitch && flags.adsEnabled && flags.bannerAdsEnabled
    }

    fun isInNewUserAdGracePeriod(
        firstInstallTimeMs: Long,
        nowMs: Long,
        graceDays: Int
    ): Boolean {
        val safeGraceDays = graceDays.coerceIn(0, 30)
        if (safeGraceDays == 0) return false
        if (firstInstallTimeMs <= 0L) return false
        val elapsedMs = nowMs - firstInstallTimeMs
        if (elapsedMs < 0L) return false // Clock skewed backward -> do not lock out indefinitely
        return elapsedMs < safeGraceDays * MS_PER_DAY
    }

    fun canShowInterstitial(
        flags: RemoteFlagsConfig,
        firstInstallTimeMs: Long,
        nowMs: Long,
        dailyShownCount: Int
    ): Boolean {
        if (flags.adCrisisKillSwitch || !flags.adsEnabled || !flags.interstitialEnabled) return false
        if (flags.maxInterstitialsPerDay <= 0) return false
        if (dailyShownCount >= flags.maxInterstitialsPerDay) return false
        if (isInNewUserAdGracePeriod(firstInstallTimeMs, nowMs, flags.newUserAdGraceDays)) return false
        return true
    }

    fun canShowRewardedAd(
        flags: RemoteFlagsConfig,
        @Suppress("UNUSED_PARAMETER") firstInstallTimeMs: Long,
        @Suppress("UNUSED_PARAMETER") nowMs: Long
    ): Boolean {
        // Opt-in Rewarded ads are strictly user-initiated and remain available during
        // the 3-day Interstitial-only new-user grace window.
        return !flags.adCrisisKillSwitch && flags.adsEnabled && flags.rewardedAdsEnabled
    }

    fun localDateKey(nowMs: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
    }
}
