package com.example

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.computeMonthlySummary
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusCalculator
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusType
import com.example.util.OtCalendarHelper
import com.example.util.OtFilterCategory
import com.example.util.PunchTimeOtCalculator
import com.example.util.ShareCardPeriod
import com.example.util.ShareSummaryCardGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpgradesAndCalculationsTest {

    @Test
    fun punchTimeOt_standardDayWithLunchBreak_calculatesExactOtAndTiffinHint() {
        // 08:00 AM (480) to 09:00 PM (1260), 60 min break, 8h duty => 13h - 1h - 8h = 4.0h OT + tiffin hint
        val result = PunchTimeOtCalculator.calculateFromPunchTime(
            inMinutes = 8 * 60,
            outMinutes = 21 * 60,
            breakMinutes = 60,
            regularDutyMinutes = 8 * 60,
            isHolidayOrWeeklyOff = false
        )
        assertTrue(result.hasValidSpan)
        assertFalse(result.isCrossMidnight)
        assertEquals(4.0, result.otHours, 0.001)
        assertTrue(result.suggestTiffinBill)
        assertFalse(result.suggestNightShift)
    }

    @Test
    fun punchTimeOt_crossMidnightNightShift_detectsMidnightCrossingAndNightBill() {
        // 08:00 PM (1200) to 07:00 AM (420), 60 min break => span 11h, net 10h, OT 2.0h
        val result = PunchTimeOtCalculator.calculateFromPunchTime(
            inMinutes = 20 * 60,
            outMinutes = 7 * 60,
            breakMinutes = 60,
            regularDutyMinutes = 8 * 60,
            isHolidayOrWeeklyOff = false
        )
        assertTrue(result.hasValidSpan)
        assertTrue(result.isCrossMidnight)
        assertTrue(result.suggestNightShift)
        assertTrue(result.suggestNightBill)
        assertEquals(2.0, result.otHours, 0.001)
    }

    @Test
    fun punchTimeOt_holidayDuty_countsAllWorkedHoursAsOt() {
        // 08:00 AM to 05:00 PM, 60 min break on Holiday => 8.0h OT
        val result = PunchTimeOtCalculator.calculateFromPunchTime(
            inMinutes = 8 * 60,
            outMinutes = 17 * 60,
            breakMinutes = 60,
            regularDutyMinutes = 8 * 60,
            isHolidayOrWeeklyOff = true
        )
        assertEquals(8.0, result.otHours, 0.001)
    }

    @Test
    fun otCalendarHelper_buildsAlignedMonthGridAndFiltersCorrectly() {
        val records = listOf(
            OvertimeRecord(id = 1, date = "2026-04-02", yearMonth = "2026-04", otHours = 3.0, shiftType = "REGULAR", hasTiffinBill = true),
            OvertimeRecord(id = 2, date = "2026-04-05", yearMonth = "2026-04", otHours = 2.0, shiftType = "NIGHT", hasNightBill = true),
            OvertimeRecord(id = 3, date = "2026-04-10", yearMonth = "2026-04", otHours = 8.0, shiftType = "HOLIDAY", isHoliday = true),
            OvertimeRecord(id = 4, date = "2026-04-12", yearMonth = "2026-04", otHours = 0.0, shiftType = "ABSENT"),
            OvertimeRecord(id = 5, date = "2026-04-14", yearMonth = "2026-04", otHours = 0.0, shiftType = "LEAVE"),
            OvertimeRecord(id = 6, date = "2026-04-17", yearMonth = "2026-04", otHours = 4.0, shiftType = "WEEKLY_OFF")
        )

        val cells = OtCalendarHelper.buildMonthGridCells("2026-04", records, todayDateStr = "2026-04-10")
        // April has 30 days, aligned to full 7-day weeks
        assertEquals(0, cells.size % 7)
        val nonNullCells = cells.filterNotNull()
        assertEquals(30, nonNullCells.size)
        assertTrue(nonNullCells.first { it.dateStr == "2026-04-10" }.isToday)

        assertEquals(6, OtCalendarHelper.filterRecords(records, OtFilterCategory.ALL).size)
        assertEquals(4, OtCalendarHelper.filterRecords(records, OtFilterCategory.OVERTIME).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.NIGHT).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.HOLIDAY).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.ABSENT).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.LEAVE).size)
        assertEquals(1, OtCalendarHelper.filterRecords(records, OtFilterCategory.WEEKLY_OFF).size)
    }

    @Test
    fun festivalBonusCalculator_basicGrossCustomAndProRataTenure() {
        val basicEntry = FestivalBonusEntry(
            yearMonth = "2026-03",
            bonusType = FestivalBonusType.EID_UL_FITR,
            baseType = FestivalBonusBaseType.BASIC,
            percentage = 100,
            serviceMonths = 12
        )
        assertEquals(10000.0, FestivalBonusCalculator.calculateBonusAmount(basicEntry, 10000.0, 17450.0), 0.001)

        // 6 months tenure => 50% pro-rata
        val proRataEntry = basicEntry.copy(serviceMonths = 6)
        assertEquals(5000.0, FestivalBonusCalculator.calculateBonusAmount(proRataEntry, 10000.0, 17450.0), 0.001)

        // Gross 50%
        val grossEntry = basicEntry.copy(baseType = FestivalBonusBaseType.GROSS, percentage = 50, serviceMonths = 12)
        assertEquals(8725.0, FestivalBonusCalculator.calculateBonusAmount(grossEntry, 10000.0, 17450.0), 0.001)

        // Custom amount
        val customEntry = basicEntry.copy(baseType = FestivalBonusBaseType.CUSTOM, customAmount = 7500.0)
        assertEquals(7500.0, FestivalBonusCalculator.calculateBonusAmount(customEntry, 10000.0, 17450.0), 0.001)
    }

    @Test
    fun annualAnalyticsAndSummary_includesFestivalBonusAndAggregates12Months() {
        val profile = UserProfile(basicSalary = 10000.0, attendanceBonus = 1000.0)
        val otList = listOf(
            OvertimeRecord(id = 1, date = "2026-03-05", yearMonth = "2026-03", otHours = 4.0, shiftType = "REGULAR"),
            OvertimeRecord(id = 2, date = "2026-04-08", yearMonth = "2026-04", otHours = 2.0, shiftType = "REGULAR")
        )
        val bonusMap = mapOf(
            "2026-03" to FestivalBonusEntry(
                yearMonth = "2026-03",
                bonusType = FestivalBonusType.EID_UL_FITR,
                baseType = FestivalBonusBaseType.BASIC,
                percentage = 100,
                serviceMonths = 12
            )
        )

        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-04",
            profile = profile,
            allMonthSettings = emptyList(),
            allOtRecords = otList,
            allPieceRecords = emptyList(),
            allDeductions = emptyList(),
            festivalBonusesByMonth = bonusMap
        )

        assertEquals(12, metrics.size)
        val march = metrics[2]
        assertEquals("2026-03", march.yearMonth)
        assertEquals(4.0, march.otHours, 0.001)
        assertEquals(10000.0, march.festivalBonus, 0.001)
        assertTrue(march.totalIncome > 10000.0)
    }

    @Test
    fun shareSummaryCardGenerator_weekly7DayWindowFiltersAccurately() {
        val profile = UserProfile(basicSalary = 10000.0, nightBillRate = 100.0, tiffinBillRate = 50.0)
        val otRecords = listOf(
            OvertimeRecord(id = 1, date = "2026-04-01", yearMonth = "2026-04", otHours = 5.0), // outside 7-day window ending Apr 14
            OvertimeRecord(id = 2, date = "2026-04-08", yearMonth = "2026-04", otHours = 2.0, hasTiffinBill = true), // inside
            OvertimeRecord(id = 3, date = "2026-04-14", yearMonth = "2026-04", otHours = 3.0, hasNightBill = true)  // inside
        )
        val pieceRecords = listOf(
            PieceRateRecord(id = 1, date = "2026-04-02", yearMonth = "2026-04", itemName = "Collar", pieceCount = 100, ratePerPiece = 5.0, totalAmount = 500.0), // outside
            PieceRateRecord(id = 2, date = "2026-04-12", yearMonth = "2026-04", itemName = "Sleeve", pieceCount = 50, ratePerPiece = 4.0, totalAmount = 200.0)   // inside
        )
        val deductions = listOf(
            DeductionRecord(id = 1, type = "ADVANCE", date = "2026-04-10", yearMonth = "2026-04", amount = 150.0) // inside
        )

        val summary = computeMonthlySummary(
            selectedYearMonth = "2026-04",
            currentCalendarYm = "2026-04",
            profile = profile,
            monthSnapshot = null,
            otList = otRecords,
            pieceList = pieceRecords,
            deductionList = deductions
        )

        val weekly = ShareSummaryCardGenerator.buildSummaryData(
            period = ShareCardPeriod.WEEKLY_7_DAYS,
            selectedMonth = "2026-04",
            profile = profile,
            summary = summary,
            otRecords = otRecords,
            pieceRecords = pieceRecords,
            deductions = deductions,
            langTag = "en",
            defaultCompanyName = "Factory",
            todayDateStr = "2026-04-14"
        )

        assertEquals("2026-04-08 – 2026-04-14", weekly.periodLabel)
        assertEquals(2, weekly.workDays)
        assertEquals(5.0, weekly.otHours, 0.001)
        assertEquals(200.0, weekly.pieceAmount, 0.001)
        assertEquals(150.0, weekly.deductionAmount, 0.001)
    }

    @Test
    fun shareSummaryCardGenerator_crossMonthCustomRange_aggregatesAcrossMonthsWithSnapshotsAndSwaps() {
        val profile = UserProfile(
            basicSalary = 12000.0,
            isCustomSalary = true,
            customOtRate = 100.0,
            nightBillRate = 150.0,
            tiffinBillRate = 60.0
        )
        val novSettings = MonthlySalarySettings(
            yearMonth = "2026-11",
            basicSalary = 10000.0,
            isCustomSalary = true,
            customOtRate = 80.0,
            nightBillRate = 100.0,
            tiffinBillRate = 40.0
        )
        val allOtRecords = listOf(
            // Nov 27 outside range
            OvertimeRecord(id = 1, date = "2026-11-27", yearMonth = "2026-11", otHours = 4.0),
            // Nov 28 inside range (Bengali digits date), uses Nov snapshot rate 80.0 + night 100.0
            OvertimeRecord(id = 2, date = "২০২৬-১১-২৮", yearMonth = "2026-11", otHours = 3.0, hasNightBill = true),
            // Dec 4 inside range (unpadded day), uses Dec profile rate 100.0 + tiffin 60.0
            OvertimeRecord(id = 3, date = "2026-12-4", yearMonth = "2026-12", otHours = 2.0, hasTiffinBill = true)
        )
        val allPieceRecords = listOf(
            PieceRateRecord(id = 1, date = "2026-11-29", yearMonth = "2026-11", itemName = "Collar", pieceCount = 20, ratePerPiece = 10.0, totalAmount = 200.0),
            PieceRateRecord(id = 2, date = "2026-12-02", yearMonth = "2026-12", itemName = "Pocket", pieceCount = 10, ratePerPiece = 15.0, totalAmount = 150.0),
            PieceRateRecord(id = 3, date = "2026-12-10", yearMonth = "2026-12", itemName = "Outside", pieceCount = 50, ratePerPiece = 10.0, totalAmount = 500.0)
        )
        val allDeductions = listOf(
            DeductionRecord(id = 1, type = "ADVANCE", date = "2026-11-30", yearMonth = "2026-11", amount = 100.0)
        )

        val decSummary = computeMonthlySummary(
            selectedYearMonth = "2026-12",
            currentCalendarYm = "2026-12",
            profile = profile,
            monthSnapshot = null,
            otList = allOtRecords.filter { it.yearMonth == "2026-12" },
            pieceList = allPieceRecords.filter { it.yearMonth == "2026-12" },
            deductionList = emptyList()
        )

        // Pass inverted dates intentionally to verify auto-swap protection
        val cardData = ShareSummaryCardGenerator.buildSummaryData(
            period = ShareCardPeriod.WEEKLY_7_DAYS,
            selectedMonth = "2026-12",
            profile = profile,
            summary = decSummary,
            otRecords = allOtRecords,
            pieceRecords = allPieceRecords,
            deductions = allDeductions,
            langTag = "en",
            defaultCompanyName = "Factory",
            todayDateStr = "2026-12-16",
            customStartDate = "2026-12-04",
            customEndDate = "2026-11-28",
            allMonthSettings = listOf(novSettings)
        )

        assertEquals("2026-11-28 – 2026-12-04", cardData.periodLabel)
        assertTrue(cardData.isCustomRange)
        assertEquals(2, cardData.workDays)
        assertEquals(5.0, cardData.otHours, 0.001)
        // Nov: 3h * 80 = 240; Dec: 2h * 100 = 200 => total OT = 440
        assertEquals(440.0, cardData.otAmount, 0.001)
        // Nov night 100 + Dec tiffin 60 = 160
        assertEquals(160.0, cardData.allowancesAndExtras, 0.001)
        // Piece: 200 + 150 = 350
        assertEquals(350.0, cardData.pieceAmount, 0.001)
        assertEquals(100.0, cardData.deductionAmount, 0.001)
        // Headline net = 440 + 160 + 350 - 100 = 850
        assertEquals(850.0, cardData.headlineAmount, 0.001)
    }

    @Test
    fun annualAnalyticsInsights_computesActiveAveragesBestMonthMomAndGoalCorrectly() {
        val profile = UserProfile(basicSalary = 10000.0, attendanceBonus = 500.0)
        val otList = listOf(
            OvertimeRecord(id = 1, date = "2026-01-10", yearMonth = "2026-01", otHours = 10.0, shiftType = "REGULAR"),
            OvertimeRecord(id = 2, date = "2026-02-12", yearMonth = "2026-02", otHours = 20.0, shiftType = "REGULAR"),
            OvertimeRecord(id = 3, date = "2026-03-15", yearMonth = "2026-03", otHours = 5.0, shiftType = "REGULAR")
        )
        val pieceList = listOf(
            PieceRateRecord(id = 1, date = "2026-02-15", yearMonth = "2026-02", itemName = "Item", pieceCount = 100, ratePerPiece = 10.0, totalAmount = 1000.0)
        )
        val dedList = listOf(
            DeductionRecord(id = 1, type = "ADVANCE", date = "2026-03-20", yearMonth = "2026-03", amount = 500.0)
        )

        val metrics = AnnualAnalyticsAggregator.aggregateYear(
            targetYear = "2026",
            currentCalendarYm = "2026-03",
            profile = profile,
            allMonthSettings = emptyList(),
            allOtRecords = otList,
            allPieceRecords = pieceList,
            allDeductions = dedList,
            festivalBonusesByMonth = emptyMap()
        )

        val insights = AnnualAnalyticsAggregator.computeInsights(metrics, annualGoalAmount = 100000.0)

        // Only Jan, Feb, Mar active — remaining 9 empty months must NOT dilute averages
        assertEquals(3, insights.activeMonthsCount)
        assertEquals(35.0, insights.totalOtHours, 0.001)
        assertEquals(35.0 / 3.0, insights.averageMonthlyOtHours, 0.001)
        assertEquals(2, insights.bestMonth?.monthNumber) // Feb has highest OT + 1000 piece
        assertEquals(3, insights.latestActiveMonth?.monthNumber)
        assertEquals(1000.0, insights.totalPieceAmount, 0.001)
        assertEquals(500.0, insights.totalDeductions, 0.001)

        // Verify MoM safe handling: Jan (no prior month) is null, Mar vs Feb is negative
        assertNull(AnnualAnalyticsAggregator.getMomChangeForMonth(metrics, 1))
        val marMom = AnnualAnalyticsAggregator.getMomChangeForMonth(metrics, 3)
        assertTrue(marMom != null && marMom < 0.0)
        assertNull(AnnualAnalyticsAggregator.computeMomChangePercent(10000.0, 0.0))

        // Goal progress check
        assertFalse(insights.isGoalReached)
        assertTrue(insights.goalProgressFraction in 0.4f..0.8f)
        assertEquals(100000.0 - insights.totalYearIncome, insights.goalRemainingAmount, 0.001)
    }
}
