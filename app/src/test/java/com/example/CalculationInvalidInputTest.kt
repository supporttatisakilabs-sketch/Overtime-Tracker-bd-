package com.example

import com.example.domain.calculation.AnnualMonthCalcInput
import com.example.domain.calculation.DeductionCalcInput
import com.example.domain.calculation.DomainBonusBaseType
import com.example.domain.calculation.DomainCalculationEngine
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
 * Dedicated invalid-input guard tests for NaN, +Infinity, and -Infinity.
 * Verifies every pure-domain kernel returns finite values without corrupting valid calculations.
 */
class CalculationInvalidInputTest {

    private val invalidDoubles = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)

    private fun assertFiniteZero(label: String, value: Double) {
        assertTrue("$label must be finite, got $value", value.isFinite())
        assertEquals("$label must fall back to 0.0", 0.0, value, 0.0)
    }

    @Test
    fun wageStructureKernel_guardsInvalidInputs() {
        for (bad in invalidDoubles) {
            val auto = DomainCalculationEngine.calculateAutoAllowances(bad)
            assertFiniteZero("auto.basic", auto.basicSalary)
            assertFiniteZero("auto.gross", auto.grossSalary)
            assertFiniteZero("auto.otRate", auto.otHourlyRate)

            val fromGross = DomainCalculationEngine.calculateFromGrossSalary(bad)
            assertFiniteZero("fromGross.basic", fromGross.basicSalary)
            assertFiniteZero("fromGross.gross", fromGross.grossSalary)

            assertFiniteZero("sumAllowances", DomainCalculationEngine.sumAllowances(bad, bad, bad, bad))
            assertFiniteZero("resolveGross", DomainCalculationEngine.resolveGrossSalaryOrAuto(bad, bad))
            assertFalse(
                "isSalaryConfigured must be false for $bad",
                DomainCalculationEngine.isSalaryConfigured(WageProfileInput(bad, false, bad))
            )
            assertFalse(
                "isSnapshotSalaryConfigured must be false for $bad",
                DomainCalculationEngine.isSnapshotSalaryConfigured(SalarySnapshotInput(basicSalary = bad, grossSalary = bad))
            )
        }
    }

    @Test
    fun overtimeRateKernel_guardsInvalidInputs() {
        for (bad in invalidDoubles) {
            assertFiniteZero("statutoryOtRate", DomainCalculationEngine.calculateStatutoryHourlyOtRate(bad))
            assertFiniteZero("otAmount", DomainCalculationEngine.calculateOtAmount(bad, bad))
            assertFiniteZero("pieceAmount", DomainCalculationEngine.calculatePieceRateAmount(10, bad))
            assertFiniteZero("billTotal", DomainCalculationEngine.calculateBillTotal(5, bad))
            assertFiniteZero("projected", DomainCalculationEngine.calculateProjectedTotalAtTarget(bad, bad, bad, bad))

            val otTotals = DomainCalculationEngine.summarizeOtListTotals(
                listOf(OtRecordCalcInput(otHours = bad, hourlyRateSnapshot = bad)),
                isRunningOrFutureMonth = false,
                monthHourlyOtRate = bad
            )
            assertFiniteZero("otTotals.hours", otTotals.totalHours)
            assertFiniteZero("otTotals.amount", otTotals.totalAmount)

            val pieceTotals = DomainCalculationEngine.summarizePieceRateTotals(
                listOf(PieceRateCalcInput(pieceCount = 5, totalAmount = bad)),
                clampNegativeValues = true
            )
            assertFiniteZero("pieceTotals.amount", pieceTotals.totalAmount)

            val target = DomainCalculationEngine.calculateTargetBreakdown(bad, bad, bad, bad)
            assertFiniteZero("target.remaining", target.remainingTargetHours)
            assertFiniteZero("target.achievedAmt", target.targetAchievedAmount)
            assertFiniteZero("target.extraAmt", target.extraOtAmountBeyondTarget)
        }
    }

    @Test
    fun deductionExpenseKernel_guardsInvalidInputs() {
        for (bad in invalidDoubles) {
            assertFiniteZero("dailyBasic", DomainCalculationEngine.calculateDailyBasicWage(bad))
            assertFiniteZero("dailyGross", DomainCalculationEngine.calculateDailyGrossWage(bad))
            assertFiniteZero("absentDed", DomainCalculationEngine.calculateAbsentDeduction(bad, 3))
            assertFiniteZero("rawDed", DomainCalculationEngine.calculateRawTotalDeductions(bad, bad, bad))
            assertFiniteZero("extras", DomainCalculationEngine.calculateTotalAllowancesAndExtras(bad, bad, bad, bad, bad))
            assertFiniteZero("pdfKpi", DomainCalculationEngine.calculatePdfKpiTotalEarnings(bad, bad))

            val strict = DomainCalculationEngine.summarizeMonthlyDeductionsStrict(
                listOf(DeductionCalcInput("ADVANCE", bad), DeductionCalcInput("APON_BAZAR", bad))
            )
            assertFiniteZero("strict.adv", strict.advanceDeduction)
            assertFiniteZero("strict.apon", strict.aponBazarDeduction)

            val absStmt = DomainCalculationEngine.summarizeStatementDeductionsAbs(
                listOf(DeductionCalcInput("ADVANCE", bad), DeductionCalcInput("APON_BAZAR", bad))
            )
            assertFiniteZero("absStmt.adv", absStmt.advanceDeduction)
            assertFiniteZero("absStmt.apon", absStmt.aponBazarDeduction)

            val slip = DomainCalculationEngine.computePaySlipBreakdown(
                PaySlipBreakdownInput(bad, bad, bad, bad, bad, bad, bad, bad, bad, bad, bad, 0, 0, 0, 0)
            )
            assertFiniteZero("slip.gross", slip.grossEarnings)
            assertFiniteZero("slip.effectiveAbsent", slip.effectiveAbsentDeduction)
            assertFiniteZero("slip.totalDed", slip.totalDeductions)
            assertFiniteZero("slip.net", slip.netPayable)

            val exp = DomainCalculationEngine.calculatePersonalExpenseBreakdown(
                listOf(ExpenseEntryInput("HOME_REMITTANCE", bad), ExpenseEntryInput("SAVINGS", bad))
            )
            assertFiniteZero("exp.total", exp.totalAmount)
            assertFiniteZero("remainingCash", DomainCalculationEngine.calculateRemainingCash(bad, exp))
        }
    }

    @Test
    fun bonusBenefitKernel_guardsInvalidInputs() {
        for (bad in invalidDoubles) {
            val att = DomainCalculationEngine.evaluateAttendanceBonus(bad, bad, 0, 0, 0, null)
            assertFiniteZero("attendanceBonus", att.effectiveBonus)

            val fest = DomainCalculationEngine.calculateFestivalBonusAmount(
                FestivalBonusCalcInput(true, DomainBonusBaseType.CUSTOM, 100, 12, bad),
                basicSalary = bad,
                grossSalary = bad
            )
            assertFiniteZero("festivalBonus", fest)

            val inc = DomainCalculationEngine.calculateIncrement(bad, bad, isCustomSalary = false, currentCustomOtRate = bad)
            assertFiniteZero("inc.newBasic", inc.newBasic)
            assertFiniteZero("inc.newGross", inc.newGross)
            assertFiniteZero("inc.newOtRate", inc.newOtRate)

            val cmp = DomainCalculationEngine.comparePaySlip(bad, bad, bad, bad, bad, bad, bad, bad)
            assertTrue(cmp.expectedNetPayable.isFinite())
            assertTrue(cmp.differenceAmount.isFinite())

            val svc = DomainCalculationEngine.calculateServiceBenefit(bad, bad, 5, bad, DomainSeparationType.RESIGNATION)
            assertFiniteZero("svc.total", svc.totalEstimatedReceivable)

            val mat = DomainCalculationEngine.calculateMaternityMonetary(bad, 60, hasSixMonthsService = true)
            assertFiniteZero("mat.total", mat.totalBenefitAmount)
        }
    }

    @Test
    fun financialSummaryKernel_guardsInvalidInputs() {
        for (bad in invalidDoubles) {
            assertFiniteZero("quickOt", DomainCalculationEngine.calculateQuickOtGrandTotal(bad, bad))
            assertFiniteZero("monthlyNet", DomainCalculationEngine.calculateMonthlyNetEstimatedEarnings(bad, bad, bad, bad, bad, bad, bad, bad, bad, bad))
            assertFiniteZero("varEarnings", DomainCalculationEngine.calculateVariableEarnings(bad, bad, bad, bad))
            assertFiniteZero("stmtNet", DomainCalculationEngine.calculateStatementNetTotal(bad, bad))
            assertFiniteZero("avgRate", DomainCalculationEngine.calculateEffectiveAverageRate(bad, bad, bad))
            assertFiniteZero("annualExtras", DomainCalculationEngine.calculateAnnualExtrasAndBonuses(bad, bad, bad, bad))
            assertFiniteZero("combined", DomainCalculationEngine.calculateCombinedPieceAndExtras(bad, bad))
            assertFiniteZero("shareCardExtras", DomainCalculationEngine.calculateShareCardExtrasTotal(bad, bad, bad))

            val sharePeriod = DomainCalculationEngine.calculateSharePeriodSummary(
                otRecords = listOf(OtRecordCalcInput(bad, bad, true, true, "ABSENT")),
                pieceRecords = listOf(PieceRateCalcInput(1, bad)),
                deductions = listOf(DeductionCalcInput("ADVANCE", bad)),
                fallbackHourlyRate = bad,
                fallbackNightRate = bad,
                fallbackTiffinRate = bad,
                fallbackDailyAbsentRate = bad
            )
            assertFiniteZero("sharePeriod.net", sharePeriod.netPeriodEarnings)

            val annual = DomainCalculationEngine.aggregateAnnualTotalsAndAverages(
                listOf(AnnualMonthCalcInput(1, true, bad, bad, bad, bad, bad, bad, bad, 0))
            )
            assertFiniteZero("annual.total", annual.totalYearIncome)
            assertFiniteZero("annual.avgIncome", annual.averageMonthlyIncome)

            assertNull("momChange must be null for invalid prev $bad", DomainCalculationEngine.calculateMomChangePercent(bad, bad))

            val goal = DomainCalculationEngine.calculateGoalMetrics(bad, bad)
            assertFiniteZero("goal.amount", goal.goalAmount)
            assertTrue("goal.fraction finite", goal.goalProgressFraction.isFinite())
            assertFiniteZero("goal.percent", goal.goalPercent)
        }
    }
}
