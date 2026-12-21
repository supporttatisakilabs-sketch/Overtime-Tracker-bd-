package com.example.domain.calculation

/**
 * Pure-Kotlin kernel for monthly net earnings, Quick OT grand total, Share card totals,
 * PDF combined piece+extras, date-range statement totals, annual totals/averages, MoM%, and goal metrics.
 */
object FinancialSummaryKernel {

    fun calculateQuickOtGrandTotal(grossSalary: Double, otTotal: Double): Double =
        CalculationMath.finiteOrZero(grossSalary) + CalculationMath.finiteOrZero(otTotal)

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
    ): Double {
        val safeGross = CalculationMath.finiteOrZero(grossSalary)
        val safeAbsent = CalculationMath.finiteOrZero(absentDeduction)
        return (safeGross - safeAbsent).coerceAtLeast(0.0) +
            CalculationMath.finiteOrZero(totalOtAmount) +
            CalculationMath.finiteOrZero(nightBillTotal) +
            CalculationMath.finiteOrZero(tiffinBillTotal) +
            CalculationMath.finiteOrZero(totalPieceAmount) +
            CalculationMath.finiteOrZero(attendanceBonus) +
            CalculationMath.finiteOrZero(festivalBonus) -
            CalculationMath.finiteOrZero(advanceDeduction) -
            CalculationMath.finiteOrZero(aponBazarDeduction)
    }

    fun calculateVariableEarnings(
        totalOtAmount: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double
    ): Double = CalculationMath.finiteOrZero(totalOtAmount) +
        CalculationMath.finiteOrZero(nightBillTotal) +
        CalculationMath.finiteOrZero(tiffinBillTotal) +
        CalculationMath.finiteOrZero(totalPieceAmount)

    fun calculateStatementNetTotal(
        totalVariableEarnings: Double,
        totalDeductions: Double
    ): Double = CalculationMath.finiteOrZero(totalVariableEarnings) -
        CalculationMath.finiteOrZero(totalDeductions)

    fun calculateEffectiveAverageRate(
        totalAmount: Double,
        totalUnits: Double,
        fallbackRate: Double
    ): Double {
        val safeUnits = CalculationMath.finiteOrZero(totalUnits)
        val safeAmount = CalculationMath.finiteOrZero(totalAmount)
        return if (safeUnits > 0.0) safeAmount / safeUnits else CalculationMath.finiteOrZero(fallbackRate)
    }

    fun calculateAnnualExtrasAndBonuses(
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): Double = CalculationMath.finiteOrZero(nightBillTotal) +
        CalculationMath.finiteOrZero(tiffinBillTotal) +
        CalculationMath.finiteOrZero(attendanceBonus) +
        CalculationMath.finiteOrZero(festivalBonus)

    fun calculateCombinedPieceAndExtras(
        pieceAmount: Double,
        allowancesAndBonuses: Double
    ): Double = CalculationMath.finiteOrZero(pieceAmount) +
        CalculationMath.finiteOrZero(allowancesAndBonuses)

    fun calculateShareMonthlyExtras(
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): ShareMonthlyExtras = ShareMonthlyExtras(
        allowancesAndExtras = CalculationMath.finiteOrZero(nightBillTotal) +
            CalculationMath.finiteOrZero(tiffinBillTotal),
        bonuses = CalculationMath.finiteOrZero(attendanceBonus) +
            CalculationMath.finiteOrZero(festivalBonus)
    )

    fun calculateShareCardExtrasTotal(
        allowancesAndExtras: Double,
        pieceAmount: Double,
        bonusAmount: Double
    ): Double = CalculationMath.finiteOrZero(allowancesAndExtras) +
        CalculationMath.finiteOrZero(pieceAmount) +
        CalculationMath.finiteOrZero(bonusAmount)

    fun calculateSharePeriodSummary(
        otRecords: List<OtRecordCalcInput>,
        pieceRecords: List<PieceRateCalcInput>,
        deductions: List<DeductionCalcInput>,
        fallbackHourlyRate: Double,
        fallbackNightRate: Double,
        fallbackTiffinRate: Double,
        fallbackDailyAbsentRate: Double
    ): SharePeriodCalcResult {
        var otHours = 0.0
        var otAmount = 0.0
        var nightCount = 0
        var tiffinCount = 0
        var nightAmount = 0.0
        var tiffinAmount = 0.0
        var absentCut = 0.0

        for (rec in otRecords) {
            val h = CalculationMath.finiteOrZero(rec.otHours)
            otHours += h
            val snap = rec.monthSnapshot
            val rate = OvertimeRateKernel.resolveSearchRecordOtRate(
                recordHourlyRateSnapshot = rec.hourlyRateSnapshot,
                hourlyRateFallback = OvertimeRateKernel.resolveHourlyRateForSnapshotOrFallback(
                    monthSnapshot = snap,
                    fallbackRate = fallbackHourlyRate
                )
            )
            otAmount += OvertimeRateKernel.calculateOtAmount(h, rate)
            if (rec.hasNightBill) {
                nightCount += 1
                val snapNight = snap?.let { CalculationMath.finiteOrZero(it.nightBillRate) } ?: 0.0
                nightAmount += if (snap != null && snapNight > 0.0) snapNight else CalculationMath.finiteOrZero(fallbackNightRate)
            }
            if (rec.hasTiffinBill) {
                tiffinCount += 1
                val snapTiffin = snap?.let { CalculationMath.finiteOrZero(it.tiffinBillRate) } ?: 0.0
                tiffinAmount += if (snap != null && snapTiffin > 0.0) snapTiffin else CalculationMath.finiteOrZero(fallbackTiffinRate)
            }
            if (rec.shiftType == "ABSENT") {
                absentCut += DeductionExpenseKernel.resolveAbsentDailyRateForMonth(
                    monthSnapshot = snap,
                    fallbackDailyRate = fallbackDailyAbsentRate
                )
            }
        }

        val extras = nightAmount + tiffinAmount
        val pieceAmount = OvertimeRateKernel.summarizePieceRateTotals(pieceRecords, clampNegativeValues = false).totalAmount
        val totalDed = DeductionExpenseKernel.sumAllDeductionsRaw(deductions) + absentCut
        val netPeriodEarnings = otAmount + extras + pieceAmount - totalDed

        return SharePeriodCalcResult(
            otHours = otHours,
            otAmount = otAmount,
            nightCount = nightCount,
            tiffinCount = tiffinCount,
            extras = extras,
            pieceAmount = pieceAmount,
            totalDeductions = totalDed,
            netPeriodEarnings = netPeriodEarnings
        )
    }

    fun aggregateAnnualTotalsAndAverages(metrics: List<AnnualMonthCalcInput>): AnnualTotalsAndAverages {
        val activeMonths = metrics.filter {
            it.hasActivity && (
                CalculationMath.finiteOrZero(it.totalIncome) > 0.0 ||
                    CalculationMath.finiteOrZero(it.otHours) > 0.0 ||
                    CalculationMath.finiteOrZero(it.deductionAmount) > 0.0
                )
        }
        val activeCount = activeMonths.size
        var totalIncome = 0.0
        var totalOtHours = 0.0
        var totalBaseSalary = 0.0
        var totalOtAmount = 0.0
        var totalPieceAmount = 0.0
        var totalAllowancesAndBonuses = 0.0
        var totalDeductions = 0.0
        var totalWorkDays = 0

        for (m in metrics) {
            totalIncome += CalculationMath.finiteNonNegative(m.totalIncome)
            totalOtHours += CalculationMath.finiteNonNegative(m.otHours)
            totalBaseSalary += CalculationMath.finiteNonNegative(m.grossSalary)
            totalOtAmount += CalculationMath.finiteNonNegative(m.otAmount)
            totalPieceAmount += CalculationMath.finiteNonNegative(m.pieceAmount)
            totalAllowancesAndBonuses += CalculationMath.finiteNonNegative(m.allowancesAndBonuses)
            totalDeductions += CalculationMath.finiteNonNegative(m.deductionAmount)
            totalWorkDays += m.workDays.coerceAtLeast(0)
        }

        val avgIncome = if (activeCount > 0) totalIncome / activeCount else 0.0
        val avgOtHours = if (activeCount > 0) totalOtHours / activeCount else 0.0
        val bestMonthNumber = activeMonths.maxByOrNull { CalculationMath.finiteOrZero(it.totalIncome) }?.monthNumber

        return AnnualTotalsAndAverages(
            activeMonthsCount = activeCount,
            totalYearIncome = totalIncome,
            totalOtHours = totalOtHours,
            totalBaseSalary = totalBaseSalary,
            totalOtAmount = totalOtAmount,
            totalPieceAmount = totalPieceAmount,
            totalAllowancesAndBonuses = totalAllowancesAndBonuses,
            totalDeductions = totalDeductions,
            totalWorkDays = totalWorkDays,
            averageMonthlyIncome = avgIncome,
            averageMonthlyOtHours = avgOtHours,
            bestMonthNumber = bestMonthNumber
        )
    }

    fun calculateMomChangePercent(currentValue: Double, previousValue: Double?): Double? {
        val safePrev = previousValue?.let { CalculationMath.finiteOrZero(it) } ?: return null
        if (safePrev <= 0.0) return null
        val safeCurrent = CalculationMath.finiteOrZero(currentValue)
        return ((safeCurrent - safePrev) / safePrev) * WagePolicy.PERCENT_BASE
    }

    fun calculateGoalMetrics(
        totalIncome: Double,
        annualGoalAmount: Double
    ): AnnualGoalMetrics {
        val safeIncome = CalculationMath.finiteOrZero(totalIncome)
        val safeGoal = CalculationMath.finiteNonNegative(annualGoalAmount)
        val goalFraction = if (safeGoal > 0.0) {
            (safeIncome / safeGoal).coerceIn(0.0, 1.0).toFloat()
        } else {
            0f
        }
        val goalPct = if (safeGoal > 0.0) {
            (safeIncome / safeGoal) * WagePolicy.PERCENT_BASE
        } else {
            0.0
        }
        val goalRemaining = if (safeGoal > 0.0) {
            (safeGoal - safeIncome).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val goalReached = safeGoal > 0.0 && safeIncome >= safeGoal
        return AnnualGoalMetrics(
            goalAmount = safeGoal,
            goalProgressFraction = goalFraction,
            goalPercent = goalPct,
            goalRemainingAmount = goalRemaining,
            isGoalReached = goalReached
        )
    }
}
