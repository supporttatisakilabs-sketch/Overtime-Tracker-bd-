package com.example

import com.example.util.GeneralInterstitialAdManager
import com.example.util.InterstitialAdGatePolicy
import com.example.util.InterstitialOutcome
import com.example.util.RemoteAppConfigManager
import com.example.util.RemoteAppConfigParser
import com.example.util.RemoteAppConfigPolicy
import com.example.util.RemoteFlagsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteAppConfigTest {

    @Test
    fun remoteFlags_parsesExactSpecFieldsAndEnforcesHardCaps() {
        val raw = mapOf<String, Any?>(
            "ads_enabled" to true,
            "banner_ads_enabled" to false,
            "interstitial_enabled" to true,
            "ad_crisis_kill_switch" to false,
            "interstitial_cooldown_sec" to 5L, // below 30 -> clamped to 30
            "max_interstitials_per_day" to 999L, // above 100 -> clamped to 100
            "app_open_cooldown_hours" to 0L, // below 1 -> clamped to 1
            "new_user_ad_grace_days" to 90L, // above 30 -> clamped to 30
            "maintenance_mode_enabled" to true,
            "maintenance_banner_enabled" to true,
            "maintenance_banner_text_en" to "Scheduled cloud maintenance",
            "maintenance_banner_text_bn" to "ক্লাউড রক্ষণাবেক্ষণ চলছে",
            "feature_cloud_sync_enabled" to false,
            "feature_pdf_export_enabled" to false,
            "feature_piece_rate_enabled" to false
        )

        val parsed = RemoteAppConfigParser.parseRemoteFlags(raw)
        assertTrue(parsed.adsEnabled)
        assertFalse(parsed.bannerAdsEnabled)
        assertTrue(parsed.interstitialEnabled)
        assertFalse(parsed.adCrisisKillSwitch)
        assertEquals(30, parsed.interstitialCooldownSec)
        assertEquals(100, parsed.maxInterstitialsPerDay)
        assertEquals(1, parsed.appOpenCooldownHours)
        assertEquals(30, parsed.newUserAdGraceDays)
        assertTrue(parsed.maintenanceModeEnabled)
        assertTrue(parsed.maintenanceBannerEnabled)
        assertEquals("ক্লাউড রক্ষণাবেক্ষণ চলছে", parsed.resolveMaintenanceBannerText("bn"))
        assertEquals("Scheduled cloud maintenance", parsed.resolveMaintenanceBannerText("hi"))
        assertFalse(parsed.featureCloudSyncEnabled)
        assertFalse(parsed.featurePdfExportEnabled)
        assertFalse(parsed.featurePieceRateEnabled)

        // JSON round-trip preserves exact values
        val roundTripped = RemoteAppConfigParser.parseRemoteFlagsJson(parsed.toJsonString())
        assertEquals(parsed, roundTripped)
    }

    @Test
    fun remoteFlags_wrongTypesAndCorruptJson_fallBackSafely() {
        val raw = mapOf<String, Any?>(
            "ads_enabled" to "invalid",
            "interstitial_cooldown_sec" to "not_a_number",
            "max_interstitials_per_day" to null
        )
        val parsed = RemoteAppConfigParser.parseRemoteFlags(raw)
        assertTrue(parsed.adsEnabled)
        assertEquals(60, parsed.interstitialCooldownSec)
        assertEquals(6, parsed.maxInterstitialsPerDay)

        val corrupt = RemoteAppConfigParser.parseRemoteFlagsJson("{broken json")
        assertEquals(RemoteFlagsConfig(), corrupt)
    }

    @Test
    fun inAppNotices_capsAtTen_dedupesIds_skipsMalformed_filtersVersionAndDismissed() {
        val items = (1..12).map { i ->
            val id = if (i == 2) "notice_1" else "notice_$i" // duplicate id at index 1
            """{"id":"$id","severity":"warning","enabled":true,"dismissible":true,"target_min_version":40,"target_max_version":50,"titles":{"en":"Title $i"},"bodies":{"en":"Body $i"},"cta_label":"Open","cta_url":"https://example.com/$i"}"""
        } + listOf("NOT_AN_OBJECT")
        val jsonArr = "[" + items.joinToString(",") + "]"
        val parsed = RemoteAppConfigParser.parseNoticesJsonArray(jsonArr)
        assertEquals(10, parsed.size)
        assertEquals(10, parsed.map { it.id }.toSet().size)

        val sample = parsed.first()
        assertTrue(sample.isVisibleFor(versionCode = 45, nowMs = 1_000_000L, dismissedIds = emptySet()))
        assertFalse(sample.isVisibleFor(versionCode = 45, nowMs = 1_000_000L, dismissedIds = setOf(sample.id)))
        assertFalse(sample.isVisibleFor(versionCode = 39, nowMs = 1_000_000L, dismissedIds = emptySet()))
        assertFalse(sample.isVisibleFor(versionCode = 51, nowMs = 1_000_000L, dismissedIds = emptySet()))
    }

    @Test
    fun strictHttpsAndEmailValidators_blockUnsafeSchemes() {
        assertEquals("https://wa.me/8801988697470", RemoteAppConfigParser.sanitizeHttpsUrl("https://wa.me/8801988697470"))
        assertNull(RemoteAppConfigParser.sanitizeHttpsUrl("http://example.com"))
        assertNull(RemoteAppConfigParser.sanitizeHttpsUrl("javascript:alert(1)"))
        assertNull(RemoteAppConfigParser.sanitizeHttpsUrl("intent://foo"))
        assertNull(RemoteAppConfigParser.sanitizeHttpsUrl("file:///etc/passwd"))
        assertNull(RemoteAppConfigParser.sanitizeHttpsUrl("https://"))
        assertNull(RemoteAppConfigParser.sanitizeHttpsUrl(""))

        assertEquals("support@example.com", RemoteAppConfigParser.sanitizeEmail("support@example.com"))
        assertNull(RemoteAppConfigParser.sanitizeEmail("not-an-email"))
        assertNull(RemoteAppConfigParser.sanitizeEmail(""))
    }

    @Test
    fun utcWindowParser_handlesValidInvertedAndBlankWindows() {
        val now = RemoteAppConfigParser.parseIsoUtcMillis("2026-12-26T12:00:00Z")
        assertNotNull(now)
        assertTrue(RemoteAppConfigParser.isWithinUtcWindow(now!!, "", ""))
        assertTrue(RemoteAppConfigParser.isWithinUtcWindow(now, "2026-12-26T10:00:00Z", "2026-12-26T14:00:00Z"))
        assertFalse(RemoteAppConfigParser.isWithinUtcWindow(now, "2026-12-26T13:00:00Z", "2026-12-26T14:00:00Z"))
        assertFalse(RemoteAppConfigParser.isWithinUtcWindow(now, "2026-12-26T10:00:00Z", "2026-12-26T11:00:00Z"))
        // Inverted window fails safe to inactive
        assertFalse(RemoteAppConfigParser.isWithinUtcWindow(now, "2026-12-26T15:00:00Z", "2026-12-26T10:00:00Z"))
    }

    @Test
    fun supportLinksAndDomainPresets_parseAndFallbackCleanly() {
        val links = RemoteAppConfigParser.parseSupportLinks(
            mapOf(
                "support_whatsapp_url" to "http://unsafe.example",
                "privacy_policy_url" to "https://safe.example/privacy",
                "support_email" to "help@example.com"
            )
        )
        assertEquals("https://fallback.example", links.effectiveWhatsappUrl("https://fallback.example"))
        assertEquals("https://safe.example/privacy", links.effectivePrivacyPolicyUrl("https://fallback.example"))
        assertEquals("help@example.com", links.safeSupportEmail())

        val presets = RemoteAppConfigParser.parseDomainPresets(
            mapOf(
                "default_backup_reminder_days" to 120L, // clamped to 90
                "holiday_notes_json" to "{not_valid_json"
            )
        )
        assertEquals(90, presets.defaultBackupReminderDays)
        assertEquals("{}", presets.holidayNotesJson)
    }

    @Test
    fun ttlBackoffKillSwitchGraceDaysAndDailyCap_workStrictly() {
        val fourHoursMs = RemoteAppConfigPolicy.CACHE_TTL_MS
        assertTrue(RemoteAppConfigPolicy.shouldFetchRemoteConfig(nowMs = 1_000L, lastFetchedAtMs = 0L, lastFailedAtMs = 0L))
        assertFalse(RemoteAppConfigPolicy.shouldFetchRemoteConfig(nowMs = 1_000L + fourHoursMs - 1L, lastFetchedAtMs = 1_000L, lastFailedAtMs = 0L))
        assertTrue(RemoteAppConfigPolicy.shouldFetchRemoteConfig(nowMs = 1_000L + fourHoursMs, lastFetchedAtMs = 1_000L, lastFailedAtMs = 0L))
        // Failure backoff blocks retry within 15m
        assertFalse(RemoteAppConfigPolicy.shouldFetchRemoteConfig(nowMs = 10_000L, lastFetchedAtMs = 0L, lastFailedAtMs = 5_000L))
        assertTrue(RemoteAppConfigPolicy.shouldFetchRemoteConfig(nowMs = 5_000L + RemoteAppConfigPolicy.FAILURE_BACKOFF_MS, lastFetchedAtMs = 0L, lastFailedAtMs = 5_000L))

        val dayMs = 24L * 60L * 60L * 1000L
        val install = 1_000_000L
        val normalFlags = RemoteFlagsConfig(newUserAdGraceDays = 2, maxInterstitialsPerDay = 6)
        assertFalse(RemoteAppConfigPolicy.canShowInterstitial(normalFlags, install, install + dayMs, dailyShownCount = 0))
        assertTrue(RemoteAppConfigPolicy.canShowInterstitial(normalFlags, install, install + 3 * dayMs, dailyShownCount = 0))
        assertFalse(RemoteAppConfigPolicy.canShowInterstitial(normalFlags, install, install + 3 * dayMs, dailyShownCount = 6))
        // Clock skewed backward or missing install time -> no crash / no permanent block
        assertFalse(RemoteAppConfigPolicy.isInNewUserAdGracePeriod(0L, install + dayMs, 2))
        assertFalse(RemoteAppConfigPolicy.isInNewUserAdGracePeriod(install + 5 * dayMs, install, 2))

        val killFlags = normalFlags.copy(adCrisisKillSwitch = true)
        assertFalse(RemoteAppConfigPolicy.isBannerAdAllowed(killFlags))
        assertFalse(RemoteAppConfigPolicy.canShowInterstitial(killFlags, install, install + 5 * dayMs, dailyShownCount = 0))
    }

    @Test
    fun adGuard_clearCachedAdAndCooldownClampAndDiagnostic_areSafe() {
        GeneralInterstitialAdManager.clearCachedAdOnRemoteDisable()
        assertTrue(RemoteAppConfigManager.interstitialCooldownMs() in 30_000L..3_600_000L)
        assertNotNull(
            InterstitialAdGatePolicy.formatDebugDiagnostic(
                InterstitialOutcome.SkippedRemoteDisabled,
                isDebug = true
            )
        )
        assertNull(
            InterstitialAdGatePolicy.formatDebugDiagnostic(
                InterstitialOutcome.SkippedRemoteDisabled,
                isDebug = false
            )
        )
    }
}
