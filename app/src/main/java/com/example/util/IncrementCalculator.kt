package com.example.util

import com.example.util.calculation.CalculationEngine

data class IncrementCalculationResult(
    val incrementPercent: Double,
    val currentBasic: Double,
    val newBasic: Double,
    val basicIncrease: Double,
    val currentHouseRent: Double,
    val newHouseRent: Double,
    val currentGross: Double,
    val newGross: Double,
    val grossIncrease: Double,
    val currentOtRate: Double,
    val newOtRate: Double,
    val otRateIncrease: Double,
    val isCustomSalary: Boolean
)

/**
 * Backward-compatible shim delegating annual RMG increment calculations to [CalculationEngine].
 */
object IncrementCalculator {

    fun calculate(
        currentBasicSalary: Double,
        incrementPercent: Double,
        isCustomSalary: Boolean = false,
        currentCustomOtRate: Double = 0.0
    ): IncrementCalculationResult = CalculationEngine.calculateIncrement(
        currentBasicSalary = currentBasicSalary,
        incrementPercent = incrementPercent,
        isCustomSalary = isCustomSalary,
        currentCustomOtRate = currentCustomOtRate
    )
}
