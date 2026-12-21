package com.example

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.ui.components.computePaySlipBreakdown
import com.example.ui.viewmodel.calculateProjectedTotalAtTarget
import com.example.ui.viewmodel.calculateTargetBreakdown
import com.example.ui.viewmodel.computeMonthlySummary
import com.example.util.AnnualAnalyticsAggregator
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusCalculator
import com.example.util.FestivalBonusEntry
import com.example.util.FestivalBonusType
import com.example.util.IncrementCalculator
import com.example.util.InfoHubCalculator
import com.example.util.LaborLawCalculator
import com.example.util.MaternityBenefitCalculator
import com.example.util.PaySlipMatchStatus
import com.example.util.PdfReportAggregator
import com.example.util.RmgInfoCatalog
import com.example.util.SeparationType
import com.example.util.ShareCardPeriod
import com.example.util.ShareSummaryCardGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden-Master Characterization Tests locked BEFORE refactoring into CalculationEngine.
 * Every assertion verifies bit-faithful / 1e-9 parity with the pre-refactor formulas.
 */
class CalculationEngineGoldenMasterTest {

    private val tol = 1e-9

    @Test
    fun goldenMaster_autoAndGrossAllowances_exactBaseline() {
        val zero = LaborLawCalculator.calculateAutoAllowances(0.0)
        assertEquals(0.0, zero.basicSalary, tol)
        assertEquals(0.0, zero.houseRent, tol)
        assertEquals(0.0, zero.grossSalary, tol)
        assertEquals(0.0, zero.otHourlyRate, tol)

        val neg = LaborLawCalculator.calculateAutoAllowances(-500.0)
        assertEquals(0.0, neg.grossSalary, tol)

        val grade2 = LaborLawCalculator.calculateAutoAllowances(11180.0)
        assertEquals(11180.0, grade2.basicSalary, tol)
        assertEquals(5590.0, grade2.houseRent, tol)
        assertEquals(1000.0, grade2.medicalAllowance, tol)
        assertEquals(730.0, grade2.conveyanceAllowance, tol)
        assertEquals(1500.0, grade2.foodAllowance, tol)
        assertEquals(20000.0, grade2.grossSalary, tol)
        assertEquals((11180.0 / 208.0) * 2.0, grade2.otHourlyRate, tol)

        val fromGrossZero = LaborLawCalculator.calculateFromGrossSalary(0.0)
        assertEquals(0.0, fromGrossZero.basicSalary, tol)

        val fromGross20k = LaborLawCalculator.calculateFromGrossSalary(20000.0)
        assertEquals((20000.0 - 3230.0) / 1.5, fromGross20k.basicSalary, tol)
        assertEquals(((20000.0 - 3230.0) / 1.5) * 0.50, fromGross20k.houseRent, tol)
        assertEquals(20000.0, fromGross20k.grossSalary, tol)
        assertEquals((fromGross20k.basicSalary / 208.0) * 2.0, fromGross20k.otHourlyRate, tol)

        // Edge case: gross <= fixed allowances (3230.0) keeps exact existing formula (gross / 1.5)
        val fromLowGross = LaborLawCalculator.calculateFromGrossSalary(3000.0)
        assertEquals(3000.0 / 1.5, fromLowGross.basicSalary, tol)
        assertEquals(1000.0, fromLowGross.houseRent, tol)
        assertEquals(1000.0, fromLowGross.medicalAllowance, tol)
        assertEquals(730.0, fromLowGross.conveyanceAllowance, tol)
        assertEquals(1500.0, fromLowGross.foodAllowance, tol)
        assertEquals(3000.0, fromLowGross.grossSalary, tol)

        // Exact boundary 3230.0 uses else branch (3230 / 1.5)
        val fromBoundary = LaborLawCalculator.calculateFromGrossSalary(3230.0)
        assertEquals(3230.0 / 1.5, fromBoundary.basicSalary, tol)

        // Double round-trip equivalence (ProfileScreen & SalaryOnboardingPolicy check)
        for (basic in listOf(1.0, 6850.0, 9180.0, 10648.0, 11180.0, 12180.0, 9999.99)) {
            val direct = LaborLawCalculator.calculateAutoAllowances(basic)
            val roundTrip = LaborLawCalculator.calculateFromGrossSalary(direct.grossSalary)
            assertEquals(direct.basicSalary, roundTrip.basicSalary, 1e-8)
            assertEquals(direct.otHourlyRate, roundTrip.otHourlyRate, 1e-8)
            assertEquals(direct.grossSalary, roundTrip.grossSalary, 1e-8)
        }
    }

    @Test
    fun goldenMaster_rmgGradesCatalog_exactBaseline() {
        val grades = RmgInfoCatalog.rmgGrades.associateBy { it.gradeNumber }
        assertEquals(5, grades.size)
        assertEquals(21500.0, grades[1]!!.grossSalary, tol)
        assertEquals(20000.0, grades[2]!!.grossSalary, tol)
        assertEquals(19202.0, grades[3]!!.grossSalary, tol)
        assertEquals(17000.0, grades[4]!!.grossSalary, tol)
        assertEquals(13505.0, grades[0]!!.grossSalary, tol)
    }

    @Test
    fun goldenMaster_hourlyOtRate_and_otAmount_exactBaseline() {
        val autoProfile = UserProfile(basicSalary = 11180.0, isCustomSalary = false, customOtRate = 999.0)
        assertEquals((11180.0 / 208.0) * 2.0, LaborLawCalculator.getHourlyOtRate(autoProfile), tol)

        val customProfile = UserProfile(basicSalary = 18000.0, isCustomSalary = true, customOtRate = 125.5)
        assertEquals(125.5, LaborLawCalculator.getHourlyOtRate(customProfile), tol)

        val customZero = UserProfile(basicSalary = 18000.0, isCustomSalary = true, customOtRate = -5.0)
        assertEquals(0.0, LaborLawCalculator.getHourlyOtRate(customZero), tol)

        assertEquals(3.5 * 107.5, LaborLawCalculator.calculateOtAmount(3.5, 107.5), tol)
    }

    @Test
    fun goldenMaster_incrementCalculator_exactBaseline() {
        val std = IncrementCalculator.calculate(11180.0, 5.0, isCustomSalary = false)
        assertEquals(11739.0, std.newBasic, tol)
        assertEquals(559.0, std.basicIncrease, tol)
        assertEquals(5590.0, std.currentHouseRent, tol)
        assertEquals(5869.5, std.newHouseRent, tol)
        assertEquals(20000.0, std.currentGross, tol)
        assertEquals(20838.5, std.newGross, tol)
        assertEquals(838.5, std.grossIncrease, tol)
        assertEquals(107.5, std.currentOtRate, tol)
        assertEquals(112.88, std.newOtRate, tol)
        assertEquals(5.38, std.otRateIncrease, tol)

        val custom = IncrementCalculator.calculate(15000.0, 9.0, isCustomSalary = true, currentCustomOtRate = 100.0)
        assertEquals(16350.0, custom.newBasic, tol)
        assertEquals(16350.0, custom.newGross, tol)
        assertEquals(109.0, custom.newOtRate, tol)
        assertEquals(0.0, custom.newHouseRent, tol)
    }

    @Test
    fun goldenMaster_festivalBonus_and_maternityBenefit_exactBaseline() {
        val basicEntry = FestivalBonusEntry(
            yearMonth = "2026-03",
            isEnabled = true,
            bonusType = FestivalBonusType.EID_UL_FITR,
            baseType = FestivalBonusBaseType.BASIC,
            percentage = 100,
            serviceMonths = 6
        )
        assertEquals(5590.0, FestivalBonusCalculator.calculateBonusAmount(basicEntry, 11180.0, 20000.0), tol)
        val grossEntry = basicEntry.copy(baseType = FestivalBonusBaseType.GROSS, percentage = 50, serviceMonths = 12)
        assertEquals(10000.0, FestivalBonusCalculator.calculateBonusAmount(grossEntry, 11180.0, 20000.0), tol)
        val customEntry = basicEntry.copy(baseType = FestivalBonusBaseType.CUSTOM, customAmount = 4321.5)
        assertEquals(4321.5, FestivalBonusCalculator.calculateBonusAmount(customEntry, 11180.0, 20000.0), tol)
        assertEquals(0.0, FestivalBonusCalculator.calculateBonusAmount(basicEntry.copy(isEnabled = false), 11180.0, 20000.0), tol)

        val mat = MaternityBenefitCalculator.calculate("2026-06-15", 60000.0, 75, true)
        assertNotNull(mat)
        assertEquals(800.0, mat!!.dailyAverageWage, tol)
        assertEquals(44800.0, mat.firstInstallmentAmount, tol)
        assertEquals(44800.0, mat.secondInstallmentAmount, tol)
        assertEquals(89600.0, mat.totalBenefitAmount, tol)
        assertEquals(112, mat.totalLeaveDays)

        val matIneligible = MaternityBenefitCalculator.calculate("2026-06-15", 60000.0, 75, false)
        assertEquals(0.0, matIneligible!!.totalBenefitAmount, tol)
        assertNull(MaternityBenefitCalculator.calculate("bad-date", 60000.0, 75, true))
    }

    @Test
    fun goldenMaster_infoHubPaySlip_and_serviceBenefit_exactBaseline() {
        val underpaid = InfoHubCalculator.comparePaySlip(
            basicSalary = 11180.0,
            grossSalary = 20000.0,
            otHours = 10.0,
            bonusAmount = 1000.0,
            deductionsAmount = 500.0,
            paidOtAmount = 900.0,
            paidNetSalary = 21000.0
        )
        assertEquals(PaySlipMatchStatus.UNDERPAID, underpaid.status)
        assertEquals(107.5, underpaid.expectedHourlyOtRate, tol)
        assertEquals(1075.0, underpaid.expectedOtAmount, tol)
        assertEquals(21575.0, underpaid.expectedNetPayable, tol)
        assertEquals(-575.0, underpaid.differenceAmount, tol)
        assertEquals(-175.0, underpaid.otDifferenceAmount, tol)

        val resign7 = InfoHubCalculator.calculateServiceBenefit(11180.0, 20000.0, 7, 5.0, SeparationType.RESIGNATION)
        assertEquals(11180.0 / 30.0, resign7.dailyBasicRate, tol)
        assertEquals(20000.0 / 30.0, resign7.dailyGrossRate, tol)
        assertEquals(14, resign7.benefitDaysPerYear)
        assertEquals((11180.0 / 30.0) * 14 * 7, resign7.serviceBenefitAmount, tol)
        assertEquals((20000.0 / 30.0) * 5.0, resign7.earnedLeaveEncashment, tol)
        assertEquals(60, resign7.noticePeriodDays)

        val term3 = InfoHubCalculator.calculateServiceBenefit(11180.0, 0.0, 3, 2.0, SeparationType.TERMINATION)
        assertEquals(30, term3.benefitDaysPerYear)
        assertEquals(30, term3.noticePeriodDays)
        assertEquals(20000.0 / 30.0, term3.dailyGrossRate, tol)
    }

    @Test
    fun goldenMaster_monthlySummary_and_cappedPaySlipVariance_exactBaseline() {
        val profile = UserProfile(
            basicSalary = 11180.0,
            attendanceBonus = 1000.0,
            maxAbsentForBonus = 0,
            nightBillRate = 120.0,
            tiffinBillRate = 60.0,
            monthlyOtTargetHours = 40.0
        )
        val otList = listOf(
            OvertimeRecord(id = 1, date = "2026-05-01", yearMonth = "2026-05", otHours = 10.0, hourlyRateSnapshot = 100.0, hasNightBill = true, hasTiffinBill = true, shiftType = "NIGHT"),
            OvertimeRecord(id = 2, date = "2026-05-02", yearMonth = "2026-05", otHours = 0.0, shiftType = "ABSENT")
        )
        val pieceList = listOf(PieceRateRecord(id = 1, date = "2026-05-03", yearMonth = "2026-05", itemName = "Item", pieceCount = 20, ratePerPiece = 15.0, totalAmount = 300.0))
        val deductions = listOf(
            DeductionRecord(id = 1, date = "2026-05-04", yearMonth = "2026-05", type = "ADVANCE", amount = 500.0),
            DeductionRecord(id = 2, date = "2026-05-05", yearMonth = "2026-05", type = "APON_BAZAR", amount = 250.0)
        )
        val summary = computeMonthlySummary(
            selectedYearMonth = "2026-05",
            currentCalendarYm = "2026-05",
            profile = profile,
            monthSnapshot = null,
            otList = otList,
            pieceList = pieceList,
            deductionList = deductions,
            festivalBonusEntry = null
        )
        assertEquals(107.5, summary.hourlyOtRate, tol)
        assertEquals(1075.0, summary.totalOtAmount, tol)
        assertEquals(120.0, summary.nightBillTotal, tol)
        assertEquals(60.0, summary.tiffinBillTotal, tol)
        assertEquals(300.0, summary.totalPieceAmount, tol)
        assertEquals(0.0, summary.attendanceBonus, tol)
        assertTrue(summary.isBonusCancelledDueToAbsent)
        assertEquals(11180.0 / 30.0, summary.dailyAbsentRate, tol)
        assertEquals(11180.0 / 30.0, summary.absentDeduction, tol)
        val expectedNet = (20000.0 - (11180.0 / 30.0)) + 1075.0 + 120.0 + 60.0 + 300.0 - 500.0 - 250.0
        assertEquals(expectedNet, summary.totalEstimatedEarnings, tol)

        // Verify exact existing PaySlipExecutiveCard capped absent deduction variance!
        val cappedSummary = summary.copy(grossSalary = 200.0, absentDeduction = 500.0, advanceDeduction = 100.0, aponBazarDeduction = 50.0)
        val breakdown = computePaySlipBreakdown(cappedSummary)
        assertEquals(200.0, breakdown.effectiveAbsentDeduction, tol)
        assertEquals(350.0, breakdown.totalDeductions, tol) // Capped: 200 + 100 + 50 (NOT 650!)

        // Target breakdown & projection
        val tb = calculateTargetBreakdown(40.0, 50.0, 5375.0, 107.5)
        assertTrue(tb.isTargetCompleted)
        assertEquals(4300.0, tb.targetAchievedAmount, tol)
        assertEquals(1075.0, tb.extraOtAmountBeyondTarget, tol)
        assertEquals(1000.0 + (20.0 * 100.0), calculateProjectedTotalAtTarget(1000.0, 40.0, 20.0, 100.0), tol)

        // Date-range & Share & Annual sanity parity
        val dr = PdfReportAggregator.buildDateRangeStatementPayload(
            startDate = "2026-05-01",
            endDate = "2026-05-05",
            selectedMonthFallback = "2026-05",
            profile = profile,
            fallbackSummary = summary,
            allMonthSettings = emptyList(),
            allOtRecords = otList,
            allPieceRecords = pieceList,
            allDeductions = deductions
        )
        assertEquals(10.0, dr.totalOtHours, tol)
        assertEquals(1000.0, dr.totalOtAmount, tol) // Uses rec.hourlyRateSnapshot=100.0 in Date-Range!
        assertEquals(11180.0 / 30.0, dr.absentDeduction, tol)

        val share = ShareSummaryCardGenerator.buildSummaryData(
            period = ShareCardPeriod.WEEKLY_7_DAYS,
            selectedMonth = "2026-05",
            profile = profile,
            summary = summary,
            otRecords = otList,
            pieceRecords = pieceList,
            deductions = deductions,
            langTag = "en",
            defaultCompanyName = "RMG",
            customStartDate = "2026-05-01",
            customEndDate = "2026-05-05"
        )
        assertEquals(1000.0, share.otAmount, tol)
        assertEquals(dr.netStatementTotal, share.headlineAmount, tol)

        val snap = MonthlySalarySettings(
            yearMonth = "2026-05",
            basicSalary = 11180.0,
            grossSalary = 20000.0,
            hourlyOtRate = 107.5,
            attendanceBonus = 1000.0,
            maxAbsentForBonus = 0,
            nightBillRate = 120.0,
            tiffinBillRate = 60.0,
            monthlyOtTargetHours = 40.0,
            updatedAt = 100L
        )
        val metrics = AnnualAnalyticsAggregator.aggregateYear("2026", "2026-05", profile, listOf(snap), otList, pieceList, deductions, emptyMap())
        val insights = AnnualAnalyticsAggregator.computeInsights(metrics, 300000.0)
        assertEquals(1, insights.activeMonthsCount)
        assertEquals(summary.totalEstimatedEarnings, insights.totalYearIncome, tol)
    }
}
