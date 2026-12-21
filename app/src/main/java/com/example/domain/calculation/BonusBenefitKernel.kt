package com.example.domain.calculation

import kotlin.math.abs
import kotlin.math.round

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
        val safeBasic = CalculationMath.finiteOrZero(baseBasic)
        val safeBonusRate = CalculationMath.finiteOrZero(bonusRate)
        val isAbsentPenalty = absentDays > allowedAbsents
        val isLeavePenalty = allowedLeaves != null && leaveDays > allowedLeaves
        val canCancel = safeBasic > 0.0 && safeBonusRate > 0.0
        val effectiveBonus = if (safeBasic > 0.0 && !isAbsentPenalty && !isLeavePenalty) safeBonusRate else 0.0
        return AttendanceBonusEvaluation(
            effectiveBonus = effectiveBonus,
            isCancelledDueToAbsent = canCancel && isAbsentPenalty,
            isCancelledDueToLeave = canCancel && isLeavePenalty
        )
    }

    fun calculateFestivalBonusAmount(
        entry: FestivalBonusCalcInput?,
        basicSalary: Double,
        grossSalary: Double
    ): Double {
        if (entry == null || !entry.isEnabled) return 0.0
        if (entry.baseType == DomainBonusBaseType.CUSTOM) {
            return CalculationMath.finiteNonNegative(entry.customAmount)
        }
        val base = when (entry.baseType) {
            DomainBonusBaseType.BASIC -> CalculationMath.finiteNonNegative(basicSalary)
            DomainBonusBaseType.GROSS -> CalculationMath.finiteNonNegative(grossSalary)
            DomainBonusBaseType.CUSTOM -> 0.0
        }
        if (base <= 0.0) return 0.0
        val tenureFactor = entry.serviceMonths.coerceIn(0, WagePolicy.MAX_BONUS_SERVICE_MONTHS) / WagePolicy.MONTHS_IN_YEAR
        val rateFactor = entry.percentage.coerceIn(0, WagePolicy.MAX_BONUS_PERCENT) / WagePolicy.PERCENT_BASE
        return round(base * rateFactor * tenureFactor)
    }

    fun calculateIncrement(
        currentBasicSalary: Double,
        incrementPercent: Double,
        isCustomSalary: Boolean = false,
        currentCustomOtRate: Double = 0.0
    ): IncrementCalcResult {
        val safeBasic = CalculationMath.finiteNonNegative(currentBasicSalary)
        val safePct = CalculationMath.finiteOrZero(incrementPercent).coerceIn(0.0, WagePolicy.MAX_INCREMENT_PERCENT)
        val multiplier = 1.0 + (safePct / WagePolicy.PERCENT_BASE)

        if (isCustomSalary) {
            val newBasic = CalculationMath.round2(safeBasic * multiplier)
            val safeCustomOt = CalculationMath.finiteNonNegative(currentCustomOtRate)
            val newOt = if (safeCustomOt > 0.0) CalculationMath.round2(safeCustomOt * multiplier) else 0.0
            return IncrementCalcResult(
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

        return IncrementCalcResult(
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
    ): PaySlipComparisonCalcResult {
        val safeBasic = CalculationMath.finiteNonNegative(basicSalary)
        val safeHours = CalculationMath.finiteNonNegative(otHours)
        val safeBonus = CalculationMath.finiteNonNegative(bonusAmount)
        val safeDeductions = CalculationMath.finiteNonNegative(deductionsAmount)
        val safePaidOt = CalculationMath.finiteOrZero(paidOtAmount)
        val safePaidNet = CalculationMath.finiteOrZero(paidNetSalary)
        val safeCustomOt = customOtRate?.let { CalculationMath.finiteOrZero(it) }
        val resolvedGross = WageStructureKernel.resolveGrossSalaryOrAuto(grossSalary, safeBasic)

        val hourlyOtRate = if (safeCustomOt != null && safeCustomOt > 0.0) {
            safeCustomOt
        } else {
            OvertimeRateKernel.calculateStatutoryHourlyOtRate(safeBasic)
        }

        val expectedOt = OvertimeRateKernel.calculateOtAmount(safeHours, hourlyOtRate)
        val expectedNet = (resolvedGross + expectedOt + safeBonus - safeDeductions).coerceAtLeast(0.0)

        if (resolvedGross <= 0.0 && expectedOt <= 0.0 && safePaidNet <= 0.0 && safePaidOt <= 0.0) {
            return PaySlipComparisonCalcResult(
                expectedHourlyOtRate = hourlyOtRate,
                expectedOtAmount = 0.0,
                expectedGross = 0.0,
                expectedNetPayable = 0.0,
                paidNetAmount = 0.0,
                differenceAmount = 0.0,
                otDifferenceAmount = 0.0,
                status = DomainPaySlipMatchStatus.EMPTY
            )
        }

        val otDiff = if (safePaidOt > 0.0) safePaidOt - expectedOt else 0.0
        val effectivePaidNet = if (safePaidNet > 0.0) {
            safePaidNet
        } else if (safePaidOt > 0.0) {
            (resolvedGross + safePaidOt + safeBonus - safeDeductions).coerceAtLeast(0.0)
        } else {
            0.0
        }

        val diff = if (effectivePaidNet > 0.0) effectivePaidNet - expectedNet else 0.0
        val status = when {
            effectivePaidNet <= 0.0 && safePaidOt <= 0.0 -> DomainPaySlipMatchStatus.EMPTY
            abs(diff) <= WagePolicy.PAY_SLIP_MATCH_TOLERANCE -> DomainPaySlipMatchStatus.MATCH
            diff < 0.0 -> DomainPaySlipMatchStatus.UNDERPAID
            else -> DomainPaySlipMatchStatus.OVERPAID
        }

        return PaySlipComparisonCalcResult(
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
        separationType: DomainSeparationType
    ): ServiceBenefitCalcResult {
        val safeBasic = CalculationMath.finiteNonNegative(basicSalary)
        val resolvedGross = WageStructureKernel.resolveGrossSalaryOrAuto(grossSalary, safeBasic)
        val safeYears = completedYears.coerceAtLeast(0)
        val safeElDays = CalculationMath.finiteNonNegative(earnedLeaveDays)

        val dailyBasic = DeductionExpenseKernel.calculateDailyBasicWage(safeBasic)
        val dailyGross = DeductionExpenseKernel.calculateDailyGrossWage(resolvedGross)

        val daysPerYear = when (separationType) {
            DomainSeparationType.RESIGNATION -> when {
                safeYears >= WagePolicy.RESIGNATION_MIN_YEARS_LONG -> WagePolicy.RESIGNATION_DAYS_PER_YEAR_LONG
                safeYears >= WagePolicy.RESIGNATION_MIN_YEARS_SHORT -> WagePolicy.RESIGNATION_DAYS_PER_YEAR_SHORT
                else -> 0
            }
            DomainSeparationType.TERMINATION -> {
                if (safeYears >= WagePolicy.TERMINATION_MIN_YEARS) WagePolicy.TERMINATION_DAYS_PER_YEAR else 0
            }
        }

        val serviceBenefit = dailyBasic * daysPerYear * safeYears
        val elEncashment = dailyGross * safeElDays
        val total = serviceBenefit + elEncashment
        val noticeDays = if (separationType == DomainSeparationType.RESIGNATION) {
            WagePolicy.RESIGNATION_NOTICE_DAYS
        } else {
            WagePolicy.TERMINATION_NOTICE_DAYS
        }

        return ServiceBenefitCalcResult(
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
    ): MaternityMonetaryCalcResult {
        val safeWages = CalculationMath.finiteNonNegative(threeMonthsTotalWages)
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
        return MaternityMonetaryCalcResult(
            dailyAverageWage = dailyWage,
            firstInstallmentAmount = firstInstallment,
            secondInstallmentAmount = secondInstallment,
            totalBenefitAmount = total
        )
    }
}
