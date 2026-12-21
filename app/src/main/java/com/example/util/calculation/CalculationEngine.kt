package com.example.util.calculation

import com.example.data.model.DeductionRecord
import com.example.data.model.MonthlySalarySettings
import com.example.data.model.OvertimeRecord
import com.example.data.model.PersonalExpenseRecord
import com.example.data.model.PieceRateRecord
import com.example.data.model.UserProfile
import com.example.domain.calculation.AnnualTotalsAndAverages
import com.example.domain.calculation.DeductionTotals
import com.example.domain.calculation.DomainCalculationEngine
import com.example.domain.calculation.OtListTotals
import com.example.domain.calculation.PieceRateTotals
import com.example.domain.calculation.ShareMonthlyExtras
import com.example.domain.calculation.SharePeriodCalcResult
import com.example.ui.components.PaySlipSummaryBreakdown
import com.example.ui.viewmodel.MonthlySummaryState
import com.example.ui.viewmodel.TargetBreakdown
import com.example.util.AnnualMonthMetric
import com.example.util.AutoAllowanceResult
import com.example.util.FestivalBonusEntry
import com.example.util.IncrementCalculationResult
import com.example.util.PaySlipComparisonResult
import com.example.util.SeparationType
import com.example.util.ServiceBenefitResult
import com.example.util.calculation.CalculationMappers.toAutoAllowanceResult
import com.example.util.calculation.CalculationMappers.toCalcInput
import com.example.util.calculation.CalculationMappers.toDeductionCalcInput
import com.example.util.calculation.CalculationMappers.toDomain
import com.example.util.calculation.CalculationMappers.toDomainInput
import com.example.util.calculation.CalculationMappers.toExpenseEntryInput
import com.example.util.calculation.CalculationMappers.toOtRecordCalcInput
import com.example.util.calculation.CalculationMappers.toPaySlipBreakdownInput
import com.example.util.calculation.CalculationMappers.toPieceRateCalcInput
import com.example.util.calculation.CalculationMappers.toSalarySnapshotInput
import com.example.util.calculation.CalculationMappers.toTargetBreakdown
import com.example.util.calculation.CalculationMappers.toUiBreakdown
import com.example.util.calculation.CalculationMappers.toUtilResult
import com.example.util.calculation.CalculationMappers.toWageProfileInput
import com.example.domain.calculation.CalculationDiagnostic
import com.example.domain.calculation.NightTiffinBillTotals
import com.example.domain.calculation.StatementOtRowCalcInput
import com.example.domain.calculation.StatementOtTotals
import com.example.domain.calculation.ValidatedCalculationResult
import com.example.util.PunchOtCalculationResult

// Type aliases re-exporting pure-domain types so existing callers stay 100% compatible with ZERO duplication.
typealias WagePolicy = com.example.domain.calculation.WagePolicy
typealias CalculationMath = com.example.domain.calculation.CalculationMath
typealias SnapshotWageBreakdown = com.example.domain.calculation.SnapshotWageBreakdown
typealias PersonalExpenseBreakdown = com.example.domain.calculation.PersonalExpenseBreakdown
typealias AttendanceBonusEvaluation = com.example.domain.calculation.AttendanceBonusEvaluation
typealias MaternityMonetaryResult = com.example.domain.calculation.MaternityMonetaryCalcResult
typealias AnnualGoalMetrics = com.example.domain.calculation.AnnualGoalMetrics

/**
 * Thin application-layer adapter delegating 100% of financial & wage calculations to
 * [DomainCalculationEngine] (`com.example.domain.calculation`).
 *
 * Contains ZERO formulas or domain logic — only model mapping via [CalculationMappers].
 */
object CalculationEngine {

    val policy: WagePolicy = DomainCalculationEngine.policy

    // -------------------------------------------------------------------------
    // Wage Structure (Basic <-> Gross, Allowances, Snapshot Breakdown)
    // -------------------------------------------------------------------------

    fun calculateAutoAllowances(basicSalary: Double): AutoAllowanceResult =
        DomainCalculationEngine.calculateAutoAllowances(basicSalary).toAutoAllowanceResult()

    fun calculateFromGrossSalary(grossSalary: Double): AutoAllowanceResult =
        DomainCalculationEngine.calculateFromGrossSalary(grossSalary).toAutoAllowanceResult()

    fun sumAllowances(
        houseRent: Double,
        medicalAllowance: Double,
        conveyanceAllowance: Double,
        foodAllowance: Double
    ): Double = DomainCalculationEngine.sumAllowances(
        houseRent = houseRent,
        medicalAllowance = medicalAllowance,
        conveyanceAllowance = conveyanceAllowance,
        foodAllowance = foodAllowance
    )

    fun resolveGrossSalaryOrAuto(grossSalary: Double, basicSalary: Double): Double =
        DomainCalculationEngine.resolveGrossSalaryOrAuto(grossSalary, basicSalary)

    fun resolveMonthlyAllowances(
        baseBasic: Double,
        isCustomSalary: Boolean,
        monthSnapshot: MonthlySalarySettings?
    ): AutoAllowanceResult = DomainCalculationEngine.resolveMonthlyAllowances(
        baseBasic = baseBasic,
        isCustomSalary = isCustomSalary,
        monthSnapshot = monthSnapshot?.toSalarySnapshotInput()
    ).toAutoAllowanceResult()

    fun resolveMonthlyGrossSalary(
        baseBasic: Double,
        allowancesTotal: Double,
        monthSnapshot: MonthlySalarySettings?
    ): Double = DomainCalculationEngine.resolveMonthlyGrossSalary(
        baseBasic = baseBasic,
        allowancesTotal = allowancesTotal,
        monthSnapshot = monthSnapshot?.toSalarySnapshotInput()
    )

    fun computeSnapshotWageBreakdown(profile: UserProfile): SnapshotWageBreakdown =
        DomainCalculationEngine.computeSnapshotWageBreakdown(profile.toWageProfileInput())

    fun computeDisplayGross(profile: UserProfile): Double =
        DomainCalculationEngine.computeDisplayGross(profile.toWageProfileInput())

    fun isSalaryConfigured(profile: UserProfile): Boolean =
        DomainCalculationEngine.isSalaryConfigured(profile.toWageProfileInput())

    fun isSnapshotSalaryConfigured(snapshot: MonthlySalarySettings): Boolean =
        DomainCalculationEngine.isSnapshotSalaryConfigured(snapshot.toSalarySnapshotInput())

    // -------------------------------------------------------------------------
    // Overtime, Rates, Piece-Rate, Bills & Targets
    // -------------------------------------------------------------------------

    fun calculateStatutoryHourlyOtRate(basicSalary: Double): Double =
        DomainCalculationEngine.calculateStatutoryHourlyOtRate(basicSalary)

    fun getHourlyOtRate(profile: UserProfile): Double =
        DomainCalculationEngine.getHourlyOtRate(profile.toWageProfileInput())

    fun resolveEffectiveHourlyOtRate(
        profile: UserProfile,
        monthSnapshot: MonthlySalarySettings?
    ): Double = DomainCalculationEngine.resolveEffectiveHourlyOtRate(
        profile = profile.toWageProfileInput(),
        monthSnapshot = monthSnapshot?.toSalarySnapshotInput()
    )

    fun resolveHourlyRateForSnapshotOrFallback(
        monthSnapshot: MonthlySalarySettings?,
        fallbackRate: Double
    ): Double = DomainCalculationEngine.resolveHourlyRateForSnapshotOrFallback(
        monthSnapshot = monthSnapshot?.toSalarySnapshotInput(),
        fallbackRate = fallbackRate
    )

    fun resolveRecordHourlyOtRate(
        isRunningOrFutureMonth: Boolean,
        monthHourlyOtRate: Double,
        recordHourlyRateSnapshot: Double
    ): Double = DomainCalculationEngine.resolveRecordHourlyOtRate(
        isRunningOrFutureMonth = isRunningOrFutureMonth,
        monthHourlyOtRate = monthHourlyOtRate,
        recordHourlyRateSnapshot = recordHourlyRateSnapshot
    )

    fun resolveDateRangeRecordOtRate(
        recordHourlyRateSnapshot: Double,
        monthSnapshot: MonthlySalarySettings?,
        profileFallbackRate: Double
    ): Double = DomainCalculationEngine.resolveDateRangeRecordOtRate(
        recordHourlyRateSnapshot = recordHourlyRateSnapshot,
        monthSnapshot = monthSnapshot?.toSalarySnapshotInput(),
        profileFallbackRate = profileFallbackRate
    )

    fun resolveSearchRecordOtRate(
        recordHourlyRateSnapshot: Double,
        hourlyRateFallback: Double
    ): Double = DomainCalculationEngine.resolveSearchRecordOtRate(recordHourlyRateSnapshot, hourlyRateFallback)

    fun calculateOtAmount(hours: Double, hourlyRate: Double): Double =
        DomainCalculationEngine.calculateOtAmount(hours, hourlyRate)

    fun calculateStatementRowOtAmount(
        isAbsent: Boolean,
        isLeaveOrOff: Boolean,
        isZeroOtHoliday: Boolean,
        otHours: Double,
        rate: Double,
        fallbackCalculatedAmount: Double
    ): Double = DomainCalculationEngine.calculateStatementRowOtAmount(
        isAbsent = isAbsent,
        isLeaveOrOff = isLeaveOrOff,
        isZeroOtHoliday = isZeroOtHoliday,
        otHours = otHours,
        rate = rate,
        fallbackCalculatedAmount = fallbackCalculatedAmount
    )

    fun summarizeStatementOtTotals(rows: List<StatementOtRowCalcInput>): StatementOtTotals =
        DomainCalculationEngine.summarizeStatementOtTotals(rows)

    fun calculateNightTiffinBillTotals(
        records: List<OvertimeRecord>,
        monthlySnapshots: Map<String, MonthlySalarySettings>,
        fallbackNightRate: Double,
        fallbackTiffinRate: Double,
        resolveYearMonth: (OvertimeRecord) -> String = { it.yearMonth }
    ): NightTiffinBillTotals = DomainCalculationEngine.calculateNightTiffinBillTotals(
        records = records.map { it.toOtRecordCalcInput(monthlySnapshots[resolveYearMonth(it)]) },
        fallbackNightRate = fallbackNightRate,
        fallbackTiffinRate = fallbackTiffinRate
    )

    fun calculatePunchOt(
        inMinutes: Int,
        outMinutes: Int,
        breakMinutes: Int,
        regularDutyMinutes: Int,
        isHolidayOrWeeklyOff: Boolean
    ): PunchOtCalculationResult = DomainCalculationEngine.calculatePunchOt(
        inMinutes = inMinutes,
        outMinutes = outMinutes,
        breakMinutes = breakMinutes,
        regularDutyMinutes = regularDutyMinutes,
        isHolidayOrWeeklyOff = isHolidayOrWeeklyOff
    ).toUtilResult()

    fun sumOtHours(records: List<OvertimeRecord>): Double =
        DomainCalculationEngine.sumOtHours(records.map { it.toOtRecordCalcInput() })

    fun summarizeOtListTotals(
        records: List<OvertimeRecord>,
        isRunningOrFutureMonth: Boolean,
        monthHourlyOtRate: Double
    ): OtListTotals = DomainCalculationEngine.summarizeOtListTotals(
        records = records.map { it.toOtRecordCalcInput() },
        isRunningOrFutureMonth = isRunningOrFutureMonth,
        monthHourlyOtRate = monthHourlyOtRate
    )

    fun calculatePieceRateAmount(pieceCount: Int, ratePerPiece: Double): Double =
        DomainCalculationEngine.calculatePieceRateAmount(pieceCount, ratePerPiece)

    fun summarizePieceRateTotals(
        records: List<PieceRateRecord>,
        clampNegativeValues: Boolean = true
    ): PieceRateTotals = DomainCalculationEngine.summarizePieceRateTotals(
        records = records.map { it.toPieceRateCalcInput() },
        clampNegativeValues = clampNegativeValues
    )

    fun calculateBillTotal(count: Int, ratePerUnit: Double): Double =
        DomainCalculationEngine.calculateBillTotal(count, ratePerUnit)

    fun calculateTargetBreakdown(
        targetHours: Double,
        currentOtHours: Double,
        totalOtAmount: Double,
        hourlyOtRate: Double
    ): TargetBreakdown = DomainCalculationEngine.calculateTargetBreakdown(
        targetHours = targetHours,
        currentOtHours = currentOtHours,
        totalOtAmount = totalOtAmount,
        hourlyOtRate = hourlyOtRate
    ).toTargetBreakdown()

    fun calculateProjectedTotalAtTarget(
        totalEstimatedEarnings: Double,
        targetHours: Double,
        currentOtHours: Double,
        hourlyOtRate: Double
    ): Double = DomainCalculationEngine.calculateProjectedTotalAtTarget(
        totalEstimatedEarnings = totalEstimatedEarnings,
        targetHours = targetHours,
        currentOtHours = currentOtHours,
        hourlyOtRate = hourlyOtRate
    )

    // -------------------------------------------------------------------------
    // Deductions, Extras & Personal Expenses
    // -------------------------------------------------------------------------

    fun calculateDailyBasicWage(basicSalary: Double): Double =
        DomainCalculationEngine.calculateDailyBasicWage(basicSalary)

    fun calculateDailyGrossWage(grossSalary: Double): Double =
        DomainCalculationEngine.calculateDailyGrossWage(grossSalary)

    fun resolveAbsentDailyRateForMonth(
        monthSnapshot: MonthlySalarySettings?,
        fallbackDailyRate: Double
    ): Double = DomainCalculationEngine.resolveAbsentDailyRateForMonth(
        monthSnapshot = monthSnapshot?.toSalarySnapshotInput(),
        fallbackDailyRate = fallbackDailyRate
    )

    fun calculateAbsentDeduction(dailyAbsentRate: Double, absentDays: Int): Double =
        DomainCalculationEngine.calculateAbsentDeduction(dailyAbsentRate, absentDays)

    fun capAbsentDeduction(absentDeduction: Double, grossSalary: Double): Double =
        DomainCalculationEngine.capAbsentDeduction(absentDeduction, grossSalary)

    fun auditDeductionsNormalized(deductions: List<DeductionRecord>): ValidatedCalculationResult<DeductionTotals> =
        DomainCalculationEngine.auditDeductionsNormalized(deductions.map { it.toDeductionCalcInput() })

    fun summarizeDeductionsNormalized(deductions: List<DeductionRecord>): DeductionTotals =
        DomainCalculationEngine.summarizeDeductionsNormalized(deductions.map { it.toDeductionCalcInput() })

    fun summarizeMonthlyDeductionsStrict(deductions: List<DeductionRecord>): DeductionTotals =
        DomainCalculationEngine.summarizeMonthlyDeductionsStrict(deductions.map { it.toDeductionCalcInput() })

    fun summarizeStatementDeductionsAbs(deductions: List<DeductionRecord>): DeductionTotals =
        DomainCalculationEngine.summarizeStatementDeductionsAbs(deductions.map { it.toDeductionCalcInput() })

    fun calculateStatementDeductionsTotal(deductions: List<DeductionRecord>): Double =
        DomainCalculationEngine.calculateStatementDeductionsTotal(deductions.map { it.toDeductionCalcInput() })

    fun calculateRawTotalDeductions(
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double,
        otherDeduction: Double = 0.0
    ): Double = DomainCalculationEngine.calculateRawTotalDeductions(
        absentDeduction = absentDeduction,
        advanceDeduction = advanceDeduction,
        aponBazarDeduction = aponBazarDeduction,
        otherDeduction = otherDeduction
    )

    fun calculateCappedTotalDeductions(
        grossSalary: Double,
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double,
        otherDeduction: Double = 0.0
    ): Double = DomainCalculationEngine.calculateCappedTotalDeductions(
        grossSalary = grossSalary,
        absentDeduction = absentDeduction,
        advanceDeduction = advanceDeduction,
        aponBazarDeduction = aponBazarDeduction,
        otherDeduction = otherDeduction
    )

    fun calculateTotalAllowancesAndExtras(
        attendanceBonus: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        festivalBonus: Double
    ): Double = DomainCalculationEngine.calculateTotalAllowancesAndExtras(
        attendanceBonus = attendanceBonus,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount,
        festivalBonus = festivalBonus
    )

    fun calculatePdfKpiTotalEarnings(
        totalEstimatedEarnings: Double,
        totalDeductionsKpi: Double
    ): Double = DomainCalculationEngine.calculatePdfKpiTotalEarnings(totalEstimatedEarnings, totalDeductionsKpi)

    fun computePaySlipBreakdown(summary: MonthlySummaryState): PaySlipSummaryBreakdown =
        DomainCalculationEngine.computePaySlipBreakdown(summary.toPaySlipBreakdownInput()).toUiBreakdown()

    fun calculatePersonalExpenseBreakdown(expenses: List<PersonalExpenseRecord>): PersonalExpenseBreakdown =
        DomainCalculationEngine.calculatePersonalExpenseBreakdown(expenses.map { it.toExpenseEntryInput() })

    fun calculateRemainingCash(
        factoryNetPay: Double,
        breakdown: PersonalExpenseBreakdown
    ): Double = DomainCalculationEngine.calculateRemainingCash(factoryNetPay, breakdown)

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
    ): AttendanceBonusEvaluation = DomainCalculationEngine.evaluateAttendanceBonus(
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
    ): Double = DomainCalculationEngine.calculateFestivalBonusAmount(
        entry = entry?.toDomainInput(),
        basicSalary = basicSalary,
        grossSalary = grossSalary
    )

    fun calculateIncrement(
        currentBasicSalary: Double,
        incrementPercent: Double,
        isCustomSalary: Boolean = false,
        currentCustomOtRate: Double = 0.0
    ): IncrementCalculationResult = DomainCalculationEngine.calculateIncrement(
        currentBasicSalary = currentBasicSalary,
        incrementPercent = incrementPercent,
        isCustomSalary = isCustomSalary,
        currentCustomOtRate = currentCustomOtRate
    ).toUtilResult()

    fun comparePaySlip(
        basicSalary: Double,
        grossSalary: Double,
        otHours: Double,
        bonusAmount: Double,
        deductionsAmount: Double,
        paidOtAmount: Double,
        paidNetSalary: Double,
        customOtRate: Double? = null
    ): PaySlipComparisonResult = DomainCalculationEngine.comparePaySlip(
        basicSalary = basicSalary,
        grossSalary = grossSalary,
        otHours = otHours,
        bonusAmount = bonusAmount,
        deductionsAmount = deductionsAmount,
        paidOtAmount = paidOtAmount,
        paidNetSalary = paidNetSalary,
        customOtRate = customOtRate
    ).toUtilResult()

    fun calculateServiceBenefit(
        basicSalary: Double,
        grossSalary: Double,
        completedYears: Int,
        earnedLeaveDays: Double,
        separationType: SeparationType
    ): ServiceBenefitResult = DomainCalculationEngine.calculateServiceBenefit(
        basicSalary = basicSalary,
        grossSalary = grossSalary,
        completedYears = completedYears,
        earnedLeaveDays = earnedLeaveDays,
        separationType = separationType.toDomain()
    ).toUtilResult()

    fun calculateMaternityMonetary(
        threeMonthsTotalWages: Double,
        threeMonthsActualWorkedDays: Int,
        hasSixMonthsService: Boolean
    ): MaternityMonetaryResult = DomainCalculationEngine.calculateMaternityMonetary(
        threeMonthsTotalWages = threeMonthsTotalWages,
        threeMonthsActualWorkedDays = threeMonthsActualWorkedDays,
        hasSixMonthsService = hasSixMonthsService
    )

    // -------------------------------------------------------------------------
    // Financial Summaries, Share, Statements & Annual Insights
    // -------------------------------------------------------------------------

    fun calculateQuickOtGrandTotal(grossSalary: Double, otTotal: Double): Double =
        DomainCalculationEngine.calculateQuickOtGrandTotal(grossSalary, otTotal)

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
        aponBazarDeduction: Double,
        otherDeduction: Double = 0.0
    ): Double = DomainCalculationEngine.calculateMonthlyNetEstimatedEarnings(
        grossSalary = grossSalary,
        absentDeduction = absentDeduction,
        totalOtAmount = totalOtAmount,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus,
        advanceDeduction = advanceDeduction,
        aponBazarDeduction = aponBazarDeduction,
        otherDeduction = otherDeduction
    )

    fun calculateVariableEarnings(
        totalOtAmount: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double
    ): Double = DomainCalculationEngine.calculateVariableEarnings(
        totalOtAmount = totalOtAmount,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount
    )

    fun calculateStatementNetTotal(
        totalVariableEarnings: Double,
        totalDeductions: Double
    ): Double = DomainCalculationEngine.calculateStatementNetTotal(totalVariableEarnings, totalDeductions)

    fun calculateEffectiveAverageRate(
        totalAmount: Double,
        totalUnits: Double,
        fallbackRate: Double
    ): Double = DomainCalculationEngine.calculateEffectiveAverageRate(totalAmount, totalUnits, fallbackRate)

    fun calculateAnnualExtrasAndBonuses(
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): Double = DomainCalculationEngine.calculateAnnualExtrasAndBonuses(
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus
    )

    fun calculateCombinedPieceAndExtras(
        pieceAmount: Double,
        allowancesAndBonuses: Double
    ): Double = DomainCalculationEngine.calculateCombinedPieceAndExtras(pieceAmount, allowancesAndBonuses)

    fun calculateShareMonthlyExtras(
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): ShareMonthlyExtras = DomainCalculationEngine.calculateShareMonthlyExtras(
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus
    )

    fun calculateShareCardExtrasTotal(
        allowancesAndExtras: Double,
        pieceAmount: Double,
        bonusAmount: Double
    ): Double = DomainCalculationEngine.calculateShareCardExtrasTotal(allowancesAndExtras, pieceAmount, bonusAmount)

    fun calculateSharePeriodSummary(
        otRecords: List<OvertimeRecord>,
        pieceRecords: List<PieceRateRecord>,
        deductions: List<DeductionRecord>,
        monthlySnapshots: Map<String, MonthlySalarySettings>,
        fallbackHourlyRate: Double,
        fallbackNightRate: Double,
        fallbackTiffinRate: Double,
        fallbackDailyAbsentRate: Double,
        resolveYearMonth: (OvertimeRecord) -> String = { it.yearMonth }
    ): SharePeriodCalcResult = DomainCalculationEngine.calculateSharePeriodSummary(
        otRecords = otRecords.map { it.toOtRecordCalcInput(monthlySnapshots[resolveYearMonth(it)]) },
        pieceRecords = pieceRecords.map { it.toPieceRateCalcInput() },
        deductions = deductions.map { it.toDeductionCalcInput() },
        fallbackHourlyRate = fallbackHourlyRate,
        fallbackNightRate = fallbackNightRate,
        fallbackTiffinRate = fallbackTiffinRate,
        fallbackDailyAbsentRate = fallbackDailyAbsentRate
    )

    fun aggregateAnnualTotalsAndAverages(metrics: List<AnnualMonthMetric>): AnnualTotalsAndAverages =
        DomainCalculationEngine.aggregateAnnualTotalsAndAverages(metrics.map { it.toCalcInput() })

    fun calculateMomChangePercent(currentValue: Double, previousValue: Double?): Double? =
        DomainCalculationEngine.calculateMomChangePercent(currentValue, previousValue)

    fun calculateGoalMetrics(
        totalIncome: Double,
        annualGoalAmount: Double
    ): AnnualGoalMetrics = DomainCalculationEngine.calculateGoalMetrics(totalIncome, annualGoalAmount)
}
