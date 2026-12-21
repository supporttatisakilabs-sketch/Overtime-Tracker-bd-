package com.example.util.calculation

data class AnnualGoalMetrics(
    val goalAmount: Double,
    val goalProgressFraction: Float,
    val goalPercent: Double,
    val goalRemainingAmount: Double,
    val isGoalReached: Boolean
)

/**
 * Pure-Kotlin kernel for monthly net earnings, date-range / weekly statement totals,
 * annual MoM percentage, and annual goal progress metrics.
 */
object FinancialSummaryKernel {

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
        return (grossSalary - absentDeduction).coerceAtLeast(0.0) +
            totalOtAmount + nightBillTotal + tiffinBillTotal + totalPieceAmount +
            attendanceBonus + festivalBonus -
            advanceDeduction - aponBazarDeduction
    }

    fun calculateVariableEarnings(
        totalOtAmount: Double,
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        totalPieceAmount: Double
    ): Double = totalOtAmount + nightBillTotal + tiffinBillTotal + totalPieceAmount

    fun calculateStatementNetTotal(
        totalVariableEarnings: Double,
        totalDeductions: Double
    ): Double = totalVariableEarnings - totalDeductions

    fun calculateEffectiveAverageRate(
        totalAmount: Double,
        totalUnits: Double,
        fallbackRate: Double
    ): Double = if (totalUnits > 0.0) totalAmount / totalUnits else fallbackRate

    fun calculateAnnualExtrasAndBonuses(
        nightBillTotal: Double,
        tiffinBillTotal: Double,
        attendanceBonus: Double,
        festivalBonus: Double
    ): Double = nightBillTotal + tiffinBillTotal + attendanceBonus + festivalBonus

    fun calculateMomChangePercent(currentValue: Double, previousValue: Double?): Double? {
        if (previousValue == null || previousValue <= 0.0) return null
        return ((currentValue - previousValue) / previousValue) * WagePolicy.PERCENT_BASE
    }

    fun calculateGoalMetrics(
        totalIncome: Double,
        annualGoalAmount: Double
    ): AnnualGoalMetrics {
        val safeGoal = annualGoalAmount.coerceAtLeast(0.0)
        val goalFraction = if (safeGoal > 0.0) {
            (totalIncome / safeGoal).coerceIn(0.0, 1.0).toFloat()
        } else {
            0f
        }
        val goalPct = if (safeGoal > 0.0) {
            (totalIncome / safeGoal) * WagePolicy.PERCENT_BASE
        } else {
            0.0
        }
        val goalRemaining = if (safeGoal > 0.0) {
            (safeGoal - totalIncome).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val goalReached = safeGoal > 0.0 && totalIncome >= safeGoal
        return AnnualGoalMetrics(
            goalAmount = safeGoal,
            goalProgressFraction = goalFraction,
            goalPercent = goalPct,
            goalRemainingAmount = goalRemaining,
            isGoalReached = goalReached
        )
    }
}
