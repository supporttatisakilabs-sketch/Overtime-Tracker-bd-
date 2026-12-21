package com.example.util.calculation

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PersonalExpenseRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.domain.calculation.AllowanceBreakdown
import com.example.domain.calculation.AnnualMonthCalcInput
import com.example.domain.calculation.DeductionCalcInput
import com.example.domain.calculation.DomainBonusBaseType
import com.example.domain.calculation.DomainPaySlipMatchStatus
import com.example.domain.calculation.DomainSeparationType
import com.example.domain.calculation.ExpenseEntryInput
import com.example.domain.calculation.FestivalBonusCalcInput
import com.example.domain.calculation.IncrementCalcResult
import com.example.domain.calculation.OtRecordCalcInput
import com.example.domain.calculation.PaySlipBreakdownInput
import com.example.domain.calculation.PaySlipBreakdownResult
import com.example.domain.calculation.PaySlipComparisonCalcResult
import com.example.domain.calculation.PieceRateCalcInput
import com.example.domain.calculation.SalarySnapshotInput
import com.example.domain.calculation.ServiceBenefitCalcResult
import com.example.domain.calculation.TargetBreakdownResult
import com.example.domain.calculation.WageProfileInput
import com.example.ui.components.PaySlipSummaryBreakdown
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.ui.viewmodel.TargetBreakdown
import com.example.util.AnnualMonthMetric
import com.example.util.AutoAllowanceResult
import com.example.util.FestivalBonusBaseType
import com.example.util.FestivalBonusEntry
import com.example.util.IncrementCalculationResult
import com.example.util.PaySlipComparisonResult
import com.example.util.PaySlipMatchStatus
import com.example.util.SeparationType
import com.example.util.ServiceBenefitResult

/**
 * Application-layer mappers between Room @Entity / UI / ViewModel / util models
 * and the pure-domain models in `com.example.domain.calculation`.
 */
object CalculationMappers {

    fun UserProfile.toWageProfileInput(): WageProfileInput = WageProfileInput(
        basicSalary = basicSalary,
        isCustomSalary = isCustomSalary,
        customOtRate = customOtRate
    )

    fun MonthlySalarySettings.toSalarySnapshotInput(): SalarySnapshotInput = SalarySnapshotInput(
        basicSalary = basicSalary,
        houseRent = houseRent,
        medicalAllowance = medicalAllowance,
        conveyanceAllowance = conveyanceAllowance,
        foodAllowance = foodAllowance,
        grossSalary = grossSalary,
        hourlyOtRate = hourlyOtRate,
        customOtRate = customOtRate,
        isCustomSalary = isCustomSalary,
        nightBillRate = nightBillRate,
        tiffinBillRate = tiffinBillRate,
        updatedAt = updatedAt
    )

    fun OvertimeRecord.toOtRecordCalcInput(monthSnapshot: MonthlySalarySettings? = null): OtRecordCalcInput =
        OtRecordCalcInput(
            otHours = otHours,
            hourlyRateSnapshot = hourlyRateSnapshot,
            hasNightBill = hasNightBill,
            hasTiffinBill = hasTiffinBill,
            shiftType = shiftType,
            monthSnapshot = monthSnapshot?.toSalarySnapshotInput()
        )

    fun PieceRateRecord.toPieceRateCalcInput(): PieceRateCalcInput = PieceRateCalcInput(
        pieceCount = pieceCount,
        totalAmount = totalAmount
    )

    fun DeductionRecord.toDeductionCalcInput(): DeductionCalcInput = DeductionCalcInput(
        type = type,
        amount = amount
    )

    fun PersonalExpenseRecord.toExpenseEntryInput(): ExpenseEntryInput = ExpenseEntryInput(
        category = category,
        amount = amount
    )

    fun MonthlySummaryState.toPaySlipBreakdownInput(): PaySlipBreakdownInput = PaySlipBreakdownInput(
        grossSalary = grossSalary,
        absentDeduction = absentDeduction,
        advanceDeduction = advanceDeduction,
        aponBazarDeduction = aponBazarDeduction,
        totalOtAmount = totalOtAmount,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus,
        totalEstimatedEarnings = totalEstimatedEarnings,
        regularDutyDays = regularDutyDays,
        dayShiftDays = dayShiftDays,
        nightShiftDays = nightShiftDays,
        holidayDutyDays = holidayDutyDays,
        otherDeduction = otherDeduction
    )

    fun PaySlipBreakdownResult.toUiBreakdown(): PaySlipSummaryBreakdown = PaySlipSummaryBreakdown(
        grossEarnings = grossEarnings,
        effectiveAbsentDeduction = effectiveAbsentDeduction,
        totalDeductions = totalDeductions,
        netPayable = netPayable,
        totalDutyDays = totalDutyDays
    )

    fun AllowanceBreakdown.toAutoAllowanceResult(): AutoAllowanceResult = AutoAllowanceResult(
        basicSalary = basicSalary,
        houseRent = houseRent,
        medicalAllowance = medicalAllowance,
        conveyanceAllowance = conveyanceAllowance,
        foodAllowance = foodAllowance,
        grossSalary = grossSalary,
        otHourlyRate = otHourlyRate
    )

    fun TargetBreakdownResult.toTargetBreakdown(): TargetBreakdown = TargetBreakdown(
        isTargetCompleted = isTargetCompleted,
        remainingTargetHours = remainingTargetHours,
        targetAchievedHours = targetAchievedHours,
        targetAchievedAmount = targetAchievedAmount,
        extraOtHoursBeyondTarget = extraOtHoursBeyondTarget,
        extraOtAmountBeyondTarget = extraOtAmountBeyondTarget
    )

    fun FestivalBonusEntry.toDomainInput(): FestivalBonusCalcInput = FestivalBonusCalcInput(
        isEnabled = isEnabled,
        baseType = when (baseType) {
            FestivalBonusBaseType.BASIC -> DomainBonusBaseType.BASIC
            FestivalBonusBaseType.GROSS -> DomainBonusBaseType.GROSS
            FestivalBonusBaseType.CUSTOM -> DomainBonusBaseType.CUSTOM
        },
        percentage = percentage,
        serviceMonths = serviceMonths,
        customAmount = customAmount
    )

    fun IncrementCalcResult.toUtilResult(): IncrementCalculationResult = IncrementCalculationResult(
        incrementPercent = incrementPercent,
        currentBasic = currentBasic,
        newBasic = newBasic,
        basicIncrease = basicIncrease,
        currentHouseRent = currentHouseRent,
        newHouseRent = newHouseRent,
        currentGross = currentGross,
        newGross = newGross,
        grossIncrease = grossIncrease,
        currentOtRate = currentOtRate,
        newOtRate = newOtRate,
        otRateIncrease = otRateIncrease,
        isCustomSalary = isCustomSalary
    )

    fun PaySlipComparisonCalcResult.toUtilResult(): PaySlipComparisonResult = PaySlipComparisonResult(
        expectedHourlyOtRate = expectedHourlyOtRate,
        expectedOtAmount = expectedOtAmount,
        expectedGross = expectedGross,
        expectedNetPayable = expectedNetPayable,
        paidNetAmount = paidNetAmount,
        differenceAmount = differenceAmount,
        otDifferenceAmount = otDifferenceAmount,
        status = when (status) {
            DomainPaySlipMatchStatus.EMPTY -> PaySlipMatchStatus.EMPTY
            DomainPaySlipMatchStatus.MATCH -> PaySlipMatchStatus.MATCH
            DomainPaySlipMatchStatus.UNDERPAID -> PaySlipMatchStatus.UNDERPAID
            DomainPaySlipMatchStatus.OVERPAID -> PaySlipMatchStatus.OVERPAID
        }
    )

    fun SeparationType.toDomain(): DomainSeparationType = when (this) {
        SeparationType.RESIGNATION -> DomainSeparationType.RESIGNATION
        SeparationType.TERMINATION -> DomainSeparationType.TERMINATION
    }

    fun ServiceBenefitCalcResult.toUtilResult(): ServiceBenefitResult = ServiceBenefitResult(
        dailyBasicRate = dailyBasicRate,
        dailyGrossRate = dailyGrossRate,
        benefitDaysPerYear = benefitDaysPerYear,
        serviceBenefitAmount = serviceBenefitAmount,
        earnedLeaveEncashment = earnedLeaveEncashment,
        totalEstimatedReceivable = totalEstimatedReceivable,
        noticePeriodDays = noticePeriodDays
    )

    fun com.example.domain.calculation.PunchOtCalcResult.toUtilResult(): com.example.util.PunchOtCalculationResult =
        com.example.util.PunchOtCalculationResult(
            inMinutes = inMinutes,
            outMinutes = outMinutes,
            breakMinutes = breakMinutes,
            regularDutyMinutes = regularDutyMinutes,
            totalSpanMinutes = totalSpanMinutes,
            netWorkedMinutes = netWorkedMinutes,
            otMinutes = otMinutes,
            otHours = otHours,
            isCrossMidnight = isCrossMidnight,
            suggestNightShift = suggestNightShift,
            suggestNightBill = suggestNightBill,
            suggestTiffinBill = suggestTiffinBill,
            hasValidSpan = hasValidSpan
        )

    fun AnnualMonthMetric.toCalcInput(): AnnualMonthCalcInput = AnnualMonthCalcInput(
        monthNumber = monthNumber,
        hasActivity = hasActivity,
        totalIncome = totalIncome,
        otHours = otHours,
        grossSalary = grossSalary,
        otAmount = otAmount,
        pieceAmount = pieceAmount,
        allowancesAndBonuses = allowancesAndBonuses,
        deductionAmount = deductionAmount,
        workDays = workDays
    )
}
