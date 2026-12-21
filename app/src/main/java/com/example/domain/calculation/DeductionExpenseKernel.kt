package com.example.domain.calculation

import kotlin.math.abs

/**
 * Pure-Kotlin kernel for daily wage deductions (Basic / 30, Gross / 30),
 * strict monthly deductions vs statement abs deductions, raw vs capped totals,
 * extras sums, and Personal Expense / Remittance / Savings aggregations.
 */
object DeductionExpenseKernel {

    fun calculateDailyBasicWage(basicSalary: Double): Double {
        val safeBasic = CalculationMath.finiteNonNegative(basicSalary)
        return if (safeBasic > 0.0) safeBasic / WagePolicy.DAILY_WAGE_MONTH_DAYS else 0.0
    }

    fun calculateDailyGrossWage(grossSalary: Double): Double {
        val safeGross = CalculationMath.finiteNonNegative(grossSalary)
        return if (safeGross > 0.0) safeGross / WagePolicy.DAILY_WAGE_MONTH_DAYS else 0.0
    }

    fun resolveAbsentDailyRateForMonth(
        monthSnapshot: SalarySnapshotInput?,
        fallbackDailyRate: Double
    ): Double {
        val safeBasic = monthSnapshot?.let { CalculationMath.finiteOrZero(it.basicSalary) } ?: 0.0
        return if (monthSnapshot != null && safeBasic > 0.0) {
            calculateDailyBasicWage(safeBasic)
        } else {
            CalculationMath.finiteOrZero(fallbackDailyRate)
        }
    }

    fun calculateAbsentDeduction(dailyAbsentRate: Double, absentDays: Int): Double {
        val safeRate = CalculationMath.finiteOrZero(dailyAbsentRate)
        return if (safeRate > 0.0 && absentDays > 0) {
            safeRate * absentDays
        } else {
            0.0
        }
    }

    /**
     * Exact match to OvertimeViewModel.computeMonthlySummary:
     * sums signed amounts strictly where type == "ADVANCE" or type == "APON_BAZAR".
     */
    fun summarizeMonthlyDeductionsStrict(deductions: List<DeductionCalcInput>): DeductionTotals {
        var advance = 0.0
        var aponBazar = 0.0
        for (d in deductions) {
            val amt = CalculationMath.finiteOrZero(d.amount)
            when (d.type) {
                "ADVANCE" -> advance += amt
                "APON_BAZAR" -> aponBazar += amt
            }
        }
        return DeductionTotals(
            advanceDeduction = advance,
            aponBazarDeduction = aponBazar
        )
    }

    /**
     * Exact match to PdfReportAggregator.buildDateRangeStatementPayload:
     * sums abs(amount) where APON_BAZAR is case-insensitive and everything else groups under advanceDeduction.
     */
    fun summarizeStatementDeductionsAbs(deductions: List<DeductionCalcInput>): DeductionTotals {
        var advance = 0.0
        var aponBazar = 0.0
        for (d in deductions) {
            val amt = abs(CalculationMath.finiteOrZero(d.amount))
            if (d.type.equals("APON_BAZAR", ignoreCase = true)) {
                aponBazar += amt
            } else {
                advance += amt
            }
        }
        return DeductionTotals(
            advanceDeduction = advance,
            aponBazarDeduction = aponBazar
        )
    }

    fun sumAllDeductionsRaw(deductions: List<DeductionCalcInput>): Double {
        var total = 0.0
        for (d in deductions) {
            total += CalculationMath.finiteOrZero(d.amount)
        }
        return total
    }

    /**
     * Uncapped deduction sum used by HomeScreen, InfoHubCalculators, PdfSlipGenerator,
     * ShareSummaryCardGenerator, AnnualAnalyticsAggregator, and PdfReportAggregator.
     */
    fun calculateRawTotalDeductions(
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double
    ): Double = CalculationMath.finiteOrZero(absentDeduction) +
        CalculationMath.finiteOrZero(advanceDeduction) +
        CalculationMath.finiteOrZero(aponBazarDeduction)

    fun calculateTotalAllowancesAndExtras(
        attendanceBonus: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        festivalBonus: Double
    ): Double = CalculationMath.finiteOrZero(attendanceBonus) +
        CalculationMath.finiteOrZero(nightBillTotal) +
        CalculationMath.finiteOrZero(tiffinBillTotal) +
        CalculationMath.finiteOrZero(totalPieceAmount) +
        CalculationMath.finiteOrZero(festivalBonus)

    fun calculatePdfKpiTotalEarnings(
        totalEstimatedEarnings: Double,
        totalDeductionsKpi: Double
    ): Double = CalculationMath.finiteOrZero(totalEstimatedEarnings) +
        CalculationMath.finiteOrZero(totalDeductionsKpi)

    /**
     * PaySlipExecutiveCard breakdown where absentDeduction is explicitly capped at grossSalary.
     * Kept separate from calculateRawTotalDeductions to preserve 100% existing per-screen parity.
     */
    fun computePaySlipBreakdown(input: PaySlipBreakdownInput): PaySlipBreakdownResult {
        val safeGross = CalculationMath.finiteNonNegative(input.grossSalary)
        val effectiveAbsentDeduction = CalculationMath.finiteOrZero(input.absentDeduction)
            .coerceAtMost(safeGross)
            .coerceAtLeast(0.0)
        val totalDeductions = effectiveAbsentDeduction +
            CalculationMath.finiteNonNegative(input.advanceDeduction) +
            CalculationMath.finiteNonNegative(input.aponBazarDeduction)
        val grossEarnings = safeGross +
            CalculationMath.finiteNonNegative(input.totalOtAmount) +
            CalculationMath.finiteNonNegative(input.nightBillTotal) +
            CalculationMath.finiteNonNegative(input.tiffinBillTotal) +
            CalculationMath.finiteNonNegative(input.totalPieceAmount) +
            CalculationMath.finiteNonNegative(input.attendanceBonus) +
            CalculationMath.finiteNonNegative(input.festivalBonus)
        val totalDutyDays = input.regularDutyDays +
            input.dayShiftDays +
            input.nightShiftDays +
            input.holidayDutyDays
        return PaySlipBreakdownResult(
            grossEarnings = grossEarnings,
            effectiveAbsentDeduction = effectiveAbsentDeduction,
            totalDeductions = totalDeductions,
            netPayable = CalculationMath.finiteOrZero(input.totalEstimatedEarnings),
            totalDutyDays = totalDutyDays
        )
    }

    fun calculatePersonalExpenseBreakdown(expenses: List<ExpenseEntryInput>): PersonalExpenseBreakdown {
        var total = 0.0
        var remittance = 0.0
        var savings = 0.0
        var living = 0.0
        for (e in expenses) {
            val amt = CalculationMath.finiteOrZero(e.amount)
            total += amt
            when (e.category) {
                "HOME_REMITTANCE" -> remittance += amt
                "SAVINGS" -> savings += amt
                else -> living += amt
            }
        }
        return PersonalExpenseBreakdown(
            totalAmount = total,
            remittanceTotal = remittance,
            savingsTotal = savings,
            livingTotal = living
        )
    }

    fun calculateRemainingCash(
        factoryNetPay: Double,
        breakdown: PersonalExpenseBreakdown
    ): Double = CalculationMath.finiteOrZero(factoryNetPay) -
        CalculationMath.finiteOrZero(breakdown.remittanceTotal) -
        CalculationMath.finiteOrZero(breakdown.savingsTotal) -
        CalculationMath.finiteOrZero(breakdown.livingTotal)
}
