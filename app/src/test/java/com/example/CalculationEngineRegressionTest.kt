package com.example

import com.example.domain.calculation.AnnualMonthCalcInput
import com.example.domain.calculation.DeductionCalcInput
import com.example.domain.calculation.DomainBonusBaseType
import com.example.domain.calculation.DomainCalculationEngine
import com.example.domain.calculation.DomainPaySlipMatchStatus
import com.example.domain.calculation.DomainSeparationType
import com.example.domain.calculation.ExpenseEntryInput
import com.example.domain.calculation.FestivalBonusCalcInput
import com.example.domain.calculation.OtRecordCalcInput
import com.example.domain.calculation.PaySlipBreakdownInput
import com.example.domain.calculation.PieceRateCalcInput
import com.example.domain.calculation.SalarySnapshotInput
import com.example.domain.calculation.WageProfileInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive pure-domain regression suite verifying 100% unchanged behavior
 * across every financial calculation area in [DomainCalculationEngine].
 */
class CalculationEngineRegressionTest {

    private val eps = 1e-6

    @Test
    fun autoAndCustomSalary_basicToGrossAndGrossToBasic() {
        val auto = DomainCalculationEngine.calculateAutoAllowances(10000.0)
        assertEquals(10000.0, auto.basicSalary, eps)
        assertEquals(5000.0, auto.houseRent, eps)
        assertEquals(1000.0, auto.medicalAllowance, eps)
        assertEquals(730.0, auto.conveyanceAllowance, eps)
        assertEquals(1500.0, auto.foodAllowance, eps)
        assertEquals(18230.0, auto.grossSalary, eps)
        assertEquals((10000.0 / 208.0) * 2.0, auto.otHourlyRate, eps)

        val fromGross = DomainCalculationEngine.calculateFromGrossSalary(18230.0)
        assertEquals(10000.0, fromGross.basicSalary, eps)
        assertEquals(18230.0, fromGross.grossSalary, eps)

        // Low gross fallback (gross <= fixed allowances 3230)
        val lowGross = DomainCalculationEngine.calculateFromGrossSalary(3000.0)
        assertEquals(2000.0, lowGross.basicSalary, eps)

        val customProfile = WageProfileInput(basicSalary = 15000.0, isCustomSalary = true, customOtRate = 110.5)
        val customBreakdown = DomainCalculationEngine.computeSnapshotWageBreakdown(customProfile)
        assertEquals(15000.0, customBreakdown.grossSalary, eps)
        assertEquals(0.0, customBreakdown.allowancesTotal, eps)
        assertEquals(110.5, customBreakdown.hourlyOtRate, eps)
    }

    @Test
    fun otRates_otAmount_andListTotals_snapshotVsRunningMonth() {
        val profile = WageProfileInput(basicSalary = 12000.0, isCustomSalary = false, customOtRate = 0.0)
        val snapshot = SalarySnapshotInput(
            basicSalary = 10000.0,
            grossSalary = 18230.0,
            hourlyOtRate = 96.153846,
            isCustomSalary = false,
            updatedAt = 1000L
        )

        assertEquals(96.153846, DomainCalculationEngine.resolveEffectiveHourlyOtRate(profile, snapshot), eps)
        assertEquals((12000.0 / 208.0) * 2.0, DomainCalculationEngine.resolveEffectiveHourlyOtRate(profile, null), eps)

        val records = listOf(
            OtRecordCalcInput(otHours = 2.5, hourlyRateSnapshot = 80.0),
            OtRecordCalcInput(otHours = 1.5, hourlyRateSnapshot = 0.0)
        )
        // Running month always uses monthHourlyOtRate
        val runningTotals = DomainCalculationEngine.summarizeOtListTotals(records, isRunningOrFutureMonth = true, monthHourlyOtRate = 100.0)
        assertEquals(4.0, runningTotals.totalHours, eps)
        assertEquals(400.0, runningTotals.totalAmount, eps)

        // Closed/past month respects per-record snapshot rate when > 0
        val pastTotals = DomainCalculationEngine.summarizeOtListTotals(records, isRunningOrFutureMonth = false, monthHourlyOtRate = 100.0)
        assertEquals(4.0, pastTotals.totalHours, eps)
        assertEquals(2.5 * 80.0 + 1.5 * 100.0, pastTotals.totalAmount, eps)
        assertEquals(4.0, DomainCalculationEngine.sumOtHours(records), eps)
    }

    @Test
    fun attendanceBonus_festivalBonus_andIncrement() {
        val fullBonus = DomainCalculationEngine.evaluateAttendanceBonus(
            baseBasic = 10000.0,
            bonusRate = 1000.0,
            absentDays = 0,
            allowedAbsents = 0,
            leaveDays = 1,
            allowedLeaves = 2
        )
        assertEquals(1000.0, fullBonus.effectiveBonus, eps)
        assertFalse(fullBonus.isCancelledDueToAbsent)
        assertFalse(fullBonus.isCancelledDueToLeave)

        val lostByLeave = DomainCalculationEngine.evaluateAttendanceBonus(
            baseBasic = 10000.0,
            bonusRate = 1000.0,
            absentDays = 0,
            allowedAbsents = 0,
            leaveDays = 3,
            allowedLeaves = 2
        )
        assertEquals(0.0, lostByLeave.effectiveBonus, eps)
        assertTrue(lostByLeave.isCancelledDueToLeave)

        val basicFest = DomainCalculationEngine.calculateFestivalBonusAmount(
            FestivalBonusCalcInput(isEnabled = true, baseType = DomainBonusBaseType.BASIC, percentage = 100, serviceMonths = 6, customAmount = 0.0),
            basicSalary = 10000.0,
            grossSalary = 18230.0
        )
        assertEquals(5000.0, basicFest, eps)

        val customFest = DomainCalculationEngine.calculateFestivalBonusAmount(
            FestivalBonusCalcInput(isEnabled = true, baseType = DomainBonusBaseType.CUSTOM, percentage = 50, serviceMonths = 6, customAmount = 4200.5),
            basicSalary = 10000.0,
            grossSalary = 18230.0
        )
        assertEquals(4200.5, customFest, eps)

        val incAuto = DomainCalculationEngine.calculateIncrement(10000.0, 10.0, isCustomSalary = false)
        assertEquals(11000.0, incAuto.newBasic, eps)
        assertEquals(19730.0, incAuto.newGross, eps)
        assertEquals(1000.0, incAuto.basicIncrease, eps)
        assertEquals(1500.0, incAuto.grossIncrease, eps)

        val incCustom = DomainCalculationEngine.calculateIncrement(15000.0, 10.0, isCustomSalary = true, currentCustomOtRate = 90.0)
        assertEquals(16500.0, incCustom.newGross, eps)
        assertEquals(99.0, incCustom.newOtRate, eps)
        assertEquals(9.0, incCustom.otRateIncrease, eps)
    }

    @Test
    fun paySlipAudit_serviceBenefit_andMaternity() {
        val audit = DomainCalculationEngine.comparePaySlip(
            basicSalary = 10400.0,
            grossSalary = 18830.0,
            otHours = 10.0,
            bonusAmount = 500.0,
            deductionsAmount = 330.0,
            paidOtAmount = 1000.0,
            paidNetSalary = 20000.0
        )
        assertEquals(100.0, audit.expectedHourlyOtRate, eps)
        assertEquals(1000.0, audit.expectedOtAmount, eps)
        assertEquals(DomainPaySlipMatchStatus.MATCH, audit.status)

        val resign = DomainCalculationEngine.calculateServiceBenefit(9000.0, 15000.0, 5, 10.0, DomainSeparationType.RESIGNATION)
        assertEquals(14, resign.benefitDaysPerYear)
        assertEquals(60, resign.noticePeriodDays)
        assertEquals(300.0, resign.dailyBasicRate, eps)
        assertEquals(500.0, resign.dailyGrossRate, eps)
        assertEquals(21000.0, resign.serviceBenefitAmount, eps)
        assertEquals(5000.0, resign.earnedLeaveEncashment, eps)

        val mat = DomainCalculationEngine.calculateMaternityMonetary(threeMonthsTotalWages = 30000.0, threeMonthsActualWorkedDays = 60, hasSixMonthsService = true)
        assertEquals(500.0, mat.dailyAverageWage, eps)
        assertEquals(28000.0, mat.firstInstallmentAmount, eps)
        assertEquals(28000.0, mat.secondInstallmentAmount, eps)
        assertEquals(56000.0, mat.totalBenefitAmount, eps)
    }

    @Test
    fun rawVsCappedDeduction_andStrictVsAbsDeduction() {
        // Raw total keeps full absent + advance + aponBazar
        assertEquals(
            2600.0,
            DomainCalculationEngine.calculateRawTotalDeductions(absentDeduction = 2000.0, advanceDeduction = 400.0, aponBazarDeduction = 200.0),
            eps
        )
        // Pay-slip breakdown caps effective absent deduction at grossSalary
        val paySlip = DomainCalculationEngine.computePaySlipBreakdown(
            PaySlipBreakdownInput(
                grossSalary = 1500.0,
                absentDeduction = 2000.0,
                advanceDeduction = 400.0,
                aponBazarDeduction = 200.0,
                totalOtAmount = 500.0,
                nightBillTotal = 100.0,
                tiffinBillTotal = 50.0,
                totalPieceAmount = 200.0,
                attendanceBonus = 0.0,
                festivalBonus = 0.0,
                totalEstimatedEarnings = 250.0,
                regularDutyDays = 20,
                dayShiftDays = 2,
                nightShiftDays = 3,
                holidayDutyDays = 1
            )
        )
        assertEquals(1500.0, paySlip.effectiveAbsentDeduction, eps)
        assertEquals(2100.0, paySlip.totalDeductions, eps)
        assertEquals(2350.0, paySlip.grossEarnings, eps)
        assertEquals(26, paySlip.totalDutyDays)

        val deds = listOf(
            DeductionCalcInput("ADVANCE", 500.0),
            DeductionCalcInput("advance", 100.0),
            DeductionCalcInput("APON_BAZAR", -200.0),
            DeductionCalcInput("OTHER", 300.0)
        )
        // Unified rule: case-insensitive ADVANCE & APON_BAZAR, negative clamped to 0, unknown preserved in otherDeduction
        val strict = DomainCalculationEngine.summarizeMonthlyDeductionsStrict(deds)
        assertEquals(600.0, strict.advanceDeduction, eps)
        assertEquals(0.0, strict.aponBazarDeduction, eps)
        assertEquals(300.0, strict.otherDeduction, eps)
        assertEquals(900.0, strict.total, eps)

        val absStmt = DomainCalculationEngine.summarizeStatementDeductionsAbs(deds)
        assertEquals(600.0, absStmt.advanceDeduction, eps)
        assertEquals(0.0, absStmt.aponBazarDeduction, eps)
        assertEquals(300.0, absStmt.otherDeduction, eps)
        assertEquals(900.0, absStmt.total, eps)
    }

    @Test
    fun pieceRate_quickOt_share_pdf_annual_andPersonalExpenses() {
        val pieces = listOf(
            PieceRateCalcInput(pieceCount = 100, totalAmount = 250.5),
            PieceRateCalcInput(pieceCount = -10, totalAmount = -25.0)
        )
        val unclamped = DomainCalculationEngine.summarizePieceRateTotals(pieces, clampNegativeValues = false)
        assertEquals(90, unclamped.totalPieces)
        assertEquals(225.5, unclamped.totalAmount, eps)

        val clamped = DomainCalculationEngine.summarizePieceRateTotals(pieces, clampNegativeValues = true)
        assertEquals(100, clamped.totalPieces)
        assertEquals(250.5, clamped.totalAmount, eps)

        assertEquals(18500.0, DomainCalculationEngine.calculateQuickOtGrandTotal(18230.0, 270.0), eps)
        assertEquals(1450.25, DomainCalculationEngine.calculateCombinedPieceAndExtras(450.25, 1000.0), eps)

        val shareMonthly = DomainCalculationEngine.calculateShareMonthlyExtras(240.0, 180.0, 1000.0, 5000.0)
        assertEquals(420.0, shareMonthly.allowancesAndExtras, eps)
        assertEquals(6000.0, shareMonthly.bonuses, eps)
        assertEquals(6820.0, DomainCalculationEngine.calculateShareCardExtrasTotal(420.0, 400.0, 6000.0), eps)

        val sharePeriod = DomainCalculationEngine.calculateSharePeriodSummary(
            otRecords = listOf(
                OtRecordCalcInput(otHours = 2.0, hourlyRateSnapshot = 100.0, hasNightBill = true, hasTiffinBill = true, shiftType = "NIGHT"),
                OtRecordCalcInput(otHours = 0.0, hourlyRateSnapshot = 0.0, shiftType = "ABSENT")
            ),
            pieceRecords = listOf(PieceRateCalcInput(50, 150.0)),
            deductions = listOf(DeductionCalcInput("ADVANCE", 200.0)),
            fallbackHourlyRate = 90.0,
            fallbackNightRate = 120.0,
            fallbackTiffinRate = 60.0,
            fallbackDailyAbsentRate = 300.0
        )
        assertEquals(2.0, sharePeriod.otHours, eps)
        assertEquals(200.0, sharePeriod.otAmount, eps)
        assertEquals(180.0, sharePeriod.extras, eps)
        assertEquals(150.0, sharePeriod.pieceAmount, eps)
        assertEquals(500.0, sharePeriod.totalDeductions, eps)
        assertEquals(30.0, sharePeriod.netPeriodEarnings, eps)

        val annual = DomainCalculationEngine.aggregateAnnualTotalsAndAverages(
            listOf(
                AnnualMonthCalcInput(1, true, 20000.0, 10.0, 18000.0, 1000.0, 200.0, 800.0, 0.0, 26),
                AnnualMonthCalcInput(2, true, 24000.0, 20.0, 18000.0, 2000.0, 0.0, 4000.0, 0.0, 25),
                AnnualMonthCalcInput(3, false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0)
            )
        )
        assertEquals(2, annual.activeMonthsCount)
        assertEquals(44000.0, annual.totalYearIncome, eps)
        assertEquals(22000.0, annual.averageMonthlyIncome, eps)
        assertEquals(15.0, annual.averageMonthlyOtHours, eps)
        assertEquals(2, annual.bestMonthNumber)
        assertEquals(20.0, DomainCalculationEngine.calculateMomChangePercent(24000.0, 20000.0)!!, eps)
        assertNull(DomainCalculationEngine.calculateMomChangePercent(10000.0, 0.0))

        val emptyAnnual = DomainCalculationEngine.aggregateAnnualTotalsAndAverages(emptyList())
        assertEquals(0, emptyAnnual.activeMonthsCount)
        assertEquals(0.0, emptyAnnual.averageMonthlyIncome, eps)
        assertNull(emptyAnnual.bestMonthNumber)

        val exp = DomainCalculationEngine.calculatePersonalExpenseBreakdown(
            listOf(
                ExpenseEntryInput("HOME_REMITTANCE", 5000.0),
                ExpenseEntryInput("SAVINGS", 2000.0),
                ExpenseEntryInput("FOOD_MESS", 3000.0)
            )
        )
        assertEquals(10000.0, exp.totalAmount, eps)
        assertEquals(5000.0, exp.remittanceTotal, eps)
        assertEquals(2000.0, exp.savingsTotal, eps)
        assertEquals(3000.0, exp.livingTotal, eps)
        assertEquals(10000.0, DomainCalculationEngine.calculateRemainingCash(20000.0, exp), eps)
    }

    @Test
    fun zeroAndDecimalInputs_behaveDeterministically() {
        val zeroAuto = DomainCalculationEngine.calculateAutoAllowances(0.0)
        assertEquals(0.0, zeroAuto.grossSalary, eps)
        assertEquals(0.0, zeroAuto.otHourlyRate, eps)
        assertEquals(0.0, DomainCalculationEngine.calculateStatutoryHourlyOtRate(-500.0), eps)
        assertEquals(0.0, DomainCalculationEngine.calculateDailyBasicWage(-100.0), eps)
        assertEquals(123.45 * 2.75, DomainCalculationEngine.calculateOtAmount(2.75, 123.45), eps)
    }
}
