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
    val interstitialCooldownSec: Int = 60,
    val maxInterstitialsPerDay: Int = 6,
    val appOpenCooldownHours: Int = 4,
    val newUserAdGraceDays: Int = 2,
    val maintenanceModeEnabled: Boolean = false,
    val maintenanceBannerEnabled: Boolean = false,
    val maintenanceStartUtc: String = "",
    val maintenanceEndUtc: String = "",
    val maintenanceBannerTexts: Map<String, String> = emptyMap(),
    val featureCloudSyncEnabled: Boolean = true,
    val featurePdfExportEnabled: Boolean = true,
    val featurePieceRateEnabled: Boolean = true
) {
    fun resolveMaintenanceBannerText(langTag: String): String {
        val tag = LanguageManager.resolveSupportedTag(langTag)
        val localized = maintenanceBannerTexts[tag]?.trim().orEmpty()
        if (localized.isNotEmpty()) return localized
        return maintenanceBannerTexts["en"]?.trim().orEmpty()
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

data class InAppNoticeItem(
    val id: String,
    val severity: String = "info",
    val enabled: Boolean = true,
    val dismissible: Boolean = true,
    val targetMinVersion: Int = 1,
    val targetMaxVersion: Int = Int.MAX_VALUE,
    val startUtc: String = "",
    val endUtc: String = "",
    val titles: Map<String, String> = emptyMap(),
    val bodies: Map<String, String> = emptyMap(),
    val ctaLabel: String = "",
    val ctaUrl: String = ""
) {
    fun resolveTitle(langTag: String): String {
        val tag = LanguageManager.resolveSupportedTag(langTag)
        val localized = titles[tag]?.trim().orEmpty()
        if (localized.isNotEmpty()) return localized
        return titles["en"]?.trim().orEmpty()
    }

    fun resolveBody(langTag: String): String {
        val tag = LanguageManager.resolveSupportedTag(langTag)
        val localized = bodies[tag]?.trim().orEmpty()
        if (localized.isNotEmpty()) return localized
        return bodies["en"]?.trim().orEmpty()
    }

    fun safeCtaUrl(): String? = RemoteAppConfigParser.sanitizeHttpsUrl(ctaUrl)

    fun isVisibleFor(
        versionCode: Int,
        nowMs: Long,
        dismissedIds: Set<String>
    ): Boolean {
        if (!enabled) return false
        if (dismissible && id in dismissedIds) return false
        if (versionCode < targetMinVersion || versionCode > targetMaxVersion) return false
        if (!RemoteAppConfigParser.isWithinUtcWindow(nowMs, startUtc, endUtc)) return false
        return resolveTitle("en").isNotBlank() ||
            resolveBody("en").isNotBlank() ||
            titles.values.any { it.isNotBlank() } ||
            bodies.values.any { it.isNotBlank() }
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
                put("enabled", item.enabled)
                put("dismissible", item.dismissible)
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
        val startMs = parseIsoUtcMillis(startUtc)
        val endMs = parseIsoUtcMillis(endUtc)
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
            interstitialCooldownSec = readInt(data, "interstitial_cooldown_sec", 60, min = 30, max = 3600),
            maxInterstitialsPerDay = readInt(data, "max_interstitials_per_day", 6, min = 0, max = 100),
            appOpenCooldownHours = readInt(data, "app_open_cooldown_hours", 4, min = 1, max = 72),
            newUserAdGraceDays = readInt(data, "new_user_ad_grace_days", 2, min = 0, max = 30),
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

    fun parseInAppNotices(data: Map<String, Any?>): InAppNoticesConfig {
        val rawArrayStr = readString(data, "notices_json")
        val items = parseNoticesJsonArray(rawArrayStr)
        val activeCount = readInt(data, "active_count", items.count { it.enabled }, min = 0, max = MAX_IN_APP_NOTICES)
        return InAppNoticesConfig(notices = items, activeCount = activeCount)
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

                val minVer = obj.optInt("target_min_version", 1).coerceAtLeast(1)
                val maxVer = obj.optInt("target_max_version", 999_999).let { if (it < minVer) minVer else it }

                val titles = readLangMap(obj.optJSONObject("titles"))
                val bodies = readLangMap(obj.optJSONObject("bodies"))

                result.add(
                    InAppNoticeItem(
                        id = id,
                        severity = severity,
                        enabled = obj.optBoolean("enabled", true),
                        dismissible = obj.optBoolean("dismissible", true),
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
        return DomainPresetsConfig(
            defaultOvertimeMultipliersCsv = readString(data, "default_overtime_multipliers_csv", "1.5, 2.0, 2.5")
                .ifEmpty { "1.5, 2.0, 2.5" },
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
    const val CACHE_TTL_MS = 4L * 60L * 60L * 1000L // 4 hours ($0 Spark Free Tier)
    const val FAILURE_BACKOFF_MS = 15L * 60L * 1000L // 15 minutes backoff on outage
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

    fun localDateKey(nowMs: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
    }
}
