package com.example

import com.example.data.model.OvertimeRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.buildIncrementUpdatedProfile
import com.example.util.BdHolidayType
import com.example.util.CloudSyncPolicy
import com.example.util.IncrementCalculator
import com.example.util.LeaveBalanceAndHolidayCalculator
import com.example.util.MaternityBenefitCalculator
import com.example.util.PaydayCountdownCalculator
import com.example.util.PaydayDisplayMode
import com.example.util.RestoreMode
import com.example.util.TrashCountdownCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class Stage2CalculatorsAndSyncTest {

    private fun parseDate(dateStr: String) =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(dateStr)!!

    @Test
    fun paydayCountdown_statutory7thWorkingDay_skipsFridaysCorrectly() {
        // Dec 2026: Dec 1=Tue, 2=Wed, 3=Thu, 4=Fri(skip), 5=Sat, 6=Sun, 7=Mon, 8=Tue -> 7th working day is 2026-12-08
        val resOnDec01 = PaydayCountdownCalculator.calculateCountdown(0, parseDate("2026-12-01"))
        assertEquals("2026-12-08", resOnDec01.targetPayDate)
        assertEquals("2026-11", resOnDec01.targetWageYearMonth)
        assertFalse(resOnDec01.isPaydayToday)
        assertTrue(resOnDec01.isVisibleOnHome)
        assertEquals(PaydayDisplayMode.PAYDAY_WINDOW_ONLY, resOnDec01.displayMode)
        // Dec 2,3,5,6,7,8 = 6 working days remaining (Dec 4 Friday skipped), 7 calendar days remaining
        assertEquals(6, resOnDec01.workingDaysRemaining)
        assertEquals(7, resOnDec01.calendarDaysRemaining)

        // Exactly on payday (Dec 8) -> visible in both modes
        val resOnPayday = PaydayCountdownCalculator.calculateCountdown(0, parseDate("2026-12-08"))
        assertTrue(resOnPayday.isPaydayToday)
        assertTrue(resOnPayday.isVisibleOnHome)
        assertEquals(0, resOnPayday.workingDaysRemaining)

        // Day after payday (Dec 9 & Dec 10) -> default PAYDAY_WINDOW_ONLY hides until 1st of next month (2027-01)
        val resAfterPaydayDefault = PaydayCountdownCalculator.calculateCountdown(0, parseDate("2026-12-10"))
        assertFalse(resAfterPaydayDefault.isVisibleOnHome)
        assertFalse(resAfterPaydayDefault.isPaydayToday)
        assertEquals(0, resAfterPaydayDefault.workingDaysRemaining)
        assertEquals("2027-01", resAfterPaydayDefault.nextResumeYearMonth)

        // Next month 1st (Jan 1, 2027) -> automatically visible again targeting Jan 9
        val resNextMonthFirst = PaydayCountdownCalculator.calculateCountdown(0, parseDate("2027-01-01"))
        assertTrue(resNextMonthFirst.isVisibleOnHome)
        assertEquals("2027-01-09", resNextMonthFirst.targetPayDate)
        assertEquals("2026-12", resNextMonthFirst.targetWageYearMonth)

        // Optional FULL_MONTH mode -> remains visible after Dec 8 and rolls over immediately to 2027-01-09
        val resAfterPaydayFullMonth = PaydayCountdownCalculator.calculateCountdown(
            customPayDayOfMonth = 0,
            todayDate = parseDate("2026-12-10"),
            displayMode = PaydayDisplayMode.FULL_MONTH
        )
        assertTrue(resAfterPaydayFullMonth.isVisibleOnHome)
        assertEquals(PaydayDisplayMode.FULL_MONTH, resAfterPaydayFullMonth.displayMode)
        assertEquals("2027-01-09", resAfterPaydayFullMonth.targetPayDate)
        assertEquals("2026-12", resAfterPaydayFullMonth.targetWageYearMonth)
    }

    @Test
    fun paydayCountdown_customDay_clampsLeapAndShortMonths() {
        // Non-leap Feb 2026 with custom day 31 clamps to Feb 28
        val febNonLeap = PaydayCountdownCalculator.calculateCountdown(31, parseDate("2026-02-10"))
        assertEquals("2026-02-28", febNonLeap.targetPayDate)
        assertEquals(28, febNonLeap.effectiveDayOfMonth)
        assertTrue(febNonLeap.isCustomDay)
        assertTrue(febNonLeap.isVisibleOnHome)

        // Leap Feb 2028 with custom day 31 clamps to Feb 29
        val febLeap = PaydayCountdownCalculator.calculateCountdown(31, parseDate("2028-02-10"))
        assertEquals("2028-02-29", febLeap.targetPayDate)
        assertEquals(29, febLeap.effectiveDayOfMonth)
        assertTrue(febLeap.isVisibleOnHome)
    }

    @Test
    fun paydayCountdown_customDayWindowVsFullMonth_transitionsCleanly() {
        // Custom day = 10 in April 2026
        val apr1 = PaydayCountdownCalculator.calculateCountdown(10, parseDate("2026-04-01"), PaydayDisplayMode.PAYDAY_WINDOW_ONLY)
        assertTrue(apr1.isVisibleOnHome)
        assertEquals("2026-04-10", apr1.targetPayDate)

        val apr10 = PaydayCountdownCalculator.calculateCountdown(10, parseDate("2026-04-10"), PaydayDisplayMode.PAYDAY_WINDOW_ONLY)
        assertTrue(apr10.isVisibleOnHome)
        assertTrue(apr10.isPaydayToday)

        val apr11Window = PaydayCountdownCalculator.calculateCountdown(10, parseDate("2026-04-11"), PaydayDisplayMode.PAYDAY_WINDOW_ONLY)
        assertFalse(apr11Window.isVisibleOnHome)
        assertEquals("2026-05", apr11Window.nextResumeYearMonth)

        val apr11Full = PaydayCountdownCalculator.calculateCountdown(10, parseDate("2026-04-11"), PaydayDisplayMode.FULL_MONTH)
        assertTrue(apr11Full.isVisibleOnHome)
        assertEquals("2026-05-10", apr11Full.targetPayDate)
        assertEquals("2026-04", apr11Full.targetWageYearMonth)
    }

    @Test
    fun leaveBalance_preservesLegacyUnspecifiedRecordsSeparatelyFromCasualAndSick() {
        val records = buildList {
            // 18 present days -> 1 Earned Leave accrued
            for (d in 1..18) {
                val dayStr = d.toString().padStart(2, '0')
                add(
                    OvertimeRecord(
                        id = d.toLong(),
                        date = "2026-01-$dayStr",
                        yearMonth = "2026-01",
                        otHours = 2.0,
                        shiftType = "REGULAR"
                    )
                )
            }
            // 2 Casual, 1 Sick, 1 Earned, and 2 Legacy Unspecified ("")
            add(OvertimeRecord(id = 101, date = "2026-02-01", yearMonth = "2026-02", otHours = 0.0, shiftType = "LEAVE", leaveCategory = "CASUAL"))
            add(OvertimeRecord(id = 102, date = "2026-02-02", yearMonth = "2026-02", otHours = 0.0, shiftType = "LEAVE", leaveCategory = "CASUAL"))
            add(OvertimeRecord(id = 103, date = "2026-02-03", yearMonth = "2026-02", otHours = 0.0, shiftType = "LEAVE", leaveCategory = "SICK"))
            add(OvertimeRecord(id = 104, date = "2026-02-04", yearMonth = "2026-02", otHours = 0.0, shiftType = "LEAVE", leaveCategory = "EARNED"))
            add(OvertimeRecord(id = 105, date = "2026-02-05", yearMonth = "2026-02", otHours = 0.0, shiftType = "LEAVE", leaveCategory = ""))
            add(OvertimeRecord(id = 106, date = "2026-02-06", yearMonth = "2026-02", otHours = 0.0, shiftType = "LEAVE", leaveCategory = ""))
        }

        val balance = LeaveBalanceAndHolidayCalculator.calculateAnnualLeaveBalance(records, "2026")
        assertEquals(2, balance.casualUsed)
        assertEquals(8, balance.casualRemaining)
        assertEquals(1, balance.sickUsed)
        assertEquals(13, balance.sickRemaining)
        assertEquals(1, balance.earnedAccrued)
        assertEquals(1, balance.earnedUsed)
        assertEquals(0, balance.earnedRemaining)
        assertEquals(2, balance.unspecifiedUsed)
        assertEquals(6, balance.totalLeaveDays)
    }

    @Test
    fun holidayCalendar_returnsFixedNationalAndEstimatedLunarHolidays() {
        val mayDay = LeaveBalanceAndHolidayCalculator.getHolidayForDate("2026-05-01")
        assertNotNull(mayDay)
        assertEquals(BdHolidayType.NATIONAL, mayDay!!.type)
        assertTrue(mayDay.localizedTitle("bn").contains("মে"))

        val victory2028 = LeaveBalanceAndHolidayCalculator.getHolidayForDate("2028-12-16")
        assertNotNull(victory2028)
        assertEquals(BdHolidayType.NATIONAL, victory2028!!.type)

        val march2026 = LeaveBalanceAndHolidayCalculator.getHolidaysForMonth("2026-03")
        assertTrue(march2026.containsKey("2026-03-26"))
        assertTrue(march2026.containsKey("2026-03-21"))

        assertEquals("2026-12-16", LeaveBalanceAndHolidayCalculator.normalizeDateKey(" ২০২৬-১২-১৬ "))
        assertEquals("2026-03-09", LeaveBalanceAndHolidayCalculator.normalizeDateKey("2026-3-9"))

        val bnDigitHoliday = LeaveBalanceAndHolidayCalculator.findHolidayForRecordDate(" ২০২৬-০৩-২১ ", march2026)
        assertNotNull(bnDigitHoliday)
        assertEquals(BdHolidayType.FESTIVAL_ESTIMATED, bnDigitHoliday!!.type)

        val fallbackDec = LeaveBalanceAndHolidayCalculator.findHolidayForRecordDate("2026-12-16", march2026)
        assertNotNull(fallbackDec)
        assertEquals(BdHolidayType.NATIONAL, fallbackDec!!.type)

        assertNull(LeaveBalanceAndHolidayCalculator.findHolidayForRecordDate("invalid-date", march2026))
        assertNull(LeaveBalanceAndHolidayCalculator.findHolidayForRecordDate("2026-03-15", march2026))
    }

    @Test
    fun incrementCalculator_andProfileApply_computeStandardRmgAllowancesAccurately() {
        val res9Pct = IncrementCalculator.calculate(
            currentBasicSalary = 10_000.0,
            incrementPercent = 9.0,
            isCustomSalary = false
        )
        assertEquals(10_900.0, res9Pct.newBasic, 0.01)
        assertEquals(5_450.0, res9Pct.newHouseRent, 0.01)
        // 10900 + 5450 + 1000 + 730 + 1500 = 19580
        assertEquals(19_580.0, res9Pct.newGross, 0.01)
        assertEquals(19_580.0 - 18_230.0, res9Pct.grossIncrease, 0.01)

        val updatedProfile = buildIncrementUpdatedProfile(
            current = UserProfile(basicSalary = 10_000.0, isCustomSalary = false, customPayDayOfMonth = 10),
            newBasicSalary = res9Pct.newBasic
        )
        assertEquals(10_900.0, updatedProfile.basicSalary, 0.01)
        assertEquals(5_450.0, updatedProfile.houseRent, 0.01)
        assertEquals(1_000.0, updatedProfile.medicalAllowance, 0.01)
        assertEquals(10, updatedProfile.customPayDayOfMonth)
    }

    @Test
    fun maternityBenefit_calculates16WeekWindowAndTwoInstallmentsWithEligibilityGuard() {
        val eligible = MaternityBenefitCalculator.calculate(
            expectedDeliveryDate = "2026-08-01",
            threeMonthsTotalWages = 46_800.0,
            threeMonthsActualWorkedDays = 78,
            hasSixMonthsService = true
        )!!
        assertTrue(eligible.isEligibleForPaidBenefit)
        assertEquals("2026-06-06", eligible.leaveStartDate)
        assertEquals("2026-09-26", eligible.rejoinDate)
        assertEquals(112, eligible.totalLeaveDays)
        assertEquals(600.0, eligible.dailyAverageWage, 0.01)
        assertEquals(33_600.0, eligible.firstInstallmentAmount, 0.01)
        assertEquals(33_600.0, eligible.secondInstallmentAmount, 0.01)
        assertEquals(67_200.0, eligible.totalBenefitAmount, 0.01)

        val ineligible = MaternityBenefitCalculator.calculate(
            expectedDeliveryDate = "2026-08-01",
            threeMonthsTotalWages = 46_800.0,
            threeMonthsActualWorkedDays = 78,
            hasSixMonthsService = false
        )!!
        assertFalse(ineligible.isEligibleForPaidBenefit)
        assertEquals(0.0, ineligible.totalBenefitAmount, 0.01)

        assertNull(
            MaternityBenefitCalculator.calculate(
                expectedDeliveryDate = "invalid-date",
                threeMonthsTotalWages = 10_000.0,
                threeMonthsActualWorkedDays = 26,
                hasSixMonthsService = true
            )
        )
    }

    @Test
    fun cloudSyncPolicy_tracksPersonalExpenseWatermark_andMergesCustomPayDay() {
        val plan = CloudSyncPolicy.evaluateCollectionRestorePlan(
            forceFullSync = false,
            hasCompletedInitialRestore = true,
            cloudSyncTime = 500_000L,
            lastKnownCloudSyncTime = 300_000L,
            otWatermark = 300_000L,
            pieceWatermark = 300_000L,
            monthlyWatermark = 300_000L,
            deductionWatermark = 300_000L,
            trashWatermark = 300_000L,
            festivalBonusWatermark = 300_000L,
            tombstoneWatermark = 300_000L,
            personalExpenseWatermark = 260_000L
        )
        assertEquals(RestoreMode.DELTA, plan.restoreMode)
        assertEquals(200_000L, plan.personalExpenseSince)

        val (merged, changed) = CloudSyncPolicy.mergeCloudProfile(
            currentProfile = UserProfile(userName = "Salma", basicSalary = 10000.0, customPayDayOfMonth = 0),
            rootData = mapOf("userName" to "Salma", "basicSalary" to 10000.0, "customPayDayOfMonth" to 12),
            hasCompletedInitial = true,
            cloudSyncTime = 500_000L,
            preSyncKnownCloudSyncTime = 300_000L,
            forceFullSync = false,
            hasPendingLocalProfileEdit = false
        )
        assertTrue(changed)
        assertEquals(12, merged.customPayDayOfMonth)
    }

    @Test
    fun stage4FormattersAndSearchAliases_workCleanlyAcrossEnglishAndBengali() {
        val customInc = IncrementCalculator.calculate(
            currentBasicSalary = 15_000.0,
            incrementPercent = 5.0,
            isCustomSalary = true,
            currentCustomOtRate = 80.0
        )
        assertEquals(15_750.0, customInc.newBasic, 0.01)
        assertEquals(84.0, customInc.newOtRate, 0.01)

        val incSummaryBn = com.example.ui.components.formatIncrementSummary(isBengali = true, result = customInc)
        assertTrue(incSummaryBn.contains("বার্ষিক ইনক্রিমেন্ট"))
        assertTrue(incSummaryBn.contains("৫%"))

        val maternity = MaternityBenefitCalculator.calculate(
            expectedDeliveryDate = "2026-09-15",
            threeMonthsTotalWages = 39_000.0,
            threeMonthsActualWorkedDays = 78,
            hasSixMonthsService = true
        )!!
        val matSummaryEn = com.example.ui.components.formatMaternitySummary(isBengali = false, result = maternity)
        assertTrue(matSummaryEn.contains("Maternity Benefit Summary"))
        assertTrue(matSummaryEn.contains("1st Installment"))

        assertEquals("increment", com.example.util.GlobalSearchEngine.normalizeForSearch("  INCREMENT "))
        assertEquals("ইনক্রিমেন্ট 5%", com.example.util.GlobalSearchEngine.normalizeForSearch("ইনক্রিমেন্ট ৫%"))
    }

    @Test
    fun trashCountdownCalculator_formatsExactHms_handlesPartialSecondsSkewAndExpiry() {
        val baseNow = 1_700_000_000_000L
        val fullDayMs = TrashCountdownCalculator.RETENTION_MILLIS

        // Exact deletion time -> 24:00:00, not expired
        val atZero = TrashCountdownCalculator.calculateRemaining(deletedAtMillis = baseNow, nowMillis = baseNow)
        assertEquals(fullDayMs, atZero.remainingMillis)
        assertEquals("24:00:00", atZero.formattedHms)
        assertFalse(atZero.isExpired)

        // 1 second elapsed -> 23:59:59 (English & Bengali digits)
        val after1sEn = TrashCountdownCalculator.calculateRemaining(
            deletedAtMillis = baseNow,
            nowMillis = baseNow + 1_000L,
            isBnDigits = false
        )
        assertEquals("23:59:59", after1sEn.formattedHms)
        assertEquals(23, after1sEn.hours)
        assertEquals(59, after1sEn.minutes)
        assertEquals(59, after1sEn.seconds)
        assertFalse(after1sEn.isExpired)

        val after1sBn = TrashCountdownCalculator.calculateRemaining(
            deletedAtMillis = baseNow,
            nowMillis = baseNow + 1_000L,
            isBnDigits = true
        )
        assertEquals("২৩:৫৯:৫৯", after1sBn.formattedHms)

        // 12h 34m 56s elapsed -> 11:25:04 remaining
        val elapsedMid = ((12L * 3600L) + (34L * 60L) + 56L) * 1000L
        val midRes = TrashCountdownCalculator.calculateRemaining(
            deletedAtMillis = baseNow,
            nowMillis = baseNow + elapsedMid
        )
        assertEquals("11:25:04", midRes.formattedHms)
        assertFalse(midRes.isExpired)

        // Final partial second (500ms left) -> ceils to 00:00:01, not expired yet
        val partialFinal = TrashCountdownCalculator.calculateRemaining(
            deletedAtMillis = baseNow,
            nowMillis = baseNow + fullDayMs - 500L,
            isBnDigits = true
        )
        assertEquals(500L, partialFinal.remainingMillis)
        assertEquals("০০:০০:০১", partialFinal.formattedHms)
        assertFalse(partialFinal.isExpired)

        // Exact 24h boundary -> 00:00:00 and expired
        val exactExpiry = TrashCountdownCalculator.calculateRemaining(
            deletedAtMillis = baseNow,
            nowMillis = baseNow + fullDayMs
        )
        assertEquals(0L, exactExpiry.remainingMillis)
        assertEquals("00:00:00", exactExpiry.formattedHms)
        assertTrue(exactExpiry.isExpired)

        // Past 24h (25h elapsed) -> clamped 00:00:00 and expired
        val pastExpiry = TrashCountdownCalculator.calculateRemaining(
            deletedAtMillis = baseNow,
            nowMillis = baseNow + fullDayMs + 3_600_000L
        )
        assertEquals(0L, pastExpiry.remainingMillis)
        assertEquals("00:00:00", pastExpiry.formattedHms)
        assertTrue(pastExpiry.isExpired)

        // Clock skew (deletedAt in the future) -> clamped to 24:00:00, not expired
        val clockSkew = TrashCountdownCalculator.calculateRemaining(
            deletedAtMillis = baseNow + 120_000L,
            nowMillis = baseNow
        )
        assertEquals(fullDayMs, clockSkew.remainingMillis)
        assertEquals("24:00:00", clockSkew.formattedHms)
        assertFalse(clockSkew.isExpired)

        // Invalid deletedAt (<= 0L) -> safely treated as expired
        val invalidTs = TrashCountdownCalculator.calculateRemaining(deletedAtMillis = 0L, nowMillis = baseNow)
        assertEquals(0L, invalidTs.remainingMillis)
        assertEquals("00:00:00", invalidTs.formattedHms)
        assertTrue(invalidTs.isExpired)
    }

    @Test
    fun appToastPalette_enforcesHighContrastTextAndScreenSeparationInLightAndDark() {
        val appLightCardAndScreenSurfaces = listOf(
            com.example.ui.theme.BackgroundLight,
            com.example.ui.theme.SurfaceLight,
            com.example.ui.theme.SlateCanvasLight,
            com.example.ui.theme.SlateChipBgLight,
            com.example.ui.theme.PrimaryContainerLight,
            com.example.ui.theme.SecondaryContainerLight
        )
        val appDarkSurfaces = listOf(
            com.example.ui.theme.BackgroundDark,
            com.example.ui.theme.SurfaceDark,
            com.example.ui.theme.SlateCanvasDark,
            com.example.ui.theme.SlateCardDark,
            com.example.ui.theme.SlateSubCardDark
        )

        com.example.util.AppToastType.entries.forEach { type ->
            val lightVisuals = com.example.ui.components.AppToastPalette.resolve(type, isDarkTheme = false)
            val textContrastLight = com.example.ui.components.AppToastPalette.contrastRatio(
                lightVisuals.contentColor,
                lightVisuals.containerColor
            )
            assertTrue(
                "Light toast $type text contrast ($textContrastLight) must be >= 7.0 (WCAG AAA)",
                textContrastLight >= 7.0
            )
            appLightCardAndScreenSurfaces.forEach { screenColor ->
                val pillVsScreen = com.example.ui.components.AppToastPalette.contrastRatio(
                    lightVisuals.containerColor,
                    screenColor
                )
                assertTrue(
                    "Light toast $type container must stand out from app surface $screenColor (ratio=$pillVsScreen)",
                    pillVsScreen >= 4.5
                )
            }
            val borderVsHero = com.example.ui.components.AppToastPalette.contrastRatio(
                lightVisuals.borderColor.copy(alpha = 1f),
                com.example.ui.theme.EmeraldHeroStartLight
            )
            assertTrue(
                "Light toast $type luminous rim must stand out against deep emerald hero ($borderVsHero)",
                borderVsHero >= 4.5
            )

            val darkVisuals = com.example.ui.components.AppToastPalette.resolve(type, isDarkTheme = true)
            val textContrastDark = com.example.ui.components.AppToastPalette.contrastRatio(
                darkVisuals.contentColor,
                darkVisuals.containerColor
            )
            assertTrue(
                "Dark toast $type text contrast ($textContrastDark) must be >= 7.0 (WCAG AAA)",
                textContrastDark >= 7.0
            )
            appDarkSurfaces.forEach { screenColor ->
                val pillVsScreen = com.example.ui.components.AppToastPalette.contrastRatio(
                    darkVisuals.containerColor,
                    screenColor
                )
                assertTrue(
                    "Dark toast $type container must stand out from app surface $screenColor (ratio=$pillVsScreen)",
                    pillVsScreen >= 8.0
                )
            }
        }
    }

    @Test
    fun proguardRulesAndKeepXml_enforceReleaseSecurityAndR8FullModeSafety() {
        val proguardFile = listOf(
            java.io.File("proguard-rules.pro"),
            java.io.File("app/proguard-rules.pro")
        ).firstOrNull { it.exists() }
        assertNotNull("proguard-rules.pro must exist", proguardFile)
        val rules = proguardFile!!.readText()

        // 1. Debug/verbose/info log stripping (keep Log.w/e intact)
        assertTrue(rules.contains("-assumenosideeffects class android.util.Log"))
        assertTrue(rules.contains("public static int v(...)"))
        assertTrue(rules.contains("public static int d(...)"))
        assertTrue(rules.contains("public static int i(...)"))
        assertFalse(rules.contains("public static int e(...)"))
        assertFalse(rules.contains("public static int w(...)"))

        // 2. Targeted Room rules (DAO SQL impls allowed to obfuscate, entities/database kept)
        assertFalse(
            "Overly broad data.local.** wildcard should not expose Room DAO queries",
            rules.contains("-keep class com.example.data.local.** { *; }")
        )
        assertFalse(
            "Redundant data.model.** wildcard should be removed (entities are kept via @Entity)",
            rules.contains("-keep class com.example.data.model.** { *; }")
        )
        assertTrue(rules.contains("-keep class * extends androidx.room.RoomDatabase"))
        assertTrue(rules.contains("@androidx.room.Entity"))
        assertTrue(rules.contains("@androidx.room.Dao"))
        assertTrue(rules.contains("@androidx.room.TypeConverter"))

        // 3. Reflection/enum/crash-deobfuscation & SDK protections
        assertTrue(rules.contains("-keepclassmembers enum *"))
        assertTrue(rules.contains("FirebaseAppCheckException"))
        assertTrue(rules.contains("StandardIntegrityException"))
        assertTrue(rules.contains("ApiException"))
        assertTrue(rules.contains("FirebaseApiNotAvailableException"))
        assertTrue(rules.contains("-keepattributes SourceFile,LineNumberTable"))
        assertTrue(rules.contains("-renamesourcefileattribute SourceFile"))
        assertTrue(rules.contains("com.example.receiver.BootReceiver"))
        assertTrue(rules.contains("com.example.receiver.NotificationReceiver"))
        assertTrue(rules.contains("com.example.receiver.TrashAutoDeleteReceiver"))
        assertTrue(rules.contains("com.example.receiver.MyFirebaseMessagingService"))

        // 4. Resource Shrinker keep guard
        val keepXml = listOf(
            java.io.File("src/main/res/raw/keep.xml"),
            java.io.File("app/src/main/res/raw/keep.xml")
        ).firstOrNull { it.exists() }
        assertNotNull("res/raw/keep.xml must exist", keepXml)
        val keepText = keepXml!!.readText()
        assertTrue(keepText.contains("@drawable/ic_notification"))
        assertTrue(keepText.contains("@xml/backup_rules"))
        assertTrue(keepText.contains("@xml/data_extraction_rules"))
        assertTrue(keepText.contains("@xml/file_paths"))

        // 5. CloudSyncDiagnostics classifies AppCheck / Integrity class names accurately
        val integrityFailure = com.example.util.CloudSyncDiagnostics.classifyThrowable(
            RuntimeException("AppCheck attestation failed")
        )
        assertEquals(com.example.util.SyncFailureCategory.APP_CHECK_OR_INTEGRITY, integrityFailure.first)
    }
}

