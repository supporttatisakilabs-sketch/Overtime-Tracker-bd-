package com.example.util.calculation

import com.example.data.model.MonthlySalarySettings
import com.example.data.model.PersonalExpenseRecord
import com.example.data.model.UserProfile
import com.example.ui.components.PaySlipSummaryBreakdown
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.ui.viewmodel.TargetBreakdown
import com.example.util.AutoAllowanceResult
import com.example.util.FestivalBonusEntry
import com.example.util.IncrementCalculationResult
import com.example.util.PaySlipComparisonResult
import com.example.util.SeparationType
import com.example.util.ServiceBenefitResult

/**
 * Single Source of Truth (SSOT) public facade for ALL financial & wage-related calculations in the app.
 *
 * Delegates cleanly to 5 pure-Kotlin domain kernels:
 *  - [WageStructureKernel]
 *  - [OvertimeRateKernel]
 *  - [DeductionExpenseKernel]
 *  - [BonusBenefitKernel]
 *  - [FinancialSummaryKernel]
 *
 * All constants & statutory rates live in [WagePolicy].
 * Zero Android Context, Compose, Room, or Firestore dependencies.
 */
object CalculationEngine {

    val policy: WagePolicy = WagePolicy

    // -------------------------------------------------------------------------
    // Wage Structure (Basic <-> Gross, Allowances, Snapshot Breakdown)
    // -------------------------------------------------------------------------

    fun calculateAutoAllowances(basicSalary: Double): AutoAllowanceResult =
        WageStructureKernel.calculateAutoAllowances(basicSalary)

    fun calculateFromGrossSalary(grossSalary: Double): AutoAllowanceResult =
        WageStructureKernel.calculateFromGrossSalary(grossSalary)

    fun sumAllowances(
        houseRent: Double,
        medicalAllowance: Double,
        conveyanceAllowance: Double,
        foodAllowance: Double
    ): Double = WageStructureKernel.sumAllowances(
        houseRent = houseRent,
        medicalAllowance = medicalAllowance,
        conveyanceAllowance = conveyanceAllowance,
        foodAllowance = foodAllowance
    )

    fun resolveGrossSalaryOrAuto(grossSalary: Double, basicSalary: Double): Double =
        WageStructureKernel.resolveGrossSalaryOrAuto(grossSalary, basicSalary)

    fun resolveMonthlyAllowances(
        baseBasic: Double,
        isCustomSalary: Boolean,
        monthSnapshot: MonthlySalarySettings?
    ): AutoAllowanceResult = WageStructureKernel.resolveMonthlyAllowances(baseBasic, isCustomSalary, monthSnapshot)

    fun resolveMonthlyGrossSalary(
        baseBasic: Double,
        allowancesTotal: Double,
        monthSnapshot: MonthlySalarySettings?
    ): Double = WageStructureKernel.resolveMonthlyGrossSalary(baseBasic, allowancesTotal, monthSnapshot)

    fun computeSnapshotWageBreakdown(profile: UserProfile): SnapshotWageBreakdown =
        WageStructureKernel.computeSnapshotWageBreakdown(profile)

    fun computeDisplayGross(profile: UserProfile): Double =
        WageStructureKernel.computeDisplayGross(profile)

    fun isSalaryConfigured(profile: UserProfile): Boolean =
        WageStructureKernel.isSalaryConfigured(profile)

    fun isSnapshotSalaryConfigured(snapshot: MonthlySalarySettings): Boolean =
        WageStructureKernel.isSnapshotSalaryConfigured(snapshot)

    // -------------------------------------------------------------------------
    // Overtime, Rates, Piece-Rate, Bills & Targets
    // -------------------------------------------------------------------------

    fun calculateStatutoryHourlyOtRate(basicSalary: Double): Double =
        OvertimeRateKernel.calculateStatutoryHourlyOtRate(basicSalary)

    fun getHourlyOtRate(profile: UserProfile): Double =
        OvertimeRateKernel.getHourlyOtRate(profile)

    fun resolveEffectiveHourlyOtRate(
        profile: UserProfile,
        monthSnapshot: MonthlySalarySettings?
    ): Double = OvertimeRateKernel.resolveEffectiveHourlyOtRate(profile, monthSnapshot)

    fun resolveHourlyRateForSnapshotOrFallback(
        monthSnapshot: MonthlySalarySettings?,
        fallbackRate: Double
    ): Double = OvertimeRateKernel.resolveHourlyRateForSnapshotOrFallback(monthSnapshot, fallbackRate)

    fun resolveRecordHourlyOtRate(
        isRunningOrFutureMonth: Boolean,
        monthHourlyOtRate: Double,
        recordHourlyRateSnapshot: Double
    ): Double = OvertimeRateKernel.resolveRecordHourlyOtRate(
        isRunningOrFutureMonth = isRunningOrFutureMonth,
        monthHourlyOtRate = monthHourlyOtRate,
        recordHourlyRateSnapshot = recordHourlyRateSnapshot
    )

    fun resolveDateRangeRecordOtRate(
        recordHourlyRateSnapshot: Double,
        monthSnapshot: MonthlySalarySettings?,
        profileFallbackRate: Double
    ): Double = OvertimeRateKernel.resolveDateRangeRecordOtRate(
        recordHourlyRateSnapshot = recordHourlyRateSnapshot,
        monthSnapshot = monthSnapshot,
        profileFallbackRate = profileFallbackRate
    )

    fun resolveSearchRecordOtRate(
        recordHourlyRateSnapshot: Double,
        hourlyRateFallback: Double
    ): Double = OvertimeRateKernel.resolveSearchRecordOtRate(recordHourlyRateSnapshot, hourlyRateFallback)

    fun calculateOtAmount(hours: Double, hourlyRate: Double): Double =
        OvertimeRateKernel.calculateOtAmount(hours, hourlyRate)

    fun calculateStatementRowOtAmount(
        isAbsent: Boolean,
        isLeaveOrOff: Boolean,
        isZeroOtHoliday: Boolean,
        otHours: Double,
        rate: Double,
        fallbackCalculatedAmount: Double
    ): Double = OvertimeRateKernel.calculateStatementRowOtAmount(
        isAbsent = isAbsent,
        isLeaveOrOff = isLeaveOrOff,
        isZeroOtHoliday = isZeroOtHoliday,
        otHours = otHours,
        rate = rate,
        fallbackCalculatedAmount = fallbackCalculatedAmount
    )

    fun calculatePieceRateAmount(pieceCount: Int, ratePerPiece: Double): Double =
        OvertimeRateKernel.calculatePieceRateAmount(pieceCount, ratePerPiece)

    fun calculateBillTotal(count: Int, ratePerUnit: Double): Double =
        OvertimeRateKernel.calculateBillTotal(count, ratePerUnit)

    fun calculateTargetBreakdown(
        targetHours: Double,
        currentOtHours: Double,
        totalOtAmount: Double,
        hourlyOtRate: Double
    ): TargetBreakdown = OvertimeRateKernel.calculateTargetBreakdown(
        targetHours = targetHours,
        currentOtHours = currentOtHours,
        totalOtAmount = totalOtAmount,
        hourlyOtRate = hourlyOtRate
    )

    fun calculateProjectedTotalAtTarget(
        totalEstimatedEarnings: Double,
        targetHours: Double,
        currentOtHours: Double,
        hourlyOtRate: Double
    ): Double = OvertimeRateKernel.calculateProjectedTotalAtTarget(
        totalEstimatedEarnings = totalEstimatedEarnings,
        targetHours = targetHours,
        currentOtHours = currentOtHours,
        hourlyOtRate = hourlyOtRate
    )

    // -------------------------------------------------------------------------
    // Deductions, Extras & Personal Expenses
    // -------------------------------------------------------------------------

    fun calculateDailyBasicWage(basicSalary: Double): Double =
        DeductionExpenseKernel.calculateDailyBasicWage(basicSalary)

    fun calculateDailyGrossWage(grossSalary: Double): Double =
        DeductionExpenseKernel.calculateDailyGrossWage(grossSalary)

    fun resolveAbsentDailyRateForMonth(
        monthSnapshot: MonthlySalarySettings?,
        fallbackDailyRate: Double
    ): Double = DeductionExpenseKernel.resolveAbsentDailyRateForMonth(monthSnapshot, fallbackDailyRate)

    fun calculateAbsentDeduction(dailyAbsentRate: Double, absentDays: Int): Double =
        DeductionExpenseKernel.calculateAbsentDeduction(dailyAbsentRate, absentDays)

    fun calculateRawTotalDeductions(
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double
    ): Double = DeductionExpenseKernel.calculateRawTotalDeductions(absentDeduction, advanceDeduction, aponBazarDeduction)

    fun calculateTotalAllowancesAndExtras(
        attendanceBonus: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        festivalBonus: Double
    ): Double = DeductionExpenseKernel.calculateTotalAllowancesAndExtras(
        attendanceBonus = attendanceBonus,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount,
        festivalBonus = festivalBonus
    )

    fun calculatePdfKpiTotalEarnings(
        totalEstimatedEarnings: Double,
        totalDeductionsKpi: Double
    ): Double = DeductionExpenseKernel.calculatePdfKpiTotalEarnings(totalEstimatedEarnings, totalDeductionsKpi)

    fun computePaySlipBreakdown(summary: MonthlySummaryState): PaySlipSummaryBreakdown =
        DeductionExpenseKernel.computePaySlipBreakdown(summary)

    fun calculatePersonalExpenseBreakdown(expenses: List<PersonalExpenseRecord>): PersonalExpenseBreakdown =
        DeductionExpenseKernel.calculatePersonalExpenseBreakdown(expenses)

    fun calculateRemainingCash(
        factoryNetPay: Double,
        breakdown: PersonalExpenseBreakdown
    ): Double = DeductionExpenseKernel.calculateRemainingCash(factoryNetPay, breakdown)

    // -------------------------------------------------------------------------
    // Bonuses, Increment, Pay-Slip Audit, Service & Maternity Benefits
    // -------------------------------------------------------------------------

    fun evaluateAttendanceBonus(
        baseBasic: Double,
        bonusRate: Double,
        absentDays: Int,
        allowedAbsents: Int,
        leaveDays: Int,
        allowedLeaves: Int?
    ): AttendanceBonusEvaluation = BonusBenefitKernel.evaluateAttendanceBonus(
        baseBasic = baseBasic,
        bonusRate = bonusRate,
        absentDays = absentDays,
        allowedAbsents = allowedAbsents,
        leaveDays = leaveDays,
        allowedLeaves = allowedLeaves
    )

    fun calculateFestivalBonusAmount(
        entry: FestivalBonusEntry?,
        basicSalary: Double,
        grossSalary: Double
    ): Double = BonusBenefitKernel.calculateFestivalBonusAmount(entry, basicSalary, grossSalary)

    fun calculateIncrement(
        currentBasicSalary: Double,
        incrementPercent: Double,
        isCustomSalary: Boolean = false,
        currentCustomOtRate: Double = 0.0
    ): IncrementCalculationResult = BonusBenefitKernel.calculateIncrement(
        currentBasicSalary = currentBasicSalary,
        incrementPercent = incrementPercent,
        isCustomSalary = isCustomSalary,
        currentCustomOtRate = currentCustomOtRate
    )

    fun comparePaySlip(
        basicSalary: Double,
        grossSalary: Double,
        otHours: Double,
        bonusAmount: Double,
        deductionsAmount: Double,
        paidOtAmount: Double,
        paidNetSalary: Double,
        customOtRate: Double? = null
    ): PaySlipComparisonResult = BonusBenefitKernel.comparePaySlip(
        basicSalary = basicSalary,
        grossSalary = grossSalary,
        otHours = otHours,
        bonusAmount = bonusAmount,
        deductionsAmount = deductionsAmount,
        paidOtAmount = paidOtAmount,
        paidNetSalary = paidNetSalary,
        customOtRate = customOtRate
    )

    fun calculateServiceBenefit(
        basicSalary: Double,
        grossSalary: Double,
        completedYears: Int,
        earnedLeaveDays: Double,
        separationType: SeparationType
    ): ServiceBenefitResult = BonusBenefitKernel.calculateServiceBenefit(
        basicSalary = basicSalary,
        grossSalary = grossSalary,
        completedYears = completedYears,
        earnedLeaveDays = earnedLeaveDays,
        separationType = separationType
    )

    fun calculateMaternityMonetary(
        threeMonthsTotalWages: Double,
        threeMonthsActualWorkedDays: Int,
        hasSixMonthsService: Boolean
    ): MaternityMonetaryResult = BonusBenefitKernel.calculateMaternityMonetary(
        threeMonthsTotalWages = threeMonthsTotalWages,
        threeMonthsActualWorkedDays = threeMonthsActualWorkedDays,
        hasSixMonthsService = hasSixMonthsService
    )

    // -------------------------------------------------------------------------
    // Financial Summaries, Statements & Annual Insights
    // -------------------------------------------------------------------------

    fun calculateMonthlyNetEstimatedEarnings(
        grossSalary: Double,
        absentDeduction: Double,
        totalOtAmount: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        attendanceBonus: Double,
        festivalBonus: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double
    ): Double = FinancialSummaryKernel.calculateMonthlyNetEstimatedEarnings(
        grossSalary = grossSalary,
        absentDeduction = absentDeduction,
        totalOtAmount = totalOtAmount,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus,
        advanceDeduction = advanceDeduction,
        aponBazarDeduction = aponBazarDeduction
    )

    fun calculateVariableEarnings(
        totalOtAmount: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double
    ): Double = FinancialSummaryKernel.calculateVariableEarnings(
        totalOtAmount = totalOtAmount,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount
    )

    fun calculateStatementNetTotal(
        totalVariableEarnings: Double,
        totalDeductions: Double
    ): Double = FinancialSummaryKernel.calculateStatementNetTotal(totalVariableEarnings, totalDeductions)

    fun calculateEffectiveAverageRate(
        totalAmount: Double,
        totalUnits: Double,
        fallbackRate: Double
    ): Double = FinancialSummaryKernel.calculateEffectiveAverageRate(totalAmount, totalUnits, fallbackRate)

    fun calculateAnnualExtrasAndBonuses(
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): Double = FinancialSummaryKernel.calculateAnnualExtrasAndBonuses(
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus
    )

    fun calculateMomChangePercent(currentValue: Double, previousValue: Double?): Double? =
        FinancialSummaryKernel.calculateMomChangePercent(currentValue, previousValue)

    fun calculateGoalMetrics(
        totalIncome: Double,
        annualGoalAmount: Double
    ): AnnualGoalMetrics = FinancialSummaryKernel.calculateGoalMetrics(totalIncome, annualGoalAmount)
}
