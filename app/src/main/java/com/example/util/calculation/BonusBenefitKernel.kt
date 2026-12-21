package com.example.util.calculation

import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.IncrementCalculationResult
import com.example.util.PaySlipComparisonResult
import com.example.util.PaySlipMatchStatus
import com.example.util.SeparationType
import com.example.util.ServiceBenefitResult
import kotlin.math.abs

data class AttendanceBonusEvaluation(
    val effectiveBonus: Double,
    val isCancelledDueToAbsent: Boolean,
    val isCancelledDueToLeave: Boolean
)

data class MaternityMonetaryResult(
    val dailyAverageWage: Double,
    val firstInstallmentAmount: Double,
    val secondInstallmentAmount: Double,
    val totalBenefitAmount: Double
)

/**
 * Pure-Kotlin kernel for Attendance Bonus eligibility, Festival Bonus, Annual Increment,
 * Pay-Slip comparison, Service Benefit (Sections 26 & 27), and Maternity monetary benefit (Sections 45-50).
 */
object BonusBenefitKernel {

    fun evaluateAttendanceBonus(
        baseBasic: Double,
        bonusRate: Double,
        absentDays: Int,
        allowedAbsents: Int,
        leaveDays: Int,
        allowedLeaves: Int?
    ): AttendanceBonusEvaluation {
        val isAbsentPenalty = absentDays > allowedAbsents
        val isLeavePenalty = allowedLeaves != null && leaveDays > allowedLeaves
        val canCancel = baseBasic > 0.0 && bonusRate > 0.0
        val effectiveBonus = if (baseBasic > 0.0 && !isAbsentPenalty && !isLeavePenalty) bonusRate else 0.0
        return AttendanceBonusEvaluation(
            effectiveBonus = effectiveBonus,
            isCancelledDueToAbsent = canCancel && isAbsentPenalty,
            isCancelledDueToLeave = canCancel && isLeavePenalty
        )
    }

    fun calculateFestivalBonusAmount(
        entry: FestivalBonusEntry?,
        basicSalary: Double,
        grossSalary: Double
    ): Double {
        if (entry == null || !entry.isEnabled) return 0.0
        if (entry.baseType == FestivalBonusBaseType.CUSTOM) {
            return entry.customAmount.coerceAtLeast(0.0)
        }
        val base = when (entry.baseType) {
            FestivalBonusBaseType.BASIC -> basicSalary.coerceAtLeast(0.0)
            FestivalBonusBaseType.GROSS -> grossSalary.coerceAtLeast(0.0)
            FestivalBonusBaseType.CUSTOM -> 0.0
        }
        if (base <= 0.0) return 0.0
        val tenureFactor = entry.serviceMonths.coerceIn(0, WagePolicy.MAX_BONUS_SERVICE_MONTHS) / WagePolicy.MONTHS_IN_YEAR
        val rateFactor = entry.percentage.coerceIn(0, WagePolicy.MAX_BONUS_PERCENT) / WagePolicy.PERCENT_BASE
        return kotlin.math.round(base * rateFactor * tenureFactor)
    }

    fun calculateIncrement(
        currentBasicSalary: Double,
        incrementPercent: Double,
        isCustomSalary: Boolean = false,
        currentCustomOtRate: Double = 0.0
    ): IncrementCalculationResult {
        val safeBasic = currentBasicSalary.coerceAtLeast(0.0)
        val safePct = incrementPercent.coerceIn(0.0, WagePolicy.MAX_INCREMENT_PERCENT)
        val multiplier = 1.0 + (safePct / WagePolicy.PERCENT_BASE)

        if (isCustomSalary) {
            val newBasic = CalculationMath.round2(safeBasic * multiplier)
            val safeCustomOt = currentCustomOtRate.coerceAtLeast(0.0)
            val newOt = if (safeCustomOt > 0.0) CalculationMath.round2(safeCustomOt * multiplier) else 0.0
            return IncrementCalculationResult(
                incrementPercent = safePct,
                currentBasic = safeBasic,
                newBasic = newBasic,
                basicIncrease = CalculationMath.round2(newBasic - safeBasic),
                currentHouseRent = 0.0,
                newHouseRent = 0.0,
                currentGross = safeBasic,
                newGross = newBasic,
                grossIncrease = CalculationMath.round2(newBasic - safeBasic),
                currentOtRate = safeCustomOt,
                newOtRate = newOt,
                otRateIncrease = CalculationMath.round2(newOt - safeCustomOt),
                isCustomSalary = true
            )
        }

        val currentAuto = WageStructureKernel.calculateAutoAllowances(safeBasic)
        val newBasic = CalculationMath.round2(safeBasic * multiplier)
        val newAuto = WageStructureKernel.calculateAutoAllowances(newBasic)

        return IncrementCalculationResult(
            incrementPercent = safePct,
            currentBasic = safeBasic,
            newBasic = newBasic,
            basicIncrease = CalculationMath.round2(newBasic - safeBasic),
            currentHouseRent = CalculationMath.round2(currentAuto.houseRent),
            newHouseRent = CalculationMath.round2(newAuto.houseRent),
            currentGross = CalculationMath.round2(currentAuto.grossSalary),
            newGross = CalculationMath.round2(newAuto.grossSalary),
            grossIncrease = CalculationMath.round2(newAuto.grossSalary - currentAuto.grossSalary),
            currentOtRate = CalculationMath.round2(currentAuto.otHourlyRate),
            newOtRate = CalculationMath.round2(newAuto.otHourlyRate),
            otRateIncrease = CalculationMath.round2(newAuto.otHourlyRate - currentAuto.otHourlyRate),
            isCustomSalary = false
        )
    }

    fun comparePaySlip(
        basicSalary: Double,
        grossSalary: Double,
        otHours: Double,
        bonusAmount: Double,
        deductionsAmount: Double,
        paidOtAmount: Double,
        paidNetSalary: Double,
        customOtRate: Double? = null
    ): PaySlipComparisonResult {
        val safeBasic = basicSalary.coerceAtLeast(0.0)
        val safeHours = otHours.coerceAtLeast(0.0)
        val safeBonus = bonusAmount.coerceAtLeast(0.0)
        val safeDeductions = deductionsAmount.coerceAtLeast(0.0)
        val resolvedGross = WageStructureKernel.resolveGrossSalaryOrAuto(grossSalary, safeBasic)

        val hourlyOtRate = if (customOtRate != null && customOtRate > 0.0) {
            customOtRate
        } else {
            OvertimeRateKernel.calculateStatutoryHourlyOtRate(safeBasic)
        }

        val expectedOt = OvertimeRateKernel.calculateOtAmount(safeHours, hourlyOtRate)
        val expectedNet = (resolvedGross + expectedOt + safeBonus - safeDeductions).coerceAtLeast(0.0)

        if (resolvedGross <= 0.0 && expectedOt <= 0.0 && paidNetSalary <= 0.0 && paidOtAmount <= 0.0) {
            return PaySlipComparisonResult(
                expectedHourlyOtRate = hourlyOtRate,
                expectedOtAmount = 0.0,
                expectedGross = 0.0,
                expectedNetPayable = 0.0,
                paidNetAmount = 0.0,
                differenceAmount = 0.0,
                otDifferenceAmount = 0.0,
                status = PaySlipMatchStatus.EMPTY
            )
        }

        val otDiff = if (paidOtAmount > 0.0) paidOtAmount - expectedOt else 0.0
        val effectivePaidNet = if (paidNetSalary > 0.0) {
            paidNetSalary
        } else if (paidOtAmount > 0.0) {
            (resolvedGross + paidOtAmount + safeBonus - safeDeductions).coerceAtLeast(0.0)
        } else {
            0.0
        }

        val diff = if (effectivePaidNet > 0.0) effectivePaidNet - expectedNet else 0.0
        val status = when {
            effectivePaidNet <= 0.0 && paidOtAmount <= 0.0 -> PaySlipMatchStatus.EMPTY
            abs(diff) <= WagePolicy.PAY_SLIP_MATCH_TOLERANCE -> PaySlipMatchStatus.MATCH
            diff < 0.0 -> PaySlipMatchStatus.UNDERPAID
            else -> PaySlipMatchStatus.OVERPAID
        }

        return PaySlipComparisonResult(
            expectedHourlyOtRate = hourlyOtRate,
            expectedOtAmount = expectedOt,
            expectedGross = resolvedGross,
            expectedNetPayable = expectedNet,
            paidNetAmount = effectivePaidNet,
            differenceAmount = diff,
            otDifferenceAmount = otDiff,
            status = status
        )
    }

    fun calculateServiceBenefit(
        basicSalary: Double,
        grossSalary: Double,
        completedYears: Int,
        earnedLeaveDays: Double,
        separationType: SeparationType
    ): ServiceBenefitResult {
        val safeBasic = basicSalary.coerceAtLeast(0.0)
        val resolvedGross = WageStructureKernel.resolveGrossSalaryOrAuto(grossSalary, safeBasic)
        val safeYears = completedYears.coerceAtLeast(0)
        val safeElDays = earnedLeaveDays.coerceAtLeast(0.0)

        val dailyBasic = DeductionExpenseKernel.calculateDailyBasicWage(safeBasic)
        val dailyGross = DeductionExpenseKernel.calculateDailyGrossWage(resolvedGross)

        val daysPerYear = when (separationType) {
            SeparationType.RESIGNATION -> when {
                safeYears >= WagePolicy.RESIGNATION_MIN_YEARS_LONG -> WagePolicy.RESIGNATION_DAYS_PER_YEAR_LONG
                safeYears >= WagePolicy.RESIGNATION_MIN_YEARS_SHORT -> WagePolicy.RESIGNATION_DAYS_PER_YEAR_SHORT
                else -> 0
            }
            SeparationType.TERMINATION -> {
                if (safeYears >= WagePolicy.TERMINATION_MIN_YEARS) WagePolicy.TERMINATION_DAYS_PER_YEAR else 0
            }
        }

        val serviceBenefit = dailyBasic * daysPerYear * safeYears
        val elEncashment = dailyGross * safeElDays
        val total = serviceBenefit + elEncashment
        val noticeDays = if (separationType == SeparationType.RESIGNATION) {
            WagePolicy.RESIGNATION_NOTICE_DAYS
        } else {
            WagePolicy.TERMINATION_NOTICE_DAYS
        }

        return ServiceBenefitResult(
            dailyBasicRate = dailyBasic,
            dailyGrossRate = dailyGross,
            benefitDaysPerYear = daysPerYear,
            serviceBenefitAmount = serviceBenefit,
            earnedLeaveEncashment = elEncashment,
            totalEstimatedReceivable = total,
            noticePeriodDays = noticeDays
        )
    }

    fun calculateMaternityMonetary(
        threeMonthsTotalWages: Double,
        threeMonthsActualWorkedDays: Int,
        hasSixMonthsService: Boolean
    ): MaternityMonetaryResult {
        val safeWages = threeMonthsTotalWages.coerceAtLeast(0.0)
        val safeWorkedDays = threeMonthsActualWorkedDays.coerceIn(0, WagePolicy.MATERNITY_MAX_WORKED_DAYS_WINDOW)
        val dailyWage = if (safeWorkedDays > 0 && safeWages > 0.0) {
            CalculationMath.round2(safeWages / safeWorkedDays.toDouble())
        } else {
            0.0
        }
        val firstInstallment = if (hasSixMonthsService) {
            CalculationMath.round2(dailyWage * WagePolicy.MATERNITY_PRE_DELIVERY_DAYS)
        } else {
            0.0
        }
        val secondInstallment = if (hasSixMonthsService) {
            CalculationMath.round2(dailyWage * WagePolicy.MATERNITY_POST_DELIVERY_DAYS)
        } else {
            0.0
        }
        val total = CalculationMath.round2(firstInstallment + secondInstallment)
        return MaternityMonetaryResult(
            dailyAverageWage = dailyWage,
            firstInstallmentAmount = firstInstallment,
            secondInstallmentAmount = secondInstallment,
            totalBenefitAmount = total
        )
    }
}
