package com.example

import com.example.util.AppUpdateChecker
import com.example.util.GeneralInterstitialAdManager
import com.example.util.InAppNoticeItem
import com.example.util.InterstitialAdGatePolicy
import com.example.util.InterstitialOutcome
import com.example.util.NoticeDisplayMode
import com.example.util.NoticePriorityResolver
import com.example.util.RemoteAppConfigManager
import com.example.util.RemoteAppConfigParser
import com.example.util.RemoteAppConfigPolicy
import com.example.util.RemoteFlagsConfig
import com.example.util.SyncManifestConfig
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
        assertEquals(120, parsed.interstitialCooldownSec)
        assertEquals(10, parsed.maxInterstitialsPerDay)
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
        assertEquals(180, parsed.interstitialCooldownSec)
        assertEquals(4, parsed.maxInterstitialsPerDay)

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
        // Malformed non-blank timestamps fail closed instead of staying active indefinitely
        assertFalse(RemoteAppConfigParser.isWithinUtcWindow(now, "not-a-date", ""))
        assertFalse(RemoteAppConfigParser.isWithinUtcWindow(now, "", "2026/12/26-bad"))
        assertFalse(RemoteAppConfigParser.isWithinUtcWindow(now, "not-a-date", "2026-12-26T14:00:00Z"))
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
        assertEquals("1.5, 2.0, 2.5", presets.defaultOvertimeMultipliersCsv)

        // OT Admin alias fallback when default_overtime_multipliers_csv is absent
        val aliasPresets = RemoteAppConfigParser.parseDomainPresets(
            mapOf("overtime_multipliers_csv" to "1.5, 2.0, 3.0")
        )
        assertEquals("1.5, 2.0, 3.0", aliasPresets.defaultOvertimeMultipliersCsv)

        // Primary key wins when both are present
        val bothPresets = RemoteAppConfigParser.parseDomainPresets(
            mapOf(
                "default_overtime_multipliers_csv" to "1.25, 2.0",
                "overtime_multipliers_csv" to "9.9"
            )
        )
        assertEquals("1.25, 2.0", bothPresets.defaultOvertimeMultipliersCsv)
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

    @Test
    fun syncManifest_parsesExactEightFieldsAndRoundTrips() {
        val raw = mapOf<String, Any?>(
            "version_control_rev" to 4L,
            "remote_flags_rev" to 9L,
            "in_app_notices_rev" to 12L,
            "support_links_rev" to 3L,
            "domain_presets_rev" to 2L,
            "global_rev" to 30L,
            "updated_at_ms" to 1_766_850_000_000L,
            "updated_by" to "J51IP26d1kbXst8cf7VFe9SI4xJ2"
        )
        val parsed = RemoteAppConfigParser.parseSyncManifest(raw)
        assertEquals(4L, parsed.versionControlRev)
        assertEquals(9L, parsed.remoteFlagsRev)
        assertEquals(12L, parsed.inAppNoticesRev)
        assertEquals(3L, parsed.supportLinksRev)
        assertEquals(2L, parsed.domainPresetsRev)
        assertEquals(30L, parsed.globalRev)
        assertEquals(1_766_850_000_000L, parsed.updatedAtMs)
        assertEquals("J51IP26d1kbXst8cf7VFe9SI4xJ2", parsed.updatedBy)

        val roundTripped = RemoteAppConfigParser.parseSyncManifestJson(parsed.toJsonString())
        assertEquals(parsed, roundTripped)

        // Corrupt / negative values clamp safely to 0
        assertEquals(SyncManifestConfig(), RemoteAppConfigParser.parseSyncManifestJson("{bad"))
        val neg = RemoteAppConfigParser.parseSyncManifest(mapOf("global_rev" to -5L, "in_app_notices_rev" to "bad"))
        assertEquals(0L, neg.globalRev)
        assertEquals(0L, neg.inAppNoticesRev)
    }

    @Test
    fun noticeDisplayMode_legacyFallbackAndFullscreenForcesNonDismissible() {
        assertEquals(NoticeDisplayMode.FULLSCREEN_BLOCKING, NoticeDisplayMode.resolveDisplayMode("fullscreen_blocking", true))
        assertEquals(NoticeDisplayMode.DIALOG, NoticeDisplayMode.resolveDisplayMode("dialog", true))
        assertEquals(NoticeDisplayMode.BANNER, NoticeDisplayMode.resolveDisplayMode("banner", false))
        // Legacy fallback when display_mode is missing/blank/unknown
        assertEquals(NoticeDisplayMode.DIALOG, NoticeDisplayMode.resolveDisplayMode("", false))
        assertEquals(NoticeDisplayMode.BANNER, NoticeDisplayMode.resolveDisplayMode("", true))
        assertEquals(NoticeDisplayMode.DIALOG, NoticeDisplayMode.resolveDisplayMode("unknown_mode", false))
        assertEquals(NoticeDisplayMode.BANNER, NoticeDisplayMode.resolveDisplayMode(null, true))

        val rawJson = """
            [
              {"id":"blk1","severity":"critical","display_mode":"fullscreen_blocking","enabled":true,"dismissible":true,"titles":{"en":"Blocked"},"bodies":{"en":"Maintenance"}},
              {"id":"legacy_dlg","severity":"warning","enabled":true,"dismissible":false,"titles":{"en":"Legacy Dialog"},"bodies":{"en":"Read this"}},
              {"id":"legacy_bnr","severity":"info","enabled":true,"dismissible":true,"titles":{"en":"Legacy Banner"},"bodies":{"en":"FYI"}}
            ]
        """.trimIndent()
        val parsed = RemoteAppConfigParser.parseNoticesJsonArray(rawJson)
        assertEquals(3, parsed.size)
        val blk = parsed[0]
        assertEquals(NoticeDisplayMode.FULLSCREEN_BLOCKING, blk.displayMode)
        assertFalse(blk.effectiveDismissible)
        // NEVER suppressed by dismissedIds when online
        assertTrue(blk.isVisibleFor(46, 1_000L, dismissedIds = setOf("blk1"), isInternetActive = true))
        // MANDATORY OFFLINE BYPASS when offline
        assertFalse(blk.isVisibleFor(46, 1_000L, dismissedIds = emptySet(), isInternetActive = false))

        assertEquals(NoticeDisplayMode.DIALOG, parsed[1].displayMode)
        assertEquals(NoticeDisplayMode.BANNER, parsed[2].displayMode)
    }

    @Test
    fun noticePriorityResolver_andArabicFallbackChain_workStrictly() {
        val bannerInfo = InAppNoticeItem(id = "b1", severity = "info", displayMode = NoticeDisplayMode.BANNER, titles = mapOf("en" to "Info"))
        val bannerCrit = InAppNoticeItem(id = "b2", severity = "critical", displayMode = NoticeDisplayMode.BANNER, titles = mapOf("en" to "Crit"))
        val dlgWarn = InAppNoticeItem(id = "d1", severity = "warning", displayMode = NoticeDisplayMode.DIALOG, titles = mapOf("en" to "Dlg Warn"))
        val dlgCrit = InAppNoticeItem(id = "d2", severity = "critical", displayMode = NoticeDisplayMode.DIALOG, titles = mapOf("en" to "Dlg Crit"))
        val blocking = InAppNoticeItem(id = "k1", severity = "critical", displayMode = NoticeDisplayMode.FULLSCREEN_BLOCKING, titles = mapOf("ar" to "توقف", "bn" to "বন্ধ"))

        val online = NoticePriorityResolver.resolve(
            notices = listOf(bannerInfo, bannerCrit, dlgWarn, dlgCrit, blocking),
            versionCode = 46,
            nowMs = 1_000L,
            dismissedIds = emptySet(),
            isInternetActive = true
        )
        assertEquals("k1", online.blockingNotice?.id)
        assertEquals("d2", online.dialogNotice?.id)
        assertEquals(listOf("b2", "b1"), online.bannerNotices.map { it.id })

        val offline = NoticePriorityResolver.resolve(
            notices = listOf(bannerInfo, bannerCrit, dlgWarn, dlgCrit, blocking),
            versionCode = 46,
            nowMs = 1_000L,
            dismissedIds = emptySet(),
            isInternetActive = false
        )
        assertNull(offline.blockingNotice) // bypassed offline
        assertEquals("d2", offline.dialogNotice?.id)

        // Fallback chain: selected -> "en" -> first non-empty
        assertEquals("توقف", blocking.resolveTitle("ar"))
        assertEquals("ar", blocking.resolvedContentLanguage("ar"))
        assertEquals("বন্ধ", blocking.resolveTitle("bn"))
        assertEquals("bn", blocking.resolvedContentLanguage("bn"))
        // Missing "en" and "hi" -> falls back to first non-empty ("ar")
        val firstFallback = blocking.resolveTitle("hi")
        assertTrue(firstFallback == "توقف" || firstFallback == "বন্ধ")
    }

    @Test
    fun manifestPolicy_ttlExponentialBackoffStrictInequalityAndReconcile() {
        assertEquals(3L * 60_000L, RemoteAppConfigPolicy.FOREGROUND_MANIFEST_TTL_MS)
        assertEquals(60L * 60_000L, RemoteAppConfigPolicy.DIRECT_FALLBACK_COOLDOWN_MS)
        assertEquals(24L * 60L * 60_000L, RemoteAppConfigPolicy.RECONCILE_INTERVAL_MS)

        // Exponential failure backoff: 5m -> 15m -> 30m -> 30m
        assertEquals(0L, RemoteAppConfigPolicy.computeFailureBackoffMs(0))
        assertEquals(5L * 60_000L, RemoteAppConfigPolicy.computeFailureBackoffMs(1))
        assertEquals(15L * 60_000L, RemoteAppConfigPolicy.computeFailureBackoffMs(2))
        assertEquals(30L * 60_000L, RemoteAppConfigPolicy.computeFailureBackoffMs(3))
        assertEquals(30L * 60_000L, RemoteAppConfigPolicy.computeFailureBackoffMs(9))

        val base = 10_000L
        assertFalse(RemoteAppConfigPolicy.shouldCheckManifest(base + 179_999L, base, 0L, 0))
        assertTrue(RemoteAppConfigPolicy.shouldCheckManifest(base + 180_000L, base, 0L, 0))
        assertFalse(RemoteAppConfigPolicy.shouldCheckManifest(base + 4L * 60_000L, 0L, base, 1))
        assertTrue(RemoteAppConfigPolicy.shouldCheckManifest(base + 5L * 60_000L, 0L, base, 1))
        assertFalse(RemoteAppConfigPolicy.shouldCheckManifest(base + 10L * 60_000L, 0L, base, 2))
        assertTrue(RemoteAppConfigPolicy.shouldCheckManifest(base + 15L * 60_000L, 0L, base, 2))

        // Direct fallback 60m cooldown
        assertFalse(RemoteAppConfigPolicy.shouldRunDirectFallback(base + 59L * 60_000L, base))
        assertTrue(RemoteAppConfigPolicy.shouldRunDirectFallback(base + 60L * 60_000L, base))

        // Manual Check Again 3s debounce
        assertFalse(RemoteAppConfigPolicy.isManualCheckAllowed(base + 2_999L, base))
        assertTrue(RemoteAppConfigPolicy.isManualCheckAllowed(base + 3_000L, base))

        // Strict inequality diffing: 0 extra reads when all match and JSON valid
        val manifest = SyncManifestConfig(
            versionControlRev = 2L,
            remoteFlagsRev = 5L,
            inAppNoticesRev = 7L,
            supportLinksRev = 1L,
            domainPresetsRev = 3L,
            globalRev = 18L
        )
        val cachedSame = mapOf(
            RemoteAppConfigPolicy.DOC_VERSION_CONTROL to 2L,
            RemoteAppConfigPolicy.DOC_REMOTE_FLAGS to 5L,
            RemoteAppConfigPolicy.DOC_IN_APP_NOTICES to 7L,
            RemoteAppConfigPolicy.DOC_SUPPORT_LINKS to 1L,
            RemoteAppConfigPolicy.DOC_DOMAIN_PRESETS to 3L
        )
        val allValid = cachedSame.keys.associateWith { true }
        assertTrue(RemoteAppConfigPolicy.resolveDocsToFetch(manifest, cachedSame, allValid, false).isEmpty())

        // Single doc rev changed (or even lower/different) -> fetch only that doc
        val singleDiff = cachedSame.toMutableMap().apply { put(RemoteAppConfigPolicy.DOC_IN_APP_NOTICES, 8L) }
        assertEquals(
            setOf(RemoteAppConfigPolicy.DOC_IN_APP_NOTICES),
            RemoteAppConfigPolicy.resolveDocsToFetch(manifest, singleDiff, allValid, false)
        )

        // Corrupt cached JSON -> forced re-fetch even when rev matches
        val oneCorrupt = allValid.toMutableMap().apply { put(RemoteAppConfigPolicy.DOC_REMOTE_FLAGS, false) }
        assertEquals(
            setOf(RemoteAppConfigPolicy.DOC_REMOTE_FLAGS),
            RemoteAppConfigPolicy.resolveDocsToFetch(manifest, cachedSame, oneCorrupt, false)
        )

        // 24h force reconcile -> fetches all 5 tracked docs
        assertEquals(
            RemoteAppConfigPolicy.ALL_MANIFEST_TRACKED_DOCS.toSet(),
            RemoteAppConfigPolicy.resolveDocsToFetch(manifest, cachedSame, allValid, true)
        )
    }

    @Test
    fun rollbackIncreasesRev_andCorruptJsonDetected_safely() {
        val beforeRollback = SyncManifestConfig(
            versionControlRev = 5L,
            remoteFlagsRev = 10L,
            inAppNoticesRev = 8L,
            supportLinksRev = 2L,
            domainPresetsRev = 1L,
            globalRev = 26L
        )
        val cached = mapOf(
            RemoteAppConfigPolicy.DOC_VERSION_CONTROL to 5L,
            RemoteAppConfigPolicy.DOC_REMOTE_FLAGS to 10L,
            RemoteAppConfigPolicy.DOC_IN_APP_NOTICES to 8L,
            RemoteAppConfigPolicy.DOC_SUPPORT_LINKS to 2L,
            RemoteAppConfigPolicy.DOC_DOMAIN_PRESETS to 1L
        )
        val validMap = cached.keys.associateWith { true }
        assertTrue(RemoteAppConfigPolicy.resolveDocsToFetch(beforeRollback, cached, validMap, false).isEmpty())

        // Rollback in OT Admin publishes restored draft with incremented rev (8 -> 9, global 26 -> 27)
        val afterRollback = beforeRollback.copy(inAppNoticesRev = 9L, globalRev = 27L)
        assertEquals(
            setOf(RemoteAppConfigPolicy.DOC_IN_APP_NOTICES),
            RemoteAppConfigPolicy.resolveDocsToFetch(afterRollback, cached, validMap, false)
        )

        // Verify corrupt/blank JSON self-heal guard
        assertFalse(RemoteAppConfigManager.isValidJsonObject(null))
        assertFalse(RemoteAppConfigManager.isValidJsonObject(""))
        assertFalse(RemoteAppConfigManager.isValidJsonObject("{broken"))
        assertTrue(RemoteAppConfigManager.isValidJsonObject("""{"ok":true}"""))
    }

    @Test
    fun noticesJsonResult_rejectsWrongTypesAndCorruptJson_butAllowsEmptyArray() {
        val wrongTypeList = RemoteAppConfigParser.parseInAppNoticesResult(
            mapOf("notices_json" to listOf(mapOf("id" to "n1")))
        )
        assertFalse(wrongTypeList.isValid)

        val wrongTypeNumber = RemoteAppConfigParser.parseInAppNoticesResult(
            mapOf("notices_json" to 123L)
        )
        assertFalse(wrongTypeNumber.isValid)

        val corruptString = RemoteAppConfigParser.parseInAppNoticesResult(
            mapOf("notices_json" to "{not_an_array")
        )
        assertFalse(corruptString.isValid)

        val emptyArray = RemoteAppConfigParser.parseInAppNoticesResult(
            mapOf("notices_json" to "[]", "active_count" to 0L)
        )
        assertTrue(emptyArray.isValid)
        assertTrue(emptyArray.config.notices.isEmpty())

        val missingKey = RemoteAppConfigParser.parseInAppNoticesResult(emptyMap())
        assertTrue(missingKey.isValid)
        assertTrue(missingKey.config.notices.isEmpty())
    }

    @Test
    fun maintenanceHelpers_separateFullscreenLockFromSoftBanner_andResolveArabicLang() {
        val now = RemoteAppConfigParser.parseIsoUtcMillis("2026-12-26T12:00:00Z")!!
        val lockFlags = RemoteFlagsConfig(
            maintenanceModeEnabled = true,
            maintenanceBannerEnabled = true,
            maintenanceStartUtc = "2026-12-26T10:00:00Z",
            maintenanceEndUtc = "2026-12-26T14:00:00Z",
            maintenanceBannerTexts = mapOf("ar" to "صيانة مجدولة", "en" to "Scheduled maintenance")
        )
        assertTrue(lockFlags.isMaintenanceLockActive(now))
        assertFalse(lockFlags.isMaintenanceSoftBannerActive(now))

        val (arLang, arText) = lockFlags.resolveMaintenanceBannerTextWithLang("ar")
        assertEquals("ar", arLang)
        assertEquals("صيانة مجدولة", arText)

        // Missing requested language falls back to "en" with language tag "en"
        val (enLang, enText) = lockFlags.resolveMaintenanceBannerTextWithLang("hi")
        assertEquals("en", enLang)
        assertEquals("Scheduled maintenance", enText)

        // Missing requested & "en" falls back to first non-empty (preserving its lang for RTL)
        val arOnly = lockFlags.copy(maintenanceBannerTexts = mapOf("ar" to "توقف مؤقت"))
        val (fallbackLang, fallbackText) = arOnly.resolveMaintenanceBannerTextWithLang("bn")
        assertEquals("ar", fallbackLang)
        assertEquals("توقف مؤقت", fallbackText)

        // Soft banner only activates when maintenanceModeEnabled == false && maintenanceBannerEnabled == true
        val softFlags = lockFlags.copy(maintenanceModeEnabled = false)
        assertFalse(softFlags.isMaintenanceLockActive(now))
        assertTrue(softFlags.isMaintenanceSoftBannerActive(now))

        // Outside UTC window both lock and soft banner are inactive
        val afterWindow = RemoteAppConfigParser.parseIsoUtcMillis("2026-12-26T15:00:00Z")!!
        assertFalse(lockFlags.isMaintenanceLockActive(afterWindow))
        assertFalse(softFlags.isMaintenanceSoftBannerActive(afterWindow))
    }

    @Test
    fun mandatoryUpdate_requiresStrictlyCurrentBelowMinVersion() {
        assertTrue(AppUpdateChecker.isMandatoryUpdateRequired(currentVersionCode = 47L, minVersionCode = 48L))
        assertFalse(AppUpdateChecker.isMandatoryUpdateRequired(currentVersionCode = 48L, minVersionCode = 48L))
        assertFalse(AppUpdateChecker.isMandatoryUpdateRequired(currentVersionCode = 49L, minVersionCode = 48L))
        assertFalse(AppUpdateChecker.isMandatoryUpdateRequired(currentVersionCode = 48L, minVersionCode = 0L))
    }
}
