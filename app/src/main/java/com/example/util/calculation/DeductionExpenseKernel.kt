package com.example.util.calculation

import com.example.data.model.MonthlySalarySettings
import com.example.data.model.PersonalExpenseRecord
import com.example.ui.components.PaySlipSummaryBreakdown
import com.example.ui.viewmodel.MonthlySummaryState

data class PersonalExpenseBreakdown(
    val totalAmount: Double,
    val remittanceTotal: Double,
    val savingsTotal: Double,
    val livingTotal: Double
)

/**
 * Pure-Kotlin kernel for daily wage deductions (Basic / 30, Gross / 30),
 * raw vs capped deduction totals (explicitly named to preserve exact per-screen behavior),
 * and Personal Expense / Remittance / Savings aggregations.
 */
object DeductionExpenseKernel {

    fun calculateDailyBasicWage(basicSalary: Double): Double {
        val safeBasic = CalculationMath.nonNegative(basicSalary)
        return if (safeBasic > 0.0) safeBasic / WagePolicy.DAILY_WAGE_MONTH_DAYS else 0.0
    }

    fun calculateDailyGrossWage(grossSalary: Double): Double {
        val safeGross = CalculationMath.nonNegative(grossSalary)
        return if (safeGross > 0.0) safeGross / WagePolicy.DAILY_WAGE_MONTH_DAYS else 0.0
    }

    fun resolveAbsentDailyRateForMonth(
        monthSnapshot: MonthlySalarySettings?,
        fallbackDailyRate: Double
    ): Double {
        return if (monthSnapshot != null && monthSnapshot.basicSalary > 0.0) {
            calculateDailyBasicWage(monthSnapshot.basicSalary)
        } else {
            fallbackDailyRate
        }
    }

    fun calculateAbsentDeduction(dailyAbsentRate: Double, absentDays: Int): Double {
        return if (dailyAbsentRate > 0.0 && absentDays > 0) {
            dailyAbsentRate * absentDays
        } else {
            0.0
        }
    }

    /**
     * Uncapped deduction sum used by HomeScreen, InfoHubCalculators, PdfSlipGenerator,
     * ShareSummaryCardGenerator, AnnualAnalyticsAggregator, and PdfReportAggregator.
     */
    fun calculateRawTotalDeductions(
        absentDeduction: Double,
        advanceDeduction: Double,
        aponBazarDeduction: Double
    ): Double = absentDeduction + advanceDeduction + aponBazarDeduction

    fun calculateTotalAllowancesAndExtras(
        attendanceBonus: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double,
        festivalBonus: Double
    ): Double = attendanceBonus + nightBillTotal + tiffinBillTotal + totalPieceAmount + festivalBonus

    fun calculatePdfKpiTotalEarnings(
        totalEstimatedEarnings: Double,
        totalDeductionsKpi: Double
    ): Double = totalEstimatedEarnings + totalDeductionsKpi

    /**
     * PaySlipExecutiveCard breakdown where absentDeduction is explicitly capped at grossSalary.
     * Kept separate from calculateRawTotalDeductions to preserve 100% existing per-screen parity.
     */
    fun computePaySlipBreakdown(summary: MonthlySummaryState): PaySlipSummaryBreakdown {
        val effectiveAbsentDeduction = summary.absentDeduction
            .coerceAtMost(summary.grossSalary.coerceAtLeast(0.0))
            .coerceAtLeast(0.0)
        val totalDeductions = effectiveAbsentDeduction +
            summary.advanceDeduction.coerceAtLeast(0.0) +
            summary.aponBazarDeduction.coerceAtLeast(0.0)
        val grossEarnings = summary.grossSalary.coerceAtLeast(0.0) +
            summary.totalOtAmount.coerceAtLeast(0.0) +
            summary.nightBillTotal.coerceAtLeast(0.0) +
            summary.tiffinBillTotal.coerceAtLeast(0.0) +
            summary.totalPieceAmount.coerceAtLeast(0.0) +
            summary.attendanceBonus.coerceAtLeast(0.0) +
            summary.festivalBonus.coerceAtLeast(0.0)
        val totalDutyDays = summary.regularDutyDays +
            summary.dayShiftDays +
            summary.nightShiftDays +
            summary.holidayDutyDays
        return PaySlipSummaryBreakdown(
            grossEarnings = grossEarnings,
            effectiveAbsentDeduction = effectiveAbsentDeduction,
            totalDeductions = totalDeductions,
            netPayable = summary.totalEstimatedEarnings,
            totalDutyDays = totalDutyDays
        )
    }

    fun calculatePersonalExpenseBreakdown(expenses: List<PersonalExpenseRecord>): PersonalExpenseBreakdown {
        val total = expenses.sumOf { it.amount }
        val remittance = expenses.filter { it.category == "HOME_REMITTANCE" }.sumOf { it.amount }
        val savings = expenses.filter { it.category == "SAVINGS" }.sumOf { it.amount }
        val living = expenses
            .filter { it.category != "HOME_REMITTANCE" && it.category != "SAVINGS" }
            .sumOf { it.amount }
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
    ): Double = factoryNetPay - breakdown.remittanceTotal - breakdown.savingsTotal - breakdown.livingTotal
}
