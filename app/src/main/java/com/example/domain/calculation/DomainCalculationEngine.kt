package com.example.domain.calculation

/**
 * Pure Domain Single Source of Truth (SSOT) facade for ALL financial & wage calculations.
 * Zero Android, Compose, Room (@Entity), UI, or ViewModel dependencies.
 */
object DomainCalculationEngine {

    val policy: WagePolicy = WagePolicy

    // Wage Structure
    fun calculateAutoAllowances(basicSalary: Double): AllowanceBreakdown =
        WageStructureKernel.calculateAutoAllowances(basicSalary)

    fun calculateFromGrossSalary(grossSalary: Double): AllowanceBreakdown =
        WageStructureKernel.calculateFromGrossSalary(grossSalary)

    fun sumAllowances(
        houseRent: Double,
        medicalAllowance: Double,
        conveyanceAllowance: Double,
        foodAllowance: Double
    ): Double = WageStructureKernel.sumAllowances(houseRent, medicalAllowance, conveyanceAllowance, foodAllowance)

    fun resolveGrossSalaryOrAuto(grossSalary: Double, basicSalary: Double): Double =
        WageStructureKernel.resolveGrossSalaryOrAuto(grossSalary, basicSalary)

    fun resolveMonthlyAllowances(
        baseBasic: Double,
        isCustomSalary: Boolean,
        monthSnapshot: SalarySnapshotInput?
    ): AllowanceBreakdown = WageStructureKernel.resolveMonthlyAllowances(baseBasic, isCustomSalary, monthSnapshot)

    fun resolveMonthlyGrossSalary(
        baseBasic: Double,
        allowancesTotal: Double,
        monthSnapshot: SalarySnapshotInput?
    ): Double = WageStructureKernel.resolveMonthlyGrossSalary(baseBasic, allowancesTotal, monthSnapshot)

    fun computeSnapshotWageBreakdown(profile: WageProfileInput): SnapshotWageBreakdown =
        WageStructureKernel.computeSnapshotWageBreakdown(profile)

    fun computeDisplayGross(profile: WageProfileInput): Double =
        WageStructureKernel.computeDisplayGross(profile)

    fun isSalaryConfigured(profile: WageProfileInput): Boolean =
        WageStructureKernel.isSalaryConfigured(profile)

    fun isSnapshotSalaryConfigured(snapshot: SalarySnapshotInput): Boolean =
        WageStructureKernel.isSnapshotSalaryConfigured(snapshot)

    // Overtime, Piece-Rate, Bills & Targets
    fun calculateStatutoryHourlyOtRate(basicSalary: Double): Double =
        OvertimeRateKernel.calculateStatutoryHourlyOtRate(basicSalary)

    fun getHourlyOtRate(profile: WageProfileInput): Double =
        OvertimeRateKernel.getHourlyOtRate(profile)

    fun resolveEffectiveHourlyOtRate(
        profile: WageProfileInput,
        monthSnapshot: SalarySnapshotInput?
    ): Double = OvertimeRateKernel.resolveEffectiveHourlyOtRate(profile, monthSnapshot)

    fun resolveHourlyRateForSnapshotOrFallback(
        monthSnapshot: SalarySnapshotInput?,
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
        monthSnapshot: SalarySnapshotInput?,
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

    fun auditOtAmount(hours: Double, hourlyRate: Double): ValidatedCalculationResult<Double> =
        OvertimeRateKernel.auditOtAmount(hours, hourlyRate)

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

    fun summarizeStatementOtTotals(rows: List<StatementOtRowCalcInput>): StatementOtTotals =
        OvertimeRateKernel.summarizeStatementOtTotals(rows)

    fun calculateNightTiffinBillTotals(
        records: List<OtRecordCalcInput>,
        fallbackNightRate: Double,
        fallbackTiffinRate: Double
    ): NightTiffinBillTotals = OvertimeRateKernel.calculateNightTiffinBillTotals(
        records = records,
        fallbackNightRate = fallbackNightRate,
        fallbackTiffinRate = fallbackTiffinRate
    )

    fun calculatePunchOt(
        inMinutes: Int,
        outMinutes: Int,
        breakMinutes: Int,
        regularDutyMinutes: Int,
        isHolidayOrWeeklyOff: Boolean
    ): PunchOtCalcResult = OvertimeRateKernel.calculatePunchOt(
        inMinutes = inMinutes,
        outMinutes = outMinutes,
        breakMinutes = breakMinutes,
        regularDutyMinutes = regularDutyMinutes,
        isHolidayOrWeeklyOff = isHolidayOrWeeklyOff
    )

    fun sumOtHours(records: List<OtRecordCalcInput>): Double =
        OvertimeRateKernel.sumOtHours(records)

    fun summarizeOtListTotals(
        records: List<OtRecordCalcInput>,
        isRunningOrFutureMonth: Boolean,
        monthHourlyOtRate: Double
    ): OtListTotals = OvertimeRateKernel.summarizeOtListTotals(records, isRunningOrFutureMonth, monthHourlyOtRate)

    fun calculatePieceRateAmount(pieceCount: Int, ratePerPiece: Double): Double =
        OvertimeRateKernel.calculatePieceRateAmount(pieceCount, ratePerPiece)

    fun auditPieceRateTotals(records: List<PieceRateCalcInput>): ValidatedCalculationResult<PieceRateTotals> =
        OvertimeRateKernel.auditPieceRateTotals(records)

    fun summarizePieceRateTotals(
        records: List<PieceRateCalcInput>,
        clampNegativeValues: Boolean = true
    ): PieceRateTotals = OvertimeRateKernel.summarizePieceRateTotals(records, clampNegativeValues)

    fun calculateBillTotal(count: Int, ratePerUnit: Double): Double =
        OvertimeRateKernel.calculateBillTotal(count, ratePerUnit)

    fun calculateTargetBreakdown(
        targetHours: Double,
        currentOtHours: Double,
        totalOtAmount: Double,
        hourlyOtRate: Double
    ): TargetBreakdownResult = OvertimeRateKernel.calculateTargetBreakdown(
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

    // Deductions, Extras & Personal Expenses
    fun calculateDailyBasicWage(basicSalary: Double): Double =
        DeductionExpenseKernel.calculateDailyBasicWage(basicSalary)

    fun calculateDailyGrossWage(grossSalary: Double): Double =
        DeductionExpenseKernel.calculateDailyGrossWage(grossSalary)

    fun resolveAbsentDailyRateForMonth(
        monthSnapshot: SalarySnapshotInput?,
        fallbackDailyRate: Double
    ): Double = DeductionExpenseKernel.resolveAbsentDailyRateForMonth(monthSnapshot, fallbackDailyRate)

    fun calculateAbsentDeduction(dailyAbsentRate: Double, absentDays: Int): Double =
        DeductionExpenseKernel.calculateAbsentDeduction(dailyAbsentRate, absentDays)

    fun capAbsentDeduction(absentDeduction: Double, grossSalary: Double): Double =
        DeductionExpenseKernel.capAbsentDeduction(absentDeduction, grossSalary)

    fun auditDeductionsNormalized(deductions: List<DeductionCalcInput>): ValidatedCalculationResult<DeductionTotals> =
        DeductionExpenseKernel.auditDeductionsNormalized(deductions)

    fun summarizeDeductionsNormalized(deductions: List<DeductionCalcInput>): DeductionTotals =
        DeductionExpenseKernel.summarizeDeductionsNormalized(deductions)

    fun summarizeMonthlyDeductionsStrict(deductions: List<DeductionCalcInput>): DeductionTotals =
        DeductionExpenseKernel.summarizeMonthlyDeductionsStrict(deductions)

    fun summarizeStatementDeductionsAbs(deductions: List<DeductionCalcInput>): DeductionTotals =
        DeductionExpenseKernel.summarizeStatementDeductionsAbs(deductions)

    fun calculateStatementDeductionsTotal(deductions: List<DeductionCalcInput>): Double =
        DeductionExpenseKernel.calculateStatementDeductionsTotal(deductions)

    fun calculateRawTotalDeductions(
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double,
        otherDeduction: Double = 0.0
    ): Double = DeductionExpenseKernel.calculateRawTotalDeductions(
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
    ): Double = DeductionExpenseKernel.calculateCappedTotalDeductions(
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

    fun computePaySlipBreakdown(input: PaySlipBreakdownInput): PaySlipBreakdownResult =
        DeductionExpenseKernel.computePaySlipBreakdown(input)

    fun auditMonthlyDeductionsAndAbsentCap(
        grossSalary: Double,
        rawAbsentDeduction: Double,
        deductions: List<DeductionCalcInput>,
        totalOtAmount: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): ValidatedCalculationResult<MonthlyCalculationAudit> = DeductionExpenseKernel.auditMonthlyDeductionsAndAbsentCap(
        grossSalary = grossSalary,
        rawAbsentDeduction = rawAbsentDeduction,
        deductions = deductions,
        totalOtAmount = totalOtAmount,
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        totalPieceAmount = totalPieceAmount,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus
    )

    fun calculatePersonalExpenseBreakdown(expenses: List<ExpenseEntryInput>): PersonalExpenseBreakdown =
        DeductionExpenseKernel.calculatePersonalExpenseBreakdown(expenses)

    fun calculateRemainingCash(
        factoryNetPay: Double,
        breakdown: PersonalExpenseBreakdown
    ): Double = DeductionExpenseKernel.calculateRemainingCash(factoryNetPay, breakdown)

    // Bonuses, Increment, Pay-Slip Comparison, Service & Maternity Benefits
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
        entry: FestivalBonusCalcInput?,
        basicSalary: Double,
        grossSalary: Double
    ): Double = BonusBenefitKernel.calculateFestivalBonusAmount(entry, basicSalary, grossSalary)

    fun calculateIncrement(
        currentBasicSalary: Double,
        incrementPercent: Double,
        isCustomSalary: Boolean = false,
        currentCustomOtRate: Double = 0.0
    ): IncrementCalcResult = BonusBenefitKernel.calculateIncrement(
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
    ): PaySlipComparisonCalcResult = BonusBenefitKernel.comparePaySlip(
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
        separationType: DomainSeparationType
    ): ServiceBenefitCalcResult = BonusBenefitKernel.calculateServiceBenefit(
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
    ): MaternityMonetaryCalcResult = BonusBenefitKernel.calculateMaternityMonetary(
        threeMonthsTotalWages = threeMonthsTotalWages,
        threeMonthsActualWorkedDays = threeMonthsActualWorkedDays,
        hasSixMonthsService = hasSixMonthsService
    )

    // Financial Summaries, Share, Statements & Annual Insights
    fun calculateQuickOtGrandTotal(grossSalary: Double, otTotal: Double): Double =
        FinancialSummaryKernel.calculateQuickOtGrandTotal(grossSalary, otTotal)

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
        aponBazarDeduction = aponBazarDeduction,
        otherDeduction = otherDeduction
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

    fun calculateCombinedPieceAndExtras(
        pieceAmount: Double,
        allowancesAndBonuses: Double
    ): Double = FinancialSummaryKernel.calculateCombinedPieceAndExtras(pieceAmount, allowancesAndBonuses)

    fun calculateShareMonthlyExtras(
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): ShareMonthlyExtras = FinancialSummaryKernel.calculateShareMonthlyExtras(
        nightBillTotal = nightBillTotal,
        tiffinBillTotal = tiffinBillTotal,
        attendanceBonus = attendanceBonus,
        festivalBonus = festivalBonus
    )

    fun calculateShareCardExtrasTotal(
        allowancesAndExtras: Double,
        pieceAmount: Double,
        bonusAmount: Double
    ): Double = FinancialSummaryKernel.calculateShareCardExtrasTotal(allowancesAndExtras, pieceAmount, bonusAmount)

    fun calculateSharePeriodSummary(
        otRecords: List<OtRecordCalcInput>,
        pieceRecords: List<PieceRateCalcInput>,
        deductions: List<DeductionCalcInput>,
        fallbackHourlyRate: Double,
        fallbackNightRate: Double,
        fallbackTiffinRate: Double,
        fallbackDailyAbsentRate: Double
    ): SharePeriodCalcResult = FinancialSummaryKernel.calculateSharePeriodSummary(
        otRecords = otRecords,
        pieceRecords = pieceRecords,
        deductions = deductions,
        fallbackHourlyRate = fallbackHourlyRate,
        fallbackNightRate = fallbackNightRate,
        fallbackTiffinRate = fallbackTiffinRate,
        fallbackDailyAbsentRate = fallbackDailyAbsentRate
    )

    fun aggregateAnnualTotalsAndAverages(metrics: List<AnnualMonthCalcInput>): AnnualTotalsAndAverages =
        FinancialSummaryKernel.aggregateAnnualTotalsAndAverages(metrics)

    fun calculateMomChangePercent(currentValue: Double, previousValue: Double?): Double? =
        FinancialSummaryKernel.calculateMomChangePercent(currentValue, previousValue)

    fun calculateGoalMetrics(
        totalIncome: Double,
        annualGoalAmount: Double
    ): AnnualGoalMetrics = FinancialSummaryKernel.calculateGoalMetrics(totalIncome, annualGoalAmount)
}
