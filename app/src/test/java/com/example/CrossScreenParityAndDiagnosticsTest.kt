package com.example

import com.example.data.model.DeductionRecord
import com.example.data.model.OvertimeRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.domain.calculation.CalculationIssueKind
import com.example.domain.calculation.CalculationMath
import com.example.domain.calculation.DeductionCalcInput
import com.example.domain.calculation.DomainCalculationEngine
import com.example.domain.calculation.ExpenseEntryInput
import com.example.domain.calculation.OtRecordCalcInput
import com.example.domain.calculation.PieceRateCalcInput
import com.example.ui.components.computePaySlipBreakdown
import com.example.ui.viewmodel.computeMonthlySummary
import com.example.util.CloudSyncDiagnostics
import com.example.util.PunchTimeOtCalculator
import com.example.util.calculation.CalculationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end Cross-Screen Parity, Before/After edge-case verification,
 * -0.0 normalization, legitimate signed negatives, punch-time OT,
 * and separate Invalid Input vs Invalid Result diagnostic tests.
 */
class CrossScreenParityAndDiagnosticsTest {

    private val eps = 1e-6

    @Test
    fun crossScreenParity_normalMonth_allConsumersAgree() {
        val profile = UserProfile(
            basicSalary = 10400.0,
            isCustomSalary = false,
            attendanceBonus = 1000.0,
            maxAbsentForBonus = 0,
            nightBillRate = 120.0,
            tiffinBillRate = 60.0
        )
        val otList = listOf(
            OvertimeRecord(date = "2026-05-01", yearMonth = "2026-05", otHours = 3.0, hasTiffinBill = true, shiftType = "REGULAR"),
            OvertimeRecord(date = "2026-05-02", yearMonth = "2026-05", otHours = 2.0, hasNightBill = true, shiftType = "NIGHT"),
            OvertimeRecord(date = "2026-05-03", yearMonth = "2026-05", otHours = 4.0, shiftType = "HOLIDAY", isHoliday = true)
        )
        val pieceList = listOf(
            PieceRateRecord(date = "2026-05-05", yearMonth = "2026-05", itemName = "Collar", pieceCount = 100, ratePerPiece = 2.5, totalAmount = 250.0)
        )
        val deductions = listOf(
            DeductionRecord(type = "ADVANCE", date = "2026-05-10", yearMonth = "2026-05", amount = 500.0),
            DeductionRecord(type = "APON_BAZAR", date = "2026-05-12", yearMonth = "2026-05", amount = 300.0)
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
        val paySlip = computePaySlipBreakdown(summary)
        val cappedTotalDed = CalculationEngine.calculateCappedTotalDeductions(
            grossSalary = summary.grossSalary,
            absentDeduction = summary.absentDeduction,
            advanceDeduction = summary.advanceDeduction,
            aponBazarDeduction = summary.aponBazarDeduction,
            otherDeduction = summary.otherDeduction
        )

        assertEquals(paySlip.totalDeductions, cappedTotalDed, eps)
        assertEquals(paySlip.effectiveAbsentDeduction, summary.absentDeduction, eps)
        assertEquals(paySlip.netPayable, summary.totalEstimatedEarnings, eps)
        assertEquals(paySlip.grossEarnings - paySlip.totalDeductions, paySlip.netPayable, eps)
        assertEquals(9.0, summary.totalOtHours, eps)
        assertEquals(900.0, summary.totalOtAmount, eps)
        assertEquals(250.0, summary.totalPieceAmount, eps)
        assertEquals(800.0, cappedTotalDed, eps)
    }

    @Test
    fun crossScreenParity_absentCap_caseVariantDeductions_legacyDeduction_andNegativePiece() {
        val profile = UserProfile(
            basicSalary = 15000.0,
            isCustomSalary = true,
            customOtRate = 100.0,
            attendanceBonus = 1000.0,
            maxAbsentForBonus = 0
        )
        val otList = (1..31).map { day ->
            val dd = day.toString().padStart(2, '0')
            OvertimeRecord(date = "2026-05-$dd", yearMonth = "2026-05", otHours = 0.0, shiftType = "ABSENT")
        }
        val pieceList = listOf(
            PieceRateRecord(date = "2026-05-05", yearMonth = "2026-05", itemName = "Bad", pieceCount = -10, ratePerPiece = 2.0, totalAmount = -20.0),
            PieceRateRecord(date = "2026-05-06", yearMonth = "2026-05", itemName = "Good", pieceCount = 40, ratePerPiece = 2.5, totalAmount = 100.0)
        )
        val deductions = listOf(
            DeductionRecord(type = "advance", date = "2026-05-10", yearMonth = "2026-05", amount = 400.0),
            DeductionRecord(type = " Advance ", date = "2026-05-11", yearMonth = "2026-05", amount = 100.0),
            DeductionRecord(type = "apon_bazar", date = "2026-05-12", yearMonth = "2026-05", amount = 250.0),
            DeductionRecord(type = "DEDUCTION", date = "2026-05-13", yearMonth = "2026-05", amount = 300.0)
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
        val paySlip = computePaySlipBreakdown(summary)

        // 31 * (15000 / 30) = 15500 -> capped cleanly to grossSalary 15000 across ALL monthly consumers
        assertEquals(15000.0, summary.absentDeduction, eps)
        assertEquals(15000.0, paySlip.effectiveAbsentDeduction, eps)
        // Legacy case variants preserved; legacy DEDUCTION kept in otherDeduction (never lost, never inflated into ADVANCE)
        assertEquals(500.0, summary.advanceDeduction, eps)
        assertEquals(250.0, summary.aponBazarDeduction, eps)
        assertEquals(300.0, summary.otherDeduction, eps)
        // Negative piece-rate record clamped to 0 while valid record stays untouched
        assertEquals(100.0, summary.totalPieceAmount, eps)
        // Total deductions & PDF KPI equation match exactly
        assertEquals(16050.0, paySlip.totalDeductions, eps)
        assertEquals(-950.0, summary.totalEstimatedEarnings, eps)
        assertEquals(paySlip.grossEarnings - paySlip.totalDeductions, paySlip.netPayable, eps)
    }

    @Test
    fun diagnostics_separateInvalidInputFromInvalidCalculationResult() {
        val badInput = DomainCalculationEngine.auditOtAmount(Double.NaN, 100.0)
        assertEquals(0.0, badInput.value, 0.0)
        assertTrue(badInput.diagnostics.any { it.kind == CalculationIssueKind.INVALID_INPUT_NON_FINITE && it.field == "otHours" })
        assertFalse(badInput.diagnostics.any { it.kind == CalculationIssueKind.INVALID_RESULT_NON_FINITE })

        val overflowResult = DomainCalculationEngine.auditOtAmount(Double.MAX_VALUE, 2.0)
        assertEquals(0.0, overflowResult.value, 0.0)
        assertTrue(overflowResult.diagnostics.any { it.kind == CalculationIssueKind.INVALID_RESULT_NON_FINITE && it.field == "otAmount" })
        assertFalse(overflowResult.diagnostics.any { it.kind == CalculationIssueKind.INVALID_INPUT_NON_FINITE })

        val monthlyAudit = DomainCalculationEngine.auditMonthlyDeductionsAndAbsentCap(
            grossSalary = 15000.0,
            rawAbsentDeduction = 15500.0,
            deductions = listOf(
                DeductionCalcInput("ADVANCE", -50.0),
                DeductionCalcInput("DEDUCTION", 200.0)
            ),
            totalOtAmount = 0.0,
            nightBillTotal = 0.0,
            tiffinBillTotal = 0.0,
            totalPieceAmount = 0.0,
            attendanceBonus = 0.0,
            festivalBonus = 0.0
        )
        assertEquals(15000.0, monthlyAudit.value.effectiveAbsentDeduction, eps)
        assertEquals(200.0, monthlyAudit.value.deductionTotals.otherDeduction, eps)
        assertTrue(monthlyAudit.diagnostics.any { it.kind == CalculationIssueKind.ABSENT_DEDUCTION_CAPPED })
        assertTrue(monthlyAudit.diagnostics.any { it.kind == CalculationIssueKind.INVALID_INPUT_NEGATIVE })
        assertTrue(monthlyAudit.diagnostics.any { it.kind == CalculationIssueKind.UNKNOWN_DEDUCTION_TYPE })
    }

    @Test
    fun negativeZeroNormalized_andLegitimateNegativeMetricsPreserved() {
        assertEquals(0, java.lang.Double.compare(CalculationMath.finiteOrZero(-0.0), 0.0))
        assertEquals(0, java.lang.Double.compare(CalculationMath.round2(-0.001), 0.0))
        assertEquals(0, java.lang.Double.compare(CloudSyncDiagnostics.clampNonNegDouble(-0.0), 0.0))
        assertEquals(0, java.lang.Double.compare(CloudSyncDiagnostics.parseDoubleField("-0.0")!!, 0.0))

        // Legitimate negative metrics must NEVER be clamped to 0
        val audit = DomainCalculationEngine.comparePaySlip(
            basicSalary = 10400.0,
            grossSalary = 18830.0,
            otHours = 10.0,
            bonusAmount = 0.0,
            deductionsAmount = 0.0,
            paidOtAmount = 500.0,
            paidNetSalary = 19000.0
        )
        assertTrue("Underpaid difference must remain negative", audit.differenceAmount < 0.0)
        assertTrue("MoM drop must remain negative", DomainCalculationEngine.calculateMomChangePercent(15000.0, 20000.0)!! < 0.0)

        val exp = DomainCalculationEngine.calculatePersonalExpenseBreakdown(listOf(ExpenseEntryInput("HOUSE_RENT", 25000.0)))
        assertEquals(-5000.0, DomainCalculationEngine.calculateRemainingCash(20000.0, exp), eps)
    }

    @Test
    fun punchTimeOt_andStatementOtTotals_matchPureDomain() {
        val dayShift = PunchTimeOtCalculator.calculateFromPunchTime(inMinutes = 8 * 60, outMinutes = 20 * 60 + 30)
        assertEquals(210, dayShift.otMinutes)
        assertEquals(3.5, dayShift.otHours, eps)
        assertTrue(dayShift.suggestTiffinBill)
        assertFalse(dayShift.suggestNightShift)

        val nightShift = PunchTimeOtCalculator.calculateFromPunchTime(inMinutes = 20 * 60, outMinutes = 7 * 60)
        assertTrue(nightShift.isCrossMidnight)
        assertTrue(nightShift.suggestNightShift)
        assertTrue(nightShift.suggestNightBill)

        val bills = DomainCalculationEngine.calculateNightTiffinBillTotals(
            records = listOf(
                OtRecordCalcInput(otHours = 2.0, hourlyRateSnapshot = 100.0, hasNightBill = true, hasTiffinBill = true),
                OtRecordCalcInput(otHours = 1.0, hourlyRateSnapshot = 100.0, hasTiffinBill = true)
            ),
            fallbackNightRate = 120.0,
            fallbackTiffinRate = 60.0
        )
        assertEquals(1, bills.nightBillCount)
        assertEquals(120.0, bills.nightBillTotal, eps)
        assertEquals(2, bills.tiffinBillCount)
        assertEquals(120.0, bills.tiffinBillTotal, eps)
    }
}
