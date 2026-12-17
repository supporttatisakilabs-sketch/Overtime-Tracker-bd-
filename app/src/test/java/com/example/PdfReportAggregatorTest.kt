package com.example

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusType
import com.example.util.PdfReportAggregator
import org.junit.Assert.assertEquals
import org.junit.Test

class PdfReportAggregatorTest {

    @Test
    fun stepYearMonth_handlesYearBoundariesAndDelta() {
        assertEquals("2025-12", PdfReportAggregator.stepYearMonth("2026-01", -1))
        assertEquals("2026-01", PdfReportAggregator.stepYearMonth("2025-12", 1))
        assertEquals("2026-04", PdfReportAggregator.stepYearMonth("2026-02", 2))
    }

    @Test
    fun resolveMonthToTodayRange_capsCurrentMonthAtTodayAndEndsPastMonthAtMaxDay() {
        assertEquals(
            "2026-04-01" to "2026-04-12",
            PdfReportAggregator.resolveMonthToTodayRange("2026-04", todayDateStr = "2026-04-12")
        )
        assertEquals(
            "2026-02-01" to "2026-02-28",
            PdfReportAggregator.resolveMonthToTodayRange("2026-02", todayDateStr = "2026-04-12")
        )
    }

    @Test
    fun countInclusiveDays_countsSingleAndMultiMonthRanges() {
        assertEquals(1, PdfReportAggregator.countInclusiveDays("2026-04-10", "2026-04-10"))
        assertEquals(8, PdfReportAggregator.countInclusiveDays("2026-03-28", "2026-04-04"))
    }

    @Test
    fun buildMonthlyPayload_isolatesSelectedMonthRecordsAndFestivalBonus() {
        val profile = UserProfile(
            companyName = "Delta Apparel Ltd",
            userName = "Karim Mia",
            basicSalary = 8000.0,
            houseRent = 4000.0,
            medicalAllowance = 750.0,
            conveyanceAllowance = 450.0,
            foodAllowance = 800.0
        )
        val settingsMarch = MonthlySalarySettings(
            yearMonth = "2026-03",
            basicSalary = 8000.0,
            grossSalary = 14000.0,
            hourlyOtRate = 100.0,
            nightBillRate = 120.0,
            tiffinBillRate = 50.0
        )
        val otMarch = OvertimeRecord(
            id = 1L,
            date = "2026-03-15",
            yearMonth = "2026-03",
            otHours = 4.0,
            hasNightBill = true,
            shiftType = "NIGHT"
        )
        val otApril = OvertimeRecord(
            id = 2L,
            date = "2026-04-02",
            yearMonth = "2026-04",
            otHours = 3.0,
            shiftType = "REGULAR"
        )
        val pieceMarch = PieceRateRecord(
            id = 10L,
            date = "2026-03-18",
            yearMonth = "2026-03",
            itemName = "Collar",
            pieceCount = 100,
            ratePerPiece = 5.0,
            totalAmount = 500.0
        )
        val dedMarch = DeductionRecord(
            id = 20L,
            type = "ADVANCE",
            date = "2026-03-20",
            yearMonth = "2026-03",
            amount = 300.0
        )
        val bonusMarch = FestivalBonusEntry(
            yearMonth = "2026-03",
            isEnabled = true,
            bonusType = FestivalBonusType.EID_UL_FITR,
            baseType = FestivalBonusBaseType.BASIC,
            percentage = 100,
            serviceMonths = 12
        )

        val payload = PdfReportAggregator.buildMonthlyPayload(
            targetYearMonth = "2026-03",
            currentCalendarYm = "2026-04",
            profile = profile,
            allMonthSettings = listOf(settingsMarch),
            allOtRecords = listOf(otMarch, otApril),
            allPieceRecords = listOf(pieceMarch),
            allDeductions = listOf(dedMarch),
            festivalBonusesByMonth = mapOf("2026-03" to bonusMarch)
        )

        assertEquals("2026-03", payload.yearMonth)
        assertEquals(1, payload.otRecords.size)
        assertEquals(4.0, payload.summary.totalOtHours, 0.01)
        assertEquals(400.0, payload.summary.totalOtAmount, 0.01)
        assertEquals(120.0, payload.summary.nightBillTotal, 0.01)
        assertEquals(500.0, payload.summary.totalPieceAmount, 0.01)
        assertEquals(8000.0, payload.summary.festivalBonus, 0.01)
        assertEquals(300.0, payload.summary.advanceDeduction, 0.01)
    }

    @Test
    fun buildDateRangeStatementPayload_crossMonthRatesAndReversedDatesWorkCleanly() {
        val profile = UserProfile(
            companyName = "Delta Apparel Ltd",
            userName = "Karim Mia",
            basicSalary = 9000.0,
            nightBillRate = 100.0,
            tiffinBillRate = 50.0
        )
        val settingsMarch = MonthlySalarySettings(
            yearMonth = "2026-03",
            basicSalary = 9000.0,
            grossSalary = 15000.0,
            hourlyOtRate = 80.0,
            nightBillRate = 100.0,
            tiffinBillRate = 40.0
        )
        val settingsApril = MonthlySalarySettings(
            yearMonth = "2026-04",
            basicSalary = 12000.0,
            grossSalary = 19000.0,
            hourlyOtRate = 120.0,
            nightBillRate = 150.0,
            tiffinBillRate = 60.0
        )

        val records = listOf(
            // Inside range (March): 2h * 80 + Night 100
            OvertimeRecord(
                id = 1L,
                date = "2026-03-30",
                yearMonth = "2026-03",
                otHours = 2.0,
                hasNightBill = true,
                shiftType = "NIGHT"
            ),
            // Inside range (April): 3h * 150 (explicit snapshot overrides month setting 120) + Tiffin 60
            OvertimeRecord(
                id = 2L,
                date = "2026-04-02",
                yearMonth = "2026-04",
                otHours = 3.0,
                hasTiffinBill = true,
                hourlyRateSnapshot = 150.0,
                shiftType = "REGULAR"
            ),
            // Inside range (April): Absent day -> 12000 / 30 = 400
            OvertimeRecord(
                id = 3L,
                date = "2026-04-03",
                yearMonth = "2026-04",
                otHours = 0.0,
                shiftType = "ABSENT"
            ),
            // Outside range (must be excluded)
            OvertimeRecord(
                id = 4L,
                date = "2026-04-10",
                yearMonth = "2026-04",
                otHours = 5.0,
                shiftType = "REGULAR"
            )
        )
        val pieces = listOf(
            PieceRateRecord(
                id = 1L,
                date = "2026-04-01",
                yearMonth = "2026-04",
                itemName = "Hemming",
                pieceCount = 50,
                ratePerPiece = 4.0,
                totalAmount = 200.0
            ),
            PieceRateRecord(
                id = 2L,
                date = "2026-03-10",
                yearMonth = "2026-03",
                itemName = "Old",
                pieceCount = 100,
                ratePerPiece = 5.0,
                totalAmount = 500.0
            )
        )
        val deductions = listOf(
            DeductionRecord(id = 1L, type = "ADVANCE", date = "2026-03-31", yearMonth = "2026-03", amount = 150.0),
            DeductionRecord(id = 2L, type = "APON_BAZAR", date = "2026-04-04", yearMonth = "2026-04", amount = 100.0),
            DeductionRecord(id = 3L, type = "ADVANCE", date = "2026-04-12", yearMonth = "2026-04", amount = 900.0)
        )

        // Deliberately pass reversed start > end to confirm auto-swap normalization
        val payload = PdfReportAggregator.buildDateRangeStatementPayload(
            startDate = "2026-04-04",
            endDate = "2026-03-28",
            selectedMonthFallback = "2026-04",
            profile = profile,
            fallbackSummary = MonthlySummaryState(),
            allMonthSettings = listOf(settingsMarch, settingsApril),
            allOtRecords = records,
            allPieceRecords = pieces,
            allDeductions = deductions
        )

        assertEquals("2026-03-28", payload.startDate)
        assertEquals("2026-04-04", payload.endDate)
        assertEquals(8, payload.dayCount)
        assertEquals(3, payload.otRecords.size)
        assertEquals(1, payload.pieceRecords.size)
        assertEquals(2, payload.deductions.size)

        assertEquals(5.0, payload.totalOtHours, 0.01)
        assertEquals(160.0 + 450.0, payload.totalOtAmount, 0.01) // 610
        assertEquals(1, payload.nightBillCount)
        assertEquals(100.0, payload.nightBillTotal, 0.01)
        assertEquals(1, payload.tiffinBillCount)
        assertEquals(60.0, payload.tiffinBillTotal, 0.01)
        assertEquals(200.0, payload.totalPieceAmount, 0.01)
        assertEquals(610.0 + 100.0 + 60.0 + 200.0, payload.totalVariableEarnings, 0.01) // 970

        assertEquals(1, payload.absentDays)
        assertEquals(400.0, payload.absentDeduction, 0.01)
        assertEquals(150.0, payload.advanceDeduction, 0.01)
        assertEquals(100.0, payload.aponBazarDeduction, 0.01)
        assertEquals(650.0, payload.totalDeductions, 0.01)
        assertEquals(320.0, payload.netStatementTotal, 0.01) // 970 - 650
    }
}
