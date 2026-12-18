package com.example

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.TrashItem
import com.example.data.model.UserProfile
import com.example.data.repository.MonthDataCounts
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.ui.viewmodel.computeMonthlySummary
import com.example.ui.viewmodel.resolveEffectiveMonthProfile
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.CloudSyncPolicy
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusType
import com.example.util.PdfReportAggregator
import com.example.util.RestoreMode
import com.example.util.ShareCardPeriod
import com.example.util.ShareSummaryCardGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthClearSyncAndAggregatorUnitTest {

    @Test
    fun trashItemMatchesYearMonth_handlesDateJsonAndEdgeCases() {
        val byDateOnly = TrashItem(
            id = 1L,
            itemType = "OT",
            originalId = 10L,
            title = "OT",
            subtitle = "Sub",
            date = "2026-08-14",
            jsonData = "{}"
        )
        assertTrue(byDateOnly.matchesYearMonth("2026-08"))
        assertFalse(byDateOnly.matchesYearMonth("2026-09"))

        val byJsonYearMonth = TrashItem(
            id = 2L,
            itemType = "PIECE",
            originalId = 11L,
            title = "Piece",
            subtitle = "Sub",
            date = "",
            jsonData = """{"id":11,"yearMonth":"2026-08","itemName":"Pocket"}"""
        )
        assertTrue(byJsonYearMonth.matchesYearMonth("2026-08"))
        assertFalse(byJsonYearMonth.matchesYearMonth("2026-07"))

        val byJsonDate = TrashItem(
            id = 3L,
            itemType = "ADVANCE",
            originalId = 12L,
            title = "Ded",
            subtitle = "Sub",
            date = "",
            jsonData = """{"id":12,"date":"2026-10-03"}"""
        )
        assertTrue(byJsonDate.matchesYearMonth("2026-10"))
        assertFalse(byJsonDate.matchesYearMonth("2026-11"))

        val malformed = TrashItem(
            id = 4L,
            itemType = "OT",
            originalId = 13L,
            title = "Broken",
            subtitle = "Sub",
            date = "",
            jsonData = "{not-valid-json"
        )
        assertFalse(malformed.matchesYearMonth("2026-08"))
        assertFalse(byDateOnly.matchesYearMonth(""))
        assertFalse(byDateOnly.matchesYearMonth("2026"))
    }

    @Test
    fun cloudSyncPolicy_evaluatesClearedMonthDeltaAndTombstonePrecedence() {
        val fullPlan = CloudSyncPolicy.evaluateCollectionRestorePlan(
            forceFullSync = false,
            hasCompletedInitialRestore = false,
            cloudSyncTime = 500_000L,
            lastKnownCloudSyncTime = 0L,
            otWatermark = 0L,
            pieceWatermark = 0L,
            monthlyWatermark = 0L,
            deductionWatermark = 0L,
            trashWatermark = 0L,
            clearedMonthWatermark = 100_000L
        )
        assertEquals(RestoreMode.FULL, fullPlan.restoreMode)
        assertNull(fullPlan.clearedMonthSince)

        val deltaPlan = CloudSyncPolicy.evaluateCollectionRestorePlan(
            forceFullSync = false,
            hasCompletedInitialRestore = true,
            cloudSyncTime = 500_000L,
            lastKnownCloudSyncTime = 200_000L,
            otWatermark = 200_000L,
            pieceWatermark = 200_000L,
            monthlyWatermark = 200_000L,
            deductionWatermark = 200_000L,
            trashWatermark = 200_000L,
            clearedMonthWatermark = 180_000L
        )
        assertEquals(RestoreMode.DELTA, deltaPlan.restoreMode)
        assertEquals(120_000L, deltaPlan.clearedMonthSince)

        // Newer local restore wins over older MONTHLY_SALARY / CLEARED_MONTH tombstone
        assertFalse(
            CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                tombstoneDeletedAt = 1000L,
                localRecordTimestamp = 2000L,
                isPendingLocalUpload = false
            )
        )
        assertTrue(
            CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                tombstoneDeletedAt = 3000L,
                localRecordTimestamp = 2000L,
                isPendingLocalUpload = false
            )
        )
        assertFalse(
            CloudSyncPolicy.shouldApplyRemoteDeleteTombstone(
                tombstoneDeletedAt = 5000L,
                localRecordTimestamp = 1000L,
                isPendingLocalUpload = true
            )
        )
    }

    @Test
    fun monthDataCounts_calculatesTotalAndAnyCorrectly() {
        val empty = MonthDataCounts("2026-08")
        assertEquals(0, empty.totalRecordsCount)
        assertFalse(empty.hasAnyData)

        val populated = MonthDataCounts(
            yearMonth = "2026-08",
            otCount = 5,
            pieceCount = 2,
            deductionCount = 1,
            personalExpenseCount = 3,
            trashCount = 1,
            hasMonthlySnapshot = true,
            hasFestivalBonus = true,
            isCleared = false
        )
        assertEquals(14, populated.totalRecordsCount)
        assertTrue(populated.hasAnyData)
    }

    @Test
    fun computeMonthlySummary_andEffectiveProfile_zeroOutWhenMonthIsCleared() {
        val profile = UserProfile(
            userName = "Rahim",
            companyName = "Apex Textile",
            designation = "Operator",
            workerId = "OP-101",
            grade = "G-4",
            basicSalary = 20000.0,
            attendanceBonus = 1500.0,
            nightBillRate = 120.0,
            tiffinBillRate = 60.0,
            monthlyOtTargetHours = 50.0,
            language = "bn",
            hasAcceptedPrivacyPolicy = true
        )
        val otList = listOf(
            OvertimeRecord(
                id = 1L,
                date = "2026-08-10",
                yearMonth = "2026-08",
                otHours = 4.0,
                hasNightBill = true,
                hasTiffinBill = true,
                hourlyRateSnapshot = 192.3
            )
        )
        val pieceList = listOf(
            PieceRateRecord(
                id = 1L,
                date = "2026-08-10",
                yearMonth = "2026-08",
                itemName = "Collar",
                pieceCount = 100,
                ratePerPiece = 5.0,
                totalAmount = 500.0
            )
        )
        val dedList = listOf(
            DeductionRecord(id = 1L, type = "ADVANCE", date = "2026-08-10", yearMonth = "2026-08", amount = 1000.0)
        )
        val bonus = FestivalBonusEntry(yearMonth = "2026-08", isEnabled = true, bonusType = FestivalBonusType.EID_UL_FITR)

        val clearedSummary = computeMonthlySummary(
            selectedYearMonth = "2026-08",
            currentCalendarYm = "2026-08",
            profile = profile,
            monthSnapshot = null,
            otList = otList,
            pieceList = pieceList,
            deductionList = dedList,
            festivalBonusEntry = bonus,
            isMonthCleared = true
        )
        assertTrue(clearedSummary.isMonthCleared)
        assertEquals(0.0, clearedSummary.basicSalary, 0.001)
        assertEquals(0.0, clearedSummary.grossSalary, 0.001)
        assertEquals(0.0, clearedSummary.hourlyOtRate, 0.001)
        assertEquals(0.0, clearedSummary.totalOtHours, 0.001)
        assertEquals(0.0, clearedSummary.totalOtAmount, 0.001)
        assertEquals(0.0, clearedSummary.totalPieceAmount, 0.001)
        assertEquals(0.0, clearedSummary.attendanceBonus, 0.001)
        assertEquals(0.0, clearedSummary.festivalBonus, 0.001)
        assertEquals(0.0, clearedSummary.totalEstimatedEarnings, 0.001)
        assertEquals(0.0, clearedSummary.targetHours, 0.001)
        assertEquals("", clearedSummary.userName)
        assertEquals("", clearedSummary.companyName)

        val activeSummary = computeMonthlySummary(
            selectedYearMonth = "2026-08",
            currentCalendarYm = "2026-08",
            profile = profile,
            monthSnapshot = null,
            otList = otList,
            pieceList = pieceList,
            deductionList = dedList,
            festivalBonusEntry = bonus,
            isMonthCleared = false
        )
        assertFalse(activeSummary.isMonthCleared)
        assertTrue(activeSummary.totalEstimatedEarnings > 20000.0)

        val clearedEffProfile = resolveEffectiveMonthProfile(profile, null, isMonthCleared = true)
        assertEquals(0.0, clearedEffProfile.basicSalary, 0.001)
        assertEquals(0.0, clearedEffProfile.attendanceBonus, 0.001)
        assertEquals(0.0, clearedEffProfile.nightBillRate, 0.001)
        assertEquals(0.0, clearedEffProfile.tiffinBillRate, 0.001)
        assertEquals("bn", clearedEffProfile.language)
        assertTrue(clearedEffProfile.hasAcceptedPrivacyPolicy)
    }

    @Test
    fun annualAnalyticsAggregator_zerosClearedMonthsIncludingCurrentCalendarMonth() {
        val profile = UserProfile(basicSalary = 15000.0, attendanceBonus = 1000.0)
        val otJuly = OvertimeRecord(
            id = 1L,
            date = "2026-07-05",
            yearMonth = "2026-07",
            otHours = 3.0,
            hourlyRateSnapshot = 144.23
        )
        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-08",
            profile = profile,
            allMonthSettings = listOf(MonthlySalarySettings(yearMonth = "2026-07", basicSalary = 15000.0)),
            allOtRecords = listOf(otJuly),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = emptyMap(),
            clearedMonths = setOf("2026-08")
        )

        val july = metrics.first { it.yearMonth == "2026-07" }
        val aug = metrics.first { it.yearMonth == "2026-08" }
        assertTrue(july.hasActivity)
        assertTrue(july.totalIncome > 15000.0)

        assertFalse(aug.hasActivity)
        assertEquals(0.0, aug.totalIncome, 0.001)
        assertEquals(0.0, aug.grossSalary, 0.001)
        assertEquals(0.0, aug.otHours, 0.001)

        val insights = AnnualAnalyticsAggregator.computeInsights(metrics)
        assertEquals(1, insights.activeMonthsCount)
        assertEquals(july.totalIncome, insights.totalYearIncome, 0.001)
    }

    @Test
    fun pdfReportAggregator_andShareCard_respectClearedMonths() {
        val profile = UserProfile(
            userName = "Karim",
            basicSalary = 12000.0,
            nightBillRate = 100.0
        )
        val otJuly = OvertimeRecord(
            id = 1L,
            date = "2026-07-28",
            yearMonth = "2026-07",
            otHours = 2.0,
            hourlyRateSnapshot = 120.0
        )
        val otAug = OvertimeRecord(
            id = 2L,
            date = "2026-08-05",
            yearMonth = "2026-08",
            otHours = 5.0,
            hasNightBill = true,
            hourlyRateSnapshot = 120.0
        )
        val cleared = setOf("2026-08")

        val monthlyPayload = PdfReportAggregator.buildMonthlyPayload(
            targetYearMonth = "2026-08",
            currentCalendarYm = "2026-08",
            profile = profile,
            allMonthSettings = emptyList(),
            allOtRecords = listOf(otJuly, otAug),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = emptyMap(),
            clearedMonths = cleared
        )
        assertTrue(monthlyPayload.summary.isMonthCleared)
        assertEquals(0.0, monthlyPayload.summary.totalEstimatedEarnings, 0.001)
        assertTrue(monthlyPayload.otRecords.isEmpty())

        val clearedRange = PdfReportAggregator.buildDateRangeStatementPayload(
            startDate = "2026-08-01",
            endDate = "2026-08-15",
            selectedMonthFallback = "2026-08",
            profile = profile,
            fallbackSummary = MonthlySummaryState(hourlyOtRate = 120.0, effectiveNightRate = 100.0),
            allMonthSettings = emptyList(),
            allOtRecords = listOf(otJuly, otAug),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            clearedMonths = cleared
        )
        assertTrue(clearedRange.summary.isMonthCleared)
        assertEquals(0.0, clearedRange.totalOtHours, 0.001)
        assertEquals(0.0, clearedRange.netStatementTotal, 0.001)
        assertEquals(0.0, clearedRange.summary.hourlyOtRate, 0.001)

        val mixedRange = PdfReportAggregator.buildDateRangeStatementPayload(
            startDate = "2026-07-25",
            endDate = "2026-08-10",
            selectedMonthFallback = "2026-07",
            profile = profile,
            fallbackSummary = MonthlySummaryState(hourlyOtRate = 120.0),
            allMonthSettings = emptyList(),
            allOtRecords = listOf(otJuly, otAug),
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            clearedMonths = cleared
        )
        assertFalse(mixedRange.summary.isMonthCleared)
        assertEquals(2.0, mixedRange.totalOtHours, 0.001)
        assertEquals(240.0, mixedRange.netStatementTotal, 0.001)

        val shareMonthly = ShareSummaryCardGenerator.buildSummaryData(
            period = ShareCardPeriod.MONTHLY,
            selectedMonth = "2026-08",
            profile = profile,
            summary = MonthlySummaryState(grossSalary = 18000.0, totalEstimatedEarnings = 19000.0),
            otRecords = listOf(otAug),
            pieceRecords = emptyList(),
            deductions = emptyList(),
            langTag = "en",
            defaultCompanyName = "Garments",
            clearedMonths = cleared
        )
        assertFalse(shareMonthly.hasEntries)
        assertEquals(0.0, shareMonthly.headlineAmount, 0.001)
    }

    @Test
    fun cloudSyncPolicy_timestampGatedOfflineClear_protectsNewerRecordsAndRestores() {
        val clearedAt = 1_760_000_000_000L

        // Legacy/empty timestamp or <= clearedAt doc gets wiped safely
        assertTrue(CloudSyncPolicy.shouldDeleteCloudDocForLocalClear(0L, clearedAt))
        assertTrue(CloudSyncPolicy.shouldDeleteCloudDocForLocalClear(clearedAt - 10_000L, clearedAt))
        assertTrue(CloudSyncPolicy.shouldDeleteCloudDocForLocalClear(clearedAt, clearedAt))

        // Record created/updated strictly after clearedAt on Device B is strictly preserved
        assertFalse(CloudSyncPolicy.shouldDeleteCloudDocForLocalClear(clearedAt + 1L, clearedAt))
        assertFalse(CloudSyncPolicy.shouldDeleteCloudDocForLocalClear(clearedAt + 60_000L, clearedAt))

        // Timestamp extractor prioritizes max across updatedAt, createdAt, lockedAt, deletedAt
        assertEquals(
            500L,
            CloudSyncPolicy.extractCloudDocTimestampMillis(
                mapOf("createdAt" to 100L, "updatedAt" to 500L, "lockedAt" to 200L)
            )
        )
        assertEquals(
            300L,
            CloudSyncPolicy.extractCloudDocTimestampMillis(
                mapOf("createdAt" to 300L)
            )
        )
        assertEquals(
            0L,
            CloudSyncPolicy.extractCloudDocTimestampMillis(emptyMap())
        )

        // Remote restore / activity newer than local offline clear forces local clear abort
        assertTrue(CloudSyncPolicy.shouldAbortStaleLocalClearForCloudActivity(clearedAt, clearedAt + 1L))
        assertFalse(CloudSyncPolicy.shouldAbortStaleLocalClearForCloudActivity(clearedAt, clearedAt))
        assertFalse(CloudSyncPolicy.shouldAbortStaleLocalClearForCloudActivity(clearedAt, 0L))
    }

    @Test
    fun salaryOnboardingPolicy_suppressesMissingOtWhenRunningMonthCleared() {
        val baseState = com.example.util.StartupPopupGateState(
            isAppReady = true,
            isProfileLoaded = true,
            isInitialUpdateCheckSettled = true,
            isAuthLoading = false,
            isSigningOut = false,
            hasUpdateDialog = false,
            hasConsentDialog = false,
            hasQuickOtTrigger = false,
            isAnySheetOrDialogOpen = false,
            currentTab = 0,
            isSalaryConfigured = true,
            hasCheckedMissingSalaryThisSession = false,
            hasCheckedMissingOtThisSession = false,
            isCloudRestoreReady = true,
            isPostSignInRestoring = false,
            isRunningMonthCleared = true
        )

        assertEquals(
            com.example.util.StartupPopupAction.NONE,
            com.example.util.SalaryOnboardingPolicy.evaluateStartupPopupAction(baseState)
        )
        assertEquals(
            com.example.util.StartupPopupAction.CHECK_MISSING_OT,
            com.example.util.SalaryOnboardingPolicy.evaluateStartupPopupAction(
                baseState.copy(isRunningMonthCleared = false)
            )
        )
    }
}
